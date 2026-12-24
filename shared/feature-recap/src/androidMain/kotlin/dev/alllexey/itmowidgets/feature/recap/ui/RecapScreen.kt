package dev.alllexey.itmowidgets.feature.recap.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapLoad
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapParticles
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapPhase
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.feature.recap.RecapStrings
import org.jetbrains.compose.resources.painterResource

/** Test tags of [RecapScreen]. */
object RecapTestTags {
    const val SCREEN = "recap:screen"
    const val COVER = "recap:cover"
    const val CLOSE = "recap:close"
    const val RETRY = "recap:retry"
}

data class RecapActions(val onClose: () -> Unit = {}, val onRetry: () -> Unit = {})

/**
 * The recap on the whole window: the page ([web]) under a cover of its own night colour until it is drawn, and the
 * close button in the gap the page leaves between its progress line and its title, [statusBar] below the top.
 */
@Composable
fun RecapScreen(
    state: RecapUiState,
    actions: RecapActions,
    modifier: Modifier = Modifier,
    statusBar: Dp = 0.dp,
    web: @Composable (RecapLoad) -> Unit = {},
) {
    // The page is dark in both themes of the app.
    ItmoTheme(dark = true) {
        Box(modifier.fillMaxSize().background(rgb(RecapParticles.NIGHT)).testTag(RecapTestTags.SCREEN)) {
            state.load?.let { load -> key(load.attempt) { web(load) } }
            // Over the page and not instead of it: a web view that is not drawn does not draw its first page either.
            AnimatedVisibility(
                visible = state.phase != RecapPhase.SHOWN,
                enter = EnterTransition.None,
                exit = fadeOut(tween(FADE_MILLIS)),
            ) {
                Box(Modifier.fillMaxSize().background(rgb(RecapParticles.NIGHT)).testTag(RecapTestTags.COVER)) {
                    Cover(state.phase, actions.onRetry)
                }
            }
            Close(actions.onClose, statusBar)
        }
    }
}

@Composable
private fun Cover(phase: RecapPhase, onRetry: () -> Unit) {
    val title = when (phase) {
        RecapPhase.OPENING, RecapPhase.SHOWN -> return
        RecapPhase.LOADING -> return ContentStateLoading()
        RecapPhase.SLOW -> UiText.Res(RecapStrings.recap_slow)
        RecapPhase.OFFLINE -> AppError.Network.toUiText()
        RecapPhase.FAILED -> UiText.Res(CoreStrings.common_load_error_title)
        RecapPhase.OUTDATED -> UiText.Res(RecapStrings.recap_outdated)
    }
    ContentState(
        title = title.asString(),
        action = ContentStateAction(
            UiText.Res(CoreStrings.common_retry).asString(),
            onRetry,
            modifier = Modifier.testTag(RecapTestTags.RETRY),
        ),
    )
}

@Composable
private fun BoxScope.Close(onClose: () -> Unit, statusBar: Dp) {
    IconButton(
        onClose,
        Modifier
            .align(Alignment.TopEnd)
            .offset(y = statusBar + CloseTop)
            .padding(horizontal = ItmoTheme.spacing.content)
            .testTag(RecapTestTags.CLOSE),
    ) {
        Icon(
            painterResource(Res.drawable.ic_close),
            UiText.Res(CoreStrings.common_close).asString(),
            tint = Color.White.copy(alpha = QUIET),
        )
    }
}

/** The page's progress line ends 15 dp under the status bar and its title starts 54 to 64 dp under it. */
private val CloseTop = 14.dp
private const val FADE_MILLIS = 450
private const val QUIET = .8f
