package dev.alllexey.itmowidgets.designsystem.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_apartment
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_github
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_itmo
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_my_itmo
import dev.alllexey.itmowidgets.shared.designsystem.ic_brand_telegram
import dev.alllexey.itmowidgets.shared.designsystem.ic_feedback
import dev.alllexey.itmowidgets.shared.designsystem.ic_group
import dev.alllexey.itmowidgets.shared.designsystem.ic_info
import dev.alllexey.itmowidgets.shared.designsystem.ic_language
import org.jetbrains.compose.resources.painterResource

/**
 * Rows whose end adapts to the width: a badge and a count, a status in words, two icon buttons before a chevron,
 * three at the row's end, and a small button beside a title with a line under it. On the narrow screen with a large
 * font the status and the actions stand under the title.
 */
@Preview
@Composable
private fun RowActionsPreview() = ItmoPreview {
    Box(Modifier.fillMaxWidth().padding(ItmoTheme.spacing.screenMargin)) {
        ListGroup {
            item {
                AdaptiveListRow(
                    "Друзья",
                    icon = painterResource(Res.drawable.ic_group),
                    iconTone = Tone.Primary,
                    badge = 1,
                    status = "12",
                    chevron = true,
                    onClick = {},
                )
            }
            item {
                AdaptiveListRow(
                    "Общежитие",
                    icon = painterResource(Res.drawable.ic_apartment),
                    iconTone = Tone.Primary,
                    status = "Заявление на рассмотрении",
                    chevron = true,
                    onClick = {},
                )
            }
            item {
                AdaptiveListRow(
                    "Сервисы ИТМО",
                    icon = painterResource(Res.drawable.ic_language),
                    chevron = true,
                    actionsInset = RowIconButtonInset,
                    onClick = {},
                ) {
                    RowIconButton(painterResource(Res.drawable.ic_brand_my_itmo), "My ITMO", onClick = {}, accent = true)
                    RowIconButton(painterResource(Res.drawable.ic_brand_itmo), "ИСУ", onClick = {}, accent = true)
                }
            }
            item {
                AdaptiveListRow(
                    "О проекте",
                    icon = painterResource(Res.drawable.ic_info),
                    actionsInset = RowIconButtonInset,
                    onClick = {},
                ) {
                    RowIconButton(painterResource(Res.drawable.ic_brand_telegram), "Канал в Telegram", onClick = {})
                    RowIconButton(painterResource(Res.drawable.ic_brand_github), "GitHub", onClick = {})
                    RowIconButton(painterResource(Res.drawable.ic_feedback), "Написать нам", onClick = {})
                }
            }
            item {
                AdaptiveListRow(
                    "Друзья",
                    subtitle = "Сервер не подключён",
                    icon = painterResource(Res.drawable.ic_group),
                    iconTone = Tone.Warning,
                ) {
                    SmallButton("Подключить", onClick = {}, tonal = true)
                }
            }
        }
    }
}
