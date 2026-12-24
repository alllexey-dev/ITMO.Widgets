package dev.alllexey.itmowidgets.feature.recap.data.backend

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.recap.Recap
import dev.alllexey.itmowidgets.client.recap.RecapApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.feature.recap.data.page.BackendPart
import dev.alllexey.itmowidgets.feature.recap.data.page.BackendPartSource
import dev.alllexey.itmowidgets.feature.recap.data.page.PageFriend
import dev.alllexey.itmowidgets.feature.recap.data.page.PageTotals
import dev.alllexey.itmowidgets.feature.recap.data.page.PageWidgets
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * `GET /api/recap/2026`: whether the recap is shown to the student, and ITMO.Widgets' part of their year. The last
 * answer to "is it shown" is kept on the device, so the card does not jump in late on the next start; so is a year with
 * nothing in it ([hideEmpty]), which is not offered again. One instance per process.
 */
internal class BackendRecapSource internal constructor(
    private val api: RecapApi,
    private val gate: BackendGate,
    private val demo: DemoMode,
    private val file: AtomicTextFile,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
) : BackendPartSource, SessionDataCleaner {

    constructor(
        api: RecapApi,
        gate: BackendGate,
        demo: DemoMode,
        directories: AppDirectories,
        clock: Clock,
        dispatchers: AppDispatchers,
    ) : this(api, gate, demo, AtomicTextFile(directories.noBackup / "recap-shown"), clock, dispatchers)

    private val shown = MutableStateFlow<Boolean?>(null)
    private val asking = Mutex()
    private var last: Recap? = null
    private var askedAt: Instant? = null
    private var empty = false
    private var session = 0

    /** False without the opt-in and until Backend said yes once; asks Backend again when its answer is old. */
    fun observeShown(): Flow<Boolean> = channelFlow {
        combine(shown, gate.observeConnected()) { shown, connected -> shown == true && connected }
            .distinctUntilChanged()
            .let { answers -> launch { answers.collect(::send) } }
        // The opt-in may come later: then it is time to ask.
        gate.observeConnected().distinctUntilChanged().collect { connected ->
            if (connected) {
                remembered()
                ask(CARD_FRESH)
            }
        }
    }

    override suspend fun read(): BackendPart? = ask(YEAR_FRESH)?.toPart()

    /** The student has no year: neither lessons nor anything else to draw, so there is no recap for them. */
    suspend fun hideEmpty() {
        empty = true
        shown.value = false
        write(EMPTY)
    }

    /** The answer Backend gave less than [fresh] ago, or a new one; the old one when Backend does not answer. */
    private suspend fun ask(fresh: Duration): Recap? = asking.withLock {
        if (demo.isActive() || !gate.mayCallBackend()) return null
        askedAt?.let { if (clock.now() - it < fresh) return last }
        val started = session
        val recap = try {
            withContext(dispatchers.io) { api.recap2026() }
        } catch (_: BackendException.NotFound) {
            // The season is over: Backend has no recap any more.
            Recap(visible = false)
        } catch (_: BackendException) {
            // What was shown stays: a lost connection does not take the card away.
            return if (session == started) last else null
        }
        if (session != started) return null
        last = recap
        askedAt = clock.now()
        if (!empty) {
            shown.value = recap.visible
            write(if (recap.visible) SHOWN else null)
        }
        recap
    }

    private suspend fun remembered() {
        if (shown.value != null) return
        val kept = appResultOf({ AppError.Unknown() }) { withContext(dispatchers.io) { file.read() } }.valueOrNull()
        if (kept == EMPTY) empty = true
        shown.compareAndSet(null, kept == SHOWN)
    }

    private suspend fun write(text: String?) {
        appResultOf({ AppError.Unknown() }) { withContext(dispatchers.io) { file.write(text) } }
    }

    override suspend fun clearSessionData() {
        session++
        last = null
        askedAt = null
        empty = false
        shown.value = null
        withContext(dispatchers.io) { file.write(null) }
    }

    private companion object {
        const val SHOWN = "shown"
        const val EMPTY = "empty"

        /** The card asks at every look at Сегодня, the year only when it is collected. */
        val CARD_FRESH = 3.hours
        val YEAR_FRESH = 10.minutes
    }
}

/** Null while the recap is not shown: Backend counts nothing then. */
internal fun Recap.toPart(): BackendPart? {
    val me = me ?: return null
    return BackendPart(
        friends = me.friends.map {
            // Without the parts of the name the whole one stands in their place.
            val parts = it.givenName != null || it.familyName != null
            PageFriend(if (parts) it.givenName.orEmpty() else it.name, it.familyName.orEmpty(), it.commonLessons.toInt())
        },
        widgets = PageWidgets(
            rank = me.number,
            faculty = me.facultyStudents,
            auto = me.sport.filter { it.autoSign > 0 }.associate { it.sectionName to it.autoSign.toInt() },
            line = me.sport.filter { it.freeSign > 0 }.associate { it.sectionName to it.freeSign.toInt() },
        ),
        totals = totals?.let { PageTotals(it.students, it.sportSignUps) },
    )
}
