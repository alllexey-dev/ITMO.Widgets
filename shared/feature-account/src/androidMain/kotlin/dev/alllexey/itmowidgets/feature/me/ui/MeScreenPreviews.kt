package dev.alllexey.itmowidgets.feature.me.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.feature.me.presentation.MeUiState
import dev.alllexey.itmowidgets.feature.me.ui.preview.MeSamples

/*
 * The harness names a baseline `<function>_<@Preview name>`, and the baselines are named `MeScreen_<state>` and
 * show a debug build, so the developer tools row shows. Each state therefore is a function called `MeScreen` in a
 * holder class of its own; the scanner instantiates each holder by reflection.
 */

@Composable
private fun MePreview(state: MeUiState) = ItmoPreview {
    MeScreen(state, showDebugTools = true, actions = MeActions())
}

internal class MeScreenRequestsPreview {
    @Preview(name = "requests", heightDp = 1000)
    @Composable
    fun MeScreen() = MePreview(MeSamples.state(connection = "on", requests = "yes"))
}

internal class MeScreenNoRequestsPreview {
    @Preview(name = "no-requests", heightDp = 1000)
    @Composable
    fun MeScreen() = MePreview(MeSamples.state(connection = "on", requests = "no"))
}

internal class MeScreenNotConnectedPreview {
    @Preview(name = "not-connected", heightDp = 1000)
    @Composable
    fun MeScreen() = MePreview(MeSamples.state(connection = "off"))
}

internal class MeScreenUniversityPreview {
    @Preview(name = "university", heightDp = 1100)
    @Composable
    fun MeScreen() = MePreview(MeSamples.university)
}

internal class MeScreenLongNamePreview {
    @Preview(name = "long-name", heightDp = 1100)
    @Composable
    fun MeScreen() = MePreview(MeSamples.longName)
}

/** Everything at once; its narrow captures (320 dp, font 1.3) show the rows' buttons under their names. */
internal class MeScreenFullPreview {
    @Preview(name = "full", heightDp = 1200)
    @Composable
    fun MeScreen() = MePreview(MeSamples.full)
}

internal class IsuHubScreenPreview {
    @Preview(name = "default")
    @Composable
    fun IsuHubScreen() = ItmoPreview { IsuHubScreen(IsuHubActions()) }
}
