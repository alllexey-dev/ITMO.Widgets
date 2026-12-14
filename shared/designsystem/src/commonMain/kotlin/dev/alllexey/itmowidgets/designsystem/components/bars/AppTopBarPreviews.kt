package dev.alllexey.itmowidgets.designsystem.components.bars

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.core.preview.PreviewFixtures
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_search
import dev.alllexey.itmowidgets.shared.designsystem.ic_share
import org.jetbrains.compose.resources.painterResource

@Preview
@Composable
private fun AppTopBarTitleOnlyPreview() = ItmoPreview {
    AppTopBar(title = "Настройки")
}

@Preview
@Composable
private fun AppTopBarLongTitlePreview() = ItmoPreview {
    AppTopBar(
        title = PreviewFixtures.LongSubjectName,
        navigation = { AppTopBarBack("Назад", onClick = {}) },
        actions = { AppTopBarAction(painterResource(Res.drawable.ic_share), "Поделиться", onClick = {}) },
    )
}

/** A back button and a text action. */
@Preview
@Composable
private fun AppTopBarScrolledPreview() = ItmoPreview {
    AppTopBar(
        title = "Занятие",
        navigation = { AppTopBarBack("Назад", onClick = {}) },
        actions = { AppTopBarTextAction("Готово", onClick = {}) },
    )
}

/** A long title and a long subtitle, each kept to one ellipsized line. */
@Preview
@Composable
private fun AppTopBarLongSubtitlePreview() = ItmoPreview {
    AppTopBar(
        title = PreviewFixtures.LongSubjectName,
        subtitle = PreviewFixtures.LongSubjectName,
        navigation = { AppTopBarBack("Назад", onClick = {}) },
        actions = { AppTopBarAction(painterResource(Res.drawable.ic_search), "Найти", onClick = {}) },
    )
}
