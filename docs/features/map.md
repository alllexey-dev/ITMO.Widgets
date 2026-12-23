# Campus map

The campus map shows ITMO's indoor floor plans and plans «Маршрут» to a lesson's room. Its code is the
`:shared:feature-map` module; it reads the plans the owner edits and publishes in itmo-map and draws them natively
([ADR 0053](../adr/0053-published-plans-native-map.md), [ADR 0033](../adr/0033-campus-map-mirror.md)).

## Screen

`AppRoutes.CampusMap(CampusMapArgs)`, a full screen pushed over the tabs, over `CampusMapViewModel` (Android
`ui/CampusMapScreen.kt` in `androidMain`, iOS `iosApp/Sources/Features/Map/CampusMapScreen.swift`).

- Opened from `Маршрут` in the lesson sheet and on the Сегодня hero (`CampusMapArgs(lesson, route = true)`): the
  lesson's building on the floor of its room, the room selected and the route shown at once.
- Opened from Профиль -> `Карта` (no lesson): Кронверкский пр., 49 (plan building 13), or the catalog's first
  building when that plan is not published.
- The plan fills the whole window, under the status bar too (`AppRoute.underStatusBar`), and the controls float over
  it: back and search on top, the building pill and the place chips under them, the floors at the thumb, the panel at
  the bottom. On Android the controls are opaque with a shadow, on iOS they are system glass. On iOS the map is a
  full-screen route (`RouteTarget.fullScreen`) without the tab bar, pass accessory or demo banner.
- The panel holds one thing: the room, the route, the places of a chip or a notice. It follows the finger: up for the
  rest of it (the booking), down to close. A route closes only with its `X`, not by a swipe on the way. Typing opens
  the results over the plan at full height; picking one closes the keyboard.
- A near match says `1224в нет на плане, показана 1224`; a room not on the plan opens the plan on the entrance floor.
- Route: `А` and `Б` with the swap, then the steps; each step switches the building and the floor. No lengths, no
  times. `Сюда` routes to the room from the day's previous in-person lesson (from `DayLessonsGateway`) when that
  lesson's room is on a plan, else from the entrance of the room's building. `Отсюда` starts at the room and asks
  `Куда`. The ends may be in two buildings: the walk to the exit, `По городу` (the system map app), the walk from
  the target entrance.
- Browse: the search over the shown building, then the other buildings; the place chips show only what the building
  has. A tap on the plan selects the mark, the seat or the room under it, whichever is drawn at that zoom
  (`presentation/drawing/PlanTap.kt`).
- The system Back (Android) closes one layer at a time, as a back stack: picking a route end, the route, the typed
  search, the room, the place; then it leaves the map (`CampusMapViewModel.back`, `Plan.canGoBack`).
- Decoding, hashing, drawing the sources, the marks and the router run off the main thread.

### Gestures and the camera

- MapLibre's own gestures on both platforms: a pan with inertia, pinch, double tap, a one-finger zoom (double tap and
  drag), turning and tilting with two fingers. A plan left almost upright settles upright.
- The compass is on the screen only while the plan is turned or tilted; a tap puts it upright, which is the building's
  bearing (`PlanFrame.bearing`), not north.
- The camera moves only when it has to (`PlanCameras` in `presentation/drawing/MapCamera.kt`, the same on both
  platforms). Another floor keeps it where it is. A tapped room moves the plan only as far as the panel would cover
  it. A room from the search or a lesson is framed when it is out of sight or too small to read. A step of a route is
  framed whole.
- The floors take a tap or a finger sliding along them, with a haptic tick for each.
- The plan cannot be dragged away from the building, nor pinched much smaller than it.

### Coming back

- Recreation (a fold or unfold, a resize, process death) keeps the view. The building, the floor and the selected
  room live in the view model and its `SavedStateHandle` (`campus_map_building`, `campus_map_level`,
  `campus_map_room`, the plan object's id), so after process death the map opens them instead of the lesson's room
  and route; a route in progress is not kept. On Android the camera (target, zoom, bearing, tilt) is kept by `IndoorMapView` in
  `rememberSaveable` (`MapCameraMemory`, one per building) when it comes to rest; a recreated view opens the plan
  there instead of framing the building, and does not repeat a `CameraMove` it has already served.
- A building without a plan (Вяземский, Чайковского today): `У корпуса нет плана` with `Открыть в Картах`. No server
  and no stored copy: the error state with `Повторить`.

## Booking

The room card says whether MyITMO lets the student book the room and when it is free (#702), books it and cancels
the student's own bookings of it (#703). Code: `domain/booking`, `data/booking/RoomAvailabilityRepositoryImpl`, the
demo's `data/demo/DemoRoomAvailability`; the form is `presentation/RoomBookingFormViewModel`; the writes go through
core's `RoomBookingGateway` to `:shared:feature-booking` ([Room booking](booking.md#writes)).

- Join: a plan room's or seat's confirmed booking target (`MapRoom.isuRoomId`) is the booking `room_id`. A room
  without one, or one the service does not list, shows nothing new.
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
  `start` and `end` of the room's bookings that take the time (`BusyInterval`) and drops the rest at once. It is read
  anew for every room and day, never cached, logged or stored; a room missing from the answer is an error, not a free
  day.
- Competing requests (`BookableRoom.competingRequests`, the group's `can_book_unconfirmed`; on 2026-12-15 only group 6
  `Общий аудиторный фонд` has it): as on my.itmo.ru, someone else's booking that is not agreed (status other than 1)
  does not take the time there, so another student may still ask for it and staff choose. Agreed bookings and the
  student's own ones (by booking id among `RoomBookingGateway`'s own bookings) take it everywhere; in every other room,
  and in a room of an unknown group, every busy status does (`BookableRoom.takenBy`). The card's strip and the form's
  overlap rule both read this busy time.
- Retries: every read retries an HTTP 5xx twice (`retryingRead`, 0.4 s then 0.8 s): `roomsInCategory` sometimes
  answers 500 and succeeds on a retry. Writes are never retried.
- `Можно забронировать` is the first place chip when the building has a room with a bookable day ahead; it lists
  those rooms. It means "the service lists the room", not "free now".
- The picked day (`CampusMapViewModel.pickBookingDate`, `RoomBookingView.date`) stays picked for the next bookable
  room that has it; the form opens on it.
- Demo: the plan's coworkings, their seats, meeting rooms and conference halls that have an ISU id can be booked a
  week ahead, and every third classroom (by ISU id) three days ahead, today included, with made-up busy hours per room and day; the
  form opens with the demo phone for each of them, and `Забронировать` and `Отменить бронь` end in the demo's
  `DemoUnavailable` text: nothing is sent.

### Which rooms the app books

Every room the catalog lists, of every group (#780): on 2026-12-17 MyITMO's groups are `Коворкинги и переговорные`
(group 4: the coworkings, the meeting rooms, the quiet coworking's seats in category 1262, ITMO PLACE, the university
museum), `Общий аудиторный фонд` (group 6), `Аудиторный фонд факультетов`, `Конференц-залы` and `Актовые залы`. The
app keeps no list of groups, so a group MyITMO adds is booked too. The create call and its body are the same for every
group (MyItmoApi `createBooking`); what differs comes from the data: the horizon from the category and the room (the
halls about 5-7 days, the classrooms 1-3), competing requests from the group's `can_book_unconfirmed`, the participants
from the room. The form's fields fit an event in a hall and a class in a classroom alike (`Название` is the event's or
the class's name), so they are the same for every room. Staff decide every booking (MyITMO answers status 2): the form
says `Бронь пройдёт согласование: до решения она «Отправлена»` for every room, and the result follows the status of the
answer. The catalog has no sign that a room cannot be booked by this student, so the app shows no such state; a refusal
comes back as MyITMO's answer to the booking.

### Form

`Забронировать` on the card opens `AppRoutes.RoomBookingForm` (`RoomBookingFormArgs`: the ISU room id, its title,
building, floor and the picked day), a form sheet over the map (Android `ui/RoomBookingFormSheet.kt`, iOS
`iosApp/Sources/Features/Map/RoomBookingFormSheet.swift`). Its title is `Бронь 1419` (`Бронь 1302, место 7` for
a seat), under it the floor and the building.

With ITMO.Widgets connected and the organizer known, `Соорганизаторы` offers a multiple choice from the
existing friend list. Only opening it without a loaded list or retrying requests the friends. Search by
name, group or ISU stays on the phone. Tapping `Готово` applies the selection, not the booking.
The field never changes the participant count. A disconnect or removal of a selected friend requires a
new confirmation; the form rechecks the local friend list after the final availability read. A changed
account retires the form.

1. **Edit.** The bookable days as chips, the picked day's strip, `Начало` and `Конец` as half-hour pickers (busy and
   past half hours disabled), `Название`, `Участники` with `От 1 до 6` (the room's `min_cap..max_cap`, at least 1),
   `Телефон` prefilled from `users/status` as `+7 (XXX) XXX-XX-XX` and editable. The first free half hour that has not
   started is the default start, an hour later (clipped to the free run) the default end; the participants default to
   the fewest the room takes. `Далее` checks `BookingRules`; each broken rule shows under its field:
   - outside the horizon: `Этот день нельзя забронировать`;
   - outside 08:00-23:00: `Бронь возможна с 08:00 до 23:00`;
   - the end not after the start: `Конец должен быть позже начала`; shorter than 30 minutes:
     `Бронь не короче 30 минут`;
   - a start that has passed: `Это время уже прошло`;
   - overlapping the busy time (see Competing requests above): `Пересекается с другой бронью: 12:30–13:30`;
   - no name: `Введите название`;
   - the participants: `Участников: от 1 до 6` (`не меньше 1` without a maximum);
   - the phone: `Номер в виде +7 (XXX) XXX-XX-XX` (10 digits, or 11 starting with 7 or 8, with `+`, `(`, `)`, `-` and spaces, are sent in that form).
2. **Confirm.** `Проверьте бронь`: `Аудитория`, `Когда` (`ср, 16 дек., 14:00–16:00`), the name, the participants and
   the selected co-bookers and phone, with the note that staff decide the booking; `Забронировать` or `Назад`.
   Nothing is sent before this step.
3. **Send.** The day's busy time is read once more and the rules checked again (a new problem goes back to the form
   with it shown); then one `createBooking`. The sheet cannot be closed while it is on its way.
4. **Result.**
   - Status 1: `Аудитория забронирована`, the room and the time; `Готово`.
   - Another status (2, sent for approval): `Бронь отправлена`, `Её подтвердят сотрудники ИТМО, до решения она
     «Отправлена»`; `Готово`.
   - MyITMO refused: `Бронь не создана` with `MyITMO не принял бронь: время начала уже прошло`, `...: на этот день
     бронировать ещё нельзя`, or `Ответ MyITMO: «...»` with MyITMO's own text; `К форме` or `Закрыть`.
   - Failed before MyITMO answered with a change (offline, signed out, demo): `Не удалось отправить бронь` with the
     error; `К форме` or `Закрыть`.
   - The answer was lost (a network failure or a 5xx): `bookings/my` is read; a booking of the student for the same
     room, day and hours that is active counts as made. Otherwise `Ответ не пришёл`, `Пока не видно, создана ли
     бронь...`, with `Проверить ещё раз` (reads `bookings/my` again, never resends) or `Закрыть`.

Closing the form with something typed asks `Не отправлять бронь?`. The day, hours, name and participants survive
process death in `SavedStateHandle`; the selected friends and search do not. The phone stays in memory and is read from `users/status`
again.

### Own bookings and cancelling

Under the availability the card lists the student's own upcoming bookings of the room (`Ваши брони`,
`16 дек., 14:00–16:00 · согласована`), the nearest first, read from `bookings/my` once when the first bookable card
shows. A booking the student owns with status 1, 2, 4, 5 or 6 that has not started has `Отменить бронь`, which asks
`Отменить бронь?` with the room and the time, then cancels once; the snackbar says `Бронь отменена`, MyITMO's
refusal as MyITMO wrote it, or the error. An already cancelled booking counts as cancelled; a lost answer reads
`bookings/my` and reports the cancel only when it shows status 7.

After a booking or a cancel, `bookings/my` is read at once and once more about a second later (MyITMO often answers
the first read with the old state); each read ticks `RoomBookingGateway.changes`, on which the card reads the room's
busy time again. `Брони аудиторий` observes the same stored answer, so it changes too.

## Plans and offline

The plans are published by the editor of itmo-map (its schema's README describes the format) as a static tree on
`https://widgets.alllexey.dev/map/app/v2/`: a manifest (schema 2) and content-addressed `files/<sha256>.json`. `CampusMapRepositoryImpl` keeps the last manifest and its files in the cache directory
`campus_plans`:

- The stored manifest serves at once, so the map opens without waiting for the network. Once per process
  `refresh()` asks for a newer one, and a building that has changed is drawn again in place.
- A file is downloaded once, checked against its sha256 and never asked for again; files the manifest no longer names
  are deleted, and so is `campus_map`, where versions up to 2.3 kept ITMO's tiles.
- A manifest of another schema, or no answer, leaves the stored one in use. Without network everything stored works.
- `withdrawn` names buildings that must not be shown, whatever else the manifest says.

The address is `CAMPUS_MAP_URL`: Android `BuildConfig` (`-PcampusMapUrl=<url>` for another server), iOS
`Base.xcconfig` through the bundle's `CampusMapURL`. A local editor of itmo-map serves the same tree.

Released versions up to 2.3 read ITMO's MBTiles from `https://map.alllexey.dev/app/v1/` (srvscripts
`stacks/itmomap/mirror`), which has to stay up while they are in use.

## Data

Six buildings have plans: 13 Кронверкский 49 (`kron`), 273 Ломоносова 9 (`lomo`), 275 Биржевая 14-16 (`birzh`),
279 Гривцова 14-16 (`griv`), 15 Песочная 14 (`peso`), 6 Гастелло 12 (`gast`). They began as ITMO's own plans and are
corrected in the editor since; they are not committed to this repository. `planBuildingId` maps an editor's building to
My ITMO's number; a building added later opens from the list at once, and lessons find it once
`itmo_buildings.json` knows it.

| File | Holds | Code |
|---|---|---|
| `plan` | rooms, corridors, walls, doors | `data/plan/PlanReader.kt` -> `domain/plan/PlanObject.kt` |
| `objects` | lifts, stairs, printers, food, desks, seats and other things | the same |
| `types` | the name of every kind of object | the same |
| `graph` | the routing graph: nodes, and edges by type | `data/plan/PlanReader.kt` -> `domain/graph/IndoorGraph.kt` |

Coordinates are metres, x east and y south from the building's origin; `Geometry.kt` turns them into longitude and
latitude and back. Levels are numbers from 0: level 0 is the first floor.

## Drawing

`presentation/drawing` turns a floor into GeoJSON off the main thread (`FloorDrawing`, one per floor, theme-free), and
`CampusMapStyle` is one generated MapLibre style per theme that knows no building. Changing the floor, the building,
the selection or the route only replaces the data of its sources (`areas`, `walls`, `things`, `labels`, `matches`,
`route`, `selection`), so the plan never goes blank and the camera is not touched.

- Walls are the outlines ITMO drew, joined and filled (`WallOutlines.kt`). Far away they are flat; from 11 points a
  metre they rise, up to 1.2 m at 22.
- Names appear once they fit their room (`LabelText`): the number, then the name under it. Marks of places come
  before names; desks, chairs and seats appear close up.
- The colours of a kind of place are its mark's (`PlaceLook`); classrooms are the lightest floor, corridors the
  background's neighbour.
- The glyphs are Noto Sans Bold from the app (`src/androidMain/assets/map_glyphs`): MapLibre draws Latin and Cyrillic
  only from glyph files, so a system font is not an option.
- Until the first full frame the view shows the plan's background, never MapLibre's default map or a white frame. The
  map shows no MapLibre logo or attribution button; the plans' source and the licences are in Settings, `Лицензии`.

### Marks

`src/androidMain/assets/map_marks` holds a coloured tile with a white glyph for every kind of place and the points of a
route, at 4 pixels a point; the iOS bundle references the same folder. `node scripts/map/marks.mjs` draws them (needs
`rsvg-convert`). The glyphs are Lucide's (ISC) as on the web map, except the stairs and the toilets.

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

`IndoorRouter` follows the campus app's router (`scripts/map/reference-router.mjs`):

- Dijkstra with stable insertion, so ties resolve as in the original.
- Edge cost `round(weight * distance)`; edges at the start and end node cost 0; private points are never passed.
- An edge has a type (`TransitionType`): a floor, stairs, a lift, the yard. A passage closed in the editor for a time is
  left out while it is closed.
- Two candidates, the plain route and one without the yard; equal ones are merged, the cheapest is recommended.
- The walk inside the start and the target room is trimmed.
- Steps say the stairs or the lift and the floor it leads to. The app shows no lengths or walking times.

ITMO's graphs have no way into about 7% of the rooms (checked 2026-12-22 on the published plans: 12 of 397 in 13, 57 of
520 in 273, 31 of 365 in 275, 14 of 309 in 279, 2 in 15 and 2 in 6). For such a room the trip goes to the
closest place on its floor that has a way and the last step says `По 2 этажу к 1206: вход на плане не отмечен`.

`TripPlanner` turns a lesson into legs: from the previous lesson's room in the same building, or from the
target building's entrance; another building is the walk to its entrance, «По городу» (the system Maps) and the
walk from the target entrance.

## Verification

- `PlanReaderTest`, `CampusMapRepositoryImplTest` (common): reading the published files, the stored copy, a new
  manifest, a withdrawn building, a broken file. The plans in tests are made up (`MapFixtures.kt`).
- `WallOutlinesTest`, `FloorDrawingTest`, `PlanCamerasTest`, `CampusMapStyleTest` (common): what is drawn, and where the
  camera goes or stays.
- `RouterParityTest` (host) checks the Kotlin router against `reference-router.mjs` on a synthetic graph
  (`scripts/map/router-fixtures.mjs`). With `CAMPUS_MAP_GRAPHS=<dir of <id>.json>` and
  `CAMPUS_MAP_EXPECTED=<file from router-fixtures.mjs --graphs>` it also checks ITMO's real graphs.
- `RoomMatcherParityTest` (host) checks `RoomMatcher` against `reference-rooms.mjs` on every timetable room of
  Backend's synced lessons: `scripts/map/room-fixtures.mjs <lessons.tsv> <rooms dir>` writes the cases (no plans)
  into the test resources; run with `CAMPUS_MAP_ROOMS=<the same rooms dir>`.
- Screenshot tests use a placeholder instead of the GL view, which renders nothing in tests; the native view is
  checked on a device.
- `RoomAvailabilityRepositoryImplTest` (host) runs the booking reads over MyItmoApi on synthetic answers: the join,
  the horizon, the retries, what is dropped from the occupancy, competing requests, the demo; `BookingRulesTest` and
  `BookingTextsTest` cover the horizon, the half hours and the texts; `BookingCheckTest` every rule of the form
  and `BookableRoom.takenBy`.
- `RoomBookingFormViewModelTest` (common) takes the form through its steps over `FakeRoomBookingGateway`: the
  defaults, the errors, the confirmation, one send, the re-check before it, every result, the lost answer and its
  check, the phone kept out of the saved state, a classroom and a hall booked through the same form; `CampusMapViewModelTest` the form arguments, the own bookings and
  the cancel. The writes themselves are tested in `:shared:feature-booking`.
- `MapCameraMemoryTest` (host) takes the camera memory through a saved-state restore; `CampusMapViewModelTest`
  covers the view coming back after process death.
