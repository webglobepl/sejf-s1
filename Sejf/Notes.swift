import SwiftUI

struct NotesSection: View {
    let vault: Vault
    @State private var notes: [Vault.Note] = []
    @State private var editing: Vault.Note?
    @State private var removing: Vault.Note?
    @State private var error = ""

    var body: some View {
        Section("Notatki (\(notes.count))") {
            Button("Nowa notatka", systemImage: "square.and.pencil") { editing = Vault.Note() }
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
                    Button("Usuń", systemImage: "trash", role: .destructive) { removing = note }
                }
            }
            if !error.isEmpty { Text(error).font(.footnote).foregroundStyle(.red) }
        }
        .onAppear { reload() }
        .sheet(item: $editing, onDismiss: reload) { note in
            NoteEditor(vault: vault, initial: note)
        }
        .alert("Usunąć notatkę z sejfu?", isPresented: Binding(
            get: { removing != nil }, set: { if !$0 { removing = nil } }
        ), presenting: removing) { note in
            Button("Usuń", role: .destructive) {
                do {
                    try vault.deleteNote(note.id)
                    reload()
                } catch { self.error = "Nie udało się usunąć notatki." }
            }
            Button("Anuluj", role: .cancel) {}
        } message: { note in Text(note.label) }
    }

    private func reload() {
        do {
            notes = try vault.notes()
            error = ""
        } catch { self.error = "Nie udało się odczytać notatek." }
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
                TextField("Tytuł", text: $draft.title)
                    .font(.title2.bold()).focused($titleFocused)
                    .submitLabel(.next).onSubmit { bodyFocused = true }
                Divider()
                TextEditor(text: $draft.text)
                    .focused($bodyFocused)
                    .accessibilityLabel("Treść notatki")
                    .overlay(alignment: .topLeading) {
                        if draft.text.isEmpty {
                            Text("Wpisz treść…").foregroundStyle(.secondary)
                                .padding(.top, 8).padding(.leading, 5).allowsHitTesting(false)
                        }
                    }
                if failed {
                    Text("Nie zapisano zmian. Sprawdź wolne miejsce i spróbuj ponownie.").foregroundStyle(.red)
                } else if draft.isEmpty && !saved.isEmpty {
                    Text("Pusta notatka nie zastąpi zapisanej treści. Aby usunąć notatkę, przesuń ją w lewo na liście.")
                } else if !saved.isEmpty && draft == saved {
                    Label("Zapisano w sejfie", systemImage: "lock.fill").font(.footnote).foregroundStyle(.secondary)
                }
            }
            .padding()
            .autocorrectionDisabled()
            .navigationTitle("Notatka")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Gotowe") {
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
