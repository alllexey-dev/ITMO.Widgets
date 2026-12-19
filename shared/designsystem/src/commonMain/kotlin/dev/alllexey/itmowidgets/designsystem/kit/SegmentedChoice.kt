package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_check
import org.jetbrains.compose.resources.painterResource

/**
 * The one choice pattern for two to four short [options] and in-screen tabs (`Моё` / `Запись`, `Баллы` / `Пары` /
 * `Материалы`): Material 3 Expressive's connected button group of toggle buttons at equal widths, a check on the
 * selected one while up to three options leave room for it. A selection is always made; [onSelect] gets the index of
 * a newly chosen option. [enabled] false shows a choice that cannot change now; [testTags] tag the options in order.
 * [fitLabels] keeps tab labels readable on a narrow screen: drop the check and share the space by label width,
 * scrolling only when even that does not fit. The widths do not depend on selection, so swiping never shifts
 * the targets. Filters are chips, longer choices a list or a sheet.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedChoice(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTags: List<String> = emptyList(),
    fitLabels: Boolean = false,
) {
    require(options.size in 2..MAX_OPTIONS) { "A segmented choice holds 2..$MAX_OPTIONS options, got ${options.size}" }
    require(selectedIndex in options.indices) { "selectedIndex $selectedIndex is outside ${options.indices}" }
    if (!fitLabels) {
        Choices(options, selectedIndex, onSelect, modifier, enabled, testTags)
        return
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val style = ItmoTheme.typography.labelLarge
        val minimum = ItmoTheme.spacing.touchTarget
        val density = LocalDensity.current
        val widths = remember(options, measurer, style, minimum, density) {
            with(density) {
                options.map { label ->
                    val text = measurer.measure(label, style, softWrap = false).size.width
                    maxOf(minimum.roundToPx(), text + 2 * LabelPadding.roundToPx())
                }
            }
        }
        val gap = with(density) { ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx() }
        val budget = constraints.maxWidth - gap * options.lastIndex
        val check = with(density) { if (options.size <= CHECK_MAX_OPTIONS) (CheckSize + CheckGap).roundToPx() else 0 }
        val fits = widths.max() + check <= budget / options.size
        val scroll = widths.sum() > budget
        val target = if (scroll) remember { BringIntoViewRequester() } else null
        if (target != null) {
            LaunchedEffect(target, selectedIndex, budget, widths) { target.bringIntoView() }
        }
        Choices(
            options, selectedIndex, onSelect,
            if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
            enabled, testTags,
            widths = widths.takeUnless { fits },
            target = target,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Choices(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    testTags: List<String>,
    widths: List<Int>? = null,
    target: BringIntoViewRequester? = null,
) {
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, label ->
            val checked = index == selectedIndex
            val size = when {
                target == null -> Modifier.weight(widths?.get(index)?.toFloat() ?: 1f)
                checked -> Modifier.bringIntoViewRequester(target)
                else -> Modifier
            }
            ToggleButton(
                checked = checked,
                onCheckedChange = { if (!checked) onSelect(index) },
                // A single choice: TalkBack reads a radio button and its selection.
                modifier = size.then(testTags.getOrNull(index)?.let { Modifier.testTag(it) } ?: Modifier).semantics {
                    role = Role.RadioButton
                    selected = checked
                },
                enabled = enabled,
                shapes = connectedShapes(index, options.lastIndex),
                contentPadding = PaddingValues(horizontal = LabelPadding),
            ) {
                if (checked && widths == null && options.size <= CHECK_MAX_OPTIONS) {
                    Icon(
                        painterResource(Res.drawable.ic_check),
                        contentDescription = null,
                        Modifier.padding(end = CheckGap).size(CheckSize),
                    )
                }
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun connectedShapes(index: Int, lastIndex: Int): ToggleButtonShapes = when (index) {
    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

/** More options than this need chips, a list or a sheet. */
private const val MAX_OPTIONS = 4

/** Four labels do not fit with the check. */
private const val CHECK_MAX_OPTIONS = 3

private val LabelPadding = 8.dp
private val CheckSize = 18.dp
private val CheckGap = 6.dp
