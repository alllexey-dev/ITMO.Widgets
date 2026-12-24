package dev.alllexey.itmowidgets.feature.recap.data.backend

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.recap.Recap
import dev.alllexey.itmowidgets.client.recap.RecapApi
import dev.alllexey.itmowidgets.client.recap.RecapFriend
import dev.alllexey.itmowidgets.client.recap.RecapMe
import dev.alllexey.itmowidgets.client.recap.RecapSection
import dev.alllexey.itmowidgets.client.recap.RecapTotals
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.testkit.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

@OptIn(ExperimentalCoroutinesApi::class)
class BackendRecapSourceTest {

    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(optedIn = true, demo = demo)
    private val clock = FakeClock(Instant.parse("2026-12-24T09:00:00Z"))
    private val files = FakeFileSystem()
    private var answer: suspend () -> Recap = { WHOLE }
    private var asked = 0

    @Test
    fun aRecapThatIsShownStaysShownOnTheNextStartWithoutAConnection() = runTest {
        assertEquals(listOf(false, true), shownBy(source()))

        answer = { throw BackendException.Transport(Exception("offline")) }
        assertEquals(true, shownBy(source()).last())
    }

    @Test
    fun aSwitchTurnedOffOrARouteThatIsGoneHidesIt() = runTest {
        shownBy(source())
        answer = { Recap(visible = false) }
        assertEquals(false, shownBy(source()).last())

        answer = { WHOLE }
        shownBy(source())
        answer = { throw BackendException.NotFound(null) }
        assertEquals(false, shownBy(source()).last())
        // And it is not remembered as shown.
        answer = { throw BackendException.Transport(Exception("offline")) }
        assertEquals(listOf(false), shownBy(source()))
    }

    @Test
    fun backendIsAskedAgainOnlyWhenItsAnswerIsOld() = runTest {
        val source = source()
        shownBy(source)
        clock.advanceBy(2.hours)
        shownBy(source)
        assertEquals(1, asked)
        clock.advanceBy(1.hours)
        shownBy(source)
        assertEquals(2, asked)

        // The year collected for the card is the answer the card has just got.
        assertNotNull(source.read())
        assertEquals(2, asked)
        clock.advanceBy(10.minutes)
        source.read()
        assertEquals(3, asked)
        // Without a connection the last answer is better than a gap.
        clock.advanceBy(10.minutes)
        answer = { throw BackendException.Transport(Exception("offline")) }
        assertNotNull(source.read())
    }

    @Test
    fun aYearWithNothingInItIsNotOfferedAgain() = runTest {
        val source = source()
        shownBy(source)
        source.hideEmpty()
        assertEquals(listOf(false), shownBy(source))
        assertEquals(listOf(false), shownBy(source()))

        // Another account has its own year.
        source.clearSessionData()
        assertEquals(true, shownBy(source).last())
    }

    @Test
    fun withoutTheOptInNothingIsAskedOrShown() = runTest {
        gate.optedIn.value = false
        val source = source()
        assertEquals(listOf(false), shownBy(source))
        assertNull(source.read())
        assertEquals(0, asked)

        gate.optedIn.value = true
        assertEquals(true, shownBy(source).last())
        gate.optedIn.value = false
        assertEquals(false, shownBy(source).last())
    }

    @Test
    fun theDemoSendsNothing() = runTest {
        demo.active.value = true
        val source = source()
        shownBy(source)
        assertNull(source.read())
        assertEquals(0, asked)
    }

    @Test
    fun signOutForgetsTheAnswerAndTheOneOnItsWay() = runTest {
        val source = source()
        shownBy(source)
        clock.advanceBy(1.hours)
        val gateway = CompletableDeferred<Unit>()
        answer = { gateway.await(); WHOLE }
        val reading = async { source.read() }
        runCurrent()
        source.clearSessionData()
        gateway.complete(Unit)

        assertNull(reading.await())
        answer = { throw BackendException.Transport(Exception("offline")) }
        assertEquals(listOf(false), shownBy(source))
        assertEquals(false, files.exists(FILE))
    }

    @Test
    fun theAnswerBecomesThePagesPart() = runTest {
        val part = assertNotNull(source().read())

        assertEquals(listOf(Triple("Анна", "Условная", 9), Triple("Лев Абзацев", "", 2)), part.friends.map { Triple(it.first, it.last, it.n) })
        assertEquals(42L to 12L, part.widgets?.let { it.rank to it.faculty })
        assertEquals(mapOf("Йога" to 3), part.widgets?.auto)
        assertEquals(mapOf("Йога" to 1, "Плавание" to 5), part.widgets?.line)
        assertEquals(700L to 80L, part.totals?.let { it.students to it.sportSignUps })

        answer = { Recap(visible = false) }
        assertNull(source().read())
    }

    /** What an observer sees until nothing more happens. */
    private fun TestScope.shownBy(source: BackendRecapSource): List<Boolean> {
        val seen = mutableListOf<Boolean>()
        val watching = launch { source.observeShown().collect { seen += it } }
        runCurrent()
        watching.cancel()
        runCurrent()
        return seen
    }

    /** A new source over the same files: a restart of the app. */
    private fun TestScope.source(): BackendRecapSource {
        val io = StandardTestDispatcher(testScheduler)
        val api = object : RecapApi {
            override suspend fun recap2026(): Recap {
                asked++
                return answer()
            }
        }
        return BackendRecapSource(api, gate, demo, AtomicTextFile(FILE, files), clock, AppDispatchers(io, io, io))
    }

    private companion object {
        val FILE = "/no-backup/recap-shown".toPath()
        val WHOLE = Recap(
            visible = true,
            me = RecapMe(
                number = 42,
                facultyStudents = 12,
                sport = listOf(RecapSection("Йога", 3, 1), RecapSection("Плавание", 0, 5)),
                friends = listOf(
                    RecapFriend("Условная Анна Игоревна", "Условная", "Анна", 9),
                    RecapFriend("Лев Абзацев", null, null, 2),
                ),
            ),
            totals = RecapTotals(700, 80),
        )
    }
}
