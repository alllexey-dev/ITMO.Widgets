package dev.alllexey.itmowidgets.feature.recap.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.feature.recap.FakeRecapRepository
import dev.alllexey.itmowidgets.feature.recap.RecapHarness
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class RecapViewModelTest {

    private val main = TestMainDispatcher()
    private val harness = RecapHarness(main.dispatcher)
    private val events = mutableListOf<RecapEvent>()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun thePageGetsItsYearWhenItAsksAndIsShownWhenItIsDrawn() = runTest(main.dispatcher) {
        val viewModel = open()
        assertEquals(RecapUiState(RecapPhase.OPENING, RecapLoad(1, FakeRecapRepository.URL)), viewModel.uiState.value)

        viewModel.onBars(top = 48, bottom = 24)
        viewModel.hear("""{"type":"ready"}""")
        assertEquals(sent("""{"type":"start","year":${FakeRecapRepository.YEAR},"top":48,"bottom":24,"language":"ru"}"""), events)
        assertEquals(RecapPhase.OPENING, viewModel.uiState.value.phase)

        viewModel.hear("""{"type":"drawn"}""")
        assertEquals(RecapPhase.SHOWN, viewModel.uiState.value.phase)
        advanceTimeBy(1.minutes)
        assertEquals(RecapPhase.SHOWN, viewModel.uiState.value.phase)
    }

    @Test
    fun thePageSpeaksTheLanguageOfTheApp() = runTest(main.dispatcher) {
        val viewModel = open()
        try {
            for ((app, page) in listOf("en" to "en", "ru-Cyrs" to "ru")) {
                AppLanguage.select(app)
                events.clear()
                viewModel.hear("""{"type":"ready"}""")
                assertEquals(
                    sent("""{"type":"start","year":${FakeRecapRepository.YEAR},"top":0,"bottom":0,"language":"$page"}"""),
                    events,
                )
            }
        } finally {
            AppLanguage.select("ru")
        }
    }

    @Test
    fun aSlowPageShowsTheIndicatorThenOffersToStartAgainAndStillComes() = runTest(main.dispatcher) {
        val viewModel = open()

        advanceTimeBy(1.seconds)
        assertEquals(RecapPhase.LOADING, viewModel.uiState.value.phase)
        advanceTimeBy(20.seconds)
        assertEquals(RecapPhase.SLOW, viewModel.uiState.value.phase)

        viewModel.hear("""{"type":"drawn"}""")
        assertEquals(RecapPhase.SHOWN, viewModel.uiState.value.phase)
    }

    @Test
    fun aFailureTakesTheWebViewAwayAndRetryMakesANewOne() = runTest(main.dispatcher) {
        val viewModel = open()

        for ((reason, phase) in listOf(
            "offline" to RecapPhase.OFFLINE,
            "broken" to RecapPhase.FAILED,
            "old" to RecapPhase.OUTDATED,
        )) {
            viewModel.hear("""{"type":"failed","reason":"$reason"}""")
            assertEquals(RecapUiState(phase, load = null), viewModel.uiState.value)
            viewModel.retry()
            runCurrent()
            assertEquals(RecapPhase.OPENING, viewModel.uiState.value.phase)
        }
        assertEquals(4, viewModel.uiState.value.load?.attempt)

        viewModel.onLoadFailed(RecapLoadError.OFFLINE)
        assertEquals(RecapUiState(RecapPhase.OFFLINE), viewModel.uiState.value)
        viewModel.hear("""{"type":"drawn"}""")
        assertEquals(RecapUiState(RecapPhase.OFFLINE), viewModel.uiState.value)
    }

    /** An old engine stops the page in the middle: it says why, then that it did not work out. */
    @Test
    fun theFirstReasonOfAFailedPageStays() = runTest(main.dispatcher) {
        val viewModel = open()

        viewModel.hear("""{"type":"failed","reason":"old"}""")
        viewModel.hear("""{"type":"failed","reason":"broken"}""")

        assertEquals(RecapUiState(RecapPhase.OUTDATED), viewModel.uiState.value)
    }

    @Test
    fun aYearThatCannotBeCollectedSaysWhyAndIsAskedAgainOnRetry() = runTest(main.dispatcher) {
        harness.repository.answer = AppResult.Failure(AppError.Network)
        val viewModel = open()
        assertEquals(RecapUiState(RecapPhase.OFFLINE), viewModel.uiState.value)

        harness.repository.answer = AppResult.Failure(AppError.Unknown())
        viewModel.retry()
        runCurrent()
        assertEquals(RecapUiState(RecapPhase.FAILED), viewModel.uiState.value)

        harness.repository.answer = FakeRecapRepository().answer
        viewModel.retry()
        runCurrent()
        assertEquals(FakeRecapRepository.URL, viewModel.uiState.value.load?.url)
    }

    @Test
    fun aKilledPageStartsAgainWhereTheStudentWasButNotForever() = runTest(main.dispatcher) {
        val viewModel = open()
        viewModel.hear("""{"type":"drawn"}""")
        viewModel.onAddress("${FakeRecapRepository.URL}#sport")

        repeat(3) { killed ->
            viewModel.onPageGone()
            assertNull(viewModel.uiState.value.load)
            runCurrent()
            assertEquals(RecapLoad(killed + 2, "${FakeRecapRepository.URL}#sport"), viewModel.uiState.value.load)
        }
        viewModel.onPageGone()
        runCurrent()
        assertEquals(RecapUiState(RecapPhase.FAILED), viewModel.uiState.value)
    }

    @Test
    fun aPageThatStartedItselfAnewIsCoveredAndGetsTheYearAgain() = runTest(main.dispatcher) {
        val viewModel = open()
        viewModel.hear("""{"type":"ready"}""")
        viewModel.hear("""{"type":"drawn"}""")

        viewModel.hear("""{"type":"ready"}""")

        assertEquals(RecapPhase.OPENING, viewModel.uiState.value.phase)
        assertEquals(1, viewModel.uiState.value.load?.attempt)
        assertEquals(2, events.size)
    }

    @Test
    fun aFileComesInPiecesAndGoesToTheShareSheetWhole() = runTest(main.dispatcher) {
        val viewModel = open()
        val video = ByteArray(1000) { it.toByte() }

        viewModel.hear("""{"type":"file","name":"itmo-2026.mp4","mime":"video/mp4","size":1000}""")
        for (piece in listOf(video.copyOfRange(0, 600), video.copyOfRange(600, 1000))) {
            viewModel.hear("""{"type":"piece","data":"${Base64.encode(piece)}"}""")
        }
        assertEquals(sent(NEXT, NEXT, NEXT), events)
        viewModel.hear("""{"type":"share"}""")

        val path = harness.directory / "itmo-2026.mp4"
        assertEquals(RecapEvent.Share(path.toString(), "video/mp4"), events.last())
        assertEquals(video.toList(), harness.fileSystem.read(path) { readByteArray() }.toList())

        viewModel.onShareClosed(done = true)
        runCurrent()
        assertEquals(sent("""{"type":"shared","done":true}""").single(), events.last())
        assertNull(harness.fileName())
    }

    @Test
    fun aSharedFileOfUnknownFateStaysForAWhile() = runTest(main.dispatcher) {
        val viewModel = open()
        viewModel.hear("""{"type":"file","name":"itmo-2026.png","mime":"image/png","size":3}""")
        viewModel.hear("""{"type":"piece","data":"${Base64.encode(byteArrayOf(1, 2, 3))}"}""")
        viewModel.hear("""{"type":"share"}""")

        viewModel.onShareOpened()
        advanceTimeBy(9.minutes)
        assertEquals(sent("""{"type":"shared","done":false}""").single(), events.last())
        assertEquals("itmo-2026.png", harness.fileName())

        advanceTimeBy(2.minutes)
        assertNull(harness.fileName())
    }

    @Test
    fun aFileThatIsNotWhatWasPromisedIsRefused() = runTest(main.dispatcher) {
        val viewModel = open()
        for (message in listOf(
            """{"type":"file","name":"../itmo.png","mime":"image/png","size":3}""",
            """{"type":"file","name":"itmo.png","mime":"image/png","size":0}""",
            """{"type":"piece","data":"AAAA"}""",
            """{"type":"share"}""",
        )) {
            viewModel.hear(message)
            assertEquals(sent(REFUSED).single(), events.last(), message)
        }

        viewModel.hear("""{"type":"file","name":"itmo.png","mime":"image/png","size":3}""")
        viewModel.hear("""{"type":"share"}""")
        assertEquals(sent(REFUSED).single(), events.last())
        viewModel.hear("""{"type":"piece","data":"AAAAAAAA"}""")
        assertEquals(sent(REFUSED).single(), events.last())
    }

    @Test
    fun anythingElseIsNoMessage() {
        for (text in listOf("", "ready", "[]", "{}", """{"type":"other"}""", """{"type":"file"}""", """{"type":["ready"]}""")) {
            assertNull(RecapMessages.parse(text), text)
        }
    }

    private fun TestScope.open(): RecapViewModel {
        val viewModel = RecapViewModel(harness.repository, harness.files(this), harness.dispatchers)
        backgroundScope.launch { viewModel.events.collect { events += it } }
        runCurrent()
        return viewModel
    }

    private fun RecapViewModel.hear(text: String) {
        onMessage(text)
        main.dispatcher.scheduler.runCurrent()
    }

    private fun sent(vararg texts: String): List<RecapEvent> = texts.map(RecapEvent::Send)

    private companion object {
        const val NEXT = RecapMessages.NEXT
        const val REFUSED = RecapMessages.REFUSED
    }
}
