package dev.alllexey.itmowidgets.client.slots

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Fixed HTTPS entry points. Neither a probe's node name nor a redirect can supply an origin. */
internal enum class BackendSlot(val origin: String) {
    MAIN("https://widgets.alllexey.dev"),
    N1("https://n1.widgets.alllexey.dev"),
    N2("https://n2.widgets.alllexey.dev"),
    N3("https://n3.widgets.alllexey.dev"),
    N4("https://n4.widgets.alllexey.dev"),
    N5("https://n5.widgets.alllexey.dev"),
}

internal data class SlotSelection(
    val current: BackendSlot = BackendSlot.MAIN,
    private val failures: Int = 0,
    private val challenger: BackendSlot? = null,
    private val wins: Int = 0,
) {
    /** One complete round, in slot order, with failures omitted. Never change to an untested entry. */
    fun after(active: Map<BackendSlot, Duration>): SlotSelection {
        val fastest = active.minByOrNull { it.value }
        val latency = active[current]
        if (latency == null || fastest == null) {
            val missed = (failures + 1).coerceAtMost(FAILURES_TO_SWITCH)
            return if (missed == FAILURES_TO_SWITCH && fastest != null) {
                SlotSelection(fastest.key)
            } else {
                SlotSelection(current, failures = missed)
            }
        }

        // Demand both an absolute and a relative gain. Any recovery, near tie or new winner
        // breaks the previous streak; a brief latency spike should not move the client.
        val gain = latency - fastest.value
        if (gain < 50.milliseconds || gain < latency / 4) return SlotSelection(current)
        val streak = if (fastest.key == challenger) wins + 1 else 1
        return if (streak == WINS_TO_SWITCH) {
            SlotSelection(fastest.key)
        } else {
            SlotSelection(current, challenger = fastest.key, wins = streak)
        }
    }

    private companion object {
        const val FAILURES_TO_SWITCH = 2
        const val WINS_TO_SWITCH = 3
    }
}
