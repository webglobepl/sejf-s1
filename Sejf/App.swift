import SwiftUI
import UniformTypeIdentifiers

@main
struct SejfApp: App {
    init() {
        try? FileManager.default.removeItem(at: Export.root)
        if let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first {
            Vault.discardInterruptedImports(in: base.appendingPathComponent("S1"))
        }
    }

    var body: some Scene {
        WindowGroup { Home() }
    }
}

struct Home: View {
    @Environment(\.scenePhase) private var phase
    @State private var vault: Vault?
    @State private var busy = false
    @State private var failed = false
    @State private var session = UUID()

    var body: some View {
        ZStack {
            if let vault {
                Contents(vault: vault) { lock() }
                    .opacity(phase == .active ? 1 : 0)
            } else {
                VStack(spacing: 24) {
                    Image(systemName: "lock.shield.fill").font(.system(size: 76)).foregroundStyle(.teal)
                    Text("Sejf S1").font(.largeTitle.bold())
                    Button("Odblokuj") {
                        busy = true
                        let token = session
                        Task {
                            defer { busy = false }
                            do {
                                let opened = try await unlock()
                                if session == token { self.vault = opened }
                            } catch { failed = true }
                        }
                    }.buttonStyle(.borderedProminent).disabled(busy)
                    if failed { Text("Nie udało się otworzyć sejfu. Sprawdź, czy iPhone ma ustawiony kod.") }
                    Text("Dostęp przez biometrię lub kod iPhone’a.\nDane tylko na tym urządzeniu, bez kopii zapasowej.")
                        .font(.footnote).foregroundStyle(.secondary)
                    Text("Maciej Malinowski - webglobe.pl").font(.caption).foregroundStyle(.secondary)
                }.padding().multilineTextAlignment(.center)
            }
        }
        .tint(.teal)
        .onChange(of: phase) { _, value in
            if value == .background { lock() }
        }
    }

    private func lock() {
        session = UUID()
        vault = nil
        failed = false
    }
}

struct Export: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(exportedContentType: .data) { item in
            SentTransferredFile(item.url)
        }
    }

    static let root = FileManager.default.temporaryDirectory.appendingPathComponent("SejfExports")

    func remove() {
        try? FileManager.default.removeItem(at: url.deletingLastPathComponent())
    }
}

struct Contents: View {
    let vault: Vault
    let lock: () -> Void
    @State private var entries: [Vault.Entry] = []
    @State private var importing = false
    @State private var exporting = false
    @State private var document: Export?
    @State private var pending: Vault.Entry?
    @State private var message = ""
    @State private var loaded = false
    @State private var worker: Task<Void, Never>?
    @State private var progress: Double?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    if worker != nil {
                        if let progress {
                            ProgressView(progress < 0.5 ? "Szyfrowanie…" : "Sprawdzanie kopii…", value: progress)
                        } else {
                            ProgressView("Przygotowywanie eksportu…")
                        }
                        Button("Anuluj", role: .cancel) { worker?.cancel() }
                    } else {
                        Button("Dodaj plik", systemImage: "plus.circle.fill") { importing = true }
                            .disabled(!loaded)
                    }
                    if !message.isEmpty { Text(message).font(.callout) }
                } footer: {
                    Text("Oryginał pozostaje w Plikach. Zachowaj bezpieczną kopię poza sejfem. Usunięcie aplikacji lub wyłączenie kodu iPhone’a grozi utratą danych.")
                }
                Section("Zaszyfrowane kopie (\(entries.count))") {
                    ForEach(entries) { entry in
                        Menu {
                            Button("Eksportuj bez szyfrowania", systemImage: "square.and.arrow.up") {
                                prepareExport(entry)
                            }
                            Button("Usuń z sejfu", systemImage: "trash", role: .destructive) { pending = entry }
                        } label: {
                            Label(entry.name, systemImage: "doc.fill").foregroundStyle(.primary)
                        }
                    }
                }.disabled(worker != nil)
            }
            .navigationTitle("Sejf S1")
            .toolbar { Button("Zablokuj", systemImage: "lock.fill", action: lock) }
            .onAppear { attempt { try reload() } }
            .onDisappear {
                worker?.cancel()
                clearExport()
            }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.data]) { result in
                attempt { try importFile(result.get()) }
            }
            .fileExporter(isPresented: $exporting, item: document, contentTypes: [.data],
                          defaultFilename: document?.url.lastPathComponent) { result in
                clearExport()
                attempt { _ = try result.get() }
            } onCancellation: {
                clearExport()
            }
            .alert("Usunąć kopię z sejfu?", isPresented: Binding(
                get: { pending != nil }, set: { if !$0 { pending = nil } }
            ), presenting: pending) { entry in
                Button("Usuń", role: .destructive) {
                    attempt { try FileManager.default.removeItem(at: entry.id); try reload() }
                }
                Button("Anuluj", role: .cancel) {}
            } message: { entry in Text(entry.name) }
        }
    }

    private func importFile(_ url: URL) {
        message = ""
        progress = 0
        let vault = vault
        let update: @MainActor @Sendable (Double) -> Void = { value in
            if worker != nil { progress = value }
        }
        worker = Task {
            defer { worker = nil; progress = nil }
            let job = Task.detached(priority: .userInitiated) {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                var last = 0.0
                try vault.store(url) { value in
                    if value - last >= 0.01 {
                        last = value
                        Task { @MainActor in update(value) }
                    }
                }
            }
            do {
                try await withTaskCancellationHandler { try await job.value } onCancel: { job.cancel() }
                try reload()
                message = "Kopia zaszyfrowana i sprawdzona. Oryginał pozostał na miejscu."
            } catch { report(error) }
        }
    }

    private func prepareExport(_ entry: Vault.Entry) {
        message = ""
        let vault = vault
        let folder = Export.root.appendingPathComponent(UUID().uuidString)
        let item = Export(url: folder.appendingPathComponent(entry.name))
        worker = Task {
            defer { worker = nil }
            let job = Task.detached(priority: .userInitiated) {
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try vault.export(entry, to: item.url)
            }
            do {
                try await withTaskCancellationHandler { try await job.value } onCancel: { job.cancel() }
                try Task.checkCancellation()
                document = item
                exporting = true
            } catch {
                item.remove()
                report(error)
            }
        }
    }

    private func clearExport() {
        document?.remove()
        document = nil
    }

    private func reload() throws {
        loaded = false
        entries = try vault.entries()
        loaded = true
    }

    private func report(_ error: Error) {
        if error is CancellationError {
            message = "Anulowano."
        } else if (error as? CocoaError)?.code == .fileWriteOutOfSpace {
            message = "Brak wolnego miejsca. Zwolnij miejsce i spróbuj ponownie."
        } else {
            message = "Operacja nie powiodła się. Zachowaj oryginał."
        }
    }

    private func attempt(_ action: () throws -> Void) {
        message = ""
        do { try action() }
        catch { report(error) }
    }
}
