package dev.alllexey.itmowidgets.feature.social.presentation

import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.RelationshipState
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.reviews.ReviewOrigin
import dev.alllexey.itmowidgets.core.reviews.TeacherReview
import dev.alllexey.itmowidgets.core.reviews.TeacherReviews
import dev.alllexey.itmowidgets.core.schedule.StudyTerm
import dev.alllexey.itmowidgets.core.schedule.TeacherLessons
import dev.alllexey.itmowidgets.core.schedule.TeacherNowLesson
import dev.alllexey.itmowidgets.core.schedule.lessonTypeName
import kotlinx.datetime.LocalTime
import dev.alllexey.itmowidgets.core.testing.ownReview
import dev.alllexey.itmowidgets.core.testing.profile
import dev.alllexey.itmowidgets.core.testing.teacherReviews
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonEducation
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonPosition
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonRoom
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonService
import dev.alllexey.itmowidgets.shared.feature.social.SocialPlurals
import dev.alllexey.itmowidgets.shared.feature.social.SocialStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserProfileStateTest {

    private val person = samplePerson(5).copy(photoUrl = "https://example.test/person.jpg")
    private val student = person.copy(education = listOf(PersonEducation("M3206", 2, "ФИТиП")))
    private val teacher = person.copy(
        positions = listOf(PersonPosition("доцент", "Факультет программной инженерии и компьютерной техники (ПИиКТ)")),
        rooms = listOf(PersonRoom("1410", "Кронверкский пр., 49")),
    )
    private val backendProfile = profile(5).let {
        it.copy(user = it.user.copy(pictureUrl = "https://example.test/backend.jpg"))
    }
    private val social = SocialBlock(backendProfile, isSelf = false, busy = false)
    private val mail = PersonContact(ContactKind.EMAIL, "email", "test@example.test", "mailto:test@example.test")
    private val telegram = PersonContact(ContactKind.TELEGRAM, "telegram", "@test", "https://t.me/test")
    private val vk = PersonContact(ContactKind.VK, "vkontakte", "@test", "https://vk.com/test")
    private val phone = PersonContact(ContactKind.PHONE, "phone", "+7 812 000-00-00", "tel:+78120000000")
    private val site = PersonContact(ContactKind.WEB, "web", "example.test", "https://example.test")
    private val reviews = teacherReviews(5, listOf(TeacherReview(
        id = "review-1",
        subject = "Математика",
        written = null,
        text = "Понятные объяснения.",
        score = 0,
        myVote = 0,
        origin = ReviewOrigin.Reviews(sourceTitle = null, sourceUrl = "https://example.test/review-1"),
    )), canWrite = false)

    @Test
    fun anyLoadingPartHoldsThePageAndErrorsKeepTheirPrecedence() {
        val ready = ProfilePart.Ready(person)
        val readySocial = ProfilePart.Ready(social)
        assertEquals(UserProfileUiState.Loading, state(ProfilePart.Loading, readySocial))
        assertEquals(UserProfileUiState.Loading, state(ready, ProfilePart.Loading))
        assertEquals(UserProfileUiState.Loading, state(ready, readySocial, reviews = ProfilePart.Loading))
        assertEquals(UserProfileUiState.Loading, state(ready, readySocial, teaches = ProfilePart.Loading))
        val cases = listOf(
            Triple(ProfilePart.Failed(AppError.NotFound), ProfilePart.Absent, AppError.NotFound),
            Triple(ProfilePart.Failed(AppError.Network), ProfilePart.Absent, AppError.Network),
            Triple(ProfilePart.Failed(AppError.NotFound), ProfilePart.Failed(AppError.Network), AppError.Network),
            Triple(ProfilePart.Failed(AppError.NotFound), ProfilePart.Failed(AppError.Forbidden), AppError.Forbidden),
            Triple(ProfilePart.Failed(AppError.Network), ProfilePart.Failed(AppError.Forbidden), AppError.Network),
        )
        for ((personPart, socialPart, error) in cases) {
            assertEquals(UserProfileUiState.Error(error), state(personPart, socialPart))
        }
    }

    @Test
    fun theDirectoryIdentityWinsAndKeepsItsOwnPhoto() {
        val card = content(state(ProfilePart.Ready(person.copy(photoUrl = null)), ProfilePart.Ready(social)))
        assertEquals("Персона 5", card.name)
        assertNull(card.pictureUrl)

        val backendOnly = content(state(ProfilePart.Failed(AppError.Network), ProfilePart.Ready(social)))
        assertEquals("Пользователь 5", backendOnly.name)
        assertEquals("https://example.test/backend.jpg", backendOnly.pictureUrl)
        assertEquals(
            listOf(ProfileLine(UiText.Res(SocialStrings.person_group_course, listOf("M3100", 1)), "ФИТиП")),
            backendOnly.study?.groups,
        )
    }

    @Test
    fun directoryContactsAppearWithoutBackendAndAreAbsentWithoutDirectoryIdentity() {
        val contacts = listOf(PersonContact(ContactKind.EMAIL, "E-mail", "test@example.test", "mailto:test@example.test"))
        val card = content(state(ProfilePart.Ready(person.copy(contacts = contacts)), ProfilePart.Absent))
        assertEquals(
            listOf(ProfileContact("test@example.test", UiText.Res(SocialStrings.person_contact_email), "mailto:test@example.test", AppIcon.MAIL)),
            card.contacts,
        )
        val backendOnly = content(state(ProfilePart.Absent, ProfilePart.Ready(social)))
        assertTrue(backendOnly.contacts.isEmpty())
    }

    @Test
    fun anyCardOffersThePersonsPagesOfMyItmoAndIsu() {
        val myItmo = UiText.Res(SocialStrings.person_service_my_itmo)
        val isu = UiText.Res(SocialStrings.person_service_isu)
        val services = listOf(
            ProfileService(
                PersonService.MY_ITMO,
                myItmo,
                UiText.Res(SocialStrings.person_service_profile, listOf(myItmo)),
                AppIcon.BRAND_MY_ITMO,
                "https://my.itmo.ru/persons/5",
            ),
            ProfileService(
                PersonService.ISU,
                isu,
                UiText.Res(SocialStrings.person_service_profile, listOf(isu)),
                AppIcon.BRAND_ITMO,
                "https://isu.ifmo.ru/person/5",
            ),
        )
        assertEquals(services, content(state(ProfilePart.Ready(teacher), ProfilePart.Absent)).services)
        assertEquals(services, content(state(ProfilePart.Ready(student), ProfilePart.Ready(social))).services)
        // Someone only Backend knows has the same pages: the ISU is all they need.
        assertEquals(services, content(state(ProfilePart.Failed(AppError.Network), ProfilePart.Ready(social))).services)
        assertTrue(profileServices(0).isEmpty())
    }

    @Test
    fun eachContactShowsTheIconOfWhereItLeadsAndPlainTextHasNoDestination() {
        val contacts = listOf(
            PersonContact(ContactKind.PHONE, "phone", "+7 812 000-00-00", "tel:+78120000000"),
            PersonContact(ContactKind.TELEGRAM, "telegram", "@test", "https://t.me/test"),
            PersonContact(ContactKind.VK, "vkontakte", "@test", "https://vk.com/test"),
            PersonContact(ContactKind.LINKEDIN, "linkedin", "test", "https://www.linkedin.com/in/test"),
            PersonContact(ContactKind.WEB, "web", "t.me/+AbCdEf123", "https://t.me/+AbCdEf123"),
            PersonContact(ContactKind.WEB, "web", "vk.com/wall-1_2", "https://vk.com/wall-1_2"),
            PersonContact(ContactKind.SKYPE, "skype", "test", null),
            PersonContact(ContactKind.OTHER, " ", "Только текст", null),
        )
        val card = content(state(ProfilePart.Ready(person.copy(contacts = contacts)), ProfilePart.Absent))
        assertEquals(
            listOf(AppIcon.CALL, AppIcon.BRAND_TELEGRAM, AppIcon.BRAND_VK, AppIcon.GLOBE, AppIcon.BRAND_TELEGRAM,
                AppIcon.BRAND_VK, AppIcon.INFO, AppIcon.INFO),
            card.contacts.map { it.icon },
        )
        assertEquals(null, card.contacts.last().label)
    }

    @Test
    fun contactSubtitlesNameTheKindAndKeepAnUnknownAlias() {
        val kinds = ContactKind.entries.filter { it != ContactKind.OTHER }
        val contacts = kinds.map { PersonContact(it, it.name.lowercase(), "test", null) } +
            PersonContact(ContactKind.OTHER, "icq", "test", null)
        val card = content(state(ProfilePart.Ready(person.copy(contacts = contacts)), ProfilePart.Absent))
        assertEquals(
            listOf(
                SocialStrings.person_contact_email, SocialStrings.person_contact_phone, SocialStrings.person_contact_web,
                SocialStrings.person_contact_vk, SocialStrings.person_contact_telegram, SocialStrings.person_contact_linkedin,
                SocialStrings.person_contact_skype, SocialStrings.person_contact_twitter, SocialStrings.person_contact_facebook,
                SocialStrings.person_contact_livejournal,
            ).map { UiText.Res(it) } + UiText.Dynamic("icq"),
            card.contacts.map { it.label },
        )
    }

    @Test
    fun aStudentInTheAppOffersTheFriendshipsNextStep() {
        fun actions(relationship: RelationshipState) =
            content(state(ProfilePart.Ready(student), ProfilePart.Ready(social.withRelationship(relationship)))).actions
        assertEquals(listOf(CardAction.ADD_FRIEND), actions(RelationshipState.NONE))
        assertEquals(listOf(CardAction.CANCEL_REQUEST), actions(RelationshipState.OUTGOING))
        assertEquals(listOf(CardAction.ACCEPT_REQUEST, CardAction.REJECT_REQUEST), actions(RelationshipState.INCOMING))
        // The friendship is a button: a tap on it asks and removes the friend.
        assertEquals(listOf(CardAction.FRIENDS), actions(RelationshipState.FRIENDS))
        assertEquals(emptyList(), actions(RelationshipState.BLOCKED))

        val friend = content(state(ProfilePart.Ready(student), ProfilePart.Ready(social.withRelationship(RelationshipState.FRIENDS))))
        assertFalse(friend.own)
        assertEquals(
            listOf(
                UiText.Joined(
                    listOf(UiText.Res(SocialStrings.person_group_course, listOf("M3206", 2)), UiText.Dynamic("ФИТиП")),
                    ", ",
                ),
            ),
            friend.headline,
        )
    }

    @Test
    fun writeTakesTheRoomLeftAfterAForwardStepAndBeforeAQuietState() {
        val reachable = student.copy(contacts = listOf(mail, telegram))
        fun card(relationship: RelationshipState) =
            content(state(ProfilePart.Ready(reachable), ProfilePart.Ready(social.withRelationship(relationship))))

        assertEquals(listOf(CardAction.ADD_FRIEND, CardAction.WRITE), card(RelationshipState.NONE).actions)
        assertEquals(listOf(CardAction.WRITE, CardAction.CANCEL_REQUEST), card(RelationshipState.OUTGOING).actions)
        assertEquals(listOf(CardAction.WRITE, CardAction.FRIENDS), card(RelationshipState.FRIENDS).actions)
        // The two answers keep the row; the icon row still reaches the contact.
        assertEquals(
            listOf(CardAction.ACCEPT_REQUEST, CardAction.REJECT_REQUEST),
            card(RelationshipState.INCOMING).actions,
        )
        assertEquals(listOf(false, false), card(RelationshipState.NONE).actions.map { it.quiet })
        assertEquals(listOf(false, true), card(RelationshipState.FRIENDS).actions.map { it.quiet })
    }

    @Test
    fun writeOpensTelegramElseTheFirstMailOrVkAndNeverAPhoneOrASite() {
        fun write(vararg contacts: PersonContact) =
            content(state(ProfilePart.Ready(student.copy(contacts = contacts.toList())), ProfilePart.Ready(social))).write

        assertEquals("https://t.me/test", write(phone, mail, vk, telegram)?.url)
        assertEquals("mailto:test@example.test", write(phone, mail, vk)?.url)
        assertEquals("https://vk.com/test", write(site, vk, mail)?.url)
        assertNull(write(phone, site))
        assertNull(write(PersonContact(ContactKind.TELEGRAM, "telegram", "@test", null)))

        val own = content(
            state(ProfilePart.Ready(student.copy(contacts = listOf(telegram))), ProfilePart.Ready(social.copy(isSelf = true))),
        )
        assertNull(own.write)
        assertEquals(emptyList(), own.actions)
    }

    @Test
    fun theWriteButtonSaysWhereItWritesAndTheOthersTheirFullAction() {
        val card = content(state(ProfilePart.Ready(student.copy(contacts = listOf(telegram))), ProfilePart.Ready(social)))

        assertEquals(
            UiText.Res(SocialStrings.user_profile_write_via, listOf(UiText.Res(SocialStrings.person_contact_telegram))),
            card.spokenLabel(CardAction.WRITE),
        )
        assertEquals(UiText.Res(SocialStrings.user_profile_add_friend_short), CardAction.ADD_FRIEND.label)
        assertEquals(UiText.Res(SocialStrings.user_profile_add_friend), card.spokenLabel(CardAction.ADD_FRIEND))
        assertEquals(UiText.Res(SocialStrings.user_action_accept), CardAction.ACCEPT_REQUEST.label)
        assertEquals(UiText.Res(SocialStrings.user_profile_accept_request), card.spokenLabel(CardAction.ACCEPT_REQUEST))
        assertEquals(UiText.Res(SocialStrings.user_status_friends), card.spokenLabel(CardAction.FRIENDS))
    }

    @Test
    fun theIconRowHasTheServicesFirstThenTheContactsThatLeadSomewhere() {
        val contacts = listOf(phone, site, vk, mail, telegram, PersonContact(ContactKind.SKYPE, "skype", "test", null))
        val card = content(state(ProfilePart.Ready(person.copy(contacts = contacts)), ProfilePart.Absent))

        assertEquals(
            listOf(
                AppIcon.BRAND_MY_ITMO, AppIcon.BRAND_ITMO, AppIcon.BRAND_TELEGRAM, AppIcon.BRAND_VK, AppIcon.MAIL,
                AppIcon.CALL, AppIcon.GLOBE,
            ),
            card.links.map { it.icon },
        )
        assertEquals(listOf(PersonService.MY_ITMO, PersonService.ISU), card.links.mapNotNull { it.service })
        assertEquals(card.services.map { it.spokenLabel }, card.links.take(2).map { it.spokenLabel })
        assertEquals(listOf(null, null), card.links.take(2).map { it.copyValue })
        assertEquals(
            ProfileLink(
                AppIcon.BRAND_TELEGRAM,
                UiText.Joined(listOf(UiText.Res(SocialStrings.person_contact_telegram), UiText.Dynamic("@test")), ", "),
                "https://t.me/test",
                copyValue = "@test",
            ),
            card.links[2],
        )
    }

    @Test
    fun theBirthdayIsAFactOfTheDayBackendSentAndIsAbsentWithoutOne() {
        fun card(birthday: Birthday?): UserProfileUiState.Content {
            val block = social.copy(profile = social.profile.copy(user = social.profile.user.copy(birthday = birthday)))
            return content(state(ProfilePart.Ready(student.copy(contacts = listOf(mail))), ProfilePart.Ready(block)))
        }
        val contact = ProfileFact(
            ProfileFactKind.CONTACT,
            UiText.Dynamic("test@example.test"),
            contact = ProfileContact(
                "test@example.test", UiText.Res(SocialStrings.person_contact_email), "mailto:test@example.test", AppIcon.MAIL,
            ),
        )

        val born = card(Birthday(3, 12))
        assertEquals(
            listOf(ProfileFact(ProfileFactKind.BIRTHDAY, UiText.Res(SocialStrings.user_profile_birthday, listOf("12 марта")))),
            born.facts,
        )
        // The contact's value is a line of its own after the facts, as text to copy; nothing waits behind `Подробнее`.
        assertEquals(listOf(contact), born.contactLines.shown)
        assertEquals(emptyList(), born.details)
        assertTrue(born.hasFactsCard)

        // With nothing else to say the card holds only the contact.
        val plain = card(null)
        assertEquals(emptyList(), plain.facts)
        assertEquals(listOf(contact), plain.contactLines.shown)
        assertTrue(plain.hasFactsCard)
        // Without facts and contacts there is no card.
        assertFalse(content(state(ProfilePart.Ready(student), ProfilePart.Absent)).hasFactsCard)
    }

    @Test
    fun theContactLinesPutTelegramThenVkThenMailFirstAndKeepTheRestInTheirOrder() {
        val skype = PersonContact(ContactKind.SKYPE, "skype", "test", null)
        fun order(vararg contacts: PersonContact) = content(
            state(ProfilePart.Ready(person.copy(contacts = contacts.toList())), ProfilePart.Absent, contactsExpanded = true),
        ).contactLines.shown.map { checkNotNull(it.contact).value }

        assertEquals(
            listOf("@test-tg", "@test-vk", "test@example.test", "+7 812 000-00-00", "example.test", "test"),
            order(phone, site, mail, skype, vk.copy(value = "@test-vk"), telegram.copy(value = "@test-tg")),
        )
        // Without Telegram VK leads; without both, mail; the rest keep My ITMO's order, also within a kind.
        assertEquals(listOf("@test", "test@example.test", "example.test", "+7 812 000-00-00"), order(site, phone, mail, vk))
        assertEquals(listOf("test@example.test", "+7 812 000-00-00", "test"), order(phone, skype, mail))
        val other = PersonContact(ContactKind.OTHER, "icq", "1", null)
        assertEquals(
            listOf("a@example.test", "b@example.test", "test", "1"),
            order(skype, mail.copy(value = "a@example.test"), other, mail.copy(value = "b@example.test")),
        )
    }

    @Test
    fun upToTwoContactsShowOutrightAndMoreCollapseToTheFirstWithARowForTheRest() {
        val many = listOf(phone, mail, vk, telegram, site)
        fun lines(count: Int, expanded: Boolean = false) = content(
            state(ProfilePart.Ready(person.copy(contacts = many.take(count))), ProfilePart.Absent, contactsExpanded = expanded),
        ).contactLines

        // One and two: every contact, no row; the flag changes nothing.
        for (count in 1..2) {
            for (expanded in listOf(false, true)) {
                val lines = lines(count, expanded)
                assertEquals(lines.all, lines.shown)
                assertEquals(count, lines.shown.size)
                assertEquals(0, lines.hidden)
                assertNull(lines.more)
            }
        }
        // Three: the first by the card's order (VK, since there is no Telegram), then `Ещё 2 контакта`.
        val three = lines(3)
        assertEquals(listOf("@test"), three.shown.map { checkNotNull(it.contact).value })
        assertEquals(AppIcon.BRAND_VK, three.shown.single().contact?.icon)
        assertEquals(2, three.hidden)
        assertEquals(UiText.Plural(SocialPlurals.user_profile_more_contacts, 2, listOf(2)), three.more)
        // Five: Telegram first, then `Ещё 4 контакта`.
        val five = lines(5)
        assertEquals(listOf(AppIcon.BRAND_TELEGRAM), five.shown.map { it.contact?.icon })
        assertEquals(UiText.Plural(SocialPlurals.user_profile_more_contacts, 4, listOf(4)), five.more)
        // Expanded: all of them in the card's order and no row.
        val open = lines(5, expanded = true)
        assertEquals(
            listOf(AppIcon.BRAND_TELEGRAM, AppIcon.BRAND_VK, AppIcon.MAIL, AppIcon.CALL, AppIcon.GLOBE),
            open.shown.map { it.contact?.icon },
        )
        assertEquals(open.all, open.shown)
        assertEquals(0, open.hidden)
        assertNull(open.more)
        // No contacts: no lines and no row.
        val none = lines(0)
        assertEquals(emptyList(), none.shown)
        assertNull(none.more)
    }

    @Test
    fun theFactsShowTheLessonNowTheNewestSubjectsAndARoomAndKeepTheRestBehindDetails() {
        val lesson = TeacherNowLesson(
            LocalTime(11, 40), LocalTime(13, 10), "Алгоритмы", 3, "2337", "Кронверкский пр., 49", false,
            listOf("M3207"), isNow = true,
        )
        val both = teacher.copy(
            rooms = teacher.rooms + PersonRoom("2120", "ул. Ломоносова, 9"),
            education = listOf(PersonEducation("M4150", 1, "ПИиКТ"), PersonEducation("P4110", null, null)),
            contacts = listOf(phone),
        )
        val taught = ProfilePart.Ready(
            TeacherLessons(
                setOf(1L),
                listOf("Алгоритмы", "Информатика", "Программирование"),
                mapOf("Программирование" to StudyTerm(2025, autumn = true)),
            ),
        )

        val card = content(
            state(ProfilePart.Ready(both), ProfilePart.Ready(social), teaches = taught, now = lesson, detailsExpanded = true),
        )

        val now = checkNotNull(card.teaching?.now)
        assertEquals(
            listOf(
                ProfileFact(ProfileFactKind.NOW, now.title, listOf(now.lesson, UiText.Dynamic("Кронверкский пр., 49"))),
                ProfileFact(
                    ProfileFactKind.TEACHES,
                    UiText.Joined(
                        listOf(UiText.Res(SocialStrings.person_teaches_you), UiText.Dynamic("Алгоритмы, Информатика")),
                        ": ",
                    ),
                ),
                ProfileFact(
                    ProfileFactKind.ROOM,
                    UiText.Joined(
                        listOf(UiText.Res(SocialStrings.person_room, listOf("1410")), UiText.Dynamic("Кронверкский пр., 49")),
                        ", ",
                    ),
                ),
            ),
            card.facts,
        )
        assertEquals(
            listOf(ProfileFactKind.TEACHES, ProfileFactKind.ROOM, ProfileFactKind.GROUP),
            card.details.map { it.kind },
        )
        assertEquals(UiText.Dynamic("P4110"), card.details[2].text)
        // The contact is not behind `Подробнее`: it is a line of its own.
        assertEquals("+7 812 000-00-00", card.contactLines.shown.single().contact?.value)
        assertTrue(card.detailsExpanded)
        // The header names the position and the first group, so the facts do not repeat them.
        assertEquals(2, card.headline.size)
        assertEquals(UiText.Dynamic("Доцент, ПИиКТ"), card.headline.first())
    }

    @Test
    fun aStudentWithoutTheAppIsInvitedButNotWhenTheViewerIsNotConnected() {
        val missing = state(ProfilePart.Ready(student), ProfilePart.Absent, absence = SocialAbsence.NOT_REGISTERED)
        assertEquals(listOf(CardAction.INVITE), content(missing).actions)

        val unknown = state(ProfilePart.Ready(student), ProfilePart.Absent, absence = SocialAbsence.NOT_CONNECTED)
        assertEquals(emptyList(), content(unknown).actions)

        // The directory's contact needs no Backend: `Написать` stays, after the invitation or alone.
        val reachable = ProfilePart.Ready(student.copy(contacts = listOf(telegram)))
        assertEquals(
            listOf(CardAction.INVITE, CardAction.WRITE),
            content(state(reachable, ProfilePart.Absent, absence = SocialAbsence.NOT_REGISTERED)).actions,
        )
        assertEquals(
            listOf(CardAction.WRITE),
            content(state(reachable, ProfilePart.Absent, absence = SocialAbsence.NOT_CONNECTED)).actions,
        )
    }

    @Test
    fun aPureTeacherHasNoFriendshipAndTheirTeachingBlockShowsWhereToFindThem() {
        val card = content(
            state(ProfilePart.Ready(teacher), ProfilePart.Absent, ProfilePart.Ready(reviews), absence = SocialAbsence.NOT_REGISTERED),
        )

        assertEquals(emptyList(), card.actions)
        assertNull(card.study)
        assertFalse(card.teachingFirst)
        assertEquals(listOf<UiText>(UiText.Dynamic("Доцент, ПИиКТ")), card.headline)
        assertEquals(listOf(ProfileFactKind.ROOM), card.facts.map { it.kind })
        assertEquals(emptyList(), card.details)
        val teaching = assertIs<TeachingBlock>(card.teaching)
        assertEquals(listOf(ProfileLine(UiText.Res(SocialStrings.person_room, listOf("1410")), "Кронверкский пр., 49")), teaching.rooms)
        assertEquals(1, card.reviews?.count)
    }

    @Test
    fun aSubjectOfAnEarlierTermSaysWhenItWasInsteadOfTheTeacherTeachingNow() {
        val past = mapOf("Программирование" to StudyTerm(2025, autumn = true), "Дискретная математика" to StudyTerm(2026, autumn = false))
        val taught = ProfilePart.Ready(TeacherLessons(setOf(1L), listOf("Алгоритмы", "Дискретная математика", "Программирование"), past))

        val card = content(state(ProfilePart.Ready(teacher), ProfilePart.Ready(social), ProfilePart.Ready(reviews), taught))

        assertEquals(
            listOf(
                TaughtSubject("Алгоритмы", UiText.Res(SocialStrings.person_teaches_you)),
                TaughtSubject("Дискретная математика", UiText.Res(SocialStrings.person_taught_you_spring, listOf("2026"))),
                TaughtSubject("Программирование", UiText.Res(SocialStrings.person_taught_you_autumn, listOf("2025"))),
            ),
            card.teaching?.subjects,
        )
    }

    @Test
    fun whoTeachesTheViewerComesTeachingFirstWithTheReviewButton() {
        val both = teacher.copy(education = listOf(PersonEducation("M4150", 1, "ПИиКТ")))
        val writable = teacherReviews(5, canWrite = true).copy(knownTeacher = true)
        val taught = ProfilePart.Ready(TeacherLessons(setOf(1L), listOf("Алгоритмы")))

        val card = content(state(ProfilePart.Ready(both), ProfilePart.Ready(social), ProfilePart.Ready(writable), taught))

        assertTrue(card.teachingFirst)
        assertEquals(listOf("Алгоритмы"), card.teaching?.subjects?.map { it.name })
        assertEquals(listOf(CardAction.WRITE_REVIEW, CardAction.ADD_FRIEND), card.actions)

        val notTaught = content(state(ProfilePart.Ready(both), ProfilePart.Ready(social), ProfilePart.Ready(writable)))
        assertFalse(notTaught.teachingFirst)
        assertEquals(listOf(CardAction.ADD_FRIEND, CardAction.WRITE_REVIEW), notTaught.actions)

        // A friend who teaches: the review and the friendship fill the row, the contact stays in the icons.
        val reachable = ProfilePart.Ready(both.copy(contacts = listOf(telegram)))
        val friend = ProfilePart.Ready(social.withRelationship(RelationshipState.FRIENDS))
        assertEquals(
            listOf(CardAction.WRITE_REVIEW, CardAction.FRIENDS),
            content(state(reachable, friend, ProfilePart.Ready(writable), taught)).actions,
        )
        // The answer to a request is always its pair, also where a review could be written.
        val incoming = ProfilePart.Ready(social.withRelationship(RelationshipState.INCOMING))
        assertEquals(
            listOf(CardAction.ACCEPT_REQUEST, CardAction.REJECT_REQUEST),
            content(state(reachable, incoming, ProfilePart.Ready(writable), taught)).actions,
        )
        // A teacher outside ITMO.Widgets: the review, then the contact; the contact alone without a review to write.
        val pure = ProfilePart.Ready(teacher.copy(contacts = listOf(mail)))
        assertEquals(
            listOf(CardAction.WRITE_REVIEW, CardAction.WRITE),
            content(state(pure, ProfilePart.Absent, ProfilePart.Ready(writable), taught, SocialAbsence.NOT_REGISTERED)).actions,
        )
        assertEquals(
            listOf(CardAction.WRITE),
            content(state(pure, ProfilePart.Absent, ProfilePart.Ready(reviews), absence = SocialAbsence.NOT_REGISTERED)).actions,
        )
    }

    @Test
    fun theStudyRowsFollowBackendsCapabilitiesAndAreAllOpenToSelf() {
        val shared = social.copy(profile = backendProfile.copy(user = backendProfile.user.copy(
            sharing = backendProfile.user.sharing.copy(schedule = true, sport = false, friends = true),
        )))
        val study = content(state(ProfilePart.Ready(student), ProfilePart.Ready(shared))).study
        assertEquals(Triple(true, false, true), study?.let { Triple(it.schedule, it.sport, it.friends) })

        val closed = social.copy(profile = backendProfile.copy(user = backendProfile.user.copy(
            sharing = backendProfile.user.sharing.copy(schedule = false, sport = false, friends = false),
        )))
        val self = content(state(ProfilePart.Ready(student), ProfilePart.Ready(closed.copy(isSelf = true))))
        assertEquals(Triple(true, true, true), self.study?.let { Triple(it.schedule, it.sport, it.friends) })
        assertEquals(emptyList(), self.actions)
        assertTrue(self.own)
    }

    @Test
    fun theReviewsCarryTheOwnReviewAndTheBusyReview() {
        val section = teacherReviews(5, reviews.reviews, mine = ownReview(), canVote = false)

        val card = content(state(ProfilePart.Ready(teacher), ProfilePart.Absent, ProfilePart.Ready(section), busyId = "own"))

        assertEquals(
            ProfileReviews(reviews.reviews, ownReview(), canWrite = false, canVote = false, canReport = true, busyId = "own"),
            card.reviews,
        )
    }

    @Test
    fun theLessonNowSaysUntilWhenAndWhereAndTheNextOneWhen() {
        val lesson = TeacherNowLesson(
            LocalTime(11, 40), LocalTime(13, 10), "Алгоритмы", 3, "2337", "Кронверкский пр., 49", false,
            listOf("M3207", "M3208"), isNow = true,
        )

        val now = assertIs<TeachingBlock>(content(state(ProfilePart.Ready(teacher), ProfilePart.Absent, now = lesson)).teaching).now

        assertEquals(
            UiText.Res(SocialStrings.person_now_line, listOf(UiText.Res(SocialStrings.person_room, listOf("2337")), "13:10")),
            now?.title,
        )
        assertEquals("Кронверкский пр., 49", now?.building)
        assertEquals(
            UiText.Joined(
                listOf(
                    UiText.Dynamic("Алгоритмы"),
                    UiText.Res(SocialStrings.person_lesson_for, listOf(UiText.LowercaseFirst(lessonTypeName(3)), "M3207, M3208")),
                ),
                ", ",
            ),
            now?.lesson,
        )

        val next = teacherNowLine(lesson.copy(start = LocalTime(9, 5), isNow = false, online = true, room = null, groups = emptyList()))
        assertEquals(
            UiText.Res(SocialStrings.person_next_line, listOf("09:05", UiText.Res(SocialStrings.person_lesson_online))),
            next.title,
        )
        assertNull(next.building)
        assertFalse(next.isNow)

        // A lesson that has only a building is in that building; it is not repeated under the line.
        val inBuilding = teacherNowLine(lesson.copy(room = " "))
        assertEquals(
            UiText.Res(SocialStrings.person_now_line, listOf(UiText.Dynamic("Кронверкский пр., 49"), "13:10")),
            inBuilding.title,
        )
        assertNull(inBuilding.building)
    }

    private fun SocialBlock.sharingFriends(friends: Boolean) =
        copy(profile = profile.copy(user = profile.user.copy(sharing = profile.user.sharing.copy(friends = friends))))

    private fun mutual(count: Int): UiText = UiText.Plural(SocialPlurals.user_profile_mutual_friends, count, listOf(count))

    @Test
    fun theFriendsRowCountsThePersonsFriendsAndTheOnesTheViewerSharesWithThem() {
        val open = ProfilePart.Ready(social.sharingFriends(true))
        // Every listed profile carries its relationship to the viewer: two of the four are the viewer's friends.
        val list = listOf(
            profile(11, RelationshipState.FRIENDS), profile(12), profile(13, RelationshipState.FRIENDS),
            profile(14, RelationshipState.OUTGOING),
        )
        content(state(ProfilePart.Ready(student), open, personFriends = list)).let {
            assertEquals(4, it.friendCount)
            assertEquals(mutual(2), it.mutualFriends)
        }
        // The viewer's own list, when the app has it, decides: it follows a friendship that changed in this session.
        content(state(ProfilePart.Ready(student), open, personFriends = list, viewerFriends = listOf(profile(12), profile(99)))).let {
            assertEquals(4, it.friendCount)
            assertEquals(mutual(1), it.mutualFriends)
        }
        // Nobody shared: the count alone.
        content(state(ProfilePart.Ready(student), open, personFriends = list, viewerFriends = emptyList())).let {
            assertEquals(4, it.friendCount)
            assertNull(it.mutualFriends)
        }
        content(state(ProfilePart.Ready(student), open, personFriends = listOf(profile(12)))).let {
            assertEquals(1, it.friendCount)
            assertNull(it.mutualFriends)
        }
    }

    @Test
    fun theFriendsRowHasNoNumbersWithoutTheListWithAnEmptyOneAndWhenBackendHidesTheFriends() {
        val open = ProfilePart.Ready(social.sharingFriends(true))
        val list = listOf(profile(11, RelationshipState.FRIENDS), profile(12))
        // Not loaded yet, refused or failed: the row as it was.
        content(state(ProfilePart.Ready(student), open, viewerFriends = list)).let {
            assertTrue(checkNotNull(it.study).friends)
            assertNull(it.friendCount)
            assertNull(it.mutualFriends)
        }
        content(state(ProfilePart.Ready(student), open, personFriends = emptyList())).let {
            assertNull(it.friendCount)
            assertNull(it.mutualFriends)
        }
        // Backend does not let the viewer open the friends: no row, so no numbers either, whatever a cache holds.
        content(state(ProfilePart.Ready(student), ProfilePart.Ready(social.sharingFriends(false)), personFriends = list)).let {
            assertFalse(it.study?.friends == true)
            assertNull(it.friendCount)
            assertNull(it.mutualFriends)
        }
        // Without Backend's profile there is no row at all.
        content(state(ProfilePart.Ready(student), ProfilePart.Absent, personFriends = list)).let {
            assertNull(it.friendCount)
            assertNull(it.mutualFriends)
        }
    }

    @Test
    fun theOwnCardCountsTheViewersFriendsAndNeverSaysShared() {
        val own = ProfilePart.Ready(social.copy(isSelf = true))
        val mine = listOf(profile(11, RelationshipState.FRIENDS), profile(12, RelationshipState.FRIENDS), profile(13, RelationshipState.FRIENDS))
        content(state(ProfilePart.Ready(student), own, viewerFriends = mine, personFriends = listOf(profile(11, RelationshipState.FRIENDS)))).let {
            assertEquals(3, it.friendCount)
            assertNull(it.mutualFriends)
        }
        // The viewer's list is not known yet, or empty: no number.
        assertNull(content(state(ProfilePart.Ready(student), own)).friendCount)
        assertNull(content(state(ProfilePart.Ready(student), own, viewerFriends = emptyList())).friendCount)
    }

    private fun SocialBlock.withRelationship(relationship: RelationshipState) =
        copy(profile = profile.copy(relationship = relationship))

    private fun content(state: UserProfileUiState) = assertIs<UserProfileUiState.Content>(state)

    private fun state(
        person: ProfilePart<Person>,
        social: ProfilePart<SocialBlock>,
        reviews: ProfilePart<TeacherReviews> = ProfilePart.Absent,
        teaches: ProfilePart<TeacherLessons> = ProfilePart.Absent,
        absence: SocialAbsence? = null,
        busyId: String? = null,
        now: TeacherNowLesson? = null,
        detailsExpanded: Boolean = false,
        personFriends: List<UserProfile>? = null,
        viewerFriends: List<UserProfile>? = null,
        contactsExpanded: Boolean = false,
    ) = userProfileUiState(
        5, person, social, reviews, teaches, absence, now, busyId, detailsExpanded = detailsExpanded,
        personFriends = personFriends, viewerFriends = viewerFriends, contactsExpanded = contactsExpanded,
    )
}
