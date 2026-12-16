package dev.alllexey.itmowidgets.feature.qr.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.controls.ItmoActivityIndicator
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetClose
import dev.alllexey.itmowidgets.designsystem.components.sheets.SheetScaffold
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateSize
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.designsystem.tokens.rememberReducedMotion
import dev.alllexey.itmowidgets.feature.qr.presentation.QrPassStatus
import dev.alllexey.itmowidgets.feature.qr.presentation.QrPassUiState
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.QrCodeGenerator
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.QrCodeImage
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.qrColors
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_close
import dev.alllexey.itmowidgets.shared.compose.strings.common_load_error_title
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.qr_pass_description
import dev.alllexey.itmowidgets.shared.compose.strings.qr_pass_empty_description
import dev.alllexey.itmowidgets.shared.compose.strings.qr_pass_empty_title
import dev.alllexey.itmowidgets.shared.compose.strings.qr_pass_image_description
import dev.alllexey.itmowidgets.shared.compose.strings.qr_pass_refresh
import dev.alllexey.itmowidgets.shared.compose.strings.qr_pass_sheet_title
import dev.alllexey.itmowidgets.shared.designsystem.ic_cloud_off
import dev.alllexey.itmowidgets.shared.designsystem.ic_history
import dev.alllexey.itmowidgets.shared.designsystem.ic_qr_code
import dev.alllexey.itmowidgets.shared.designsystem.ic_refresh
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes

/** Test tags of [QrPassSheetContent], read by host tests and the instrumented flows. */
object QrPassTestTags {
    /** The square that holds the code, the loading indicator or the empty and error state. */
    const val AREA = "qr_pass_area"
    const val IMAGE = "qr_pass_image"
    const val LOADING = "qr_pass_loading"
    const val STATE = "qr_pass_state"
    const val HOLDER = "qr_pass_holder"
    const val LINE = "qr_pass_line"
    const val REFRESH = "qr_pass_refresh"
}

/**
 * The pass sheet: the title with a close button, who the pass belongs to, a square area of at most [AreaMaxSize] with
 * the code, the loading indicator or the empty or error state, the instruction under the code and one line: when the
 * code was loaded, that a new one is loading, or that it is the last one while there is no network, with `Обновить`
 * at its end. No validity or countdown. Stateless; [QrPassRoute] feeds it.
 *
 * The square is also no taller than the sheet's height left under the holder, down to [AreaMinSize], so on a short
 * window (a flip phone's cover screen, a phone in landscape) the whole code shows without scrolling; the instruction
 * and the line follow under it.
 *
 * While a new code loads the shown one stays as it is, with nothing drawn over it, so a turnstile still reads it; only
 * the line shows the progress. The code is the flow's hero: one that arrives into an empty area while the sheet is
 * open grows and fades in on [ItmoTheme.heroMotionScheme]; a code that replaces another, one already there on the
 * first frame and every code under reduced motion show at once.
 */
@Composable
fun QrPassSheetContent(
    state: QrPassUiState,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier) {
        SheetScaffold(
            title = stringResource(Res.string.qr_pass_sheet_title),
            close = SheetClose(stringResource(Res.string.common_close), onClose),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val bottom = ItmoTheme.spacing.compact
                val viewport = maxHeight
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ItmoTheme.spacing.screenMargin)
                        .padding(bottom = bottom),
                ) {
                    PassBody(state, onRefresh, room = if (viewport == Dp.Infinity) null else viewport - bottom)
                }
            }
        }
        ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * The holder, then the area with the instruction and the line, [ItmoTheme.spacing]'s `content` apart. With a bounded
 * [room] (the visible height of the scrolling body) the area's square fits what the holder leaves of it.
 */
@Composable
private fun PassBody(state: QrPassUiState, onRefresh: () -> Unit, room: Dp?) {
    val gap = ItmoTheme.spacing.content
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val holder = subcompose(PassSlot.HOLDER) { Holder(state) }.map { it.measure(loose) }
        val holderHeight = holder.sumOf { it.height }.let { if (it > 0) it + gap.roundToPx() else 0 }
        val maxSide = room?.let { (it.roundToPx() - holderHeight).coerceAtLeast(AreaMinSize.roundToPx()) }
        val rest = subcompose(PassSlot.REST) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                PassArea(state, onRefresh, maxSide)
                StatusLine(state.status, onRefresh)
            }
        }.map { it.measure(loose) }
        val width = constraints.maxWidth
        layout(width, holderHeight + rest.sumOf { it.height }) {
            holder.forEach { it.placeRelative(0, 0) }
            rest.forEach { it.placeRelative(0, holderHeight) }
        }
    }
}

private enum class PassSlot { HOLDER, REST }

@Composable
private fun Holder(state: QrPassUiState) {
    val holder = state.holder ?: return
    Column(Modifier.fillMaxWidth().testTag(QrPassTestTags.HOLDER)) {
        holder.name?.let { Text(it, color = ItmoTheme.colorScheme.onSurface, style = ItmoTheme.typography.bodyLarge) }
        holder.details?.let {
            Text(it.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PassArea(state: QrPassUiState, onRefresh: () -> Unit, maxSide: Int?) {
    val code = state.code
    val matrix = rememberQrMatrix(code?.hex)
    val shown = remember { ShownCodes() }
    val drawsCode = code != null && matrix != null
    SideEffect {
        shown.firstFramePassed = true
        if (drawsCode) shown.any = true
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.passArea(maxSide).testTag(QrPassTestTags.AREA), contentAlignment = Alignment.Center) {
            val status = state.status
            when {
                code != null && matrix != null -> key(code.hex) {
                    val description = stringResource(Res.string.qr_pass_image_description)
                    val reveal = rememberHeroReveal(animate = shown.firstFramePassed && !shown.any)
                    QrCodeImage(
                        matrix,
                        qrColors(code.useDynamicColors),
                        Modifier
                            .fillMaxSize()
                            .heroReveal(reveal)
                            .testTag(QrPassTestTags.IMAGE)
                            .semantics {
                                contentDescription = description
                                role = Role.Image
                            },
                    )
                }
                code != null -> PassState(
                    stringResource(Res.string.common_load_error_title),
                    stringResource(Res.string.qr_pass_empty_description),
                )
                status is QrPassStatus.Failed -> PassState(
                    stringResource(Res.string.common_load_error_title),
                    status.error.toUiText().asString(),
                    ContentStateAction(stringResource(Res.string.common_retry), onRefresh),
                )
                status == QrPassStatus.Empty -> PassState(
                    stringResource(Res.string.qr_pass_empty_title),
                    stringResource(Res.string.qr_pass_empty_description),
                    ContentStateAction(stringResource(Res.string.qr_pass_refresh), onRefresh),
                )
                else -> ContentStateLoading(Modifier.testTag(QrPassTestTags.LOADING), ContentStateSize.Compact)
            }
        }
        if (drawsCode) {
            Text(
                stringResource(Res.string.qr_pass_description),
                Modifier.fillMaxWidth().padding(top = ItmoTheme.spacing.compact),
                color = ItmoTheme.colorScheme.onSurfaceVariant,
                style = ItmoTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** When the code was loaded or that a new one is loading, with `Обновить` at the end; only under a code. */
@Composable
private fun StatusLine(status: QrPassStatus, onRefresh: () -> Unit) {
    val line = status.line ?: return
    val muted = ItmoTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        when (status) {
            is QrPassStatus.Refreshing -> ItmoActivityIndicator()
            is QrPassStatus.Offline -> Icon(painterResource(KitRes.drawable.ic_cloud_off), null, tint = muted)
            else -> Icon(painterResource(KitRes.drawable.ic_history), null, tint = muted)
        }
        Text(
            line.asString(),
            Modifier.weight(1f).testTag(QrPassTestTags.LINE),
            color = muted,
            style = ItmoTheme.typography.bodyMedium,
        )
        TextButton(
            onClick = onRefresh,
            modifier = Modifier.testTag(QrPassTestTags.REFRESH),
            enabled = status !is QrPassStatus.Refreshing,
        ) {
            Icon(painterResource(KitRes.drawable.ic_refresh), null, Modifier.size(ButtonIconSize))
            Text(
                stringResource(
                    if (status is QrPassStatus.Offline) Res.string.common_retry else Res.string.qr_pass_refresh,
                ),
                Modifier.padding(start = ItmoTheme.spacing.compact),
            )
        }
    }
}

/**
 * The empty or error state, centred on the area. Its height is unbounded, so at a large font in a narrow window the
 * text runs past the square instead of being cut off; the area itself stays square.
 */
@Composable
private fun PassState(title: String, description: String, action: ContentStateAction? = null) {
    ContentState(
        title = title,
        modifier = Modifier.wrapContentHeight(unbounded = true).testTag(QrPassTestTags.STATE),
        size = ContentStateSize.Compact,
        icon = painterResource(KitRes.drawable.ic_qr_code),
        description = description,
        action = action,
    )
}

/**
 * What the area has drawn so far: a code composed before the first frame is applied needs no reveal, and neither does
 * one that replaces a code already shown, so a refreshed pass never fades out of a turnstile's reach.
 */
private class ShownCodes {
    var firstFramePassed = false
    var any = false
}

/** Scale and alpha of a code's reveal, at their end values when nothing animates. */
private class HeroReveal(
    val scale: Animatable<Float, AnimationVector1D>,
    val alpha: Animatable<Float, AnimationVector1D>,
)

/**
 * Starts the reveal of a code that has just entered the composition: scale on the hero's spatial spring (it may
 * overshoot), alpha on its effects spring. Without [animate], or under reduced motion, both start at their end.
 */
@Composable
private fun rememberHeroReveal(animate: Boolean): HeroReveal {
    val run = animate && !rememberReducedMotion()
    val scheme = ItmoTheme.heroMotionScheme
    val reveal = remember {
        HeroReveal(Animatable(if (run) REVEAL_START_SCALE else 1f), Animatable(if (run) 0f else 1f))
    }
    LaunchedEffect(reveal) {
        if (!run) return@LaunchedEffect
        launch { reveal.scale.animateTo(1f, scheme.defaultSpatialSpec()) }
        launch { reveal.alpha.animateTo(1f, scheme.defaultEffectsSpec()) }
    }
    return reveal
}

/** Applies [reveal] in a layer read in the draw phase; the code's layout size and semantics stay as they are. */
private fun Modifier.heroReveal(reveal: HeroReveal): Modifier = graphicsLayer {
    scaleX = reveal.scale.value
    scaleY = reveal.scale.value
    alpha = reveal.alpha.value.coerceIn(0f, 1f)
}

/** The module matrix of [hex], or null when there is none or it does not fit a version 1 code. */
@Composable
private fun rememberQrMatrix(hex: String?): List<List<Boolean>>? = remember(hex) {
    hex?.let { value ->
        runCatching { QrCodeGenerator().let { it.toBooleans(it.generate(value)) } }.getOrNull()
    }
}

/**
 * A square of [AREA_WIDTH_FRACTION] of the width, at most [AreaMaxSize] and at most [maxSide] px when the height is
 * short. A layout of its own, since `fillMaxWidth(0.8f)` and `widthIn(max)` in either order give a different size on
 * wide windows.
 */
private fun Modifier.passArea(maxSide: Int?): Modifier = layout { measurable, constraints ->
    val byWidth = min((constraints.maxWidth * AREA_WIDTH_FRACTION).roundToInt(), AreaMaxSize.roundToPx())
    val side = if (maxSide == null) byWidth else min(byWidth, maxSide)
    val placeable = measurable.measure(Constraints.fixed(side, side))
    layout(side, side) { placeable.place(0, 0) }
}

private const val AREA_WIDTH_FRACTION = 0.8f
private val AreaMaxSize = 240.dp

/** The smallest square a short sheet shrinks the code to; below it the sheet scrolls instead. */
private val AreaMinSize = 160.dp
private val ButtonIconSize = 18.dp

/** Where a revealed code starts growing from, as a fraction of its size. */
private const val REVEAL_START_SCALE = 0.85f
