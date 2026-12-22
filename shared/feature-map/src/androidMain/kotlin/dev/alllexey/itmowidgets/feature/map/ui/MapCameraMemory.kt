package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.CameraMove
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.MapCamera

/**
 * What [IndoorMapView] keeps in the entry's saved state across a recreation (a fold or unfold, a resize, process
 * death): the [camera] last at rest over the plan of [buildingId] and the last camera move [served]. A recreated view
 * opens the same plan at [camera] instead of framing the building, and does not repeat a move it has already made.
 */
internal data class MapCameraMemory(val buildingId: Int? = null, val camera: MapCamera? = null, val served: Int = 0) {
    /** The camera to open a plan at: the one kept for that building, or null to frame it. */
    fun cameraFor(buildingId: Int): MapCamera? = camera?.takeIf { this.buildingId == buildingId }

    /** The camera came to rest at [camera] over the plan of [buildingId]. */
    fun rested(buildingId: Int, camera: MapCamera): MapCameraMemory = copy(buildingId = buildingId, camera = camera)

    /**
     * Whether [move] is still to be made. No move at all means a view model that has just started counting (process
     * death), so the count starts over with it ([served] of null).
     */
    fun isNew(move: CameraMove?): Boolean = move != null && move.id != served

    fun served(move: CameraMove?): MapCameraMemory = copy(served = move?.id ?: 0)

    companion object {
        /** Into values a `Bundle` holds: ints and a double array. */
        val Saver: Saver<MapCameraMemory, Any> = listSaver(
            save = { memory ->
                listOf(memory.buildingId, memory.camera?.run { doubleArrayOf(latitude, longitude, zoom, bearing, pitch) }, memory.served)
            },
            restore = { values ->
                MapCameraMemory(
                    buildingId = values[0] as Int?,
                    camera = (values[1] as DoubleArray?)?.let { MapCamera(it[0], it[1], it[2], it[3], it[4]) },
                    served = values[2] as Int,
                )
            },
        )
    }
}
