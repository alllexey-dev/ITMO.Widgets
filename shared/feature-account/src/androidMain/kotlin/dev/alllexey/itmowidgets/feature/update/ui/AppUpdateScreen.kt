package dev.alllexey.itmowidgets.feature.update.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.alllexey.itmowidgets.designsystem.components.bars.AppTopBarAction
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.contentColumn
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.update.presentation.AppUpdateUiState
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.app_update_later
import dev.alllexey.itmowidgets.shared.compose.strings.app_update_skip
import dev.alllexey.itmowidgets.shared.compose.strings.app_update_title
import dev.alllexey.itmowidgets.shared.compose.strings.app_update_unsupported_description
import dev.alllexey.itmowidgets.shared.compose.strings.app_update_unsupported_title
import dev.alllexey.itmowidgets.shared.compose.strings.app_update_versions
import dev.alllexey.itmowidgets.shared.compose.strings.common_close
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.designsystem.ic_download
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes

/** Tags a test or a host looks the update offer up by; named after the view ids of the XML screen. */
object AppUpdateTestTags {
    const val CLOSE = "app_update_close"
    const val TITLE = "app_update_title"
    const val VERSIONS = "app_update_versions"
    const val DESCRIPTION = "app_update_description"
    const val NOTE = "app_update_note"
    const val UPDATE = "app_update_update"
    const val LATER = "app_update_later"
    const val SKIP = "app_update_skip"
}

/**
 * The update offer keeps its actions in reach while long release notes scroll. In a short window or with large
 * text the actions scroll too. An unsupported build has nowhere to skip to, so it only offers the reminder.
 * [copy] words the reason and the update button for the place the build is updated from.
 */
@Composable
fun AppUpdateScreen(
    state: AppUpdateUiState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onClose: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    copy: AppUpdateCopy = AppUpdateCopy.Download,
) {
    Box(modifier.fillMaxSize().background(ItmoTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxSize()) {
            // The XML button had a fixed 48 dp box; the kit action keeps 48 dp as a minimum at any font scale.
            AppTopBarAction(
                icon = painterResource(KitRes.drawable.ic_close),
                label = stringResource(Res.string.common_close),
                onClick = onClose,
                modifier = Modifier.padding(start = ItmoTheme.spacing.compact, top = ItmoTheme.spacing.related)
                    .testTag(AppUpdateTestTags.CLOSE),
            )
            val spacing = ItmoTheme.spacing
            BoxWithConstraints(Modifier.weight(1f).contentColumn().padding(horizontal = spacing.section)) {
                // Three actions, their gaps and room for at least as much readable text above them.
                val pinActions = maxHeight >= spacing.touchTarget * 8 && LocalDensity.current.fontScale <= 1.5f
                val scroll = rememberScrollState()
                Column(
                    Modifier.fillMaxSize().then(if (pinActions) Modifier else Modifier.verticalScroll(scroll)),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(
                        if (pinActions) Modifier.weight(1f, fill = false).verticalScroll(scroll) else Modifier,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppUpdateDetails(state, copy)
                    }
                    AppUpdateActions(state, copy, onUpdate, onLater, onSkip)
                }
            }
        }
        ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun AppUpdateDetails(state: AppUpdateUiState, copy: AppUpdateCopy) {
    val type = ItmoTheme.typography
    val colors = ItmoTheme.colorScheme
    val spacing = ItmoTheme.spacing
    Icon(
        painterResource(KitRes.drawable.ic_download),
        contentDescription = null,
        modifier = Modifier.size(spacing.stateIcon),
        tint = colors.primary,
    )
    Text(
        stringResource(if (state.unsupported) Res.string.app_update_unsupported_title else Res.string.app_update_title),
        Modifier.padding(top = spacing.content).testTag(AppUpdateTestTags.TITLE).semantics { heading() },
        color = colors.onSurface,
        style = type.headlineSmall,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(Res.string.app_update_versions, state.installed, state.latest),
        Modifier.padding(top = spacing.related).testTag(AppUpdateTestTags.VERSIONS),
        color = colors.primary,
        style = type.titleMedium,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(if (state.unsupported) Res.string.app_update_unsupported_description else copy.description),
        Modifier.padding(top = spacing.content).testTag(AppUpdateTestTags.DESCRIPTION),
        color = colors.onSurfaceVariant,
        style = type.bodyMedium,
        textAlign = TextAlign.Center,
    )
    if (copy.showsNote && state.note.isNotBlank()) {
        Text(
            state.note,
            Modifier.fillMaxWidth().padding(top = spacing.group).testTag(AppUpdateTestTags.NOTE),
            color = colors.onSurface,
            style = type.bodyMedium,
        )
    }
}

@Composable
private fun AppUpdateActions(
    state: AppUpdateUiState,
    copy: AppUpdateCopy,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    Spacer(Modifier.height(ItmoTheme.spacing.group))
    ProgressButton(
        stringResource(copy.action),
        onUpdate,
        Modifier.fillMaxWidth().testTag(AppUpdateTestTags.UPDATE),
    )
    Spacer(Modifier.height(ItmoTheme.spacing.compact))
    ProgressButton(
        stringResource(Res.string.app_update_later),
        onLater,
        Modifier.fillMaxWidth().testTag(AppUpdateTestTags.LATER),
        style = ProgressButtonStyle.Tonal,
    )
    if (!state.unsupported) {
        ProgressButton(
            stringResource(Res.string.app_update_skip),
            onSkip,
            Modifier.fillMaxWidth().testTag(AppUpdateTestTags.SKIP),
            style = ProgressButtonStyle.Text,
        )
    }
    Spacer(Modifier.height(ItmoTheme.spacing.group))
}
