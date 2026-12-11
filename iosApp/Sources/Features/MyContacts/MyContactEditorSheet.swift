import Shared
import SwiftUI

/// The editor of `AppRoutes.MyContactEditor` over the shared `MyContactEditorViewModel`, a form sheet: a new contact
/// (`my_contacts_new`, its kind as chips, the rarer networks after `my_contacts_more`) or one of the list (its kind as
/// the title, `my_contacts_delete` under the field). The app's check of the value and ISU's own refusal show under the
/// field; a saved change closes the sheet, a failure before ISU answered says why over it and the form stays.
struct MyContactEditorSheet: View {
    let id: String?
    @Environment(\.dismiss) private var dismiss
    @Environment(AppRouter.self) private var router
    @State private var model = ObservableViewModel(MyContactEditorViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()

    var body: some View {
        let state = model.state
        let viewModel = model.viewModel
        NavigationStack {
            MyContactEditorForm(
                state: state,
                // The field reads the ViewModel's current value, which an edit changes at once, not the observed one.
                text: Binding(get: { viewModel.uiState.value.text }, set: { viewModel.onTextChanged(text: $0) }),
                pick: { viewModel.selectKind(kind: $0) },
                more: { viewModel.showMoreKinds() },
                delete: { viewModel.askDelete() },
                openIsu: {
                    messages.opened(router.open(AppRoutes.ItmoWeb(url: AppRoutes.MyContacts.shared.ISU_PAGE)))
                    dismiss()
                }
            )
            .navigationTitle(Text(verbatim: state.title.resolved))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(role: .cancel) { dismiss() } label: { Text(verbatim: AppStrings.string("common_cancel")) }
                }
                if state.oldKept {
                    ToolbarItem(placement: .confirmationAction) {
                        Button { dismiss() } label: { Text(verbatim: AppStrings.string("my_contacts_done")) }
                            .accessibilityIdentifier("my_contact_editor_save")
                    }
                } else if state.editable {
                    ToolbarItem(placement: .confirmationAction) {
                        Button { viewModel.save() } label: {
                            if state.saving { ProgressView() } else { Text(verbatim: AppStrings.string("my_contacts_save")) }
                        }
                        .disabled(!state.canSave || state.busy)
                        .accessibilityLabel(Text(verbatim: AppStrings.string("my_contacts_save")))
                        .accessibilityIdentifier("my_contact_editor_save")
                    }
                }
            }
            .alert(
                Text(verbatim: AppStrings.string("my_contacts_delete_title")),
                isPresented: Binding(get: { state.confirmingDelete }, set: { if !$0 { viewModel.dismissDelete() } })
            ) {
                Button(role: .destructive) { viewModel.confirmDelete() } label: {
                    Text(verbatim: AppStrings.string("my_contacts_delete"))
                }
                Button(role: .cancel) { viewModel.dismissDelete() } label: {
                    Text(verbatim: AppStrings.string("common_cancel"))
                }
            } message: {
                Text(verbatim: AppStrings.string("my_contacts_delete_text", [state.original]))
            }
        }
        .presentationDetents([.large])
        .interactiveDismissDisabled(state.busy)
        .observing(model)
        .onAppear { viewModel.start(id: id) }
        .onEvents(of: model, \.events) { event in
            if let failed = event as? MyContactEditorEventFailed {
                messages.show(AppErrorTextsKt.toUiText(failed.error).resolved)
            } else {
                dismiss()
            }
        }
        .socialMessages(messages)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("myContacts.editor")
    }
}

/// The editor's form without the ViewModel; snapshot tests pass a state. The field takes no line breaks.
struct MyContactEditorForm: View {
    let state: MyContactEditorUiState
    @Binding var text: String
    var pick: (MyContactKind) -> Void = { _ in }
    var more: () -> Void = {}
    var delete: () -> Void = {}
    var openIsu: () -> Void = {}

    var body: some View {
        Form {
            if state.oldKept {
                Section { message("my_contacts_old_kept") }
            } else if state.unreadable {
                Section {
                    message("my_contacts_unreadable_change")
                    Button(action: openIsu) { Text(verbatim: AppStrings.string("my_contacts_open_isu")) }
                }
            } else {
                if !state.editing { kinds }
                if let kind = state.kind {
                    if kind == .other {
                        Section {
                            Text(verbatim: state.original)
                        } footer: {
                            Text(verbatim: AppStrings.string("my_contacts_other_note"))
                        }
                    } else {
                        field
                    }
                }
                if state.canDelete {
                    Section {
                        Button(role: .destructive, action: delete) {
                            HStack {
                                Text(verbatim: AppStrings.string("my_contacts_delete"))
                                if state.deleting { Spacer(); ProgressView() }
                            }
                        }
                        .disabled(state.busy)
                        .accessibilityIdentifier("my_contact_editor_delete")
                    }
                }
            }
        }
        .itmoTint()
    }

    private var kinds: some View {
        Section {
            let shown = state.shownKinds
            let chips = shown.map { ItmoChip(label: $0.label.resolved, selected: $0 == state.kind) }
                + (state.hasMoreKinds ? [ItmoChip(label: AppStrings.string("my_contacts_more"))] : [])
            ItmoChips(chips: chips, wrap: true) { index in
                if index < shown.count { pick(shown[index]) } else { more() }
            }
            .padding(.vertical, ItmoSpacing.related)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("my_contact_editor_kinds")
        }
    }

    private var field: some View {
        Section {
            let label = state.fieldLabel?.resolved ?? ""
            TextField(text: singleLine($text), prompt: Text(verbatim: label), axis: .vertical) { Text(verbatim: label) }
                .lineLimit(1...4)
                .keyboardType(keyboard)
                .textContentType(contentType)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .disabled(state.busy)
                .accessibilityIdentifier("my_contact_editor_field")
        } header: {
            Text(verbatim: state.fieldLabel?.resolved ?? "")
        } footer: {
            if let error = state.problem?.hint.resolved ?? state.refusal {
                Text(verbatim: error)
                    .foregroundStyle(ItmoColor.error)
                    .accessibilityIdentifier("my_contact_editor_message")
            }
        }
    }

    private func message(_ key: String) -> some View {
        Text(verbatim: AppStrings.string(key))
            .foregroundStyle(.secondary)
            .accessibilityIdentifier("my_contact_editor_message")
    }

    private var keyboard: UIKeyboardType {
        switch state.keyboard {
        case .email: .emailAddress
        case .phone: .phonePad
        case .url: .URL
        default: .asciiCapable
        }
    }

    private var contentType: UITextContentType? {
        switch state.keyboard {
        case .email: .emailAddress
        case .phone: .telephoneNumber
        case .url: .URL
        default: nil
        }
    }

    /// A pasted line break turns into a space.
    private func singleLine(_ text: Binding<String>) -> Binding<String> {
        Binding(get: { text.wrappedValue }, set: { text.wrappedValue = $0.replacing(/\r\n|[\r\n]/, with: " ") })
    }
}
