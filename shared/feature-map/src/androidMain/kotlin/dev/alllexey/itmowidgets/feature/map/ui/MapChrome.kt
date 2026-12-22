package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the screen and the native map tell each other: how much of the plan the controls cover (dp), so the camera puts
 * a place where it can be seen, and whether the plan is turned, so the compass shows.
 */
@Stable
class MapChrome {
    var top by mutableDoubleStateOf(0.0)
    var bottom by mutableDoubleStateOf(0.0)
    var end by mutableDoubleStateOf(0.0)

    /** How far the plan is turned from upright, in degrees; null while it is upright. */
    var turn by mutableStateOf<Float?>(null)
        internal set

    /** Turns the plan upright again. */
    var straighten: () -> Unit = {}
        internal set
}
