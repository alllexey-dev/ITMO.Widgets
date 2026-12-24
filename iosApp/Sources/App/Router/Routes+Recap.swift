import Shared
import SwiftUI

extension Routes {
    /// The year recap over the whole shell (temporary, docs/features/recap.md).
    static func recap(_ route: any AppRoute) -> RouteTarget {
        guard route is RecapRoutes.Recap else { return .notOnIOS }
        return .cover { AnyView(RecapScreen()) }
    }
}
