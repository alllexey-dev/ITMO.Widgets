package dev.alllexey.itmowidgets.core.storage

import kotlinx.atomicfu.atomic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.IOException

/**
 * Keeps the process running while work that must not be frozen half way runs: iOS suspends an app in the background
 * within seconds, and a process suspended with a lock on a shared-container file is killed (0xdead10cc).
 */
interface SuspensionGuard {

    /**
     * Runs [action] with the system asked not to suspend the process, and returns its result. When the system will
     * suspend it anyway, [action] is cancelled, every `finally` of it has run by the time this returns, and the call
     * fails with [ProcessSuspendingException].
     */
    suspend fun <T> hold(reason: String, action: suspend () -> T): T
}

/** For a platform that never suspends a process with its work under way, and for tests: runs the action as it is. */
object NoSuspensionGuard : SuspensionGuard {
    override suspend fun <T> hold(reason: String, action: suspend () -> T): T = action()
}

/** The guarded work was ended because the system is about to suspend the process; nothing of it is left running. */
class ProcessSuspendingException(reason: String) : IOException("The app is going to the background: $reason was stopped")

/** The system's grant of time in the background: iOS's background task. */
interface BackgroundTime {

    /**
     * Asks for time under [reason]. [onExpire] runs once, on any thread, when the time is running out; the returned
     * function gives the grant back and must be called exactly when the work is over, also after [onExpire].
     */
    fun begin(reason: String, onExpire: () -> Unit): () -> Unit
}

/**
 * A [SuspensionGuard] over [BackgroundTime]: the grant is held from before the action starts until after it has
 * finished, so whatever the action holds (a file lock) is released while the process may still run. When the grant
 * runs out, the action is cancelled and the grant is given back only once the action has unwound.
 */
class ExpiringSuspensionGuard(private val time: BackgroundTime) : SuspensionGuard {

    override suspend fun <T> hold(reason: String, action: suspend () -> T): T = coroutineScope {
        val expired = atomic(false)
        val work = async(start = CoroutineStart.LAZY) { action() }
        val end = time.begin(reason) {
            expired.value = true
            work.cancel()
        }
        try {
            work.await()
        } catch (cancelled: CancellationException) {
            // A cancelled caller stays cancelled; only the expired grant becomes the failure of the call.
            currentCoroutineContext().ensureActive()
            if (expired.value) throw ProcessSuspendingException(reason)
            throw cancelled
        } finally {
            // Whatever ended the wait, the grant goes back only after the action has unwound: its `finally` blocks
            // have released what it held while the process may still run.
            withContext(NonCancellable) { work.cancelAndJoin() }
            end()
        }
    }
}
