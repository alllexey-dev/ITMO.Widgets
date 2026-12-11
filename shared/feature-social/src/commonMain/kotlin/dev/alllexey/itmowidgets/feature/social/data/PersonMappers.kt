package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmowidgets.core.url.HttpsNavigationPolicy
import dev.alllexey.itmoapi.myitmo.personalities.Education
import dev.alllexey.itmoapi.myitmo.personalities.Personality
import dev.alllexey.itmoapi.myitmo.personalities.Position
import dev.alllexey.itmoapi.myitmo.personalities.Room
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonEducation
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonPosition
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonRoom

/**
 * Gender and the exchange flag are dropped; directory contacts stay on the device. A contact the card would show
 * twice (a Telegram handle and the same `t.me` link in the site field) is kept once.
 */
internal fun Personality.toPerson(isu: Int) = Person(
    isu = isu,
    name = fio.trim(),
    photoUrl = photoUrl.clean(),
    positions = positions.mapNotNull(Position::toModel).distinct(),
    rooms = rooms.mapNotNull(Room::toModel).distinct(),
    education = education.mapNotNull(Education::toModel).distinct(),
    contacts = contacts.flatMap { group ->
        group.contact.mapNotNull { value ->
            val cleaned = value.clean() ?: return@mapNotNull null
            personContact(group.contactAlias, cleaned)
        }
    }.distinctBy(PersonContact::shownAs),
)

/** What a row of the card shows: the alias tells two contacts apart only for an unknown kind, which shows it. */
private fun PersonContact.shownAs(): PersonContact = if (kind == ContactKind.OTHER) this else copy(label = "")

private fun Position.toModel(): PersonPosition? {
    val title = positionName.clean()
    val department = departmentName.clean()
    return if (title == null && department == null) null else PersonPosition(title, department)
}

private fun Room.toModel(): PersonRoom? {
    val number = roomNumber.clean() ?: return null
    return PersonRoom(number, bldName.clean())
}

private fun Education.toModel(): PersonEducation? {
    val group = group.clean()
    val faculty = facultyName.clean()
    if (group == null && faculty == null) return null
    return PersonEducation(group, course.trim().toIntOrNull()?.takeIf { it > 0 }, faculty)
}

internal fun String?.clean(): String? = this?.trim()?.takeIf(String::isNotEmpty)

/** The kind of a My ITMO `contact_alias` (lowercase Latin in the directory, older Russian labels too). */
internal fun contactKind(alias: String): ContactKind {
    val type = alias.trim().lowercase()
    return when {
        type.contains("mail") || type.contains("почт") -> ContactKind.EMAIL
        type.contains("phone") || type.contains("телефон") -> ContactKind.PHONE
        type == "web" || type == "site" || type.contains("сайт") -> ContactKind.WEB
        type == "vk" || type.contains("vkontakte") || type.contains("вконтакте") -> ContactKind.VK
        type.contains("telegram") || type.contains("телеграм") -> ContactKind.TELEGRAM
        type.contains("linkedin") -> ContactKind.LINKEDIN
        type.contains("skype") -> ContactKind.SKYPE
        type.contains("twitter") || type == "x" -> ContactKind.TWITTER
        type.contains("facebook") -> ContactKind.FACEBOOK
        type == "lj" || type.contains("livejournal") -> ContactKind.LIVEJOURNAL
        else -> ContactKind.OTHER
    }
}

/**
 * A directory value as a contact: only known shapes become destinations, everything else stays readable plain text.
 * The alias names the kind, except for a profile link of a known service (`t.me/<h>`, `vk.com/<h>`), which is that
 * service's contact whatever field it was typed into: people keep their Telegram in the site field
 * ([linkedService]); an e-mail address in any field is mail. Social handles get a tidy value (`@handle`, the bare
 * LinkedIn slug or Facebook name); a full Russian number is shown as `+7(921)123-45-67`; mail, other phones and sites
 * are shown as they are. Skype is shut down, so it never links.
 */
internal fun personContact(alias: String, value: String): PersonContact {
    val kind = contactKind(alias)
    val trimmed = value.trim()
    val plain = PersonContact(kind, alias.trim(), trimmed, null)
    if (trimmed.isEmpty() || trimmed.any { it.code < 32 || it.code == 127 }) return plain
    // An address typed into another field (seen in the VK one) is still mail.
    if (trimmed.matches(EMAIL)) return PersonContact(ContactKind.EMAIL, plain.label, trimmed, "mailto:$trimmed")
    if (kind == ContactKind.PHONE) {
        val number = trimmed.filterNot { it == ' ' || it == '-' || it == '(' || it == ')' }
        RUSSIAN_PHONE.matchEntire(number)?.let { match ->
            val (code, first, second, third) = match.destructured
            return plain.copy(value = "+7($code)$first-$second-$third", url = "tel:+7$code$first$second$third")
        }
        if (number.matches(PHONE)) return plain.copy(url = "tel:$number")
    }
    if (trimmed.any(Char::isWhitespace)) return plain
    linkedService(trimmed)?.let { service ->
        profile(service, trimmed, link = true)?.let { return PersonContact(service, plain.label, it.shown, it.url) }
    }
    return when (kind) {
        ContactKind.VK, ContactKind.TELEGRAM, ContactKind.TWITTER, ContactKind.FACEBOOK, ContactKind.LINKEDIN ->
            profile(kind, trimmed, link = false)?.let { plain.copy(value = it.shown, url = it.url) }
        ContactKind.WEB, ContactKind.LIVEJOURNAL -> siteUrl(trimmed)?.let { plain.copy(url = it) }
        // My ITMO's Skype field mostly holds links to other sites (Strava profiles); a link there is a site.
        ContactKind.SKYPE -> trimmed.takeIf { '/' in it }?.let(::siteUrl)?.let { PersonContact(ContactKind.WEB, plain.label, trimmed, it) }
        ContactKind.EMAIL, ContactKind.PHONE, ContactKind.OTHER -> trimmed.takeIf(HttpsNavigationPolicy::isNavigable)?.let { plain.copy(url = it) }
    } ?: plain
}

/** A person's page of a service: the handle as the card shows it and the page's canonical address. */
private class Profile(val shown: String, val url: String)

/**
 * The profile a [value] names in [service]: a handle, `@handle` or a link to it on the service's hosts; null for
 * anything else there (a query, a deeper path, an invitation). A [link] found in another field has to say `in/`
 * for LinkedIn, whose other first segments are not people.
 */
private fun profile(service: ContactKind, value: String, link: Boolean): Profile? = when (service) {
    ContactKind.VK -> handle(value, VK_HOSTS, DOTTED_HANDLE)?.let { Profile("@$it", "https://vk.com/$it") }
    ContactKind.TELEGRAM -> handle(value, TELEGRAM_HOSTS, HANDLE)?.let { Profile("@$it", "https://t.me/$it") }
    ContactKind.TWITTER -> handle(value, TWITTER_HOSTS, HANDLE)?.let { Profile("@$it", "https://twitter.com/$it") }
    ContactKind.FACEBOOK -> handle(value, FACEBOOK_HOSTS, DOTTED_HANDLE)?.let { Profile(it, "https://www.facebook.com/$it") }
    ContactKind.LINKEDIN -> linkedInSlug(value, prefixed = link)?.let { Profile(it, "https://www.linkedin.com/in/$it") }
    else -> null
}

/** The service whose own host a link [value] starts with (`t.me/...`, `https://vk.com/...`); null for other values. */
private fun linkedService(value: String): ContactKind? {
    val host = hostOf(value)
    return PROFILE_HOSTS.firstNotNullOfOrNull { (service, hosts) -> service.takeIf { host in hosts } }
}

/** `handle`, `@handle`, `<host>/handle` or a link to it on one of [hosts]; null for a query, a deeper path or other text. */
private fun handle(value: String, hosts: Set<String>, pattern: Regex): String? {
    val rest = withoutHost(value, hosts) ?: return null
    if (rest.contains('?') || rest.contains('#')) return null
    return rest.trimEnd('/').removePrefix("@").takeIf(pattern::matches)
}

/**
 * `in/<slug>`, `in/<slug>/`, `in/<slug>?trk=...` or a profile link, as the slug alone; a bare `<slug>` too unless
 * it has to be [prefixed].
 */
private fun linkedInSlug(value: String, prefixed: Boolean): String? {
    val path = (withoutHost(value, LINKEDIN_HOSTS) ?: return null).substringBefore('?').substringBefore('#').trimEnd('/')
    if (prefixed && !path.startsWith("in/")) return null
    return path.removePrefix("in/").takeIf(LINKEDIN_SLUG::matches)
}

/** The path after a known host (with or without a scheme), the value itself without one, null for another host. */
private fun withoutHost(value: String, hosts: Set<String>): String? {
    val schemeless = withoutScheme(value)
    return when {
        hostOf(value) in hosts -> (schemeless ?: value).substringAfter('/', "")
        schemeless != null -> null
        else -> value
    }
}

/** [value] after its `http(s)://`; null without one. */
private fun withoutScheme(value: String): String? = SCHEME.find(value)?.let { value.substring(it.range.last + 1) }

/** What stands in a link's host place, lower case and without `www.` or `m.`: `t.me` of `https://www.t.me/<h>`. */
private fun hostOf(value: String): String =
    (withoutScheme(value) ?: value).substringBefore('/').lowercase().removePrefix("www.").removePrefix("m.")

/** An https link as it is; a single host-like token without a scheme (`github.com/<h>`, `<name>.livejournal.com/`) gets one. */
private fun siteUrl(value: String): String? = when {
    HttpsNavigationPolicy.isNavigable(value) -> value
    value.contains("://") || !value.matches(HOST_LIKE) -> null
    else -> "https://$value".takeIf(HttpsNavigationPolicy::isNavigable)
}

private val EMAIL = Regex("[A-Za-z0-9._+%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
private val PHONE = Regex("\\+?[0-9]{3,}")

/** A full Russian number (`+7`, `7` or `8` and ten digits), as My ITMO stores most: `+7(921)1234567`. */
private val RUSSIAN_PHONE = Regex("(?:\\+7|7|8)([0-9]{3})([0-9]{3})([0-9]{2})([0-9]{2})")
private val SCHEME = Regex("^https?://", RegexOption.IGNORE_CASE)
private val HANDLE = Regex("[A-Za-z0-9_]+")
private val DOTTED_HANDLE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*")
private val LINKEDIN_SLUG = Regex("[A-Za-z0-9_%-]+")
private val HOST_LIKE = Regex("([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}(:[0-9]{1,5})?([/?#]\\S*)?")
private val VK_HOSTS = setOf("vk.com", "vk.ru")
private val TELEGRAM_HOSTS = setOf("t.me", "telegram.me")
private val TWITTER_HOSTS = setOf("twitter.com", "x.com")
private val FACEBOOK_HOSTS = setOf("facebook.com", "fb.com")
private val LINKEDIN_HOSTS = setOf("linkedin.com")
/** The services with a person's page under the host, for a link typed into another field. */
private val PROFILE_HOSTS = mapOf(
    ContactKind.TELEGRAM to TELEGRAM_HOSTS,
    ContactKind.VK to VK_HOSTS,
    ContactKind.TWITTER to TWITTER_HOSTS,
    ContactKind.FACEBOOK to FACEBOOK_HOSTS,
    ContactKind.LINKEDIN to LINKEDIN_HOSTS,
)
