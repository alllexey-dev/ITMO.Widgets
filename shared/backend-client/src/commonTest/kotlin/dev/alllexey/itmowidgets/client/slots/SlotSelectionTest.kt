package dev.alllexey.itmowidgets.client.slots

import dev.alllexey.itmowidgets.client.slots.BackendSlot.MAIN
import dev.alllexey.itmowidgets.client.slots.BackendSlot.N1
import dev.alllexey.itmowidgets.client.slots.BackendSlot.N2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

class SlotSelectionTest {
    private var selection = SlotSelection()

    private fun round(expected: BackendSlot, vararg times: Pair<BackendSlot, Int>) {
        selection = selection.after(times.associate { (slot, ms) -> slot to ms.milliseconds })
        assertEquals(expected, selection.current)
    }

    @Test
    fun keepsTheCurrentEntryThroughTransientErrorsAndRestartsCountingAfterRecovery() {
        round(MAIN, N1 to 12)
        round(MAIN, MAIN to 24)
        round(MAIN, N1 to 34)
        round(N2, N1 to 40, N2 to 20)
        round(N2, MAIN to 10)
        round(MAIN, MAIN to 11)
    }

    @Test
    fun aTotalOutageNeverSelectsABrokenEntryAndTheFirstWorkingOneWinsOnRecovery() {
        repeat(5) { round(MAIN) }
        round(N1, N1 to 30)
        repeat(5) { round(N1) }
        round(MAIN, MAIN to 30, N2 to 40)
    }

    @Test
    fun tiesAndSmallGainsDoNotMoveTheClient() {
        repeat(4) { round(MAIN, MAIN to 500, N1 to 400) } // 100 ms but only 20 percent
        repeat(4) { round(MAIN, MAIN to 60, N1 to 20) } // over 25 percent but just 40 ms
        repeat(2) { round(if (it == 0) MAIN else N1, N1 to 20) }
        repeat(4) { round(N1, MAIN to 20, N1 to 20) }
    }

    @Test
    fun theSameEntryMustWinClearlyThreeTimesInSuccession() {
        repeat(2) { round(MAIN, MAIN to 200, N1 to 150) }
        round(MAIN, MAIN to 200, N1 to 150, N2 to 120)
        repeat(2) { round(MAIN, MAIN to 200, N1 to 150) }
        round(MAIN, MAIN to 200, N1 to 151)
        repeat(2) { round(MAIN, MAIN to 200, N1 to 150) }
        round(N1, MAIN to 200, N1 to 150)
        repeat(2) { round(N1, MAIN to 30, N1 to 180) }
        round(MAIN, MAIN to 30, N1 to 180)
    }
}
