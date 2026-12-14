package dev.alllexey.itmowidgets.testkit.screenshot

import dev.alllexey.itmowidgets.designsystem.preview.PreviewAppearance
import dev.alllexey.itmowidgets.designsystem.preview.selectPreviewLanguage
import org.robolectric.RuntimeEnvironment

/**
 * The window a capture renders in, as Robolectric qualifiers. A preview that wraps its content is captured at its own
 * size; one that fills the window gets this size, replaced by the appearance's width (320 dp for the narrow ones) and
 * height (the foldable windows, which also set the orientation).
 */
data class CaptureSize(
    val widthDp: Int = PHONE_WIDTH_DP,
    val heightDp: Int = PHONE_HEIGHT_DP,
    val density: String = DENSITY,
) {

    /** Keep the language configured by Robolectric when changing the window. */
    private fun qualifiers(appearance: PreviewAppearance): String {
        val width = appearance.widthDp ?: widthDp
        val night = if (appearance.dark) "night" else "notnight"
        val height = appearance.heightDp ?: return "+w${width}dp-h${heightDp}dp-$night-$density"
        val orientation = if (width > height) "land" else "port"
        return "+w${width}dp-h${height}dp-$orientation-$night-$density"
    }

    /** Sets the window of [appearance] and the app language of the run's locale (`-Pshots.locale`). */
    fun configure(appearance: PreviewAppearance) {
        RuntimeEnvironment.setQualifiers(qualifiers(appearance))
        RuntimeEnvironment.setFontScale(appearance.fontScale)
        selectPreviewLanguage(RuntimeEnvironment.getApplication().resources.configuration.locales[0].toLanguageTag())
    }

    companion object {
        /** A current phone in dp. */
        const val PHONE_WIDTH_DP = 411
        const val PHONE_HEIGHT_DP = 891

        /** 1080 x 1920 px at [DENSITY], the store screenshot frame. */
        const val STORE_WIDTH_DP = 360
        const val STORE_HEIGHT_DP = 640

        /** Phone-density PNGs without changing dp sizes. */
        const val DENSITY = "xxhdpi"
    }
}
