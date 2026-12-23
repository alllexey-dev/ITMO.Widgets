package dev.alllexey.itmowidgets.core.navigation

import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonIgnoreUnknownKeys
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * The keys whose fields are core types. Feature-typed keys live in their feature's
 * `navigation` package and join through [appRouteSerializersModule]. A key's fields are the arguments its screen reads
 * today under the names of the `*Args` holders.
 */
object AppRoutes {

    /** [exclusiveGroup] of the two sport details sheets: the pending booking's and the sport tab's. */
    const val SPORT_DETAILS_GROUP = "sport_details"

    @Serializable
    data object Auth : AppRoute {
        override val kind get() = RouteKind.GATE
    }

    @Serializable
    data object Onboarding : AppRoute {
        override val kind get() = RouteKind.GATE
    }

    /** The only key of a tab's own stack: contextual screens go to the overlay stack, never into a tab's history. */
    @Serializable
    data class TabRoot(val tab: AppTab) : AppRoute {
        override val kind get() = RouteKind.TAB_ROOT

        /** Зачётка, Расписание and Профиль open screens; Сегодня and Спорт open sheets and stay alone. */
        override val paneRole
            get() = when (tab) {
                AppTab.RECORDBOOK, AppTab.SCHEDULE, AppTab.ME -> PaneRole.LIST
                AppTab.HOME, AppTab.SPORT -> PaneRole.FULL_WINDOW
            }

        override val panePlaceholder
            get() = when (tab) {
                AppTab.RECORDBOOK -> PanePlaceholder(CoreStrings.pane_placeholder_recordbook, AppIcon.BOOK_2)
                AppTab.SCHEDULE -> PanePlaceholder(CoreStrings.pane_placeholder_schedule, AppIcon.CALENDAR_MONTH)
                AppTab.ME -> PanePlaceholder(CoreStrings.pane_placeholder_profile, AppIcon.PERSON)
                AppTab.HOME, AppTab.SPORT -> null
            }
    }

    /** [page] is a `SettingsPage` name; a sub-page pushes another [Settings]. */
    @Serializable
    data class Settings(val page: String = ROOT_PAGE) : AppRoute {
        override val kind get() = RouteKind.SCREEN

        /** The root lists the pages; a page and its sub-pages open beside the root. */
        override val paneRole get() = if (page == ROOT_PAGE) PaneRole.LIST else PaneRole.DETAIL

        override val panePlaceholder
            get() = PanePlaceholder(CoreStrings.pane_placeholder_settings, AppIcon.TUNE).takeIf { page == ROOT_PAGE }

        companion object {
            const val ROOT_PAGE = "ROOT"
        }
    }

    @Serializable
    data object Diagnostics : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** Registered only in debug builds. */
    @Serializable
    data object DebugTools : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** Opens only with [RecordbookSubjectArgs.validOrNull] arguments; on `Материалы` when [materials]. */
    @Serializable
    data class RecordbookSubject(val args: RecordbookSubjectArgs, val materials: Boolean = false) : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    @Serializable
    data object Friends : AppRoute {
        override val kind get() = RouteKind.SCREEN
        override val paneRole get() = PaneRole.LIST
        override val panePlaceholder get() = PersonPlaceholder
    }

    @Serializable
    data class UserFriends(val isu: Int, val name: String = "") : AppRoute {
        override val kind get() = RouteKind.SCREEN
        override val paneRole get() = PaneRole.LIST
        override val panePlaceholder get() = PersonPlaceholder
    }

    /**
     * Built only from [UserScreenArgs.profileIsu] or another positive ISU. A list: the person's schedule, friends and
     * sport open beside the card.
     */
    @Serializable
    data class UserProfile(val isu: Int) : AppRoute {
        override val kind get() = RouteKind.SCREEN
        override val paneRole get() = PaneRole.LIST

        override val panePlaceholder
            get() = PanePlaceholder(CoreStrings.pane_placeholder_user_profile, AppIcon.CALENDAR_MONTH)
    }

    /** The placeholder beside a list of people. */
    private val PersonPlaceholder = PanePlaceholder(CoreStrings.pane_placeholder_people, AppIcon.GROUP)

    /** Another user's schedule: it never consumes [TabRequest.ScheduleToday] and never opens the friend picker. */
    @Serializable
    data class UserSchedule(val isu: Int, val name: String = "") : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** A teacher's MyITMO timetable, from their person card: the feed of [UserSchedule] over other data. */
    @Serializable
    data class TeacherSchedule(val isu: Int, val name: String = "") : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** [givenName] is ITMO.ID's, for the title; null without it. */
    @Serializable
    data class UserSport(val isu: Int, val name: String = "", val givenName: String? = null) : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** `Откуда баллы`: the sport points' formula, the bonus cap and My ITMO's history of awards. */
    @Serializable
    data object SportPoints : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** The bell's sheet over Сегодня: scores, schedule changes, queue results and friend requests. */
    @Serializable
    data object Bell : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(height = SheetPolicy.Height.TALL)
    }

    /** The pass sheet over Сегодня; the Сегодня button, widgets, the tile and the shortcuts open it. */
    @Serializable
    data object QrPass : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    /**
     * A university website in the app's browser, starting at [url]: my.itmo.ru's home page by default, a section
     * of it ([myItmo]) or another site of `ItmoSites`. The browser starts at my.itmo.ru instead of a page outside the
     * official hosts (`ItmoWebPolicy.startUrl`). Refused in the demo session ([ShellGate.check]).
     */
    @Serializable
    data class ItmoWeb(val url: String = MY_ITMO_HOME) : AppRoute {
        override val kind get() = RouteKind.SCREEN

        /** A website is laid out for the whole window; at half of it a page would be a phone's with the rail beside. */
        override val paneRole get() = PaneRole.FULL_WINDOW

        companion object {
            /** my.itmo.ru's origin, which the browser's start page and the `Оплатить` links of the system browser share. */
            const val MY_ITMO_ORIGIN = "https://my.itmo.ru"
            const val MY_ITMO_HOME = "$MY_ITMO_ORIGIN/"

            /** The section [path] of my.itmo.ru, such as `/services/dormitories`. */
            fun myItmo(path: String): ItmoWeb = ItmoWeb(MY_ITMO_ORIGIN + path)
        }
    }

    /** `Сервисы ИТМО` of Профиль (docs/features/itmo-web.md): the university websites the browser opens. */
    @Serializable
    data object ItmoServices : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** The schedule's friend picker; [selectedIsu] is [FriendSelectionContract.NO_USER_ISU] for the own schedule. */
    @Serializable
    data class FriendSelector(val selectedIsu: Int = FriendSelectionContract.NO_USER_ISU) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    /**
     * The schedule's month sheet behind `Сентябрь ▾`: the month of [date] (ISO, `2026-09-17`) with a dot per lesson and
     * `Открыть`; [userIsu] is whose lessons, [FriendSelectionContract.NO_USER_ISU] for the own schedule.
     */
    @Serializable
    data class ScheduleMonth(val date: String, val userIsu: Int = FriendSelectionContract.NO_USER_ISU) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    @Serializable
    data class SheetScores(val args: SheetScoresArgs) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(textInput = true)
    }

    /**
     * «Подключить устройство»: pairs an agent, an MCP server or a browser; refused in the demo session. [link] is what
     * the sheet reads as a scan (a pairing App Link, `PairLink`), whose fragment holds the client's key, so [toString]
     * hides it. [appLink] is a link that came as an App Link (the client opened it on this phone), not a scan: after
     * the approval the client's registry `returnUrl` opens (ADR 0040). Neither argument belongs in
     * a saved stack or a pending route. Ignore the fields in state written by older versions.
     */
    @OptIn(ExperimentalSerializationApi::class)
    @JsonIgnoreUnknownKeys
    @Serializable
    data class Pairing(@Transient val link: String? = null, @Transient val appLink: Boolean = false) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(textInput = true)

        override fun toString(): String = "Pairing(link=${if (link == null) "null" else "redacted"}, appLink=$appLink)"
    }

    /** «Устройства»: app installs, connected clients and other ITMO.ID sessions; refused in the demo session. */
    @Serializable
    data object Devices : AppRoute {
        override val kind get() = RouteKind.SCREEN
        override val paneRole get() = PaneRole.LIST
        override val panePlaceholder get() = PanePlaceholder(CoreStrings.pane_placeholder_devices, AppIcon.DEVICES)
    }

    /**
     * The account deletion of «Сервер ITMO.Widgets»: the facts, a fresh ITMO.ID sign-in and the last question. Open
     * in the demo session, where it shows the facts and answers `error_demo_unavailable`.
     */
    @Serializable
    data object AccountDeletion : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** The Wi-Fi sheet of Профиль: ITMO-Corp, the login and the password from ISU, and the quick connect. */
    @Serializable
    data object Wifi : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    /**
     * The sheet `Учётная запись ВТ` of `Сервисы ИТМО` (docs/features/se-account.md): the login and the password of the
     * VT department's services, read from se.ifmo.ru.
     */
    @Serializable
    data object SeAccount : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    /**
     * `Мои контакты` of Профиль (docs/features/my-contacts.md): the user's own contacts in ISU, read and changed on the
     * phone. Open in the demo session, which edits a fixture.
     */
    @Serializable
    data object MyContacts : AppRoute {
        override val kind get() = RouteKind.SCREEN

        /** `Личные данные` of the ISU profile (application 2437, page 7), where ISU's own forms edit the contacts. */
        const val ISU_PAGE = "https://isu.ifmo.ru/pls/apex/f?p=2437:7"
    }

    /**
     * Adds a contact to `Мои контакты` ([id] null) or changes the contact [id]: ISU's own id of an e-mail, phone or
     * site, or the name of a social network; never a value.
     */
    @Serializable
    data class MyContactEditor(val id: String? = null) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(textInput = true)
    }

    /** One connected client of «Устройства» by its connection [id]; refused in the demo session. */
    @Serializable
    data class Connection(val id: String) : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** A form: it asks before a draft is discarded. */
    @Serializable
    data class ReviewEditor(val args: TeacherReviewArgs) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(dismissal = SheetPolicy.Dismissal.FORM, textInput = true)
    }

    @Serializable
    data class SubjectLinks(val args: SubjectLinksArgs) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    /** Adds a link, or edits the viewer's own link [linkId]. */
    @Serializable
    data class LinkEditor(val args: SubjectLinksArgs, val linkId: String? = null) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(textInput = true)
    }

    @Serializable
    data object IcsExport : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    @Serializable
    data class LinkActions(val args: SubjectLinksArgs, val linkId: String) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy()
    }

    /**
     * The lesson sheet (`Лист пары`) of one lesson occurrence, from any lesson list; the full height, so the friends on
     * the lesson arriving later never resize it.
     */
    @Serializable
    data class LessonDetails(val args: LessonDetailsArgs) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(height = SheetPolicy.Height.FULL)
    }

    /** The lesson sheet of an own sport queue, the full height as [LessonDetails]; exclusive with the sport tab's sheet. */
    @Serializable
    data class PendingSportDetails(val args: PendingSportDetailsArgs) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(height = SheetPolicy.Height.FULL)
        override val exclusiveGroup get() = SPORT_DETAILS_GROUP
    }

    /** The campus map (`Карта`, docs/features/map.md), full screen; «Маршрут» of a lesson or browsing. */
    @Serializable
    data class CampusMap(val args: CampusMapArgs = CampusMapArgs()) : AppRoute {
        override val kind get() = RouteKind.SCREEN

        /** The plan uses every dp of the window; its search and card are capped on their own (`contentColumn()`). */
        override val paneRole get() = PaneRole.FULL_WINDOW
        override val underStatusBar get() = true
    }

    /**
     * The booking form of a room of the campus map (docs/features/map.md "Booking"): the form, the confirmation and
     * the answer; a form sheet that asks before a filled form is discarded.
     */
    @Serializable
    data class RoomBookingForm(val args: RoomBookingFormArgs) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(dismissal = SheetPolicy.Dismissal.FORM, textInput = true)
    }

    /** `Общежитие` of Профиль (docs/features/dormitory.md): the Этап общежития and the assigned dormitory. */
    @Serializable
    data object Dormitory : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** `Оплата обучения` of Профиль (docs/features/finances.md): the Договоры об обучении with their Платежи. */
    @Serializable
    data object Tuition : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /**
     * `Стипендия` of Профиль (docs/features/finances.md#scholarship): the assigned scholarships and the Выплаты by
     * month.
     */
    @Serializable
    data object Scholarship : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** `Брони аудиторий` of Профиль (docs/features/booking.md): the student's own room bookings. */
    @Serializable
    data object RoomBookings : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** `Заявки и справки` of Профиль (docs/features/requests.md): the student's own Заявки with their statuses. */
    @Serializable
    data object Requests : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /**
     * The sheet of the own request [requestId] (docs/features/requests.md#sheet): its status, the office's comment, the
     * print files and the fields; tall, so the fields arriving later never resize it.
     */
    @Serializable
    data class RequestDetails(val requestId: Long) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(height = SheetPolicy.Height.TALL)
    }

    /**
     * `Новая заявка`, pushed from [Requests] (docs/features/requests.md#new-request): the templates the app files with
     * its own form, in My ITMO's names and order.
     */
    @Serializable
    data object RequestCatalog : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /**
     * The native form of the request template [templateId] (docs/features/requests.md#form): the fields, a
     * confirmation of the values, one submit and its result.
     */
    @Serializable
    data class RequestForm(val templateId: Long) : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    /** `ИСУ` of Профиль (docs/features/me.md): the entries to [IsuMessages] and [Wifi]. */
    @Serializable
    data object Isu : AppRoute {
        override val kind get() = RouteKind.SCREEN
        override val paneRole get() = PaneRole.LIST
        override val panePlaceholder get() = PanePlaceholder(CoreStrings.pane_placeholder_isu, AppIcon.MAIL)
    }

    /** ISU messages (`Сообщения ИСУ`, docs/features/isu-messages.md): the inbox and the archive, read-only. */
    @Serializable
    data object IsuMessages : AppRoute {
        override val kind get() = RouteKind.SCREEN
    }

    @Serializable
    data class ReportReview(val args: TeacherReviewArgs, val reviewId: String) : AppRoute {
        override val kind get() = RouteKind.DIALOG
    }

    @Serializable
    data class ReportLink(val args: SubjectLinksArgs, val linkId: String) : AppRoute {
        override val kind get() = RouteKind.DIALOG
    }

    /** A malformed app link: `app_link_unavailable_title`, `app_link_unavailable_text`, `common_got_it`. */
    @Serializable
    data object LinkUnavailable : AppRoute {
        override val kind get() = RouteKind.DIALOG
    }

    /** Asks before a booking is cancelled from a sheet the shell opened: `sport_cancel_booking_question`. */
    @Serializable
    data class CancelBookingConfirm(val lessonId: Long) : AppRoute {
        override val kind get() = RouteKind.DIALOG
    }

    /** Every key of this object, in the order of the route map. */
    val registration: AppRouteRegistration = {
        subclass(Auth::class)
        subclass(Onboarding::class)
        subclass(TabRoot::class)
        subclass(Settings::class)
        subclass(Diagnostics::class)
        subclass(DebugTools::class)
        subclass(RecordbookSubject::class)
        subclass(Friends::class)
        subclass(UserFriends::class)
        subclass(UserProfile::class)
        subclass(UserSchedule::class)
        subclass(TeacherSchedule::class)
        subclass(UserSport::class)
        subclass(SportPoints::class)
        subclass(Bell::class)
        subclass(QrPass::class)
        subclass(ItmoWeb::class)
        subclass(ItmoServices::class)
        subclass(FriendSelector::class)
        subclass(ScheduleMonth::class)
        subclass(SheetScores::class)
        subclass(Pairing::class)
        subclass(Devices::class)
        subclass(Connection::class)
        subclass(ReviewEditor::class)
        subclass(SubjectLinks::class)
        subclass(LinkEditor::class)
        subclass(IcsExport::class)
        subclass(LinkActions::class)
        subclass(LessonDetails::class)
        subclass(PendingSportDetails::class)
        subclass(CampusMap::class)
        subclass(RoomBookingForm::class)
        subclass(Dormitory::class)
        subclass(Tuition::class)
        subclass(Scholarship::class)
        subclass(RoomBookings::class)
        subclass(Requests::class)
        subclass(RequestDetails::class)
        subclass(RequestCatalog::class)
        subclass(RequestForm::class)
        subclass(Isu::class)
        subclass(IsuMessages::class)
        subclass(ReportReview::class)
        subclass(ReportLink::class)
        subclass(LinkUnavailable::class)
        subclass(CancelBookingConfirm::class)
        subclass(Wifi::class)
        subclass(SeAccount::class)
        subclass(MyContacts::class)
        subclass(MyContactEditor::class)
        subclass(AccountDeletion::class)
    }
}

/** A module's keys, registered for both bases [appRouteSerializersModule] declares. */
typealias AppRouteRegistration = PolymorphicModuleBuilder<AppRoute>.() -> Unit

/**
 * One module for every key: the core keys of [AppRoutes] plus each feature's [featureRoutes], registered under
 * [AppRoute] for the shell's own state ([ShellBackStack], [RouteQueue]). Nav3 takes the keys as `NavEntry<AppRoute>`,
 * so no Nav3 type reaches common code.
 */
fun appRouteSerializersModule(vararg featureRoutes: AppRouteRegistration): SerializersModule {
    val registrations = listOf(AppRoutes.registration) + featureRoutes
    return SerializersModule {
        polymorphic(AppRoute::class) { registrations.forEach { it() } }
    }
}
