package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_telegram
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_vk
import dev.alllexey.itmowidgets.shared.designsystem.ic_call
import dev.alllexey.itmowidgets.shared.designsystem.ic_check
import dev.alllexey.itmowidgets.shared.designsystem.ic_link
import dev.alllexey.itmowidgets.shared.designsystem.ic_mail
import dev.alllexey.itmowidgets.shared.designsystem.ic_person_add
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * The dense row of a contact card: a filled and a tonal button in halves, a pair whose label needs the whole width
 * (stacked; a label longer than that wraps), a quiet single one, a pair that waits for an answer, and a row of links
 * as icons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Preview
@Composable
private fun CompactActionsPreview() = ItmoPreview {
    Column(
        Modifier.fillMaxWidth().padding(ItmoTheme.spacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
    ) {
        CompactButtonRow(Modifier.fillMaxWidth()) {
            CompactButton(onClick = {}) { Label("В друзья", Res.drawable.ic_person_add) }
            CompactButton(onClick = {}, filled = false) { Label("Написать", Res.drawable.ic_brand_telegram) }
        }
        CompactButtonRow(Modifier.fillMaxWidth()) {
            CompactButton(onClick = {}) { Label("Написать отзыв о преподавателе") }
            CompactButton(onClick = {}, filled = false) { Label("Отменить заявку в друзья") }
        }
        CompactButtonRow(Modifier.fillMaxWidth()) {
            CompactButton(onClick = {}, filled = false) { Label("В друзьях", Res.drawable.ic_check) }
        }
        CompactButtonRow(Modifier.fillMaxWidth()) {
            CompactButton(onClick = {}, enabled = false) { Label("Принять", Res.drawable.ic_check) }
            CompactButton(onClick = {}, filled = false, enabled = false) { Label("Отклонить") }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            val links = listOf(
                "Telegram" to Res.drawable.ic_brand_telegram,
                "Почта" to Res.drawable.ic_mail,
                "Телефон" to Res.drawable.ic_call,
                "ВКонтакте" to Res.drawable.ic_brand_vk,
                "Сайт" to Res.drawable.ic_link,
            )
            links.forEach { (label, icon) -> IconTileButton(painterResource(icon), label, onClick = {}) }
        }
    }
}

@Composable
private fun Label(text: String, icon: DrawableResource? = null) {
    if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(CompactButtonIconSize))
    Text(text)
}
