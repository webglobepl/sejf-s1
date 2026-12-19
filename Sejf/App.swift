import QuickLook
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
    @State private var incoming: URL?

    var body: some View {
        ZStack {
            if let vault {
                Contents(vault: vault, incoming: $incoming) { lock() }
                    .opacity(phase == .active ? 1 : 0)
            } else {
                VStack(spacing: 24) {
                    Image("Logo").resizable().scaledToFit().frame(width: 112, height: 112)
                        .clipShape(RoundedRectangle(cornerRadius: 25, style: .continuous))
                        .accessibilityHidden(true)
                    Text("Sejf S1").font(.largeTitle.bold())
                    if incoming != nil {
                        Text("Odblokuj sejf, aby dodać plik.").font(.callout)
                    }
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
        .onOpenURL { url in
            guard url.isFileURL, !url.hasDirectoryPath else { return }
            incoming = url
        }
        .onChange(of: phase) { _, value in
            if value == .background { lock() }
        }
    }

    private func lock() {
        incoming = nil
        Inbox.clear()
        session = UUID()
        vault = nil
        failed = false
    }
}

struct Export: Transferable, Identifiable {
    var id: URL { url }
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

struct FilePreview: UIViewControllerRepresentable {
    let url: URL

    final class Source: NSObject, QLPreviewControllerDataSource {
        let url: URL
        init(_ url: URL) { self.url = url }
        func numberOfPreviewItems(in controller: QLPreviewController) -> Int { 1 }
        func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
            url as NSURL
        }
    }

    func makeCoordinator() -> Source { Source(url) }

    func makeUIViewController(context: Context) -> QLPreviewController {
        let controller = QLPreviewController()
        controller.dataSource = context.coordinator
        return controller
    }

    func updateUIViewController(_ controller: QLPreviewController, context: Context) {}
}

struct PreviewSheet: View {
    let item: Export
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(item.url.lastPathComponent).font(.headline).lineLimit(1).truncationMode(.middle)
                Spacer()
                Button("Zamknij") { dismiss() }
            }.padding()
            Divider()
            if QLPreviewController.canPreview(item.url as NSURL) {
                FilePreview(url: item.url)
            } else {
                ContentUnavailableView("Podgląd niedostępny", systemImage: "doc.questionmark",
                                       description: Text("iOS nie obsługuje podglądu tego formatu."))
            }
        }
        .opacity(phase == .active ? 1 : 0)
        .onChange(of: phase) { _, value in
            if value == .background { item.remove(); dismiss() }
        }
        .onDisappear { item.remove() }
    }
}

enum Inbox {
    static var folders: [URL] {
        let home = URL(fileURLWithPath: NSHomeDirectory()).resolvingSymlinksInPath()
        return [home.appendingPathComponent("Documents/Inbox"), home.appendingPathComponent("tmp/Inbox")]
    }

    static func contains(_ url: URL) -> Bool {
        let path = url.resolvingSymlinksInPath().path
        return folders.contains { path.hasPrefix($0.path + "/") }
    }

    static func discard(_ url: URL) {
        if contains(url) { try? FileManager.default.removeItem(at: url) }
    }

    static func clear() {
        for folder in folders { try? FileManager.default.removeItem(at: folder) }
    }
}

struct Contents: View {
    let vault: Vault
    @Binding var incoming: URL?
    let lock: () -> Void
    @State private var entries: [Vault.Entry] = []
    @State private var importing = false
    @State private var selectedSource: URL?
    @State private var copyOnly = false
    @State private var exporting = false
    @State private var document: Export?
    @State private var preview: Export?
    @State private var previewing = false
    @State private var pending: Vault.Entry?
    @State private var message = ""
    @State private var loaded = false
    @State private var worker: Task<Void, Never>?
    @State private var progress: Double?
    @State private var moving: URL?
    @State private var cancelling = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    if worker != nil {
                        if let progress {
                            if progress == 0 {
                                ProgressView("Sprawdzanie pliku…")
                            } else {
                                ProgressView(progress < 0.5 ? "Szyfrowanie…" : "Sprawdzanie kopii…", value: progress)
                            }
                        } else {
                            ProgressView(previewing ? "Otwieranie podglądu…" : "Przygotowywanie eksportu…")
                        }
                        Button(cancelling ? "Anulowanie…" : "Anuluj", role: .cancel) {
                            cancelling = true
                            worker?.cancel()
                        }.disabled(cancelling)
                    } else if moving != nil {
                        ProgressView("iOS przenosi oryginał do kosza…")
                        Text("Kopia jest już w sejfie. Możesz ją otworzyć.").font(.footnote)
                    } else {
                        Button("Przenieś do sejfu", systemImage: "lock.doc.fill") { importing = true }
                            .disabled(!loaded)
                    }
                    if !message.isEmpty { Text(message).font(.callout) }
                } footer: {
                    Text("Po sprawdzeniu pliku Sejf przeniesie oryginał do kosza. Zachowaj bezpieczną kopię poza sejfem. Usunięcie aplikacji lub wyłączenie kodu iPhone’a grozi utratą danych.")
                }
                NotesSection(vault: vault).disabled(worker != nil)
                Section("Zaszyfrowane kopie (\(entries.count))") {
                    ForEach(entries) { entry in
                        HStack {
                            Button {
                                prepareFile(entry, forPreview: true)
                            } label: {
                                Label(entry.name, systemImage: "doc.fill")
                                    .foregroundStyle(.primary)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityHint("Otwiera podgląd w sejfie")
                            Menu {
                                Button("Eksportuj bez szyfrowania", systemImage: "square.and.arrow.up") {
                                    prepareFile(entry, forPreview: false)
                                }
                                Button("Usuń z sejfu", systemImage: "trash", role: .destructive) { pending = entry }
                                    .disabled(moving == entry.id)
                            } label: {
                                Image(systemName: "ellipsis.circle").frame(width: 44, height: 44)
                            }
                            .buttonStyle(.borderless)
                            .accessibilityLabel("Opcje pliku \(entry.name)")
                        }
                    }
                }.disabled(worker != nil)
            }
            .navigationTitle("Sejf S1")
            .toolbar { Button("Zablokuj", systemImage: "lock.fill", action: lock) }
            .onAppear { attempt { try reload() } }
            .onChange(of: incoming, initial: true) { _, url in
                guard let url else { return }
                incoming = nil
                guard selectedSource == nil, worker == nil, moving == nil else {
                    Inbox.discard(url)
                    message = "Trwa inna operacja. Otwórz plik ponownie po jej zakończeniu."
                    return
                }
                let path = url.resolvingSymlinksInPath().path
                let home = URL(fileURLWithPath: NSHomeDirectory()).resolvingSymlinksInPath().path
                if path.hasPrefix(home + "/") {
                    guard Inbox.contains(url) else {
                        message = "Wybierz oryginał przez „Przenieś do sejfu”."
                        return
                    }
                    copyOnly = true
                } else {
                    let scoped = url.startAccessingSecurityScopedResource()
                    defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                    copyOnly = !scoped || !FileManager.default.isWritableFile(atPath: url.path)
                }
                selectedSource = url
            }
            .onDisappear {
                worker?.cancel()
                preview?.remove()
                clearExport()
            }
            .sheet(item: $preview) { item in PreviewSheet(item: item) }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.data]) { result in
                copyOnly = false
                attempt { selectedSource = try result.get() }
            }
            .alert(copyOnly ? "Skopiować plik do sejfu?" : "Przenieść plik do sejfu?", isPresented: Binding(
                get: { selectedSource != nil }, set: { if !$0 { selectedSource = nil } }
            ), presenting: selectedSource) { url in
                if !copyOnly {
                    Button("Przenieś", role: .destructive) { importFile(url, move: true) }
                }
                Button("Tylko skopiuj") { importFile(url, move: false) }
                Button("Anuluj", role: .cancel) { Inbox.discard(url) }
            } message: { url in
                Text(copyOnly ? "„\(url.lastPathComponent)”\niOS przekazał kopię lub dostęp tylko do odczytu. Oryginał pozostanie na miejscu." : "„\(url.lastPathComponent)”\nPo sprawdzeniu zawartości oryginał trafi do kosza, również gdy identyczny plik jest już w sejfie. Usunięcie z iCloud Drive obejmie wszystkie urządzenia. Sejf nie ma kopii zapasowej.")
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

    private func importFile(_ url: URL, move: Bool) {
        message = ""
        progress = 0
        cancelling = false
        let vault = vault
        let update: @MainActor @Sendable (Double) -> Void = { value in
            if worker != nil { progress = value }
        }
        worker = Task {
            defer { worker = nil; progress = nil; cancelling = false; Inbox.discard(url) }
            let job = Task.detached(priority: .userInitiated) {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                var last = 0.0
                return try vault.store(url) { value in
                    if value - last >= 0.01 {
                        last = value
                        Task { @MainActor in update(value) }
                    }
                }
            }
            do {
                let stored = try await withTaskCancellationHandler {
                    try await job.value
                } onCancel: { job.cancel() }
                try reload()
                let saved = stored.duplicate ? "Ten plik już jest w sejfie jako „\(stored.entry.name)”. " : "Zapisano w sejfie. "
                guard move, !Task.isCancelled else {
                    message = saved + "Oryginał pozostał na miejscu."
                    return
                }
                moveOriginal(url, stored: stored, saved: saved)
            } catch { report(error) }
        }
    }

    private func moveOriginal(_ url: URL, stored: Vault.ImportResult, saved: String) {
        moving = stored.entry.id
        let request = Task.detached(priority: .userInitiated) {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            return Vault.trashOriginal(stored)
        }
        Task {
            let status = await request.value
            moving = nil
            switch status {
            case .moved:
                message = saved + "Oryginał przeniesiono do kosza. Może być widoczny w Ostatnio usuniętych."
            case .retained:
                message = saved + "Nie przeniesiono oryginału do kosza. Sprawdź go w Plikach."
            }
        }
    }

    private func prepareFile(_ entry: Vault.Entry, forPreview: Bool) {
        cancelling = false
        previewing = forPreview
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
                if forPreview {
                    preview = item
                } else {
                    document = item
                    exporting = true
                }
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
        if case Vault.Failure.nameConflict = error {
            message = "W sejfie jest inny plik o tej nazwie. Zmień nazwę w Plikach i spróbuj ponownie. Oryginał pozostał na miejscu."
        } else if error is CancellationError {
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
