import Shared
import SwiftUI

/// `booking_title` (`AppRoutes.RoomBookings`, docs/features/booking.md) over the shared `RoomBookingsViewModel`: the
/// upcoming room bookings, the nearest first, then `booking_past_section` folded. An own booking my.itmo still lets the
/// student cancel has `room_booking_cancel_action`, which asks first; how it ended shows at the bottom.
struct RoomBookingsScreen: View {
    @State private var model = ObservableViewModel(RoomBookingsViewModel.self, state: \.uiState)
    @State private var messages = ScheduleMessages()

    var body: some View {
        let viewModel = model.viewModel
        RoomBookingsContentView(state: model.state, actions: actions)
            .refreshable {
                await model.pullRefresh({ $0.refresh(mode: .pull) }, while: { $0.uiState.value.refreshing })
            }
            .itmoDetailHeader(title: AppStrings.string("booking_title"), subtitle: nil)
            .alert(
                Text(verbatim: AppStrings.string("room_booking_cancel_question")),
                isPresented: Binding(
                    get: { model.state.cancelQuestion != nil },
                    set: { if !$0 { viewModel.dismissCancel() } }
                ),
                presenting: model.state.cancelQuestion
            ) { _ in
                Button(role: .destructive) { viewModel.confirmCancel() } label: {
                    Text(verbatim: AppStrings.string("room_booking_cancel_action"))
                }
                Button(role: .cancel) { viewModel.dismissCancel() } label: {
                    Text(verbatim: AppStrings.string("common_back"))
                }
            } message: { question in
                Text(verbatim: question.text.resolved)
            }
            .observing(model)
            .onEvents(of: model, \.events) { event in
                switch onEnum(of: event) {
                case let .message(message): messages.show(message.text.resolved)
                }
            }
            .scheduleMessages(messages)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("booking.screen")
    }

    private var actions: RoomBookingsActions {
        RoomBookingsActions(
            retry: { model.viewModel.refresh(mode: .force) },
            togglePast: { model.viewModel.togglePast() },
            cancel: { model.viewModel.askCancel(bookingId: $0) }
        )
    }
}

/// What the screen's controls do; snapshot tests pass no-ops.
struct RoomBookingsActions {
    var retry: () -> Void = {}
    var togglePast: () -> Void = {}
    var cancel: (Int64) -> Void = { _ in }
}

/// The screen for one `RoomBookingsUiState`, without the ViewModel.
struct RoomBookingsContentView: View {
    let state: RoomBookingsUiState
    var actions = RoomBookingsActions()

    var body: some View {
        ItmoScreenStack {
            switch onEnum(of: state.content) {
            case .loading:
                ItmoLoadingView()
            case let .failed(failed):
                ItmoErrorView(
                    title: AppStrings.string("common_load_error_title"),
                    description: failed.text.resolved,
                    retry: actions.retry
                )
                .accessibilityIdentifier("booking.error")
            case .noBookings:
                ItmoEmptyView(
                    symbol: .eventAvailable,
                    title: AppStrings.string("booking_none_title"),
                    description: AppStrings.string("booking_none_text")
                )
            case let .shown(shown):
                if let stale = state.stale {
                    ItmoStale(since: stale.resolved) { RoomBookingsShownView(shown: shown, actions: actions) }
                } else {
                    RoomBookingsShownView(shown: shown, actions: actions)
                }
            }
        }
    }
}

/// The upcoming bookings, then the past ones under their folding row.
private struct RoomBookingsShownView: View {
    let shown: RoomBookingsContentShown
    let actions: RoomBookingsActions

    var body: some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            ItmoSectionHeader(title: AppStrings.string("booking_upcoming_section"))
            if shown.upcoming.isEmpty {
                ItmoGroupNote(text: AppStrings.string("booking_upcoming_none"))
            } else {
                RoomBookingList(bookings: shown.upcoming, cancel: actions.cancel)
            }
            if !shown.past.isEmpty {
                ItmoListGroup {
                    ItmoRow(
                        title: AppStrings.string("booking_past_section"),
                        symbol: .history,
                        tone: .neutral,
                        trailing: "\(shown.past.count)",
                        action: actions.togglePast
                    )
                    .accessory {
                        AppSymbol.expandMore.image
                            .font(.itmo(.bodySmall, emphasized: true))
                            .foregroundStyle(.tertiary)
                            .rotationEffect(.degrees(shown.pastExpanded ? 180 : 0))
                            .accessibilityHidden(true)
                    }
                    .accessibilityValue(Text(verbatim: AppStrings.string(
                        shown.pastExpanded ? "contract_past_years_expanded" : "contract_past_years_collapsed"
                    )))
                    .accessibilityIdentifier("booking.past")
                }
                .padding(.top, ItmoSpacing.related)
                if shown.pastExpanded {
                    RoomBookingList(bookings: shown.past, cancel: actions.cancel)
                }
            }
        }
    }
}

/// Bookings on one grouped surface.
private struct RoomBookingList: View {
    let bookings: [RoomBookingCard]
    let cancel: (Int64) -> Void

    var body: some View {
        ItmoListGroup(inset: ItmoKit.padding) {
            ForEach(bookings, id: \.id) { RoomBookingRow(booking: $0, cancel: cancel) }
        }
    }
}

/// The room, then the day and hours, where it is, the event, the people, and the status pill; under an own booking
/// my.itmo still lets the student cancel, `room_booking_cancel_action` (a spinner while that is on its way).
private struct RoomBookingRow: View {
    let booking: RoomBookingCard
    let cancel: (Int64) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.related) {
            details
            if booking.cancellable {
                Button { cancel(booking.id) } label: {
                    Text(verbatim: AppStrings.string("room_booking_cancel_action"))
                        .opacity(booking.cancelling ? 0 : 1)
                        .overlay { if booking.cancelling { ProgressView() } }
                        .frame(minHeight: ItmoMetrics.touchTarget)
                }
                .buttonStyle(.bordered)
                .itmoTint()
                .allowsHitTesting(!booking.cancelling)
                .accessibilityIdentifier("booking.cancel")
            }
        }
        .padding(.horizontal, ItmoKit.padding)
        .padding(.vertical, 11)
    }

    private var details: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(verbatim: booking.room.resolved)
                .font(.itmo(.bodyLarge))
                .foregroundStyle(.primary)
            Text(verbatim: booking.time.resolved)
                .font(.itmo(.bodyMedium, emphasized: true))
                .foregroundStyle(.secondary)
            ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                Text(verbatim: line)
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
            }
            ItmoStatusPill(pill: ItmoPill(text: booking.status.resolved, tone: booking.tone.itmo))
                .padding(.top, 4)
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private var lines: [String] {
        ([booking.place, booking.event].compactMap { $0 } + booking.people).map(\.resolved)
    }
}

private extension BookingTone {
    var itmo: ItmoTone {
        switch self {
        case .neutral: .neutral
        case .done: .ok
        case .attention: .warn
        case .failed: .bad
        }
    }
}
