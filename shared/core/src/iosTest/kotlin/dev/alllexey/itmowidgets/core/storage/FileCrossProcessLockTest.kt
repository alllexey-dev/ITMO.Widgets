package dev.alllexey.itmowidgets.core.storage

import dev.alllexey.itmowidgets.core.testing.CrossProcessLockContract
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import okio.FileSystem
import platform.posix.EWOULDBLOCK
import platform.posix.LOCK_EX
import platform.posix.LOCK_NB
import platform.posix.LOCK_UN
import platform.posix.O_RDWR
import platform.posix.close
import platform.posix.errno
import platform.posix.flock
import platform.posix.open

class FileCrossProcessLockTest {

    private val temporary = TemporaryDirectory()
    private val locks = temporary.root / "group" / "locks"

    @AfterTest
    fun deleteTemporary() = temporary.delete()

    /** Every opener is a lock of its own over the same directory, as the app and the notification service are. */
    @Test
    fun keepsTheCrossProcessLockContract() = CrossProcessLockContract.checkAll {
        val space = temporary.root / "space-${spaces++}"
        val opener: () -> CrossProcessLock = { FileCrossProcessLock(space) }
        opener
    }

    @Test
    fun holdsAFileLockThatAnotherDescriptorCannotTake() = runTest {
        FileCrossProcessLock(locks).withLock("myitmo-refresh") {
            val file = locks / "myitmo-refresh.lock"
            assertTrue(FileSystem.SYSTEM.exists(file))
            assertEquals(EWOULDBLOCK, tryLockFromAnotherDescriptor(file.toString()))
        }
        assertEquals(0, tryLockFromAnotherDescriptor((locks / "myitmo-refresh.lock").toString()))
    }

    /** The file is locked only while the background time is held: taken after it began, free before it is given back. */
    @Test
    fun takesTheFileOnlyInsideTheBackgroundTime() = runTest {
        val time = RecordingBackgroundTime()
        val file = (locks / "myitmo-refresh.lock").toString()
        var lockAtEnd = -1
        time.beforeEnd = { lockAtEnd = tryLockFromAnotherDescriptor(file) }

        FileCrossProcessLock(locks, suspension = ExpiringSuspensionGuard(time)).withLock("myitmo-refresh") {
            assertEquals(listOf("begin lock myitmo-refresh"), time.events)
            assertEquals(EWOULDBLOCK, tryLockFromAnotherDescriptor(file))
        }

        assertEquals(0, lockAtEnd)
        assertEquals(listOf("begin lock myitmo-refresh", "end"), time.events)
    }

    /**
     * The 0xdead10cc case: the app is about to be suspended while a holder still waits (for the network). The holder
     * is cancelled, and by the time the background time is given back no descriptor holds the file.
     */
    @Test
    fun releasesTheFileBeforeAnExpiredBackgroundTimeIsGivenBack() = runTest {
        val time = RecordingBackgroundTime()
        val file = (locks / "myitmo-refresh.lock").toString()
        var lockAtEnd = -1
        time.beforeEnd = { lockAtEnd = tryLockFromAnotherDescriptor(file) }
        val lock = FileCrossProcessLock(locks, suspension = ExpiringSuspensionGuard(time))
        val holding = CompletableDeferred<Unit>()
        val call = async {
            runCatching {
                lock.withLock("myitmo-refresh") {
                    holding.complete(Unit)
                    awaitCancellation()
                }
            }
        }
        holding.await()
        assertEquals(EWOULDBLOCK, tryLockFromAnotherDescriptor(file))

        time.expire()

        assertIs<ProcessSuspendingException>(call.await().exceptionOrNull())
        assertEquals(0, lockAtEnd)
        // The next holder gets the lock at once: nothing of the stopped one is left.
        assertEquals(1, lock.withLock("myitmo-refresh") { 1 })
    }

    @Test
    fun admitsOneHolderAtATimeUnderContention() = runTest {
        val first = FileCrossProcessLock(locks)
        val second = FileCrossProcessLock(locks)
        var inside = 0
        var mostInside = 0
        var entries = 0

        withContext(Dispatchers.Default) {
            (0 until HOLDERS).map { index ->
                async {
                    (if (index % 2 == 0) first else second).withLock("contended") {
                        inside++
                        mostInside = maxOf(mostInside, inside)
                        yield()
                        entries++
                        inside--
                    }
                }
            }.awaitAll()
        }

        assertEquals(1, mostInside)
        assertEquals(HOLDERS, entries)
    }

    @Test
    fun refusesANameThatIsNotAFileName() = runTest {
        listOf("", "a/b", "a b").forEach { name ->
            assertFailsWith<IllegalArgumentException>(name) { FileCrossProcessLock(locks).withLock(name) {} }
        }
    }

    /** 0 when the lock was free (and is released again), else the errno of the refusal. */
    @OptIn(ExperimentalForeignApi::class)
    private fun tryLockFromAnotherDescriptor(path: String): Int {
        val descriptor = open(path, O_RDWR)
        check(descriptor >= 0) { "cannot open $path" }
        try {
            if (flock(descriptor, LOCK_EX or LOCK_NB) != 0) return errno
            flock(descriptor, LOCK_UN)
            return 0
        } finally {
            close(descriptor)
        }
    }

    private companion object {
        const val HOLDERS = 40
        var spaces = 0
    }
}
