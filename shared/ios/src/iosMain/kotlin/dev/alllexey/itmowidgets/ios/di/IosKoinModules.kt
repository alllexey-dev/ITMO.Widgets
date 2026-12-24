package dev.alllexey.itmowidgets.ios.di

import dev.alllexey.itmowidgets.core.di.paymentsCheckIosModule
import dev.alllexey.itmowidgets.core.di.iosBackgroundModule
import dev.alllexey.itmowidgets.core.di.iosCoreModule
import dev.alllexey.itmowidgets.core.text.UiTextResolver
import dev.alllexey.itmowidgets.feature.auth.di.accountIosModule
import dev.alllexey.itmowidgets.feature.auth.di.authDataModule
import dev.alllexey.itmowidgets.feature.auth.di.authModule
import dev.alllexey.itmowidgets.feature.booking.di.bookingModule
import dev.alllexey.itmowidgets.feature.connections.di.connectionsDataModule
import dev.alllexey.itmowidgets.feature.me.di.moderationNoticesModule
import dev.alllexey.itmowidgets.feature.connections.di.connectionsIosModule
import dev.alllexey.itmowidgets.feature.connections.di.connectionsModule
import dev.alllexey.itmowidgets.feature.dormitory.di.dormitoryModule
import dev.alllexey.itmowidgets.feature.finances.di.financesModule
import dev.alllexey.itmowidgets.feature.home.di.homeModule
import dev.alllexey.itmowidgets.feature.map.di.campusMapIosModule
import dev.alllexey.itmowidgets.feature.map.di.campusMapModule
import dev.alllexey.itmowidgets.feature.me.di.meModule
import dev.alllexey.itmowidgets.feature.messages.di.messagesIosModule
import dev.alllexey.itmowidgets.feature.messages.di.messagesModule
import dev.alllexey.itmowidgets.feature.mycontacts.di.myContactsModule
import dev.alllexey.itmowidgets.feature.onboarding.di.onboardingDataModule
import dev.alllexey.itmowidgets.feature.onboarding.di.onboardingModule
import dev.alllexey.itmowidgets.feature.qr.di.qrIosModule
import dev.alllexey.itmowidgets.feature.qr.di.qrModule
import dev.alllexey.itmowidgets.feature.recordbook.di.recordbookIosModule
import dev.alllexey.itmowidgets.feature.recordbook.di.recordbookModule
import dev.alllexey.itmowidgets.feature.recordbook.di.sheetAutoSyncModule
import dev.alllexey.itmowidgets.feature.recap.di.recapModule
import dev.alllexey.itmowidgets.feature.requests.di.requestsModule
import dev.alllexey.itmowidgets.feature.resources.di.resourcesIosModule
import dev.alllexey.itmowidgets.feature.resources.di.resourcesModule
import dev.alllexey.itmowidgets.feature.reviews.di.reviewsIosModule
import dev.alllexey.itmowidgets.feature.reviews.di.reviewsModule
import dev.alllexey.itmowidgets.feature.schedule.di.calendar.calendarIosModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleChangesIosModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleDataModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleIosModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleModule
import dev.alllexey.itmowidgets.feature.schedule.di.scheduleWidgetIosModule
import dev.alllexey.itmowidgets.feature.seaccount.di.seAccountModule
import dev.alllexey.itmowidgets.feature.settings.di.settingsDataModule
import dev.alllexey.itmowidgets.feature.settings.di.settingsIosModule
import dev.alllexey.itmowidgets.feature.settings.di.settingsModule
import dev.alllexey.itmowidgets.feature.social.di.socialIosModule
import dev.alllexey.itmowidgets.feature.social.di.socialModule
import dev.alllexey.itmowidgets.feature.sport.di.sportIosModule
import dev.alllexey.itmowidgets.feature.sport.di.sportModule
import dev.alllexey.itmowidgets.feature.sport.di.sportWidgetIosModule
import dev.alllexey.itmowidgets.feature.update.di.updateIosModule
import dev.alllexey.itmowidgets.feature.update.di.updateModule
import dev.alllexey.itmowidgets.feature.web.di.itmoServicesModule
import dev.alllexey.itmowidgets.feature.wifi.di.wifiModule
import dev.alllexey.itmowidgets.ios.IosPlatform
import kotlinx.datetime.LocalDate
import org.koin.core.module.Module

/**
 * Every Koin module of the iOS app process, what `KoinModules` is on Android. One line per feature: its bindings live
 * in `shared/feature-<x>/src/iosMain/.../di/<Area>IosModule.kt`.
 */
object IosKoinModules {

    fun all(platform: IosPlatform, academicDate: LocalDate? = null): List<Module> = listOf(
        iosCoreModule(platform, academicDate = academicDate),
        // The shared session and demo switch on their iOS ports.
        authDataModule, accountIosModule,
        // The QR pass screen, the App Group snapshot of the QR widget and its refresh step while one is placed.
        qrModule, qrIosModule(platform),
        // The sign-in and first-run screens with the first-run flag.
        authModule, onboardingDataModule, onboardingModule,
        // The SwiftUI settings and diagnostics over the shared pages; the sign-in and first-run screens write the same
        // data.
        settingsDataModule, settingsModule, settingsIosModule,
        // The recordbook graph with the BARS session on WebKit and the Keychain; the tab, the subject page
        // and `Мои баллы`.
        recordbookModule, recordbookIosModule(platform), sheetAutoSyncModule,
        // The schedule and sport widgets' App Group timelines and the refresh port sport asks after a booking.
        scheduleWidgetIosModule, sportWidgetIosModule,
        // «Устройства» and pairing with its CryptoKit and LocalAuthentication ports, and the update offer on its iOS
        // ports.
        connectionsDataModule, connectionsModule, connectionsIosModule(platform), updateModule, updateIosModule,
        // The author's moderation notices from Backend for the bell.
        moderationNoticesModule,
        // Сегодня and the bell over every feature's sources.
        homeModule,
        // The notifier with the bundle's string tables as the text resolver, the app refresh task and the schedule
        // change check's iOS ports and step; the runner is `IosBackgroundRefresh`, started after the graph.
        iosBackgroundModule(UiTextResolver { platform.resolveText(it) }), scheduleChangesIosModule,
        // The me tab, friends, search, profiles and a user's friends.
        socialModule, socialIosModule, meModule,
        // The Wi-Fi sheet over ISU.
        wifiModule,
        itmoServicesModule,
        // The VT department's account over se.ifmo.ru.
        seAccountModule,
        // The user's own contacts in ISU, read and changed on the phone.
        myContactsModule,
        // The schedule feed, another user's schedule, the lesson sheet, the month sheet and the friend picker (over
        // social's `FriendRepository`).
        scheduleModule, scheduleDataModule, scheduleIosModule(),
        // The sport tab, its details sheet and another user's sport; the lessons' friends come through social's
        // `FriendRepository`.
        sportModule, sportIosModule,
        // The calendar sync over EventKit with its refresh step and the `.ics` file.
        calendarIosModule,
        // The teacher reviews with the editor and the report, the teacher tones, and the subject links with their
        // sheets and report.
        reviewsModule, reviewsIosModule, resourcesModule, resourcesIosModule,
        // The campus map over the mirror; the previous lesson comes from the schedule's `DayLessonsGateway`.
        campusMapModule, campusMapIosModule,
        // ISU messages over the core ISU client; attachments in the temporary directory.
        messagesModule, messagesIosModule,
        // The dormitory from my.itmo with its stored answer and its row in Профиль.
        dormitoryModule,
        // The Договоры об обучении from my.itmo with their stored answer and the row in Профиль.
        financesModule,
        // The own room bookings from my.itmo with their stored answer and the row in Профиль.
        bookingModule,
        // The check `Общежитие и оплата` over both parts above, with its iOS notifier and refresh step.
        paymentsCheckIosModule,
        // The own Заявки from my.itmo with their stored answer and the row in Профиль.
        requestsModule,
        // The year recap with its card on Сегодня and its row in Профиль; temporary.
        recapModule,
    )
}
