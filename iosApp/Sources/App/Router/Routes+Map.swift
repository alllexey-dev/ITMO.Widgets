import Shared
import SwiftUI

extension Routes {
    /// The campus map, pushed on the selected tab's stack over the whole screen (docs/features/map.md), and the
    /// booking form of a room, a SwiftUI form sheet over it (`RoomBookingFormSheet.swift`).
    static func map(_ route: any AppRoute) -> RouteTarget {
        switch route {
        case let map as AppRoutes.CampusMap:
            return .fullScreen { AnyView(CampusMapScreen(route: map)) }
        case let form as AppRoutes.RoomBookingForm:
            return .swiftUISheet { AnyView(RoomBookingFormSheet(route: form)) }
        default:
            return .notOnIOS
        }
    }
}
