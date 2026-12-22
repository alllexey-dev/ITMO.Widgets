package dev.alllexey.itmowidgets.feature.map.presentation.drawing

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow

/** How large a metre is on the screen: MapLibre's zoom to points per metre at the latitude of a building. */
class PlanScale(latitude: Double) {
    private val atZoomZero = TILE / (EARTH_LENGTH * cos(latitude * PI / 180))

    fun pointsPerMetre(zoom: Double): Double = atZoomZero * 2.0.pow(zoom)

    fun zoom(pointsPerMetre: Double): Double = ln(pointsPerMetre / atZoomZero) / ln(2.0)

    private companion object {
        const val TILE = 512.0
        const val EARTH_LENGTH = 40_075_016.686
    }
}
