package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmowidgets.core.demo.DemoPeople
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.feature.social.domain.PersonRepository
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class PersonContactsRepositoryImplTest {
    @Test
    fun everyDirectoryKindMapsToTheKindAnotherScreenTellsApart() {
        val expected = mapOf(
            ContactKind.EMAIL to PersonContactKind.EMAIL,
            ContactKind.PHONE to PersonContactKind.PHONE,
            ContactKind.TELEGRAM to PersonContactKind.TELEGRAM,
            ContactKind.VK to PersonContactKind.VK,
            ContactKind.WEB to PersonContactKind.OTHER,
            ContactKind.LINKEDIN to PersonContactKind.OTHER,
            ContactKind.SKYPE to PersonContactKind.OTHER,
            ContactKind.TWITTER to PersonContactKind.OTHER,
            ContactKind.FACEBOOK to PersonContactKind.OTHER,
            ContactKind.LIVEJOURNAL to PersonContactKind.OTHER,
            ContactKind.OTHER to PersonContactKind.OTHER,
        )
        assertEquals(expected, ContactKind.entries.associateWith { it.toPersonContactKind() })
    }

    @Test
    fun theKindsKeepTheDirectoryOrderAndEachComesOnce() = runTest {
        val people = People(
            mapOf(
                7 to listOf(
                    ContactKind.TELEGRAM, ContactKind.EMAIL, ContactKind.WEB, ContactKind.EMAIL,
                    ContactKind.LINKEDIN, ContactKind.PHONE, ContactKind.VK,
                ),
            ),
        )
        val contacts = PersonContactsRepositoryImpl(people)
        assertEquals(
            listOf(
                PersonContactKind.TELEGRAM, PersonContactKind.EMAIL, PersonContactKind.OTHER,
                PersonContactKind.PHONE, PersonContactKind.VK,
            ),
            contacts.contactKinds(7),
        )
    }

    @Test
    fun nothingIsKnownBeforeAReadAndTheCardsCacheAnswersAfterIt() = runTest {
        val people = People(mapOf(7 to listOf(ContactKind.EMAIL), 8 to emptyList()))
        val contacts = PersonContactsRepositoryImpl(people)
        assertNull(contacts.cachedContactKinds(7))
        assertEquals(listOf(PersonContactKind.EMAIL), contacts.contactKinds(7))
        assertEquals(listOf(PersonContactKind.EMAIL), contacts.cachedContactKinds(7))
        // A person without contacts is read, with none: an empty list, not null.
        assertEquals(emptyList(), contacts.contactKinds(8))
        assertEquals(emptyList(), contacts.cachedContactKinds(8))
        assertEquals(listOf(7, 8), people.calls)
    }

    @Test
    fun aMissingPersonAFailureAndAnInvalidIsuAreNotRead() = runTest {
        val people = People(emptyMap())
        val contacts = PersonContactsRepositoryImpl(people)
        assertNull(contacts.contactKinds(7))
        people.failure = AppError.Network
        assertNull(contacts.contactKinds(7))
        assertNull(contacts.cachedContactKinds(7))
        assertEquals(listOf(7, 7), people.calls)
        assertNull(contacts.contactKinds(0))
        assertNull(contacts.contactKinds(-1))
        assertEquals(listOf(7, 7), people.calls)
    }

    @Test
    fun theDemoSessionAnswersFromItsFixtureWithoutARequest() = runTest {
        val people = PersonRepositoryImpl(unreachablePersonalitiesClient(), FakeDemoMode(active = true), testAppDispatchers())
        val contacts = PersonContactsRepositoryImpl(people)
        // The demo people list no contacts: read, with none.
        assertEquals(emptyList(), contacts.contactKinds(DemoPeople.MARIA.isu))
        assertEquals(emptyList(), contacts.cachedContactKinds(DemoPeople.MARIA.isu))
    }

    private class People(private val kinds: Map<Int, List<ContactKind>>) : PersonRepository {
        private val cache = mutableMapOf<Int, Person>()
        val calls = mutableListOf<Int>()
        var failure: AppError? = null

        override fun cachedPerson(isu: Int) = cache[isu]

        override suspend fun person(isu: Int): AppResult<Person> {
            calls += isu
            failure?.let { return AppResult.Failure(it) }
            val contacts = kinds[isu] ?: return AppResult.Failure(AppError.NotFound)
            val person = Person(
                isu = isu,
                name = "Person",
                photoUrl = null,
                positions = emptyList(),
                rooms = emptyList(),
                education = emptyList(),
                contacts = contacts.mapIndexed { index, kind -> PersonContact(kind, kind.name, "value-$index", null) },
            )
            cache[isu] = person
            return AppResult.Success(person)
        }
    }
}
