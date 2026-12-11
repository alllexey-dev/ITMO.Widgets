package dev.alllexey.itmowidgets.feature.web.domain

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.url.StrictUri

/**
 * What the app's browser may load: only the official HTTPS hosts of [ItmoSites] and ITMO.ID stay inside the app;
 * redirects never launch other apps.
 */
object ItmoWebPolicy {
    const val HOME_URL = AppRoutes.ItmoWeb.MY_ITMO_HOME
    enum class Navigation { INTERNAL, EXTERNAL, BLOCKED }

    /** ITMO.ID, where every site but the public ones signs in. */
    const val ITMO_ID_HOST = "id.itmo.ru"

    /** Every host a page may load from inside the app, lower case. */
    val hosts: Set<String> = buildSet {
        add(ITMO_ID_HOST)
        ItmoSite.entries.forEach { addAll(it.hosts) }
    }

    fun isInternal(url: String): Boolean {
        val uri = StrictUri.parse(url) ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && uri.rawUserInfo == null &&
            (uri.port == null || uri.port == 443) && uri.host?.lowercase() in hosts
    }

    /**
     * The page the browser starts at for the [url] of `AppRoutes.ItmoWeb`: the address itself while it is an
     * official page, [HOME_URL] for anything else.
     */
    fun startUrl(url: String): String =
        if (url.none { it.isWhitespace() || it == '\\' } && isInternal(url)) url else HOME_URL

    fun navigation(url: String, mainFrame: Boolean, userGesture: Boolean): Navigation {
        if (isInternal(url)) return Navigation.INTERNAL
        val uri = StrictUri.parse(url)
        return if (mainFrame && userGesture && uri?.scheme.equals("https", ignoreCase = true) &&
            uri?.host != null && uri.rawUserInfo == null) Navigation.EXTERNAL else Navigation.BLOCKED
    }
}
