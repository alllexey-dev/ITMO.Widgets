package dev.alllexey.itmowidgets.feature.seaccount.data

import dev.alllexey.itmowidgets.core.demo.DemoPeople
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials

/** The demo session's fictional account: the demo user's ISU and a password no service accepts. */
internal object DemoSeAccount {
    val CREDENTIALS = SeCredentials(login = "s${DemoPeople.ME_ISU}", password = "00000000")
}
