import Shared
import SwiftUI

/// `me_isu_hub` (`AppRoutes.Isu`, docs/features/me.md), pushed from `itmo_services_title`: one group with the ISU
/// messages, the Wi-Fi sheet and the site in the app's browser, each opened through the router; a key the demo
/// refuses says so.
struct IsuHubScreen: View {
    @Environment(AppRouter.self) private var router
    @State private var messages = SocialMessages()

    var body: some View {
        IsuHubContent(open: { messages.opened(router.open($0)) })
            .itmoDetailHeader(title: AppStrings.string("me_isu_hub"), subtitle: nil)
            .socialMessages(messages)
    }
}

/// The screen without the router; snapshot tests pass a no-op.
struct IsuHubContent: View {
    var open: (any AppRoute) -> Void = { _ in }

    var body: some View {
        ItmoScreenStack {
            ItmoListGroup {
                ItmoRow(
                    title: AppStrings.string("me_isu_messages"),
                    subtitle: AppStrings.string("me_isu_messages_subtitle"),
                    symbol: .mail,
                    tone: .neutral,
                    chevron: true,
                    action: { open(AppRoutes.IsuMessages.shared) }
                )
                .accessibilityIdentifier("isu_messages_row")
                ItmoRow(
                    title: AppStrings.string("me_wifi"),
                    subtitle: AppStrings.string("me_wifi_subtitle"),
                    symbol: .wifi,
                    tone: .neutral,
                    chevron: true,
                    action: { open(AppRoutes.Wifi.shared) }
                )
                .accessibilityIdentifier("wifi_row")
                ItmoRow(
                    title: AppStrings.string("me_isu_site"),
                    subtitle: AppStrings.string("me_isu_site_subtitle"),
                    symbol: .brandItmo,
                    tone: .neutral,
                    chevron: true,
                    action: { open(AppRoutes.ItmoWeb(url: ItmoSite.isu.url)) }
                )
                .accessibilityIdentifier("isu_site_row")
            }
            .padding(.top, ItmoSpacing.compact)
        }
        .accessibilityIdentifier("isu_hub")
    }
}
