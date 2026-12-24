package dev.alllexey.itmowidgets.feature.recap.presentation

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Lights of one colour that lie side by side in [RecapParticles.place]'s array: [count] of them from [first] on. */
class RecapBand(val first: Int, val count: Int, val rgb: Int, val alpha: Float)

/** Every light is drawn once per layer with addition: a wide faint disc first, the bright middle last. */
class RecapLayer(val radius: Float, val alpha: Float)

/**
 * The picture of the card, the same on both platforms: lights fly together into "2026", from the left digit to the
 * right one, in the colours of the page's first screen, while a few stay behind as dust. Sizes are in dp (points).
 * The screens draw [bands] by [layers] with the opacity of [alpha] at the places of [place] until [SECONDS] have
 * passed, and then never again.
 */
class RecapParticles {

    val bands: List<RecapBand>
    private val digits = RecapDigits.places()
    private val lights: Array<Light>
    private val dust: FloatArray

    init {
        val random = Random(SEED)
        // Lights of one colour stand together: a band is one call to the canvas.
        val order = (0 until RecapDigits.COUNT).sortedBy { digits[it * 2] }
        lights = Array(order.size) { i ->
            val place = order[i]
            Light(
                x = digits[place * 2],
                y = digits[place * 2 + 1],
                fromX = random.nextFloat(),
                fromY = random.nextFloat(),
                angle = random.nextFloat() * 2 * PI.toFloat(),
                swing = SWING_MIN + random.nextFloat() * SWING_SPREAD,
                delay = random.nextFloat(),
            )
        }
        dust = FloatArray(DUST * 2) { random.nextFloat() }
        val size = lights.size / COLOURS
        bands = List(COLOURS) { i ->
            val first = i * size
            val count = if (i == COLOURS - 1) lights.size - first else size
            RecapBand(first, count, colour(lights[first + count / 2].x), 1f)
        } + listOf(
            RecapBand(lights.size, DUST / 2, WARM_DUST, DUST_ALPHA),
            RecapBand(lights.size + DUST / 2, DUST - DUST / 2, COLD_DUST, DUST_ALPHA),
        )
    }

    /** The numbers [place] writes: x and y of every light. */
    val size: Int = (lights.size + DUST) * 2

    /** The opacity of everything [seconds] after the start. */
    fun alpha(seconds: Float): Float = min(1f, seconds / FADE_SECONDS)

    /** Writes where the lights are [seconds] after the start on a card of [width] x [height] into [out]. */
    fun place(seconds: Float, width: Float, height: Float, out: FloatArray) {
        val word = wordWidth(width)
        lights.forEachIndexed { i, light ->
            val delay = START_SECONDS + light.x * WAVE_SECONDS + light.delay * SPREAD_SECONDS
            val left = 1 - ((seconds - delay) / FLIGHT_SECONDS).coerceIn(0f, 1f)
            val way = 1 - left * left * left
            val swing = if (left == 0f) 0f else sin(way * PI.toFloat()) * light.swing
            val turn = light.angle + way * 3
            val fromX = light.fromX * width
            val fromY = light.fromY * height
            out[i * 2] = fromX + (LEFT + light.x * word - fromX) * way + cos(turn) * swing
            out[i * 2 + 1] = fromY + (TOP + light.y * word - fromY) * way + sin(turn) * swing * .7f
        }
        for (i in 0 until DUST) {
            out[(lights.size + i) * 2] = dust[i * 2] * width
            out[(lights.size + i) * 2 + 1] = dust[i * 2 + 1] * height
        }
    }

    private class Light(
        val x: Float,
        val y: Float,
        val fromX: Float,
        val fromY: Float,
        val angle: Float,
        val swing: Float,
        val delay: Float,
    )

    companion object {
        /** The digits stand still after this. */
        const val SECONDS = 1.8f

        /** Where the word starts on the card. */
        const val LEFT = 16f
        const val TOP = 18f

        /** The night of the page behind the lights: the card's colour and the glow from below. */
        const val NIGHT = 0x070818
        const val GLOW = 0x1B1D62

        val layers = listOf(RecapLayer(2.8f, .06f), RecapLayer(1.4f, .16f), RecapLayer(.58f, .95f))

        /** The word keeps clear of the close button and grows only so far. */
        fun wordWidth(width: Float): Float = max(0f, min(MAX_WIDTH, width - LEFT - RIGHT))

        fun wordHeight(width: Float): Float = wordWidth(width) * RecapDigits.HEIGHT

        private const val MAX_WIDTH = 250f
        private const val RIGHT = 64f
        private const val SEED = 2026
        private const val COLOURS = 16
        private const val DUST = 90
        private const val DUST_ALPHA = .3f
        private const val WARM_DUST = 0xFFD9A0
        private const val COLD_DUST = 0x9FC4FF
        private const val FADE_SECONDS = .2f
        private const val START_SECONDS = .05f
        private const val WAVE_SECONDS = .4f
        private const val SPREAD_SECONDS = .3f
        private const val FLIGHT_SECONDS = 1f
        private const val SWING_MIN = 10f
        private const val SWING_SPREAD = 26f

        /** From the first digit to the last, evenly; the digits of the page's first screen from top to bottom. */
        private val STOPS = intArrayOf(0xFF5F4A, 0xFFB638, 0xFFE7B8, 0x58A6FF)

        private fun colour(at: Float): Int {
            val place = at.coerceIn(0f, .9999f) * (STOPS.size - 1)
            val from = STOPS[place.toInt()]
            val to = STOPS[place.toInt() + 1]
            val share = place - place.toInt()
            return listOf(16, 8, 0).fold(0) { rgb, shift ->
                val a = from shr shift and 0xFF
                val b = to shr shift and 0xFF
                rgb or ((a + (b - a) * share).toInt() shl shift)
            }
        }
    }
}
