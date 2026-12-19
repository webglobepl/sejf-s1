import CryptoKit
import SwiftUI

extension View {
    @ViewBuilder func privateText() -> some View {
        if #available(iOS 18.0, *) {
            self.writingToolsBehavior(.disabled).autocorrectionDisabled()
        } else {
            self.autocorrectionDisabled()
        }
    }
}

struct SecretField: View {
    let title: LocalizedStringKey
    @Binding var text: String
    let kind: SecretKind
    @State private var visible = false

    var body: some View {
        HStack {
            Group {
                if visible {
                    TextField(title, text: $text)
                        .autocorrectionDisabled()
                } else {
                    SecureField(title, text: $text)
                }
            }
            .keyboardType(kind == .pin ? .numberPad : .default)
            .textContentType(nil)
            .textInputAutocapitalization(.never)
            .privateText()
            Button { visible.toggle() } label: {
                Image(systemName: visible ? "eye.slash" : "eye")
                    .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(visible ? Text("Hide") : Text("Show"))
        }
        .onChange(of: text) { _, value in
            if kind == .pin {
                let digits = String(value.filter { ("0"..."9").contains($0) }.prefix(32))
                if digits != value { text = digits }
            } else if value.count > 256 {
                text = String(value.prefix(256))
            }
        }
    }
}

enum SecretThrottle {
    static func delay() -> TimeInterval {
        let defaults = UserDefaults.standard
        let failures = defaults.integer(forKey: "secretFailures")
        guard failures >= 5 else { return 0 }
        let wait = min(30 * pow(2, Double(min(failures - 5, 7))), 3600)
        return max(0, defaults.double(forKey: "secretFailedAt") + wait - Date().timeIntervalSince1970)
    }

    static func failed() {
        let defaults = UserDefaults.standard
        defaults.set(defaults.integer(forKey: "secretFailures") + 1, forKey: "secretFailures")
        defaults.set(Date().timeIntervalSince1970, forKey: "secretFailedAt")
    }

    static func succeeded() {
        UserDefaults.standard.removeObject(forKey: "secretFailures")
        UserDefaults.standard.removeObject(forKey: "secretFailedAt")
    }
}

struct SecretUnlock: View {
    let box: SecretBox
    let folder: URL
    let opened: (Vault) -> Void
    let cancel: () -> Void
    @State private var text = ""
    @State private var checking = false
    @State private var error: String?
    @State private var resetting = false
    @FocusState private var focused: Bool

    var body: some View {
        VStack(spacing: 12) {
            Text(LocalizedStringKey(box.kind == .pin ? "Enter the vault PIN" : "Enter the vault password"))
            SecretField(title: LocalizedStringKey(box.kind == .pin ? "PIN" : "Password"), text: $text, kind: box.kind)
                .focused($focused)
                .padding(12)
                .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 10))
                .onSubmit(submit)
            HStack(spacing: 24) {
                Button("Cancel", role: .cancel, action: cancel)
                Button("Open", action: submit).bold().disabled(checking || text.isEmpty)
            }
            if let error { Text(error).foregroundStyle(.red) }
            VStack(spacing: 2) {
                Text(LocalizedStringKey(box.kind == .pin ? "Forgot the PIN?" : "Forgot the password?"))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                Button("Create a new vault") { resetting = true }
                    .font(.footnote.weight(.semibold))
            }
            .padding(.top, 20)
        }
        .onAppear { focused = true }
        .alert("Create a new vault?", isPresented: $resetting) {
            Button("Delete and create", role: .destructive) {
                do {
                    try Keychain.reset()
                    cancel()
                } catch {
                    self.error = String(localized: "Could not delete the old vault.")
                }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("All encrypted files and notes in this vault will be deleted. Without the old key they cannot be recovered.")
        }
    }

    private func submit() {
        guard !text.isEmpty, !checking else { return }
        let wait = SecretThrottle.delay()
        guard wait <= 0 else {
            error = String(localized: "Too many attempts. Try again in \(Int(wait.rounded(.up))) s.")
            return
        }
        let secret = text
        text = ""
        checking = true
        error = nil
        let box = box
        Task {
            defer { checking = false }
            do {
                let key = try await Task.detached(priority: .userInitiated) { try box.open(secret) }.value
                SecretThrottle.succeeded()
                opened(Vault(folder: folder, key: key))
            } catch is WrongSecret {
                SecretThrottle.failed()
                let wait = SecretThrottle.delay()
                error = wait > 0 ? String(localized: "Too many attempts. Try again in \(Int(wait.rounded(.up))) s.")
                    : (box.kind == .pin ? String(localized: "Wrong PIN.") : String(localized: "Wrong password."))
            } catch {
                self.error = String(localized: "Could not open the vault. Make sure this iPhone has a passcode.")
            }
        }
    }
}

struct SettingsView: View {
    let vault: Vault
    @Binding var secret: SecretBox?
    @Environment(\.dismiss) private var dismiss
    @State private var message: String?
    @State private var kind = Keychain.secretKind

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    LabeledContent {
                        EmptyView()
                    } label: {
                        Label(LocalizedStringKey(kind == .pin ? "PIN is on" : kind == .password ? "Password is on" : "Off (passcode only)"),
                              systemImage: "key.fill")
                    }
                    if let kind {
                        NavigationLink("Change PIN or password") {
                            SecretForm(vault: vault, mode: .change, kind: kind, secret: $secret, done: finished)
                        }
                        NavigationLink {
                            SecretForm(vault: vault, mode: .remove, kind: kind, secret: $secret, done: finished)
                        } label: {
                            Text("Turn off PIN or password").foregroundStyle(.red)
                        }
                    } else {
                        NavigationLink("Set PIN") {
                            SecretForm(vault: vault, mode: .set, kind: .pin, secret: $secret, done: finished)
                        }
                        NavigationLink("Set password") {
                            SecretForm(vault: vault, mode: .set, kind: .password, secret: $secret, done: finished)
                        }
                    }
                } header: {
                    Text("Vault PIN or password")
                } footer: {
                    Text("The vault opens only after you unlock the iPhone and enter this code. If you forget it, the contents of the vault cannot be recovered.")
                }
                if let message {
                    Section { Text(message) }
                }
            }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
        }
    }

    private func finished(_ text: String) {
        kind = Keychain.secretKind
        message = text
    }
}

struct SecretForm: View {
    enum Mode { case set, change, remove }

    let vault: Vault
    let mode: Mode
    let oldKind: SecretKind
    @Binding var secret: SecretBox?
    let done: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var kind: SecretKind
    @State private var current = ""
    @State private var next = ""
    @State private var repeated = ""
    @State private var error: String?
    @State private var saving = false

    init(vault: Vault, mode: Mode, kind: SecretKind, secret: Binding<SecretBox?>, done: @escaping (String) -> Void) {
        self.vault = vault
        self.mode = mode
        oldKind = kind
        _secret = secret
        self.done = done
        _kind = State(initialValue: kind)
    }

    private var needsCurrent: Bool { mode != .set && secret != nil }
    private var needsNew: Bool { mode != .remove }

    var body: some View {
        Form {
            if needsCurrent {
                Section(LocalizedStringKey(oldKind == .pin ? "Current PIN" : "Current password")) {
                    SecretField(title: LocalizedStringKey(oldKind == .pin ? "Current PIN" : "Current password"), text: $current, kind: oldKind)
                }
            }
            if needsNew {
                if mode == .change {
                    Picker("Type", selection: $kind) {
                        Text("PIN").tag(SecretKind.pin)
                        Text("Password").tag(SecretKind.password)
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: kind) { _, _ in next = ""; repeated = "" }
                }
                Section {
                    SecretField(title: LocalizedStringKey(kind == .pin ? "New PIN" : "New password"), text: $next, kind: kind)
                    SecretField(title: "Repeat", text: $repeated, kind: kind)
                } header: {
                    Text(LocalizedStringKey(kind == .pin ? "New PIN" : "New password"))
                } footer: {
                    Text(LocalizedStringKey(kind == .pin ? "At least 6 digits." : "At least 8 characters."))
                    + Text(verbatim: " ")
                    + Text("The vault opens only after you unlock the iPhone and enter this code. If you forget it, the contents of the vault cannot be recovered.")
                }
            }
            if let error {
                Section { Text(error).foregroundStyle(.red) }
            }
        }
        .navigationTitle(LocalizedStringKey(mode == .set ? (kind == .pin ? "Set PIN" : "Set password")
                                             : mode == .change ? "Change PIN or password" : "Turn off PIN or password"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) {
                Button(LocalizedStringKey(mode == .remove ? "Turn off" : "Save"), action: save).disabled(saving)
            }
        }
    }

    private func save() {
        error = nil
        if needsNew {
            guard kind.accepts(next) else {
                error = kind == .pin ? String(localized: "At least 6 digits.") : String(localized: "At least 8 characters.")
                return
            }
            guard next == repeated else {
                error = String(localized: "The codes do not match.")
                return
            }
        }
        saving = true
        let vault = vault
        let active = secret
        let current = current
        let next = needsNew ? next : nil
        let kind = needsNew ? kind : nil
        Task {
            defer { saving = false }
            if let active {
                let valid = await Task.detached(priority: .userInitiated) { () -> Bool in
                    guard let key = try? active.open(current) else { return false }
                    return key.withUnsafeBytes { Data($0) } == vault.key.withUnsafeBytes { Data($0) }
                }.value
                guard valid else {
                    error = active.kind == .pin ? String(localized: "Wrong PIN.") : String(localized: "Wrong password.")
                    return
                }
            }
            do {
                let box = try await Keychain.protect(vault, kind: kind, secret: next)
                secret = box
                done(box == nil ? String(localized: "Turned off. The vault opens with the iPhone passcode only.")
                     : String(localized: "Saved. From now on the vault also asks for this code."))
                dismiss()
            } catch {
                self.error = String(localized: "Could not save the change.")
            }
        }
    }
}
