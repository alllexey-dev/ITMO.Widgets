package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The widest a screen's content column gets (ADR 0045, docs/design.md "Wide windows"): on a wider window (an unfolded
 * foldable, a tablet, a phone in landscape) the column is centred in the width the screen has, after the rail, and the
 * rest is the screen's background. The screen margin is inside the column.
 */
val MaxContentWidth: Dp = 640.dp

/** The room on each side of the content column in a screen [width] wide: none up to [MaxContentWidth]. */
fun contentGutter(width: Dp): Dp = ((width - MaxContentWidth) / 2).coerceAtLeast(0.dp)

/**
 * Fills the width it is given up to [MaxContentWidth] and is centred in the rest. For what a frame does not cap: the
 * pages of a pager that swipes edge to edge ([fullBleed]), a panel over the full-width campus map.
 */
fun Modifier.contentColumn(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = MaxContentWidth)
    .fillMaxWidth()

/**
 * The padding [ItmoRootScreen] and [ItmoDetailScreen] give their content without the gutters that cap it: the opt-out
 * of a body that spans the width, such as a pager whose swipes start at either edge. Whatever such a body shows still
 * caps itself with [contentColumn] (the tabs over the pager, each page).
 */
fun PaddingValues.fullBleed(): PaddingValues =
    PaddingValues(top = calculateTopPadding(), bottom = calculateBottomPadding())
