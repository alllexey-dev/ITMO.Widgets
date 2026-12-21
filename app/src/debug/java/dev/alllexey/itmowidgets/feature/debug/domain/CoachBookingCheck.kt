package dev.alllexey.itmowidgets.feature.debug.domain

import kotlinx.datetime.LocalDate

internal enum class BookingVerdict { Confirmed, Unconfirmed, TimedOut, Failed }

/** The UI never gets a token, a calendar or the detail of a network failure. */
internal fun interface CoachBookingCheck {
    suspend fun check(day: LocalDate, coach: Long): BookingVerdict
}
