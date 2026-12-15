package dev.alllexey.itmowidgets.core.schedule

import kotlinx.coroutines.flow.Flow

/** Local presentation preferences shared by Schedule and its widgets; they do not grant Backend access. */
interface SchedulePreferencesRepository {

    fun observeSportAutoSignEnabled(): Flow<Boolean>

    /** The own room bookings as rows of the own schedule, Сегодня and the schedule widgets; on by default. */
    fun observeRoomBookingsEnabled(): Flow<Boolean>
}
