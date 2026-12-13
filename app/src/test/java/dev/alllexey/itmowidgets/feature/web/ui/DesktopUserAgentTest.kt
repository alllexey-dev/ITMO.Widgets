package dev.alllexey.itmowidgets.feature.web.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DesktopUserAgentTest {

    @Test
    fun `the desktop agent keeps WebView's Chrome version and names no phone`() {
        val webView = "Mozilla/5.0 (Linux; Android 17; 2510DPC44G Build/BP2A; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/143.0.7499.40 Mobile Safari/537.36"
        val desktop = desktopUserAgent(webView)

        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.7499.40 Safari/537.36",
            desktop,
        )
        for (mobile in listOf("Android", "Mobile", "; wv")) assertFalse(mobile, mobile in desktop)
    }
}
