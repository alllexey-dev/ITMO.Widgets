package dev.alllexey.itmowidgets.core.session

import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.StudyGroup
import dev.alllexey.itmowidgets.core.model.UserSummary

/**
 * The signed-in user; [name] is «family_name given_name» when the id token has both, else its `name` claim. The parts
 * are the token's `family_name`, `given_name` and `middle_name`.
 */
data class CurrentUser(
    val isu: Int?,
    val name: String?,
    val pictureUrl: String?,
    /** The id token's parts; `family_name` and `given_name` also give the avatar initials. */
    val familyName: String? = null,
    val givenName: String? = null,
    val middleName: String? = null,
    /** The day and month of the id token's `birthdate`; the year is not kept. */
    val birthday: Birthday? = null,
    /**
     * The id token's `groups`: empty for an employee and for a token without the claim. They stay on the phone:
     * nothing sends or logs them.
     */
    val groups: List<StudyGroup> = emptyList(),
)

/**
 * The user's own study groups: the id token's ([CurrentUser.groups]), and those of Backend's own profile only when
 * the token names none. [backend] is what the social cache already holds; this asks Backend for nothing.
 */
fun ownGroups(user: CurrentUser?, backend: UserSummary?): List<StudyGroup> =
    user?.groups.orEmpty().ifEmpty {
        backend?.groups.orEmpty().map { StudyGroup(it.name, it.course, it.facultyShortName) }
    }

interface CurrentUserProvider {

    suspend fun getCurrentUser(): CurrentUser?
}
