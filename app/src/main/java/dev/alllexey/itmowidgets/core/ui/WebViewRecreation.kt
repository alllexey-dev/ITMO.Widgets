package dev.alllexey.itmowidgets.core.ui

import android.os.Bundle
import android.webkit.WebView
import java.util.UUID

/**
 * A sign-in WebView's back-forward list across an activity recreation (a fold or unfold, a resize, a rotation), so
 * the recreated page loads the page the user was on instead of staying blank or starting over. The restored page
 * goes through the activity's `WebViewClient` like any other, so its URL policy still applies.
 *
 * Only within the process that saved it: after process death the session cookies of a half-finished sign-in are gone,
 * the restored page would fail on the identity provider, and the caller starts afresh instead.
 */
object WebViewRecreation {

    /** Puts [webView]'s back-forward list into [outState]; nothing when there is no browser or no page yet. */
    fun save(webView: WebView?, outState: Bundle) {
        val page = webView ?: return
        val state = Bundle()
        page.saveState(state) ?: return
        state.putString(PROCESS_KEY, processId)
        outState.putBundle(STATE_KEY, state)
    }

    /**
     * Loads [webView] from the list [save] put into [savedInstanceState]. False on a fresh start, after process
     * death or with an empty list: the caller loads its first page.
     */
    fun restore(webView: WebView, savedInstanceState: Bundle?): Boolean {
        val state = savedInstanceState?.getBundle(STATE_KEY) ?: return false
        if (state.getString(PROCESS_KEY) != processId) return false
        val list = webView.restoreState(state) ?: return false
        return list.size > 0
    }

    private const val STATE_KEY = "sign_in_web_view"
    private const val PROCESS_KEY = "sign_in_web_view_process"

    /** Differs in every process, so a list saved before process death is not restored. */
    private val processId = UUID.randomUUID().toString()
}
