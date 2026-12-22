package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/**
 * The semantic colour of a card, pill or icon tile. The word on it carries the meaning (`идёт`, `изменена`,
 * `записаны`); the colour only helps scanning, so a tone is never the only signal.
 */
enum class Tone { Neutral, Primary, Tertiary, Success, Warning, Error }

/** The container of [this] tone. A neutral one steps away from the sheet's cards too, or its tile and pill vanish on them. */
@Composable
fun Tone.container(): Color = with(ItmoTheme.colorScheme) {
    val extended = ItmoTheme.extendedColors
    when (this@container) {
        Tone.Neutral -> neutralContainer()
        Tone.Primary -> primaryContainer
        Tone.Tertiary -> tertiaryContainer
        Tone.Success -> extended.successContainer
        Tone.Warning -> extended.warningContainer
        Tone.Error -> errorContainer
    }
}

/**
 * The neutral fill of a tile, a pill or an avatar: `surfaceContainerHigh` on a screen, whose cards are two levels
 * lower. Inside a sheet the cards are `surfaceContainerHigh` themselves, so the fill is a tint of the text colour over
 * them, visible on the card and on the sheet alike.
 */
@Composable
internal fun neutralContainer(): Color = with(ItmoTheme.colorScheme) {
    if (LocalOnSheet.current) onSurface.copy(alpha = ON_SHEET_TINT).compositeOver(surfaceContainerHigh) else surfaceContainerHigh
}

/** Text and icons on [container]. */
@Composable
fun Tone.onContainer(): Color = with(ItmoTheme.colorScheme) {
    val extended = ItmoTheme.extendedColors
    when (this@onContainer) {
        Tone.Neutral -> onSurfaceVariant
        Tone.Primary -> onPrimaryContainer
        Tone.Tertiary -> onTertiaryContainer
        Tone.Success -> extended.onSuccessContainer
        Tone.Warning -> extended.onWarningContainer
        Tone.Error -> onErrorContainer
    }
}

/**
 * True inside a sheet (`SheetScaffold` provides it): cards and lesson rows step one surface level up, so they stay
 * apart from the sheet, which is itself `surfaceContainerLow`.
 */
val LocalOnSheet = staticCompositionLocalOf { false }

/** The surface of a card or a lesson card: one level above what it stands on. */
@Composable
fun cardSurface(): Color =
    if (LocalOnSheet.current) ItmoTheme.colorScheme.surfaceContainerHigh else ItmoTheme.colorScheme.surfaceContainerLow

/** What stands under a card: the sheet's container or the screen's background, for rings cut out of it. */
@Composable
internal fun underSurface(): Color =
    if (LocalOnSheet.current) ItmoTheme.colorScheme.surfaceContainerLow else ItmoTheme.colorScheme.background

/** The share of the text colour in [neutralContainer] on a sheet. */
private const val ON_SHEET_TINT = 0.08f
