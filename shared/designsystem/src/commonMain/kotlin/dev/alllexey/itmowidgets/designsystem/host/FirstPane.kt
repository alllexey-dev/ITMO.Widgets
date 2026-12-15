package dev.alllexey.itmowidgets.designsystem.host

import androidx.compose.runtime.compositionLocalOf

/**
 * True inside the first pane of a pair on a wide window (ADR 0045): the screen there draws no back or close button in
 * its header, since Back closes the second pane first and one header of the window has the arrow. The Android shell
 * provides it; everywhere else (a phone, the second pane, previews, iOS) it is false.
 */
val LocalFirstPane = compositionLocalOf { false }
