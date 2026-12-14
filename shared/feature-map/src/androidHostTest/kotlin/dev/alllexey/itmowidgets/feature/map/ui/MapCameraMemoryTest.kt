package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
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
 * as [IndoorMapView] keeps it, the recreated view opens the plan where the camera rested, and the scene's camera
 * requests it has served do not move the camera again. MapLibre itself does not run on the JVM.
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
        val moved = MapCameraMemory()
            .copy(focus = ROOM, frame = FRAME, fit = 2)
            .rested(TILES, CAMERA)
        compose.runOnIdle { memory.value = moved }

        restoration.emulateSavedInstanceStateRestore()

        val restored = compose.runOnIdle { memory.value }
        assertEquals(moved, restored)
        assertEquals(CAMERA, restored.cameraFor(TILES))
        // The scene a recreated view gets still carries the same requests: none of them moves the camera.
        assertFalse(restored.isNewFocus(ROOM))
        assertFalse(restored.isNewFrame(FRAME))
        assertFalse(restored.isNewFit(2))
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
        assertNull(compose.runOnIdle { memory.value }.cameraFor(TILES))
    }

    @Test
    fun `a kept camera opens only the plan it rested over`() {
        val memory = MapCameraMemory().rested(TILES, CAMERA)

        assertEquals(CAMERA, memory.cameraFor(TILES))
        assertNull(memory.cameraFor("/tiles/273.mbtiles"))
    }

    @Test
    fun `a new request still moves the camera, once`() {
        var memory = MapCameraMemory()
        assertTrue(memory.isNewFocus(ROOM))
        memory = memory.copy(focus = ROOM)
        assertFalse(memory.isNewFocus(ROOM))
        assertFalse(memory.isNewFocus(null))

        // A floor switch drops the focus; the same room found again is a new request.
        memory = memory.copy(focus = null)
        assertTrue(memory.isNewFocus(ROOM))

        assertFalse(memory.isNewFit(0))
        assertTrue(memory.isNewFit(1))
        // After process death the view model counts from 0 again, so its next fit differs from the served one.
        memory = memory.copy(fit = 3)
        assertTrue(memory.isNewFit(1))
    }

    private companion object {
        const val TILES = "/tiles/13.mbtiles"
        val CAMERA = MapCamera(latitude = 59.9566, longitude = 30.3094, zoom = 20.5, bearing = 160.0, tilt = 0.0)
        val ROOM = MapPoint(30.3093, 59.9563)
        val FRAME = listOf(30.308, 59.956, 30.310, 59.957)
    }
}
