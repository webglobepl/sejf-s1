import SwiftUI
import UniformTypeIdentifiers

@main
struct SejfApp: App {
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

struct Export: FileDocument {
    static var readableContentTypes: [UTType] { [.data] }
    let bytes: Data
    init(_ bytes: Data) { self.bytes = bytes }
    init(configuration: ReadConfiguration) throws { throw Vault.Failure.invalid }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: bytes)
    }
}

struct Contents: View {
    let vault: Vault
    let lock: () -> Void
    @State private var entries: [Vault.Entry] = []
    @State private var importing = false
    @State private var exporting = false
    @State private var document: Export?
    @State private var filename = ""
    @State private var pending: Vault.Entry?
    @State private var message = ""
    @State private var loaded = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button("Dodaj plik", systemImage: "plus.circle.fill") { importing = true }
                        .disabled(!loaded)
                } footer: {
                    Text("Do 25 MiB. Oryginał pozostaje w Plikach. Zachowaj bezpieczną kopię poza sejfem. Usunięcie aplikacji lub wyłączenie kodu iPhone’a grozi utratą danych.")
                }
                Section("Zaszyfrowane kopie (\(entries.count))") {
                    ForEach(entries) { entry in
                        Menu {
                            Button("Eksportuj bez szyfrowania", systemImage: "square.and.arrow.up") {
                                attempt {
                                    document = Export(try vault.read(entry.id))
                                    filename = entry.name
                                    exporting = true
                                }
                            }
                            Button("Usuń z sejfu", systemImage: "trash", role: .destructive) { pending = entry }
                        } label: {
                            Label(entry.name, systemImage: "doc.fill").foregroundStyle(.primary)
                        }
                    }
                }
                if !message.isEmpty { Text(message).font(.callout) }
            }
            .navigationTitle("Sejf S1")
            .toolbar { Button("Zablokuj", systemImage: "lock.fill", action: lock) }
            .onAppear { attempt { try reload() } }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.data]) { result in
                attempt {
                    let url = try result.get()
                    let scoped = url.startAccessingSecurityScopedResource()
                    defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                    try vault.store(url)
                    try reload()
                    message = "Kopia zaszyfrowana i sprawdzona. Oryginał pozostał na miejscu."
                }
            }
            .fileExporter(isPresented: $exporting, document: document, contentType: .data,
                          defaultFilename: filename) { result in
                attempt { _ = try result.get() }
            }
            .onChange(of: exporting) { _, visible in
                if !visible { document = nil; filename = "" }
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

    private func reload() throws {
        loaded = false
        entries = try vault.entries()
        loaded = true
    }

    private func attempt(_ action: () throws -> Void) {
        message = ""
        do { try action() }
        catch Vault.Failure.oversized { message = "Plik przekracza limit 25 MiB." }
        catch { message = "Operacja nie powiodła się. Zachowaj oryginał." }
    }
}
