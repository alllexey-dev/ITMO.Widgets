package dev.alllexey.itmowidgets.designsystem.preview

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * One entry of the appearance matrix every preview is captured in: night mode, font scale, a colour seed (null: the
 * platform scheme) and a window width and height (null: the capture size's). [name] is the baseline file suffix
 * (`<Preview>_<state>_<name>.png`). The four entries ([All]) equal the View tests' `Appearances.all`, so an XML
 * reference and a Compose preview are captured alike. The [Foldables] are separate: only the screens that opt in are
 * captured in them (docs/testing.md "Foldable windows").
 */
@Immutable
data class PreviewAppearance(
    val name: String,
    val dark: Boolean = false,
    val fontScale: Float = 1f,
    val colorSeed: Int? = null,
    val widthDp: Int? = null,
    val heightDp: Int? = null,
) {
    companion object {
        val Light = PreviewAppearance("light")
        val Dark = PreviewAppearance("dark", dark = true)
        val GreenNarrow = PreviewAppearance(
            "green-narrow",
            fontScale = NARROW_FONT_SCALE,
            colorSeed = 0xFF087F5B.toInt(),
            widthDp = NARROW_WIDTH_DP,
        )
        val DarkNarrow = PreviewAppearance(
            "dark-narrow",
            dark = true,
            fontScale = NARROW_FONT_SCALE,
            colorSeed = 0xFF826C24.toInt(),
            widthDp = NARROW_WIDTH_DP,
        )

        /**
         * The inner screen of a book-style foldable, unfolded: the Pixel Fold's 2208 x 1840 px at 2.625 are
         * 841 x 701 dp, rounded to Material's expanded width (840 dp).
         */
        val Unfolded = PreviewAppearance("unfolded", widthDp = 840, heightDp = 700)

        /** The outer screen of a flip phone: the Galaxy Z Flip5 and Flip6 cover, 720 x 748 px at 2.0, 360 x 374 dp. */
        val Cover = PreviewAppearance("cover", widthDp = 360, heightDp = 374)

        /** A flip phone's tall inner screen: the Galaxy Z Flip5 and Flip6, 1080 x 2640 px at 3.0, 360 x 880 dp. */
        val TallFlip = PreviewAppearance("tall-flip", widthDp = 360, heightDp = 880)

        /** Every appearance a baseline can be recorded in, in capture order. */
        val All: List<PreviewAppearance> = listOf(Light, Dark, GreenNarrow, DarkNarrow)

        /** The foldable windows, light only, captured for the screens that opt in, in every run. */
        val Foldables: List<PreviewAppearance> = listOf(Unfolded, Cover, TallFlip)

        /** Every appearance a baseline file can be named after: [All] and [Foldables]. */
        val Known: List<PreviewAppearance> = All + Foldables

        /** What a screenshot run captures unless `-Pshots.appearance=full` asks for [All]. */
        val Default: List<PreviewAppearance> = listOf(Light, Dark)

        private const val NARROW_FONT_SCALE = 1.3f
        private const val NARROW_WIDTH_DP = 320
    }
}

/** The appearance [ItmoPreview] renders in: the screenshot harness provides it, IDE previews get the light one. */
val LocalPreviewAppearance = staticCompositionLocalOf { PreviewAppearance.Light }
