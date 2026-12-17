import Shared
import SwiftUI

/// `requests_new` (`AppRoutes.RequestCatalog`, docs/features/requests.md#new-request) over the shared
/// `RequestCatalogViewModel`: the search field over the catalog, which stays while the list scrolls; under it my.itmo's
/// categories as groups that unfold in place, or, while the query has a word, the templates it finds with their
/// category. A native template opens the form with a chevron; any other opens its page on my.itmo.ru, marked with
/// `openInNew` as other rows that leave for the browser.
struct RequestCatalogScreen: View {
    @Environment(AppRouter.self) private var router
    @State private var model = ObservableViewModel(RequestCatalogViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()
    /// The field's own text: bound to the ViewModel's `query`, which arrives a frame late, the field would lose the
    /// keystrokes typed meanwhile.
    @State private var query = ""

    var body: some View {
        RequestCatalogContentView(
            state: model.state,
            query: $query,
            retry: { model.viewModel.retry() },
            open: { messages.opened(router.open($0)) },
            toggle: { model.viewModel.onToggleGroup(key: $0) }
        )
        .onChange(of: query) { _, text in model.viewModel.onQueryChange(query: text) }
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
    @Binding var query: String
    var retry: () -> Void = {}
    var open: (any AppRoute) -> Void = { _ in }
    var toggle: (String) -> Void = { _ in }

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// A template's name takes at most this many lines, then ends in an ellipsis.
    private let nameLines = 3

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
                if let results = shown.results {
                    if results.isEmpty {
                        ItmoEmptyView(
                            symbol: .search,
                            title: AppStrings.string("requests_catalog_search_empty_title"),
                            description: AppStrings.string("requests_catalog_search_empty_text")
                        )
                    } else {
                        ItmoListGroup(inset: ItmoKit.padding) {
                            ForEach(results, id: \.templateId) { template($0, withCategory: true) }
                        }
                    }
                } else {
                    ForEach(shown.groups, id: \.key) { group($0) }
                }
            }
        }
        // Only a list can be searched: no field over the loading, failed and empty states. The field stays on top
        // while the list scrolls under it.
        .safeAreaInset(edge: .top, spacing: 0) {
            if state.content is RequestCatalogContentShown {
                ItmoSearchField(
                    placeholder: AppStrings.string("requests_catalog_search_hint"),
                    query: $query,
                    clearLabel: AppStrings.string("requests_catalog_search_clear")
                )
                .accessibilityIdentifier("requests.catalog.search")
                .padding(.horizontal, ItmoKit.margin)
                .padding(.vertical, ItmoSpacing.compact)
                .itmoContentColumn()
                .background(Color(.systemGroupedBackground))
            }
        }
    }

    /// A category: its header (the name, the number of templates, an arrow that turns) and, while unfolded, its
    /// templates in the same group. VoiceOver hears a heading button with the name, the count and whether it is
    /// unfolded.
    private func group(_ group: RequestCatalogGroup) -> some View {
        ItmoListGroup(inset: ItmoKit.padding) {
            ItmoRow(title: group.title, trailing: "\(group.rows.count)", action: { toggle(group.key) })
                .title(lineLimit: nameLines, emphasized: true)
                .accessory {
                    AppSymbol.expandMore.image
                        .font(.itmo(.bodySmall, emphasized: true))
                        .foregroundStyle(.tertiary)
                        .rotationEffect(.degrees(group.expanded ? 180 : 0))
                        .accessibilityHidden(true)
                }
                .accessibilityLabel(Text(verbatim: "\(group.title), \(group.count.resolved)"))
                .accessibilityValue(Text(verbatim: AppStrings.string(
                    group.expanded ? "requests_catalog_group_expanded" : "requests_catalog_group_collapsed"
                )))
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("requests.catalog.group")
            if group.expanded {
                ForEach(group.rows, id: \.templateId) { template($0, withCategory: false) }
            }
        }
        .animation(reduceMotion ? nil : .spring(response: 0.32, dampingFraction: 0.8), value: group.expanded)
    }

    /// A template's row; `withCategory` puts its category under the name (a search result).
    @ViewBuilder
    private func template(_ row: RequestCatalogRow, withCategory: Bool) -> some View {
        let subtitle = withCategory ? row.category : nil
        if row.website {
            ItmoRow(title: row.name, subtitle: subtitle, action: { open(row.route) })
                .title(lineLimit: nameLines)
                .accessory {
                    AppSymbol.openInNew.image
                        .font(.itmo(.bodySmall, emphasized: true))
                        .foregroundStyle(.tertiary)
                        .accessibilityHidden(true)
                }
                .accessibilityValue(Text(verbatim: AppStrings.string("requests_catalog_on_website")))
                .accessibilityIdentifier("requests.catalog.website")
        } else {
            ItmoRow(title: row.name, subtitle: subtitle, chevron: true, action: { open(row.route) })
                .title(lineLimit: nameLines)
                .accessibilityIdentifier("requests.catalog.row")
        }
    }
}
