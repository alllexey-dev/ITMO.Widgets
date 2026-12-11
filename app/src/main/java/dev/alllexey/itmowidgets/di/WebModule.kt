package dev.alllexey.itmowidgets.di

import android.webkit.CookieManager
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.web.data.WebFileDownloader
import dev.alllexey.itmowidgets.feature.web.data.WebSessionDataCleaner
import dev.alllexey.itmowidgets.feature.connections.data.TinkHpkeSender
import dev.alllexey.itmowidgets.feature.connections.domain.HpkeSender
import java.io.File
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val webModule = module {
    // The browser's downloads: cache/web-files, shared through the FileProvider, read with the WebView's cookies.
    single {
        WebFileDownloader(
            directory = File(androidContext().cacheDir, "web-files"),
            dispatchers = get(),
            cookies = { url -> CookieManager.getInstance().getCookie(url) },
        )
    }
    single<SessionDataCleaner>(named("web")) { WebSessionDataCleaner(get(), get(), get()) }
    // Pairing seals with Tink; the screen lock (BiometricDeviceUnlock) needs the activity, so the sheet makes it.
    single<HpkeSender> { TinkHpkeSender() }
}
