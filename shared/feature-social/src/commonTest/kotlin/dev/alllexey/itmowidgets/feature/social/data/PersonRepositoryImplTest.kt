package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmowidgets.core.demo.DemoPeople
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.noDemo
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonEducation
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonPosition
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonRoom
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

/** The directory profile through `PersonRepositoryImpl` and the 2.x client, with a MockEngine for my.itmo.ru. */
class PersonRepositoryImplTest {

    private val requests = mutableListOf<HttpRequestData>()

    @Test
    fun aFoundPersonIsMappedWithContactsAndCachedAfterOneRequestWithTheStoredToken() = runTest {
        val repository = repository { respondJson(PersonalityFixtures.PERSON) }

        val result = repository.person(PersonalityFixtures.PERSON_ISU)

        val expected = Person(
            PersonalityFixtures.PERSON_ISU, "Тестовый Профиль Синтетический", "https://example.invalid/photo/100001.jpg",
            listOf(PersonPosition("Инженер", "Тестовый отдел")), emptyList(),
            listOf(PersonEducation("T3100", 3, "Тестовый факультет")),
            listOf(PersonContact(ContactKind.EMAIL, "E-mail", "test@example.invalid", "mailto:test@example.invalid")),
        )
        assertEquals(AppResult.Success(expected), result)
        assertEquals(expected, repository.cachedPerson(PersonalityFixtures.PERSON_ISU))
        assertEquals("/api/personalities/persons/100001", requests.single().url.encodedPath)
        assertEquals("Bearer $STORED_ACCESS", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun studentEmployeeAndServiceProfilesKeepOnlyPresentationFacts() = runTest {
        val bodies = mapOf(
            PersonalityFixtures.STUDENT_ISU to PersonalityFixtures.STUDENT,
            PersonalityFixtures.EMPLOYEE_ISU to PersonalityFixtures.EMPLOYEE,
            PersonalityFixtures.SERVICE_ISU to PersonalityFixtures.SERVICE,
        )
        val repository = repository { request -> respondJson(bodies.getValue(request.url.encodedPath.substringAfterLast('/').toInt())) }

        assertEquals(
            AppResult.Success(Person(PersonalityFixtures.STUDENT_ISU, "Тестовый Студент", "https://example.test/student.jpg",
                emptyList(), emptyList(), listOf(PersonEducation("T1234", 3, "Тестовый факультет")))),
            repository.person(PersonalityFixtures.STUDENT_ISU),
        )
        assertEquals(
            AppResult.Success(Person(PersonalityFixtures.EMPLOYEE_ISU, "Тестовый Сотрудник", "https://example.test/employee.jpg",
                listOf(PersonPosition("Преподаватель", "Тестовое подразделение")), emptyList(), emptyList(),
                listOf(PersonContact(ContactKind.EMAIL, "Электронная почта", "teacher@example.test", "mailto:teacher@example.test")))),
            repository.person(PersonalityFixtures.EMPLOYEE_ISU),
        )
        assertEquals(
            AppResult.Success(Person(PersonalityFixtures.SERVICE_ISU, "Тестовая Служебная Запись", null,
                emptyList(), emptyList(), emptyList())),
            repository.person(PersonalityFixtures.SERVICE_ISU),
        )
    }

    @Test
    fun factsAreTrimmedAndBlankOrRepeatedOnesAreDropped() = runTest {
        val repository = repository {
            respondJson(
                """{"error_code":0,"result":{"isu":100001,"fio":" Тестовая Персона ","photo":" https://example.test/photo ",
                "positions":[
                    {"position_name":" Преподаватель ","department_name":" Факультет "},
                    {"position_name":"Преподаватель","department_name":"Факультет"},
                    {"position_name":" ","department_name":" Кафедра "},
                    {"position_name":" Ассистент ","department_name":null},
                    {"position_name":" ","department_name":null}],
                "rooms":[{"room_number":" 101 ","bld_name":" Корпус "},{"room_number":"101","bld_name":"Корпус"},
                    {"room_number":" ","bld_name":"Корпус"},{"room_number":" 102 ","bld_name":" "}],
                "education":[{"group":" T100 ","course":" 2 ","faculty_name":" Факультет "},
                    {"group":"T100","course":"2","faculty_name":"Факультет"},
                    {"group":null,"course":"abc","faculty_name":" Институт "},
                    {"group":" T200 ","course":"0","faculty_name":" "},
                    {"group":" ","course":"3","faculty_name":null}]}}"""
            )
        }

        val person = (repository.person(100001) as AppResult.Success).value

        assertEquals(Person(100001, "Тестовая Персона", "https://example.test/photo",
            listOf(PersonPosition("Преподаватель", "Факультет"), PersonPosition(null, "Кафедра"), PersonPosition("Ассистент", null)),
            listOf(PersonRoom("101", "Корпус"), PersonRoom("102", null)),
            listOf(PersonEducation("T100", 2, "Факультет"), PersonEducation(null, null, "Институт"), PersonEducation("T200", null, null))), person)
    }

    @Test
    fun nullListsAndBlankOptionalValuesBecomeEmptyPresentationFacts() = runTest {
        val repository = repository {
            respondJson("""{"error_code":0,"result":{"isu":100001,"fio":null,"photo":" ","positions":null,"rooms":null,"education":null}}""")
        }

        assertEquals(AppResult.Success(Person(100001, "", null, emptyList(), emptyList(), emptyList())), repository.person(100001))
    }

    @Test
    fun contactsAreTrimmedDeduplicatedAndOnlySafeDestinationsAreOpened() = runTest {
        val repository = repository { respondJson("""{"error_code":0,"result":{"isu":100001,"contacts":[
            {"contact_alias":" E-mail ","contact":[" test@example.test ","test@example.test", " "]},
            {"contact_alias":"Телефон","contact":["+7(812)2320316"]},
            {"contact_alias":"LinkedIn","contact":["in/ivan-p-loginov"]},
            {"contact_alias":"vkontakte","contact":["ivan.p.loginov","@ivan.p.loginov"]},
            {"contact_alias":"Другое","contact":["javascript:alert(1)"]}]}}""") }
        val contacts = (repository.person(100001) as AppResult.Success).value.contacts
        assertEquals(listOf("mailto:test@example.test", "tel:+78122320316",
            "https://www.linkedin.com/in/ivan-p-loginov", "https://vk.com/ivan.p.loginov", null), contacts.map { it.url })
        assertEquals("Другое", contacts.last().label)
    }

    @Test
    fun aProfileLinkInTheSiteFieldJoinsTheSameHandleOfItsOwnField() = runTest {
        val repository = repository { respondJson("""{"error_code":0,"result":{"isu":100001,"contacts":[
            {"contact_alias":"web","contact":["t.me/test_handle","vk.com/test_handle","example.test"]},
            {"contact_alias":"telegram","contact":["@test_handle"]},
            {"contact_alias":"Другое","contact":["https://example.test"]},
            {"contact_alias":"Ещё","contact":["https://example.test"]}]}}""") }
        val contacts = (repository.person(100001) as AppResult.Success).value.contacts
        assertEquals(
            listOf(
                PersonContact(ContactKind.TELEGRAM, "web", "@test_handle", "https://t.me/test_handle"),
                PersonContact(ContactKind.VK, "web", "@test_handle", "https://vk.com/test_handle"),
                PersonContact(ContactKind.WEB, "web", "example.test", "https://example.test"),
                PersonContact(ContactKind.OTHER, "Другое", "https://example.test", "https://example.test"),
                PersonContact(ContactKind.OTHER, "Ещё", "https://example.test", "https://example.test"),
            ),
            contacts,
        )
    }

    @Test
    fun coursesAcceptOnlyPositiveIntegers() = runTest {
        for (course in listOf("abc", "0", "-2", "2.5", "2147483648", "")) {
            val repository = repository {
                respondJson("""{"error_code":0,"result":{"isu":100001,"education":[{"group":"T100","course":"$course"}]}}""")
            }

            val person = (repository.person(100001) as AppResult.Success).value

            assertNull(person.education.single().course, course)
        }
    }

    @Test
    fun theObservedBadRequestWithErrorCodeOneHundredMeansNotFound() = runTest {
        val repository = repository { respondJson(PersonalityFixtures.MISSING_PERSON, HttpStatusCode.BadRequest) }

        assertEquals(AppResult.Failure(AppError.NotFound), repository.person(100001))
        assertEquals(1, requests.size)
    }

    @Test
    fun anyOtherBadRequestStaysAnError() = runTest {
        val bodies = listOf("""{"error_code":101,"result":null}""", """{"result":null}""", "not json", "")
        for (body in bodies) {
            val repository = repository { respondJson(body, HttpStatusCode.BadRequest) }

            val result = repository.person(100001) as AppResult.Failure

            assertIs<AppError.Unknown>(result.error, body)
        }
    }

    @Test
    fun errorCodeOneHundredInASuccessfulHTTPAnswerStaysAnError() = runTest {
        val repository = repository { respondJson(PersonalityFixtures.MISSING_PERSON) }

        assertTrue((repository.person(100001) as AppResult.Failure).error is AppError.Unknown)
    }

    @Test
    fun a404MeansNotFoundWhateverItsBody() = runTest {
        for (body in listOf(PersonalityFixtures.MISSING_PERSON, "<html>Not Found</html>")) {
            val repository = repository { respond(body, HttpStatusCode.NotFound) }

            assertEquals(AppResult.Failure(AppError.NotFound), repository.person(100001), body)
        }
    }

    @Test
    fun aSuccessfulAnswerWithoutAResultOrForAnotherISUMeansNotFound() = runTest {
        for (body in listOf("""{"error_code":0,"result":null}""", """{"error_code":0}""", """{"error_code":0,"result":{"isu":100002}}""")) {
            val repository = repository { respondJson(body) }

            assertEquals(AppResult.Failure(AppError.NotFound), repository.person(100001), body)
            assertNull(repository.cachedPerson(100001))
        }
    }

    @Test
    fun serviceProfileIsuOneIsNotTreatedAsMissing() = runTest {
        val repository = repository { respondJson("""{"error_code":0,"result":{"isu":1,"fio":"Служебная запись"}}""") }

        assertEquals(1, (repository.person(1) as AppResult.Success).value.isu)
    }

    @Test
    fun failuresKeepTheCachedPersonAndClearingForgetsIt() = runTest {
        val answers = ArrayDeque(listOf(
            HttpStatusCode.OK to PersonalityFixtures.PERSON,
            HttpStatusCode.BadRequest to PersonalityFixtures.MISSING_PERSON,
            HttpStatusCode.BadRequest to """{"error_code":101,"result":null}""",
            HttpStatusCode.BadGateway to "<html>Bad Gateway</html>",
        ))
        val repository = repository { answers.removeFirst().let { (status, body) -> respondJson(body, status) } }
        val isu = PersonalityFixtures.PERSON_ISU
        assertNull(repository.cachedPerson(isu))

        val person = (repository.person(isu) as AppResult.Success).value
        assertEquals(AppResult.Failure(AppError.NotFound), repository.person(isu))
        assertTrue((repository.person(isu) as AppResult.Failure).error is AppError.Unknown)
        assertTrue((repository.person(isu) as AppResult.Failure).error is AppError.Unknown)
        assertEquals(person, repository.cachedPerson(isu))
        assertEquals(4, requests.size)

        repository.clearSessionData()

        assertNull(repository.cachedPerson(isu))
    }

    @Test
    fun aNetworkFailureMapsToNetworkWithoutBeingTreatedAsMissing() = runTest {
        val repository = repository { throw IOException("Synthetic offline response") }

        assertEquals(AppResult.Failure(AppError.Network), repository.person(100001))
    }

    @Test
    fun cancellationIsRethrownInsteadOfConvertedToAnAppError() = runTest {
        val repository = repository { throw CancellationException("Synthetic cancellation") }

        try {
            repository.person(100001)
            fail("Cancellation was swallowed")
        } catch (actual: CancellationException) {
            assertEquals("Synthetic cancellation", actual.message)
        }
    }

    @Test
    fun theDemoPersonCostsNoRequest() = runTest {
        val repository = PersonRepositoryImpl(unreachablePersonalitiesClient(), FakeDemoMode(active = true), testAppDispatchers())

        val person = (repository.person(DemoPeople.MARIA.isu) as AppResult.Success).value

        assertEquals(person, repository.cachedPerson(DemoPeople.MARIA.isu))
        assertEquals(AppResult.Failure(AppError.NotFound), repository.person(1))
    }

    @Test
    fun aSlowReadCannotRestoreAContactAfterANewerDirectoryAnswer() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val isu = PersonalityFixtures.PERSON_ISU
        val repository = repository {
            if (started.complete(Unit)) {
                release.await()
                respondJson(PersonalityFixtures.PERSON)
            } else {
                respondJson("""{"error_code":0,"result":{"isu":$isu,"fio":"Тестовый Профиль","contacts":[]}}""")
            }
        }
        val earlier = async { repository.person(isu) }
        started.await()
        val fresh = (repository.person(isu) as AppResult.Success).value
        release.complete(Unit)

        assertTrue(fresh.contacts.isEmpty())
        assertEquals(AppResult.Success(fresh), earlier.await())
        assertEquals(fresh, repository.cachedPerson(isu))
        assertEquals(2, requests.size)
    }

    @Test
    fun aProfileRefreshWithANewPhoneNumberWinsOverAnOlderIconsRead() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val isu = PersonalityFixtures.PERSON_ISU
        val repository = repository {
            if (started.complete(Unit)) {
                release.await()
                respondJson(PersonalityFixtures.PERSON)
            } else {
                respondJson(PersonalityFixtures.PERSON.replace("test@example.invalid", "+70000000000").replace("E-mail", "Телефон"))
            }
        }
        val icons = PersonContactsRepositoryImpl(repository)
        val earlier = async { icons.contactKinds(isu) }
        started.await()
        val profile = (repository.person(isu) as AppResult.Success).value
        release.complete(Unit)

        assertEquals(ContactKind.PHONE, profile.contacts.single().kind)
        assertEquals(profile.contactKinds(), earlier.await())
        assertEquals(profile.contactKinds(), icons.cachedContactKinds(isu))
        assertEquals(2, requests.size)
    }

    @Test
    fun switchingToDemoDuringALookupDoesNotCacheTheRealAnswer() = runTest {
        val demo = FakeDemoMode()
        val client = personalitiesClient(requests) {
            demo.active.value = true
            respondJson(PersonalityFixtures.PERSON)
        }
        val repository = PersonRepositoryImpl(client, demo, testAppDispatchers())

        assertEquals(AppResult.Failure(AppError.DemoUnavailable), repository.person(PersonalityFixtures.PERSON_ISU))
        assertNull(repository.cachedPerson(PersonalityFixtures.PERSON_ISU))
        assertEquals(1, requests.size)
    }

    @Test
    fun clearingTheSessionAlsoDiscardsAnInFlightDirectoryAnswer() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val isu = PersonalityFixtures.PERSON_ISU
        val repository = repository {
            started.complete(Unit)
            release.await()
            respondJson(PersonalityFixtures.PERSON)
        }
        val earlier = async { repository.person(isu) }
        started.await()
        repository.clearSessionData()
        release.complete(Unit)

        assertEquals(AppResult.Failure(AppError.Unauthorized), earlier.await())
        assertNull(repository.cachedPerson(isu))
    }

    private fun TestScope.repository(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        PersonRepositoryImpl(personalitiesClient(requests, answer), noDemo(), testAppDispatchers())
}
