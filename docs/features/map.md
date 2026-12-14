# Campus map

The campus map shows ITMO's indoor floor plans and plans «Маршрут» to a lesson's room. Its code is the
`:shared:feature-map` module; the data decision is [ADR 0033](../adr/0033-campus-map-mirror.md).

## Screen

`AppRoutes.CampusMap(CampusMapArgs)`, a full screen pushed over the tabs, over `CampusMapViewModel` (Android
`ui/CampusMapScreen.kt` in `androidMain`, iOS `iosApp/Sources/Features/Map/CampusMapScreen.swift`).

- Opened from `Маршрут` in the lesson sheet and on the Сегодня hero (`CampusMapArgs(lesson, route = true)`): the
  lesson's building on the floor of its room, the room selected and the route shown at once.
- Opened from Профиль -> `Карта` (no lesson): Кронверкский пр., 49 (plan building 13), or the catalog's first
  building when the mirror has no such plan.
- The chrome follows itmo-map-web at phone width and stays opaque over the plan: back and search on top, the
  building menu and the place chips, the floors on the right edge, one compact card at the bottom (the room, the
  route or the results). No compass: the plan turns with the building's bearing. On iOS the map is a full-screen
  route (`RouteTarget.fullScreen`) without the tab bar, pass accessory or demo banner.
- A near match says `1224в нет на плане, показана 1224`; a room not on the plan opens the plan on the entrance floor.
- Route: `А` and `Б` with the swap, then the steps; each step switches the building and the floor. No lengths, no
  times. `Сюда` routes to the room from the day's previous in-person lesson (from `DayLessonsGateway`) when that
  lesson's room is on a plan, else from the entrance of the room's building. `Отсюда` starts at the room and asks
  `Куда`. The ends may be in two buildings: the walk to the exit, `По городу` (the system map app), the walk from
  the target entrance.
- Browse: the search over the shown building, then the other buildings; the place chips show only what the building
  has; a tap on the plan selects the room under it.
- A room opened from a place's list covers it and the chip stays selected; closing the room shows the list again.
  The system Back (Android) closes one layer at a time, as a back stack: picking a route end, the route, the typed
  search, the room, the place; then it leaves the map (`CampusMapViewModel.back`, `Plan.canGoBack`).
- Decoding, hashing, the style JSON, the icons and the router run off the main thread.
- Recreation (a fold or unfold, a resize, process death) keeps the view. The building, the floor and the selected
  room live in the view model and its `SavedStateHandle` (`campus_map_building`, `campus_map_level`,
  `campus_map_room`), so after process death the map opens them instead of the lesson's room and route; a route in
  progress is not kept. On Android the camera (target, zoom, bearing, tilt) is kept by `IndoorMapView` in
  `rememberSaveable` (`MapCameraMemory`) when it comes to rest; a recreated view opens the same plan there instead of
  framing the building, and does not repeat a focus, a route step's frame or `Показать корпус целиком` it has
  already moved for.
- A building without a plan (Вяземский, Чайковского today): `У корпуса нет плана` with `Открыть в Картах`. No mirror
  and no stored copy: the error state with `Повторить`. The attribution `План: Университет ИТМО` comes from the
  manifest.

## Booking

The room card says whether MyITMO lets the student book the room and when it is free (#702); booking from the card
is #703. Code: `domain/booking`, `data/booking/RoomAvailabilityRepositoryImpl`, the demo's
`data/demo/DemoRoomAvailability`.

- Join: a plan room's `isu:room_id` (`MapRoom.isuRoomId`) is the booking `room_id`. A room without one, or one the
  service does not list, shows nothing new.
- Catalog: `getRoomGroups` -> `getRoomCategories` per group -> `getRoomsInCategory` per category (four at a time),
  every group, read once a building is shown and kept in memory for the process (a session change forgets it). A
  group or category that still fails is left out and asked again next time; nothing loaded at all is a failure, and
  then the card shows nothing new and the next room tapped asks again. Offline the map works as before.
- Horizon (`BookableRoom.window`): the later of the category's `min_days` and the room's `min_booking_days`, the
  earlier of the category's `max_days` and the room's `max_booking_days` (which one the server applies is unknown).
  `max_days` is exclusive: 7 means today to today + 6 (checked live on 2026-12-14). Without an upper bound seven days
  from the first are offered; the picker shows at most 14 days. `Бронь до 21 декабря` names the last day only when the
  service sets it, else `Можно забронировать`.
- The day: 08:00-23:00 in half hours (`DaySlots`), as the site offers it; the server does not enforce these hours.
  A half hour is past once it has ended, busy when any booking overlaps it, else free. The strip draws free in green,
  busy in grey, past faint; the text under it (`Свободна 12:00-13:00, 14:30-23:00`, `Свободна весь день`,
  `Свободного времени нет`, `На сегодня время вышло`) is what screen readers read.
- Busy time: `getRoomBookings(category, date, [1, 2, 5, 6, 8])`, the statuses that occupy a room as the site asks for
  them. The answer lists every room of the category with the owners' names and ISU numbers: the data layer keeps only
  `start` and `end` of the room's bookings (`BusyInterval`) and drops the rest at once. It is read anew for every room
  and day, never cached, logged or stored; a room missing from the answer is an error, not a free day.
- Retries: every read retries an HTTP 5xx twice (`retryingRead`, 0.4 s then 0.8 s): `roomsInCategory` sometimes
  answers 500 and succeeds on a retry. Writes are never retried.
- `Можно забронировать` is the first place chip when the building has a room with a bookable day ahead; it lists
  those rooms. It means "the service lists the room", not "free now".
- The picked day (`CampusMapViewModel.pickBookingDate`, `RoomBookingView.date`) stays picked for the next bookable
  room that has it; it is what a booking from the card will start from.
- Demo: the plan's coworkings, meeting rooms and conference halls that have an ISU id can be booked a week ahead,
  with made-up busy hours per room and day; nothing is sent.

## Mirror and offline

The mirror is a static tree on `https://map.alllexey.dev/app/v1/` (srvscripts `stacks/itmomap/mirror/sync.py`, a
daily run): the manifest and content-addressed `files/<sha256>.{mbtiles,json}`, plus the label glyphs
(`Noto Sans`). `CampusMapRepositoryImpl` fetches the manifest once per process, keeps the last valid one in
the cache directory `campus_map`, downloads a building's tiles, graph and rooms once, checks each against its
sha256 and deletes files no manifest names. MapLibre reads the tiles from the local file (`mbtiles://`); the glyphs
stay in MapLibre's own cache. Without network the stored manifest and files serve.

The address is `CAMPUS_MAP_URL`: Android `BuildConfig` (`-PcampusMapUrl=<url>` for another mirror), iOS
`Base.xcconfig` through the bundle's `CampusMapURL`. A local mirror for development:
`python3 srvscripts/stacks/itmomap/mirror/sync.py --out /tmp/mirror --once` writes the same tree; serve
`/tmp/mirror/app/v1` over HTTPS, or copy it into the app's `cache/campus_map` (the stored copy serves when the
mirror cannot be reached).

The style is ITMO's own: the campus app's style JSON (as itmo-map-web serves it) is embedded unchanged in
`presentation/ItmoStyle.kt`, so the plan looks like the official app. Changes to it: canteens and food keep the orange
while coworkings, the library and the student office turn teal (the template fills them all orange); the route is 3 px
over a casing on the shown floor; the dark theme takes dark twins of every colour (`CampusMapStyle.DARK_COLORS`).
`CampusMapStyle` points it at the local MBTiles file, turns its legacy filters into expressions (the SDKs'
`setFilter` takes only those) and replaces SF Pro Text Semibold with Noto Sans Bold: SF Pro may not be redistributed,
and MapLibre draws Latin and Cyrillic only from glyph files (`localIdeographFontFamily` covers CJK only), so iOS
cannot use the system font either. The 36 icons are bundled (`src/androidMain/assets/map_sprites`, iOS references the
same folder) at a pixel ratio of 3. The map shows no MapLibre logo or attribution button; the plans' source and the
licences are in Settings, `Лицензии`. Until the first style has loaded the view shows the theme's background, never
MapLibre's default map or a white frame.

## Data

ITMO publishes six buildings with plans through the API of its «ITMO Campus» app: 13 Кронверкский 49,
273 Ломоносова 9, 275 Биржевая 14-16, 279 Гривцова 14-16, 15 Песочная 14, 6 Гастелло 12. A building is a vector
MBTiles file and a routing graph (ITMO's transition file). The app reads them from a mirror on alllexey.dev, never
from ITMO directly; the plans are not committed to this repository.

| Data | Format | Code |
|---|---|---|
| Routing graph | GeoJSON points `[lon, lat, level]` with `id`, `area_id` (the plan room), `transitions[{id, distance, type, weight}]`, `outdoor`, `access` | `data/graph/TransitionJson.kt` -> `domain/graph/IndoorGraph` |
| Rooms | the plan's label points: `id, level, class, subclass, name, ref, isu:room_id, lngLat`, every value a string | `data/rooms/RoomsJson.kt` -> `domain/rooms/MapRoom` |

Levels are numbers from 0: level 0 is the first floor.

## Room mapping

A My ITMO lesson has `room` (text), `building` (text), `bld_id` and `main_bld_id`.

- Building (`PlanBuildingResolver`): `main_bld_id` is the plan's building id (13, and 273 for every Ломоносова
  letter, whose `bld_id` is 23, 33, 35 or 37), then `bld_id`, then the alias match of `itmo_buildings.json`, whose
  entries carry `planBuildingId`.
- Room (`RoomMatcher`): the whole text and, for `Name (number)`, the number and the name are compared with the
  plan's `ref`, then its `name`, ignoring case, `ё`, spaces and the `(присв)`/`(усл)` marks; only `class=room`
  units count. `Lemon Classroom (1419)` finds 1419, `Актовый зал (1216/0 (усл))` finds the hall by its name.
- `201 (составное)` is another ISU room than `201`; the whole text is tried first, so it finds its own plan room.
- A number with a letter missing on the plan (`1224в`) falls back to the number without it and is marked
  approximate. On Backend's synced lessons (2026-10-18, 208 distinct rooms in buildings with a plan), 205 match
  exactly, `1224в` approximately; `129` (279) and `212` (15) are not on the plans. Two labels name two ISU rooms each
  (275 `206`, 279 `260 (усл)`); the first plan room wins.

## Router

`IndoorRouter` is a port of itmo-map-web's `router.js`, itself a port of the campus app:

- Dijkstra as `dijkstrajs` (a sorted open list with stable insertion), so ties resolve as in the original.
- Edge cost `round(weight * distance)`; edges at the start and end node cost 0; `access=private` points are never
  passed.
- Two candidates, the plain route and one without yard points; equal ones are merged, the cheapest is recommended.
- The walk inside the start and the target room is trimmed (the intended `shrinkPath`, without the original's
  index bug).
- Parts: stairs with weight above 1 go up, the others down; a yard part ends at a yard point; the rest is a floor.
  Distances exist for parity only: the app shows no lengths or walking times.

ITMO's graphs have no way into about 7% of the rooms (checked 2026-10-17: 12 of 379 in 13, 56 of 494 in 273, 28
of 338 in 275, 14 of 297 in 279, 2 in 15 and 2 in 6; 1206 in 273 among them). For such a room the trip goes to the
closest place on its floor that has a way and the last step says `По 2 этажу к 1206: вход на плане не отмечен`.

`TripPlanner` turns a lesson into legs: from the previous lesson's room in the same building, or from the
target building's entrance; another building is the walk to its entrance, «По городу» (the system Maps) and the
walk from the target entrance.

## Verification

- `RouterParityTest` (host) checks the Kotlin router against `router.js` on a synthetic graph
  (`scripts/map/router-fixtures.mjs`). With `CAMPUS_MAP_GRAPHS=<dir of <id>.json>` and
  `CAMPUS_MAP_EXPECTED=<file from router-fixtures.mjs --graphs>` it also checks ITMO's real graphs.
- `RoomMatcherParityTest` (host) checks `RoomMatcher` against itmo-map-web's `rooms.js` on every timetable room of
  Backend's synced lessons: `scripts/map/room-fixtures.mjs <lessons.tsv> <rooms dir>` writes the cases (no plans)
  into the test resources; run with `CAMPUS_MAP_ROOMS=<the same rooms dir>`.
- Screenshot tests use a placeholder instead of the GL view, which renders nothing in tests; the native view is
  checked on a device.
- `RoomAvailabilityRepositoryImplTest` (host) runs the booking reads over MyItmoApi on synthetic answers: the join,
  the horizon, the retries, what is dropped from the occupancy, the demo; `BookingRulesTest` and `BookingTextsTest`
  cover the horizon, the half hours and the texts.
- `MapCameraMemoryTest` (host) takes the camera memory through a saved-state restore; `CampusMapViewModelTest`
  covers the view coming back after process death.
