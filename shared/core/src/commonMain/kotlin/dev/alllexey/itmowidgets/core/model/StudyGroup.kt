package dev.alllexey.itmowidgets.core.model

/**
 * A study group of the signed-in user, as the `groups` claim of the ITMO.ID id token names it. The token may leave
 * out the course or the faculty, so both are optional; Backend's [UserGroup] always has them.
 */
data class StudyGroup(
    val name: String,
    val course: Int? = null,
    val facultyShortName: String? = null,
)

/**
 * The group to show when the user has several: the choice [UserSummary.primaryGroup] makes for Backend's groups,
 * the highest course and then the name. A group without a course comes after every group that has one.
 */
fun List<StudyGroup>.primaryGroup(): StudyGroup? =
    sortedWith(compareByDescending<StudyGroup> { it.course ?: Int.MIN_VALUE }.thenBy { it.name }).firstOrNull()
