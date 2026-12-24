package dev.alllexey.itmowidgets.feature.recap.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapLoadError
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapMessage
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapMessages
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Fetches the page's files into the web view's cache while the card is on the screen: a web view without a window opens
 * [url], a part of the page that only loads, and goes away when it says so. Null for nothing to fetch.
 */
@Composable
fun RecapAhead(url: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        delay(REST)
        if (RecapBrowser.isSupported(context)) fetch(context, url)
        done()
    }
}

private suspend fun fetch(context: Context, url: String) {
    val over = CompletableDeferred<Unit>()
    val browser = RecapBrowser(
        context,
        url,
        object : RecapBrowserListener {
            override fun onMessage(text: String) {
                if (RecapMessages.parse(text) == RecapMessage.Ahead) over.complete(Unit)
            }

            override fun onFailed(error: RecapLoadError) {
                over.complete(Unit)
            }

            override fun onGone() {
                over.complete(Unit)
            }
        },
    )
    try {
        withTimeoutOrNull(LIMIT) { over.await() }
    } finally {
        browser.destroy()
    }
}

/** The first web view of a run starts on the main thread: not right after the card's animation. */
private val REST = 1.seconds
private val LIMIT = 60.seconds
