package dev.alllexey.itmowidgets.feature.booking.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.feature.booking.presentation.RoomBookingsSamples

// The room bookings screen in each state; the names are `<Screen>_<state>`.

internal class RoomBookingsUpcomingPreview {
    @Preview(name = "upcoming", heightDp = 1100)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.upcoming, RoomBookingsActions()) }
}

internal class RoomBookingsPastPreview {
    @Preview(name = "past", heightDp = 2000)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.pastUnfolded, RoomBookingsActions()) }
}

internal class RoomBookingsEndBeforeStartPreview {
    @Preview(name = "end-before-start", heightDp = 800)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.endBeforeStart, RoomBookingsActions()) }
}

internal class RoomBookingsPastOnlyPreview {
    @Preview(name = "past-only", heightDp = 800)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.pastOnly, RoomBookingsActions()) }
}

internal class RoomBookingsOfflinePreview {
    @Preview(name = "offline", heightDp = 1100)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.offline, RoomBookingsActions()) }
}

internal class RoomBookingsNonePreview {
    @Preview(name = "none", heightDp = 800)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.none, RoomBookingsActions()) }
}

internal class RoomBookingsFailedPreview {
    @Preview(name = "failed", heightDp = 800)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.failed, RoomBookingsActions()) }
}

internal class RoomBookingsLoadingPreview {
    @Preview(name = "loading", heightDp = 800)
    @Composable
    fun RoomBookings() = ItmoPreview { RoomBookingsScreen(RoomBookingsSamples.loading, RoomBookingsActions()) }
}
