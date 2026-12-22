package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.ContractCard
import dev.alllexey.itmowidgets.core.text.ContractList
import dev.alllexey.itmowidgets.core.text.PaymentRow
import dev.alllexey.itmowidgets.core.text.PaymentTone
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.buttons.TonalButton
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import org.jetbrains.compose.resources.painterResource

// The shared Договоры (`core/text/ContractCards.kt`) drawn by the kit, so `Общежитие` and `Оплата обучения` read the
// same; iOS draws them in `ItmoContracts.swift`.

/** Tags for host tests of the screens that draw [ContractSections]. */
object ContractTestTags {
    const val PAY = "contract_pay"
    const val PAST_YEARS = "contract_past_years"
}

/**
 * The current Договоры, each with its balance, `Оплатить` ([onPay]) while something is left to pay and its Платежи,
 * then `Прошлые годы`, unfolded by [onTogglePastYears], which tells a screen reader whether it is unfolded. Laid out in
 * the caller's column, whose items stand 12 dp apart (`ItmoTheme.spacing.content`).
 */
@Composable
fun ContractSections(list: ContractList, onPay: () -> Unit, onTogglePastYears: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.group)) {
        list.current.forEach { contract ->
            ListGroup { contractRows(contract, onPay) }
        }
        val past = list.pastYears ?: return@Column
        ExpandableGroup(
            title = UiText.Res(CoreStrings.contract_past_years).asString(),
            expanded = past.expanded,
            stateDescription = UiText.Res(
                if (past.expanded) CoreStrings.contract_past_years_expanded else CoreStrings.contract_past_years_collapsed,
            ).asString(),
            onToggle = onTogglePastYears,
            headerModifier = Modifier.testTag(ContractTestTags.PAST_YEARS),
            trailing = past.years.size.toString(),
        ) {
            past.years.forEach { year ->
                year.contracts.forEachIndexed { index, contract ->
                    contractRows(contract, onPay, year.title.takeIf { index == 0 })
                }
            }
        }
    }
}

/** Keep a contract and its schedule together, including in the archive. */
private fun ListGroupScope.contractRows(contract: ContractCard, onPay: () -> Unit, year: UiText? = null) {
    item {
        Column(
            Modifier.fillMaxWidth().padding(ItmoTheme.spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
        ) {
            if (year != null) {
                Text(
                    year.asString(),
                    Modifier.padding(bottom = ItmoTheme.spacing.compact).semantics { heading() },
                    style = ItmoTheme.typography.titleSmall,
                    color = ItmoTheme.colorScheme.primary,
                )
            }
            Text(contract.title.asString(), Modifier.semantics { heading() }, style = ItmoTheme.typography.titleMedium)
            Text(contract.subtitle.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
            FlowRow(
                Modifier.fillMaxWidth().padding(top = ItmoTheme.spacing.compact),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.padding(end = ItmoTheme.spacing.compact).semantics(mergeDescendants = true) {}) {
                    Text(
                        contract.balance.label.asString(),
                        color = ItmoTheme.colorScheme.onSurfaceVariant,
                        style = ItmoTheme.typography.labelLarge,
                    )
                    Text(
                        contract.balance.amount.asString(),
                        style = ItmoTheme.emphasizedTypography.titleLarge,
                        color = if (contract.balance.tone == PaymentTone.DEBT) ItmoTheme.colorScheme.error else ItmoTheme.colorScheme.onSurface,
                    )
                }
                if (contract.pay) {
                    TonalButton(onClick = onPay, modifier = Modifier.testTag(ContractTestTags.PAY)) {
                        Icon(painterResource(Res.drawable.ic_open_in_new), null, Modifier.size(ButtonIcon))
                        Text(UiText.Res(CoreStrings.contract_pay).asString(), Modifier.padding(start = ItmoTheme.spacing.related))
                    }
                }
            }
        }
    }
    if (contract.payments.isEmpty()) return
    item {
        Column(Modifier.fillMaxWidth().padding(horizontal = ItmoTheme.spacing.cardPadding)) {
            contract.payments.forEachIndexed { index, payment ->
                if (index > 0) HorizontalDivider(color = ItmoTheme.colorScheme.outlineVariant)
                Payment(payment)
            }
        }
    }
}

/** Dates and breakdown on the left, amount and settlement status aligned on the right. */
@Composable
private fun Payment(payment: PaymentRow) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = ItmoTheme.spacing.content).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
    ) {
        Column(Modifier.weight(1f)) {
            Text(payment.period, style = ItmoTheme.typography.bodyLarge)
            Text(payment.details.asString(), style = ItmoTheme.typography.bodyMedium, color = ItmoTheme.colorScheme.onSurfaceVariant)
        }
        Column(
            Modifier.widthIn(max = PaymentValueWidth),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
        ) {
            Text(payment.amount.asString(), style = ItmoTheme.typography.titleMedium, textAlign = TextAlign.End)
            payment.pill?.let { pill -> StatusPill(pill.text.asString(), tone = pill.tone.kitTone()) }
        }
    }
}

private val PaymentValueWidth = 160.dp

private fun PaymentTone.kitTone(): Tone = when (this) {
    PaymentTone.NEUTRAL -> Tone.Neutral
    PaymentTone.DONE -> Tone.Success
    PaymentTone.ATTENTION -> Tone.Warning
    PaymentTone.DEBT -> Tone.Error
}

private val ButtonIcon = 18.dp
