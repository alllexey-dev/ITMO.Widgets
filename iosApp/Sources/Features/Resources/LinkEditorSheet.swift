import Shared
import SwiftUI

/// The link editor (`AppRoutes.LinkEditor`, a new link or an own one) over the shared `LinkEditorViewModel`, a form
/// sheet at full height, since its fields bring the keyboard up: the address, the category (guessed from the site
/// until one is picked), the optional title hinted by the category, then `links_who_sees`. Save waits for an address and a
/// category; a saved or deleted link closes the sheet, a failure says why over it and the form stays. The address starts
/// empty: iOS asks before an app reads the clipboard, so the editor does not read it unasked as Android's does.
struct LinkEditorSheetView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var model: ObservableViewModel<LinkEditorViewModel, LinkEditorUiState>
    @State private var messages = ScheduleMessages()
    @State private var confirmingDelete = false

    init(key: AppRoutes.LinkEditor) {
        _model = State(initialValue: ObservableViewModel(state: \.uiState) { store in
            let parameters = subjectLinksParameters(args: key.args, linkId: key.linkId)
            guard let model = store.resolve(type: LinkEditorViewModel.self, parameters: parameters)
                as? LinkEditorViewModel else {
                preconditionFailure("Koin resolved no LinkEditorViewModel")
            }
            return model
        })
    }

    var body: some View {
        let state = model.state
        let viewModel = model.viewModel
        NavigationStack {
            LinkEditorForm(
                state: state,
                // The fields read the ViewModel's current value, which an edit changes at once, not the observed one.
                url: Binding(get: { viewModel.uiState.value.url }, set: { viewModel.onUrlChanged(url: $0) }),
                title: Binding(get: { viewModel.uiState.value.title }, set: { viewModel.onTitleChanged(title: $0) }),
                pick: { viewModel.onCategorySelected(category: $0) },
                audience: { viewModel.onAudienceSelected(option: $0) },
                useSuggested: { viewModel.useSuggestedAudience() },
                keep: { viewModel.keepAudience() },
                requestMatch: { viewModel.requestMatch() },
                delete: { confirmingDelete = true }
            )
            .navigationTitle(Text(verbatim: AppStrings.string(state.editing ? "links_editor_edit" : "links_editor_new")))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(role: .cancel) { dismiss() } label: { Text(verbatim: AppStrings.string("common_cancel")) }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button { viewModel.save() } label: {
                        if state.saving { ProgressView() } else { Text(verbatim: AppStrings.string("links_save")) }
                    }
                    .disabled(!state.canSave)
                    .accessibilityLabel(Text(verbatim: AppStrings.string("links_save")))
                    .accessibilityIdentifier("link_editor_save")
                }
            }
        }
        .presentationDetents([.large])
        .interactiveDismissDisabled(state.busy)
        .alert(Text(verbatim: AppStrings.string("links_delete_confirm")), isPresented: $confirmingDelete) {
            Button(role: .destructive) { viewModel.delete() } label: {
                Text(verbatim: AppStrings.string("links_delete"))
            }
            Button(role: .cancel) {} label: { Text(verbatim: AppStrings.string("common_cancel")) }
        }
        .observing(model)
        .onEvents(of: model, \.events) { event in
            if let failed = event as? LinkEventFailed {
                messages.show(AppErrorTextsKt.toUiText(failed.error).resolved)
            } else {
                dismiss()
            }
        }
        .scheduleMessages(messages)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("resources.linkEditor")
    }
}

/// The editor's form without the ViewModel. The fields take no line breaks, as Android's.
struct LinkEditorForm: View {
    private enum Field: Hashable { case url, title }
    @FocusState private var focused: Field?

    let state: LinkEditorUiState
    @Binding var url: String
    @Binding var title: String
    var pick: (LinkCategory) -> Void = { _ in }
    var audience: (LinkAudienceOption) -> Void = { _ in }
    var useSuggested: () -> Void = {}
    var keep: () -> Void = {}
    var requestMatch: () -> Void = {}
    var delete: () -> Void = {}

    var body: some View {
        Form {
            Section {
                HStack(alignment: .firstTextBaseline) {
                    TextField(
                        text: singleLine($url),
                        prompt: Text(verbatim: AppStrings.string("links_url_hint")),
                        axis: .vertical
                    ) { Text(verbatim: AppStrings.string("links_url_hint")) }
                    .lineLimit(1...4)
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .focused($focused, equals: .url)
                    .accessibilityIdentifier("link_editor_url")
                    if !url.isEmpty {
                        Button { url = "" } label: { AppSymbol.close.image.foregroundStyle(.secondary) }
                            .buttonStyle(.borderless)
                            .accessibilityLabel(Text(verbatim: AppStrings.string("links_url_clear")))
                    }
                }
            } footer: {
                if let error = state.urlError { Text(verbatim: Self.text(of: error)).foregroundStyle(ItmoColor.error) }
            }
            Section {
                ItmoChips(chips: LinkCategory.allCases.map { ItmoChip(label: $0.title().resolved, selected: $0 == state.category) }, wrap: true) {
                    pick(LinkCategory.allCases[$0])
                }
                .padding(.vertical, ItmoSpacing.related)
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier("link_editor_categories")
            }
            Section {
                let hint = state.category?.title().resolved ?? AppStrings.string("links_name_hint")
                TextField(text: singleLine($title), prompt: Text(verbatim: hint), axis: .vertical) { Text(verbatim: hint) }
                    .lineLimit(1...6)
                    .textInputAutocapitalization(.sentences)
                    .focused($focused, equals: .title)
                    .accessibilityIdentifier("link_editor_title")
            } footer: {
                if let error = state.titleError { Text(verbatim: Self.text(of: error)).foregroundStyle(ItmoColor.error) }
            }
            LinkEditorAudiences(
                state: state,
                audience: { option in
                    focused = nil
                    audience(option)
                },
                useSuggested: {
                    focused = nil
                    useSuggested()
                },
                keep: {
                    focused = nil
                    keep()
                },
                requestMatch: requestMatch
            )
            if state.editing {
                Section {
                    Button(role: .destructive, action: delete) {
                        HStack(spacing: ItmoSpacing.compact) {
                            Text(verbatim: AppStrings.string("links_delete"))
                            if state.deleting { ProgressView().controlSize(.small) }
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .accessibilityIdentifier("link_editor_delete")
                }
            }
        }
        .itmoTint()
        .disabled(state.busy)
    }

    /// A pasted line break turns into a space.
    private func singleLine(_ text: Binding<String>) -> Binding<String> {
        Binding(get: { text.wrappedValue }, set: { text.wrappedValue = $0.replacing(/\r\n|[\r\n]/, with: " ") })
    }

    private static func text(of error: LinkFieldError) -> String {
        switch error {
        case .urlNotHttps: AppStrings.string("links_invalid_url")
        case .titleTooLong: AppStrings.string("links_title_too_long")
        }
    }
}

/// Keep the native picker when there is no match. A match needs separate tap targets for the warning
/// beside the chosen option. Neither changing nor keeping the audience submits the form.
struct LinkEditorAudiences: View {
    let state: LinkEditorUiState
    let audience: (LinkAudienceOption) -> Void
    let useSuggested: () -> Void
    let keep: () -> Void
    var requestMatch: () -> Void = {}

    var body: some View {
        let options = state.options
        let hints = options.map { state.hint(option: $0) }
        // `selected` is one of `options` or the `Private` object, so identity finds it.
        let selected = options.firstIndex { ($0 as AnyObject) === (state.selected as AnyObject) } ?? 0
        Section {
            if hints.contains(where: { $0 != nil }) {
                ForEach(options.indices, id: \.self) { index in
                    VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
                        optionRow(options[index], hint: hints[index], chosen: index == selected)
                        if index == selected, let warning = state.warning {
                            warningRow(warning)
                        }
                    }
                    .lineLimit(nil)
                }
            } else {
                Picker(selection: Binding(get: { selected }, set: { audience(options[$0]) })) {
                    ForEach(options.indices, id: \.self) { index in
                        let texts = Self.texts(of: options[index], premoderation: state.premoderation && index == selected)
                        ItmoRowLabel(title: texts.title, subtitle: texts.subtitle).tag(index)
                    }
                } label: {
                    EmptyView()
                }
                .pickerStyle(.inline)
                .labelsHidden()
                .accessibilityIdentifier("link_editor_audiences")
            }
        } header: {
            if state.sheetCaption != nil || state.matchActionLabel != nil {
                VStack(alignment: .leading, spacing: ItmoSpacing.related) {
                    Text(verbatim: AppStrings.string("links_who_sees"))
                    adaptiveLine {
                        if let caption = state.sheetCaption {
                            HStack(spacing: ItmoSpacing.compact) {
                                if state.checkingAudience {
                                    ProgressView().controlSize(.small).accessibilityHidden(true)
                                }
                                Text(verbatim: caption.resolved)
                                    .font(.itmo(.bodyMedium))
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        }
                        if let action = state.matchActionLabel {
                            Button(action: requestMatch) {
                                Text(verbatim: action.resolved)
                                    .font(.itmo(.labelLarge, emphasized: true))
                                    .frame(minHeight: ItmoMetrics.touchTarget)
                            }
                            .buttonStyle(.borderless)
                            .accessibilityIdentifier("link_editor_retry_match")
                        }
                    }
                    .textCase(nil)
                    .lineLimit(nil)
                }
            } else {
                Text(verbatim: AppStrings.string("links_who_sees"))
            }
        } footer: {
            if state.options.count == 1 {
                Text(verbatim: AppStrings.string("links_connection_required"))
                    .accessibilityIdentifier("link_editor_connection_hint")
            }
        }
    }

    private func optionRow(_ option: LinkAudienceOption, hint: LinkAudienceHint?, chosen: Bool) -> some View {
        let texts = Self.texts(of: option, premoderation: false)
        let detail = [texts.subtitle, hint?.count?.resolved].compactMap { $0 }.joined(separator: " · ")
        return Button { audience(option) } label: {
            HStack(alignment: .firstTextBaseline, spacing: ItmoSpacing.compact) {
                VStack(alignment: .leading, spacing: ItmoSpacing.related) {
                    adaptiveLine {
                        Text(verbatim: texts.title)
                            .font(.itmo(.bodyLarge, emphasized: hint?.suggested == true))
                        if let coverage = hint?.coverage {
                            Text(verbatim: coverage.text.resolved)
                                .font(.itmo(.bodyLarge, emphasized: true))
                                .foregroundStyle(coverageColor(coverage.band))
                        }
                        if let size = hint?.size {
                            Text(verbatim: size.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                        }
                    }
                    if hint?.verdict != nil || !detail.isEmpty {
                        adaptiveLine {
                            if let hint, let verdict = hint.verdict {
                                Text(verbatim: verdict.resolved)
                                    .font(.itmo(.labelLarge, emphasized: hint.suggested))
                                    .foregroundStyle(tone(hint.level).color)
                            }
                            if !detail.isEmpty {
                                Text(verbatim: detail).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                            }
                        }
                    }
                    if chosen && state.premoderation && !(option is LinkAudienceOptionPrivate) {
                        Text(verbatim: AppStrings.string("links_visibility_all_review"))
                            .font(.itmo(.bodySmall)).foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                AppSymbol.check.image
                    .font(.itmo(.bodyLarge, emphasized: true))
                    .foregroundStyle(ItmoColor.primary)
                    .opacity(chosen ? 1 : 0)
                    .accessibilityHidden(true)
            }
            .multilineTextAlignment(.leading)
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(chosen ? .isSelected : [])
    }

    private func warningRow(_ warning: LinkAudienceWarning) -> some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.related) {
            Label {
                Text(verbatim: warning.text.resolved).fixedSize(horizontal: false, vertical: true)
            } icon: {
                AppSymbol.error.image.foregroundStyle(ItmoColor.warning).accessibilityHidden(true)
            }
            .font(.itmo(.bodyMedium))
            .accessibilityIdentifier("link_editor_warning")
            adaptiveLine {
                if let label = warning.switchLabel {
                    Button(action: useSuggested) {
                        Text(verbatim: label.resolved).frame(minHeight: ItmoMetrics.touchTarget).contentShape(.rect)
                    }
                    .accessibilityIdentifier("link_editor_use_suggested")
                }
                Button(action: keep) {
                    Text(verbatim: warning.keepLabel.resolved).frame(minHeight: ItmoMetrics.touchTarget).contentShape(.rect)
                }
                .font(.itmo(.labelLarge))
                .accessibilityIdentifier("link_editor_keep")
            }
            .buttonStyle(.borderless)
            .font(.itmo(.labelLarge, emphasized: true))
            .multilineTextAlignment(.leading)
        }
    }

    /// Keep a short pair together, but give each label the full width before wrapping it.
    private func adaptiveLine<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .firstTextBaseline, spacing: ItmoSpacing.content, content: content)
                .fixedSize(horizontal: true, vertical: false)
            VStack(alignment: .leading, spacing: ItmoSpacing.related, content: content)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func coverageColor(_ band: LinkCoverageBand) -> Color {
        switch band {
        case .veryHigh: ItmoColor.success
        case .high: ItmoColor.success.mix(with: ItmoColor.warning, by: 0.45)
        case .moderate: ItmoColor.warning
        case .low: ItmoColor.error
        }
    }

    private func tone(_ level: LinkFit) -> ItmoTone {
        switch level {
        case .strong: .ok
        case .mismatch: .warn
        case .partial, .unknown: .neutral
        }
    }

    /// A flow is its schedule name over the kind of classes; a flow and everybody note the review when there is one.
    private static func texts(of option: LinkAudienceOption, premoderation: Bool) -> (title: String, subtitle: String?) {
        if let flow = option as? LinkAudienceOptionFlow {
            let kind = lessonTypeName(typeId: flow.audience.typeId).resolved
            return (flow.audience.label, premoderation ? AppStrings.string("links_visibility_flow_review", [kind]) : kind)
        }
        if option is LinkAudienceOptionAll {
            return (
                AppStrings.string("links_editor_all"),
                premoderation ? AppStrings.string("links_visibility_all_review") : nil
            )
        }
        return (AppStrings.string("links_visibility_private"), nil)
    }
}
