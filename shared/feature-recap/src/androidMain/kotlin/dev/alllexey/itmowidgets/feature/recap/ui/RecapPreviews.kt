package dev.alllexey.itmowidgets.feature.recap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapParticles
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapPhase
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapUiState

// The recap's card on Сегодня and the states over its page; the names are `<Screen>_<state>`.

internal class RecapCardStillPreview {
    @Preview(name = "still")
    @Composable
    fun RecapCard() = Card(RecapParticles.SECONDS)
}

internal class RecapCardGatheringPreview {
    @Preview(name = "gathering")
    @Composable
    fun RecapCard() = Card(seconds = .9f)
}

internal class RecapLoadingPreview {
    @Preview(name = "loading", heightDp = 700)
    @Composable
    fun Recap() = ItmoPreview { RecapScreen(RecapUiState(RecapPhase.LOADING), RecapActions(), statusBar = STATUS_BAR) }
}

internal class RecapSlowPreview {
    @Preview(name = "slow", heightDp = 700)
    @Composable
    fun Recap() = ItmoPreview { RecapScreen(RecapUiState(RecapPhase.SLOW), RecapActions(), statusBar = STATUS_BAR) }
}

internal class RecapOfflinePreview {
    @Preview(name = "offline", heightDp = 700)
    @Composable
    fun Recap() = ItmoPreview { RecapScreen(RecapUiState(RecapPhase.OFFLINE), RecapActions(), statusBar = STATUS_BAR) }
}

internal class RecapFailedPreview {
    @Preview(name = "failed", heightDp = 700)
    @Composable
    fun Recap() = ItmoPreview { RecapScreen(RecapUiState(RecapPhase.FAILED), RecapActions(), statusBar = STATUS_BAR) }
}

internal class RecapOutdatedPreview {
    @Preview(name = "outdated", heightDp = 700)
    @Composable
    fun Recap() = ItmoPreview { RecapScreen(RecapUiState(RecapPhase.OUTDATED), RecapActions(), statusBar = STATUS_BAR) }
}

@Composable
private fun Card(seconds: Float) = ItmoPreview {
    Box(Modifier.padding(ItmoTheme.spacing.screenMargin)) { RecapCardAt({ seconds }, RecapCardActions()) }
}

private val STATUS_BAR = 24.dp
