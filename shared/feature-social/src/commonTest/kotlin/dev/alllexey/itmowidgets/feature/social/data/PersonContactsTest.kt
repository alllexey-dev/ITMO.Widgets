package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The value shapes of the My ITMO directory surveys (issue #612; 2026-12-07 for profile links in the site field),
 * with synthetic values only.
 */
class PersonContactsTest {

    private fun assertContact(alias: String, value: String, kind: ContactKind, shown: String, url: String?) =
        assertEquals(PersonContact(kind, alias, shown, url), personContact(alias, value), "$alias: $value")

    @Test
    fun mailAndPhonesOpenAsTheyAre() {
        assertContact("email", "test@example.test", ContactKind.EMAIL, "test@example.test", "mailto:test@example.test")
        assertContact("phone", "+7(812)0000000", ContactKind.PHONE, "+7(812)000-00-00", "tel:+78120000000")
        assertContact("phone", "+70000000000", ContactKind.PHONE, "+7(000)000-00-00", "tel:+70000000000")
        assertContact("phone", "+7812 0000000", ContactKind.PHONE, "+7(812)000-00-00", "tel:+78120000000")
        assertContact("phone", "8 (921) 000-00-00", ContactKind.PHONE, "+7(921)000-00-00", "tel:+79210000000")
        assertContact("phone", "0000000", ContactKind.PHONE, "0000000", "tel:0000000")
        assertContact("vkontakte", "test.test@example.test", ContactKind.EMAIL, "test.test@example.test", "mailto:test.test@example.test")
        assertContact("email", "not a mail", ContactKind.EMAIL, "not a mail", null)
    }

    @Test
    fun sitesWithoutASchemeGetHttps() {
        assertContact("web", "github.com/test", ContactKind.WEB, "github.com/test", "https://github.com/test")
        assertContact("web", "www.example.test/test/123", ContactKind.WEB, "www.example.test/test/123", "https://www.example.test/test/123")
        assertContact("web", "github.com/test/repo", ContactKind.WEB, "github.com/test/repo", "https://github.com/test/repo")
        assertContact("web", "scholar.example.test/citations?user=abc123", ContactKind.WEB,
            "scholar.example.test/citations?user=abc123", "https://scholar.example.test/citations?user=abc123")
        assertContact("web", "test.example.test", ContactKind.WEB, "test.example.test", "https://test.example.test")
        assertContact("web", "https://example.test/page", ContactKind.WEB, "https://example.test/page", "https://example.test/page")
        assertContact("web", "Личная страница на сайте", ContactKind.WEB, "Личная страница на сайте", null)
        assertContact("web", "http://example.test", ContactKind.WEB, "http://example.test", null)
        assertContact("web", "localhost", ContactKind.WEB, "localhost", null)
        assertContact("lj", "test.livejournal.com/", ContactKind.LIVEJOURNAL, "test.livejournal.com/", "https://test.livejournal.com/")
    }

    @Test
    fun aProfileLinkInTheSiteFieldIsTheContactOfItsService() {
        val telegram = "https://t.me/test_handle"
        for (value in listOf(
            "t.me/test_handle", "t.me/@test_handle", "www.t.me/test_handle", "T.me/test_handle", "t.me/test_handle/",
            "https://t.me/test_handle", "http://t.me/test_handle", "telegram.me/test_handle",
        )) {
            assertContact("web", value, ContactKind.TELEGRAM, "@test_handle", telegram)
        }
        assertContact("web", "vk.com/test_handle", ContactKind.VK, "@test_handle", "https://vk.com/test_handle")
        assertContact("web", "vk.com/test.handle", ContactKind.VK, "@test.handle", "https://vk.com/test.handle")
        assertContact("web", "vk.com/id12345", ContactKind.VK, "@id12345", "https://vk.com/id12345")
        assertContact("web", "https://m.vk.com/test", ContactKind.VK, "@test", "https://vk.com/test")
        assertContact("web", "twitter.com/test", ContactKind.TWITTER, "@test", "https://twitter.com/test")
        assertContact("web", "x.com/test", ContactKind.TWITTER, "@test", "https://twitter.com/test")
        assertContact("web", "facebook.com/test.handle", ContactKind.FACEBOOK, "test.handle", "https://www.facebook.com/test.handle")
        assertContact("web", "www.linkedin.com/in/test-slug-123/", ContactKind.LINKEDIN, "test-slug-123",
            "https://www.linkedin.com/in/test-slug-123")
    }

    @Test
    fun aProfileLinkWinsOverAnyFieldItWasTypedInto() {
        assertContact("Другое", "t.me/test", ContactKind.TELEGRAM, "@test", "https://t.me/test")
        assertContact("skype", "https://t.me/test", ContactKind.TELEGRAM, "@test", "https://t.me/test")
        assertContact("vkontakte", "t.me/test", ContactKind.TELEGRAM, "@test", "https://t.me/test")
        assertContact("telegram", "vk.com/test", ContactKind.VK, "@test", "https://vk.com/test")
        assertContact("phone", "t.me/test", ContactKind.TELEGRAM, "@test", "https://t.me/test")
        assertContact("lj", "vk.com/test", ContactKind.VK, "@test", "https://vk.com/test")
    }

    @Test
    fun otherPagesOfAServiceAndOtherHostsStayWebsites() {
        fun assertSite(value: String, url: String? = "https://$value") = assertContact("web", value, ContactKind.WEB, value, url)
        // An invitation, a post, a bot's start link and the bare host are not a person's page.
        assertSite("t.me/+AbCdEf123")
        assertSite("t.me/test/123")
        assertSite("t.me/test?start=1")
        assertSite("t.me")
        assertSite("vk.com/wall-1_2")
        assertSite("www.linkedin.com/company/test")
        assertSite("linkedin.com/test")
        assertSite("facebook.com/profile.php?id=1")
        // The service's name elsewhere in the address does not make it the service.
        assertSite("example.test/t.me/test")
        assertSite("not-t.me/test")
        assertSite("t.me.example.test/test")
        assertSite("t.me:443/test")
        assertSite("t.me@example.test/test", url = null)
        assertSite("ftp://t.me/test", url = null)
        assertContact("web", "https://example.test/vk.com/test", ContactKind.WEB, "https://example.test/vk.com/test",
            "https://example.test/vk.com/test")
        // A handle alone names no service outside its own field.
        assertContact("web", "@test_handle", ContactKind.WEB, "@test_handle", null)
        assertContact("web", "test_handle", ContactKind.WEB, "test_handle", null)
        assertContact("web", "написать в t.me/test", ContactKind.WEB, "написать в t.me/test", null)
    }

    @Test
    fun vkHandlesLinkAndShowWithAnAt() {
        assertContact("vkontakte", "test_handle", ContactKind.VK, "@test_handle", "https://vk.com/test_handle")
        assertContact("vkontakte", "id12345", ContactKind.VK, "@id12345", "https://vk.com/id12345")
        assertContact("vkontakte", "test.handle", ContactKind.VK, "@test.handle", "https://vk.com/test.handle")
        assertContact("VK", "https://vk.com/test", ContactKind.VK, "@test", "https://vk.com/test")
        assertContact("Вконтакте", "vk.com/test/", ContactKind.VK, "@test", "https://vk.com/test")
        assertContact("vkontakte", "test..handle", ContactKind.VK, "test..handle", null)
        assertContact("vkontakte", "https://example.test/test", ContactKind.VK, "https://example.test/test", null)
    }

    @Test
    fun telegramAndXHandlesShowWithAnAt() {
        assertContact("telegram", "test_handle", ContactKind.TELEGRAM, "@test_handle", "https://t.me/test_handle")
        assertContact("telegram", "@test_handle", ContactKind.TELEGRAM, "@test_handle", "https://t.me/test_handle")
        assertContact("telegram", "https://t.me/test", ContactKind.TELEGRAM, "@test", "https://t.me/test")
        assertContact("telegram", "t.me/test", ContactKind.TELEGRAM, "@test", "https://t.me/test")
        assertContact("telegram", "https://t.me/+AbCdEf123", ContactKind.TELEGRAM, "https://t.me/+AbCdEf123", null)
        assertContact("twitter", "test_handle", ContactKind.TWITTER, "@test_handle", "https://twitter.com/test_handle")
        assertContact("telegram", "test/../x", ContactKind.TELEGRAM, "test/../x", null)
    }

    @Test
    fun linkedInLinksTheProfileAndShowsTheSlug() {
        val url = "https://www.linkedin.com/in/test-slug-123"
        assertContact("linkedin", "in/test-slug-123", ContactKind.LINKEDIN, "test-slug-123", url)
        assertContact("linkedin", "in/test-slug-123?trk=nav_responsive_tab_profile", ContactKind.LINKEDIN, "test-slug-123", url)
        assertContact("linkedin", "in/test-slug-123/", ContactKind.LINKEDIN, "test-slug-123", url)
        assertContact("linkedin", "test-slug-123", ContactKind.LINKEDIN, "test-slug-123", url)
        assertContact("linkedin", "https://www.linkedin.com/in/test-slug-123/?trk=x", ContactKind.LINKEDIN, "test-slug-123", url)
        assertContact("linkedin", "company/test", ContactKind.LINKEDIN, "company/test", null)
    }

    @Test
    fun facebookLinksTheProfile() {
        assertContact("facebook", "test.handle", ContactKind.FACEBOOK, "test.handle", "https://www.facebook.com/test.handle")
        assertContact("facebook", "https://www.facebook.com/test.handle", ContactKind.FACEBOOK, "test.handle",
            "https://www.facebook.com/test.handle")
        assertContact("facebook", "profile.php?id=1", ContactKind.FACEBOOK, "profile.php?id=1", null)
    }

    @Test
    fun skypeAndUnknownShapesStayPlainText() {
        assertContact("skype", "test.login", ContactKind.SKYPE, "test.login", null)
        // My ITMO's Skype field mostly holds links to sport profiles: a link there is a site.
        assertContact("skype", "https://example.test/athletes/1", ContactKind.WEB, "https://example.test/athletes/1", "https://example.test/athletes/1")
        assertContact("skype", "www.example.test/athletes/1", ContactKind.WEB, "www.example.test/athletes/1", "https://www.example.test/athletes/1")
        assertContact("icq", "123456", ContactKind.OTHER, "123456", null)
        assertContact("Другое", "https://example.test", ContactKind.OTHER, "https://example.test", "https://example.test")
        assertContact("Другое", "javascript:alert(1)", ContactKind.OTHER, "javascript:alert(1)", null)
        assertContact("telegram", "test handle", ContactKind.TELEGRAM, "test handle", null)
        assertContact("web", "example.test/\u0007", ContactKind.WEB, "example.test/\u0007", null)
    }
}
