package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.components.charts.ScoreRing
import dev.alllexey.itmowidgets.designsystem.components.charts.ScoreRingSector
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/** The colour of text in [this] tone on a plain surface: a reason, a broken minimum, a bar. */
@Composable
fun Tone.ink(): Color = when (this) {
    Tone.Neutral -> ItmoTheme.colorScheme.onSurfaceVariant
    Tone.Primary -> ItmoTheme.colorScheme.primary
    Tone.Tertiary -> ItmoTheme.colorScheme.tertiary
    Tone.Success -> ItmoTheme.extendedColors.success
    Tone.Warning -> ItmoTheme.extendedColors.warning
    Tone.Error -> ItmoTheme.colorScheme.error
}

/**
 * A number (or a pill, or a small ring) over its quiet [source] (`БАРС`, `My ITMO`, `таблица`): the number column of a
 * row. [stale] turns the source into a warning (an old BARS answer with its date). With [onSourceClick] the source
 * opens where the number comes from; [sourceLabel] is what TalkBack reads for it.
 */
@Composable
fun ValueWithSource(
    source: String,
    modifier: Modifier = Modifier,
    stale: Boolean = false,
    onSourceClick: (() -> Unit)? = null,
    sourceLabel: String? = null,
    value: @Composable () -> Unit,
) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related)) {
        value()
        Text(
            source,
            modifier = if (onSourceClick != null) {
                Modifier.clip(ItmoTheme.shapes.small).clickable(onClickLabel = sourceLabel, role = Role.Button, onClick = onSourceClick)
            } else {
                Modifier
            },
            color = if (stale) Tone.Warning.ink() else ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

/** Points out of 100 in a row: [text] (`63,5`) over a thin bar filled to [share] in [tone]'s colour. */
@Composable
fun PointsMeter(text: String, share: Float, tone: Tone, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related)) {
        Text(text, style = ItmoTheme.typography.titleLarge.tabular(), color = ItmoTheme.colorScheme.onSurface)
        Box(Modifier.width(MeterWidth).height(MeterHeight).clip(ItmoTheme.shapes.full).background(ItmoTheme.progressTrack)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).clip(ItmoTheme.shapes.full).background(tone.ink()))
        }
    }
}

/**
 * The sport points in a small ring with [text] (the total) in the middle. It shows [visits] and [bonus] in the
 * sport colours until [goalReached], then a closed ring in the success colour.
 */
@Composable
fun SportRing(text: String, visits: Float, bonus: Float, goalReached: Boolean, modifier: Modifier = Modifier) {
    val extended = ItmoTheme.extendedColors
    val sectors = if (goalReached) {
        listOf(ScoreRingSector(extended.success, PERCENT))
    } else {
        listOf(
            ScoreRingSector(extended.sportScoreAttendance, visits * PERCENT),
            ScoreRingSector(extended.sportScoreBonus, bonus * PERCENT),
        )
    }
    ScoreRing(
        sectors = sectors,
        modifier = modifier.size(SportRingSize),
        thickness = SportRingThickness,
    ) {
        Text(text, style = ItmoTheme.typography.labelLarge.tabular(), fontWeight = FontWeight.SemiBold)
    }
}

/** Tabular figures: points line up in columns. */
fun androidx.compose.ui.text.TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

private const val PERCENT = 100f
private val MeterWidth = 40.dp
private val MeterHeight = 4.dp
private val SportRingSize = 44.dp
private val SportRingThickness = 4.dp

/** A row's number column in every form. */
@Preview
@Composable
private fun ValueWithSourcePreview() = ItmoPreview {
    Column(
        Modifier.background(ItmoTheme.colorScheme.background).padding(ItmoTheme.spacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.group),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.section)) {
            ValueWithSource("БАРС") { PointsMeter("74", 0.74f, Tone.Error) }
            ValueWithSource("таблица") { PointsMeter("41,5", 0.415f, Tone.Primary) }
            ValueWithSource("БАРС, 4 сент.", stale = true) { PointsMeter("63,5", 0.635f, Tone.Warning) }
            ValueWithSource("My ITMO") { StatusPill("4C", tone = Tone.Success) }
            ValueWithSource("Спорт") { SportRing("30", 0.15f, 0.15f, goalReached = false) }
        }
    }
}
