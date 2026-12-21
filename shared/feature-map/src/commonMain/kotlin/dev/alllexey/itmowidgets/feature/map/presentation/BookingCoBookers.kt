package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.model.primaryGroup
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.shortPersonName
import dev.alllexey.itmowidgets.core.text.userDisplayName
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings

/** A choice local to this form. Neither the query nor the selection goes to the social service. */
@ConsistentCopyVisibility
data class BookingCoBooker internal constructor(
    val key: String,
    val label: UiText,
    internal val shortName: UiText,
    internal val searchable: String,
) {
    override fun toString() = "BookingCoBooker(redacted)"
}

/** Optional field and its local search. No contact data or saved-state representation. */
@ConsistentCopyVisibility
data class BookingCoBookers internal constructor(
    val choices: List<BookingCoBooker> = emptyList(),
    val selected: List<BookingCoBooker> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
) {
    val selectedKeys: List<String> get() = selected.map { it.key }

    /** Keep the field compact, but name everyone in full in the confirmation. */
    val summary: UiText?
        get() = when (selected.size) {
            0 -> null
            1, 2 -> UiText.Joined(selected.map { it.shortName }, ", ")
            else -> UiText.Res(MapStrings.map_book_co_bookers_more, listOf(selected.first().shortName, selected.size - 1))
        }

    fun search(query: String): List<BookingCoBooker> {
        val words = normalize(query).split(' ').filter(String::isNotEmpty)
        return if (words.isEmpty()) choices else choices.filter { friend -> words.all { it in friend.searchable } }
    }

    override fun toString() = "BookingCoBookers(redacted)"

    internal companion object {
        fun from(friends: List<UserSummary>, owner: Int): BookingCoBookers {
            val people = friends.filter { it.isu > 0 && it.isu != owner }.distinctBy { it.isu }
                .sortedWith(compareBy<UserSummary> { normalize(it.name) }.thenBy { it.isu })
            val duplicates = people.groupingBy { normalize(it.name) }.eachCount()
            return BookingCoBookers(choices = people.map { person ->
                val name = userDisplayName(person.name, person.isu)
                val group = person.primaryGroup()?.name?.trim()?.takeIf { it.isNotEmpty() }
                val sameName = person.name.isNotBlank() && duplicates.getValue(normalize(person.name)) > 1
                val label = listOfNotNull(
                    name, group?.let(UiText::Dynamic), if (sameName) UiText.Dynamic("#${person.isu}") else null,
                )
                BookingCoBooker(
                    person.isu.toString(),
                    if (label.size == 1) name else UiText.Joined(label, " · "),
                    // Keep the first initial with the surname when two short names wrap on a narrow phone.
                    userDisplayName(shortPersonName(person.name).replaceFirst(' ', '\u00A0'), person.isu),
                    normalize("${person.name} ${group.orEmpty()} ${person.isu}"),
                )
            })
        }

        private fun normalize(text: String): String = text.trim().lowercase().replace('ё', 'е')
    }
}
