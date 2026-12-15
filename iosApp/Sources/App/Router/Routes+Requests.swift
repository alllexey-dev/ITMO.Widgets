import Shared
import SwiftUI

extension Routes {
    /// `requests_title`, pushed on the profile's stack, and a request's sheet over it (docs/features/requests.md).
    static func requests(_ route: any AppRoute) -> RouteTarget {
        switch route {
        case is AppRoutes.Requests:
            return .swiftUI { AnyView(RequestsScreen()) }
        case let sheet as AppRoutes.RequestDetails:
            return .swiftUISheet { AnyView(RequestSheet(id: sheet.requestId)) }
        default:
            return .notOnIOS
        }
    }
}
