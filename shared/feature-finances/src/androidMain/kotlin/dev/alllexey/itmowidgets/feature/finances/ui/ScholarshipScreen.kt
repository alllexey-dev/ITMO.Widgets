package dev.alllexey.itmowidgets.feature.finances.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupNote
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.StaleContent
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.finances.presentation.PayoutMonth
import dev.alllexey.itmowidgets.feature.finances.presentation.PayoutRow
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipContent
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_account_balance
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_expand_more
import dev.alllexey.itmowidgets.shared.designsystem.ic_history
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
 * a Выплата unfolds its Начисления. The stored answer dims under `Обновлено 2 ч назад` when my.itmo did not answer.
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
                    ScholarshipContent.Loading -> ContentStateLoading()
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
    Column {
        if (content.assigned.isNotEmpty()) {
            SectionHeader(text(FinancesStrings.scholarship_assigned))
            ListGroup(Modifier.padding(top = ItmoTheme.spacing.related)) {
                content.assigned.forEach { card ->
                    item {
                        ListRow(
                            card.amount.asString(),
                            subtitle = card.periods.map { it.asString() }.joinToString("\n").ifEmpty { null },
                        )
                    }
                }
            }
            if (content.noPayouts) ListGroupNote(text(FinancesStrings.scholarship_no_payouts))
        }
        content.months.forEach { Month(it, actions) }
        val past = content.pastYears ?: return@Column
        val state = past.state.asString()
        ListGroup(Modifier.padding(top = ItmoTheme.spacing.content)) {
            item {
                ListRow(
                    text(CoreStrings.contract_past_years),
                    Modifier.semantics { stateDescription = state }.testTag(ScholarshipTestTags.PAST_YEARS),
                    icon = painterResource(Res.drawable.ic_history),
                    iconTone = Tone.Neutral,
                    accessory = { Chevron(past.expanded) },
                    onClick = actions.onTogglePastYears,
                )
            }
        }
        if (past.expanded) {
            past.years.forEach { year ->
                Text(
                    year.title.asString(),
                    Modifier.padding(top = ItmoTheme.spacing.content, start = ItmoTheme.spacing.related).semantics { heading() },
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.labelLarge,
                )
                year.months.forEach { Month(it, actions) }
            }
        }
    }
}

/** A month's header with its total, then its Выплаты. */
@Composable
private fun Month(month: PayoutMonth, actions: ScholarshipActions) {
    SectionHeader(month.title.asString(), Modifier.padding(top = ItmoTheme.spacing.content), count = month.total.asString())
    ListGroup(Modifier.padding(top = ItmoTheme.spacing.related)) {
        month.payouts.forEach { payout -> item { Payout(payout, actions) } }
    }
}

/**
 * A Выплата: its date and amount; a tap unfolds its Начисления under the row across its width, and a screen reader
 * hears which.
 */
@Composable
private fun Payout(payout: PayoutRow, actions: ScholarshipActions) {
    val state = payout.state.asString()
    Column {
        ListRow(
            payout.date.asString(),
            Modifier.semantics { stateDescription = state }.testTag(ScholarshipTestTags.payout(payout.id)),
            trailing = payout.amount.asString(),
            accessory = { Chevron(payout.expanded) },
            onClick = { actions.onTogglePayout(payout.id) },
        )
        if (payout.accruals.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(
                    start = ItmoTheme.spacing.cardPadding,
                    end = ItmoTheme.spacing.cardPadding,
                    bottom = ItmoTheme.spacing.content,
                ),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
            ) {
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
                        Text(accrual.amount.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Chevron(expanded: Boolean) {
    Icon(
        painterResource(Res.drawable.ic_expand_more),
        null,
        Modifier.rotate(if (expanded) 180f else 0f),
        tint = ItmoTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
