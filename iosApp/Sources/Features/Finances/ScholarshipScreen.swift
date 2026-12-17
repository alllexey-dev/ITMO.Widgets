import Shared
import SwiftUI

/// `scholarship_title` (`AppRoutes.Scholarship`, docs/features/finances.md#scholarship) over the shared
/// `ScholarshipViewModel`: the assigned scholarships with their periods, then the payouts of the shown academic year
/// by month with each month's total, earlier years under `contract_past_years`. A tap on a payout unfolds its
/// accruals; its accessibility value says whether it is unfolded.
struct ScholarshipScreen: View {
    @State private var model = ObservableViewModel(ScholarshipViewModel.self, state: \.uiState)

    var body: some View {
        ScholarshipContentView(state: model.state, actions: actions)
            .refreshable {
                await model.pullRefresh({ $0.refresh(mode: .pull) }, while: { $0.uiState.value.refreshing })
            }
            .itmoDetailHeader(title: AppStrings.string("scholarship_title"), subtitle: nil)
            .observing(model)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("scholarship.screen")
    }

    private var actions: ScholarshipActions {
        ScholarshipActions(
            retry: { model.viewModel.refresh(mode: .force) },
            togglePayout: { model.viewModel.togglePayout(id: $0) },
            togglePastYears: { model.viewModel.togglePastYears() }
        )
    }
}

/// What the screen's controls do; snapshot tests pass no-ops.
struct ScholarshipActions {
    var retry: () -> Void = {}
    var togglePayout: (String) -> Void = { _ in }
    var togglePastYears: () -> Void = {}
}

/// The screen for one `ScholarshipUiState`, without the ViewModel.
struct ScholarshipContentView: View {
    let state: ScholarshipUiState
    var actions = ScholarshipActions()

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
                .accessibilityIdentifier("scholarship.error")
            case .empty:
                ItmoEmptyView(
                    symbol: .accountBalance,
                    title: AppStrings.string("scholarship_none_title"),
                    description: AppStrings.string("scholarship_none_text")
                )
            case let .shown(shown):
                if let stale = state.stale {
                    ItmoStale(since: stale.resolved) { content(shown) }
                } else {
                    content(shown)
                }
            }
        }
    }

    private func content(_ shown: ScholarshipContentShown) -> some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            if !shown.assigned.isEmpty {
                ItmoSectionHeader(title: AppStrings.string("scholarship_assigned"))
                ItmoListGroup(inset: ItmoKit.padding) {
                    ForEach(shown.assigned, id: \.id) { card in
                        ItmoRow(
                            title: card.amount.resolved,
                            subtitle: card.periods.isEmpty ? nil : card.periods.map(\.resolved).joined(separator: "\n")
                        )
                    }
                }
                if shown.noPayouts {
                    Text(verbatim: AppStrings.string("scholarship_no_payouts"))
                        .font(.itmo(.bodySmall))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, ItmoKit.padding)
                }
            }
            ForEach(shown.months, id: \.id) { month($0) }
            if let past = shown.pastYears {
                ItmoListGroup {
                    ItmoRow(
                        title: AppStrings.string("contract_past_years"),
                        symbol: .history,
                        tone: .neutral,
                        action: actions.togglePastYears
                    )
                    .accessory { Chevron(expanded: past.expanded) }
                    .accessibilityValue(Text(verbatim: past.state.resolved))
                    .accessibilityIdentifier("scholarship.past_years")
                }
                if past.expanded {
                    ForEach(Array(past.years.enumerated()), id: \.offset) { _, year in
                        Text(verbatim: year.title.resolved)
                            .font(.itmo(.labelLarge, emphasized: true))
                            .foregroundStyle(.secondary)
                            .padding(.horizontal, ItmoKit.padding)
                            .accessibilityAddTraits(.isHeader)
                        ForEach(year.months, id: \.id) { month($0) }
                    }
                }
            }
        }
    }

    /// A month's header with its total, then its payouts.
    private func month(_ month: PayoutMonth) -> some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            ItmoSectionHeader(title: month.title.resolved, count: month.total.resolved)
            ItmoListGroup(inset: ItmoKit.padding) {
                ForEach(month.payouts, id: \.id) { payout($0) }
            }
        }
    }

    /// A payout: its date and amount; unfolded, its accruals under it.
    private func payout(_ payout: PayoutRow) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            ItmoRow(
                title: payout.date.resolved,
                trailing: payout.amount.resolved,
                action: { actions.togglePayout(payout.id) }
            )
            .accessory { Chevron(expanded: payout.expanded) }
            .accessibilityValue(Text(verbatim: payout.state.resolved))
            .accessibilityIdentifier("scholarship.payout.\(payout.id)")
            if !payout.accruals.isEmpty {
                VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
                    ForEach(Array(payout.accruals.enumerated()), id: \.offset) { _, accrual in
                        HStack(alignment: .firstTextBaseline, spacing: ItmoSpacing.content) {
                            Text(verbatim: accrual.name.resolved)
                            Spacer(minLength: ItmoSpacing.compact)
                            Text(verbatim: accrual.amount.resolved)
                        }
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(.secondary)
                        .accessibilityElement(children: .combine)
                    }
                }
                .padding(.horizontal, ItmoKit.padding)
                .padding(.bottom, 11)
            }
        }
    }
}

/// The fold mark of a row, turned while unfolded; hidden from VoiceOver, which hears the row's value.
private struct Chevron: View {
    let expanded: Bool

    var body: some View {
        AppSymbol.expandMore.image
            .font(.itmo(.bodySmall, emphasized: true))
            .foregroundStyle(.tertiary)
            .rotationEffect(.degrees(expanded ? 180 : 0))
            .accessibilityHidden(true)
    }
}
