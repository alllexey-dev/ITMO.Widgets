package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint

/** Where the plan's camera looks: the target, the zoom, the bearing and the tilt. */
internal data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Double, val bearing: Double, val tilt: Double)

/**
 * What [IndoorMapView] keeps in the entry's saved state across a recreation (a fold or unfold, a resize, process
 * death): the [camera] last at rest over the plan [tilesPath], and the scene's camera requests already served
 * ([focus], [frame], [fit]). A recreated view opens the same plan at [camera] instead of framing the building, and does
 * not move again for a request it has already moved for; a new request still moves it.
 */
internal data class MapCameraMemory(
    val tilesPath: String? = null,
    val camera: MapCamera? = null,
    val focus: MapPoint? = null,
    val frame: List<Double>? = null,
    val fit: Int = 0,
) {
    /** The camera to open [tilesPath] at: the one kept for that plan, or null to frame the building. */
    fun cameraFor(tilesPath: String): MapCamera? = camera?.takeIf { this.tilesPath == tilesPath }

    /** The camera came to rest at [camera] over [tilesPath]. */
    fun rested(tilesPath: String, camera: MapCamera): MapCameraMemory = copy(tilesPath = tilesPath, camera = camera)

    /** Whether [focus] is a point the camera has not moved to yet. */
    fun isNewFocus(focus: MapPoint?): Boolean = focus != null && focus != this.focus

    /** Whether [frame] is a route part the camera has not framed yet. */
    fun isNewFrame(frame: List<Double>?): Boolean = frame != null && frame != this.frame

    /** Whether [fit] is a `Показать корпус целиком` the camera has not served yet. */
    fun isNewFit(fit: Int): Boolean = fit != 0 && fit != this.fit

    companion object {
        /** Into values a `Bundle` holds: a string, double arrays and an int. */
        val Saver: Saver<MapCameraMemory, Any> = listSaver(
            save = { memory ->
                listOf(
                    memory.tilesPath,
                    memory.camera?.run { doubleArrayOf(latitude, longitude, zoom, bearing, tilt) },
                    memory.focus?.run { doubleArrayOf(longitude, latitude) },
                    memory.frame?.toDoubleArray(),
                    memory.fit,
                )
            },
            restore = { values ->
                MapCameraMemory(
                    tilesPath = values[0] as String?,
                    camera = (values[1] as DoubleArray?)?.let { MapCamera(it[0], it[1], it[2], it[3], it[4]) },
                    focus = (values[2] as DoubleArray?)?.let { MapPoint(it[0], it[1]) },
                    frame = (values[3] as DoubleArray?)?.toList(),
                    fit = values[4] as Int,
                )
            },
        )
    }
}
