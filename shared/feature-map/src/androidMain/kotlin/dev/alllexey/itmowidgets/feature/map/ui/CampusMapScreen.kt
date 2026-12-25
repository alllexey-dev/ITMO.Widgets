package dev.alllexey.itmowidgets.feature.map.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.location.MapDestination
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButton
import dev.alllexey.itmowidgets.designsystem.components.buttons.ProgressButtonStyle
import dev.alllexey.itmowidgets.designsystem.components.buttons.TonalButton
import dev.alllexey.itmowidgets.designsystem.components.dialogs.ConfirmDialog
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenu
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuGroup
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuItem
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.kit.ChipSpec
import dev.alllexey.itmowidgets.designsystem.kit.FilterChips
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.kit.SearchField
import dev.alllexey.itmowidgets.designsystem.kit.contentColumn
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.map.domain.booking.SlotState
import dev.alllexey.itmowidgets.feature.map.presentation.BuildingChip
import dev.alllexey.itmowidgets.feature.map.presentation.CampusMapUiState
import dev.alllexey.itmowidgets.feature.map.presentation.LevelChip
import dev.alllexey.itmowidgets.feature.map.presentation.MapScene
import dev.alllexey.itmowidgets.feature.map.presentation.OwnBookingRow
import dev.alllexey.itmowidgets.feature.map.presentation.Place
import dev.alllexey.itmowidgets.feature.map.presentation.RoomAvailability
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingView
import dev.alllexey.itmowidgets.feature.map.presentation.RoomCard
import dev.alllexey.itmowidgets.feature.map.presentation.RouteEnd
import dev.alllexey.itmowidgets.feature.map.presentation.SearchResult
import dev.alllexey.itmowidgets.feature.map.presentation.SearchView
import dev.alllexey.itmowidgets.feature.map.presentation.TripStep
import dev.alllexey.itmowidgets.feature.map.presentation.TripView
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_back
import dev.alllexey.itmowidgets.shared.compose.strings.common_load_error_title
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.map_booking_book
import dev.alllexey.itmowidgets.shared.compose.strings.map_booking_error
import dev.alllexey.itmowidgets.shared.compose.strings.map_booking_loading
import dev.alllexey.itmowidgets.shared.compose.strings.map_booking_own
import dev.alllexey.itmowidgets.shared.compose.strings.map_buildings
import dev.alllexey.itmowidgets.shared.compose.strings.map_close
import dev.alllexey.itmowidgets.shared.compose.strings.map_fit_building
import dev.alllexey.itmowidgets.shared.compose.strings.map_floors
import dev.alllexey.itmowidgets.shared.compose.strings.map_loading
import dev.alllexey.itmowidgets.shared.compose.strings.map_no_plan_title
import dev.alllexey.itmowidgets.shared.compose.strings.map_north
import dev.alllexey.itmowidgets.shared.compose.strings.map_open_in_maps
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_badge_from
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_badge_to
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_from_here
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_here
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_next
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_not_found
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_pick_from
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_pick_hint
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_pick_on_plan
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_pick_to
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_previous
import dev.alllexey.itmowidgets.shared.compose.strings.map_route_swap
import dev.alllexey.itmowidgets.shared.compose.strings.map_search_empty
import dev.alllexey.itmowidgets.shared.compose.strings.map_search_hint
import dev.alllexey.itmowidgets.shared.compose.strings.map_search_other_buildings
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes
import dev.alllexey.itmowidgets.shared.designsystem.ic_arrow_back
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_left
import dev.alllexey.itmowidgets.shared.designsystem.ic_chevron_right
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.designsystem.ic_directions
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_event_available
import dev.alllexey.itmowidgets.shared.designsystem.ic_expand_more
import dev.alllexey.itmowidgets.shared.designsystem.ic_fit_screen
import dev.alllexey.itmowidgets.shared.designsystem.ic_keyboard_arrow_up
import dev.alllexey.itmowidgets.shared.designsystem.ic_location_on
import dev.alllexey.itmowidgets.shared.designsystem.ic_map
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import dev.alllexey.itmowidgets.shared.designsystem.ic_swap_vert
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What the map screen asks its route to do. */
data class CampusMapActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onBuilding: (Int) -> Unit = {},
    val onLevel: (Int) -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onPlace: (Place) -> Unit = {},
    val onResult: (SearchResult) -> Unit = {},
    val onRoute: () -> Unit = {},
    val onRouteFrom: () -> Unit = {},
    val onPick: (RouteEnd?) -> Unit = {},
    val onSwap: () -> Unit = {},
    val onFitBuilding: () -> Unit = {},
    val onStep: (Int) -> Unit = {},
    val onCloseTrip: () -> Unit = {},
    val onCloseRoom: () -> Unit = {},
    val onOpenMaps: (MapDestination) -> Unit = {},
    val onBookingDate: (LocalDate) -> Unit = {},
    val onBookingRetry: () -> Unit = {},
    val onBook: (RoomBookingFormArgs) -> Unit = {},
    val onCancelBooking: (Long) -> Unit = {},
    val onConfirmCancel: () -> Unit = {},
    val onDismissCancel: () -> Unit = {},
)

object CampusMapTestTags {
    const val MAP = "map.view"
    const val ROOM = "map.room"
    const val TRIP = "map.trip"
    const val SEARCH = "map.search"
    const val BOOKING = "map.booking"
    const val BOOK = "map.booking.book"
    const val CANCEL = "map.booking.cancel"
}

/**
 * The campus map (docs/features/map.md "Screen"), full screen: the plan under everything, the back button, the search,
 * the building pill and the place chips on top, the floors at the thumb, and a bottom sheet: the room, the route or the
 * places of a kind. Everything over the plan is opaque with a shadow, so it reads on any floor in either theme.
 * [map] draws the native plan; previews and screenshot tests pass a placeholder. [snackbarHostState] shows how a
 * cancellation from the card ended; [statusBar] is the height of the status bar the plan runs under; [panelExpanded]
 * opens the sheet pulled up, for previews.
 */
@Composable
fun CampusMapScreen(
    state: CampusMapUiState,
    actions: CampusMapActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    statusBar: Dp = 0.dp,
    panelExpanded: Boolean = false,
    map: @Composable (MapScene, MapChrome, Modifier) -> Unit,
) {
    Box(modifier.fillMaxSize().background(ItmoTheme.colorScheme.background)) {
        when (state) {
            CampusMapUiState.Loading -> ContentStateLoading(Modifier.fillMaxSize())
            is CampusMapUiState.Failed -> ContentState(
                title = stringResource(Res.string.common_load_error_title),
                icon = painterResource(KitRes.drawable.ic_error),
                modifier = Modifier.fillMaxSize(),
                description = state.error.toUiText().asString(),
                action = ContentStateAction(stringResource(Res.string.common_retry), actions.onRetry),
            )
            is CampusMapUiState.NoPlan -> ContentState(
                title = stringResource(Res.string.map_no_plan_title),
                icon = painterResource(KitRes.drawable.ic_map),
                modifier = Modifier.fillMaxSize(),
                description = state.building,
                action = state.destination?.let { ContentStateAction(stringResource(Res.string.map_open_in_maps), { actions.onOpenMaps(it) }) },
            )
            is CampusMapUiState.Plan -> PlanContent(state, actions, statusBar, panelExpanded, map)
        }
        if (state !is CampusMapUiState.Plan) {
            BackButton(actions.onBack, Modifier.padding(top = statusBar).padding(ItmoTheme.spacing.compact))
        }
        ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    (state as? CampusMapUiState.Plan)?.cancelQuestion?.let { question ->
        ConfirmDialog(
            title = RoomBookingTexts.cancelQuestion.asString(),
            confirmLabel = RoomBookingTexts.cancelAction.asString(),
            dismissLabel = stringResource(Res.string.common_back),
            onConfirm = actions.onConfirmCancel,
            onDismiss = actions.onDismissCancel,
            text = question.text.asString(),
            danger = true,
        )
    }
}

/** What the panel over the plan is about; its [key] tells one panel from the next. */
private sealed interface MapPanel {
    val key: Any

    data class OfRoom(val room: RoomCard) : MapPanel {
        override val key: Any get() = room.roomId
    }

    data class OfTrip(val trip: TripView) : MapPanel {
        override val key: Any get() = "trip"
    }

    data class OfPlace(val place: Place, val search: SearchView) : MapPanel {
        override val key: Any get() = place
    }

    data class OfNotice(val text: UiText) : MapPanel {
        override val key: Any get() = "notice"
    }
}

private fun panelOf(state: CampusMapUiState.Plan): MapPanel? {
    val place = state.search.places.firstOrNull { it.selected }
    return when {
        state.trip != null -> MapPanel.OfTrip(state.trip)
        place != null && !state.search.covered -> MapPanel.OfPlace(place.place, state.search)
        state.room != null -> MapPanel.OfRoom(state.room)
        state.notice != null -> MapPanel.OfNotice(state.notice)
        else -> null
    }
}

/**
 * The plan with its controls. The panel is Material's bottom sheet over a plan that stays in use: it follows the
 * finger, up for the rest of it and down to close; the floors ride on its edge. Typing opens the results over the plan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanContent(
    state: CampusMapUiState.Plan,
    actions: CampusMapActions,
    statusBar: Dp,
    panelExpanded: Boolean,
    map: @Composable (MapScene, MapChrome, Modifier) -> Unit,
) {
    val chrome = remember { MapChrome() }
    val density = LocalDensity.current
    val panel = panelOf(state)
    // The last panel stays drawn while the sheet slides away.
    val drawn = remember { mutableStateOf(panel) }.also { if (panel != null) it.value = panel }.value
    val latestPanel by rememberUpdatedState(panel)
    val latestActions by rememberUpdatedState(actions)
    val sheet = rememberStandardBottomSheetState(
        initialValue = when {
            panel == null -> SheetValue.Hidden
            panelExpanded -> SheetValue.Expanded
            else -> SheetValue.PartiallyExpanded
        },
        skipHiddenState = false,
    )
    LaunchedEffect(panel?.key) {
        if (panel == null) sheet.hide() else if (!panelExpanded) sheet.partialExpand()
    }
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.currentValue }.collect { value ->
            if (value != SheetValue.Hidden) return@collect
            when (val closed = latestPanel) {
                is MapPanel.OfRoom -> latestActions.onCloseRoom()
                is MapPanel.OfPlace -> latestActions.onPlace(closed.place)
                is MapPanel.OfTrip, is MapPanel.OfNotice, null -> Unit
            }
        }
    }
    var peekContent by remember { mutableStateOf(0.dp) }
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Half a pixel off, so the peek never equals the sheet's whole height: Material drops the PartiallyExpanded anchor
    // of such a sheet, and an animation on its way there ends without an offset and crashes the next layout.
    val peek = with(density) { (floor((SheetHandleHeight + peekContent + navigation).toPx()) + 0.5f).toDp() }
    SideEffect {
        chrome.bottom = (if (panel != null) peek else navigation).value.toDouble()
        chrome.end = FloorsInset.value.toDouble()
    }
    val scope = rememberCoroutineScope()
    BottomSheetScaffold(
        scaffoldState = rememberBottomSheetScaffoldState(sheet),
        sheetPeekHeight = peek,
        sheetShape = SheetShape,
        sheetContainerColor = ItmoTheme.colorScheme.surfaceContainerLow,
        sheetTonalElevation = 0.dp,
        sheetShadowElevation = 6.dp,
        // A route is closed on purpose, not by a swipe on the way.
        // The handle is drawn with the content: Material's slot makes it a button, and what it would do for a screen
        // reader the booking row and the close button do under their own names.
        sheetDragHandle = null,
        sheetSwipeEnabled = drawn !is MapPanel.OfTrip,
        containerColor = ItmoTheme.colorScheme.background,
        sheetContent = {
            val onPeek: (Int) -> Unit = { peekContent = with(density) { it.toDp() } }
            SheetHandle(visible = drawn !is MapPanel.OfTrip)
            when (drawn) {
                is MapPanel.OfRoom -> Room(drawn.room, actions, sheet.targetValue == SheetValue.Expanded, onPeek) { scope.launch { if (sheet.currentValue == SheetValue.Expanded) sheet.partialExpand() else sheet.expand() } }
                is MapPanel.OfTrip -> Trip(drawn.trip, actions, Modifier.onSizeChanged { onPeek(it.height) })
                is MapPanel.OfPlace -> Results(
                    drawn.search.results, emptyList(), actions.onResult,
                    Modifier.heightIn(max = ResultsHeight * 2).onSizeChanged { size -> onPeek(minOf(size.height, with(density) { ResultsHeight.roundToPx() })) },
                )
                is MapPanel.OfNotice -> Text(
                    drawn.text.asString(),
                    Modifier.fillMaxWidth().onSizeChanged { onPeek(it.height) }
                        .padding(horizontal = ItmoTheme.spacing.group).padding(bottom = ItmoTheme.spacing.group),
                    style = ItmoTheme.typography.bodyLarge,
                )
                null -> Spacer(Modifier.fillMaxWidth().height(1.dp))
            }
            Spacer(Modifier.height(navigation))
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            map(state.map, chrome, Modifier.fillMaxSize().testTag(CampusMapTestTags.MAP))
            Controls(state, actions, chrome, statusBar, Modifier.above(sheet, navigation))
            if (state.loading) Loading(Modifier.align(Alignment.Center))
        }
    }
}

/** As tall as what [sheet] leaves of the screen, so nothing ever sits under the panel; read while laying out only. */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.above(sheet: SheetState, navigation: Dp): Modifier = layout { measurable, constraints ->
    val free = constraints.maxHeight - navigation.roundToPx()
    // No offset before the first layout of the sheet.
    val edge = runCatching { sheet.requireOffset() }.getOrNull()?.roundToInt() ?: free
    val height = minOf(free, edge).coerceAtLeast(0)
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
private fun SheetHandle(visible: Boolean) {
    Box(Modifier.height(SheetHandleHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (visible) Box(Modifier.size(width = 32.dp, height = 4.dp).background(ItmoTheme.colorScheme.outlineVariant, CircleShape))
    }
}

/** The search on top, the floors and the camera's buttons at the thumb; while typing, the results over it all. */
@Composable
private fun Controls(state: CampusMapUiState.Plan, actions: CampusMapActions, chrome: MapChrome, statusBar: Dp, modifier: Modifier) {
    val spacing = ItmoTheme.spacing
    val density = LocalDensity.current
    val picking = state.trip?.picking
    val searchFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val searching = focused || state.search.query.isNotBlank()
    // Picking a route end starts in the search; a picked end or an opened result ends it and puts the keyboard away.
    LaunchedEffect(picking) { if (picking != null) searchFocus.requestFocus() else focus.clearFocus() }
    val endSearch = {
        focus.clearFocus()
        actions.onSearch("")
    }
    BackHandler(enabled = searching, onBack = endSearch)
    if (searching) {
        SearchResults(
            state,
            top = statusBar + SearchRowHeight,
            onResult = { result ->
                focus.clearFocus()
                actions.onResult(result)
            },
            onPlace = { place ->
                focus.clearFocus()
                actions.onPlace(place)
            },
            onPickOnPlan = { focus.clearFocus() },
        )
    }
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .onSizeChanged { size -> chrome.top = with(density) { size.height.toDp() }.value.toDouble() }
                .padding(top = statusBar + spacing.related),
            verticalArrangement = Arrangement.spacedBy(spacing.compact),
        ) {
            // Back and the search line up with the panel; the chips and the floors keep the width.
            Row(
                Modifier.contentColumn().padding(horizontal = spacing.compact),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.compact),
            ) {
                BackButton(if (searching) endSearch else actions.onBack)
                SearchField(
                    query = state.search.query,
                    onQueryChange = actions.onSearch,
                    placeholder = stringResource(
                        when (picking) {
                            RouteEnd.FROM -> Res.string.map_route_pick_from
                            RouteEnd.TO -> Res.string.map_route_pick_to
                            null -> Res.string.map_search_hint
                        },
                    ),
                    clearLabel = stringResource(Res.string.map_close),
                    modifier = Modifier.weight(1f).shadow(ChromeElevation, ItmoTheme.shapes.full).focusRequester(searchFocus)
                        .onFocusChanged { focused = it.hasFocus }
                        .testTag(CampusMapTestTags.SEARCH),
                )
            }
            if (!searching) Chips(state, showPlaces = state.trip == null, actions)
        }
        if (!searching) {
            BoxWithConstraints(Modifier.weight(1f).align(Alignment.End).padding(spacing.compact), contentAlignment = Alignment.BottomEnd) {
                // A tall panel leaves little room: the floors keep it, and pinching does what the button would.
                val hasFit = maxHeight >= FloorSize * state.levels.size + spacing.compact + FloorSize
                Column(verticalArrangement = Arrangement.spacedBy(spacing.compact), horizontalAlignment = Alignment.CenterHorizontally) {
                    chrome.turn?.let { turn -> Compass({ chrome.turn ?: turn }, onClick = { chrome.straighten() }) }
                    Floors(state.levels, actions.onLevel, Modifier.weight(1f, fill = false))
                    if (hasFit) FitButton(actions.onFitBuilding, Modifier)
                }
            }
        }
    }
}

/** The results over the plan while typing; before a letter is typed, the places of the building. */
@Composable
private fun SearchResults(
    state: CampusMapUiState.Plan,
    top: Dp,
    onResult: (SearchResult) -> Unit,
    onPlace: (Place) -> Unit,
    onPickOnPlan: () -> Unit,
) {
    val spacing = ItmoTheme.spacing
    val picking = state.trip?.picking != null
    val list = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) keyboard?.hide() }
    Surface(Modifier.fillMaxSize(), color = ItmoTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(top = top).imePadding()) {
            Results(
                state.search.results, state.search.elsewhere, onResult,
                Modifier.contentColumn().fillMaxHeight(), list,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + spacing.group,
                isEmpty = state.search.query.isNotBlank() && state.search.empty,
            ) {
                if (picking) {
                    item(key = "plan") { ListRow("default", stringResource(Res.string.map_route_pick_on_plan), null, onPickOnPlan) }
                } else if (state.search.query.isBlank()) {
                    items(state.search.places, key = { it.place }) { place ->
                        ListRow(place.icon, place.label.asString(), null) { if (!place.selected) onPlace(place.place) else onPickOnPlan() }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    ChromeButton(onBack, modifier) { Icon(painterResource(KitRes.drawable.ic_arrow_back), stringResource(Res.string.common_back)) }
}

/** The plan is turned: the needle points where its top is, a tap turns it back. */
@Composable
private fun Compass(turn: () -> Float, onClick: () -> Unit) {
    val label = stringResource(Res.string.map_north)
    val needle = ItmoTheme.colorScheme.error
    val tail = ItmoTheme.colorScheme.outline
    ChromeButton(onClick, Modifier.semantics { contentDescription = label }) {
        Canvas(Modifier.size(24.dp).graphicsLayer { rotationZ = -turn() }) {
            val half = size.width * 0.17f
            fun side(tip: Float) = Path().apply {
                moveTo(center.x, tip)
                lineTo(center.x - half, center.y)
                lineTo(center.x + half, center.y)
                close()
            }
            drawPath(side(size.height * 0.06f), needle)
            drawPath(side(size.height * 0.94f), tail)
        }
    }
}

/** A round button over the plan. */
@Composable
private fun ChromeButton(onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Surface(modifier, shape = CircleShape, color = ItmoTheme.colorScheme.surfaceContainerHigh, shadowElevation = ChromeElevation) {
        IconButton(onClick = onClick, content = icon)
    }
}

/** The building pill and the places with their marks. */
@Composable
private fun Chips(state: CampusMapUiState.Plan, showPlaces: Boolean, actions: CampusMapActions) {
    val spacing = ItmoTheme.spacing
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = spacing.compact, vertical = spacing.related),
        horizontalArrangement = Arrangement.spacedBy(spacing.compact),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BuildingPill(state.buildings, actions.onBuilding)
        if (showPlaces) {
            state.search.places.forEach { place ->
                MapChip(place.label.asString(), place.selected, onClick = { actions.onPlace(place.place) }) {
                    MapMark(place.icon, ChipIconSize)
                }
            }
        }
    }
}

@Composable
private fun BuildingPill(buildings: List<BuildingChip>, onBuilding: (Int) -> Unit) {
    val current = buildings.firstOrNull { it.selected } ?: return
    var open by remember { mutableStateOf(false) }
    val name = stringResource(Res.string.map_buildings)
    Box {
        MapChip(
            current.label,
            selected = false,
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = "$name: ${current.label}" },
            trailing = { Icon(painterResource(KitRes.drawable.ic_expand_more), null, Modifier.size(18.dp)) },
        ) {
            Icon(painterResource(KitRes.drawable.ic_location_on), null, Modifier.size(ChipIconSize), tint = ItmoTheme.colorScheme.primary)
        }
        ItmoMenu(
            expanded = open,
            onDismissRequest = { open = false },
            groups = listOf(
                ItmoMenuGroup(buildings.map { building -> ItmoMenuItem(building.label, { onBuilding(building.id) }, selected = building.selected) }),
            ),
        )
    }
}

/** A chip over the plan: an opaque surface with a shadow, the accent's container when [selected]. */
@Composable
private fun MapChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    leading: @Composable () -> Unit,
) {
    val colors = ItmoTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        shape = ItmoTheme.shapes.full,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        shadowElevation = ChromeElevation,
    ) {
        Row(
            Modifier.heightIn(min = ChipHeight)
                .padding(start = ItmoTheme.spacing.compact, end = if (trailing != null) ItmoTheme.spacing.compact else ItmoTheme.spacing.content),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
        ) {
            leading()
            Text(label, style = ItmoTheme.typography.labelLarge, maxLines = 1)
            trailing?.invoke()
        }
    }
}

/** The camera back to the whole building. */
@Composable
private fun FitButton(onFit: () -> Unit, modifier: Modifier) {
    ChromeButton(onFit, modifier) { Icon(painterResource(KitRes.drawable.ic_fit_screen), stringResource(Res.string.map_fit_building)) }
}

/** A plan that takes a moment says nothing; the pill is for a download. */
@Composable
private fun Loading(modifier: Modifier) {
    val inspection = LocalInspectionMode.current
    var late by remember { mutableStateOf(inspection) }
    LaunchedEffect(Unit) {
        delay(LoadingDelay)
        late = true
    }
    if (!late) return
    Surface(modifier, shape = ItmoTheme.shapes.full, color = ItmoTheme.colorScheme.surfaceContainerHigh, shadowElevation = ChromeElevation) {
        Row(
            Modifier.padding(horizontal = ItmoTheme.spacing.group, vertical = ItmoTheme.spacing.content),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(Res.string.map_loading), style = ItmoTheme.typography.labelLarge)
        }
    }
}

/**
 * The floors, the highest on top. A tap picks one; a finger that slides along the column goes through them with a tick
 * on each. A dot marks a floor the route passes or a chosen kind of place is on.
 */
@Composable
private fun Floors(levels: List<LevelChip>, onLevel: (Int) -> Unit, modifier: Modifier) {
    if (levels.size < 2) return
    val colors = ItmoTheme.colorScheme
    val label = stringResource(Res.string.map_floors)
    val shown = levels.asReversed()
    val selected = shown.indexOfFirst { it.selected }.coerceAtLeast(0)
    val latest by rememberUpdatedState(shown)
    val haptic = LocalHapticFeedback.current
    val mark by animateDpAsState(FloorSize * selected, spring(stiffness = Spring.StiffnessMediumLow), label = "floor")
    Surface(
        modifier.semantics { contentDescription = label },
        shape = ItmoTheme.shapes.extraLarge,
        color = colors.surfaceContainerHigh,
        shadowElevation = ChromeElevation,
    ) {
        BoxWithConstraints {
            val fits = constraints.maxHeight >= with(LocalDensity.current) { (FloorSize * shown.size).roundToPx() }
            // Sliding picks a floor only while every one is in sight; in a low window the column scrolls instead.
            val gestures = if (!fits) {
                Modifier.verticalScroll(rememberScrollState())
            } else {
                Modifier.pointerInput(shown.size) {
                    detectVerticalDragGestures { change, _ ->
                        val index = (change.position.y / size.height * latest.size).toInt().coerceIn(latest.indices)
                        if (!latest[index].selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onLevel(latest[index].level)
                        }
                        change.consume()
                    }
                }
            }
            Box(gestures) {
                Box(Modifier.offset { IntOffset(0, mark.roundToPx()) }.size(FloorSize).padding(ItmoTheme.spacing.related).background(colors.primary, CircleShape))
                Column {
                    shown.forEach { level ->
                        Box(
                            Modifier
                                .size(FloorSize)
                                .clip(CircleShape)
                                .clickable(role = Role.Tab) { onLevel(level.level) }
                                .semantics { this.selected = level.selected },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                level.label.asString(),
                                color = if (level.selected) colors.onPrimary else colors.onSurfaceVariant,
                                style = ItmoTheme.typography.titleMedium,
                                fontWeight = if (level.selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                            if (level.marked) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = ItmoTheme.spacing.compact)
                                        .size(5.dp)
                                        .background(if (level.selected) colors.onPrimary else colors.primary, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The room: its mark, number and floor, `Сюда` and `Отсюда`; for a room MyITMO lets the student book, whether it is
 * free, and in the rest of the panel ([onMore]) the days, the hours and the student's own bookings. [onPeek] gets the
 * height of what shows before the panel is pulled up.
 */
@Composable
private fun Room(room: RoomCard, actions: CampusMapActions, expanded: Boolean, onPeek: (Int) -> Unit, onMore: () -> Unit) {
    val spacing = ItmoTheme.spacing
    Column(Modifier.fillMaxWidth().testTag(CampusMapTestTags.ROOM).verticalScroll(rememberScrollState())) {
        Column(Modifier.onSizeChanged { onPeek(it.height) }.padding(bottom = spacing.compact)) {
            Row(Modifier.padding(start = spacing.group, end = spacing.related), verticalAlignment = Alignment.CenterVertically) {
                MapMark(room.icon, 40.dp)
                Column(Modifier.weight(1f).padding(start = spacing.content)) {
                    Text(room.title.asString(), style = ItmoTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(room.subtitle.asString(), color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    room.note?.let { Text(it.asString(), color = ItmoTheme.colorScheme.tertiary, style = ItmoTheme.typography.bodyMedium) }
                }
                IconButton(onClick = actions.onCloseRoom) { Icon(painterResource(KitRes.drawable.ic_close), stringResource(Res.string.map_close)) }
            }
            Row(
                Modifier.padding(horizontal = spacing.group).padding(top = spacing.content, bottom = spacing.related),
                horizontalArrangement = Arrangement.spacedBy(spacing.compact),
            ) {
                Button(onClick = actions.onRoute, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(KitRes.drawable.ic_directions), null, Modifier.size(18.dp))
                    Text(stringResource(Res.string.map_route_here), Modifier.padding(start = spacing.compact))
                }
                TonalButton(onClick = actions.onRouteFrom, modifier = Modifier.weight(1f)) {
                    Text(stringResource(Res.string.map_route_from_here))
                }
            }
            room.booking?.let { BookingSummary(it, expanded, onMore) }
        }
        room.booking?.let { Booking(it, actions) }
    }
}

/** `Бронь до 21 декабря` and the picked day in words; a tap pulls the panel up, or back when [expanded]. */
@Composable
private fun BookingSummary(booking: RoomBookingView, expanded: Boolean, onMore: () -> Unit) {
    val spacing = ItmoTheme.spacing
    val colors = ItmoTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onMore).heightIn(min = spacing.touchTarget)
            .padding(horizontal = spacing.group, vertical = spacing.related),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.content),
    ) {
        Icon(painterResource(KitRes.drawable.ic_event_available), null, tint = colors.primary)
        Column(Modifier.weight(1f)) {
            Text(booking.title.asString(), color = colors.primary, style = ItmoTheme.typography.labelLarge)
            (booking.availability as? RoomAvailability.Ready)?.let {
                Text(it.summary.asString(), color = colors.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(painterResource(KitRes.drawable.ic_keyboard_arrow_up), null, Modifier.rotate(if (expanded) 180f else 0f), tint = colors.onSurfaceVariant)
    }
}

/**
 * The bookable days, and the picked day from 08:00 to 23:00 as a strip of half hours:
 * free in green, taken in grey, gone by in the faint surface; the free time in words under it is what TalkBack reads.
 * Then `Забронировать` for the picked day (or that the room is booked on my.itmo.ru) and the student's own bookings
 * of the room with `Отменить бронь`.
 */
@Composable
private fun Booking(booking: RoomBookingView, actions: CampusMapActions) {
    val spacing = ItmoTheme.spacing
    val colors = ItmoTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().testTag(CampusMapTestTags.BOOKING).padding(bottom = spacing.related),
        verticalArrangement = Arrangement.spacedBy(spacing.compact),
    ) {
        FilterChips(
            chips = booking.days.map { ChipSpec(it.label.asString(), it.selected) },
            onClick = { index -> actions.onBookingDate(booking.days[index].date) },
            modifier = Modifier.padding(horizontal = spacing.group),
        )
        BookingDay(booking.availability, actions.onBookingRetry)
        TonalButton(
            onClick = { actions.onBook(booking.form) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.group).testTag(CampusMapTestTags.BOOK),
        ) { Text(stringResource(Res.string.map_booking_book)) }
        if (booking.own.isNotEmpty()) {
            Text(
                stringResource(Res.string.map_booking_own),
                Modifier.padding(horizontal = spacing.group).padding(top = spacing.compact),
                color = colors.primary,
                style = ItmoTheme.typography.labelLarge,
            )
            booking.own.forEach { OwnBooking(it, actions.onCancelBooking) }
        }
    }
}

/** An own booking of the room: when and its status, `Отменить бронь` while MyITMO lets it be cancelled. */
@Composable
private fun OwnBooking(row: OwnBookingRow, onCancel: (Long) -> Unit) {
    val spacing = ItmoTheme.spacing
    // The text over its button, so a narrow window or a large font never squeezes either.
    Column(Modifier.fillMaxWidth().padding(start = spacing.group, end = spacing.related)) {
        Text(row.text.asString(), Modifier.padding(end = spacing.compact), style = ItmoTheme.typography.bodyMedium)
        if (row.cancellable) {
            ProgressButton(
                label = RoomBookingTexts.cancelAction.asString(),
                onClick = { onCancel(row.id) },
                modifier = Modifier.align(Alignment.End).testTag(CampusMapTestTags.CANCEL),
                inProgress = row.cancelling,
                style = ProgressButtonStyle.Text,
            )
        }
    }
}

/**
 * The picked day of a bookable room from 08:00 to 23:00 as a strip of half hours (free in green, taken in grey, gone
 * by in the faint surface) with the free time in words under it, which is what TalkBack reads; on its way, or failed
 * with `Повторить` ([onRetry]). The room card and the booking form share it.
 */
@Composable
internal fun BookingDay(availability: RoomAvailability, onRetry: () -> Unit) {
    val spacing = ItmoTheme.spacing
    val colors = ItmoTheme.colorScheme
    when (val day = availability) {
        RoomAvailability.Loading -> Row(
            Modifier.padding(horizontal = spacing.group).heightIn(min = spacing.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.content),
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(stringResource(Res.string.map_booking_loading), color = colors.onSurfaceVariant, style = ItmoTheme.typography.bodyMedium)
        }
        RoomAvailability.Failed -> Row(
            Modifier.padding(start = spacing.group, end = spacing.related),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.map_booking_error),
                Modifier.weight(1f),
                color = colors.onSurfaceVariant,
                style = ItmoTheme.typography.bodyMedium,
            )
            TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
        }
        is RoomAvailability.Ready -> {
            Column(Modifier.padding(horizontal = spacing.group).clearAndSetSemantics {}) {
                Row(
                    Modifier.fillMaxWidth().height(SlotStripHeight).clip(ItmoTheme.shapes.small),
                    horizontalArrangement = Arrangement.spacedBy(SlotGap),
                ) {
                    day.slots.forEach { slot ->
                        Box(Modifier.weight(1f).fillMaxHeight().background(slotColor(slot.state)))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = spacing.related), horizontalArrangement = Arrangement.SpaceBetween) {
                    day.ticks.forEach { Text(it, color = colors.onSurfaceVariant, style = ItmoTheme.typography.labelSmall) }
                }
            }
            Text(
                day.summary.asString(),
                Modifier.padding(horizontal = spacing.group),
                style = ItmoTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun slotColor(state: SlotState): Color = when (state) {
    SlotState.FREE -> ItmoTheme.extendedColors.success
    SlotState.BUSY -> ItmoTheme.colorScheme.outline
    SlotState.PAST -> ItmoTheme.colorScheme.surfaceContainerHighest
}

/**
 * The route: А and Б in one line with the swap (either end opens the search to pick it again), then the shown step
 * with its mark, the progress and the arrows; while picking an end, a hint that a tap on the plan does it too.
 */
@Composable
private fun Trip(trip: TripView, actions: CampusMapActions, modifier: Modifier) {
    val spacing = ItmoTheme.spacing
    Column(modifier.fillMaxWidth().testTag(CampusMapTestTags.TRIP).padding(bottom = spacing.content)) {
        Row(
            Modifier.padding(start = spacing.compact, end = spacing.related),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.related),
        ) {
            Endpoint(RouteEnd.FROM, trip.from, trip.picking == RouteEnd.FROM, actions.onPick, Modifier.weight(1f))
            IconButton(onClick = actions.onSwap, enabled = trip.to != null) {
                Icon(painterResource(KitRes.drawable.ic_swap_vert), stringResource(Res.string.map_route_swap), Modifier.rotate(90f))
            }
            Endpoint(RouteEnd.TO, trip.to, trip.picking == RouteEnd.TO, actions.onPick, Modifier.weight(1f))
            IconButton(onClick = actions.onCloseTrip) { Icon(painterResource(KitRes.drawable.ic_close), stringResource(Res.string.map_close)) }
        }
        val step = trip.step
        when {
            trip.picking != null -> Hint(stringResource(Res.string.map_route_pick_hint))
            trip.notFound -> Hint(stringResource(Res.string.map_route_not_found))
            step != null -> Step(trip, step, actions)
            else -> Hint(stringResource(Res.string.map_route_pick_hint))
        }
    }
}

@Composable
private fun Endpoint(end: RouteEnd, text: UiText?, picking: Boolean, onPick: (RouteEnd) -> Unit, modifier: Modifier) {
    val colors = ItmoTheme.colorScheme
    val placeholder = stringResource(if (end == RouteEnd.FROM) Res.string.map_route_pick_from else Res.string.map_route_pick_to)
    Row(
        modifier
            .clip(ItmoTheme.shapes.full)
            .background(if (picking) colors.primaryContainer else colors.surfaceContainerHighest)
            .clickable(onClickLabel = placeholder) { onPick(end) }
            .heightIn(min = EndpointHeight)
            .padding(horizontal = ItmoTheme.spacing.compact),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
    ) {
        Box(Modifier.size(20.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(
                stringResource(if (end == RouteEnd.FROM) Res.string.map_route_badge_from else Res.string.map_route_badge_to),
                color = colors.onPrimary,
                style = ItmoTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text?.asString() ?: placeholder,
            color = when {
                picking -> colors.onPrimaryContainer
                text == null -> colors.onSurfaceVariant
                else -> colors.onSurface
            },
            style = ItmoTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Step(trip: TripView, step: TripStep, actions: CampusMapActions) {
    val spacing = ItmoTheme.spacing
    Row(
        Modifier.padding(horizontal = spacing.group).padding(top = spacing.compact),
        horizontalArrangement = Arrangement.spacedBy(spacing.related),
    ) {
        trip.steps.indices.forEach { index ->
            Box(
                Modifier.weight(1f).height(4.dp).background(
                    if (index <= trip.current) ItmoTheme.colorScheme.primary else ItmoTheme.colorScheme.outlineVariant,
                    CircleShape,
                ),
            )
        }
    }
    Row(Modifier.padding(start = spacing.group, end = spacing.related, top = spacing.compact), verticalAlignment = Alignment.CenterVertically) {
        MapMark(step.kind.icon, 36.dp)
        Column(Modifier.weight(1f).padding(start = spacing.content)) {
            Text(
                "${step.counter.asString()} · ${step.title.asString()}",
                color = ItmoTheme.colorScheme.onSurfaceVariant,
                style = ItmoTheme.typography.labelMedium,
                maxLines = 1,
            )
            Text(step.text.asString(), style = ItmoTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        step.destination?.let { destination ->
            IconButton(onClick = { actions.onOpenMaps(destination) }) {
                Icon(painterResource(KitRes.drawable.ic_open_in_new), stringResource(Res.string.map_open_in_maps), tint = ItmoTheme.colorScheme.primary)
            }
        }
        IconButton(onClick = { actions.onStep(trip.current - 1) }, enabled = trip.current > 0) {
            Icon(painterResource(KitRes.drawable.ic_chevron_left), stringResource(Res.string.map_route_previous))
        }
        IconButton(onClick = { actions.onStep(trip.current + 1) }, enabled = trip.current < trip.steps.lastIndex) {
            Icon(painterResource(KitRes.drawable.ic_chevron_right), stringResource(Res.string.map_route_next))
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = ItmoTheme.spacing.group, vertical = ItmoTheme.spacing.compact),
        color = ItmoTheme.colorScheme.onSurfaceVariant,
        style = ItmoTheme.typography.bodyMedium,
    )
}

/** Found places as a list; [head] comes before them. */
@Composable
private fun Results(
    results: List<SearchResult>,
    elsewhere: List<SearchResult>,
    onResult: (SearchResult) -> Unit,
    modifier: Modifier,
    state: LazyListState = rememberLazyListState(),
    bottom: Dp = 0.dp,
    isEmpty: Boolean = false,
    head: LazyListScope.() -> Unit = {},
) {
    if (isEmpty) return Hint(stringResource(Res.string.map_search_empty))
    LazyColumn(modifier.fillMaxWidth(), state, contentPadding = PaddingValues(bottom = bottom)) {
        head()
        items(results, key = { "here-${it.roomId}" }) { ListRow(it.icon, it.title.asString(), it.subtitle.asString()) { onResult(it) } }
        if (elsewhere.isNotEmpty()) {
            item(key = "elsewhere") {
                Text(
                    stringResource(Res.string.map_search_other_buildings),
                    Modifier.padding(horizontal = ItmoTheme.spacing.group, vertical = ItmoTheme.spacing.compact),
                    color = ItmoTheme.colorScheme.primary,
                    style = ItmoTheme.typography.labelLarge,
                )
            }
            items(elsewhere, key = { "there-${it.buildingId}-${it.roomId}" }) { ListRow(it.icon, it.title.asString(), it.subtitle.asString()) { onResult(it) } }
        }
    }
}

@Composable
private fun ListRow(mark: String, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ItmoTheme.spacing.touchTarget + ItmoTheme.spacing.compact)
            .clickable(onClick = onClick)
            .padding(horizontal = ItmoTheme.spacing.group, vertical = ItmoTheme.spacing.related),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
    ) {
        MapMark(mark, 32.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = ItmoTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, color = ItmoTheme.colorScheme.onSurfaceVariant, style = ItmoTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The map's place in previews and screenshot tests, where no GL view renders. */
@Composable
fun MapPlaceholder(modifier: Modifier) {
    Box(modifier.background(ItmoTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Icon(painterResource(KitRes.drawable.ic_map), null, Modifier.widthIn(max = 48.dp), tint = ItmoTheme.colorScheme.outline)
    }
}

private val ChromeElevation = 3.dp
private val ChipHeight = 36.dp
private val ChipIconSize = 24.dp
private val FloorSize = 48.dp
private val EndpointHeight = 40.dp
private val ResultsHeight = 280.dp
private val SheetHandleHeight = 20.dp
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
/** The search row with its paddings, over the list of results. */
private val SearchRowHeight = 68.dp
/** What the floors cover at the end edge. */
private val FloorsInset = 64.dp
private const val LoadingDelay = 300L
private val SlotStripHeight = 20.dp
private val SlotGap = 1.dp
