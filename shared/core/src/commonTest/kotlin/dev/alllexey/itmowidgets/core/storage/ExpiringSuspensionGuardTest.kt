package dev.alllexey.itmowidgets.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class ExpiringSuspensionGuardTest {

    private val time = RecordingBackgroundTime()
    private val guard = ExpiringSuspensionGuard(time)

    @Test
    fun holdsTheGrantFromBeforeTheActionUntilAfterIt() = runTest {
        val result = guard.hold("lock a") {
            time.events += "action"
            7
        }

        assertEquals(7, result)
        assertEquals(listOf("begin lock a", "action", "end"), time.events)
    }

    @Test
    fun givesTheGrantBackWhenTheActionFails() = runTest {
        assertFailsWith<IllegalStateException> {
            guard.hold("lock a") { error("refused") }
        }

        assertEquals(listOf("begin lock a", "end"), time.events)
    }

    /** What iOS needs: the lock an action holds is released in its `finally` before the grant goes back. */
    @Test
    fun anExpiredGrantCancelsTheActionAndGoesBackOnlyAfterItUnwound() = runTest {
        val started = CompletableDeferred<Unit>()
        val call = async {
            runCatching {
                guard.hold("lock a") {
                    try {
                        started.complete(Unit)
                        awaitCancellation()
                    } finally {
                        // Unwinding may take a step of its own; the grant still waits for it.
                        withContext(NonCancellable) { yield() }
                        time.events += "released"
                    }
                }
            }
        }
        started.await()

        time.expire()

        assertIs<ProcessSuspendingException>(call.await().exceptionOrNull())
        assertEquals(listOf("begin lock a", "released", "end"), time.events)
    }

    @Test
    fun aCancelledCallerStaysCancelledAndTheGrantWaitsForTheAction() = runTest {
        val started = CompletableDeferred<Unit>()
        val caller = launch {
            guard.hold("lock a") {
                try {
                    started.complete(Unit)
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) { yield() }
                    time.events += "released"
                }
            }
        }
        started.await()

        caller.cancelAndJoin()

        assertTrue(caller.isCancelled)
        assertEquals(listOf("begin lock a", "released", "end"), time.events)
    }

    @Test
    fun anExpiryAfterTheActionChangesNothing() = runTest {
        assertEquals("done", guard.hold("lock a") { "done" })

        time.expire()

        assertEquals(listOf("begin lock a", "end"), time.events)
    }

    @Test
    fun withoutAGuardTheActionRunsAsItIs() = runTest {
        assertEquals(3, NoSuspensionGuard.hold("lock a") { 3 })
    }
}

/** Records the order of the grant and lets a test run the expiry by hand. */
class RecordingBackgroundTime : BackgroundTime {

    val events = mutableListOf<String>()
    private var onExpire: () -> Unit = {}

    /** Called by a test when the grant is given back, before `end` is recorded. */
    var beforeEnd: () -> Unit = {}

    override fun begin(reason: String, onExpire: () -> Unit): () -> Unit {
        events += "begin $reason"
        this.onExpire = onExpire
        return {
            beforeEnd()
            events += "end"
        }
    }

    fun expire() = onExpire()
}
