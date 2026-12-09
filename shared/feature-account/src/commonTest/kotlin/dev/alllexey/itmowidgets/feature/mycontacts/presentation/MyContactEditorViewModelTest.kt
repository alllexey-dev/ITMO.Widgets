package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactProblem
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.FakeMyContactsRepository.Companion.LIST
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class MyContactEditorViewModelTest {

    private val main = TestMainDispatcher()
    private val repository = FakeMyContactsRepository(LIST)
    private val events = mutableListOf<MyContactEditorEvent>()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun aNewContactOffersTheCommonKindsThenTheRestAfterMore() = runTest(main.dispatcher) {
        val viewModel = editor(null)
        val state = viewModel.uiState.value

        // Telegram is set already: a social network is one field and is changed from its own line.
        assertEquals(listOf(MyContactKind.EMAIL, MyContactKind.PHONE, MyContactKind.SITE, MyContactKind.VK), state.shownKinds)
        assertTrue(state.hasMoreKinds)
        assertEquals(null, state.fieldLabel)
        assertFalse(state.canSave)

        viewModel.showMoreKinds()
        assertEquals(LIST.addable, viewModel.uiState.value.shownKinds)
        assertFalse(viewModel.uiState.value.hasMoreKinds)

        viewModel.selectKind(MyContactKind.TELEGRAM)
        assertEquals(null, viewModel.uiState.value.kind, "a kind that is not offered is not taken")
    }

    @Test
    fun aValueIsCheckedAsIsuChecksItBeforeAnythingIsSent() = runTest(main.dispatcher) {
        val viewModel = editor(null)
        viewModel.selectKind(MyContactKind.PHONE)
        assertEquals(MyContactKeyboard.PHONE, viewModel.uiState.value.keyboard)

        viewModel.onTextChanged("8 921 12")
        viewModel.save()
        assertEquals(MyContactProblem.PHONE, viewModel.uiState.value.problem)
        assertEquals(emptyList(), repository.calls)

        viewModel.onTextChanged("8 921 123 45 67")
        assertEquals(null, viewModel.uiState.value.problem, "typing clears the problem")
        viewModel.save()
        runCurrent()
        assertTrue(viewModel.uiState.value.saving)
        assertEquals(listOf("add PHONE +7(921)123-45-67"), repository.calls)

        repository.write(AppResult.Success(MyContactsWrite.Saved(LIST)))
        advanceUntilIdle()
        assertEquals(listOf<MyContactEditorEvent>(MyContactEditorEvent.Closed), events)
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun isusRefusalStaysUnderTheFieldUntilTheValueChanges() = runTest(main.dispatcher) {
        val viewModel = editor(null)
        viewModel.selectKind(MyContactKind.EMAIL)
        viewModel.onTextChanged("anna@example.org")
        viewModel.save()
        runCurrent()

        repository.write(AppResult.Success(MyContactsWrite.Rejected("Такой e-mail уже есть")))
        advanceUntilIdle()
        assertEquals("Такой e-mail уже есть", viewModel.uiState.value.refusal)
        assertEquals(emptyList(), events)

        viewModel.onTextChanged("anna@example.net")
        assertEquals(null, viewModel.uiState.value.refusal)
    }

    @Test
    fun aContactOfTheListIsEditedUnderItsOwnKind() = runTest(main.dispatcher) {
        val viewModel = editor("9100001")
        val state = viewModel.uiState.value

        assertEquals(MyContactKind.EMAIL, state.kind)
        assertEquals("anna@example.com", state.text)
        assertTrue(state.editing && state.canDelete)
        assertFalse(state.canSave, "nothing changed yet")

        viewModel.onTextChanged("anna@example.org")
        viewModel.save()
        runCurrent()
        assertEquals(listOf("replace 9100001 anna@example.org"), repository.calls)
    }

    @Test
    fun aReplaceWhoseOldValueStayedSaysSoAndWaits() = runTest(main.dispatcher) {
        val viewModel = editor("9100001")
        viewModel.onTextChanged("anna@example.org")
        viewModel.save()
        runCurrent()

        repository.write(AppResult.Success(MyContactsWrite.OldKept(LIST)))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.oldKept)
        assertFalse(viewModel.uiState.value.editable)
        assertFalse(viewModel.uiState.value.canDelete)
        assertEquals(emptyList(), events)
    }

    @Test
    fun aDeleteIsAskedFirst() = runTest(main.dispatcher) {
        val viewModel = editor("9100001")

        viewModel.askDelete()
        assertTrue(viewModel.uiState.value.confirmingDelete)
        viewModel.dismissDelete()
        assertEquals(emptyList(), repository.calls)

        viewModel.askDelete()
        viewModel.confirmDelete()
        runCurrent()
        assertTrue(viewModel.uiState.value.deleting)
        assertEquals(listOf("delete 9100001"), repository.calls)

        repository.write(AppResult.Success(MyContactsWrite.Saved(MyContacts(emptyList()))))
        advanceUntilIdle()
        assertEquals(listOf<MyContactEditorEvent>(MyContactEditorEvent.Closed), events)
    }

    @Test
    fun aSocialNetworkLeftEmptyIsADeleteAndAsksTheSame() = runTest(main.dispatcher) {
        val viewModel = editor("TELEGRAM")

        viewModel.onTextChanged("  ")
        viewModel.save()

        assertTrue(viewModel.uiState.value.confirmingDelete)
        assertEquals(emptyList(), repository.calls)
    }

    @Test
    fun aRowOfAnUnknownTypeCanOnlyBeDeleted() = runTest(main.dispatcher) {
        val state = editor("9100005").uiState.value

        assertFalse(state.editable)
        assertTrue(state.canDelete)
    }

    @Test
    fun anUnchangedValueClosesWithoutARequest() = runTest(main.dispatcher) {
        val viewModel = editor("9100001")
        viewModel.onTextChanged(" anna@example.com ")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(emptyList(), repository.calls)
    }

    @Test
    fun failuresBeforeIsuAnsweredAreEventsAndTheFormStays() = runTest(main.dispatcher) {
        val viewModel = editor("9100001")
        viewModel.onTextChanged("anna@example.org")

        viewModel.save()
        runCurrent()
        repository.write(AppResult.Failure(AppError.Network))
        advanceUntilIdle()
        viewModel.save()
        runCurrent()
        repository.write(AppResult.Success(MyContactsWrite.SignInRequired))
        advanceUntilIdle()

        assertEquals(
            listOf<MyContactEditorEvent>(MyContactEditorEvent.Failed(AppError.Network), MyContactEditorEvent.Failed(AppError.Unauthorized)),
            events,
        )
        assertEquals("anna@example.org", viewModel.uiState.value.text)
    }

    @Test
    fun anUnreadablePageSendsTheUserToIsu() = runTest(main.dispatcher) {
        val viewModel = editor("9100001")
        viewModel.onTextChanged("anna@example.org")
        viewModel.save()
        runCurrent()

        repository.write(AppResult.Success(MyContactsWrite.Unreadable))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.unreadable)
        assertFalse(viewModel.uiState.value.editable)
    }

    @Test
    fun aContactThatIsGoneOrNothingToAddClosesTheSheet() = runTest(main.dispatcher) {
        editor("9100999")
        advanceUntilIdle()
        assertEquals(listOf<MyContactEditorEvent>(MyContactEditorEvent.Closed), events)
    }

    @Test
    fun theStateNamesNoValue() {
        val state = MyContactEditorUiState(editedId = "1", kind = MyContactKind.EMAIL, original = "anna@example.com", text = "anna@example.org")

        assertFalse("anna" in state.toString())
        assertFalse("anna" in MyContactRow("1", MyContactKind.EMAIL, "anna@example.com").toString())
    }

    private fun TestScope.editor(id: String?): MyContactEditorViewModel {
        val viewModel = MyContactEditorViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.toList(events) }
        viewModel.start(id)
        runCurrent()
        return viewModel
    }
}
