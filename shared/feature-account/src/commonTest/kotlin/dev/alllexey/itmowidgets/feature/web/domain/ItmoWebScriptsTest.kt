package dev.alllexey.itmowidgets.feature.web.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ADR 0044: the browser's own page scripts stay on listed sites and never loop. */
class ItmoWebScriptsTest {

    private val scripts = ItmoWebScripts.autoSignIn + ItmoWebScripts.desktopViewport(ItmoSite.SE.hosts)

    @Test
    fun everyScriptRunsOnlyOnHostsTheBrowserOpens() {
        for (script in scripts) {
            assertTrue(script.hosts.isNotEmpty(), script.name)
            assertTrue(ItmoWebPolicy.hosts.containsAll(script.hosts), script.name)
            assertEquals(script.hosts.map { "https://$it" }.toSet(), script.origins, script.name)
        }
    }

    @Test
    fun autoSignInCoversTheSitesThatWaitForATap() {
        assertEquals(setOf("bars.itmo.ru", "study.physics.itmo.ru"), ItmoWebScripts.autoSignIn.flatMap { it.hosts }.toSet())
    }

    @Test
    fun anAutoSignInPressesOncePerTabAndCallsNoApp() {
        for (script in ItmoWebScripts.autoSignIn) {
            assertTrue("sessionStorage.getItem(key)" in script.source, script.name)
            assertTrue("sessionStorage.setItem(key, '1')" in script.source, script.name)
            for (forbidden in listOf("fetch(", "XMLHttpRequest", "sendBeacon", "postMessage", "document.cookie")) {
                assertTrue(forbidden !in script.source, "${script.name} uses $forbidden")
            }
        }
    }

    @Test
    fun aGuardedScriptChecksItsHostFirst() {
        val guarded = ItmoWebScripts.guarded(ItmoWebScripts.autoSignIn.first())
        assertTrue(guarded.contains("['bars.itmo.ru'].indexOf(location.host) < 0) return;"))
        val desktop = ItmoWebScripts.desktopViewport(setOf("se.ifmo.ru")).source
        assertTrue(desktop.contains("['se.ifmo.ru'].indexOf(location.host) < 0) return;"))
        assertTrue(desktop.contains(ItmoWebScripts.DESKTOP_VIEWPORT))
    }
}
