package dev.alllexey.itmowidgets.feature.me.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.feature.web.domain.ItmoWebPolicy
import kotlin.test.Test
import kotlin.test.assertEquals

/** The services row repeats `ItmoSite` by hand (features do not import each other); this holds the two together. */
class MeServiceTest {

    @Test
    fun theRowOffersMyItmoAndIsuInThatOrder() {
        assertEquals(listOf(MeService.MY_ITMO, MeService.ISU), MeService.entries.toList())
    }

    @Test
    fun aButtonCarriesItsSitesMarkAndName() {
        for ((service, site) in sites) {
            assertEquals(site.icon, service.icon, service.name)
            assertEquals(site.titleKey, service.titleKey, service.name)
        }
    }

    @Test
    fun aButtonOpensWhatTheHubsRowOpens() {
        // The hub opens the app's own ИСУ screen for ISU and the browser for every other site.
        val hub: (ItmoSite) -> AppRoute = { site -> if (site == ItmoSite.ISU) AppRoutes.Isu else site.route }
        for ((service, site) in sites) assertEquals(hub(site), service.route, service.name)
    }

    @Test
    fun theIsuPageOfTheContactsIsAPageTheBrowserStaysOn() {
        val page = AppRoutes.MyContacts.ISU_PAGE
        assertEquals(true, ItmoWebPolicy.isInternal(page))
        assertEquals(page, ItmoWebPolicy.startUrl(page))
        assertEquals(ItmoSite.ISU, ItmoSite.entries.single { page.startsWith(it.url) })
    }

    @Test
    fun theContactsRowOpensMyContacts() {
        assertEquals(AppRoutes.MyContacts, MeContacts().route)
    }

    private val sites = mapOf(
        MeService.MY_ITMO to ItmoSite.MY_ITMO,
        MeService.ISU to ItmoSite.ISU,
    )
}
