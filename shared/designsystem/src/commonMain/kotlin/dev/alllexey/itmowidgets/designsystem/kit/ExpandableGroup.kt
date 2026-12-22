package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.designsystem.tokens.rememberReducedMotion
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_expand_more
import org.jetbrains.compose.resources.painterResource

/** A section that unfolds into one connected group. The header stays in place and owns the toggle. */
@Composable
fun ExpandableGroup(
    title: String,
    expanded: Boolean,
    stateDescription: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    trailing: String? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
    content: ListGroupScope.() -> Unit,
) {
    ListGroup(modifier.animateExpansion()) {
        item {
            ExpansionHeader(title, expanded, stateDescription, onToggle, headerModifier, trailing, titleMaxLines)
        }
        if (expanded) content()
    }
}

/**
 * A disclosure inside a connected group, for details that belong to one row, not separate list items. The value leads,
 * as in a payment's row: [trailing] is emphasized and the title is not.
 */
@Composable
fun ExpandableRow(
    title: String,
    expanded: Boolean,
    stateDescription: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.animateExpansion()) {
        ExpansionHeader(title, expanded, stateDescription, onToggle, modifier, trailing, Int.MAX_VALUE, valueLeads = true)
        if (expanded) content()
    }
}

@Composable
private fun Modifier.animateExpansion(): Modifier =
    if (rememberReducedMotion()) this else animateContentSize(ItmoTheme.motion.scheme.defaultSpatialSpec())

@Composable
private fun ExpansionHeader(
    title: String,
    expanded: Boolean,
    state: String,
    onToggle: () -> Unit,
    modifier: Modifier,
    trailing: String?,
    titleMaxLines: Int,
    valueLeads: Boolean = false,
) {
    val turn by animateFloatAsState(
        if (expanded) 180f else 0f,
        if (rememberReducedMotion()) snap() else ItmoTheme.motion.scheme.defaultSpatialSpec(),
        label = "arrow",
    )
    ListRow(
        title,
        modifier.semantics {
            heading()
            stateDescription = state
        },
        trailing = trailing.takeUnless { valueLeads },
        accessory = {
            if (valueLeads && trailing != null) {
                Text(trailing, color = ItmoTheme.colorScheme.onSurface, style = ItmoTheme.typography.titleMedium)
            }
            Icon(
                painterResource(Res.drawable.ic_expand_more),
                contentDescription = null,
                modifier = Modifier.rotate(turn),
                tint = ItmoTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = onToggle,
        titleMaxLines = titleMaxLines,
        titleEmphasized = !valueLeads,
    )
}
