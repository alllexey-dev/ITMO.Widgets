import Shared
import SwiftUI

extension Routes {
    /// `tuition_title` and `scholarship_title`, pushed on the profile's stack (docs/features/finances.md).
    static func finances(_ route: any AppRoute) -> RouteTarget {
        switch route {
        case is AppRoutes.Tuition: .swiftUI { AnyView(TuitionScreen()) }
        case is AppRoutes.Scholarship: .swiftUI { AnyView(ScholarshipScreen()) }
        default: .notOnIOS
        }
    }
}
