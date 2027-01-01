package dev.alllexey.itmowidgets.client.sport.model

import dev.alllexey.itmowidgets.client.json.WireInstantSerializer
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** A lesson My ITMO has not published yet: the published lesson two weeks earlier it repeats, and its own time. */
@Serializable
data class SportForecastLesson(
    val prototypeLessonId: Long,
    @Serializable(with = WireInstantSerializer::class) val start: Instant,
    @Serializable(with = WireInstantSerializer::class) val end: Instant,
)
