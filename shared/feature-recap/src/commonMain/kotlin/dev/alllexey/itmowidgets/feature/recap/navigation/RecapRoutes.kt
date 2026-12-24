package dev.alllexey.itmowidgets.feature.recap.navigation

import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRouteRegistration
import dev.alllexey.itmowidgets.core.navigation.PaneRole
import dev.alllexey.itmowidgets.core.navigation.RouteKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.subclass

/** The recap's key. It lives here, not in `core/navigation`, so it leaves with the module; the shells join it. */
object RecapRoutes {

    /** The page on the whole window, under the system bars; iOS shows it as a full-screen cover. */
    @Serializable
    data object Recap : AppRoute {
        override val kind get() = RouteKind.SCREEN
        override val paneRole get() = PaneRole.FULL_WINDOW
        override val underStatusBar get() = true
    }

    /** This module's keys, for `appRouteSerializersModule`. */
    val registration: AppRouteRegistration = {
        subclass(Recap::class)
    }
}
