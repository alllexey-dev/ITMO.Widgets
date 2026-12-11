package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.social.PersonContactsRepository
import dev.alllexey.itmowidgets.feature.social.domain.PersonRepository
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.Person

/**
 * The kinds of a person's contacts for a screen outside this feature, over the person card's own read: the same
 * [PersonRepository], so the same cache, the demo fixture in the demo session and never Backend. The values stay
 * here; a kind the other screen does not tell apart (a site, LinkedIn, an unknown alias) is
 * [PersonContactKind.OTHER].
 */
class PersonContactsRepositoryImpl(private val people: PersonRepository) : PersonContactsRepository {

    override fun cachedContactKinds(isu: Int): List<PersonContactKind>? = people.cachedPerson(isu)?.contactKinds()

    override suspend fun contactKinds(isu: Int): List<PersonContactKind>? {
        if (isu <= 0) return null
        return people.person(isu).valueOrNull()?.contactKinds()
    }
}

/** The kinds in the directory's order, each once. */
internal fun Person.contactKinds(): List<PersonContactKind> = contacts.map { it.kind.toPersonContactKind() }.distinct()

internal fun ContactKind.toPersonContactKind(): PersonContactKind = when (this) {
    ContactKind.EMAIL -> PersonContactKind.EMAIL
    ContactKind.PHONE -> PersonContactKind.PHONE
    ContactKind.TELEGRAM -> PersonContactKind.TELEGRAM
    ContactKind.VK -> PersonContactKind.VK
    ContactKind.WEB,
    ContactKind.LINKEDIN,
    ContactKind.SKYPE,
    ContactKind.TWITTER,
    ContactKind.FACEBOOK,
    ContactKind.LIVEJOURNAL,
    ContactKind.OTHER -> PersonContactKind.OTHER
}
