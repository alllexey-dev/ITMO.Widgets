import Shared
import SwiftUI

/// `requests_title` (`AppRoutes.Requests`, docs/features/requests.md) over the shared `RequestsViewModel`: the
/// student's own requests, newest filed first, each with its dates, my.itmo's status in a pill and the office's
/// comment in full; `requests_open_count` under the title. A row opens the request's sheet (`RequestSheet`); the `+`
/// in the bar and the empty state's button open `requests_new` (`RequestCatalogScreen`).
struct RequestsScreen: View {
    @Environment(AppRouter.self) private var router
    @State private var model = ObservableViewModel(RequestsViewModel.self, state: \.uiState)

    var body: some View {
        RequestsContentView(
            state: model.state,
            retry: { model.viewModel.refresh(mode: .force) },
            open: { router.open(AppRoutes.RequestDetails(requestId: $0)) },
            new: newRequest
        )
            .refreshable {
                await model.pullRefresh({ $0.refresh(mode: .pull) }, while: { $0.uiState.value.refreshing })
            }
            .itmoDetailHeader(title: AppStrings.string("requests_title"), subtitle: model.state.open?.resolved)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: newRequest) { AppSymbol.add.image }
                        .accessibilityLabel(Text(verbatim: AppStrings.string("requests_new")))
                        .accessibilityIdentifier("requests.new")
                }
            }
            .observing(model)
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("requests.screen")
    }

    private func newRequest() {
        router.open(AppRoutes.RequestCatalog.shared)
    }
}

/// The screen for one `RequestsUiState`, without the ViewModel.
struct RequestsContentView: View {
    let state: RequestsUiState
    var retry: () -> Void = {}
    var open: (Int64) -> Void = { _ in }
    var new: () -> Void = {}

    var body: some View {
        ItmoScreenStack {
            switch onEnum(of: state.content) {
            case .loading:
                ItmoLoadingView()
            case let .failed(failed):
                ItmoErrorView(
                    title: AppStrings.string("common_load_error_title"),
                    description: failed.text.resolved,
                    retry: retry
                )
                .accessibilityIdentifier("requests.error")
            case .empty:
                ItmoEmptyView(
                    symbol: .assignment,
                    title: AppStrings.string("requests_empty_title"),
                    description: AppStrings.string("requests_empty_text"),
                    action: (AppStrings.string("requests_new"), new)
                )
            case let .shown(shown):
                if let stale = state.stale {
                    ItmoStale(since: stale.resolved) { rows(shown.rows) }
                } else {
                    rows(shown.rows)
                }
            }
        }
    }

    private func rows(_ rows: [RequestRow]) -> some View {
        ItmoListGroup(inset: ItmoKit.padding) {
            ForEach(rows, id: \.id) { row in
                Button { open(row.id) } label: { RequestRowView(row: row).contentShape(.rect) }
                    .buttonStyle(.plain)
            }
        }
    }
}

/// One request: the name, the dates, the status pill and the comment, read as one element; a tap opens its sheet.
private struct RequestRowView: View {
    let row: RequestRow

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(verbatim: row.name)
                .font(.itmo(.bodyLarge))
            Text(verbatim: row.dates.resolved)
                .font(.itmo(.bodyMedium))
                .foregroundStyle(.secondary)
            ItmoStatusPill(pill: ItmoPill(text: row.status.resolved, tone: row.tone.kit))
                .padding(.top, 4)
            if let notice = row.notice {
                Text(verbatim: notice)
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
                    .padding(.top, 4)
            }
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, ItmoKit.padding)
        .padding(.vertical, 11)
        .frame(minHeight: 52)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("requests.row")
    }
}

extension RequestStatusTone {
    var kit: ItmoTone {
        switch self {
        case .pending: .primary
        case .processed: .ok
        case .rejected: .bad
        case .withdrawn: .neutral
        }
    }
}
