import Shared
import SwiftUI

/// `requests_new` (`AppRoutes.RequestCatalog`, docs/features/requests.md#new-request) over the shared
/// `RequestCatalogViewModel`: the templates the app fills natively, in my.itmo's names, categories and order. A row
/// opens its route: the native form today, my.itmo.ru for the other templates later (#713).
struct RequestCatalogScreen: View {
    @Environment(AppRouter.self) private var router
    @State private var model = ObservableViewModel(RequestCatalogViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()

    var body: some View {
        RequestCatalogContentView(
            state: model.state,
            retry: { model.viewModel.retry() },
            open: { messages.opened(router.open($0)) }
        )
        .itmoDetailHeader(title: AppStrings.string("requests_new"), subtitle: nil)
        .observing(model)
        .socialMessages(messages)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("requests.catalog")
    }
}

/// The catalog for one `RequestCatalogUiState`, without the ViewModel.
struct RequestCatalogContentView: View {
    let state: RequestCatalogUiState
    var retry: () -> Void = {}
    var open: (any AppRoute) -> Void = { _ in }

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
            case .empty:
                ItmoEmptyView(
                    symbol: .assignment,
                    title: AppStrings.string("requests_catalog_empty_title"),
                    description: AppStrings.string("requests_catalog_empty_text")
                )
            case let .shown(shown):
                ForEach(Array(shown.sections.enumerated()), id: \.offset) { _, section in
                    ItmoSectionHeader(title: section.title)
                    ItmoListGroup(inset: ItmoKit.padding) {
                        ForEach(section.rows, id: \.templateId) { row in
                            ItmoRow(title: row.name, chevron: true, action: { open(row.route) })
                                .accessibilityIdentifier("requests.catalog.row")
                        }
                    }
                }
            }
        }
    }
}
