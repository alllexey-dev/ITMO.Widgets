import Shared
import SwiftUI

extension Routes {
    /// `requests_title`, pushed on the profile's stack (docs/features/requests.md).
    static func requests(_ route: any AppRoute) -> RouteTarget {
        guard route is AppRoutes.Requests else { return .notOnIOS }
        return .swiftUI { AnyView(RequestsScreen()) }
    }
}
