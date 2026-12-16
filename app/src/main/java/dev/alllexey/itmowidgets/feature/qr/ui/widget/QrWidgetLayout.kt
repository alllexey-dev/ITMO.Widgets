package dev.alllexey.itmowidgets.feature.qr.ui.widget

/**
 * How the QR widget lays the code out in the size the launcher gives it: the code is a square of the shorter side
 * (the image scales to fit), inside a padding that shrinks on a small widget, so the code there is as large as the
 * cell allows. The reveal, the spoiler and the bitmap are the same at every size.
 */
object QrWidgetLayout {

    /** Below this shorter side (in dp) a widget is small: a 2 x 2 cell on a dense grid, a cover screen's slot. */
    const val SMALL_SIDE_DP = 140f

    /** The padding around the code in a widget of at least [SMALL_SIDE_DP], as the layout declares it. */
    const val PADDING_DP = 8

    /** The padding around the code in a small widget. */
    const val SMALL_PADDING_DP = 4

    /** The padding in dp for a widget whose shorter side is [shortSideDp]; 0 (not known yet) keeps the default. */
    fun paddingDp(shortSideDp: Float): Int =
        if (shortSideDp > 0f && shortSideDp < SMALL_SIDE_DP) SMALL_PADDING_DP else PADDING_DP
}
