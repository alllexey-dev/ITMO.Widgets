import Shared
import SwiftUI

extension Routes {
    /// `booking_title`, pushed on the profile's stack (docs/features/booking.md).
    static func booking(_ route: any AppRoute) -> RouteTarget {
        guard route is AppRoutes.RoomBookings else { return .notOnIOS }
        return .swiftUI { AnyView(RoomBookingsScreen()) }
    }
}
