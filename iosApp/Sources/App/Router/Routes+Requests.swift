import Shared
import SwiftUI

extension Routes {
    /// `requests_title`, pushed on the profile's stack, a request's sheet over it, and `requests_new` with the native
    /// forms pushed over the list (docs/features/requests.md).
    static func requests(_ route: any AppRoute) -> RouteTarget {
        switch route {
        case is AppRoutes.Requests:
            return .swiftUI { AnyView(RequestsScreen()) }
        case let sheet as AppRoutes.RequestDetails:
            return .swiftUISheet { AnyView(RequestSheet(id: sheet.requestId)) }
        case is AppRoutes.RequestCatalog:
            return .swiftUI { AnyView(RequestCatalogScreen()) }
        case let form as AppRoutes.RequestForm:
            return .swiftUI { AnyView(RequestFormScreen(templateId: form.templateId)) }
        default:
            return .notOnIOS
        }
    }
}
