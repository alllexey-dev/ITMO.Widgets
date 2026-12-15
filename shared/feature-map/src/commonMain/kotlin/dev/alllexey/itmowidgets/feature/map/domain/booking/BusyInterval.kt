package dev.alllexey.itmowidgets.feature.map.domain.booking

import kotlin.time.Instant

/**
 * When a room is taken, from [start] to [end]: all the app keeps of someone's booking. Who booked it, the event name
 * and the booking's id never leave the data layer.
 */
data class BusyInterval(val start: Instant, val end: Instant)
