import Shared
import SwiftUI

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

    var body: some View {
        let viewModel = model.viewModel
        let stepBack = model.state.content is RequestFormContentConfirming
        RequestFormContentView(
            state: model.state,
            actions: RequestFormContentActions(
                // The field reads the ViewModel's current value, which an edit changes at once, not the observed one.
                text: { id in
                    (viewModel.uiState.value.content as? RequestFormContentEditing)?
                        .fields.first { $0.id == id }?.text ?? ""
                },
                setText: { viewModel.setText(fieldId: $0, text: $1) },
                setDate: { id, day in
                    viewModel.setDate(fieldId: id, year: day.year, month: day.month, day: day.day)
                },
                setDateTime: { id, moment in
                    viewModel.setDateTime(
                        fieldId: id, year: moment.year, month: moment.month, day: moment.day,
                        hour: moment.hour, minute: moment.minute
                    )
                },
                setChoices: { viewModel.setChoices(fieldId: $0, optionIds: $1) },
                clear: { viewModel.clear(fieldId: $0) },
                retryOptions: { viewModel.retryOptions(fieldId: $0) },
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
        .observing(model)
        .socialMessages(messages)
        .onAppear { viewModel.start(templateId: templateId) }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("requests.form")
    }
}

/// What the form asks its host to do; every action defaults to nothing for snapshot tests.
struct RequestFormContentActions {
    /// The current text of a field; nil reads it from the state.
    var text: ((Int64) -> String)?
    var setText: (Int64, String) -> Void = { _, _ in }
    var setDate: (Int64, RequestFormMoment) -> Void = { _, _ in }
    var setDateTime: (Int64, RequestFormMoment) -> Void = { _, _ in }
    var setChoices: (Int64, [String]) -> Void = { _, _ in }
    var clear: (Int64) -> Void = { _ in }
    var retryOptions: (Int64) -> Void = { _ in }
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

    @State private var picking: RequestFormFieldRow?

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

    private func editingForm(_ editing: RequestFormContentEditing) -> some View {
        Form {
            RequestFormHeaderSection(header: editing.header)
            if let banner = editing.banner {
                RequestFormBannerSection(text: banner.text.resolved, retry: banner.retry ? actions.retrySync : nil)
            }
            ForEach(editing.fields, id: \.id) { field in
                RequestFormFieldSection(field: field, actions: actions) {
                    if field.options is RequestFormOptionsFailed {
                        actions.retryOptions(field.id)
                    } else {
                        picking = field
                    }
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
        .sheet(item: Binding(get: { picking.map(PickedField.init) }, set: { picking = $0?.field })) { picked in
            let field = editing.fields.first { $0.id == picked.field.id } ?? picked.field
            RequestFieldPicker(field: field, today: editing.today, actions: actions)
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

/// A field: its label (with `*` when required) over a text field or the chosen value that opens its picker; under
/// it the app's check or my.itmo's refusal in red, else the options' state or my.itmo's hint.
private struct RequestFormFieldSection: View {
    let field: RequestFormFieldRow
    let actions: RequestFormContentActions
    let pick: () -> Void

    var body: some View {
        let label = field.required ? "\(field.label) *" : field.label
        Section {
            switch field.input {
            case .text, .number:
                TextField(
                    text: Binding(get: { actions.text?(field.id) ?? field.text }, set: { actions.setText(field.id, $0) }),
                    prompt: Text(verbatim: field.label),
                    axis: .vertical
                ) { Text(verbatim: label) }
                    .lineLimit(1...6)
                    .keyboardType(field.input == .number ? .decimalPad : .default)
                    .disabled(field.readOnly)
                    .foregroundStyle(field.readOnly ? AnyShapeStyle(.secondary) : AnyShapeStyle(.primary))
                    .accessibilityLabel(Text(verbatim: label))
                    .accessibilityIdentifier("requests.form.field")
            default:
                pickerRow(label: label)
            }
        } header: {
            Text(verbatim: label)
        } footer: {
            if let support {
                Text(verbatim: support.text)
                    .foregroundStyle(support.error ? AnyShapeStyle(ItmoColor.error) : AnyShapeStyle(.secondary))
            }
        }
    }

    private var pickable: Bool {
        guard !field.readOnly else { return false }
        if field.options is RequestFormOptionsLoading { return false }
        if let ready = field.options as? RequestFormOptionsReady, ready.options.isEmpty { return false }
        return true
    }

    private var support: (text: String, error: Bool)? {
        if let error = field.error { return (error.resolved, true) }
        if field.options is RequestFormOptionsLoading { return (AppStrings.string("requests_form_options_loading"), false) }
        if field.options is RequestFormOptionsFailed { return (AppStrings.string("requests_form_options_failed"), false) }
        if let ready = field.options as? RequestFormOptionsReady, ready.options.isEmpty {
            return (AppStrings.string("requests_form_options_empty"), false)
        }
        return field.note.map { ($0, false) }
    }

    private func pickerRow(label: String) -> some View {
        let symbol: AppSymbol = switch field.input {
        case .date: .calendarMonth
        case .dateTime: .schedule
        default: .expandMore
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
        .disabled(!pickable)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: label))
        .accessibilityValue(Text(verbatim: value))
        .accessibilityAddTraits(.isButton)
        .accessibilityIdentifier("requests.form.field")
    }
}

/// The field a picker sheet is open for.
private struct PickedField: Identifiable {
    let field: RequestFormFieldRow
    var id: Int64 { field.id }
}

/// The picker of a field in a sheet: my.itmo's options (one, or several with `requests_form_done`), a date, or a
/// date and a time. An empty date starts at today; `requests_form_clear` empties a field that is not required.
private struct RequestFieldPicker: View {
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
                                actions.clear(field.id)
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
                        actions.setChoices(field.id, [option.id])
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
            actions.setDate(field.id, Self.moment(date))
        case .dateTime:
            actions.setDateTime(field.id, Self.moment(date))
        default:
            let options = (field.options as? RequestFormOptionsReady)?.options ?? []
            actions.setChoices(field.id, options.map(\.id).filter(chosen.contains))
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
