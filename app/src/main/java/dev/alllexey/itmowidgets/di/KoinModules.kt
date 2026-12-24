package dev.alllexey.itmowidgets.di

import dev.alllexey.itmowidgets.feature.auth.di.authDataModule
import dev.alllexey.itmowidgets.feature.auth.di.authModule
import dev.alllexey.itmowidgets.feature.booking.di.bookingModule
import dev.alllexey.itmowidgets.feature.connections.di.connectionsDataModule
import dev.alllexey.itmowidgets.feature.me.di.moderationNoticesModule
import dev.alllexey.itmowidgets.feature.connections.di.connectionsModule
import dev.alllexey.itmowidgets.feature.dormitory.di.dormitoryModule
import dev.alllexey.itmowidgets.feature.finances.di.financesModule
import dev.alllexey.itmowidgets.feature.home.di.homeModule
import dev.alllexey.itmowidgets.feature.map.di.campusMapModule
import dev.alllexey.itmowidgets.feature.me.di.meModule
import dev.alllexey.itmowidgets.feature.messages.di.messagesModule
import dev.alllexey.itmowidgets.feature.mycontacts.di.myContactsModule
import dev.alllexey.itmowidgets.feature.onboarding.di.onboardingDataModule
import dev.alllexey.itmowidgets.feature.onboarding.di.onboardingModule
import dev.alllexey.itmowidgets.feature.qr.di.qrModule
import dev.alllexey.itmowidgets.feature.recordbook.di.recordbookModule
import dev.alllexey.itmowidgets.feature.recordbook.di.sheetAutoSyncModule
import dev.alllexey.itmowidgets.feature.recap.di.recapModule
import dev.alllexey.itmowidgets.feature.requests.di.requestsModule
import dev.alllexey.itmowidgets.feature.resources.di.resourcesModule
import dev.alllexey.itmowidgets.feature.reviews.di.reviewsModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleDataModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleModule
import dev.alllexey.itmowidgets.feature.seaccount.di.seAccountModule
import dev.alllexey.itmowidgets.feature.settings.di.settingsDataModule
import dev.alllexey.itmowidgets.feature.settings.di.settingsModule
import dev.alllexey.itmowidgets.feature.social.di.socialModule
import dev.alllexey.itmowidgets.feature.sport.di.sportModule
import dev.alllexey.itmowidgets.feature.update.di.updateModule
import dev.alllexey.itmowidgets.feature.web.di.itmoServicesModule
import dev.alllexey.itmowidgets.feature.wifi.di.wifiModule
import org.koin.core.module.Module

/**
 * The Koin modules of the release graph, the app's only graph, which [KoinStarter] loads and `KoinGraphTest` checks.
 * One line per module; debug fixture overrides stay out.
 */
object KoinModules {

    val all: List<Module> = listOf(
        // The app's own Android bindings (`di`, the flavor's `updateActionModule` included).
        coroutinesModule,
        timeModule,
        storageModule,
        diagnosticsModule,
        networkModule,
        sessionModule,
        notificationModule,
        locationModule,
        linksModule,
        webModule,
        androidQrModule,
        androidRecordbookModule,
        androidScheduleModule,
        androidSettingsModule,
        androidSportModule,
        androidUpdateModule,
        androidMessagesModule,
        androidPaymentsModule,
        updateActionModule,
        debugModule,
        componentBindingsModule,
        // The shared modules' definitions (`feature-<x>/di`).
        qrModule,
        homeModule,
        resourcesModule,
        campusMapModule,
        messagesModule,
        dormitoryModule,
        financesModule,
        bookingModule,
        requestsModule,
        recapModule,
        settingsDataModule,
        settingsModule,
        recordbookModule,
        sheetAutoSyncModule,
        socialModule,
        scheduleModule,
        scheduleDataModule,
        sportModule,
        authDataModule,
        authModule,
        onboardingDataModule,
        onboardingModule,
        meModule,
        wifiModule,
        seAccountModule,
        myContactsModule,
        itmoServicesModule,
        reviewsModule,
        connectionsDataModule,
        connectionsModule,
        moderationNoticesModule,
        updateModule,
    )
}
