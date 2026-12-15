package dev.alllexey.itmowidgets.core.testing

import dev.alllexey.itmowidgets.core.schedule.SchedulePreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** [enabled] is the sport queue rows, [roomBookings] the room booking rows (off unless a test turns them on). */
class FakeSchedulePreferencesRepository(enabled: Boolean = false, roomBookings: Boolean = false) : SchedulePreferencesRepository {
    val enabled = MutableStateFlow(enabled)
    val roomBookings = MutableStateFlow(roomBookings)
    override fun observeSportAutoSignEnabled() = enabled
    override fun observeRoomBookingsEnabled() = roomBookings
}
