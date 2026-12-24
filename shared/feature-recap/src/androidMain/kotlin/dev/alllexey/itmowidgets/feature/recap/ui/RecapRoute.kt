package dev.alllexey.itmowidgets.feature.recap.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapEvent
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapLoad
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapLoadError
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapViewModel
import java.io.File
import kotlin.math.roundToInt

/**
 * The recap over its view model: it owns the web view of each load, keeps the screen on and the system bars light
 * while it is open, and hands the page's files to the share sheet. [statusBar] is the bar's height, which the shell
 * leaves to this screen.
 */
@Composable
fun RecapRoute(viewModel: RecapViewModel, onClose: () -> Unit, statusBar: Dp, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Buttons of the system would lie on the page's words: it ends above them, and only goes under the gesture strip.
    val buttons = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
    val strip = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() - buttons
    SideEffect { viewModel.onBars(statusBar.value.roundToInt(), strip.coerceAtLeast(0.dp).value.roundToInt()) }
    NightWindow()
    RecapScreen(
        state = state,
        actions = RecapActions(onClose = onClose, onRetry = viewModel::retry),
        modifier = modifier,
        statusBar = statusBar,
    ) { load -> RecapWeb(load, viewModel, Modifier.fillMaxSize().padding(bottom = buttons)) }
}

/** The page of one [load]; its web view goes away with it. */
@Composable
private fun RecapWeb(load: RecapLoad, viewModel: RecapViewModel, modifier: Modifier) {
    val context = LocalContext.current
    val supported = remember { RecapBrowser.isSupported(context) }
    if (!supported) {
        LaunchedEffect(Unit) { viewModel.onLoadFailed(RecapLoadError.OUTDATED) }
        return
    }
    var made by remember { mutableStateOf<RecapBrowser?>(null) }
    AndroidView(
        factory = { RecapBrowser(it, load.url, viewModel.listener()).also { browser -> made = browser }.view },
        modifier = modifier,
        onRelease = { made?.destroy() },
    )
    val browser = made ?: return
    // Stopped and not only paused: under the share sheet the page still counts frames.
    LifecycleStartEffect(browser) {
        browser.view.onResume()
        onStopOrDispose { browser.view.onPause() }
    }
    LaunchedEffect(browser) {
        viewModel.events.collect { event ->
            when (event) {
                is RecapEvent.Send -> browser.send(event.text)
                is RecapEvent.Share -> {
                    context.share(File(event.path), event.mime)
                    viewModel.onShareOpened()
                }
            }
        }
    }
}

private fun RecapViewModel.listener() = object : RecapBrowserListener {
    override fun onMessage(text: String) = this@listener.onMessage(text)
    override fun onAddress(url: String) = this@listener.onAddress(url)
    override fun onFailed(error: RecapLoadError) = onLoadFailed(error)
    override fun onGone() = onPageGone()
}

/** Light icons on the system bars, a screen that stays on and, on a phone, upright: the page is made for that. */
@Composable
private fun NightWindow() {
    val view = LocalView.current
    val activity = LocalActivity.current
    DisposableEffect(view, activity) {
        view.keepScreenOn = true
        val undo = activity?.night()
        onDispose {
            view.keepScreenOn = false
            undo?.invoke()
        }
    }
}

private fun Activity.night(): () -> Unit {
    val bars = WindowCompat.getInsetsController(window, window.decorView)
    val status = bars.isAppearanceLightStatusBars
    val navigation = bars.isAppearanceLightNavigationBars
    val orientation = requestedOrientation
    bars.isAppearanceLightStatusBars = false
    bars.isAppearanceLightNavigationBars = false
    if (resources.configuration.smallestScreenWidthDp < TABLET_DP) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
    return {
        bars.isAppearanceLightStatusBars = status
        bars.isAppearanceLightNavigationBars = navigation
        requestedOrientation = orientation
    }
}

private fun Context.share(file: File, mime: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The grant goes with the clip: a chooser passes it on to the app the student picks.
    send.clipData = ClipData.newRawUri(null, uri)
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // Nothing on the device takes the file.
    }
}

private const val TABLET_DP = 600
