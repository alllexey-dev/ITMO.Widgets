import Shared
import SwiftUI

/// The booking form of a room (`AppRoutes.RoomBookingForm`, from `map_booking_book` on the map's room card,
/// docs/features/map.md "Booking") over the shared `RoomBookingFormViewModel`, a form sheet at full height as on
/// Android: a drag down does not close it, the close button asks `map_book_discard_title` before typed data is dropped,
/// and nothing closes it while the booking or its check is on its way. The day, the start and the end (busy and past half
/// hours disabled), the name, the participants and the phone; `map_book_next` checks the rules, then the confirmation
/// names the room and the time before `map_booking_book` sends anything; the result says how it ended.
struct RoomBookingFormSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var model: ObservableViewModel<RoomBookingFormViewModel, RoomBookingFormUiState>
    @State private var discarding = false

    init(route: AppRoutes.RoomBookingForm) {
        _model = State(initialValue: ObservableViewModel(state: \.uiState) { store in
            let parameters: [Any?] = CampusMapIosModuleKt.roomBookingFormParameters(route: route)
            guard let model = store.resolve(type: RoomBookingFormViewModel.self, parameters: parameters)
                as? RoomBookingFormViewModel else {
                preconditionFailure("Koin resolved no RoomBookingFormViewModel")
            }
            return model
        })
    }

    var body: some View {
        let state = model.state
        let viewModel = model.viewModel
        // The fields read the ViewModel's current value, which an edit changes at once, not the observed one.
        let current = { viewModel.uiState.value.content as? RoomBookingFormContentEdit }
        NavigationStack {
            RoomBookingFormContentView(
                state: state,
                actions: RoomBookingFormContentActions(
                    retry: { viewModel.retry() },
                    retryDay: { viewModel.retryDay() },
                    date: { viewModel.pickDate(date: $0) },
                    start: { viewModel.pickStart(start: $0) },
                    end: { viewModel.pickEnd(end: $0) },
                    loadCoBookers: { viewModel.loadCoBookers() },
                    coBookers: { viewModel.setCoBookers(keys: $0) },
                    next: { viewModel.next() },
                    back: { viewModel.back() },
                    send: { viewModel.send() },
                    check: { viewModel.check() },
                    close: { dismiss() }
                ),
                name: Binding(get: { current()?.name ?? "" }, set: { viewModel.setName(name: $0) }),
                participants: Binding(get: { current()?.participants ?? "" }, set: { viewModel.setParticipants(text: $0) }),
                phone: Binding(get: { current()?.phone ?? "" }, set: { viewModel.setPhone(phone: $0) })
            )
            .roomBookingFormChrome(state: state) {
                if viewModel.hasChanges() { discarding = true } else { dismiss() }
            }
        }
        .presentationDetents([.large])
        .interactiveDismissDisabled()
        .alert(Text(verbatim: AppStrings.string("map_book_discard_title")), isPresented: $discarding) {
            Button(role: .destructive) { dismiss() } label: { Text(verbatim: AppStrings.string("map_book_discard")) }
            Button(role: .cancel) {} label: { Text(verbatim: AppStrings.string("common_cancel")) }
        }
        .observing(model)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("map.book")
    }
}

extension View {
    /// The form's bar: `map_book_title` over the room's floor and building, and the close button, off while
    /// `RoomBookingFormUiState.canClose` is false.
    func roomBookingFormChrome(state: RoomBookingFormUiState, close: @escaping () -> Void = {}) -> some View {
        navigationTitle(Text(verbatim: state.title.resolved))
            .navigationSubtitle(Text(verbatim: state.place.resolved))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(role: .close, action: close)
                        .disabled(!state.canClose)
                        .accessibilityLabel(Text(verbatim: AppStrings.string("common_close")))
                        .accessibilityIdentifier("map.book.close")
                }
            }
    }
}

struct RoomBookingFormContentActions {
    var retry: () -> Void = {}
    var retryDay: () -> Void = {}
    var date: (Kotlinx_datetimeLocalDate) -> Void = { _ in }
    var start: (Kotlinx_datetimeLocalTime) -> Void = { _ in }
    var end: (Kotlinx_datetimeLocalTime) -> Void = { _ in }
    var loadCoBookers: () -> Void = {}
    var coBookers: ([String]) -> Void = { _ in }
    var next: () -> Void = {}
    var back: () -> Void = {}
    var send: () -> Void = {}
    var check: () -> Void = {}
    var close: () -> Void = {}
}

/// The form for one `RoomBookingFormUiState`, without the ViewModel: the step's content, its buttons at the bottom.
struct RoomBookingFormContentView: View {
    let state: RoomBookingFormUiState
    var actions = RoomBookingFormContentActions()
    @Binding var name: String
    @Binding var participants: String
    @Binding var phone: String

    var body: some View {
        switch onEnum(of: state.content) {
        case .loading:
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        case let .failed(failed):
            ItmoErrorView(
                title: AppStrings.string("common_load_error_title"),
                description: failed.text.resolved,
                retry: actions.retry
            )
        case let .unavailable(unavailable):
            ItmoEmptyView(symbol: .info, title: unavailable.text.resolved)
        case let .edit(edit):
            editForm(edit)
        case let .confirm(confirm):
            confirmForm(confirm)
        case let .result(result):
            resultForm(result)
        }
    }

    private func editForm(_ edit: RoomBookingFormContentEdit) -> some View {
        Form {
            Section {
                ItmoChips(chips: edit.days.map { ItmoChip(label: $0.label.resolved, selected: $0.selected) }) { index in
                    actions.date(edit.days[index].date)
                }
                .padding(.vertical, ItmoSpacing.related)
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier("map.book.days")
                BookingDayView(availability: edit.day, retry: actions.retryDay)
                    .padding(.vertical, ItmoSpacing.related)
                timeMenu(
                    label: "map_book_start", choices: edit.starts, picked: edit.start, pick: actions.start, identifier: "map.book.start"
                )
                timeMenu(label: "map_book_end", choices: edit.ends, picked: edit.end, pick: actions.end, identifier: "map.book.end")
            } header: {
                Text(verbatim: AppStrings.string("map_book_day"))
            } footer: {
                if let error = edit.timeError { Text(verbatim: error.resolved).foregroundStyle(ItmoColor.error) }
            }
            Section {
                TextField(text: $name, prompt: Text(verbatim: AppStrings.string("map_book_name")), axis: .vertical) {
                    Text(verbatim: AppStrings.string("map_book_name"))
                }
                .lineLimit(1...3)
                .textInputAutocapitalization(.sentences)
                .accessibilityIdentifier("map.book.name")
            } header: {
                Text(verbatim: AppStrings.string("map_book_name"))
            } footer: {
                if let error = edit.nameError { Text(verbatim: error.resolved).foregroundStyle(ItmoColor.error) }
            }
            Section {
                TextField(text: $participants, prompt: Text(verbatim: edit.participantsHint.resolved)) {
                    Text(verbatim: AppStrings.string("map_book_participants"))
                }
                .keyboardType(.numberPad)
                .accessibilityIdentifier("map.book.participants")
            } header: {
                Text(verbatim: AppStrings.string("map_book_participants"))
            } footer: {
                Text(verbatim: (edit.participantsError ?? edit.participantsHint).resolved)
                    .foregroundStyle(edit.participantsError == nil ? Color.secondary : ItmoColor.error)
            }
            if let friends = edit.coBookers {
                Section {
                    BookingCoBookersField(field: friends, actions: actions)
                } header: {
                    Text(verbatim: AppStrings.string("map_book_co_bookers"))
                } footer: {
                    if let notice = edit.coBookersNotice { Text(verbatim: notice.resolved).foregroundStyle(ItmoColor.error) }
                }
            } else if let notice = edit.coBookersNotice {
                Text(verbatim: notice.resolved).foregroundStyle(ItmoColor.error)
            }
            Section {
                TextField(text: $phone, prompt: Text(verbatim: AppStrings.string("map_book_phone_hint"))) {
                    Text(verbatim: AppStrings.string("map_book_phone"))
                }
                .keyboardType(.phonePad)
                .textContentType(.telephoneNumber)
                .accessibilityIdentifier("map.book.phone")
            } header: {
                Text(verbatim: AppStrings.string("map_book_phone"))
            } footer: {
                VStack(alignment: .leading, spacing: ItmoSpacing.related) {
                    if let error = edit.phoneError { Text(verbatim: error.resolved).foregroundStyle(ItmoColor.error) }
                    Text(verbatim: edit.approval.resolved)
                }
            }
        }
        .itmoTint()
        .safeAreaInset(edge: .bottom) {
            footer {
                primary("map_book_next", identifier: "map.book.next", action: actions.next).disabled(!edit.canContinue)
            }
        }
    }

    /// A time field: the picked half hour, and a menu of the day's half hours with the busy and past ones disabled.
    private func timeMenu(
        label: String,
        choices: [TimeChoice],
        picked: Kotlinx_datetimeLocalTime?,
        pick: @escaping (Kotlinx_datetimeLocalTime) -> Void,
        identifier: String
    ) -> some View {
        let title = AppStrings.string(label)
        let value = choices.first { $0.time == picked }?.label ?? "—"
        return Menu {
            ForEach(choices.indices, id: \.self) { index in
                let choice = choices[index]
                Button { pick(choice.time) } label: {
                    if choice.time == picked {
                        Label { Text(verbatim: choice.label) } icon: { AppSymbol.check.image }
                    } else {
                        Text(verbatim: choice.label)
                    }
                }
                .disabled(!choice.enabled)
            }
        } label: {
            LabeledContent {
                Text(verbatim: value).monospacedDigit().foregroundStyle(ItmoColor.primary)
            } label: {
                Text(verbatim: title).foregroundStyle(Color.primary)
            }
        }
        .accessibilityLabel(Text(verbatim: title))
        .accessibilityValue(Text(verbatim: value))
        .accessibilityIdentifier(identifier)
    }

    private func confirmForm(_ confirm: RoomBookingFormContentConfirm) -> some View {
        Form {
            Section {
                ForEach(confirm.rows.indices, id: \.self) { index in
                    let row = confirm.rows[index]
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: row.label.resolved).font(.itmo(.labelMedium)).foregroundStyle(.secondary)
                        Text(verbatim: row.value.resolved).font(.itmo(.bodyLarge))
                    }
                    .padding(.vertical, 2)
                    .accessibilityElement(children: .combine)
                }
            } header: {
                Text(verbatim: AppStrings.string("map_book_confirm_title"))
            } footer: {
                Text(verbatim: confirm.approval.resolved)
            }
        }
        .itmoTint()
        .disabled(confirm.sending)
        .accessibilityIdentifier("map.book.confirm")
        .safeAreaInset(edge: .bottom) {
            footer {
                ItmoProgressButton(
                    title: AppStrings.string("map_booking_book"), isInProgress: confirm.sending, action: actions.send
                )
                .accessibilityIdentifier("map.book.send")
                secondary("common_back", identifier: "map.book.back", action: actions.back).disabled(confirm.sending)
            }
        }
    }

    private func resultForm(_ result: RoomBookingFormContentResult) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: ItmoSpacing.content) {
                Text(verbatim: result.title.resolved).font(.itmo(.titleLarge, emphasized: true))
                Text(verbatim: result.text.resolved).font(.itmo(.bodyLarge))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(ItmoSpacing.group)
        }
        .background(Color(.systemGroupedBackground))
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("map.book.result")
        .safeAreaInset(edge: .bottom) {
            footer {
                switch result.outcome {
                case .booked:
                    primary("map_book_finish", identifier: "map.book.finish", action: actions.close)
                case .refused, .failed:
                    primary("map_book_back", identifier: "map.book.back", action: actions.back)
                    secondary("common_close", identifier: "map.book.dismiss", action: actions.close)
                case .unconfirmed:
                    ItmoProgressButton(
                        title: AppStrings.string("map_book_check"), isInProgress: result.checking, action: actions.check
                    )
                    .accessibilityIdentifier("map.book.check")
                    secondary("common_close", identifier: "map.book.dismiss", action: actions.close).disabled(result.checking)
                }
            }
        }
    }

    private func footer(@ViewBuilder content: () -> some View) -> some View {
        VStack(spacing: ItmoSpacing.related) { content() }
            .padding(.horizontal, ItmoSpacing.group)
            .padding(.vertical, ItmoSpacing.content)
            .frame(maxWidth: .infinity)
            .background(Color(.systemGroupedBackground))
            .itmoTint()
    }

    private func primary(_ key: String, identifier: String, action: @escaping () -> Void) -> some View {
        ItmoProgressButton(title: AppStrings.string(key), action: action).accessibilityIdentifier(identifier)
    }

    private func secondary(_ key: String, identifier: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(verbatim: AppStrings.string(key))
                .font(.itmo(.labelLarge))
                .padding(.vertical, ItmoSpacing.compact)
                .frame(maxWidth: .infinity, minHeight: ItmoMetrics.touchTarget)
        }
        .buttonStyle(.bordered)
        .buttonBorderShape(.roundedRectangle(radius: ItmoCorner.large))
        .accessibilityIdentifier(identifier)
    }
}

/// Search and draft checkmarks belong to this picker, not navigation or scene storage.
private struct BookingCoBookersField: View {
    let field: BookingCoBookers
    let actions: RoomBookingFormContentActions
    @State private var open = false

    var body: some View {
        let value = field.summary?.resolved ?? AppStrings.string("map_book_co_bookers_choose")
        Button {
            open = true
            actions.loadCoBookers()
        } label: {
            HStack {
                Text(verbatim: value)
                    .foregroundStyle(field.selected.isEmpty ? ItmoColor.primary : Color.primary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                AppSymbol.search.image.accessibilityHidden(true)
            }
            .contentShape(.rect)
        }
        .accessibilityLabel(Text(verbatim: AppStrings.string("map_book_co_bookers")))
        .accessibilityValue(Text(verbatim: value))
        .accessibilityIdentifier("map.book.coBookers")
        .sheet(isPresented: $open) {
            BookingCoBookerPicker(field: field, actions: actions)
        }
    }
}

private struct BookingCoBookerPicker: View {
    let field: BookingCoBookers
    let actions: RoomBookingFormContentActions
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var chosen = Set<String>()

    var body: some View {
        NavigationStack {
            choices
                .searchable(
                    text: $query,
                    placement: .navigationBarDrawer(displayMode: .always),
                    prompt: Text(verbatim: AppStrings.string("map_book_co_bookers_search"))
                )
                .navigationTitle(Text(verbatim: AppStrings.string("map_book_co_bookers")))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(role: .cancel) { dismiss() } label: { Text(verbatim: AppStrings.string("common_cancel")) }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button {
                            actions.coBookers(Array(chosen))
                            dismiss()
                        } label: { Text(verbatim: AppStrings.string("map_book_finish")) }
                        .disabled(field.loading || field.failed)
                    }
                }
        }
        .itmoTint()
        .onAppear { chosen = Set(field.selectedKeys) }
        .accessibilityIdentifier("map.book.coBookers.picker")
    }

    @ViewBuilder private var choices: some View {
        if field.loading {
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if field.failed {
            Button(action: actions.loadCoBookers) {
                Text(verbatim: AppStrings.string("map_book_co_bookers_failed"))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            let results = field.search(query: query)
            if results.isEmpty {
                ContentUnavailableView {
                    Text(verbatim: AppStrings.string(field.choices.isEmpty ? "map_book_co_bookers_empty" : "map_search_empty"))
                }
            } else {
                List(results, id: \.key) { friend in
                    let selected = chosen.contains(friend.key)
                    Button {
                        if selected { chosen.remove(friend.key) } else { chosen.insert(friend.key) }
                    } label: {
                        HStack {
                            Text(verbatim: friend.label.resolved).frame(maxWidth: .infinity, alignment: .leading)
                            if selected { AppSymbol.check.image.foregroundStyle(ItmoColor.primary) }
                        }
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
        }
    }
}
