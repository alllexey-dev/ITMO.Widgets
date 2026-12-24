package dev.alllexey.itmowidgets.feature.recap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.designsystem.tokens.rememberReducedMotion
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapCardUiState
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapParticles
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.feature.recap.RecapStrings
import org.jetbrains.compose.resources.painterResource

/** Test tags of [RecapCard]. */
object RecapCardTestTags {
    const val CARD = "recap:card"
    const val HIDE = "recap:card:hide"
}

/** What the card asks its host to do; [onPlayed] says that the digits have gathered. */
data class RecapCardActions(
    val onOpen: () -> Unit = {},
    val onHide: () -> Unit = {},
    val onPlayed: () -> Unit = {},
)

/**
 * The card of the recap on Сегодня: "2026" gathers from lights once in a run of the app and then stands still, without
 * a frame drawn; with animations off it stands still from the start.
 */
@Composable
fun RecapCard(state: RecapCardUiState, actions: RecapCardActions, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion() || state.played
    var seconds by remember { mutableFloatStateOf(if (still) RecapParticles.SECONDS else 0f) }
    val played by rememberUpdatedState(actions.onPlayed)
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (seconds < RecapParticles.SECONDS) withFrameNanos { seconds = (it - start) / NANOS }
        played()
    }
    RecapCardAt({ seconds }, actions, modifier)
}

/** The card [seconds] after the start of its animation, read while drawing. */
@Composable
internal fun RecapCardAt(seconds: () -> Float, actions: RecapCardActions, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            // A layer of its own: scrolling moves the picture and does not draw it again.
            .graphicsLayer()
            .clip(ItmoTheme.shapes.cardContent)
            .background(rgb(RecapParticles.NIGHT))
            .clickable(role = Role.Button, onClick = actions.onOpen)
            .testTag(RecapCardTestTags.CARD),
    ) {
        val word = RecapParticles.TOP + RecapParticles.wordHeight(maxWidth.value)
        val title = UiText.Res(RecapStrings.recap_title).asString()
        Lights(seconds, Modifier.matchParentSize().semantics { contentDescription = title })
        Column {
            Spacer(Modifier.height(word.dp))
            Text(
                UiText.Res(RecapStrings.recap_card_caption).asString(),
                Modifier.padding(ItmoTheme.spacing.cardPadding),
                color = Color.White,
                style = ItmoTheme.typography.titleMedium,
            )
        }
        Box(Modifier.align(Alignment.TopEnd).padding(ItmoTheme.spacing.related)) {
            IconButton(actions.onHide, Modifier.testTag(RecapCardTestTags.HIDE)) {
                Icon(
                    painterResource(Res.drawable.ic_close),
                    UiText.Res(RecapStrings.recap_card_hide).asString(),
                    tint = Color.White.copy(alpha = QUIET),
                )
            }
        }
    }
}

@Composable
private fun Lights(seconds: () -> Float, modifier: Modifier) {
    val particles = remember { RecapParticles() }
    val places = remember(particles) { FloatArray(particles.size) }
    val paint = remember {
        Paint().apply {
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Round
            blendMode = BlendMode.Plus
        }
    }
    Canvas(modifier) {
        glow()
        val now = seconds()
        particles.place(now, size.width / density, size.height / density, places)
        scale(density, Offset.Zero) {
            drawIntoCanvas { canvas ->
                for (layer in RecapParticles.layers) {
                    paint.strokeWidth = layer.radius * 2
                    for (band in particles.bands) {
                        paint.color = rgb(band.rgb).copy(alpha = particles.alpha(now) * layer.alpha * band.alpha)
                        canvas.nativeCanvas.drawPoints(places, band.first * 2, band.count * 2, paint.asFrameworkPaint())
                    }
                }
            }
        }
    }
}

/** The light of the page's horizon, from below. */
private fun DrawScope.glow() {
    val glow = rgb(RecapParticles.GLOW)
    drawRect(
        Brush.radialGradient(
            listOf(glow, glow.copy(alpha = 0f)),
            center = Offset(size.width * .3f, size.height * 1.05f),
            radius = size.width * .75f,
        ),
    )
}

/** A colour of the page; the design tokens have none of them. */
internal fun rgb(value: Int): Color = Color(value or OPAQUE)

private const val OPAQUE = 0xFF shl 24
private const val NANOS = 1_000_000_000f
private const val QUIET = .8f
