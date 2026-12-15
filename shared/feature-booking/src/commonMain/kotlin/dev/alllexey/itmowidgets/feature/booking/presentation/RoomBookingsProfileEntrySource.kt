package dev.alllexey.itmowidgets.feature.booking.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingAgenda
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingRepository
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import dev.alllexey.itmowidgets.shared.feature.booking.BookingStrings
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

/**
 * `Брони аудиторий` in Профиль: shown while the stored answer has a booking of any status, with the start of the
 * nearest upcoming one at the end (`17 дек., 12:00`) and nothing there without one. A Профиль that finds no answer or
 * one older than [REFRESH_AFTER] asks my.itmo again, so a booking made on the site shows on its own; a failure leaves
 * the stored answer as it is. [clock] measures the answer's age, [time] the moment and the Moscow date of the next
 * booking.
 */
class RoomBookingsProfileEntrySource(
    private val repository: RoomBookingRepository,
    private val clock: Clock,
    private val time: AcademicTimeProvider,
) : ProfileEntrySource {

    override fun observe(): Flow<ProfileEntry?> = channelFlow {
        launch { if (isOld(repository.observe().first())) repository.refresh() }
        repository.observe().map(::entry).collect { send(it) }
    }.distinctUntilChanged()

    private fun isOld(answer: RoomBookingsAnswer?): Boolean =
        answer == null || clock.now() - answer.fetchedAt >= REFRESH_AFTER

    private fun entry(answer: RoomBookingsAnswer?): ProfileEntry? {
        if (answer == null || !answer.hasAnything) return null
        val next = RoomBookingAgenda.of(answer.bookings, time.now()).next
        return ProfileEntry(
            id = ID,
            icon = AppIcon.EVENT_AVAILABLE,
            title = UiText.Res(BookingStrings.booking_title),
            status = next?.let { UiText.Dynamic(it.start.toLocalDateTime(time.timeZone).format(DateTexts.DAY_SHORT_MONTH_TIME)) },
            route = AppRoutes.RoomBookings,
        )
    }

    private companion object {
        const val ID = "booking"
        val REFRESH_AFTER = 3.hours
    }
}
