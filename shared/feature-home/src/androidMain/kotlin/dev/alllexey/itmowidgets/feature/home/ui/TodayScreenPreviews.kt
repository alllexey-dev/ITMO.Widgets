package dev.alllexey.itmowidgets.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.home.presentation.TodayRefresh
import dev.alllexey.itmowidgets.feature.home.presentation.TodayUiState
import dev.alllexey.itmowidgets.feature.home.ui.preview.TodaySamples

// Сегодня at the moments of the design lab's axes; the names are `TodayScreen_<moment>`.

@Composable
private fun TodayPreview(state: TodayUiState, firstItem: Int = 0) = ItmoPreview {
    Box(Modifier.background(ItmoTheme.colorScheme.background)) {
        TodayScreen(state, TodayActions(), listState = rememberLazyListState(initialFirstVisibleItemIndex = firstItem))
    }
}

internal class TodayScreenNowPreview {
    @Preview(name = "now")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.at("12:22"))
}

internal class TodayScreenOverlapPreview {
    @Preview(name = "overlap", heightDp = 360)
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.Overlap)
}

internal class TodayScreenFeedPreview {
    @Preview(name = "feed")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.Feed)
}

/** The feed from `Нужно сделать` on: the hero, the rest's title and the rest are above. */
internal class TodayScreenFeedEndPreview {
    @Preview(name = "feedEnd")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.Feed, firstItem = 3)
}

internal class TodayScreenFreeFeedPreview {
    @Preview(name = "freeFeed")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.FreeFeed)
}

internal class TodayScreenMorningPreview {
    @Preview(name = "morning")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.at("08:05"))
}

internal class TodayScreenGapPreview {
    @Preview(name = "gap")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.at("13:40"))
}

internal class TodayScreenOnlinePreview {
    @Preview(name = "online")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.at("15:30"))
}

internal class TodayScreenLongRoomPreview {
    @Preview(name = "longRoom")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.LongRoom)
}

internal class TodayScreenEveningPreview {
    @Preview(name = "evening")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.at("19:40", todos = listOf(TodaySamples.BarsTodo)))
}

internal class TodayScreenStalePreview {
    @Preview(name = "stale")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.at("10:30", refresh = TodayRefresh.Failed(AppError.Network)))
}

internal class TodayScreenEmptyPreview {
    @Preview(name = "empty")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.Empty)
}

internal class TodayScreenErrorPreview {
    @Preview(name = "error")
    @Composable
    fun TodayScreen() = TodayPreview(TodaySamples.Failed)
}
