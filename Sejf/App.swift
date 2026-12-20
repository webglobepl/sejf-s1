import Photos
import PhotosUI
import QuickLook
import SwiftUI
import UniformTypeIdentifiers

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     shouldAllowExtensionPointIdentifier extensionPointIdentifier: UIApplication.ExtensionPointIdentifier) -> Bool {
        extensionPointIdentifier != .keyboard
    }
}

@main
struct SejfApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    init() {
        try? FileManager.default.removeItem(at: Export.root)
        Inbox.clear(olderThan: 600)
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
    @State private var secret: SecretBox?
    @State private var asking: (box: SecretBox, folder: URL)?
    @State private var keyLost = false
    @State private var resetting = false
    @State private var copied: Int?

    var body: some View {
        ZStack {
            if let vault {
                Contents(vault: vault, secret: $secret, incoming: $incoming) { lock() }
                    .opacity(phase == .active ? 1 : 0)
            } else {
                VStack(spacing: 24) {
                    Image("Logo").resizable().scaledToFit().frame(width: 112, height: 112)
                        .clipShape(RoundedRectangle(cornerRadius: 25, style: .continuous))
                        .accessibilityHidden(true)
                    Text(verbatim: "Sejf S1").font(.largeTitle.bold())
                    if incoming != nil {
                        Text("Unlock the vault to add the file.").font(.callout)
                    }
                    if let asking {
                        SecretUnlock(box: asking.box, folder: asking.folder) { opened in
                            secret = asking.box
                            self.asking = nil
                            vault = opened
                        } cancel: {
                            self.asking = nil
                        }
                    } else {
                        Button("Unlock") {
                            busy = true
                            failed = false
                            keyLost = false
                            let token = session
                            Task {
                                defer { busy = false }
                                do {
                                    let result = try await unlock()
                                    guard session == token else { return }
                                    switch result {
                                    case let .opened(opened, box):
                                        secret = box
                                        vault = opened
                                    case let .needsSecret(box, folder):
                                        asking = (box, folder)
                                    }
                                } catch UnlockFailure.keyLost {
                                    keyLost = true
                                } catch { failed = true }
                            }
                        }.buttonStyle(.borderedProminent).disabled(busy)
                    }
                    if failed { Text("Could not open the vault. Make sure this iPhone has a passcode.") }
                    if keyLost {
                        Text("The vault key is no longer available, for example because the iPhone passcode was turned off. The encrypted data cannot be recovered.")
                        Button("Create a new vault", role: .destructive) { resetting = true }
                    }
                    Text("Unlock with biometrics or the iPhone passcode.\nData stays only on this device, without backup.")
                        .font(.footnote).foregroundStyle(.secondary)
                    Text(verbatim: "Maciej Malinowski - webglobe.pl").font(.caption).foregroundStyle(.secondary)
                }.padding().multilineTextAlignment(.center)
            }
        }
        .tint(.teal)
        .alert("Create a new vault?", isPresented: $resetting) {
            Button("Delete and create", role: .destructive) {
                do {
                    try Keychain.reset()
                    keyLost = false
                } catch { failed = true }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("All encrypted files and notes in this vault will be deleted. Without the old key they cannot be recovered.")
        }
        .onReceive(NotificationCenter.default.publisher(for: UIPasteboard.changedNotification)) { _ in
            let board = UIPasteboard.general
            guard vault != nil, phase == .active, board.changeCount != copied else { return }
            let items = board.items
            board.setItems(items, options: [.localOnly: true, .expirationDate: Date().addingTimeInterval(600)])
            copied = board.changeCount
        }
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
        secret = nil
        asking = nil
        failed = false
        resetting = false
        if let copied, UIPasteboard.general.changeCount == copied {
            UIPasteboard.general.items = []
        }
        copied = nil
    }
}

struct PickedMedia: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(importedContentType: .item) { received in
            let folder = URL(fileURLWithPath: NSHomeDirectory()).appendingPathComponent("tmp/Inbox")
                .appendingPathComponent(UUID().uuidString)
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            let target = folder.appendingPathComponent(received.file.lastPathComponent)
            try FileManager.default.copyItem(at: received.file, to: target)
            return PickedMedia(url: target)
        }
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
                Button("Close") { dismiss() }
            }.padding()
            Divider()
            if QLPreviewController.canPreview(item.url as NSURL) {
                FilePreview(url: item.url)
            } else {
                ContentUnavailableView("Preview unavailable", systemImage: "doc.questionmark",
                                       description: Text("iOS cannot preview this format."))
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

    static func clear(olderThan age: TimeInterval) {
        let manager = FileManager.default
        for folder in folders {
            guard let files = try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.creationDateKey]) else { continue }
            for file in files {
                let created = (try? file.resourceValues(forKeys: [.creationDateKey]).creationDate) ?? .distantPast
                if Date().timeIntervalSince(created) > age { try? manager.removeItem(at: file) }
            }
        }
    }
}

struct Contents: View {
    let vault: Vault
    @Binding var secret: SecretBox?
    @Binding var incoming: URL?
    let lock: () -> Void
    @Environment(\.scenePhase) private var phase
    @State private var entries: [Vault.Entry] = []
    @State private var damaged: [URL] = []
    @State private var removingDamaged: URL?
    @State private var settings = false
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
    @State private var choosingSource = false
    @State private var pickingPhoto = false
    @State private var photoItem: PhotosPickerItem?
    @State private var photoAsset: String?
    @State private var fetchingPhoto = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    if worker != nil {
                        if let progress {
                            if progress == 0 {
                                ProgressView("Checking the file…")
                            } else {
                                ProgressView(progress < 0.5 ? String(localized: "Encrypting…") : String(localized: "Verifying the copy…"),
                                             value: progress)
                            }
                        } else {
                            ProgressView(previewing ? String(localized: "Opening preview…") : String(localized: "Preparing export…"))
                        }
                        Button(cancelling ? String(localized: "Cancelling…") : String(localized: "Cancel"), role: .cancel) {
                            cancelling = true
                            worker?.cancel()
                        }.disabled(cancelling)
                    } else if fetchingPhoto {
                        ProgressView("Loading from Photos…")
                    } else if moving != nil {
                        ProgressView("iOS is moving the original to the trash…")
                        Text("The copy is already in the vault. You can open it.").font(.footnote)
                    } else {
                        Button("Move to Vault", systemImage: "lock.doc.fill") { choosingSource = true }
                            .disabled(!loaded)
                    }
                    if !message.isEmpty { Text(message).font(.callout) }
                } footer: {
                    Text("After verifying the file, Sejf moves the original to the trash. Keep a safe copy outside the vault. Deleting the app or turning off the iPhone passcode may cause data loss.")
                }
                NotesSection(vault: vault).disabled(worker != nil)
                Section("Encrypted copies (\(entries.count))") {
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
                            .accessibilityHint(Text("Opens a preview inside the vault"))
                            Menu {
                                Button("Export without encryption", systemImage: "square.and.arrow.up") {
                                    prepareFile(entry, forPreview: false)
                                }
                                Button("Remove from vault", systemImage: "trash", role: .destructive) { pending = entry }
                                    .disabled(moving == entry.id)
                            } label: {
                                Image(systemName: "ellipsis.circle").frame(width: 44, height: 44)
                            }
                            .buttonStyle(.borderless)
                            .accessibilityLabel(Text("Options for \(entry.name)"))
                        }
                    }
                }.disabled(worker != nil)
                damagedSection
            }
            .modifier(Extras(contents: self))
            .navigationTitle(Text(verbatim: "Sejf S1"))
            .toolbar {
                Button("Settings", systemImage: "gearshape") { settings = true }.disabled(worker != nil)
                Button("Lock", systemImage: "lock.fill", action: lock)
            }
            .onAppear { attempt { try reload() } }
            .onChange(of: incoming, initial: true) { _, url in
                guard let url else { return }
                incoming = nil
                photoAsset = nil
                guard selectedSource == nil, worker == nil, moving == nil else {
                    Inbox.discard(url)
                    message = String(localized: "Another operation is in progress. Open the file again when it finishes.")
                    return
                }
                let path = url.resolvingSymlinksInPath().path
                let home = URL(fileURLWithPath: NSHomeDirectory()).resolvingSymlinksInPath().path
                if path.hasPrefix(home + "/") {
                    guard Inbox.contains(url) else {
                        message = String(localized: "Choose the original with “Move to Vault”.")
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
                photoAsset = nil
                attempt { selectedSource = try result.get() }
            }
            .alert(copyOnly ? String(localized: "Copy the file to the vault?") : photoAsset != nil ? String(localized: "Move the photo to the vault?") : String(localized: "Move the file to the vault?"), isPresented: Binding(
                get: { selectedSource != nil }, set: { if !$0 { selectedSource = nil } }
            ), presenting: selectedSource) { url in
                if !copyOnly {
                    Button("Move", role: .destructive) { importFile(url, move: true) }
                }
                Button("Copy only") { importFile(url, move: false) }
                Button("Cancel", role: .cancel) { Inbox.discard(url); photoAsset = nil }
            } message: { url in
                Text(photoAsset != nil ? String(localized: "“\(url.lastPathComponent)”\nAfter the contents are verified, iOS asks you to delete the photo from your library. It stays in Recently Deleted for 30 days and is removed from iCloud Photos on all devices. The vault has no backup.") : copyOnly ? String(localized: "“\(url.lastPathComponent)”\niOS provided a copy or read-only access. The original stays where it is.") : String(localized: "“\(url.lastPathComponent)”\nAfter the contents are verified, the original goes to the trash, even if an identical file is already in the vault. Deleting from iCloud Drive affects all devices. The vault has no backup."))
            }
            .fileExporter(isPresented: $exporting, item: document, contentTypes: [.data],
                          defaultFilename: document?.url.lastPathComponent) { result in
                clearExport()
                attempt { _ = try result.get() }
            } onCancellation: {
                clearExport()
            }
            .alert("Remove the copy from the vault?", isPresented: Binding(
                get: { pending != nil }, set: { if !$0 { pending = nil } }
            ), presenting: pending) { entry in
                Button("Remove", role: .destructive) {
                    attempt { try FileManager.default.removeItem(at: entry.id); try reload() }
                }
                Button("Cancel", role: .cancel) {}
            } message: { entry in Text(entry.name) }
        }
    }

    @ViewBuilder private var damagedSection: some View {
        if !damaged.isEmpty {
            Section {
                ForEach(damaged, id: \.self) { url in
                    Button {
                        removingDamaged = url
                    } label: {
                        Label(LocalizedStringKey(url.pathExtension == "s1note" ? "Damaged note" : "Damaged file"),
                              systemImage: "exclamationmark.triangle.fill")
                            .foregroundStyle(.red)
                    }
                }
            } header: {
                Text("Damaged items (\(damaged.count))")
            } footer: {
                Text("These items could not be decrypted. They may be corrupted or were not created with this vault key.")
            }.disabled(worker != nil)
        }
    }

    private struct Extras: ViewModifier {
        let contents: Contents

        func body(content: Content) -> some View {
            contents.extras(content)
        }
    }

    fileprivate func extras<V: View>(_ content: V) -> some View {
        content
            .sheet(isPresented: $settings) { SettingsView(vault: vault, secret: $secret) }
            .confirmationDialog("Move to Vault", isPresented: $choosingSource, titleVisibility: .visible) {
                Button("File") { importing = true }
                Button("Photo or video") { pickingPhoto = true }
                Button("Cancel", role: .cancel) {}
            } message: {
                Text("What do you want to add?")
            }
            .photosPicker(isPresented: $pickingPhoto, selection: $photoItem, matching: .any(of: [.images, .videos]),
                          preferredItemEncoding: .current, photoLibrary: .shared())
            .onChange(of: photoItem) { _, item in
                guard let item else { return }
                photoItem = nil
                loadPhoto(item)
            }
            .onChange(of: phase) { _, value in
                guard value != .active else { return }
                if let url = selectedSource { Inbox.discard(url) }
                selectedSource = nil
                pending = nil
                removingDamaged = nil
                if exporting { exporting = false; clearExport() }
            }
            .alert("Remove the damaged item?", isPresented: Binding(
                get: { removingDamaged != nil }, set: { if !$0 { removingDamaged = nil } }
            ), presenting: removingDamaged) { url in
                Button("Remove", role: .destructive) {
                    attempt { try Vault.removeDamaged(url, in: vault.folder); try reload() }
                }
                Button("Cancel", role: .cancel) {}
            } message: { _ in
                Text("These items could not be decrypted. They may be corrupted or were not created with this vault key.")
            }
    }

    private func loadPhoto(_ item: PhotosPickerItem) {
        message = ""
        fetchingPhoto = true
        Task {
            defer { fetchingPhoto = false }
            do {
                guard let picked = try await item.loadTransferable(type: PickedMedia.self) else {
                    message = String(localized: "Could not load the photo.")
                    return
                }
                guard phase == .active else {
                    Inbox.discard(picked.url)
                    return
                }
                photoAsset = item.itemIdentifier
                copyOnly = item.itemIdentifier == nil
                selectedSource = picked.url
            } catch {
                message = String(localized: "Could not load the photo.")
            }
        }
    }

    private func deletePhoto(_ identifier: String, saved: String) {
        Task {
            let access = await PHPhotoLibrary.requestAuthorization(for: .readWrite)
            guard access == .authorized || access == .limited else {
                message = saved + " " + String(localized: "Sejf has no access to delete photos. Delete the original in Photos.")
                return
            }
            let assets = PHAsset.fetchAssets(withLocalIdentifiers: [identifier], options: nil)
            guard assets.count > 0 else {
                message = saved + " " + String(localized: "Sejf has no access to this photo. Delete the original in Photos.")
                return
            }
            do {
                try await PHPhotoLibrary.shared().performChanges { PHAssetChangeRequest.deleteAssets(assets) }
                message = saved + " " + String(localized: "The original is in Recently Deleted in Photos.")
            } catch {
                message = saved + " " + String(localized: "The original stays in Photos.")
            }
        }
    }

    private func importFile(_ url: URL, move: Bool) {
        message = ""
        let asset = photoAsset
        photoAsset = nil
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
                let saved = stored.duplicate ? String(localized: "This file is already in the vault as “\(stored.entry.name)”.") : String(localized: "Saved in the vault.")
                guard move, !Task.isCancelled else {
                    message = saved + " " + String(localized: "The original stays where it is.")
                    return
                }
                if let asset {
                    deletePhoto(asset, saved: saved)
                } else {
                    moveOriginal(url, stored: stored, saved: saved)
                }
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
                message = saved + " " + String(localized: "The original was moved to the trash. It may appear in Recently Deleted.")
            case .retained:
                message = saved + " " + String(localized: "The original was not moved to the trash. Check it in Files.")
            case .failed(let reason):
                message = saved + " " + String(localized: "iOS did not move the original to the trash: \(reason)")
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
        let listing = try vault.listing()
        entries = listing.entries
        damaged = listing.damaged + ((try? vault.noteListing().damaged) ?? [])
        loaded = true
    }

    private func report(_ error: Error) {
        if case Vault.Failure.nameConflict = error {
            message = String(localized: "The vault already has a different file with this name. Rename it in Files and try again. The original stays where it is.")
        } else if error is CancellationError {
            message = String(localized: "Cancelled.")
        } else if (error as? CocoaError)?.code == .fileWriteOutOfSpace {
            message = String(localized: "Not enough free space. Free up space and try again.")
        } else {
            message = String(localized: "The operation failed. Keep the original.")
        }
    }

    private func attempt(_ action: () throws -> Void) {
        message = ""
        do { try action() }
        catch { report(error) }
    }
}
