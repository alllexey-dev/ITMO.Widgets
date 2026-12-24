package dev.alllexey.itmowidgets.client.recap

import kotlinx.serialization.Serializable

/** While [visible] is false the apps show no way to the recap, and [me] and [totals] are null. */
@Serializable
data class Recap(
    val visible: Boolean,
    val me: RecapMe? = null,
    val totals: RecapTotals? = null,
)

/**
 * The caller in ITMO.Widgets: [number] in order of registration, from 1; [facultyStudents] accounts of their faculty
 * with them, null when Backend knows no group; [sport] and [friends] the biggest first.
 */
@Serializable
data class RecapMe(
    val number: Long,
    val facultyStudents: Long? = null,
    val sport: List<RecapSection>,
    val friends: List<RecapFriend>,
)

/** Places in the section got through the auto-sign and through the free-place queue. */
@Serializable
data class RecapSection(val sectionName: String, val autoSign: Long, val freeSign: Long)

/** A friend with [commonLessons] in both schedules, at least one. */
@Serializable
data class RecapFriend(
    val name: String,
    val familyName: String? = null,
    val givenName: String? = null,
    val commonLessons: Long,
)

/** Over everybody: all accounts, and the places the sport queues got. */
@Serializable
data class RecapTotals(val students: Long, val sportSignUps: Long)
