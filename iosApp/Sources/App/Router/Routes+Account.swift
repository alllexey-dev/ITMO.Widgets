import Shared
import SwiftUI

extension Routes {
    /// Sign-in and the first-run flow are gate surfaces; the browser of the university websites, `itmo_services_title`, the
    /// devices screen, a connected client, the account deletion and `me_contacts` are SwiftUI screens on the tab's stack,
    /// so is `me_isu_hub`, the pairing sheet a route sheet with its link, the Wi-Fi sheet, the VT account sheet and the
    /// contact editor route sheets. The demo refuses all but the gate, the account deletion and these two sheets before the map (`ShellGate`).
    static func account(_ route: any AppRoute) -> RouteTarget {
        switch route {
        case is AppRoutes.Auth, is AppRoutes.Onboarding:
            return .gate
        case let web as AppRoutes.ItmoWeb:
            return .swiftUI { AnyView(ItmoWebScreen(url: web.url)) }
        case is AppRoutes.ItmoServices:
            return .swiftUI { AnyView(ItmoServicesScreen()) }
        case let pairing as AppRoutes.Pairing:
            return .swiftUISheet { AnyView(PairingSheet(link: pairing.link, appLink: pairing.appLink)) }
        case is AppRoutes.Devices:
            return .swiftUI { AnyView(DevicesScreen()) }
        case let connection as AppRoutes.Connection:
            return .swiftUI { AnyView(ConnectedClientScreen(id: connection.id)) }
        case is AppRoutes.AccountDeletion:
            return .swiftUI { AnyView(AccountDeletionScreen()) }
        case is AppRoutes.Isu:
            return .swiftUI { AnyView(IsuHubScreen()) }
        case is AppRoutes.Wifi:
            return .swiftUISheet { AnyView(WifiSheet()) }
        case is AppRoutes.SeAccount:
            return .swiftUISheet { AnyView(SeAccountSheet()) }
        case is AppRoutes.MyContacts:
            return .swiftUI { AnyView(MyContactsScreen()) }
        case let editor as AppRoutes.MyContactEditor:
            return .swiftUISheet { AnyView(MyContactEditorSheet(id: editor.id)) }
        default:
            return .notOnIOS
        }
    }
}
