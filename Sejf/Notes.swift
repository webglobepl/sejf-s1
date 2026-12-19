import SwiftUI

struct NotesSection: View {
    let vault: Vault
    @State private var notes: [Vault.Note] = []
    @State private var editing: Vault.Note?
    @State private var removing: Vault.Note?
    @State private var error = ""
    @Environment(\.scenePhase) private var phase

    var body: some View {
        Section("Notes (\(notes.count))") {
            Button("New note", systemImage: "square.and.pencil") { editing = Vault.Note() }
            ForEach(notes) { note in
                Button {
                    editing = note
                } label: {
                    HStack {
                        Image(systemName: "note.text").foregroundStyle(.teal)
                        Text(note.label).lineLimit(1)
                        Spacer()
                        Text(note.modified, format: .dateTime.day().month().hour().minute())
                            .font(.caption).foregroundStyle(.secondary)
                    }.contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .swipeActions {
                    Button("Delete", systemImage: "trash", role: .destructive) { removing = note }
                }
            }
            if !error.isEmpty { Text(error).font(.footnote).foregroundStyle(.red) }
        }
        .onAppear { reload() }
        .onChange(of: phase) { _, value in if value != .active { removing = nil } }
        .sheet(item: $editing, onDismiss: reload) { note in
            NoteEditor(vault: vault, initial: note)
        }
        .alert("Delete this note from the vault?", isPresented: Binding(
            get: { removing != nil }, set: { if !$0 { removing = nil } }
        ), presenting: removing) { note in
            Button("Delete", role: .destructive) {
                do {
                    try vault.deleteNote(note.id)
                    reload()
                } catch { self.error = String(localized: "Could not delete the note.") }
            }
            Button("Cancel", role: .cancel) {}
        } message: { note in Text(note.label) }
    }

    private func reload() {
        do {
            notes = try vault.notes()
            error = ""
        } catch { self.error = String(localized: "Could not read the notes.") }
    }
}

struct NoteEditor: View {
    let vault: Vault
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase
    @State private var draft: Vault.Note
    @State private var saved: Vault.Note
    @State private var failed = false
    @FocusState private var titleFocused: Bool
    @FocusState private var bodyFocused: Bool

    init(vault: Vault, initial: Vault.Note) {
        self.vault = vault
        _draft = State(initialValue: initial)
        _saved = State(initialValue: initial)
    }

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                TextField("Title", text: $draft.title)
                    .privateText()
                    .font(.title2.bold()).focused($titleFocused)
                    .submitLabel(.next).onSubmit { bodyFocused = true }
                Divider()
                TextEditor(text: $draft.text)
                    .privateText()
                    .focused($bodyFocused)
                    .accessibilityLabel(Text("Note text"))
                    .overlay(alignment: .topLeading) {
                        if draft.text.isEmpty {
                            Text("Start writing…").foregroundStyle(.secondary)
                                .padding(.top, 8).padding(.leading, 5).allowsHitTesting(false)
                        }
                    }
                if failed {
                    Text("Changes were not saved. Check free space and try again.").foregroundStyle(.red)
                } else if draft.isEmpty && !saved.isEmpty {
                    Text("An empty note does not replace saved text. To delete a note, swipe left on it in the list.")
                } else if !saved.isEmpty && draft == saved {
                    Label("Saved in the vault", systemImage: "lock.fill").font(.footnote).foregroundStyle(.secondary)
                }
            }
            .padding()
            .autocorrectionDisabled()
            .navigationTitle("Note")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        save()
                        if !failed { dismiss() }
                    }
                }
            }
        }
        .opacity(phase == .active ? 1 : 0)
        .interactiveDismissDisabled(draft != saved)
        .onAppear { if draft.isEmpty { titleFocused = true } }
        .onChange(of: phase) { _, value in if value != .active { save() } }
        .task(id: draft) {
            do {
                try await Task.sleep(for: .milliseconds(350))
                save()
            } catch {}
        }
    }

    private func save() {
        guard draft != saved, !draft.isEmpty else { failed = false; return }
        do {
            var next = draft
            next.modified = Date()
            try vault.saveNote(next)
            saved = next
            draft = next
            failed = false
        } catch { failed = true }
    }
}
