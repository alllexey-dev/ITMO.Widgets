package dev.alllexey.itmowidgets.feature.web.di

import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * `Сервисы ИТМО`; the phone's ITMO.ID cookies (`ItmoIdCookies`) and the demo switch come from the platform, the
 * user's groups from the session's id-token user (`SessionRepository`), else from social's `SocialRepository`.
 */
val itmoServicesModule = module {
    viewModelOf(::ItmoServicesViewModel)
}
