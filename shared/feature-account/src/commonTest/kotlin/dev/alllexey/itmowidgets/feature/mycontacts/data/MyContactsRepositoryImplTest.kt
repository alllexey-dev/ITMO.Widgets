package dev.alllexey.itmowidgets.feature.mycontacts.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContact
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRead
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

/**
 * The user's contacts against a fake ISU of the anonymized pages: what is read, which change requests go out in which
 * order, and what the user is told when ISU refuses or a step fails.
 */
class MyContactsRepositoryImplTest {

    private val dispatcher = StandardTestDispatcher()
    private val isu = FakeIsuContacts()
    private var owner = IsuContactFixtures.USER.toInt()

    @Test
    fun aReadShowsBothPagesInTheListsOrderAndTheTelegramNameOnce() = runTest(dispatcher) {
        val repository = repository()

        val read = assertIs<MyContactsRead.Ready>(success(repository.load()))

        assertEquals(
            listOf(
                MyContact("9100001", MyContactKind.EMAIL, "anna.example@example.com"),
                MyContact("9100002", MyContactKind.EMAIL, "a.example@example.org"),
                MyContact("9100004", MyContactKind.PHONE, "+7(921)000-00-00"),
                MyContact("9100003", MyContactKind.SITE, "example.com/anna"),
                MyContact("TELEGRAM", MyContactKind.TELEGRAM, "anna_example"),
            ),
            read.contacts.contacts,
        )
        assertTrue(read.contacts.socialEditable)
        assertEquals(read.contacts, repository.contacts.value)
        assertEquals(emptyList(), isu.changes, "a read sends nothing that changes ISU")
    }

    @Test
    fun aRowWithoutATypeThatIsNotTheTelegramNameIsOther() = runTest(dispatcher) {
        isu.social[FakeIsuContacts.TELEGRAM] = "@Someone_Else"

        val contacts = ready(repository().load())

        assertEquals("anna_example", contacts.contacts.single { it.kind == MyContactKind.OTHER }.value)
        assertEquals("@Someone_Else", contacts.contacts.single { it.kind == MyContactKind.TELEGRAM }.value)
    }

    @Test
    fun theTelegramRowIsTheSameNameWrittenAnotherWay() = runTest(dispatcher) {
        isu.social[FakeIsuContacts.TELEGRAM] = "https://t.me/Anna_Example/"

        val contacts = ready(repository().load())

        assertTrue(contacts.contacts.none { it.kind == MyContactKind.OTHER })
    }

    @Test
    fun everySocialNetworkIsuMirrorsInTheUntitledGroupIsShownOnce() = runTest(dispatcher) {
        isu.social[FakeIsuContacts.VK] = "https://vk.com/anna.example"
        isu.rows += FakeIsuContacts.Row(9100006, FakeIsuContacts.UNTITLED, "https://vk.com/anna.example")

        val contacts = ready(repository().load())

        assertTrue(contacts.contacts.none { it.kind == MyContactKind.OTHER })
        assertEquals("https://vk.com/anna.example", contacts.contacts.single { it.kind == MyContactKind.VK }.value)
    }

    @Test
    fun aPhoneIsShownInIsusMaskEvenAsIsuStoresIt() = runTest(dispatcher) {
        val phone = isu.rows.indexOfFirst { it.id == 9100004 }
        isu.rows[phone] = isu.rows[phone].copy(value = "+7(921)0000000")

        val contacts = ready(repository().load())

        assertEquals("+7(921)000-00-00", contacts.contacts.single { it.kind == MyContactKind.PHONE }.value)
    }

    @Test
    fun anUnreadablePageOfSocialNetworksLeavesTheListAndHidesThem() = runTest(dispatcher) {
        isu.socialPage = { "<html><body>Страница изменилась</body></html>" }

        val contacts = ready(repository().load())

        assertFalse(contacts.socialEditable)
        assertTrue(contacts.contacts.none { it.kind.social })
        assertEquals(MyContactKind.OTHER, contacts.contacts.last().kind, "the untitled row stays without page 7")
        assertEquals(listOf(MyContactKind.EMAIL, MyContactKind.PHONE, MyContactKind.SITE), contacts.addable)
    }

    @Test
    fun anUnreadableListIsUnreadableAndSendsNoChange() = runTest(dispatcher) {
        isu.contactsPage = { "<html><body>Страница изменилась</body></html>" }
        val repository = repository()

        assertEquals(MyContactsRead.Unreadable, success(repository.load()))
        assertEquals(MyContactsWrite.Unreadable, success(repository.add(MyContactKind.SITE, "example.org")))
        assertEquals(emptyList(), isu.changes)
    }

    @Test
    fun anEmptyListIsReady() = runTest(dispatcher) {
        isu.rows.clear()
        isu.social[FakeIsuContacts.TELEGRAM] = ""

        assertEquals(MyContacts(emptyList()), ready(repository().load()))
    }

    @Test
    fun theDemoNeverReachesIsu() = runTest(dispatcher) {
        val repository = repository(demo = true)

        val first = ready(repository.load())
        assertEquals(listOf(MyContactKind.EMAIL, MyContactKind.SITE, MyContactKind.TELEGRAM), first.contacts.map { it.kind })
        assertIs<MyContactsWrite.Saved>(success(repository.add(MyContactKind.PHONE, "+7(921)123-45-67")))
        assertIs<MyContactsWrite.Saved>(success(repository.replace("900001", "new@example.com")))
        assertIs<MyContactsWrite.Saved>(success(repository.delete("TELEGRAM")))

        val now = checkNotNull(repository.contacts.value).contacts
        assertEquals(listOf("+7(921)123-45-67", "new@example.com", "example.com/anna").sorted(), now.map { it.value }.sorted())
        assertEquals(0, isu.requests.size)

        repository.clearSessionData()
        assertNull(repository.contacts.value)
        assertEquals(first, ready(repository.load()), "sign-out brings the demo's own contacts back")
    }

    @Test
    fun anAddSendsAddContAndReadsTheListAgain() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        val saved = assertIs<MyContactsWrite.Saved>(success(repository.add(MyContactKind.EMAIL, "anna@пример.рф")))

        assertEquals(listOf("add email"), isu.changes)
        val sent = with(isu) { requests.single { "ADD_CONT" in it.bodyText() }.bodyText() }
        assertEquals("anna@пример.рф", FakeIsuContacts.arguments(sent).getValue("P26_CONT_EMAIL"))
        assertTrue(checkNotNull(saved.contacts).contacts.any { it.kind == MyContactKind.EMAIL && it.value == "anna@пример.рф" })
        assertEquals(saved.contacts, repository.contacts.value)
    }

    @Test
    fun aSiteIsSentAsTypedAndListedAsIsuStoresIt() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        val saved = assertIs<MyContactsWrite.Saved>(success(repository.add(MyContactKind.SITE, "https://example.org/anna")))

        val sent = with(isu) { requests.single { "ADD_CONT" in it.bodyText() }.bodyText() }
        assertEquals("https://example.org/anna", FakeIsuContacts.arguments(sent).getValue("P26_CONT_WEB"))
        assertTrue(checkNotNull(saved.contacts).contacts.any { it.kind == MyContactKind.SITE && it.value == "example.org/anna" })
    }

    @Test
    fun isusRefusalIsItsOwnTextAndNothingElseIsSent() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.addAnswer = "  Неверный <b>формат</b>\n телефона  "

        assertEquals(MyContactsWrite.Rejected("Неверный формат телефона"), success(repository.add(MyContactKind.PHONE, "+7(921)123-45-67")))
        assertEquals(listOf("add phone"), isu.changes)
    }

    @Test
    fun anAnswerOfAnotherShapeIsAnUnknownFailure() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.addAnswer = "{\"item\":[]}"

        assertIs<AppError.Unknown>(failure(repository.add(MyContactKind.SITE, "example.org")))
    }

    @Test
    fun aReplaceAddsTheNewValueFirstAndDeletesTheOldOneAfterIt() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        val saved = assertIs<MyContactsWrite.Saved>(success(repository.replace("9100003", "example.org/anna")))

        assertEquals(listOf("add web", "delete 9100003"), isu.changes)
        val sites = checkNotNull(saved.contacts).contacts.filter { it.kind == MyContactKind.SITE }
        assertEquals(listOf("example.org/anna"), sites.map { it.value })
    }

    @Test
    fun aRefusedReplaceDeletesNothing() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.addAnswer = "Такой контакт уже есть"

        assertEquals(MyContactsWrite.Rejected("Такой контакт уже есть"), success(repository.replace("9100001", "a.example@example.org")))
        assertEquals(listOf("add email"), isu.changes)
        assertEquals(5, isu.rows.size)
    }

    @Test
    fun aReplaceWhoseDeleteFailsKeepsBothAndSaysSo() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.deleteAnswer = """{"error":"ORA-20001: нельзя"}"""

        val kept = assertIs<MyContactsWrite.OldKept>(success(repository.replace("9100004", "+7(921)123-45-67")))

        assertEquals(listOf("add phone", "delete 9100004"), isu.changes)
        assertEquals(
            listOf("+7(921)000-00-00", "+7(921)123-45-67"),
            checkNotNull(kept.contacts).contacts.filter { it.kind == MyContactKind.PHONE }.map { it.value },
        )
    }

    @Test
    fun aDeleteSendsTheRowsIdAndChecksItIsGone() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        val saved = assertIs<MyContactsWrite.Saved>(success(repository.delete("9100002")))

        assertEquals(listOf("delete 9100002"), isu.changes)
        assertNull(checkNotNull(saved.contacts).find("9100002"))
    }

    @Test
    fun aDeleteIsuRefusesIsItsText() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.deleteAnswer = """{"error":"Контакт используется"}"""

        assertEquals(MyContactsWrite.Rejected("Контакт используется"), success(repository.delete("9100002")))
    }

    @Test
    fun aDeleteThatLeavesTheRowIsAnUnknownFailure() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        // ISU answers as if it deleted the row, but its list still shows it.
        isu.contactsPage = { rows -> IsuContactFixtures.contactsPage(rows.orEmpty() + "\n" + IsuContactFixtures.row(9100002, "a.example@example.org")) }

        assertIs<AppError.Unknown>(failure(repository.delete("9100002")))
        assertEquals(listOf("delete 9100002"), isu.changes)
    }

    @Test
    fun aSocialNetworkIsSavedInPlaceWithThePagesOwnForm() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        val saved = assertIs<MyContactsWrite.Saved>(success(repository.replace("TELEGRAM", "anna_new")))

        assertEquals(listOf("save"), isu.changes)
        val submit = with(isu) { requests.single { it.url.encodedPath.endsWith("wwv_flow.accept") }.bodyText() }
        assertTrue("name=\"p_request\"\r\n\r\nE_S_SAVE\r\n" in submit)
        assertTrue("name=\"p_t13\"\r\n\r\nanna_new\r\n" in submit)
        assertTrue("name=\"p_t07\"\r\n\r\n\r\n" in submit, "the other networks go as ISU served them")
        assertEquals("anna_new", checkNotNull(saved.contacts).find("TELEGRAM")?.value)

        assertIs<MyContactsWrite.Saved>(success(repository.add(MyContactKind.VK, "vk.com/anna")))
        assertEquals("vk.com/anna", isu.social[FakeIsuContacts.VK])
        assertEquals("anna_new", isu.social[FakeIsuContacts.TELEGRAM])
    }

    @Test
    fun aClearedSocialNetworkIsGone() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        val saved = assertIs<MyContactsWrite.Saved>(success(repository.delete("TELEGRAM")))

        assertEquals("", isu.social[FakeIsuContacts.TELEGRAM])
        assertNull(checkNotNull(saved.contacts).find("TELEGRAM"))
    }

    @Test
    fun aSocialSaveIsuShowsAnErrorForIsThatError() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.submitRefusal = "Значение слишком длинное"

        assertEquals(MyContactsWrite.Rejected("Значение слишком длинное"), success(repository.replace("TELEGRAM", "anna_new")))
    }

    @Test
    fun aSocialSaveTheReadDoesNotShowIsAnUnknownFailure() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.submitIgnored = true

        assertIs<AppError.Unknown>(failure(repository.replace("TELEGRAM", "anna_new")))
    }

    @Test
    fun aLostSessionIsSignedInAgainOnce() = runTest(dispatcher) {
        val repository = repository()
        repository.load()
        isu.losesSession = 1

        assertIs<MyContactsWrite.Saved>(success(repository.add(MyContactKind.SITE, "example.org")))
        assertEquals(2, isu.signIns)
        assertEquals(listOf("add web"), isu.changes, "the add went out once, after the new sign-in")

        isu.losesSession = 10
        assertEquals(MyContactsRead.SignInRequired, success(repository.load()))
    }

    @Test
    fun withoutAnItmoIdSessionTheUserIsNeeded() = runTest(dispatcher) {
        isu.cookie = null
        val repository = repository()

        assertEquals(MyContactsRead.SignInRequired, success(repository.load()))
        assertEquals(MyContactsWrite.SignInRequired, success(repository.add(MyContactKind.SITE, "example.org")))
        assertEquals(emptyList(), isu.changes)
    }

    @Test
    fun pagesOfAnotherAccountAreRefused() = runTest(dispatcher) {
        owner = 100002

        assertEquals(AppError.Forbidden, failure(repository().load()))
    }

    @Test
    fun noNetworkIsANetworkFailure() = runTest(dispatcher) {
        isu.offline = true

        assertEquals(AppError.Network, failure(repository().load()))
    }

    @Test
    fun aChangeOfAContactNotReadYetIsNotFound() = runTest(dispatcher) {
        val repository = repository()

        assertEquals(AppError.NotFound, failure(repository.delete("9100001")))
        assertEquals(AppError.NotFound, failure(repository.add(MyContactKind.OTHER, "x")))
        assertEquals(0, isu.requests.size)
    }

    @Test
    fun signOutForgetsTheListAndTheSession() = runTest(dispatcher) {
        val repository = repository()
        repository.load()

        repository.clearSessionData()

        assertNull(repository.contacts.value)
        repository.load()
        assertEquals(2, isu.signIns)
    }

    private fun repository(demo: Boolean = false) = MyContactsRepositoryImpl(
        isu.client,
        object : CurrentUserProvider {
            override suspend fun getCurrentUser() = CurrentUser(isu = owner, name = null, pictureUrl = null)
        },
        FakeDemoMode(demo),
        AppDispatchers(io = dispatcher, default = dispatcher, main = dispatcher),
    )

    private fun <T> success(result: AppResult<T>): T = assertIs<AppResult.Success<T>>(result).value

    private fun failure(result: AppResult<*>): AppError = assertIs<AppResult.Failure>(result).error

    private fun ready(result: AppResult<MyContactsRead>): MyContacts = assertIs<MyContactsRead.Ready>(success(result)).contacts
}
