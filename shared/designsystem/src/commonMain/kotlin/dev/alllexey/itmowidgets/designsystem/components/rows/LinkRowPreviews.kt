package dev.alllexey.itmowidgets.designsystem.components.rows

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.core.presentation.GroupPosition
import dev.alllexey.itmowidgets.designsystem.components.groups.GroupSurface
import dev.alllexey.itmowidgets.designsystem.components.groups.connectedGroupItem
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.core.preview.PreviewFixtures
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_link
import org.jetbrains.compose.resources.painterResource

/** Long titles wrap beside the badge and the pill; a row without an icon, inside a sheet. */
@Preview
@Composable
private fun LinkRowLongTitlePreview() = ItmoPreview {
    Column(Modifier.padding(ItmoTheme.spacing.screenMargin)) {
        LinkRow(
            PreviewFixtures.LongSubjectName,
            onClick = {},
            modifier = Modifier.connectedGroupItem(GroupPosition.First, GroupSurface.Sheet),
            icon = painterResource(Res.drawable.ic_link),
            caption = "very-long-domain-name.example.invalid",
            votes = { VotePill(-3, myVote = null, "Рейтинг -3", onVote = {}, PreviewLabels) },
        )
        LinkRow(
            PreviewFixtures.LongSubjectName,
            onClick = {},
            modifier = Modifier.connectedGroupItem(GroupPosition.Middle, GroupSurface.Sheet),
            ownBadge = "моя",
        )
        LinkRow(
            PreviewFixtures.LongSubjectName,
            onClick = {},
            modifier = Modifier.connectedGroupItem(GroupPosition.Last, GroupSurface.Sheet),
            caption = PreviewFixtures.LongPersonName,
            votes = { VotePill(0, myVote = null, "Рейтинг 0", onVote = null, PreviewLabels) },
        )
    }
}

private val PreviewLabels = VoteLabels(up = "Полезная ссылка", down = "Бесполезная ссылка")
