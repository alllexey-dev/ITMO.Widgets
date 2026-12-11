import Shared
import SwiftUI

/// `itmo_services_title` (`AppRoutes.ItmoServices`, docs/features/itmo-web.md) over the shared `ItmoServicesViewModel`,
/// pushed from the profile: the university websites the app's browser opens. Without an ITMO.ID session on the
/// phone a notice offers `BarsLoginSheet`; the screen asks again each time it shows and after the sign-in. A site
/// the demo refuses says so.
struct ItmoServicesScreen: View {
    @Environment(AppRouter.self) private var router
    @State private var model = ObservableViewModel(ItmoServicesViewModel.self, state: \.uiState)
    @State private var messages = SocialMessages()
    @State private var showsSignIn = false

    var body: some View {
        ItmoServicesContent(
            state: model.state,
            open: { messages.opened(router.open($0)) },
            signIn: { showsSignIn = true }
        )
        .itmoDetailHeader(title: AppStrings.string("itmo_services_title"), subtitle: nil)
        .sheet(isPresented: $showsSignIn) {
            BarsLoginSheet(title: AppStrings.string("auth_web_title")) {
                showsSignIn = false
                model.viewModel.refresh()
            }
        }
        .socialMessages(messages)
        .observing(model)
        .onAppear { model.viewModel.refresh() }
    }
}

/// The screen without the view model and the router; snapshot tests pass a state and no-ops. The sign-in notice,
/// the two cards of `ItmoSites.cards` side by side (stacked at accessibility sizes), then `state.more` as rows.
/// The ISU card opens the ISU screen (messages, Wi-Fi, the site), every other site its page in the browser. For a
/// student of the VT department's faculty (`state.vtStudent`) the rows end with its sites, and the row
/// `se_account_title` under `se.ifmo.ru` opens the sheet with the department's login and password.
struct ItmoServicesContent: View {
    var state = ItmoServicesUiState(signInNeeded: false, vtStudent: false)
    var open: (any AppRoute) -> Void = { _ in }
    var signIn: () -> Void = {}

    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        ItmoScreenStack {
            VStack(alignment: .leading, spacing: ItmoKit.gap) {
                if state.signInNeeded {
                    ItmoActionCard(
                        title: AppStrings.string("itmo_services_sign_in_title"),
                        reason: AppStrings.string("itmo_services_sign_in_text"),
                        action: (AppStrings.string("auth_login_itmo_id"), signIn),
                        symbol: .login
                    )
                    .accessibilityElement(children: .contain)
                    .accessibilityIdentifier("itmoServices.signIn")
                }
                cards
            }
            .padding(.top, ItmoSpacing.compact)
            ItmoSectionHeader(title: AppStrings.string("itmo_services_more"))
            ItmoListGroup {
                ForEach(state.more, id: \.id) { site in
                    ItmoRow(
                        title: AppStrings.string(site.titleKey),
                        subtitle: site.subtitleKey.map { AppStrings.string($0) },
                        symbol: site.icon.symbol,
                        tone: .neutral,
                        chevron: true,
                        action: { open(site.route) }
                    )
                    .accessibilityIdentifier("itmoServices.site.\(site.id)")
                    if site == .se {
                        // Not a site: the sheet with the login and the password its `/passwd` page shows.
                        ItmoRow(
                            title: AppStrings.string("se_account_title"),
                            subtitle: AppStrings.string("se_account_subtitle"),
                            symbol: .key,
                            tone: .neutral,
                            chevron: true,
                            action: { open(AppRoutes.SeAccount.shared) }
                        )
                        .accessibilityIdentifier("itmoServices.seAccount")
                    }
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("itmoServices.screen")
    }

    private var cards: some View {
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(spacing: ItmoKit.gap))
            : AnyLayout(HStackLayout(alignment: .top, spacing: ItmoKit.gap))
        return layout {
            ForEach(ItmoSites.shared.cards, id: \.id) { site in
                card(site)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private func card(_ site: ItmoSite) -> some View {
        let tone: ItmoTone = site == .isu ? .tertiary : .primary
        return Button {
            open(site == .isu ? AppRoutes.Isu.shared : site.route)
        } label: {
            ItmoCard(tone: tone) {
                VStack(spacing: ItmoSpacing.compact) {
                    site.icon.symbol.image
                        .font(.itmo(.headlineLarge))
                        .foregroundStyle(tone.color)
                        .accessibilityHidden(true)
                    Text(verbatim: AppStrings.string(site.titleKey))
                        .font(.itmo(.titleMedium, emphasized: true))
                        .foregroundStyle(.primary)
                        .multilineTextAlignment(.center)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .frame(maxHeight: .infinity)
            .contentShape(.rect(cornerRadius: ItmoKit.cardCorner))
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
        .accessibilityIdentifier("itmoServices.card.\(site.id)")
    }
}
