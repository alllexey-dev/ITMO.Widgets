package dev.alllexey.itmowidgets.feature.social.presentation

import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.RelationshipState
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.model.primaryGroup
import dev.alllexey.itmowidgets.core.resources.messengerIcon
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.reviews.TeacherReviews
import dev.alllexey.itmowidgets.core.schedule.StudyTerm
import dev.alllexey.itmowidgets.core.schedule.TeacherLessons
import dev.alllexey.itmowidgets.core.schedule.TeacherNowLesson
import dev.alllexey.itmowidgets.core.schedule.lessonTypeName
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.personInitials
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonService
import dev.alllexey.itmowidgets.shared.feature.social.SocialPlurals
import dev.alllexey.itmowidgets.shared.feature.social.SocialStrings
import kotlinx.datetime.LocalTime

sealed interface ProfilePart<out T> {
    data object Loading : ProfilePart<Nothing>
    data class Ready<T>(val value: T) : ProfilePart<T>
    data object Absent : ProfilePart<Nothing>
    data class Failed(val error: AppError) : ProfilePart<Nothing>
}

data class SocialBlock(val profile: UserProfile, val isSelf: Boolean, val busy: Boolean)

/** Why Backend has no profile of the person: they do not use ITMO.Widgets, or the viewer is not connected. */
enum class SocialAbsence { NOT_REGISTERED, NOT_CONNECTED }

/**
 * A button of the card's row of two. [label] is the short text on it (`В друзья`), [spokenLabel] what a screen
 * reader says (`Добавить в друзья`). The first button of the row is the filled one unless it is [quiet]: a state
 * that a tap takes back (`В друзьях`, `Отменить заявку`) or the second answer (`Отклонить`) is always tonal.
 */
enum class CardAction(private val key: String, private val spokenKey: String = key, val quiet: Boolean = false) {
    WRITE_REVIEW(SocialStrings.user_profile_write_review),
    ADD_FRIEND(SocialStrings.user_profile_add_friend_short, SocialStrings.user_profile_add_friend),
    ACCEPT_REQUEST(SocialStrings.user_action_accept, SocialStrings.user_profile_accept_request),
    REJECT_REQUEST(SocialStrings.user_profile_reject_request, quiet = true),
    CANCEL_REQUEST(SocialStrings.user_profile_cancel_request, quiet = true),
    INVITE(SocialStrings.user_profile_invite),

    /** `Написать`: opens [UserProfileUiState.Content.write], the person's first contact to write to. */
    WRITE(SocialStrings.user_profile_write),

    /** `В друзьях`: the friendship as a button; a tap asks and then removes the friend. */
    FRIENDS(SocialStrings.user_status_friends, quiet = true);

    val label: UiText get() = UiText.Res(key)
    val spokenLabel: UiText get() = UiText.Res(spokenKey)
}

/** One line with a title and a quieter part: a room, a study group. */
data class ProfileLine(val title: UiText, val detail: String?)

/**
 * The teacher's lesson now, or else their next one today, from MyITMO's teacher timetable. [title] says which, where
 * and until or from when (`Сейчас: ауд. 1506, до 13:10`, `Сегодня в 15:20: ауд. 1506`, the place being `Онлайн`
 * without a room), [lesson] the subject with the type and the groups (`Алгоритмы, практика у M3207`), [building] the
 * room's building.
 */
data class TeacherNowLine(val title: UiText, val lesson: UiText, val building: String?, val isNow: Boolean)

/**
 * What the card knows of the person as a teacher: the lesson they give now ([now]), what the viewer's own lessons
 * say the person teaches them ([subjects], newest first) and where to find them. The card shows them as facts
 * ([UserProfileUiState.Content.facts]); with a block the card also offers `Расписание занятий` and the reviews.
 */
data class TeachingBlock(val subjects: List<TaughtSubject>, val rooms: List<ProfileLine>, val now: TeacherNowLine? = null)

/** A subject the person teaches the viewer: [note] is `Ведёт у вас` in the current term, else when it was. */
data class TaughtSubject(val name: String, val note: UiText)

/** The person's study groups and the rows Backend lets the viewer open. */
data class StudyBlock(val groups: List<ProfileLine>, val schedule: Boolean, val sport: Boolean, val friends: Boolean)

/**
 * A My ITMO contact: the value, the name of its kind (the My ITMO alias for an unknown one), the destination its
 * icon opens and the icon of where it leads (mail, phone, the Telegram or VK mark, a link). Without a destination
 * it is plain text with the neutral `info` icon and has no icon button.
 */
data class ProfileContact(val value: String, val label: UiText?, val url: String?, val icon: AppIcon)

/**
 * The person's page of a university [service], for the app's browser: [label] is the service's name,
 * [spokenLabel] what a screen reader says of its icon button, [url] the page.
 */
data class ProfileService(
    val service: PersonService,
    val label: UiText,
    val spokenLabel: UiText,
    val icon: AppIcon,
    val url: String,
)

/**
 * An icon button of the card's row of links: the person's page of a university [service] (in the app's browser) or
 * a contact with a destination, which opens outside the app and whose shown value ([copyValue]) a long press copies.
 * [spokenLabel] names it for a screen reader (`Профиль в My ITMO`, `Telegram, @handle`).
 */
data class ProfileLink(
    val icon: AppIcon,
    val spokenLabel: UiText,
    val url: String,
    val service: PersonService? = null,
    val copyValue: String? = null,
)

/** What a line of the card's facts is about; the screen picks the small glyph by it ([NOW] is a dot). */
enum class ProfileFactKind { NOW, NEXT, TEACHES, ROOM, GROUP, BIRTHDAY, CONTACT }

/**
 * A plain line of the card's facts: [text] with quieter [notes] under it. A [CONTACT][ProfileFactKind.CONTACT] line
 * carries its [contact]: the screen shows the name of its kind before the value, the contact's own icon, and copies
 * the value.
 */
data class ProfileFact(
    val kind: ProfileFactKind,
    val text: UiText,
    val notes: List<UiText> = emptyList(),
    val contact: ProfileContact? = null,
)

/**
 * The contact lines of the facts card, after its other lines: [all] is every My ITMO contact as a
 * [CONTACT][ProfileFactKind.CONTACT] fact in the card's order (Telegram, VK, mail, then the rest as My ITMO lists
 * them). Up to two show outright; with three or more only the first shows until the row [more]
 * (`Ещё 2 контакта`) opens the rest ([expanded]). The opened list has no row to close it again.
 */
data class ProfileContactLines(val all: List<ProfileFact>, val expanded: Boolean) {
    /** The lines the card shows now. */
    val shown: List<ProfileFact> get() = if (expanded || all.size <= CONTACTS_AT_ONCE) all else all.take(1)

    /** How many contacts wait behind [more]; 0 when every one shows. */
    val hidden: Int get() = all.size - shown.size

    /** The row that opens the rest (`Ещё 3 контакта`, the plural `user_profile_more_contacts`); null without one. */
    val more: UiText? get() = hidden.takeIf { it > 0 }?.let { UiText.Plural(SocialPlurals.user_profile_more_contacts, it, listOf(it)) }

    companion object {
        /** How many contacts show outright; with more the list starts collapsed to one. */
        const val CONTACTS_AT_ONCE = 2
    }
}

sealed interface UserProfileUiState {
    data object Loading : UserProfileUiState
    data class Error(val error: AppError) : UserProfileUiState

    /**
     * The person card (docs/features/social.md § Person profile): the header at the leading side with [headline]
     * under the name, up to two [actions], the icon row of [links], one card of [facts] with [details] behind
     * `Подробнее` and the [contactLines] after them, then the rows that lead on ([study], [teaching], in the order
     * of [teachingFirst]) and the reviews.
     */
    data class Content(
        val isu: Int,
        val name: String,
        val pictureUrl: String?,
        /** The lines under the name: each position (`Доцент, ПИиКТ`), then the first study group (`M3206, 2 курс, ФИТиП`). */
        val headline: List<UiText>,
        /** The card is the viewer's own: `это вы` under the name, no buttons. */
        val own: Boolean,
        val actions: List<CardAction>,
        /** A friendship action is in flight; the buttons stay inert meanwhile. */
        val busy: Boolean,
        /** Always shown: the lesson now, what they teach the viewer, a room, the birthday. */
        val facts: List<ProfileFact>,
        /** Behind `Подробнее`: the rest of the subjects, rooms and groups. */
        val details: List<ProfileFact>,
        val detailsExpanded: Boolean,
        val teaching: TeachingBlock?,
        val study: StudyBlock?,
        val teachingFirst: Boolean,
        val social: SocialBlock?,
        val reviews: ProfileReviews?,
        /** ITMO.ID's name parts from Backend for the initials; null without them. */
        val familyName: String? = null,
        val givenName: String? = null,
        val contacts: List<ProfileContact> = emptyList(),
        /** What `Написать` opens: the person's Telegram, else their first mail or VK contact; null on the own card. */
        val write: ProfileContact? = null,
        /**
         * The number at the end of the `Друзья` row: how many friends the person has. Null until their list is known
         * (not loaded yet, refused, failed, the services off) and with no friends.
         */
        val friendCount: Int? = null,
        /** `3 общих` under `Друзья`: how many of them are the viewer's friends too; null with none and on the own card. */
        val mutualFriends: UiText? = null,
        /** Every contact as a line of the facts card that a tap copies, collapsed to one with three or more. */
        val contactLines: ProfileContactLines = ProfileContactLines(emptyList(), expanded = false),
    ) : UserProfileUiState {
        /** The card of facts shows: it has a fact or a contact line. */
        val hasFactsCard: Boolean get() = facts.isNotEmpty() || contactLines.all.isNotEmpty()

        /** [name] for the header, the share text and the remove confirmation; an empty one becomes the placeholder. */
        val displayName: UiText get() = userDisplayName(name, isu)
        val initials: String get() = personInitials(name, familyName, givenName)

        /** `My ITMO` and `ИСУ`: the person's pages there, for any positive [isu]. */
        val services: List<ProfileService> get() = profileServices(isu)

        /**
         * The icon row: [services] first, then a contact per destination, the Telegram, VK, mail and phone ones
         * ahead of the rest (the order of the contact lines, phone added).
         */
        val links: List<ProfileLink> get() = profileLinks(services, contacts)

        /** What a screen reader says of [action]'s button: `Написать` names where it writes. */
        fun spokenLabel(action: CardAction): UiText = when {
            action == CardAction.WRITE && write?.label != null ->
                UiText.Res(SocialStrings.user_profile_write_via, listOf(checkNotNull(write.label)))
            else -> action.spokenLabel
        }
    }
}

sealed interface UserProfileEvent {
    data class ActionFailed(val error: AppError) : UserProfileEvent
    /** [message] is the whole question, in the form of the friend's gender. */
    data class ConfirmRemove(val message: UiText) : UserProfileEvent
    data object LoadFailed : UserProfileEvent
    data object ConfirmDeleteReview : UserProfileEvent
}

/**
 * The page from its parts. It waits while any part loads; it exists when either identity (My ITMO's [person] or
 * Backend's [social]) is ready. [teaches] is what the viewer's own lessons say about the person, [absence] why
 * [social] is absent, [now] the teacher's lesson now or next today. [personFriends] is the person's friend list as
 * the friends screen loads it and [viewerFriends] the viewer's own; both are null while unknown, and the `Друзья`
 * row then has no numbers.
 */
fun userProfileUiState(
    isu: Int,
    person: ProfilePart<Person>,
    social: ProfilePart<SocialBlock>,
    reviews: ProfilePart<TeacherReviews>,
    teaches: ProfilePart<TeacherLessons> = ProfilePart.Absent,
    absence: SocialAbsence? = null,
    now: TeacherNowLesson? = null,
    busyId: String? = null,
    summaryExpanded: Boolean = false,
    detailsExpanded: Boolean = false,
    personFriends: List<UserProfile>? = null,
    viewerFriends: List<UserProfile>? = null,
    contactsExpanded: Boolean = false,
): UserProfileUiState {
    val parts = listOf(person, social, reviews, teaches)
    if (parts.any { it is ProfilePart.Loading }) return UserProfileUiState.Loading
    val personality = (person as? ProfilePart.Ready)?.value
    val block = (social as? ProfilePart.Ready)?.value
    if (personality == null && block == null) {
        val error = listOfNotNull((person as? ProfilePart.Failed)?.error, (social as? ProfilePart.Failed)?.error)
            .firstOrNull { it != AppError.NotFound } ?: AppError.NotFound
        return UserProfileUiState.Error(error)
    }
    val user = block?.profile?.user
    val section = profileReviews((reviews as? ProfilePart.Ready)?.value, personality, busyId, summaryExpanded)
    val lessons = (teaches as? ProfilePart.Ready)?.value
    val subjects = lessons?.subjects.orEmpty()
    val teaching = teachingBlock(personality, lessons, section, now)
    val study = studyBlock(personality, block)
    val isSelf = block?.isSelf == true
    val directory = personality?.contacts.orEmpty()
    val contacts = directory.map(PersonContact::toProfileContact)
    val write = writeContact(directory).takeUnless { isSelf }
    val (facts, details) = profileFacts(teaching, study, user?.birthday)
    val contactLines = ProfileContactLines(
        directory.inCardOrder().map { contact ->
            val shown = contact.toProfileContact()
            ProfileFact(ProfileFactKind.CONTACT, UiText.Dynamic(shown.value), contact = shown)
        },
        contactsExpanded,
    )
    val friends = friendNumbers(study, isSelf, personFriends, viewerFriends)
    return UserProfileUiState.Content(
        isu = isu,
        name = personality?.name ?: checkNotNull(user).name,
        pictureUrl = if (personality != null) personality.photoUrl else user?.pictureUrl,
        headline = headline(personality, study),
        own = isSelf,
        actions = cardActions(block, absence, isStudent = study?.groups?.isNotEmpty() == true, section, subjects, write != null),
        busy = block?.busy == true,
        facts = facts,
        details = details,
        detailsExpanded = detailsExpanded,
        teaching = teaching,
        study = study,
        teachingFirst = teaching != null && subjects.isNotEmpty(),
        social = block,
        reviews = section,
        familyName = user?.familyName,
        givenName = user?.givenName,
        contacts = contacts,
        write = write?.toProfileContact(),
        friendCount = friends?.count,
        mutualFriends = friends?.mutual?.let { UiText.Plural(SocialPlurals.user_profile_mutual_friends, it, listOf(it)) },
        contactLines = contactLines,
    )
}

/**
 * The contacts in the order of the card's lines: Telegram, VK, mail, then the rest as My ITMO lists them (the sort
 * is stable, so contacts of one kind keep their order too).
 */
internal fun List<PersonContact>.inCardOrder(): List<PersonContact> =
    sortedBy { contact -> ContactLineOrder.indexOf(contact.kind).let { if (it < 0) ContactLineOrder.size else it } }

/** The kinds whose contacts lead the card's lines; the icon row has an order of its own ([LinkOrder]). */
private val ContactLineOrder = listOf(ContactKind.TELEGRAM, ContactKind.VK, ContactKind.EMAIL)

/** The numbers of the `Друзья` row; [mutual] is null with none. */
private class FriendNumbers(val count: Int, val mutual: Int?)

/**
 * The numbers for the `Друзья` row, only while the row itself shows ([StudyBlock.friends], Backend's answer). The own
 * card counts the viewer's own list. Another person's card counts their list, and as mutual the people in it who are
 * the viewer's friends: by the viewer's own list when the app has it (it follows a friendship that changed in this
 * session), else by the relationship to the viewer that Backend puts on every listed profile. Null without a list
 * and with an empty one.
 */
private fun friendNumbers(
    study: StudyBlock?,
    isSelf: Boolean,
    personFriends: List<UserProfile>?,
    viewerFriends: List<UserProfile>?,
): FriendNumbers? {
    if (study?.friends != true) return null
    if (isSelf) return viewerFriends?.size?.takeIf { it > 0 }?.let { FriendNumbers(it, mutual = null) }
    val list = personFriends?.takeIf { it.isNotEmpty() } ?: return null
    val own = viewerFriends?.mapTo(mutableSetOf()) { it.isu }
    val mutual = list.count { friend -> own?.contains(friend.isu) ?: (friend.relationship == RelationshipState.FRIENDS) }
    return FriendNumbers(list.size, mutual.takeIf { it > 0 })
}

/** Under the name: every position (`Доцент, ПИиКТ`), then the first study group with its faculty. */
private fun headline(person: Person?, study: StudyBlock?): List<UiText> = buildList {
    person?.positions?.forEach { position ->
        val role = position.title?.let(::shortRole)?.takeIf(String::isNotEmpty)
        val department = position.department?.let(::shortDepartment)
        val text = listOfNotNull(role, department).joinToString(", ")
        if (text.isNotEmpty()) add(UiText.Dynamic(text))
    }
    study?.groups?.firstOrNull()?.let { add(it.text()) }
}.distinct()

private fun ProfileLine.text(): UiText = if (detail == null) title else UiText.Joined(listOf(title, UiText.Dynamic(detail)), ", ")

/**
 * The card's two buttons. What only a button can do comes first: the review when the viewer may write one (ahead of
 * the friendship when the person teaches them) and the friendship's step for a user of ITMO.Widgets, or the
 * invitation for a student without it. The answer to a request is always its pair. `Написать` ([canWrite]) takes
 * the room that is left, since the icon row reaches the same contact: after a forward step (`В друзья`,
 * `Написать`) and before a quiet state (`Написать`, `В друзьях`). A pure teacher has no friendship; the viewer's
 * own card has no buttons.
 */
private fun cardActions(
    block: SocialBlock?,
    absence: SocialAbsence?,
    isStudent: Boolean,
    reviews: ProfileReviews?,
    subjects: List<String>,
    canWrite: Boolean,
): List<CardAction> {
    val review = CardAction.WRITE_REVIEW.takeIf { reviews?.canWrite == true }
    val friendship = when {
        block == null -> listOfNotNull(CardAction.INVITE.takeIf { isStudent && absence == SocialAbsence.NOT_REGISTERED })
        block.isSelf -> emptyList()
        else -> when (block.profile.relationship) {
            RelationshipState.NONE -> listOf(CardAction.ADD_FRIEND)
            RelationshipState.OUTGOING -> listOf(CardAction.CANCEL_REQUEST)
            RelationshipState.INCOMING -> listOf(CardAction.ACCEPT_REQUEST, CardAction.REJECT_REQUEST)
            RelationshipState.FRIENDS -> listOf(CardAction.FRIENDS)
            RelationshipState.BLOCKED -> emptyList()
        }
    }
    if (friendship.size >= MAX_ACTIONS) return friendship.take(MAX_ACTIONS)
    val required = if (subjects.isNotEmpty()) listOfNotNull(review) + friendship else friendship + listOfNotNull(review)
    val write = CardAction.WRITE.takeIf { canWrite && required.size < MAX_ACTIONS }
    val (quiet, forward) = required.partition { it.quiet }
    return forward + listOfNotNull(write) + quiet
}

/** Whom `Написать` writes to: the Telegram contact, else the first mail or VK one in the card's order. */
private fun writeContact(contacts: List<PersonContact>): PersonContact? {
    val reachable = contacts.filter { it.url != null }
    return reachable.firstOrNull { it.kind == ContactKind.TELEGRAM }
        ?: reachable.firstOrNull { it.kind == ContactKind.EMAIL || it.kind == ContactKind.VK }
}

/**
 * The facts card: what is always shown and what waits behind `Подробнее`. Shown: the lesson now or next, the
 * subjects of the newest term they teach the viewer, the first room, the birthday. Behind: the other terms' subjects,
 * the other rooms, the study groups the header does not name. With nothing to show the rest is shown outright, so
 * the card never holds only `Подробнее`. The contacts are lines of their own ([ProfileContactLines]).
 */
private fun profileFacts(
    teaching: TeachingBlock?,
    study: StudyBlock?,
    birthday: Birthday?,
): Pair<List<ProfileFact>, List<ProfileFact>> {
    val taught = teaching?.subjects.orEmpty().groupBy { it.note }.map { (note, subjects) ->
        ProfileFact(
            ProfileFactKind.TEACHES,
            UiText.Joined(listOf(note, UiText.Dynamic(subjects.joinToString(", ") { it.name })), ": "),
        )
    }
    val rooms = teaching?.rooms.orEmpty().map { ProfileFact(ProfileFactKind.ROOM, it.text()) }
    val shown = buildList {
        teaching?.now?.let { now ->
            val kind = if (now.isNow) ProfileFactKind.NOW else ProfileFactKind.NEXT
            add(ProfileFact(kind, now.title, listOfNotNull(now.lesson, now.building?.let(UiText::Dynamic))))
        }
        addAll(taught.take(1))
        addAll(rooms.take(1))
        birthday?.let {
            add(ProfileFact(ProfileFactKind.BIRTHDAY, UiText.Res(SocialStrings.user_profile_birthday, listOf(it.dayMonth()))))
        }
    }
    val rest = buildList {
        addAll(taught.drop(1))
        addAll(rooms.drop(1))
        study?.groups?.drop(1)?.forEach { add(ProfileFact(ProfileFactKind.GROUP, it.text())) }
    }
    return if (shown.isEmpty()) rest to emptyList() else shown to rest
}

private fun teachingBlock(person: Person?, lessons: TeacherLessons?, reviews: ProfileReviews?, now: TeacherNowLesson?): TeachingBlock? {
    val subjects = lessons?.subjects.orEmpty()
    val teaches = person?.positions?.isNotEmpty() == true || subjects.isNotEmpty() || reviews != null || now != null
    if (!teaches) return null
    val rooms = person?.rooms.orEmpty().map {
        ProfileLine(UiText.Res(SocialStrings.person_room, listOf(it.number)), it.building)
    }
    val taught = subjects.map { TaughtSubject(it, taughtNote(lessons?.past?.get(it))) }
    return TeachingBlock(taught, rooms, now?.let(::teacherNowLine))
}

/**
 * `Ведёт у вас` now; a past term in a neutral form with its season and year (`Было у вас весной 2026`). The year goes
 * as text: a number argument is grouped on iOS (`2 026`).
 */
private fun taughtNote(past: StudyTerm?): UiText = when {
    past == null -> UiText.Res(SocialStrings.person_teaches_you)
    past.autumn -> UiText.Res(SocialStrings.person_taught_you_autumn, listOf(past.year.toString()))
    else -> UiText.Res(SocialStrings.person_taught_you_spring, listOf(past.year.toString()))
}

internal fun teacherNowLine(lesson: TeacherNowLesson): TeacherNowLine {
    val room = lesson.room?.trim()?.takeIf { it.isNotEmpty() }
    val building = lesson.building?.trim()?.takeIf { it.isNotEmpty() }
    // The room alone is the place; a lesson that has only a building is in that building.
    val place = when {
        lesson.online || room == null && building == null -> UiText.Res(SocialStrings.person_lesson_online)
        room != null -> UiText.Res(SocialStrings.person_room, listOf(room))
        else -> UiText.Dynamic(checkNotNull(building))
    }
    val title = if (lesson.isNow) {
        UiText.Res(SocialStrings.person_now_line, listOf(place, clock(lesson.end)))
    } else {
        UiText.Res(SocialStrings.person_next_line, listOf(clock(lesson.start), place))
    }
    val type = UiText.LowercaseFirst(lessonTypeName(lesson.typeId))
    val kind = if (lesson.groups.isEmpty()) type else {
        UiText.Res(SocialStrings.person_lesson_for, listOf(type, lesson.groups.joinToString(", ")))
    }
    return TeacherNowLine(
        title = title,
        lesson = UiText.Joined(listOf(UiText.Dynamic(lesson.subject), kind), ", "),
        building = building.takeIf { room != null && !lesson.online },
        isNow = lesson.isNow,
    )
}

/** The service buttons of the person with [isu], in the order of [PersonService]; none without a positive ISU. */
internal fun profileServices(isu: Int): List<ProfileService> = PersonService.entries.mapNotNull { service ->
    val url = service.url(isu) ?: return@mapNotNull null
    val label = UiText.Res(
        when (service) {
            PersonService.MY_ITMO -> SocialStrings.person_service_my_itmo
            PersonService.ISU -> SocialStrings.person_service_isu
        },
    )
    val icon = when (service) {
        PersonService.MY_ITMO -> AppIcon.BRAND_MY_ITMO
        PersonService.ISU -> AppIcon.BRAND_ITMO
    }
    ProfileService(service, label, UiText.Res(SocialStrings.person_service_profile, listOf(label)), icon, url)
}

/** The icon row of the card: the services, then the contacts that lead somewhere, in [LinkOrder]. */
internal fun profileLinks(services: List<ProfileService>, contacts: List<ProfileContact>): List<ProfileLink> =
    services.map { ProfileLink(it.icon, it.spokenLabel, it.url, service = it.service) } +
        contacts.filter { it.url != null }
            .sortedBy { contact -> LinkOrder.indexOf(contact.icon).let { if (it < 0) LinkOrder.size else it } }
            .map { contact ->
                val spoken = UiText.Joined(listOfNotNull(contact.label, UiText.Dynamic(contact.value)), ", ")
                ProfileLink(contact.icon, spoken, checkNotNull(contact.url), copyValue = contact.value)
            }

/** The contacts people write and call by come first in the icon row; the rest keep the card's order. */
private val LinkOrder = listOf(AppIcon.BRAND_TELEGRAM, AppIcon.BRAND_VK, AppIcon.MAIL, AppIcon.CALL)

private fun PersonContact.toProfileContact() = ProfileContact(value, contactLabel(), url, contactIcon(url))

/** The human name of the contact's kind; an unknown My ITMO alias stays as it is. */
private fun PersonContact.contactLabel(): UiText? = when (kind) {
    ContactKind.EMAIL -> UiText.Res(SocialStrings.person_contact_email)
    ContactKind.PHONE -> UiText.Res(SocialStrings.person_contact_phone)
    ContactKind.WEB -> UiText.Res(SocialStrings.person_contact_web)
    ContactKind.VK -> UiText.Res(SocialStrings.person_contact_vk)
    ContactKind.TELEGRAM -> UiText.Res(SocialStrings.person_contact_telegram)
    ContactKind.LINKEDIN -> UiText.Res(SocialStrings.person_contact_linkedin)
    ContactKind.SKYPE -> UiText.Res(SocialStrings.person_contact_skype)
    ContactKind.TWITTER -> UiText.Res(SocialStrings.person_contact_twitter)
    ContactKind.FACEBOOK -> UiText.Res(SocialStrings.person_contact_facebook)
    ContactKind.LIVEJOURNAL -> UiText.Res(SocialStrings.person_contact_livejournal)
    ContactKind.OTHER -> label.takeIf(String::isNotBlank)?.let(UiText::Dynamic)
}

private fun contactIcon(url: String?): AppIcon = when {
    url == null -> AppIcon.INFO
    url.startsWith("mailto:") -> AppIcon.MAIL
    url.startsWith("tel:") -> AppIcon.CALL
    // A website: the globe, not the chain of a link.
    else -> messengerIcon(url) ?: AppIcon.GLOBE
}

/** `9:05` as `09:05`. */
private fun clock(time: LocalTime): String =
    "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"

/** Groups from My ITMO, else Backend's current one; the rows follow Backend's viewer capabilities, all open to self. */
private fun studyBlock(person: Person?, block: SocialBlock?): StudyBlock? {
    val groups = if (person != null) {
        person.education.mapNotNull { education ->
            val title = when {
                education.group != null && education.course != null ->
                    UiText.Res(SocialStrings.person_group_course, listOf(education.group, education.course))
                education.group != null -> UiText.Dynamic(education.group)
                else -> null
            }
            title?.let { ProfileLine(it, education.faculty) }
        }
    } else {
        listOfNotNull(block?.profile?.user?.primaryGroup()?.let {
            ProfileLine(UiText.Res(SocialStrings.person_group_course, listOf(it.name, it.course)), it.facultyShortName)
        })
    }
    val sharing = block?.profile?.user?.sharing
    val self = block?.isSelf == true
    val schedule = block != null && (self || sharing?.schedule == true)
    val sport = block != null && (self || sharing?.sport == true)
    val friends = block != null && (self || sharing?.friends == true)
    if (groups.isEmpty() && !schedule && !sport && !friends) return null
    return StudyBlock(groups, schedule, sport, friends)
}

private const val MAX_ACTIONS = 2
