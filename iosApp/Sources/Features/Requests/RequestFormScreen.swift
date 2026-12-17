import PhotosUI
import QuickLook
import Shared
import SwiftUI
import UniformTypeIdentifiers

/// A native request form (`AppRoutes.RequestForm`, docs/features/requests.md#form) over the shared
/// `RequestFormViewModel`, one step at a time: the fields, the confirmation with `requests_confirm_send`, the
/// result. The back button on the confirmation returns to the fields and does nothing while the request is on its
/// way; `requests_done_to_list` closes the catalog and the form. Field values are personal and stay in memory.
struct RequestFormScreen: View {
    let templateId: Int64
    @Environment(AppRouter.self) private var router
    @Environment(\.dismiss) private var dismiss
    @State private var model = ObservableViewModel(RequestFormViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()
    @State private var attachments = RequestFilePicking()
    @State private var file: URL?

    var body: some View {
        let viewModel = model.viewModel
        let stepBack = model.state.content is RequestFormContentConfirming
        RequestFormContentView(
            state: model.state,
            actions: RequestFormContentActions(
                // The field reads the ViewModel's current value, which an edit changes at once, not the observed one.
                text: { key in
                    (viewModel.uiState.value.content as? RequestFormContentEditing).flatMap { row(of: $0, key: key) }?.text ?? ""
                },
                setText: { viewModel.setText(key: $0, text: $1) },
                setDate: { key, day in
                    viewModel.setDate(key: key, year: day.year, month: day.month, day: day.day)
                },
                setDateTime: { key, moment in
                    viewModel.setDateTime(
                        key: key, year: moment.year, month: moment.month, day: moment.day,
                        hour: moment.hour, minute: moment.minute
                    )
                },
                setChoices: { viewModel.setChoices(key: $0, optionIds: $1) },
                clear: { viewModel.clear(key: $0) },
                retryOptions: { viewModel.retryOptions(key: $0) },
                search: { viewModel.search(key: $0, query: $1) },
                endSearch: { viewModel.endSearch() },
                attach: { key, kind in attachments.start(key, kind) },
                retryUpload: { viewModel.retryUpload(key: $0) },
                removeFile: { viewModel.removeFile(key: $0) },
                addBlock: { viewModel.addBlock(fieldId: $0) },
                removeBlock: { viewModel.removeBlock(fieldId: $0, blockId: $1) },
                openAttachment: { viewModel.openAttachment(key: $0) },
                retry: { viewModel.retry() },
                retrySync: { viewModel.retrySync() },
                next: { viewModel.next() },
                edit: { viewModel.edit() },
                send: { viewModel.send() },
                recheck: { viewModel.recheck() },
                returnToRequest: { viewModel.returnToRequest() },
                toList: {
                    if !router.close(AppRoutes.RequestCatalog.shared) { dismiss() }
                },
                open: { messages.opened(router.open($0)) }
            )
        )
        .itmoDetailHeader(title: AppStrings.string("requests_new"), subtitle: nil)
        .navigationBarBackButtonHidden(stepBack)
        .toolbar {
            if stepBack {
                ToolbarItem(placement: .topBarLeading) {
                    Button { _ = viewModel.back() } label: { AppSymbol.chevronLeft.image }
                        .accessibilityLabel(Text(verbatim: AppStrings.string("requests_confirm_edit")))
                        .accessibilityIdentifier("requests.form.back")
                }
            }
        }
        .requestFilePicking(attachments) { key, picked in viewModel.pickFile(key: key, file: picked) }
        .quickLookPreview($file)
        .observing(model)
        .onEvents(of: model, \.events) { event in
            switch onEnum(of: event) {
            case let .openFile(open):
                if let url = URL(string: open.uri) {
                    file = url
                } else {
                    viewModel.onOpenFailed(key: open.key)
                }
            }
        }
        .socialMessages(messages)
        .onAppear { viewModel.start(templateId: templateId) }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("requests.form")
    }
}

/// The row of [key] among the form's fields and its blocks' sub-fields.
private func row(of editing: RequestFormContentEditing, key: RequestFieldKey) -> RequestFormFieldRow? {
    for field in editing.fields {
        if field.key == key { return field }
        for block in field.blocks?.blocks ?? [] {
            if let sub = block.fields.first(where: { $0.key == key }) { return sub }
        }
    }
    return nil
}

/// Where a file comes from: the document picker or the photo picker.
enum RequestFileSource {
    case document, photo
}

/// What the form asks its host to do; every action defaults to nothing for snapshot tests.
struct RequestFormContentActions {
    /// The current text of a field; nil reads it from the state.
    var text: ((RequestFieldKey) -> String)?
    var setText: (RequestFieldKey, String) -> Void = { _, _ in }
    var setDate: (RequestFieldKey, RequestFormMoment) -> Void = { _, _ in }
    var setDateTime: (RequestFieldKey, RequestFormMoment) -> Void = { _, _ in }
    var setChoices: (RequestFieldKey, [String]) -> Void = { _, _ in }
    var clear: (RequestFieldKey) -> Void = { _ in }
    var retryOptions: (RequestFieldKey) -> Void = { _ in }
    /// The query of a searchable dictionary's picker; "" when it opens.
    var search: (RequestFieldKey, String) -> Void = { _, _ in }
    var endSearch: () -> Void = {}
    var attach: (RequestFieldKey, RequestFileSource) -> Void = { _, _ in }
    var retryUpload: (RequestFieldKey) -> Void = { _ in }
    var removeFile: (RequestFieldKey) -> Void = { _ in }
    var addBlock: (Int64) -> Void = { _ in }
    var removeBlock: (Int64, Int64) -> Void = { _, _ in }
    var openAttachment: (String) -> Void = { _ in }
    var retry: () -> Void = {}
    var retrySync: () -> Void = {}
    var next: () -> Void = {}
    var edit: () -> Void = {}
    var send: () -> Void = {}
    var recheck: () -> Void = {}
    var returnToRequest: () -> Void = {}
    var toList: () -> Void = {}
    var open: (any AppRoute) -> Void = { _ in }
}

/// The form for one `RequestFormUiState`, without the ViewModel.
struct RequestFormContentView: View {
    let state: RequestFormUiState
    var actions = RequestFormContentActions()

    @State private var picking: RequestFieldKey?

    var body: some View {
        switch onEnum(of: state.content) {
        case .loading:
            ItmoScreenStack { ItmoLoadingView() }
        case let .failed(failed):
            ItmoScreenStack {
                ItmoErrorView(
                    title: AppStrings.string("common_load_error_title"),
                    description: failed.text.resolved,
                    retry: actions.retry
                )
            }
        case let .closed(closed):
            ItmoScreenStack {
                ItmoEmptyView(
                    symbol: .info,
                    title: AppStrings.string("requests_form_closed_title"),
                    description: paragraphs(closed.name, closed.reason.resolved)
                )
            }
        case let .onWebsite(website):
            ItmoScreenStack {
                ItmoEmptyView(
                    symbol: .openInNew,
                    title: AppStrings.string("requests_form_website_title"),
                    description: paragraphs(website.name, AppStrings.string("requests_form_website_text")),
                    action: (AppStrings.string("requests_form_website_open"), { actions.open(website.route) })
                )
            }
        case let .editing(editing):
            editingForm(editing)
        case let .confirming(confirming):
            confirmingForm(confirming)
        case let .done(done):
            ItmoScreenStack { RequestFormDoneView(done: done, actions: actions) }
        }
    }

    private func open(_ field: RequestFormFieldRow) {
        if field.options is RequestFormOptionsFailed {
            actions.retryOptions(field.key)
        } else if field.searchable {
            actions.search(field.key, "")
        } else {
            picking = field.key
        }
    }

    private func editingForm(_ editing: RequestFormContentEditing) -> some View {
        Form {
            RequestFormHeaderSection(header: editing.header)
            if let banner = editing.banner {
                RequestFormBannerSection(text: banner.text.resolved, retry: banner.retry ? actions.retrySync : nil)
            }
            if !editing.attachments.isEmpty {
                Section {
                    ForEach(editing.attachments, id: \.key) { RequestAttachmentRow(file: $0, open: actions.openAttachment) }
                } header: {
                    Text(verbatim: AppStrings.string("requests_form_attachments"))
                }
            }
            ForEach(editing.fields, id: \.key) { field in
                if let blocks = field.blocks {
                    RequestFormBlocksSections(field: field, blocks: blocks, actions: actions, pick: open)
                } else {
                    RequestFormFieldSection(field: field, actions: actions) { open(field) }
                }
            }
            Section {
                ItmoProgressButton(
                    title: AppStrings.string("requests_form_next"),
                    isInProgress: editing.busy,
                    action: actions.next
                )
                .accessibilityIdentifier("requests.form.next")
            }
            .listRowBackground(Color.clear)
            .listRowInsets(EdgeInsets())
        }
        .itmoTint()
        .sheet(item: Binding(get: { picking.map(PickedField.init) }, set: { picking = $0?.key })) { picked in
            if let field = row(of: editing, key: picked.key) {
                RequestFieldPicker(field: field, today: editing.today, actions: actions)
            }
        }
        .sheet(
            item: Binding(
                get: { editing.search.map(SearchedField.init) },
                set: { if $0 == nil { actions.endSearch() } }
            )
        ) { searched in
            if let field = row(of: editing, key: searched.search.key) {
                RequestSearchPicker(field: field, search: searched.search, actions: actions)
            }
        }
    }

    private func confirmingForm(_ confirming: RequestFormContentConfirming) -> some View {
        Form {
            RequestFormHeaderSection(header: confirming.header)
            Section {
                ForEach(Array(confirming.rows.enumerated()), id: \.offset) { _, row in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: row.label)
                            .font(.itmo(.bodyMedium))
                            .foregroundStyle(.secondary)
                        Text(verbatim: row.value.resolved)
                            .font(.itmo(.bodyLarge))
                            .foregroundStyle(row.quiet ? AnyShapeStyle(.secondary) : AnyShapeStyle(.primary))
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .accessibilityElement(children: .combine)
                    .accessibilityIdentifier("requests.form.confirmRow")
                }
            } header: {
                Text(verbatim: AppStrings.string("requests_confirm_title"))
            }
            if let banner = confirming.banner {
                RequestFormBannerSection(text: banner.resolved, retry: nil)
            }
            Section {
                HStack(spacing: ItmoSpacing.related) {
                    Button(action: actions.edit) {
                        Text(verbatim: AppStrings.string("requests_confirm_edit"))
                            .font(.itmo(.labelLarge))
                            .padding(.vertical, ItmoSpacing.compact)
                            .frame(maxWidth: .infinity, minHeight: ItmoMetrics.touchTarget)
                    }
                    .buttonStyle(.bordered)
                    .buttonBorderShape(.roundedRectangle(radius: ItmoCorner.large))
                    .disabled(confirming.sending)
                    .accessibilityIdentifier("requests.form.edit")
                    ItmoProgressButton(
                        title: AppStrings.string("requests_confirm_send"),
                        isInProgress: confirming.sending,
                        action: actions.send
                    )
                    .accessibilityIdentifier("requests.form.send")
                }
            }
            .listRowBackground(Color.clear)
            .listRowInsets(EdgeInsets())
        }
        .itmoTint()
    }
}

/// The non-empty parts as paragraphs.
private func paragraphs(_ parts: String...) -> String {
    parts.filter { !$0.isEmpty }.joined(separator: "\n\n")
}

/// The template being filled: its name, my.itmo's description and the office that handles it, as the header of an
/// empty section, clear of the rounded clip of a row.
private struct RequestFormHeaderSection: View {
    let header: RequestFormHeader

    var body: some View {
        Section {
        } header: {
            VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
                Text(verbatim: header.name)
                    .font(.itmo(.titleLarge, emphasized: true))
                    .foregroundStyle(Color(.label))
                    .accessibilityAddTraits(.isHeader)
                if let description = header.description_ {
                    Text(verbatim: description)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(Color(.secondaryLabel))
                }
                if let units = header.units {
                    Text(verbatim: units.resolved)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(Color(.secondaryLabel))
                }
            }
            .textCase(nil)
            .frame(maxWidth: .infinity, alignment: .leading)
            .fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// My ITMO's refusal or a failed update, in red, with `common_retry` when it can be asked again.
private struct RequestFormBannerSection: View {
    let text: String
    let retry: (() -> Void)?

    var body: some View {
        Section {
            Text(verbatim: text)
                .font(.itmo(.bodyMedium))
                .foregroundStyle(ItmoColor.error)
                .accessibilityIdentifier("requests.form.banner")
            if let retry {
                Button(action: retry) { Text(verbatim: AppStrings.string("common_retry")) }
            }
        }
    }
}

/// A field: its label (with `*` when required) over a text field, a file, or the chosen value that opens its
/// picker; under it the app's check or my.itmo's refusal in red, else the options' state or my.itmo's hint.
private struct RequestFormFieldSection: View {
    let field: RequestFormFieldRow
    let actions: RequestFormContentActions
    let pick: () -> Void

    var body: some View {
        Section {
            RequestFormFieldControl(field: field, actions: actions, pick: pick)
        } header: {
            Text(verbatim: requestFieldLabel(field))
        } footer: {
            if let support = requestFieldSupport(field) {
                Text(verbatim: support.text)
                    .foregroundStyle(support.error ? AnyShapeStyle(ItmoColor.error) : AnyShapeStyle(.secondary))
            }
        }
    }
}

private func requestFieldLabel(_ field: RequestFormFieldRow) -> String {
    field.required ? "\(field.label) *" : field.label
}

/// What stands under a field: the error, the options' state, or my.itmo's hint.
private func requestFieldSupport(_ field: RequestFormFieldRow) -> (text: String, error: Bool)? {
    if let error = field.error { return (error.resolved, true) }
    if field.input == .file { return field.note.map { ($0, false) } }
    if field.options is RequestFormOptionsLoading { return (AppStrings.string("requests_form_options_loading"), false) }
    if field.options is RequestFormOptionsFailed { return (AppStrings.string("requests_form_options_failed"), false) }
    if let ready = field.options as? RequestFormOptionsReady, ready.options.isEmpty, !field.searchable {
        return (AppStrings.string("requests_form_options_empty"), false)
    }
    return field.note.map { ($0, false) }
}

/// The control of a field or sub-field: a text field, the file with its actions, or the value that opens a picker.
private struct RequestFormFieldControl: View {
    let field: RequestFormFieldRow
    let actions: RequestFormContentActions
    let pick: () -> Void

    var body: some View {
        let label = requestFieldLabel(field)
        switch field.input {
        case .text, .number:
            TextField(
                text: Binding(get: { actions.text?(field.key) ?? field.text }, set: { actions.setText(field.key, $0) }),
                prompt: Text(verbatim: field.label),
                axis: .vertical
            ) { Text(verbatim: label) }
                .lineLimit(1...6)
                .keyboardType(field.input == .number ? .decimalPad : .default)
                .disabled(field.readOnly)
                .foregroundStyle(field.readOnly ? AnyShapeStyle(.secondary) : AnyShapeStyle(.primary))
                .accessibilityLabel(Text(verbatim: label))
                .accessibilityIdentifier("requests.form.field")
        case .file:
            RequestFileFieldRows(field: field, actions: actions)
        default:
            pickerRow(label: label)
        }
    }

    private func pickerRow(label: String) -> some View {
        let symbol: AppSymbol = switch field.input {
        case .date: .calendarMonth
        case .dateTime: .schedule
        default: field.searchable ? .search : .expandMore
        }
        let value = field.shown ?? AppStrings.string("requests_form_pick")
        return Button(action: pick) {
            HStack(spacing: ItmoSpacing.content) {
                Text(verbatim: value)
                    .foregroundStyle(field.shown == nil || field.readOnly ? AnyShapeStyle(.secondary) : AnyShapeStyle(.primary))
                    .frame(maxWidth: .infinity, alignment: .leading)
                if field.options is RequestFormOptionsLoading {
                    ProgressView()
                } else if !field.readOnly {
                    symbol.image.foregroundStyle(.secondary).accessibilityHidden(true)
                }
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .disabled(!field.pickable)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: label))
        .accessibilityValue(Text(verbatim: value))
        .accessibilityAddTraits(.isButton)
        .accessibilityIdentifier("requests.form.field")
    }
}

/// A file field's rows: the attach menu, or the file's name and size (the upload's progress, or why it failed) with
/// remove, then retry and replace.
private struct RequestFileFieldRows: View {
    let field: RequestFormFieldRow
    let actions: RequestFormContentActions

    var body: some View {
        switch onEnum(of: field.file ?? RequestFormFileStateEmpty.shared) {
        case .empty:
            attachMenu("requests_form_file_pick")
        case let .uploading(uploading):
            fileLine(uploading.name, details: [uploading.size?.resolved, AppStrings.string("requests_form_file_uploading")]) {
                ProgressView()
            }
        case let .uploaded(uploaded):
            fileLine(uploaded.name, details: [uploaded.size.resolved]) { removeButton }
            attachMenu("requests_form_file_replace")
        case let .failed(failed):
            fileLine(failed.name, details: [failed.size?.resolved], problem: failed.reason.resolved) { removeButton }
            if failed.retry {
                Button { actions.retryUpload(field.key) } label: {
                    Label {
                        Text(verbatim: AppStrings.string("common_retry"))
                    } icon: {
                        AppSymbol.refresh.image
                    }
                }
            }
            attachMenu("requests_form_file_replace")
        }
    }

    @ViewBuilder private var removeButton: some View {
        if !field.readOnly {
            Button { actions.removeFile(field.key) } label: {
                AppSymbol.close.image.foregroundStyle(.secondary)
            }
            .buttonStyle(.borderless)
            .frame(minWidth: ItmoMetrics.touchTarget, minHeight: ItmoMetrics.touchTarget)
            .accessibilityLabel(Text(verbatim: AppStrings.string("requests_form_file_remove")))
        }
    }

    @ViewBuilder private func attachMenu(_ key: String) -> some View {
        if !field.readOnly {
            Menu {
                Button { actions.attach(field.key, .document) } label: {
                    Text(verbatim: AppStrings.string("requests_form_file_document"))
                }
                Button { actions.attach(field.key, .photo) } label: {
                    Text(verbatim: AppStrings.string("requests_form_file_photo"))
                }
            } label: {
                Label {
                    Text(verbatim: AppStrings.string(key))
                } icon: {
                    AppSymbol.attachFile.image
                }
            }
            .accessibilityIdentifier("requests.form.attach")
        }
    }

    private func fileLine(
        _ name: String,
        details: [String?],
        problem: String? = nil,
        @ViewBuilder trailing: () -> some View
    ) -> some View {
        HStack(spacing: ItmoSpacing.content) {
            AppSymbol.attachFile.image
                .foregroundStyle(problem == nil ? AnyShapeStyle(.secondary) : AnyShapeStyle(ItmoColor.error))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: name)
                    .font(.itmo(.bodyLarge))
                    .lineLimit(2)
                    .truncationMode(.middle)
                let shown = details.compactMap { $0 }
                if !shown.isEmpty {
                    Text(verbatim: shown.joined(separator: " · "))
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(.secondary)
                }
                if let problem {
                    Text(verbatim: problem)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(ItmoColor.error)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .combine)
            trailing()
        }
        .accessibilityIdentifier("requests.form.file")
    }
}

/// A `multiple_field`: a section per block, titled with its number (`<field> 2`) and its remove action and its error, its
/// sub-fields each a label over its control; then a section with the add action. The field's own error and hint
/// stand under its first block's title.
private struct RequestFormBlocksSections: View {
    let field: RequestFormFieldRow
    let blocks: RequestFormBlocks
    let actions: RequestFormContentActions
    let pick: (RequestFormFieldRow) -> Void

    var body: some View {
        ForEach(Array(blocks.blocks.enumerated()), id: \.element.id) { index, block in
            Section {
                if index == 0, let support = requestFieldSupport(field) {
                    Text(verbatim: support.text)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(support.error ? AnyShapeStyle(ItmoColor.error) : AnyShapeStyle(.secondary))
                }
                if let error = block.error {
                    Text(verbatim: error.resolved)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(ItmoColor.error)
                }
                ForEach(block.fields, id: \.key) { sub in
                    VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
                        Text(verbatim: requestFieldLabel(sub))
                            .font(.itmo(.bodySmall))
                            .foregroundStyle(.secondary)
                        RequestFormFieldControl(field: sub, actions: actions) { pick(sub) }
                        if let support = requestFieldSupport(sub) {
                            Text(verbatim: support.text)
                                .font(.itmo(.bodySmall))
                                .foregroundStyle(support.error ? AnyShapeStyle(ItmoColor.error) : AnyShapeStyle(.secondary))
                        }
                    }
                }
            } header: {
                HStack {
                    Text(verbatim: index == 0 ? "\(requestFieldLabel(field)) · \(block.title)" : block.title)
                        .accessibilityAddTraits(.isHeader)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    if let remove = block.remove {
                        Button { actions.removeBlock(field.id, block.id) } label: {
                            AppSymbol.delete.image
                        }
                        .accessibilityLabel(Text(verbatim: remove.resolved))
                    }
                }
            }
            .accessibilityIdentifier("requests.form.block")
        }
        if let add = blocks.add {
            Section {
                Button { actions.addBlock(field.id) } label: {
                    Label { Text(verbatim: add.resolved) } icon: { AppSymbol.add.image }
                }
                .accessibilityIdentifier("requests.form.addBlock")
            }
        }
    }
}

/// A template's attachment: a tap downloads it and shows it in Quick Look.
private struct RequestAttachmentRow: View {
    let file: RequestFileRow
    let open: (String) -> Void

    var body: some View {
        let failed = file.status == .failed
        Button { open(file.key) } label: {
            HStack(spacing: ItmoSpacing.content) {
                AppSymbol.attachFile.image.foregroundStyle(.secondary).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: file.name.resolved).foregroundStyle(.primary)
                    Text(verbatim: (file.note ?? file.kind).resolved)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(failed ? AnyShapeStyle(ItmoColor.error) : AnyShapeStyle(.secondary))
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                switch file.status {
                case .downloading: ProgressView()
                case .failed: AppSymbol.refresh.image.foregroundStyle(.secondary).accessibilityHidden(true)
                default: AppSymbol.download.image.foregroundStyle(.secondary).accessibilityHidden(true)
                }
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .disabled(file.status == .downloading || file.status == .unavailable)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("requests.form.attachment")
    }
}

/// The search of a searchable dictionary in a sheet: my.itmo answers as one types; one option picks at once,
/// several are checked and confirmed with `requests_form_done`.
struct RequestSearchPicker: View {
    let field: RequestFormFieldRow
    let search: RequestFormSearch
    let actions: RequestFormContentActions
    @State private var chosen: Set<String> = []

    var body: some View {
        NavigationStack {
            list
                .searchable(
                    text: Binding(get: { search.query }, set: { actions.search(search.key, $0) }),
                    placement: .navigationBarDrawer(displayMode: .always),
                    prompt: Text(verbatim: AppStrings.string("requests_form_search_hint"))
                )
                .navigationTitle(Text(verbatim: field.label))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(role: .cancel) { actions.endSearch() } label: {
                            Text(verbatim: AppStrings.string("common_cancel"))
                        }
                    }
                    if field.multiple {
                        ToolbarItem(placement: .confirmationAction) {
                            Button {
                                actions.setChoices(search.key, Array(chosen))
                                actions.endSearch()
                            } label: { Text(verbatim: AppStrings.string("requests_form_done")) }
                        }
                    }
                }
        }
        .itmoTint()
        .onAppear { chosen = Set(search.selected) }
        .accessibilityIdentifier("requests.form.search")
    }

    @ViewBuilder private var list: some View {
        switch onEnum(of: search.results) {
        case .loading:
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        case .failed:
            Button { actions.search(search.key, search.query) } label: {
                Text(verbatim: AppStrings.string("requests_form_options_failed"))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        case let .ready(ready):
            if ready.options.isEmpty {
                ContentUnavailableView {
                    Text(verbatim: AppStrings.string(
                        search.query.isEmpty ? "requests_form_search_start" : "requests_form_search_empty"
                    ))
                }
            } else {
                List(ready.options, id: \.id) { option in
                    let on = field.multiple ? chosen.contains(option.id) : option.selected
                    Button {
                        if field.multiple {
                            if chosen.contains(option.id) { chosen.remove(option.id) } else { chosen.insert(option.id) }
                        } else {
                            actions.setChoices(search.key, [option.id])
                            actions.endSearch()
                        }
                    } label: {
                        HStack {
                            Text(verbatim: option.text).frame(maxWidth: .infinity, alignment: .leading)
                            if on { AppSymbol.check.image.foregroundStyle(ItmoColor.primary) }
                        }
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
        }
    }
}

/// The search a sheet is open for.
private struct SearchedField: Identifiable {
    let search: RequestFormSearch
    var id: String { "\(search.key.fieldId):\(search.key.blockId):\(search.key.sub)" }
}

/// The field a picker sheet is open for.
private struct PickedField: Identifiable {
    let key: RequestFieldKey
    var id: String { "\(key.fieldId):\(key.blockId):\(key.sub)" }
}

/// The picker of a field in a sheet: my.itmo's options (one, or several with `requests_form_done`), a date, or a
/// date and a time. An empty date starts at today; `requests_form_clear` empties a field that is not required.
struct RequestFieldPicker: View {
    let field: RequestFormFieldRow
    let today: RequestFormMoment
    let actions: RequestFormContentActions
    @Environment(\.dismiss) private var dismiss
    @State private var chosen: Set<String> = []
    @State private var date = Date()

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(verbatim: field.label))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(role: .cancel) { dismiss() } label: { Text(verbatim: AppStrings.string("common_cancel")) }
                    }
                    if field.input != .choice || field.multiple {
                        ToolbarItem(placement: .confirmationAction) {
                            Button { confirm() } label: { Text(verbatim: AppStrings.string("requests_form_done")) }
                                .accessibilityIdentifier("requests.form.pickerDone")
                        }
                    }
                    if !field.required && field.shown != nil {
                        ToolbarItem(placement: .bottomBar) {
                            Button(role: .destructive) {
                                actions.clear(field.key)
                                dismiss()
                            } label: { Text(verbatim: AppStrings.string("requests_form_clear")) }
                        }
                    }
                }
        }
        .itmoTint()
        .onAppear {
            if let ready = field.options as? RequestFormOptionsReady {
                chosen = Set(ready.options.filter(\.selected).map(\.id))
            }
            date = Self.date(field.moment ?? today)
        }
    }

    @ViewBuilder private var content: some View {
        switch field.input {
        case .date, .dateTime:
            Form {
                DatePicker(
                    selection: $date,
                    displayedComponents: field.input == .date ? [.date] : [.date, .hourAndMinute]
                ) { Text(verbatim: field.label) }
                    .datePickerStyle(.graphical)
            }
        default:
            let options = (field.options as? RequestFormOptionsReady)?.options ?? []
            List(options, id: \.id) { option in
                Button {
                    if field.multiple {
                        if chosen.contains(option.id) { chosen.remove(option.id) } else { chosen.insert(option.id) }
                    } else {
                        actions.setChoices(field.key, [option.id])
                        dismiss()
                    }
                } label: {
                    HStack {
                        Text(verbatim: option.text).frame(maxWidth: .infinity, alignment: .leading)
                        if chosen.contains(option.id) {
                            AppSymbol.check.image.foregroundStyle(ItmoColor.primary)
                        }
                    }
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(chosen.contains(option.id) ? .isSelected : [])
            }
        }
    }

    private func confirm() {
        switch field.input {
        case .date:
            actions.setDate(field.key, Self.moment(date))
        case .dateTime:
            actions.setDateTime(field.key, Self.moment(date))
        default:
            let options = (field.options as? RequestFormOptionsReady)?.options ?? []
            actions.setChoices(field.key, options.map(\.id).filter(chosen.contains))
        }
        dismiss()
    }

    private static var calendar: Calendar { Calendar(identifier: .gregorian) }

    private static func date(_ moment: RequestFormMoment) -> Date {
        let parts = DateComponents(
            year: Int(moment.year), month: Int(moment.month), day: Int(moment.day),
            hour: Int(moment.hour), minute: Int(moment.minute)
        )
        return calendar.date(from: parts) ?? Date()
    }

    private static func moment(_ date: Date) -> RequestFormMoment {
        let parts = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        return RequestFormMoment(
            year: Int32(parts.year ?? 0), month: Int32(parts.month ?? 1), day: Int32(parts.day ?? 1),
            hour: Int32(parts.hour ?? 0), minute: Int32(parts.minute ?? 0)
        )
    }
}

/// After the submit: filed, not in the list, or nobody can tell; never a blind second send.
private struct RequestFormDoneView: View {
    let done: RequestFormContentDone
    let actions: RequestFormContentActions

    var body: some View {
        switch onEnum(of: done.result) {
        case let .filed(filed):
            ItmoEmptyView(
                symbol: .checkCircle,
                title: AppStrings.string("requests_done_title"),
                description: paragraphs(
                    done.name,
                    AppStrings.string(filed.afterLostAnswer ? "requests_done_lost_text" : "requests_done_text")
                ),
                action: (AppStrings.string("requests_done_to_list"), actions.toList)
            )
            .accessibilityIdentifier("requests.form.filed")
        case .notInList:
            outcome(
                symbol: .info,
                title: "requests_missing_title",
                description: AppStrings.string("requests_missing_text"),
                second: ("requests_missing_back", actions.returnToRequest)
            )
        case let .unknown(unknown):
            outcome(
                symbol: .error,
                title: "requests_unknown_title",
                description: paragraphs(AppStrings.string("requests_unknown_text"), unknown.error.resolved),
                second: ("requests_done_to_list", actions.toList)
            )
        }
    }

    /// A lost answer: what is known, `requests_check_again` and one more way out.
    private func outcome(
        symbol: AppSymbol,
        title: String,
        description: String,
        second: (key: String, run: () -> Void)
    ) -> some View {
        ContentUnavailableView {
            Label {
                Text(verbatim: AppStrings.string(title))
            } icon: {
                symbol.image.foregroundStyle(ItmoColor.primary)
            }
        } description: {
            Text(verbatim: description)
        } actions: {
            VStack(spacing: ItmoSpacing.related) {
                ItmoProgressButton(
                    title: AppStrings.string("requests_check_again"),
                    isInProgress: done.checking,
                    action: actions.recheck
                )
                .accessibilityIdentifier("requests.form.recheck")
                Button(action: second.run) {
                    Text(verbatim: AppStrings.string(second.key))
                        .font(.itmo(.labelLarge))
                        .padding(.vertical, ItmoSpacing.compact)
                        .frame(maxWidth: .infinity, minHeight: ItmoMetrics.touchTarget)
                }
                .buttonStyle(.bordered)
                .buttonBorderShape(.roundedRectangle(radius: ItmoCorner.large))
                .itmoTint()
                .disabled(done.checking)
            }
        }
        .accessibilityIdentifier("requests.form.outcome")
    }
}

/// The platform pickers of a file field: the document picker and the photo picker, for the field [key] the attach
/// menu named. A picked file is handed over unread: `RequestPickedFiles` reads it in Kotlin when it uploads.
@Observable
final class RequestFilePicking {
    var key: RequestFieldKey?
    var documents = false
    var photos = false
    var photo: PhotosPickerItem?

    func start(_ key: RequestFieldKey, _ source: RequestFileSource) {
        self.key = key
        switch source {
        case .document: documents = true
        case .photo: photos = true
        }
    }
}

private struct RequestFilePickingModifier: ViewModifier {
    @Bindable var picking: RequestFilePicking
    let pick: (RequestFieldKey, any RequestPickedFile) -> Void

    func body(content: Content) -> some View {
        content
            .fileImporter(isPresented: $picking.documents, allowedContentTypes: [.item]) { result in
                guard let key = picking.key, case let .success(url) = result else { return }
                let type = UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "application/octet-stream"
                pick(key, RequestPickedFiles.shared.document(url: url, mimeType: type))
            }
            .photosPicker(isPresented: $picking.photos, selection: $picking.photo, matching: .images, preferredItemEncoding: .compatible)
            .onChange(of: picking.photo) { _, item in
                guard let item, let key = picking.key else { return }
                picking.photo = nil
                Task {
                    guard let data = try? await item.loadTransferable(type: Data.self) else { return }
                    let type = item.supportedContentTypes.first
                    let ext = type?.preferredFilenameExtension ?? "jpg"
                    pick(key, RequestPickedFiles.shared.photo(
                        data: data, name: "photo.\(ext)", mimeType: type?.preferredMIMEType ?? "image/jpeg"
                    ))
                }
            }
    }
}

extension View {
    func requestFilePicking(
        _ picking: RequestFilePicking,
        pick: @escaping (RequestFieldKey, any RequestPickedFile) -> Void
    ) -> some View {
        modifier(RequestFilePickingModifier(picking: picking, pick: pick))
    }
}
