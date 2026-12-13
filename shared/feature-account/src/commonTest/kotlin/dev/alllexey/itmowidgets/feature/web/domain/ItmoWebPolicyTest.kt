package dev.alllexey.itmowidgets.feature.web.domain

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.url.StrictUri
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItmoWebPolicyTest {
    @Test fun onlyOfficialHTTPSOriginsAreEmbedded() {
        for (url in listOf("https://my.itmo.ru/", "https://my.itmo.ru:443/login?redirect=/",
            "https://id.itmo.ru/auth/realms/itmo", "HTTPS://MY.ITMO.RU/", "https://isu.ifmo.ru/pls/apex/f?p=2143:1",
            "https://bars.itmo.ru/", "https://helpdesk.itmo.ru/plugins/servlet/oauth/auth",
            "https://sso.tuxedo.se.ifmo.ru/realms/Newdex/protocol/openid-connect/auth")) {
            assertTrue(ItmoWebPolicy.isInternal(url), url)
            assertEquals(ItmoWebPolicy.Navigation.INTERNAL, ItmoWebPolicy.navigation(url, true, false))
        }
        for (url in listOf("http://my.itmo.ru/", "https://my.itmo.ru.evil.invalid/", "https://evilmy.itmo.ru/",
            "https://my.itmo.ru@evil.invalid/", "https://user@my.itmo.ru/", "https://my.itmo.ru:8443/",
            "https://my.itmo.ru./", "https://my%2eitmo.ru/", "//my.itmo.ru/", "file:///etc/passwd",
            "content://my.itmo.ru/", "javascript:alert(1)", "data:text/html,test", "intent://my.itmo.ru/",
            "https://my.itmo.ru\\@evil.invalid", "not a URL", "https://itmo.ru/", "https://evil.tuxedo.se.ifmo.ru/",
            "https://isu.ifmo.ru.evil.invalid/", "http://isu.ifmo.ru/")) {
            assertFalse(ItmoWebPolicy.isInternal(url), url)
            assertEquals(ItmoWebPolicy.Navigation.BLOCKED, ItmoWebPolicy.navigation(url, true, false), url)
        }
    }

    @Test fun externalLinksRequireAnExplicitMainFrameHTTPSGesture() {
        val url = "https://example.invalid/"
        assertEquals(ItmoWebPolicy.Navigation.EXTERNAL, ItmoWebPolicy.navigation(url, true, true))
        assertEquals(ItmoWebPolicy.Navigation.BLOCKED, ItmoWebPolicy.navigation(url, false, true))
        assertEquals(ItmoWebPolicy.Navigation.BLOCKED, ItmoWebPolicy.navigation(url, true, false))
        for (blocked in listOf("http://example.invalid", "intent://example.invalid", "https://secret@example.invalid")) {
            assertEquals(ItmoWebPolicy.Navigation.BLOCKED, ItmoWebPolicy.navigation(blocked, true, true))
        }
    }

    @Test fun theBrowserStartsAtAnOfficialPageOrAtTheHomePage() {
        assertEquals("https://my.itmo.ru/", ItmoWebPolicy.startUrl("https://my.itmo.ru/"))
        assertEquals("https://my.itmo.ru/services/dormitories", AppRoutes.ItmoWeb.myItmo("/services/dormitories").url)
        assertEquals("https://isu.ifmo.ru/pls/apex/f?p=2156:6", ItmoWebPolicy.startUrl("https://isu.ifmo.ru/pls/apex/f?p=2156:6"))
        for (path in listOf("services", "@evil.invalid/", ".evil.invalid/", ":8443/", "/a\\b", "/a b")) {
            assertEquals("https://my.itmo.ru/", ItmoWebPolicy.startUrl(AppRoutes.ItmoWeb.myItmo(path).url), path)
        }
        for (url in listOf("", "/", "https://example.invalid/", "http://my.itmo.ru/", "javascript:alert(1)")) {
            assertEquals("https://my.itmo.ru/", ItmoWebPolicy.startUrl(url), url)
        }
    }

    @Test fun everySiteStartsAtOneOfItsOwnHostsAndIsListedOnce() {
        for (site in ItmoSite.entries) {
            assertEquals(site.url, ItmoWebPolicy.startUrl(site.url), site.id)
            assertEquals(site, ItmoSites.of(StrictUri.parse(site.url)?.host), site.id)
            assertTrue(site.hosts.all { it == it.lowercase() && it in ItmoWebPolicy.hosts }, site.id)
        }
        val siteHosts = ItmoSite.entries.flatMap { it.hosts }
        assertEquals(siteHosts.size, siteHosts.toSet().size)
        assertEquals(ItmoSite.entries.size, ItmoSite.entries.map { it.id }.toSet().size)
        val listed = ItmoSites.cards + ItmoSites.more(vtStudent = true)
        assertEquals(ItmoSite.entries.toSet(), listed.toSet())
        assertEquals(listed.size, listed.toSet().size)
        assertEquals(null, ItmoSites.of("id.itmo.ru"))
        assertEquals(ItmoSite.ISU, ItmoSites.of("ISU.itmo.ru"))
    }

    @Test fun theHostsAreTheSitesOnesAndItmoIdWhoeverTheUserIs() {
        assertEquals(
            setOf(
                "id.itmo.ru", "my.itmo.ru", "isu.ifmo.ru", "isu.itmo.ru", "bars.itmo.ru", "helpdesk.itmo.ru",
                "se.ifmo.ru", "spa.tuxedo.se.ifmo.ru", "lms.tuxedo.se.ifmo.ru", "sso.tuxedo.se.ifmo.ru", "api.tuxedo.se.ifmo.ru",
                "study.physics.itmo.ru",
            ),
            ItmoWebPolicy.hosts,
        )
        // The VT department's sites are hidden from the hub of other faculties, not from the browser.
        for (site in listOf(ItmoSite.SE, ItmoSite.SE_LMS)) {
            assertFalse(site in ItmoSites.more(vtStudent = false), site.id)
            assertTrue(ItmoWebPolicy.isInternal(site.url), site.id)
        }
        // Sites the hub no longer lists are not embedded either.
        for (url in listOf("https://lms.itmo.ru/", "https://voting.itmo.ru/", "https://student.itmo.ru/ru", "https://lib.itmo.ru/")) {
            assertFalse(ItmoWebPolicy.isInternal(url), url)
            assertEquals(ItmoWebPolicy.HOME_URL, ItmoWebPolicy.startUrl(url), url)
        }
    }
}
