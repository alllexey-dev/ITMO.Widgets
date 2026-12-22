package dev.alllexey.itmowidgets.feature.finances.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.kit.ExpandableGroup
import dev.alllexey.itmowidgets.designsystem.kit.ExpandableRow
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.StaleContent
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.finances.presentation.PayoutMonth
import dev.alllexey.itmowidgets.feature.finances.presentation.PayoutRow
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipContent
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_account_balance
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import org.jetbrains.compose.resources.painterResource

/** What the scholarship screen asks of its route. */
data class ScholarshipActions(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    /** Unfolds or folds a Выплата's Начисления, by its `PayoutRow.id`. */
    val onTogglePayout: (String) -> Unit = {},
    val onTogglePastYears: () -> Unit = {},
)

/** Tags for host tests. */
object ScholarshipTestTags {
    const val PAST_YEARS = "scholarship_past_years"

    /** A Выплата's row, by its id (`2026-10-26`). */
    fun payout(id: String) = "scholarship_payout_$id"
}

/**
 * `Стипендия` (docs/features/finances.md#scholarship): the assigned scholarships with their periods, then the
 * Выплаты of the shown academic year by month with each month's total, earlier years under `Прошлые годы`; a tap on
 * a Выплата unfolds its Начисления. The stored answer appears under `Обновлено 2 ч назад` when my.itmo did not answer.
 * Stateless; [ScholarshipRoute] feeds it.
 */
@Composable
fun ScholarshipScreen(state: ScholarshipUiState, actions: ScholarshipActions, modifier: Modifier = Modifier) {
    ItmoDetailScreen(
        title = text(FinancesStrings.scholarship_title),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
    ) { padding ->
        AppRefreshBox(refreshing = state.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                    start = ItmoTheme.spacing.screenMargin,
                    end = ItmoTheme.spacing.screenMargin,
                    top = ItmoTheme.spacing.related,
                    bottom = ItmoTheme.spacing.section,
                ),
            ) {
                when (val content = state.content) {
                    ScholarshipContent.Loading -> Skeleton(SkeletonStyle.Cards, padding = 0.dp)
                    is ScholarshipContent.Failed -> ContentState(
                        text(CoreStrings.common_load_error_title),
                        icon = painterResource(Res.drawable.ic_error),
                        description = content.text.asString(),
                        action = ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
                    )
                    ScholarshipContent.Empty -> ContentState(
                        text(FinancesStrings.scholarship_none_title),
                        icon = painterResource(Res.drawable.ic_account_balance),
                        description = text(FinancesStrings.scholarship_none_text),
                    )
                    is ScholarshipContent.Shown -> {
                        val stale = state.stale
                        if (stale != null) {
                            StaleContent(stale.asString()) { Shown(content, actions) }
                        } else {
                            Shown(content, actions)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Shown(content: ScholarshipContent.Shown, actions: ScholarshipActions) {
    Column(verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.group)) {
        if (content.assigned.isNotEmpty()) Assignments(content)
        if (content.months.isNotEmpty()) ListGroup {
            content.months.forEach { month ->
                item {
                    Column {
                        // A single payout already names the month and gives the total.
                        if (month.payouts.size > 1) MonthHeading(month)
                        month.payouts.forEach { Payout(it, actions) }
                    }
                }
            }
        }
        val past = content.pastYears ?: return@Column
        ExpandableGroup(
            title = text(CoreStrings.contract_past_years),
            expanded = past.expanded,
            stateDescription = past.state.asString(),
            onToggle = actions.onTogglePastYears,
            headerModifier = Modifier.testTag(ScholarshipTestTags.PAST_YEARS),
            trailing = past.years.size.toString(),
        ) {
            past.years.forEach { year ->
                year.months.forEachIndexed { index, month ->
                    item {
                        Column {
                            if (index == 0) {
                                Text(
                                    year.title.asString(),
                                    Modifier
                                        .padding(horizontal = ItmoTheme.spacing.cardPadding)
                                        .padding(top = ItmoTheme.spacing.cardPadding)
                                        .semantics { heading() },
                                    color = ItmoTheme.colorScheme.primary,
                                    style = ItmoTheme.typography.titleSmall,
                                )
                            }
                            if (month.payouts.size > 1) MonthHeading(month, archived = true)
                            month.payouts.forEach { Payout(it, actions) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Assignments(content: ScholarshipContent.Shown) {
    Column(verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content)) {
        SectionHeader(text(FinancesStrings.scholarship_assigned))
        ListGroup {
            content.assigned.forEach { card ->
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(ItmoTheme.spacing.cardPadding).semantics(mergeDescendants = true) {},
                        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
                    ) {
                        Text(card.amount.asString(), style = ItmoTheme.emphasizedTypography.titleLarge)
                        card.periods.forEach { period ->
                            Text(period.asString(), style = ItmoTheme.typography.bodyMedium, color = ItmoTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (content.noPayouts) ListGroupNote(text(FinancesStrings.scholarship_no_payouts))
    }
}

/** A single payment already gives the month's total. Only repeat the amount when it is a sum. */
@Composable
private fun MonthHeading(month: PayoutMonth, archived: Boolean = false) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = ItmoTheme.spacing.cardPadding, vertical = ItmoTheme.spacing.compact)
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        Text(
            month.title.asString(),
            Modifier.weight(1f),
            style = ItmoTheme.typography.titleSmall,
            color = if (archived) ItmoTheme.colorScheme.onSurfaceVariant else ItmoTheme.colorScheme.primary,
        )
        if (month.payouts.size > 1) Text(month.total.asString(), style = ItmoTheme.typography.titleSmall)
    }
}

@Composable
private fun Payout(payout: PayoutRow, actions: ScholarshipActions) {
    ExpandableRow(
        title = payout.date.asString(),
        expanded = payout.expanded,
        stateDescription = payout.state.asString(),
        onToggle = { actions.onTogglePayout(payout.id) },
        modifier = Modifier.testTag(ScholarshipTestTags.payout(payout.id)),
        trailing = payout.amount.asString(),
    ) {
        if (payout.accruals.isEmpty()) return@ExpandableRow
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ItmoTheme.spacing.cardPadding).padding(bottom = ItmoTheme.spacing.content),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
        ) {
            HorizontalDivider(color = ItmoTheme.colorScheme.outlineVariant)
            payout.accruals.forEach { accrual ->
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
                ) {
                    Text(
                        accrual.name.asString(),
                        Modifier.weight(1f),
                        color = ItmoTheme.colorScheme.onSurfaceVariant,
                        style = ItmoTheme.typography.bodyMedium,
                    )
                    Text(accrual.amount.asString(), style = ItmoTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
