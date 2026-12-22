import Shared
import SwiftUI

/// The campus map (`AppRoutes.CampusMap`, docs/features/map.md) over the shared `CampusMapViewModel`: the native plan
/// under everything, the search, the building pill and the place chips on top, the floors at the thumb, a glass panel
/// with the room, the route or the places of a kind at the bottom. "Open in Maps" (no plan, the city step) opens Apple Maps through `PlatformActions`.
/// `map_booking_book` on a bookable room opens the booking form (`AppRoutes.RoomBookingForm`); an own booking of the
/// room is cancelled after `room_booking_cancel_question`, and how that ended shows at the bottom.
struct CampusMapScreen: View {
    @State private var model: ObservableViewModel<CampusMapViewModel, CampusMapUiState>
    @State private var messages = ScheduleMessages()
    @Environment(AppRouter.self) private var router

    init(route: AppRoutes.CampusMap) {
        _model = State(initialValue: ObservableViewModel(state: \.uiState) { store in
            let parameters: [Any?] = CampusMapIosModuleKt.campusMapParameters(route: route)
            guard let model = store.resolve(type: CampusMapViewModel.self, parameters: parameters) as? CampusMapViewModel else {
                preconditionFailure("Koin resolved no CampusMapViewModel")
            }
            return model
        })
    }

    var body: some View {
        let viewModel = model.viewModel
        CampusMapContent(
            state: model.state,
            actions: CampusMapContentActions(
                retry: { viewModel.retry() },
                building: { viewModel.selectBuilding(buildingId: $0) },
                level: { viewModel.selectLevel(level: $0) },
                search: { viewModel.search(query: $0) },
                place: { viewModel.selectPlace(place: $0) },
                result: { viewModel.openResult(result: $0) },
                route: { viewModel.route() },
                routeFrom: { viewModel.routeFrom() },
                pick: { viewModel.pick(end: $0) },
                swap: { viewModel.swap() },
                fitBuilding: { viewModel.fitBuilding() },
                step: { viewModel.step(index: $0) },
                closeTrip: { viewModel.closeTrip() },
                closeRoom: { viewModel.closeRoom() },
                bookingDate: { viewModel.pickBookingDate(date: $0) },
                retryBooking: { viewModel.retryBooking() },
                book: { router.open(AppRoutes.RoomBookingForm(args: $0)) },
                cancelBooking: { viewModel.askCancel(bookingId: $0) },
                openMaps: { destination in
                    guard let actions = IosKoin.shared.get(protocol: PlatformActions.self) as? PlatformActions else { return }
                    _ = actions.openMap(destination: destination)
                }
            )
        ) { scene, chrome in
            IndoorMapView(scene: scene, chrome: chrome) { viewModel.tap(point: $0, zoom: $1) }
        }
        .campusMapChrome()
        .alert(
            Text(verbatim: AppStrings.string("room_booking_cancel_question")),
            isPresented: Binding(
                get: { cancelQuestion != nil },
                set: { if !$0 { viewModel.dismissCancel() } }
            ),
            presenting: cancelQuestion
        ) { _ in
            Button(role: .destructive) { viewModel.confirmCancel() } label: {
                Text(verbatim: AppStrings.string("room_booking_cancel_action"))
            }
            Button(role: .cancel) { viewModel.dismissCancel() } label: {
                Text(verbatim: AppStrings.string("common_back"))
            }
        } message: { question in
            Text(verbatim: question.text.resolved)
        }
        .observing(model)
        .onEvents(of: model, \.events) { event in
            switch onEnum(of: event) {
            case let .message(message): messages.show(message.text.resolved)
            }
        }
        .scheduleMessages(messages)
        // A container, so its buttons keep identifiers of their own.
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("map")
    }

    private var cancelQuestion: BookingCancelQuestion? { (model.state as? CampusMapUiStatePlan)?.cancelQuestion }
}

extension View {
    /// The map's bar: the system bar with the back button and an inline title. The shell drops the tab bar, the pass
    /// accessory and the demo banner for it (`RouteTarget.fullScreen`).
    func campusMapChrome() -> some View {
        navigationTitle(Text(verbatim: AppStrings.string("map_title")))
            .toolbarTitleDisplayMode(.inline)
            // The plan runs under the bar: its buttons are glass of their own.
            .toolbarBackgroundVisibility(.hidden, for: .navigationBar)
    }
}

/// What the map asks its host to do.
struct CampusMapContentActions {
    var retry: () -> Void = {}
    var building: (Int32) -> Void = { _ in }
    var level: (Int32) -> Void = { _ in }
    var search: (String) -> Void = { _ in }
    var place: (Place) -> Void = { _ in }
    var result: (SearchResult) -> Void = { _ in }
    var route: () -> Void = {}
    var routeFrom: () -> Void = {}
    var pick: (RouteEnd?) -> Void = { _ in }
    var swap: () -> Void = {}
    var fitBuilding: () -> Void = {}
    var step: (Int32) -> Void = { _ in }
    var closeTrip: () -> Void = {}
    var closeRoom: () -> Void = {}
    var bookingDate: (Kotlinx_datetimeLocalDate) -> Void = { _ in }
    var retryBooking: () -> Void = {}
    var book: (RoomBookingFormArgs) -> Void = { _ in }
    var cancelBooking: (Int64) -> Void = { _ in }
    var openMaps: (MapDestination) -> Void = { _ in }
}

/// The map without the ViewModel; [map] draws the native plan, snapshot tests pass `MapPlaceholder`; `isPulledUp`
/// opens the panel at its full height, for them.
struct CampusMapContent<Map: View>: View {
    let state: CampusMapUiState
    var actions = CampusMapContentActions()
    var isPulledUp = false
    @ViewBuilder let map: (MapScene, MapChrome) -> Map

    var body: some View {
        switch onEnum(of: state) {
        case .loading:
            ItmoLoadingView()
        case let .failed(failed):
            ItmoErrorView(
                title: AppStrings.string("common_load_error_title"),
                description: AppErrorTextsKt.toUiText(failed.error).resolved,
                retry: actions.retry
            )
        case let .noPlan(noPlan):
            ItmoEmptyView(
                symbol: .map,
                title: AppStrings.string("map_no_plan_title"),
                description: noPlan.building,
                action: noPlan.destination.map { destination in
                    (title: AppStrings.string("map_open_in_maps"), run: { actions.openMaps(destination) })
                }
            )
        case let .plan(plan):
            PlanView(plan: plan, actions: actions, isPulledUp: isPulledUp, map: map)
        }
    }
}

/// The plan with its controls: the search in the bar, the building and the places under it, the floors and the
/// camera's buttons at the thumb, and a glass panel that follows the finger: the room, the route or the places of a
/// kind. Typing opens the results over the plan.
private struct PlanView<Map: View>: View {
    let plan: CampusMapUiStatePlan
    let actions: CampusMapContentActions
    var isPulledUp = false
    let map: (MapScene, MapChrome) -> Map
    @Environment(\.colorScheme) private var colorScheme
    @State private var chrome = MapChrome()
    @State private var safeArea = EdgeInsets()
    @State private var topHeight: CGFloat = 0
    @State private var panelHeight: CGFloat = 0
    @State private var freeHeight: CGFloat = 0
    @State private var searchFocused = false
    @State private var width: CGFloat = 0

    var body: some View {
        ZStack(alignment: .bottom) {
            map(plan.map, chrome).ignoresSafeArea()
            statusShade
            if searching {
                searchResults
            } else {
                VStack(spacing: 0) {
                    sideControls
                    if let panel {
                        panelView(panel)
                            .id(panel.key)
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                }
            }
            if plan.loading { loading.frame(maxHeight: .infinity) }
        }
        .animation(.snappy(duration: 0.3), value: panel?.key)
        .overlay(alignment: .top) {
            if !searching {
                chips.onGeometryChange(for: CGFloat.self, of: \.size.height) { topHeight = $0 }
            }
        }
        .onGeometryChange(for: CGSize.self, of: \.size) { size in
            freeHeight = size.height
            width = size.width
        }
        .onGeometryChange(for: EdgeInsets.self, of: \.safeAreaInsets) { safeArea = $0 }
        .onChange(of: covered, initial: true) { _, insets in chrome.insets = insets }
        // The panel stays under the keyboard: while typing, the results are what matters.
        .ignoresSafeArea(.keyboard)
        .toolbar {
            ToolbarItem(placement: .principal) { searchField }
            if searching {
                ToolbarItem(placement: .topBarTrailing) {
                    Button { cancelSearch() } label: { AppSymbol.close.image }
                        .accessibilityLabel(AppStrings.string("map_close"))
                        .accessibilityIdentifier("map.search.cancel")
                }
            }
        }
        // Picking a route end starts in the search, where most ends are found.
        .onChange(of: plan.trip?.picking) { _, picking in
            if picking != nil { searchFocused = true } else { endSearch() }
        }
    }

    private var picking: RouteEnd? { plan.trip?.picking }
    private var searching: Bool { searchFocused || !plan.search.query.isEmpty }

    /// What covers the plan, for its camera.
    private var covered: EdgeInsets {
        EdgeInsets(
            top: safeArea.top + topHeight,
            leading: 0,
            bottom: safeArea.bottom + (panel == nil ? 0 : panelHeight + ItmoSpacing.compact),
            trailing: 60
        )
    }

    /// An opened result or a picked route end ends the search: the keyboard goes away.
    private func endSearch() {
        searchFocused = false
    }

    private func cancelSearch() {
        searchFocused = false
        actions.search("")
    }

    // MARK: Search

    private var searchField: some View {
        MapSearchField(
            placeholder: AppStrings.string(searchPlaceholder),
            query: Binding(get: { plan.search.query }, set: { actions.search($0) }),
            isFocused: $searchFocused
        )
        // The bar gives its middle item only as much as it asks for: everything next to the round buttons.
        .frame(width: max(width - 2 * ItmoSpacing.screenMargin - (searching ? 2 : 1) * Self.barButton, 120))
    }

    private static var barButton: CGFloat { 56 }

    private var searchPlaceholder: String {
        switch picking {
        case .from: "map_route_pick_from"
        case .to: "map_route_pick_to"
        default: "map_search_hint"
        }
    }

    /// The results over the plan while typing; before a letter is typed, the places of the building.
    private var searchResults: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                if picking != nil {
                    row(icon: "default", title: AppStrings.string("map_route_pick_on_plan"), subtitle: nil) { searchFocused = false }
                        .accessibilityIdentifier("map.pick.plan")
                } else if plan.search.query.isEmpty {
                    ForEach(plan.search.places, id: \.place) { place in
                        row(icon: place.icon, title: place.label.resolved, subtitle: nil) {
                            searchFocused = false
                            if !place.selected { actions.place(place.place) }
                        }
                    }
                }
                if !plan.search.query.isEmpty, plan.search.empty {
                    hint("map_search_empty")
                } else {
                    resultRows
                }
            }
            .padding(.vertical, ItmoSpacing.compact)
        }
        .scrollDismissesKeyboard(.immediately)
        .background(ItmoColor.surface)
    }

    @ViewBuilder private var resultRows: some View {
        ForEach(plan.search.results, id: \.roomId) { resultRow($0) }
        if !plan.search.elsewhere.isEmpty {
            Text(verbatim: AppStrings.string("map_search_other_buildings"))
                .font(.itmo(.labelLarge, emphasized: true))
                .foregroundStyle(ItmoColor.primary)
                .padding(.horizontal, ItmoSpacing.group)
                .padding(.vertical, ItmoSpacing.compact)
            ForEach(plan.search.elsewhere, id: \.self) { resultRow($0) }
        }
    }

    private func resultRow(_ result: SearchResult) -> some View {
        row(icon: result.icon, title: result.title.resolved, subtitle: result.subtitle.resolved) {
            endSearch()
            actions.result(result)
        }
        .accessibilityIdentifier("map.result")
    }

    private func row(icon: String, title: String, subtitle: String?, run: @escaping () -> Void) -> some View {
        Button(action: run) {
            HStack(spacing: ItmoSpacing.content) {
                MapMark(name: icon, size: 32)
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: title).font(.itmo(.bodyLarge)).lineLimit(1)
                    if let subtitle {
                        Text(verbatim: subtitle).font(.itmo(.bodySmall)).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, ItmoSpacing.group)
            .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    // MARK: Over the plan

    /// The clock stays readable over the names of rooms.
    private var statusShade: some View {
        LinearGradient(
            stops: [.init(color: planBackground.opacity(0.92), location: 0.55), .init(color: planBackground.opacity(0), location: 1)],
            startPoint: .top, endPoint: .bottom
        )
        .frame(height: max(safeArea.top - 44, 0))
        .frame(maxHeight: .infinity, alignment: .top)
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }

    private var planBackground: Color { MapColor.background(dark: colorScheme == .dark) }

    /// The building pill and the places with their marks.
    private var chips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: ItmoSpacing.compact) {
                buildingPill
                if plan.trip == nil {
                    ForEach(plan.search.places, id: \.place) { chip in
                        Button { actions.place(chip.place) } label: {
                            HStack(spacing: 6) {
                                MapMark(name: chip.icon, size: 24)
                                Text(verbatim: chip.label.resolved)
                            }
                            .mapChip(selected: chip.selected)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(chip.selected ? .isSelected : [])
                        .accessibilityIdentifier("map.place")
                    }
                }
            }
            .padding(.horizontal, ItmoSpacing.screenMargin)
            .padding(.vertical, ItmoSpacing.compact)
        }
        .scrollClipDisabled()
        // The plan, not this row, is what lies under the bar.
        .scrollEdgeEffectHidden()
    }

    @ViewBuilder private var buildingPill: some View {
        if let current = plan.buildings.first(where: { $0.selected }) {
            Menu {
                ForEach(plan.buildings, id: \.id) { building in
                    Button { actions.building(building.id) } label: {
                        if building.selected {
                            Label { Text(verbatim: building.label) } icon: { AppSymbol.check.image }
                        } else {
                            Text(verbatim: building.label)
                        }
                    }
                }
            } label: {
                HStack(spacing: 6) {
                    AppSymbol.locationOn.image.foregroundStyle(ItmoColor.primary)
                    Text(verbatim: current.label)
                    AppSymbol.expandMore.image.font(.itmo(.labelSmall))
                }
                .mapChip(selected: false)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Text(verbatim: "\(AppStrings.string("map_buildings")): \(current.label)"))
            .accessibilityIdentifier("map.building")
        }
    }

    /// The compass, the floors and the whole building, riding on the panel. A panel pulled up leaves little room: the
    /// floors keep it as long as they fit, then nothing is squeezed in.
    private var sideControls: some View {
        ViewThatFits(in: .vertical) {
            VStack(spacing: ItmoSpacing.compact) {
                MapCompass(chrome: chrome)
                floors(scrolls: false)
                Button(action: actions.fitBuilding) {
                    AppSymbol.fitScreen.image.mapButton()
                }
                .buttonStyle(.plain)
                .accessibilityLabel(AppStrings.string("map_fit_building"))
                .accessibilityIdentifier("map.fit")
            }
            VStack(spacing: ItmoSpacing.compact) {
                MapCompass(chrome: chrome)
                floors(scrolls: false)
            }
            floors(scrolls: true)
            Color.clear.frame(width: 0, height: 0)
        }
        .padding(.top, topHeight)
        .padding(.bottom, ItmoSpacing.compact)
        .padding(.trailing, ItmoSpacing.compact)
        .frame(maxWidth: .infinity, minHeight: 0, maxHeight: .infinity, alignment: .bottomTrailing)
    }

    @ViewBuilder private func floors(scrolls: Bool) -> some View {
        if plan.levels.count > 1 { MapFloors(levels: plan.levels, scrolls: scrolls, pick: actions.level) }
    }

    private var loading: some View {
        HStack(spacing: ItmoSpacing.content) {
            ProgressView()
            Text(verbatim: AppStrings.string("map_loading")).font(.itmo(.labelLarge))
        }
        .padding(.horizontal, ItmoSpacing.group)
        .padding(.vertical, ItmoSpacing.content)
        .glassEffect(.regular, in: .capsule)
    }

    // MARK: Panel

    private enum Panel {
        case room(RoomCard), trip(TripView), place(Place), notice(UiText)

        var key: String {
            switch self {
            case let .room(room): "room-\(room.roomId)"
            case .trip: "trip"
            case let .place(place): "place-\(place.name)"
            case .notice: "notice"
            }
        }
    }

    private var panel: Panel? {
        if let trip = plan.trip { return .trip(trip) }
        if !plan.search.covered, let place = plan.search.places.first(where: { $0.selected }) { return .place(place.place) }
        if let room = plan.room { return .room(room) }
        return plan.notice.map { .notice($0) }
    }

    @ViewBuilder private func panelView(_ panel: Panel) -> some View {
        let room = freeHeight - topHeight - ItmoSpacing.section
        switch panel {
        case let .room(card):
            MapPanel(available: room, isPulledUp: isPulledUp, height: $panelHeight, close: actions.closeRoom) { expanded, toggle in
                roomHead(card, expanded: expanded, toggle: toggle)
            } rest: {
                if let booking = card.booking { bookingView(booking) }
            }
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("map.room")
        case let .trip(trip):
            // A route is closed on purpose, not by a swipe on the way.
            MapPanel(available: room, height: $panelHeight, close: nil) { _, _ in tripCard(trip) } rest: {}
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier("map.trip")
        case let .place(place):
            MapPanel(available: room, collapsed: 240, isPulledUp: isPulledUp, height: $panelHeight, close: { actions.place(place) }) { _, _ in
                Color.clear.frame(height: 0)
            } rest: {
                LazyVStack(alignment: .leading, spacing: 0) {
                    if plan.search.empty { hint("map_search_empty") } else { resultRows }
                }
            }
        case let .notice(text):
            MapPanel(available: room, height: $panelHeight, close: nil) { _, _ in
                Text(verbatim: text.resolved)
                    .font(.itmo(.bodyLarge))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, ItmoSpacing.group)
            } rest: {}
        }
    }

    /// The room: its mark, number and floor, route here and route from here; for a bookable room, whether it is free,
    /// and a tap on that pulls the rest up.
    private func roomHead(_ room: RoomCard, expanded: Bool, toggle: @escaping () -> Void) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center, spacing: ItmoSpacing.content) {
                MapMark(name: room.icon, size: 40)
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: room.title.resolved).font(.itmo(.titleLarge, emphasized: true)).lineLimit(1)
                    Text(verbatim: room.subtitle.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary).lineLimit(1)
                    if let note = room.note {
                        Text(verbatim: note.resolved).font(.itmo(.bodyMedium)).foregroundStyle(ItmoColor.tertiary)
                    }
                }
                Spacer(minLength: 0)
                closeButton(actions.closeRoom)
            }
            .padding(.leading, ItmoSpacing.group)
            .padding(.trailing, ItmoSpacing.compact)
            HStack(spacing: ItmoSpacing.compact) {
                // ItmoProminentButton's look (onPrimary on the glass prominent primary), stretched to half the card.
                Button(action: actions.route) {
                    Label { Text(verbatim: AppStrings.string("map_route_here")) } icon: { AppSymbol.directions.image }
                        .foregroundStyle(ItmoColor.onPrimary)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .itmoTint()
                .accessibilityIdentifier("map.route")
                Button { actions.routeFrom() } label: {
                    Text(verbatim: AppStrings.string("map_route_from_here")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .itmoTint()
                .accessibilityIdentifier("map.routeFrom")
            }
            .buttonBorderShape(.capsule)
            .controlSize(.large)
            .padding(.horizontal, ItmoSpacing.group)
            .padding(.top, ItmoSpacing.compact)
            if let booking = room.booking {
                Button(action: toggle) { bookingSummary(booking, expanded: expanded) }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("map.booking.summary")
            }
        }
    }

    private func bookingSummary(_ booking: RoomBookingView, expanded: Bool) -> some View {
        HStack(spacing: ItmoSpacing.content) {
            AppSymbol.eventAvailable.image.foregroundStyle(ItmoColor.primary)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: booking.title.resolved)
                    .font(.itmo(.labelLarge, emphasized: true))
                    .foregroundStyle(ItmoColor.primary)
                if case let .ready(day) = onEnum(of: booking.availability) {
                    Text(verbatim: day.summary.resolved).font(.itmo(.bodyMedium)).foregroundStyle(.secondary).lineLimit(1)
                }
            }
            Spacer(minLength: 0)
            AppSymbol.keyboardArrowUp.image
                .font(.itmo(.labelLarge))
                .foregroundStyle(.secondary)
                .rotationEffect(.degrees(expanded ? 180 : 0))
        }
        .padding(.horizontal, ItmoSpacing.group)
        .padding(.top, ItmoSpacing.compact)
        .frame(minHeight: ItmoMetrics.touchTarget)
        .contentShape(Rectangle())
    }

    /// The booking part of a room MyITMO lets the student book: the days, and the picked day
    /// from 08:00 to 23:00 as a strip of half hours (free green, taken grey, gone by faint); the free time in words
    /// under it is what VoiceOver reads. Then `map_booking_book` and the student's own bookings of the room with
    /// `room_booking_cancel_action`.
    private func bookingView(_ booking: RoomBookingView) -> some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
            ItmoChips(chips: booking.days.map { ItmoChip(label: $0.label.resolved, selected: $0.selected) }) { index in
                actions.bookingDate(booking.days[index].date)
            }
            BookingDayView(availability: booking.availability, retry: actions.retryBooking)
            Button { actions.book(booking.form) } label: {
                Text(verbatim: AppStrings.string("map_booking_book")).frame(maxWidth: .infinity)
            }
            .buttonStyle(.glass)
            .itmoTint()
            .padding(.top, ItmoSpacing.compact)
            .accessibilityIdentifier("map.booking.book")
            if !booking.own.isEmpty {
                Text(verbatim: AppStrings.string("map_booking_own"))
                    .font(.itmo(.labelLarge, emphasized: true))
                    .foregroundStyle(ItmoColor.primary)
                    .padding(.top, ItmoSpacing.compact)
                ForEach(booking.own, id: \.id) { row in ownBooking(row) }
            }
        }
        .padding(.horizontal, ItmoSpacing.group)
        .padding(.top, ItmoSpacing.related)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("map.booking")
    }

    /// An own booking of the room: when and its status, then `room_booking_cancel_action` while MyITMO lets it be
    /// cancelled (a spinner while that is on its way).
    private func ownBooking(_ row: OwnBookingRow) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(verbatim: row.text.resolved).font(.itmo(.bodyMedium))
            if row.cancellable {
                HStack {
                    Spacer(minLength: 0)
                    Button { actions.cancelBooking(row.id) } label: {
                        Text(verbatim: AppStrings.string("room_booking_cancel_action"))
                            .opacity(row.cancelling ? 0 : 1)
                            .overlay { if row.cancelling { ProgressView() } }
                            .frame(minHeight: ItmoMetrics.touchTarget)
                    }
                    .buttonStyle(.borderless)
                    .foregroundStyle(ItmoColor.primary)
                    .allowsHitTesting(!row.cancelling)
                    .accessibilityIdentifier("map.booking.cancel")
                }
            }
        }
    }

    /// The route: its start and end in one line with the swap (either end opens the search to pick it again), then the shown
    /// step with its icon, the progress and the arrows; while picking an end, a hint that a tap on the plan does it too.
    private func tripCard(_ trip: TripView) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: ItmoSpacing.related) {
                endpoint(.from, text: trip.from, trip: trip)
                Button { actions.swap() } label: {
                    AppSymbol.swapVert.image.rotationEffect(.degrees(90)).frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .disabled(trip.to == nil)
                .accessibilityLabel(AppStrings.string("map_route_swap"))
                endpoint(.to, text: trip.to, trip: trip)
                closeButton(actions.closeTrip)
            }
            .padding(.horizontal, ItmoSpacing.compact)
            if trip.picking == nil, trip.notFound {
                hint("map_route_not_found")
            } else if trip.picking == nil, let step = trip.step {
                stepView(step, trip: trip)
            } else {
                hint("map_route_pick_hint")
            }
        }
    }

    private func endpoint(_ end: RouteEnd, text: UiText?, trip: TripView) -> some View {
        let picking = trip.picking == end
        let placeholder = AppStrings.string(end == .from ? "map_route_pick_from" : "map_route_pick_to")
        return Button { actions.pick(end) } label: {
            HStack(spacing: ItmoSpacing.compact) {
                Text(verbatim: AppStrings.string(end == .from ? "map_route_badge_from" : "map_route_badge_to"))
                    .font(.itmo(.labelSmall, emphasized: true))
                    .foregroundStyle(ItmoColor.onPrimary)
                    .frame(width: 20, height: 20)
                    .background(ItmoColor.primary, in: Circle())
                Text(verbatim: text?.resolved ?? placeholder)
                    .font(.itmo(.titleSmall))
                    .foregroundStyle(picking ? ItmoColor.onPrimaryContainer : (text == nil ? ItmoColor.onSurfaceVariant : ItmoColor.onSurface))
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, ItmoSpacing.compact)
            .frame(maxWidth: .infinity, minHeight: 40)
            .background(picking ? ItmoColor.primaryContainer : ItmoColor.surfaceContainerHighest, in: .capsule)
            .contentShape(.capsule)
        }
        .buttonStyle(.plain)
        .accessibilityHint(Text(verbatim: placeholder))
        .accessibilityIdentifier(end == .from ? "map.end.from" : "map.end.to")
    }

    private func stepView(_ step: TripStep, trip: TripView) -> some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
            HStack(spacing: 4) {
                ForEach(0..<trip.steps.count, id: \.self) { index in
                    Capsule()
                        .fill(index <= Int(trip.current) ? ItmoColor.primary : ItmoColor.outlineVariant)
                        .frame(height: 4)
                }
            }
            .padding(.horizontal, ItmoSpacing.group)
            .accessibilityHidden(true)
            HStack(spacing: ItmoSpacing.content) {
                MapMark(name: step.kind.icon, size: 36)
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: "\(step.counter.resolved) · \(step.title.resolved)")
                        .font(.itmo(.labelMedium))
                        .foregroundStyle(.secondary)
                    Text(verbatim: step.text.resolved).font(.itmo(.titleSmall, emphasized: true)).lineLimit(2)
                }
                Spacer(minLength: 0)
                if let destination = step.destination {
                    iconButton(.openInNew, label: "map_open_in_maps") { actions.openMaps(destination) }
                }
                iconButton(.chevronLeft, label: "map_route_previous") { actions.step(trip.current - 1) }
                    .disabled(trip.current == 0)
                iconButton(.chevronRight, label: "map_route_next") { actions.step(trip.current + 1) }
                    .disabled(Int(trip.current) >= trip.steps.count - 1)
                    .accessibilityIdentifier("map.next")
            }
            .padding(.leading, ItmoSpacing.group)
            .padding(.trailing, ItmoSpacing.related)
        }
        .padding(.top, ItmoSpacing.compact)
    }

    private func hint(_ key: String) -> some View {
        Text(verbatim: AppStrings.string(key))
            .font(.itmo(.bodyMedium))
            .foregroundStyle(.secondary)
            .padding(.horizontal, ItmoSpacing.group)
            .padding(.vertical, ItmoSpacing.compact)
    }

    private func iconButton(_ symbol: AppSymbol, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { symbol.image.frame(width: 44, height: 44).contentShape(Rectangle()) }
            .buttonStyle(.plain)
            .foregroundStyle(ItmoColor.primary)
            .accessibilityLabel(AppStrings.string(label))
    }

    private func closeButton(_ action: @escaping () -> Void) -> some View {
        Button(action: action) { AppSymbol.close.image.frame(width: 44, height: 44).contentShape(Rectangle()) }
            .buttonStyle(.plain)
            .accessibilityLabel(AppStrings.string("map_close"))
            .accessibilityIdentifier("map.close")
    }
}

/// The search in the bar, with the look of `ItmoSearchField`. A bar hosts its items apart from the screen and SwiftUI's
/// focus does not cross that border, so the field is UIKit's and tells its focus itself.
private struct MapSearchField: View {
    let placeholder: String
    @Binding var query: String
    @Binding var isFocused: Bool

    var body: some View {
        HStack(spacing: ItmoSpacing.compact) {
            AppSymbol.search.image.foregroundStyle(.secondary).accessibilityHidden(true)
            MapTextField(placeholder: placeholder, text: $query, isFocused: $isFocused)
            if !query.isEmpty {
                Button { query = "" } label: { AppSymbol.close.image.foregroundStyle(.secondary) }
                    .buttonStyle(.borderless)
                    .accessibilityLabel(Text(verbatim: AppStrings.string("map_close")))
            }
        }
        .padding(.horizontal, ItmoSpacing.content)
        .frame(minHeight: 44)
        .glassEffect(.regular.interactive(), in: .capsule)
    }
}

private struct MapTextField: UIViewRepresentable {
    let placeholder: String
    @Binding var text: String
    @Binding var isFocused: Bool

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> UITextField {
        let field = UITextField()
        field.font = .preferredFont(forTextStyle: .body)
        field.adjustsFontForContentSizeCategory = true
        field.returnKeyType = .search
        field.autocorrectionType = .no
        field.accessibilityIdentifier = "map.search"
        field.delegate = context.coordinator
        field.addAction(UIAction { [weak field, coordinator = context.coordinator] _ in
            coordinator.parent.text = field?.text ?? ""
        }, for: .editingChanged)
        field.setContentHuggingPriority(.defaultLow, for: .horizontal)
        field.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        return field
    }

    func updateUIView(_ field: UITextField, context: Context) {
        context.coordinator.parent = self
        field.placeholder = placeholder
        if field.text != text { field.text = text }
        guard field.isFirstResponder != isFocused else { return }
        // A responder change inside an update would change the state it is made from.
        Task { @MainActor in
            let wanted = context.coordinator.parent.isFocused
            if wanted, !field.isFirstResponder { field.becomeFirstResponder() }
            if !wanted, field.isFirstResponder { field.resignFirstResponder() }
        }
    }

    @MainActor
    final class Coordinator: NSObject, UITextFieldDelegate {
        var parent: MapTextField

        init(_ parent: MapTextField) { self.parent = parent }

        func textFieldDidBeginEditing(_: UITextField) { parent.isFocused = true }

        func textFieldDidEndEditing(_: UITextField) { parent.isFocused = false }

        func textFieldShouldReturn(_ field: UITextField) -> Bool {
            field.resignFirstResponder()
            return true
        }
    }
}

/// The panel over the plan, as the system's floating sheet but inside the screen, so the booking form can still be
/// presented over it: `head` always shows, `rest` under it as far as the panel is pulled up. It follows the finger;
/// a pull down closes it, unless there is no `close`.
private struct MapPanel<Head: View, Rest: View>: View {
    let available: CGFloat
    /// How much of the rest shows before the panel is pulled up.
    var collapsed: CGFloat = 0
    var isPulledUp = false
    @Binding var height: CGFloat
    let close: (() -> Void)?
    @ViewBuilder let head: (Bool, @escaping () -> Void) -> Head
    @ViewBuilder let rest: () -> Rest
    @State private var headHeight: CGFloat = 0
    @State private var restHeight: CGFloat = 0
    @State private var pulledUp: Bool?
    @State private var drag: CGFloat = 0

    private var expanded: Bool { pulledUp ?? isPulledUp }
    private var full: CGFloat { min(restHeight, max(available - headHeight, 0)) }
    private var low: CGFloat { min(collapsed, full) }
    private var base: CGFloat { expanded ? full : low }
    private var shown: CGFloat { min(max(base - drag, 0), full) }

    var body: some View {
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                if close != nil {
                    Capsule().fill(.tertiary).frame(width: 36, height: 5).padding(.vertical, 6)
                        .accessibilityHidden(true)
                } else {
                    Color.clear.frame(height: ItmoSpacing.content)
                }
                head(expanded, toggle)
            }
            // Large text: the head keeps its height and the rest scrolls, instead of both being squeezed.
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self, of: \.size.height) { headHeight = $0 }
            ScrollView {
                VStack(spacing: 0, content: rest)
                    .onGeometryChange(for: CGFloat.self, of: \.size.height) { restHeight = $0 }
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDisabled(!expanded && full > low)
            .frame(height: shown)
            .clipped()
        }
        .padding(.bottom, ItmoSpacing.content)
        .frame(maxWidth: .infinity)
        .contentShape(shape)
        .glassEffect(.regular, in: shape)
        .clipShape(shape)
        .gesture(pull, isEnabled: close != nil)
        .onGeometryChange(for: CGFloat.self, of: \.size.height) { height = $0 }
        .padding(.horizontal, ItmoSpacing.compact)
        .padding(.bottom, ItmoSpacing.related)
        .offset(y: max(drag - base, 0))
        .frame(maxWidth: 560)
    }

    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: 28, style: .continuous) }

    private func toggle() {
        withAnimation(.snappy) { pulledUp = !expanded }
    }

    private var pull: some Gesture {
        DragGesture(minimumDistance: 8, coordinateSpace: .global)
            .onChanged { value in
                // Past its full height the panel gives way only a little.
                drag = max(value.translation.height, base - full - 0.2 * max(0, base - full - value.translation.height))
            }
            .onEnded { value in
                let landing = base - value.predictedEndTranslation.height
                if landing < -headHeight * 0.4 {
                    close?()
                    withAnimation(.snappy) { drag = 0 }
                } else {
                    withAnimation(.snappy) {
                        pulledUp = full > low && landing > (low + full) / 2
                        drag = 0
                    }
                }
            }
    }
}

/// The floors, the highest on top. A tap picks one; a finger that slides along the column goes through them with a
/// tick on each. A dot marks a floor the route passes or a chosen kind of place is on.
private struct MapFloors: View {
    let levels: [LevelChip]
    /// In a low window the column scrolls instead of sliding through the floors.
    let scrolls: Bool
    let pick: (Int32) -> Void
    @State private var scrubbed: Int32?

    private static let side: CGFloat = 44

    var body: some View {
        let shown = Array(levels.reversed())
        Group {
            if scrolls {
                ScrollView(showsIndicators: false) { column(shown) }
                    .frame(minHeight: Self.side * 3, idealHeight: Self.side * 3)
            } else {
                // Before the buttons: a pressed one would keep the finger to itself.
                column(shown).highPriorityGesture(slide(shown))
            }
        }
        .padding(2)
        .glassEffect(.regular, in: .rect(cornerRadius: 24))
        .frame(maxHeight: CGFloat(shown.count) * Self.side + 4)
        .sensoryFeedback(.selection, trigger: scrubbed) { _, new in new != nil }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(AppStrings.string("map_floors"))
    }

    private func column(_ shown: [LevelChip]) -> some View {
        VStack(spacing: 0) {
            ForEach(shown, id: \.level) { level in
                Button { pick(level.level) } label: {
                    Text(verbatim: level.label.resolved)
                        .font(.itmo(.titleSmall, emphasized: level.selected))
                        .foregroundStyle(level.selected ? ItmoColor.onPrimary : ItmoColor.onSurface)
                        .frame(width: Self.side, height: Self.side)
                        .overlay(alignment: .bottom) {
                            if level.marked {
                                Circle()
                                    .fill(level.selected ? ItmoColor.onPrimary : ItmoColor.primary)
                                    .frame(width: 5, height: 5)
                                    .padding(.bottom, 6)
                            }
                        }
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(level.selected ? .isSelected : [])
                .accessibilityIdentifier("map.level")
            }
        }
        .background(alignment: .top) {
            if let index = shown.firstIndex(where: { $0.selected }) {
                Circle()
                    .fill(ItmoColor.primary)
                    .padding(2)
                    .frame(width: Self.side, height: Self.side)
                    .offset(y: CGFloat(index) * Self.side)
                    .animation(.snappy(duration: 0.2), value: index)
            }
        }
    }

    private func slide(_ shown: [LevelChip]) -> some Gesture {
        DragGesture(minimumDistance: 6)
            .onChanged { value in
                let index = min(max(Int(value.location.y / Self.side), 0), shown.count - 1)
                let level = shown[index]
                guard level.level != scrubbed else { return }
                scrubbed = level.level
                if !level.selected { pick(level.level) }
            }
            .onEnded { _ in scrubbed = nil }
    }
}

/// Shown while the plan is turned or tilted: the needle points where its top is, a tap turns it back. A view of its
/// own, so a turn under the fingers redraws nothing else.
private struct MapCompass: View {
    let chrome: MapChrome

    var body: some View {
        if let turn = chrome.turn {
            Button { chrome.straighten() } label: {
                VStack(spacing: 0) {
                    MapNeedle().fill(ItmoColor.error)
                    MapNeedle().fill(ItmoColor.outline).rotationEffect(.degrees(180))
                }
                .frame(width: 8, height: 22)
                .rotationEffect(.degrees(-turn))
                .mapButton()
            }
            .buttonStyle(.plain)
            .accessibilityLabel(AppStrings.string("map_north"))
            .accessibilityIdentifier("map.compass")
        }
    }
}

private struct MapNeedle: SwiftUI.Shape {
    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: rect.midX, y: rect.minY))
            path.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
            path.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY))
            path.closeSubpath()
        }
    }
}

private extension View {
    /// A round glass button over the plan.
    func mapButton() -> some View {
        frame(width: 48, height: 48)
            .contentShape(Circle())
            .glassEffect(.regular.interactive(), in: .circle)
    }

    /// A glass chip over the plan, tinted with the accent's container when selected.
    func mapChip(selected: Bool) -> some View {
        font(.itmo(.labelLarge))
            .lineLimit(1)
            .padding(.leading, 6)
            .padding(.trailing, 12)
            .frame(minHeight: 38)
            .foregroundStyle(selected ? ItmoColor.onPrimaryContainer : ItmoColor.onSurface)
            .contentShape(.capsule)
            .glassEffect(selected ? .regular.tint(ItmoColor.primaryContainer).interactive() : .regular.interactive(), in: .capsule)
    }
}

/// One of the map's marks (`CampusMapStyle.IMAGES`, the bundle's `map_marks`), as on the plan.
struct MapMark: View {
    let name: String
    let size: CGFloat

    var body: some View {
        Group {
            if let image = Self.image(name) {
                Image(uiImage: image).resizable().interpolation(.high)
            } else {
                Color.clear
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }

    @MainActor private static var cache: [String: UIImage] = [:]

    @MainActor static func image(_ name: String) -> UIImage? {
        if let image = cache[name] { return image }
        guard let url = Bundle.main.url(forResource: name, withExtension: "png", subdirectory: "map_marks"),
              let data = try? Data(contentsOf: url),
              let image = UIImage(data: data, scale: CGFloat(CampusMapStyle.shared.IMAGE_PIXEL_RATIO)) else { return nil }
        cache[name] = image
        return image
    }
}

/// The map's place where no GL view draws (snapshot tests).
struct MapPlaceholder: View {
    var body: some View {
        ZStack {
            Color(.secondarySystemBackground)
            AppSymbol.map.image.font(.largeTitle).foregroundStyle(.tertiary)
        }
    }
}

/// The picked day of a bookable room, on the map's card and in the booking form: on its way, failed with
/// `common_retry`, or from 08:00 to 23:00 as a strip of half hours (free green, taken grey, gone by faint) with the free
/// time in words under it, which is what VoiceOver reads.
struct BookingDayView: View {
    let availability: RoomAvailability
    let retry: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: ItmoSpacing.compact) {
            switch onEnum(of: availability) {
            case .loading:
                HStack(spacing: ItmoSpacing.content) {
                    ProgressView()
                    Text(verbatim: AppStrings.string("map_booking_loading")).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                }
                .frame(minHeight: 44)
            case .failed:
                HStack {
                    Text(verbatim: AppStrings.string("map_booking_error")).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                    Spacer(minLength: ItmoSpacing.compact)
                    Button(AppStrings.string("common_retry"), action: retry)
                        .buttonStyle(.borderless)
                        .foregroundStyle(ItmoColor.primary)
                        .frame(minHeight: 44)
                        .accessibilityIdentifier("map.booking.retry")
                }
            case let .ready(day):
                VStack(spacing: ItmoSpacing.related) {
                    HStack(spacing: 1) {
                        ForEach(day.slots.indices, id: \.self) { index in
                            Rectangle().fill(slotColor(day.slots[index].state))
                        }
                    }
                    .frame(height: 20)
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                    HStack {
                        ForEach(day.ticks.indices, id: \.self) { index in
                            if index > 0 { Spacer(minLength: 0) }
                            Text(verbatim: day.ticks[index]).font(.itmo(.labelSmall)).foregroundStyle(.secondary)
                        }
                    }
                }
                .accessibilityHidden(true)
                Text(verbatim: day.summary.resolved).font(.itmo(.bodyMedium))
            }
        }
    }

    private func slotColor(_ state: SlotState) -> Color {
        switch state {
        case .free: ItmoColor.success
        case .busy: ItmoColor.outline
        case .past: ItmoColor.surfaceContainerHighest
        }
    }
}
