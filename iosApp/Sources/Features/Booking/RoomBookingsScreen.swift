import Shared
import SwiftUI

/// `booking_title` (`AppRoutes.RoomBookings`, docs/features/booking.md) over the shared `RoomBookingsViewModel`: the
/// upcoming room bookings, the nearest first, then `booking_past_section` folded. Read-only.
struct RoomBookingsScreen: View {
    @State private var model = ObservableViewModel(RoomBookingsViewModel.self, state: \.uiState)

    var body: some View {
        RoomBookingsContentView(state: model.state, actions: actions)
            .refreshable {
                await model.pullRefresh({ $0.refresh(mode: .pull) }, while: { $0.uiState.value.refreshing })
            }
            .itmoDetailHeader(title: AppStrings.string("booking_title"), subtitle: nil)
            .observing(model)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("booking.screen")
    }

    private var actions: RoomBookingsActions {
        RoomBookingsActions(
            retry: { model.viewModel.refresh(mode: .force) },
            togglePast: { model.viewModel.togglePast() }
        )
    }
}

/// What the screen's controls do; snapshot tests pass no-ops.
struct RoomBookingsActions {
    var retry: () -> Void = {}
    var togglePast: () -> Void = {}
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
                    ItmoStale(since: stale.resolved) { RoomBookingsShownView(shown: shown, togglePast: actions.togglePast) }
                } else {
                    RoomBookingsShownView(shown: shown, togglePast: actions.togglePast)
                }
            }
        }
    }
}

/// The upcoming bookings, then the past ones under their folding row.
private struct RoomBookingsShownView: View {
    let shown: RoomBookingsContentShown
    let togglePast: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            ItmoSectionHeader(title: AppStrings.string("booking_upcoming_section"))
            if shown.upcoming.isEmpty {
                ItmoGroupNote(text: AppStrings.string("booking_upcoming_none"))
            } else {
                RoomBookingList(bookings: shown.upcoming)
            }
            if !shown.past.isEmpty {
                ItmoListGroup {
                    ItmoRow(
                        title: AppStrings.string("booking_past_section"),
                        symbol: .history,
                        tone: .neutral,
                        trailing: "\(shown.past.count)",
                        action: togglePast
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
                    RoomBookingList(bookings: shown.past)
                }
            }
        }
    }
}

/// Bookings on one grouped surface.
private struct RoomBookingList: View {
    let bookings: [RoomBookingCard]

    var body: some View {
        ItmoListGroup(inset: ItmoKit.padding) {
            ForEach(bookings, id: \.id) { RoomBookingRow(booking: $0) }
        }
    }
}

/// The room, then the day and hours, where it is, the event, the people, and the status pill.
private struct RoomBookingRow: View {
    let booking: RoomBookingCard

    var body: some View {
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
        .padding(.horizontal, ItmoKit.padding)
        .padding(.vertical, 11)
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
