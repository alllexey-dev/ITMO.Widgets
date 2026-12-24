@file:OptIn(ExperimentalSerializationApi::class)

package dev.alllexey.itmowidgets.ios.navigation

import dev.alllexey.itmowidgets.core.navigation.AppEntryIntents
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.EntryRouteParser
import dev.alllexey.itmowidgets.core.navigation.appRouteSerializersModule
import dev.alllexey.itmowidgets.feature.recap.navigation.RecapRoutes
import kotlin.reflect.KClass
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.SerializersModuleCollector

/**
 * The feature whose `iosApp/Sources/App/Router/Routes+<Feature>.swift` maps a key. The Swift router switches over it
 * exhaustively, so a new feature breaks the iOS build until it has a file.
 */
enum class RouteFeature {
    /** Keys of the shell itself: the damaged-link explanation. */
    SHELL,
    ACCOUNT,
    HOME,
    QR,
    SCHEDULE,
    SPORT,
    SOCIAL,
    SETTINGS,
    RECORDBOOK,
    REVIEWS,
    RESOURCES,
    CALENDAR,
    MAP,
    MESSAGES,
    DORMITORY,
    FINANCES,
    BOOKING,
    REQUESTS,
    RECAP,
    DEBUG,
}

/**
 * The shared route model as the iOS shell reads it: which feature maps each key, and the entry routes of
 * plain values Swift has (an `AppEntryIntents` action, a link), since Swift cannot use Kotlin default arguments.
 */
object IosRoutes {

    /** Every key the shell can be handed: the core keys and each feature module's registration. */
    val serializersModule: SerializersModule = appRouteSerializersModule(RecapRoutes.registration)

    /** Null for a key no feature claims; [unmappedRoutes] keeps that list empty. */
    fun feature(route: AppRoute): RouteFeature? =
        if (route is AppRoutes.TabRoot) tabFeature(route.tab) else features[route::class]

    /** Serial names of the registered keys without a feature; RouterTests requires none. */
    fun unmappedRoutes(): List<String> = registeredRoutes()
        .filterKeys { it != AppRoutes.TabRoot::class && it !in features }
        .values
        .toList()

    /** Serial names of every registered key, in registration order. */
    fun registeredRouteNames(): List<String> = registeredRoutes().values.toList()

    /** The route of an `AppEntryIntents` action without arguments (widget, Control, quick action ids). */
    fun entryRoute(action: String): EntryRoute? = EntryRouteParser.parse(action)

    /**
     * A widget's lesson row: the lesson sheet over the schedule; [json] is the row's `LessonDetailsArgs` JSON
     * (`EntryRouteParser.lessonJson`), a malformed one opens the schedule alone.
     */
    fun lessonRoute(json: String): EntryRoute? =
        EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_LESSON, lesson = json)

    /**
     * A widget's own room booking: the campus map on its room over the schedule; [json] is the place as a
     * `LessonDetailsArgs` JSON, a malformed one opens the schedule alone.
     */
    fun roomRoute(json: String): EntryRoute? =
        EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_ROOM, lesson = json)

    /** A widget's sport booking or queue: Спорт on [lessonId], the catalog lesson a [predicted] one repeats. */
    fun sportRoute(lessonId: Long, predicted: Boolean): EntryRoute? =
        EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_SPORT, sportLesson = lessonId, sportPredicted = predicted)

    /** The route of an `https` app link (`AppLinks`); null for a link that is not the app's. */
    fun linkRoute(link: String): EntryRoute? = EntryRouteParser.parse(EntryRouteParser.ACTION_VIEW, link = link)

    private fun tabFeature(tab: AppTab): RouteFeature = when (tab) {
        AppTab.RECORDBOOK -> RouteFeature.RECORDBOOK
        AppTab.SCHEDULE -> RouteFeature.SCHEDULE
        AppTab.HOME -> RouteFeature.HOME
        AppTab.SPORT -> RouteFeature.SPORT
        // The me tab belongs to the social feature.
        AppTab.ME -> RouteFeature.SOCIAL
    }

    private val features: Map<KClass<out AppRoute>, RouteFeature> = mapOf(
        AppRoutes.Auth::class to RouteFeature.ACCOUNT,
        AppRoutes.Onboarding::class to RouteFeature.ACCOUNT,
        AppRoutes.ItmoWeb::class to RouteFeature.ACCOUNT,
        AppRoutes.ItmoServices::class to RouteFeature.ACCOUNT,
        AppRoutes.Pairing::class to RouteFeature.ACCOUNT,
        AppRoutes.Devices::class to RouteFeature.ACCOUNT,
        AppRoutes.Connection::class to RouteFeature.ACCOUNT,
        AppRoutes.AccountDeletion::class to RouteFeature.ACCOUNT,
        AppRoutes.Wifi::class to RouteFeature.ACCOUNT,
        AppRoutes.SeAccount::class to RouteFeature.ACCOUNT,
        AppRoutes.MyContacts::class to RouteFeature.ACCOUNT,
        AppRoutes.MyContactEditor::class to RouteFeature.ACCOUNT,
        AppRoutes.Isu::class to RouteFeature.ACCOUNT,
        AppRoutes.Settings::class to RouteFeature.SETTINGS,
        AppRoutes.Diagnostics::class to RouteFeature.SETTINGS,
        AppRoutes.DebugTools::class to RouteFeature.DEBUG,
        AppRoutes.RecordbookSubject::class to RouteFeature.RECORDBOOK,
        AppRoutes.SheetScores::class to RouteFeature.RECORDBOOK,
        AppRoutes.Friends::class to RouteFeature.SOCIAL,
        AppRoutes.UserFriends::class to RouteFeature.SOCIAL,
        AppRoutes.UserProfile::class to RouteFeature.SOCIAL,
        AppRoutes.UserSchedule::class to RouteFeature.SCHEDULE,
        AppRoutes.TeacherSchedule::class to RouteFeature.SCHEDULE,
        AppRoutes.Bell::class to RouteFeature.HOME,
        AppRoutes.FriendSelector::class to RouteFeature.SCHEDULE,
        AppRoutes.ScheduleMonth::class to RouteFeature.SCHEDULE,
        AppRoutes.LessonDetails::class to RouteFeature.SCHEDULE,
        AppRoutes.PendingSportDetails::class to RouteFeature.SCHEDULE,
        AppRoutes.CampusMap::class to RouteFeature.MAP,
        AppRoutes.RoomBookingForm::class to RouteFeature.MAP,
        AppRoutes.IsuMessages::class to RouteFeature.MESSAGES,
        AppRoutes.Dormitory::class to RouteFeature.DORMITORY,
        AppRoutes.Tuition::class to RouteFeature.FINANCES,
        AppRoutes.Scholarship::class to RouteFeature.FINANCES,
        AppRoutes.RoomBookings::class to RouteFeature.BOOKING,
        AppRoutes.Requests::class to RouteFeature.REQUESTS,
        AppRoutes.RequestDetails::class to RouteFeature.REQUESTS,
        AppRoutes.RequestCatalog::class to RouteFeature.REQUESTS,
        AppRoutes.RequestForm::class to RouteFeature.REQUESTS,
        RecapRoutes.Recap::class to RouteFeature.RECAP,
        AppRoutes.UserSport::class to RouteFeature.SPORT,
        AppRoutes.SportPoints::class to RouteFeature.SPORT,
        AppRoutes.CancelBookingConfirm::class to RouteFeature.SPORT,
        AppRoutes.QrPass::class to RouteFeature.QR,
        AppRoutes.ReviewEditor::class to RouteFeature.REVIEWS,
        AppRoutes.ReportReview::class to RouteFeature.REVIEWS,
        AppRoutes.SubjectLinks::class to RouteFeature.RESOURCES,
        AppRoutes.LinkEditor::class to RouteFeature.RESOURCES,
        AppRoutes.LinkActions::class to RouteFeature.RESOURCES,
        AppRoutes.ReportLink::class to RouteFeature.RESOURCES,
        AppRoutes.IcsExport::class to RouteFeature.CALENDAR,
        AppRoutes.LinkUnavailable::class to RouteFeature.SHELL,
    )

    private fun registeredRoutes(): Map<KClass<*>, String> {
        val routes = linkedMapOf<KClass<*>, String>()
        serializersModule.dumpTo(object : SerializersModuleCollector {
            override fun <Base : Any, Sub : Base> polymorphic(
                baseClass: KClass<Base>,
                actualClass: KClass<Sub>,
                actualSerializer: KSerializer<Sub>,
            ) {
                if (baseClass == AppRoute::class) routes[actualClass] = actualSerializer.descriptor.serialName
            }

            override fun <T : Any> contextual(
                kClass: KClass<T>,
                provider: (typeArgumentsSerializers: List<KSerializer<*>>) -> KSerializer<*>,
            ) = Unit

            override fun <Base : Any> polymorphicDefaultSerializer(
                baseClass: KClass<Base>,
                defaultSerializerProvider: (value: Base) -> SerializationStrategy<Base>?,
            ) = Unit

            override fun <Base : Any> polymorphicDefaultDeserializer(
                baseClass: KClass<Base>,
                defaultDeserializerProvider: (className: String?) -> DeserializationStrategy<Base>?,
            ) = Unit
        })
        return routes
    }
}
