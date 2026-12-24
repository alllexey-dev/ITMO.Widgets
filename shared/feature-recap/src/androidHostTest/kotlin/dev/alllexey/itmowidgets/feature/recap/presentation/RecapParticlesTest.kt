package dev.alllexey.itmowidgets.feature.recap.presentation

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecapParticlesTest {

    private val particles = RecapParticles()

    @Test
    fun theLightsEndInsideTheDigitsAndStandStill() {
        val end = places(RecapParticles.SECONDS)

        val dust = particles.bands.takeLast(2).sumOf { it.count }
        for (light in 0 until particles.size / 2 - dust) {
            assertTrue(end[light * 2] in LEFT..LEFT + RecapParticles.wordWidth(WIDTH), "x of $light")
            assertTrue(end[light * 2 + 1] in TOP..TOP + RecapParticles.wordHeight(WIDTH) + .1f, "y of $light")
        }
        assertContentEquals(end, places(RecapParticles.SECONDS * 2))
        assertFalse(end.contentEquals(places(RecapParticles.SECONDS / 2)))
    }

    @Test
    fun theBandsCoverEveryLightOnce() {
        var next = 0
        for (band in particles.bands) {
            assertEquals(next, band.first)
            next += band.count
        }
        assertEquals(particles.size, next * 2)
    }

    @Test
    fun theWordKeepsClearOfTheCloseButtonAndGrowsOnlySoFar() {
        assertEquals(208f, RecapParticles.wordWidth(288f))
        assertEquals(250f, RecapParticles.wordWidth(900f))
        assertEquals(0f, RecapParticles.wordWidth(0f))
    }

    private fun places(seconds: Float) = FloatArray(particles.size).also { particles.place(seconds, WIDTH, HEIGHT, it) }

    private companion object {
        const val WIDTH = 379f
        const val HEIGHT = 176f
        const val LEFT = RecapParticles.LEFT
        const val TOP = RecapParticles.TOP
    }
}
