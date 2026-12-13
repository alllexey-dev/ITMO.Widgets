package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import dev.alllexey.itmowidgets.shared.designsystem.ic_history
import org.jetbrains.compose.resources.painterResource

/** One row of a [LessonTimeline], computed by the shared presentation. */
sealed interface TimelineRow {

    /**
     * A lesson and the rail under its dot, which spans the lesson and the short break after it: [progress] 0..1 of it
     * is elapsed; [reached] colours the rail above the dot. [changeNote] is the quiet line about a change under the
     * lesson (`Изменено вчера в 20:14`), [overlapNote] the one about a lesson at the same time (`одновременно с …`).
     * The lesson that runs says [remaining] `ещё 41 мин` beside a bar filled to [elapsed], 0..1 of the lesson itself.
     */
    @Immutable
    data class Lesson(
        val lesson: LessonView,
        val progress: Float,
        val reached: Boolean,
        val changeNote: String? = null,
        val overlapNote: String? = null,
        val remaining: String? = null,
        val elapsed: Float? = null,
    ) : TimelineRow

    /**
     * A lesson that is over in one quiet line on the passed rail: [start] `08:20`, [text] `Физика · 331`, a small dot
     * in its type's [accent]; [cancelled] strikes it through. Сегодня folds the morning into these. Not a tap
     * target: the line is shorter than one, and the lesson's sheet is in Расписание.
     */
    @Immutable
    data class Brief(val start: String, val text: String, val accent: Color, val cancelled: Boolean = false) : TimelineRow

    /** A gap of an hour or more: [label] `Окно 2 ч 10 мин`, [progress] 0..1 of it elapsed. */
    @Immutable
    data class Gap(val label: String, val progress: Float) : TimelineRow

    /**
     * Where the day's lessons end, the last row: [time] `18:30` beside a hollow mark the rail runs into, in `primary`
     * once [reached]; [label] `Пары закончились` on today.
     */
    @Immutable
    data class End(val time: String, val reached: Boolean, val label: String? = null) : TimelineRow
}

/**
 * A lesson row's own button under its lines (Сегодня's way to the room or `Подключиться`): [label] with [icon], filled
 * when [prominent], else tonal.
 */
@Immutable
data class TimelineAction(val label: String, val icon: Painter, val prominent: Boolean, val onClick: () -> Unit)

/**
 * The lessons of one day on a time rail, the app's one day list: the time column, a rail with a dot per lesson in
 * its type's colour, the elapsed part of the day in `primary`, and the lesson's lines without a card around them; a
 * [TimelineRow.End] closes the rail with the time the day ends, which the lesson above it then leaves out;
 * done lessons are dimmed or, as [TimelineRow.Brief] rows, folded into one line each, and adjacent current lessons
 * share a `primary` tint with a divider and separate times left. With [showNow] the `сейчас` marker stands where the
 * elapsed part ends inside the current lesson or gap (today); without it another day shows no marker. With
 * [onLessonClick] each lesson, a brief one too, is a target that reports its index in [rows] (the lesson sheet);
 * [lessonTag] names it for tests; [lessonAction] gives a lesson row its own button under its lines.
 */
@Composable
fun LessonTimeline(
    rows: List<TimelineRow>,
    modifier: Modifier = Modifier,
    showNow: Boolean = false,
    onLessonClick: ((index: Int) -> Unit)? = null,
    lessonTag: ((index: Int) -> String)? = null,
    lessonAction: ((index: Int) -> TimelineAction?)? = null,
) {
    // The rail starts at the first dot, a brief one included.
    val firstDot = rows.indexOfFirst { it is TimelineRow.Lesson || it is TimelineRow.Brief }
    val firstLesson = rows.indexOfFirst { it is TimelineRow.Lesson }
    val lastLesson = rows.indexOfLast { it is TimelineRow.Lesson }
    val end = rows.lastOrNull() as? TimelineRow.End
    Column(modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, row ->
            when (row) {
                is TimelineRow.Lesson -> LessonRow(
                    row,
                    index == firstDot,
                    last = index == lastLesson && end == null,
                    // The mark right under the last lesson says this time.
                    showEnd = !(index == lastLesson && row.lesson.end == end?.time),
                    showNow,
                    onLessonClick?.let { click -> { click(index) } },
                    lessonTag?.invoke(index),
                    joinsPrevious = row.isCurrent && rows.getOrNull(index - 1).isCurrent,
                    joinsNext = row.isCurrent && rows.getOrNull(index + 1).isCurrent,
                    action = lessonAction?.invoke(index),
                )
                is TimelineRow.Brief -> BriefRow(
                    row,
                    first = index == firstDot,
                    last = index == rows.lastIndex,
                    tag = lessonTag?.invoke(index),
                )
                is TimelineRow.Gap -> GapRow(row, showNow)
                is TimelineRow.End -> EndRow(row)
            }
        }
    }
}

private val TimelineRow?.isCurrent: Boolean
    get() = this is TimelineRow.Lesson && lesson.state == LessonState.Now

@Composable
private fun LessonRow(
    row: TimelineRow.Lesson,
    first: Boolean,
    last: Boolean,
    showEnd: Boolean,
    showNow: Boolean,
    onClick: (() -> Unit)?,
    tag: String?,
    joinsPrevious: Boolean,
    joinsNext: Boolean,
    action: TimelineAction?,
) {
    val lesson = row.lesson
    val now = row.isCurrent
    val done = lesson.state == LessonState.Done
    val rail = railColors()
    val type = lesson.accent
    val grouped = joinsPrevious || joinsNext
    val cardShape = ItmoTheme.shapes.cardContent
    val shape = if (grouped) {
        cardShape.copy(
            topStart = if (joinsPrevious) CornerSize(0.dp) else cardShape.topStart,
            topEnd = if (joinsPrevious) CornerSize(0.dp) else cardShape.topEnd,
            bottomStart = if (joinsNext) CornerSize(0.dp) else cardShape.bottomStart,
            bottomEnd = if (joinsNext) CornerSize(0.dp) else cardShape.bottomEnd,
        )
    } else {
        cardShape
    }
    val typography = ItmoTheme.typography
    val contentInset = ItmoTheme.spacing.content
    val dividerColor = ItmoTheme.colorScheme.primary.copy(alpha = TRACK_ALPHA)
    // A row joined to the one above starts its text lower (the divider's inset), so its dot and time follow it.
    val shift = if (joinsPrevious) contentInset - LessonTopGap - ItmoTheme.spacing.compact else 0.dp
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        // Tabular digits keep joined edges aligned even when the time column grows with a large font.
        Column(
            Modifier.widthIn(min = TimeColumn).padding(top = ItmoTheme.spacing.content + shift).alpha(if (done) DONE_ALPHA else 1f),
        ) {
            Text(
                lesson.start,
                color = if (now) ItmoTheme.colorScheme.primary else ItmoTheme.colorScheme.onSurface,
                style = if (grouped) typography.titleSmall.copy(fontFeatureSettings = "tnum") else typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                softWrap = false,
            )
            if (showEnd) {
                Text(
                    lesson.end,
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = if (grouped) typography.bodySmall.copy(fontFeatureSettings = "tnum") else typography.bodySmall,
                    softWrap = false,
                )
            }
        }
        Box(
            Modifier.width(RailWidth).fillMaxHeight().drawBehind {
                val dotY = (DotY + shift).toPx()
                val center = Offset(size.width / 2, dotY)
                if (!first) {
                    drawLine(
                        if (row.reached) rail.passed else rail.ahead,
                        Offset(center.x, 0f),
                        center,
                        RailStroke.toPx(),
                    )
                }
                val bottom = if (last) size.height - RailEndInset.toPx() else size.height
                val dotRing = (if (now) NowDotRing else DotRing).toPx()
                rail(dotY, bottom, row.progress, showNow, rail, startDotRadius = dotRing)
                if (lesson.cancelled) {
                    drawCircle(type, DotRadius.toPx(), center, style = Stroke(RailStroke.toPx()))
                } else {
                    drawCircle(rail.under, dotRing, center)
                    drawCircle(
                        if (done) type.copy(alpha = DONE_DOT_ALPHA) else type,
                        (if (now) NowDotRadius else DotRadius).toPx(),
                        center,
                    )
                }
            },
        )
        Surface(
            Modifier
                .weight(1f)
                .padding(
                    start = ItmoTheme.spacing.related,
                    top = if (joinsPrevious) 0.dp else LessonTopGap,
                    bottom = if (joinsNext) 0.dp else LessonBottomGap,
                )
                .alpha(if (done) DONE_ALPHA else 1f)
                .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier)
                .then(if (tag != null) Modifier.testTag(tag) else Modifier),
            shape = shape,
            color = if (now) ItmoTheme.colorScheme.primary.copy(alpha = NOW_TINT_ALPHA) else Color.Transparent,
            contentColor = ItmoTheme.colorScheme.onSurface,
        ) {
            Column(
                Modifier
                    .drawBehind {
                        if (joinsNext) {
                            val inset = contentInset.toPx()
                            val thickness = 1.dp.toPx()
                            val y = size.height - thickness / 2
                            drawLine(dividerColor, Offset(inset, y), Offset(size.width - inset, y), thickness)
                        }
                    }
                    .padding(
                        start = contentInset,
                        end = contentInset,
                        top = if (joinsPrevious) contentInset else ItmoTheme.spacing.compact,
                        bottom = if (joinsNext) contentInset else ItmoTheme.spacing.compact,
                    ),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
            ) {
                LessonLines(lesson, onContainer = false)
                if (row.remaining != null) {
                    Row(
                        Modifier.padding(top = ItmoTheme.spacing.related),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
                    ) {
                        Box(
                            Modifier.weight(1f).height(BarHeight)
                                .background(ItmoTheme.colorScheme.primary.copy(alpha = TRACK_ALPHA), CircleShape),
                        ) {
                            Box(
                                Modifier.fillMaxWidth((row.elapsed ?: 0f).coerceIn(0f, 1f)).fillMaxHeight()
                                    .background(ItmoTheme.colorScheme.primary, CircleShape),
                            )
                        }
                        Text(
                            row.remaining,
                            color = ItmoTheme.colorScheme.primary,
                            style = ItmoTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (!grouped && row.overlapNote != null) {
                    Text(row.overlapNote, color = secondary(false), style = ItmoTheme.typography.bodySmall)
                }
                if (row.changeNote != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NoteIconGap),
                    ) {
                        Icon(
                            painterResource(Res.drawable.ic_history),
                            contentDescription = null,
                            Modifier.size(NoteIconSize),
                            tint = ItmoTheme.extendedColors.warning,
                        )
                        Text(row.changeNote, color = secondary(false), style = ItmoTheme.typography.bodySmall)
                    }
                }
                if (action != null) {
                    SmallButton(
                        action.label,
                        onClick = action.onClick,
                        modifier = Modifier.padding(top = ItmoTheme.spacing.related),
                        icon = action.icon,
                        tonal = !action.prominent,
                    )
                }
            }
        }
    }
}

/**
 * A line under a [LessonTimeline] that leads on (`Завтра 2 пары, с 10:00, 1404`): [icon] in the rail's column, the
 * [text] where the lessons' lines start, a chevron; the whole line is the target.
 */
@Composable
fun TimelineLink(text: String, icon: Painter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val muted = ItmoTheme.colorScheme.onSurfaceVariant
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ItmoTheme.spacing.touchTarget)
            .clip(ItmoTheme.shapes.cardContent)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(TimeColumn))
        Box(Modifier.width(RailWidth), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, Modifier.size(NoteIconSize + 2.dp), tint = muted)
        }
        Text(
            text,
            Modifier.weight(1f).padding(start = ItmoTheme.spacing.related + ItmoTheme.spacing.content),
            style = ItmoTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Icon(painterResource(Res.drawable.ic_chevron_right), contentDescription = null, tint = muted)
    }
}

/** One line of a lesson that is over: the rail runs through its small dot, in `passed` above and below. */
@Composable
private fun BriefRow(row: TimelineRow.Brief, first: Boolean, last: Boolean, tag: String?) {
    val rail = railColors()
    val muted = ItmoTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = BriefHeight)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(row.start, Modifier.widthIn(min = TimeColumn), color = muted, style = ItmoTheme.typography.bodySmall, softWrap = false)
        Box(
            Modifier.width(RailWidth).height(BriefHeight).drawBehind {
                val stroke = RailStroke.toPx()
                drawLine(rail.passed, Offset(center.x, if (first) center.y else 0f), Offset(center.x, if (last) center.y else size.height), stroke)
                drawCircle(rail.under, DotRadius.toPx(), center)
                drawCircle(row.accent.copy(alpha = DONE_DOT_ALPHA), BriefDotRadius.toPx(), center)
            },
        )
        Text(
            row.text,
            Modifier.padding(start = ItmoTheme.spacing.related + ItmoTheme.spacing.content),
            color = muted,
            style = ItmoTheme.typography.bodyMedium,
            textDecoration = if (row.cancelled) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GapRow(row: TimelineRow.Gap, showNow: Boolean) {
    val rail = railColors()
    Row(Modifier.fillMaxWidth().height(GapHeight), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(TimeColumn))
        Box(
            Modifier.width(RailWidth).fillMaxHeight().drawBehind {
                rail(0f, size.height, row.progress, showNow, rail, dashed = true)
            },
        )
        Text(
            row.label,
            Modifier.padding(start = ItmoTheme.spacing.group),
            color = ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun EndRow(row: TimelineRow.End) {
    val rail = railColors()
    val color = if (row.reached) rail.passed else rail.ahead
    Row(Modifier.fillMaxWidth().height(EndHeight), verticalAlignment = Alignment.CenterVertically) {
        Text(
            row.time,
            Modifier.widthIn(min = TimeColumn),
            color = ItmoTheme.colorScheme.onSurfaceVariant,
            style = ItmoTheme.typography.bodySmall,
            softWrap = false,
        )
        Box(
            Modifier.width(RailWidth).fillMaxHeight().drawBehind {
                val ring = EndRingRadius.toPx()
                drawLine(color, Offset(center.x, 0f), Offset(center.x, center.y - ring), RailStroke.toPx())
                drawCircle(color, ring, center, style = Stroke(RailStroke.toPx()))
            },
        )
        if (row.label != null) {
            Text(
                row.label,
                Modifier.padding(start = ItmoTheme.spacing.group),
                color = ItmoTheme.colorScheme.onSurfaceVariant,
                style = ItmoTheme.typography.labelMedium,
            )
        }
    }
}

private class RailColors(val passed: Color, val ahead: Color, val under: Color)

@Composable
private fun railColors() = RailColors(ItmoTheme.colorScheme.primary, ItmoTheme.colorScheme.outlineVariant, underSurface())

/** A rail stretch from [top] to [bottom]: elapsed up to [progress], the now marker at the split when [marker]. */
private fun DrawScope.rail(
    top: Float,
    bottom: Float,
    progress: Float,
    marker: Boolean,
    colors: RailColors,
    dashed: Boolean = false,
    startDotRadius: Float = 0f,
) {
    val x = size.width / 2
    val width = RailStroke.toPx()
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(DashOn.toPx(), DashOn.toPx())) else null
    val radius = MarkerRadius.toPx()
    // Keep the entire marker inside its row and clear of the lesson dot, including just after an overlap ends.
    val markerTop = top + startDotRadius + radius + width
    val markerBottom = bottom - radius
    val showMarker = marker && progress > 0f && progress < 1f && markerTop <= markerBottom
    val elapsed = top + (bottom - top) * progress.coerceIn(0f, 1f)
    val split = if (showMarker) elapsed.coerceIn(markerTop, markerBottom) else elapsed
    if (split > top) drawLine(colors.passed, Offset(x, top), Offset(x, split), width, pathEffect = dash)
    if (bottom > split) drawLine(colors.ahead, Offset(x, split), Offset(x, bottom), width, pathEffect = dash)
    if (showMarker) {
        drawCircle(colors.passed, radius, Offset(x, split))
        drawCircle(colors.under, MarkerHole.toPx(), Offset(x, split))
    }
}

private const val DONE_DOT_ALPHA = 0.5f
private const val NOW_TINT_ALPHA = 0.12f
private const val TRACK_ALPHA = 0.2f
private val BarHeight = 4.dp

private val TimeColumn = 48.dp
private val RailWidth = 24.dp
private val RailStroke = 2.dp
private val RailEndInset = 6.dp
private val DotY = 22.dp
private val DotRadius = 5.dp
private val DotRing = 7.dp
private val NowDotRadius = 7.dp
private val NowDotRing = 9.dp
private val MarkerRadius = 5.dp
private val MarkerHole = 2.dp
private val DashOn = 3.dp
private val GapHeight = 32.dp
private val EndHeight = 28.dp
private val BriefHeight = 32.dp
private val BriefDotRadius = 4.dp
private val EndRingRadius = 4.dp
private val LessonTopGap = 2.dp
private val LessonBottomGap = 6.dp
private val NoteIconSize = 16.dp
private val NoteIconGap = 6.dp
