package dev.alllexey.itmowidgets.feature.web.di

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.social.SocialRepository
import kotlin.test.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

class ItmoServicesModuleTest {

    /**
     * The phone's ITMO.ID cookies and the demo switch come from the platform, the user's groups from the session's
     * id-token user, else from social.
     */
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun theModuleResolvesWithThePlatformTypes() {
        itmoServicesModule.verify(
            extraTypes = listOf(ItmoIdCookies::class, DemoMode::class, SessionRepository::class, SocialRepository::class),
        )
    }
}
