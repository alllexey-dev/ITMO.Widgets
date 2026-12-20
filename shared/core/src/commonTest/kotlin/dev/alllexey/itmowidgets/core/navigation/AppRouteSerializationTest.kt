package dev.alllexey.itmowidgets.core.navigation

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.SerializersModuleCollector
import kotlinx.serialization.modules.subclass
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppRouteSerializationTest {
    private val json = Json { serializersModule = appRouteSerializersModule() }

    @Test
    fun theSamplesCoverEveryRegisteredKey() {
        val registered = appRouteSerializersModule().subclassesOf(AppRoute::class)

        assertEquals(registered, RouteSamples.all.map { it::class }.toSet())
    }

    @Test
    fun everyKeyRoundTripsAsAnAppRoute() {
        RouteSamples.all.forEach { route ->
            assertEquals(route, json.decodeFromString(APP_ROUTE, json.encodeToString(APP_ROUTE, route)), "$route")
        }
    }

    @Test
    fun restoringAPairingNeverReplaysTheScannedLinkOrTheReturnAction() {
        val link = "https://example.org/pair#synthetic-secret"
        val route = AppRoutes.Pairing(link, appLink = true)
        val encoded = json.encodeToString(APP_ROUTE, route)
        assertFalse("synthetic-secret" in encoded)
        assertEquals(AppRoutes.Pairing(), json.decodeFromString(APP_ROUTE, encoded))
        assertEquals(link, route.link)
        val legacy = json.encodeToString(APP_ROUTE, AppRoutes.Pairing()).dropLast(1) +
            ""","link":"$link","appLink":true}"""
        assertEquals(AppRoutes.Pairing(), json.decodeFromString(APP_ROUTE, legacy))
    }

    @Test
    fun aFeatureKeyJoinsTheModule() {
        val module = appRouteSerializersModule({ subclass(FeatureSheet::class) })
        val featureJson = Json { serializersModule = module }
        val route: AppRoute = FeatureSheet(7, replyTo = "my")

        assertEquals(route, featureJson.decodeFromString(APP_ROUTE, featureJson.encodeToString(APP_ROUTE, route)))
        assertTrue(FeatureSheet::class in module.subclassesOf(AppRoute::class))
        assertTrue(AppRoutes.QrPass::class in module.subclassesOf(AppRoute::class))
    }

    @Test
    fun theWholeStackSurvivesTheSavedState() {
        val stack = ShellBackStack()
            .select(AppTab.SCHEDULE)
            .request(TabRequest.ScheduleToday)
            .request(TabRequest.SportLesson(42, predicted = true))
            .open(AppRoutes.UserProfile(100001))
            .open(AppRoutes.Settings())
            .open(AppRoutes.SubjectLinks(RouteSamples.links))
            .open(AppRoutes.LinkActions(RouteSamples.links, "link-1"))

        val encoded = json.encodeToString(ShellBackStack.serializer(), stack)
        val restored = json.decodeFromString(ShellBackStack.serializer(), encoded)

        assertEquals(stack, restored)
    }

    @Test
    fun keysDeclareTheirLayerAndOnlySheetsCarryASheetPolicy() {
        RouteSamples.all.forEach { route ->
            if (route.kind == RouteKind.SHEET) assertNotNull(route.sheetPolicy, "$route")
            else assertNull(route.sheetPolicy, "$route")
        }
        assertEquals(SheetPolicy.Dismissal.FORM, AppRoutes.ReviewEditor(RouteSamples.teacher).sheetPolicy.dismissal)
        assertEquals(
            SheetPolicy.Dismissal.FORM,
            RouteSamples.ofKind(RouteKind.SHEET).filterIsInstance<AppRoutes.RoomBookingForm>().single().sheetPolicy.dismissal,
        )
        assertEquals(
            listOf(AppRoutes.LessonDetails::class, AppRoutes.PendingSportDetails::class),
            RouteSamples.ofKind(RouteKind.SHEET)
                .filter { it.sheetPolicy?.height == SheetPolicy.Height.FULL }
                .map { it::class }
        )
        assertEquals(
            listOf(AppRoutes.Bell::class, AppRoutes.RequestDetails::class),
            RouteSamples.ofKind(RouteKind.SHEET).filter { it.sheetPolicy?.height == SheetPolicy.Height.TALL }.map { it::class }
        )
        assertEquals(
            listOf(27, 19, 4, 2),
            listOf(RouteKind.SCREEN, RouteKind.SHEET, RouteKind.DIALOG, RouteKind.GATE)
                .map { RouteSamples.ofKind(it).size }
        )
    }

    /**
     * Every tab root and screen has a pane role and nothing else has one (ADR 0045); the lists and the screens that
     * keep the whole window are exactly these, so either is a decision made here. Only a list has a placeholder.
     */
    @Test
    fun screensDeclareTheirPaneRoleAndOnlyListsHaveAPlaceholder() {
        RouteSamples.all.forEach { route ->
            val paired = route.kind == RouteKind.SCREEN || route.kind == RouteKind.TAB_ROOT
            if (paired) assertNotNull(route.paneRole, "$route") else assertNull(route.paneRole, "$route")
            if (route.paneRole != PaneRole.LIST) assertNull(route.panePlaceholder, "$route")
        }
        val roles = (RouteSamples.all + AppTab.entries.map(AppRoutes::TabRoot) + AppRoutes.Settings())
            .distinct()
            .filter { it.paneRole != PaneRole.DETAIL }
            .groupBy({ it.paneRole }) { if (it is AppRoutes.TabRoot) "TabRoot.${it.tab}" else it::class.simpleName }
        assertEquals(
            listOf(
                "Friends", "UserFriends", "UserProfile", "Devices", "Isu",
                "TabRoot.RECORDBOOK", "TabRoot.SCHEDULE", "TabRoot.ME", "Settings",
            ),
            roles[PaneRole.LIST]
        )
        assertEquals(
            listOf("TabRoot.SPORT", "ItmoWeb", "CampusMap", "TabRoot.HOME"),
            roles[PaneRole.FULL_WINDOW]
        )
        assertEquals(PaneRole.DETAIL, AppRoutes.Settings("PRIVACY").paneRole, "a settings page is not a list")
    }

    @Serializable
    private data class FeatureSheet(val lessonId: Long, val replyTo: String) : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val sheetPolicy get() = SheetPolicy(height = SheetPolicy.Height.TALL)
        override val exclusiveGroup get() = AppRoutes.SPORT_DETAILS_GROUP
    }

    private companion object {
        val APP_ROUTE = PolymorphicSerializer(AppRoute::class)
    }
}

@OptIn(ExperimentalSerializationApi::class)
private fun SerializersModule.subclassesOf(base: KClass<*>): Set<KClass<*>> {
    val found = mutableSetOf<KClass<*>>()
    dumpTo(object : SerializersModuleCollector {
        override fun <T : Any> contextual(
            kClass: KClass<T>,
            provider: (typeArgumentsSerializers: List<KSerializer<*>>) -> KSerializer<*>,
        ) = Unit

        override fun <Base : Any, Sub : Base> polymorphic(
            baseClass: KClass<Base>,
            actualClass: KClass<Sub>,
            actualSerializer: KSerializer<Sub>,
        ) {
            if (baseClass == base) found += actualClass
        }

        override fun <Base : Any> polymorphicDefaultSerializer(
            baseClass: KClass<Base>,
            defaultSerializerProvider: (value: Base) -> SerializationStrategy<Base>?,
        ) = Unit

        override fun <Base : Any> polymorphicDefaultDeserializer(
            baseClass: KClass<Base>,
            defaultDeserializerProvider: (className: String?) -> DeserializationStrategy<Base>?,
        ) = Unit
    })
    return found
}
