package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanBox
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.CameraMove
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.MapCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The plan's camera across a recreation (a fold or unfold): [MapCameraMemory] goes through the saved instance state
 * as [IndoorMapView] keeps it, the recreated view opens the plan where the camera rested, and the scene's moves
 * it has served are not made again. MapLibre itself does not run on the JVM.
 */
@RunWith(RobolectricTestRunner::class)
class MapCameraMemoryTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the camera and the served requests survive a recreation`() {
        val restoration = StateRestorationTester(compose)
        lateinit var memory: MutableState<MapCameraMemory>
        restoration.setContent {
            memory = rememberSaveable(stateSaver = MapCameraMemory.Saver) { mutableStateOf(MapCameraMemory()) }
        }
        val moved = MapCameraMemory().served(MOVE).rested(KRON, CAMERA)
        compose.runOnIdle { memory.value = moved }

        restoration.emulateSavedInstanceStateRestore()

        val restored = compose.runOnIdle { memory.value }
        assertEquals(moved, restored)
        assertEquals(CAMERA, restored.cameraFor(KRON))
        // The scene a recreated view gets still carries the same move: it does not go there again.
        assertFalse(restored.isNew(MOVE))
    }

    @Test
    fun `an empty memory survives a recreation and frames the building`() {
        val restoration = StateRestorationTester(compose)
        lateinit var memory: MutableState<MapCameraMemory>
        restoration.setContent {
            memory = rememberSaveable(stateSaver = MapCameraMemory.Saver) { mutableStateOf(MapCameraMemory()) }
        }

        restoration.emulateSavedInstanceStateRestore()

        assertEquals(MapCameraMemory(), compose.runOnIdle { memory.value })
        assertNull(compose.runOnIdle { memory.value }.cameraFor(KRON))
    }

    @Test
    fun `a kept camera opens only the building it rested over`() {
        val memory = MapCameraMemory().rested(KRON, CAMERA)

        assertEquals(CAMERA, memory.cameraFor(KRON))
        assertNull(memory.cameraFor(LOMO))
    }

    @Test
    fun `a move is made once`() {
        var memory = MapCameraMemory()
        assertFalse(memory.isNew(null))
        assertTrue(memory.isNew(MOVE))
        memory = memory.served(MOVE)
        assertFalse(memory.isNew(MOVE))
        assertTrue(memory.isNew(MOVE.copy(id = 5)))

        // After process death the view model counts from the start again: a scene without a move starts the count over.
        assertTrue(memory.served(null).isNew(MOVE.copy(id = 1)))
    }

    private companion object {
        const val KRON = 13
        const val LOMO = 273
        val CAMERA = MapCamera(latitude = 59.9566, longitude = 30.3094, zoom = 20.5, bearing = 160.0, pitch = 30.0)
        val MOVE = CameraMove(4, CameraMove.Kind.PLACE, PlanBox(1.0, 2.0, 3.0, 4.0))
    }
}
