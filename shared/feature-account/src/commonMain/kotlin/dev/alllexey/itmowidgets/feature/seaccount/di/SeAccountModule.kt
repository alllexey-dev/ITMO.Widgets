package dev.alllexey.itmowidgets.feature.seaccount.di

import dev.alllexey.itmowidgets.core.network.SeWebClient
import dev.alllexey.itmowidgets.feature.seaccount.data.SeAccountRepositoryImpl
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountRepository
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountViewModel
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * The sheet `Учётная запись ВТ` over `se.ifmo.ru/passwd`, with the page's on-device client: only this feature reads
 * the site. The Ktor engine, the phone's ITMO.ID cookies (`ItmoIdCookies`), the current user, the demo switch and
 * the dispatchers come from the platform.
 */
val seAccountModule = module {
    single { SeWebClient(get(), get()) }
    singleOf(::SeAccountRepositoryImpl) { bind<SeAccountRepository>() }
    viewModelOf(::SeAccountViewModel)
}
