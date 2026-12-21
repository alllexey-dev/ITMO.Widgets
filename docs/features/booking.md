# Room booking

`Брони аудиторий` shows the student's own room bookings from my.itmo: the rooms, coworkings and seats they booked,
and the bookings another student added them to as a co-booker; an own booking that has not started can be cancelled
here. Booking itself starts from a room of any group on the campus map ([Campus map](map.md#booking), #703, #780).
The code is the `:shared:feature-booking` module, which also holds the booking writes for the map
([Writes](#writes)). Vocabulary: [GLOSSARY.md](../../GLOSSARY.md).

## Профиль row

`RoomBookingsProfileEntrySource` contributes the `Брони аудиторий` row to Профиль through
`core/profile/ProfileEntrySource` ([Profile](me.md)): id `booking`, icon `event_available`, `AppRoutes.RoomBookings`
on tap. The row is shown while the stored answer has at least one booking of any status, and hidden with none or
before any answer. Its status is the start of the nearest upcoming booking in Moscow time (`16 дек., 16:00`), nothing
without one. A Профиль that finds no stored answer, or one older than 3 hours, asks my.itmo again once, so a booking
made on the site shows up on its own; a failure keeps the stored answer.

## Screen

`AppRoutes.RoomBookings`, a screen pushed from Профиль, over `RoomBookingsViewModel` (Android
`ui/RoomBookingsScreen.kt` in `androidMain`, iOS `iosApp/Sources/Features/Booking/RoomBookingsScreen.swift`).
`RoomBookingsPresenter` builds every text.

- `Предстоящие`: the upcoming bookings in one group, or `Предстоящих броней нет`.
- `Прошедшие и отменённые` with their number: a row that lists or folds the rest (folded on open,
  `RoomBookingsViewModel.togglePast`), read out as `развёрнуто` or `свёрнуто`.
- Each booking: the room's name (its number, the event or `#id` when my.itmo sends none); the day and the hours in
  Moscow, `ср, 16 дек., 12:00–14:00`, with the year for another year and both days over midnight; `ауд. 1410` unless
  the name already holds the number, and the category (usually the building) or the address; the event with the
  number of participants; `Организатор: Фамилия И. О.` on a booking the student co-books (`Вы соорганизатор` when
  my.itmo sends no name) and `Соорганизаторы: ...` with the others, the student left out; the status pill.
- `Отменить бронь` under a booking the student owns (not co-books) whose status is 1, 2, 4, 5 or 6 and which has
  not started (`OwnRoomBooking.canCancel`). It asks `Отменить бронь?` with the room and the time, then cancels once;
  a spinner replaces the button meanwhile, and the snackbar says `Бронь отменена`, MyITMO's refusal as MyITMO wrote
  it, or the error (the demo's `DemoUnavailable` text in the demo).
- States: loading (no stored answer yet); `Броней нет`; `Не удалось загрузить` with the error and `Повторить` when
  nothing is stored and the request failed; the stored answer under `Обновлено N ч назад` after a failed
  refresh. Pull to refresh on both platforms.

### Order

`RoomBookingAgenda` (`domain`) splits and sorts; my.itmo's own order is not used (it is not newest first).

- **Upcoming**: an active status and not over yet, the nearest start first (one going on now leads), ties by the lower
  booking id.
- **Past and cancelled**: everything else, the latest start first, ties by the higher id. A rejected or cancelled
  booking of a future day is here too: it no longer takes place.
- A booking is over when its end has passed. my.itmo does not check times, so an end that is not after the start
  is ignored: the booking counts as ending at its start, and the screen shows only `пт, 18 дек., с 15:00`.

### Statuses

| id | my.itmo | Pill | Tone | Active |
|---|---|---|---|---|
| 1 | Согласована | `согласована` | success | yes |
| 2 | Отправлена | `отправлена` | neutral | yes |
| 3 | Отклонена | `отклонена` | error | no |
| 4 | Проект | `черновик` | neutral | yes |
| 5 | На редактировании | `нужно исправить` | warning | yes |
| 6 | На рассмотрении | `на рассмотрении` | neutral | yes |
| 7 | Отменена | `отменена` | neutral | no |
| 8 | Выполнена | `состоялась` | neutral | no |
| other | its name | my.itmo's name in lower case, `статус неизвестен` without one | neutral | yes |

Active is the set in which my.itmo lets the owner cancel (1, 2, 4, 5, 6), as MyItmoApi documents it. An unknown id
counts as active, so a new status never hides a booking that may still take place.

## Data

`RoomBookingRepositoryImpl` (one instance, `bookingModule`) reads `itmo.booking.getMyBookings()`
(`GET /api/booking/bookings/my`): every booking the student made or co-books, of every status, cancelled and past
ones included. A null list counts as none.

| Kept | Dropped in `data` |
|---|---|
| booking id, room name and number, category name, address, start and end, status id and name, event name, participants, the owner's short name when the owner is someone else, the other co-bookers' short names | the contact phone, every ISU number, the comment, the equipment, the virtual room links, the room passwords |

- **Own or co-booked.** A booking whose `owner_isu` is not the signed-in student's ISU is co-booked. Without a known
  ISU every booking counts as own.
- **Stored answer.** The last successful answer is kept in booking/bookings.json in the no-backup directory
  (`RoomBookingFileStore`) with its wall-clock time and the account's ISU. The screen and the Профиль row read it
  first, so they open offline. A file of another account or a corrupt one is removed. Sign-out removes it
  (`SessionDataCleaner` `booking`); an answer that lands after sign-out is dropped.
- **Offline and errors.** As [finances](finances.md#data): a failed refresh keeps the stored answer and shows its age;
  errors map in core's `toMyItmoAppError`; an answer MyItmoApi cannot decode is a retriable `AppError.Unknown`; a file
  that cannot be written is `AppError.Unknown` and changes nothing.
- **Privacy.** Names of other students are personal data: they stay short (`Фамилия И. О.`), in the no-backup file
  and on the screen. Nothing goes to Backend or a widget, nothing is logged.
- **Demo.** `DemoRoomBookings` answers around the demo's academic day without a request (`BookingDemoGateTest`):
  an agreed meeting room tomorrow with two demo friends as co-bookers, a quiet-coworking seat under review, a booking
  a demo friend made with the student as a co-booker, a finished one and a cancelled one.

## Writes

`RoomBookingGatewayImpl` (one instance, `bookingModule`) implements core's `core/booking/RoomBookingGateway`, the
contract through which the campus map books and both screens cancel; the map does not import this module.

- **Calls.** `booking.createBooking` (`POST /api/booking/bookings/`), `cancelBooking`
  (`DELETE /api/booking/bookings/{id}`) and `getUserStatus` (`GET /api/booking/users/status`, the contact phone,
  reformatted to `+7 (XXX) XXX-XX-XX`). The demo answers the phone with `DemoRoomBookings.PHONE` and refuses every
  write with `AppError.DemoUnavailable` before any request.
- **Outcomes** (`RoomBookingWrite`): `Booked(id, status)`, `Cancelled` (also MyITMO's `already_cancelled_booking`),
  `Refused` (MyItmoApi's `TooLate` and `TooEarly`, or MyITMO's own `error_message` on a numeric error code, shown as
  MyITMO wrote it), `Failed` (401, 403 and other 4xx, offline before sending), `Unconfirmed`.
- **Checked live on 2026-12-15** (a meeting room of group 4): `POST` answered HTTP 200 `{"status": 2,
  "booking_id": N}` in about 0.6 s; `bookings/my` listed the new booking 0.3 s later with the same room id, the start
  and end as ISO with `+03:00` (`2026-12-18T08:00:00+03:00`), status 2 `Отправлена` and the phone stored as
  `+7 (XXX) XXX-XX-XX`; `roomBookings` showed it too. `DELETE` answered HTTP 200 with `result: null`, after which the
  booking is status 7 `Отменена` in `bookings/my` and gone from `roomBookings` filtered by the busy statuses; a second
  `DELETE` answered HTTP 400 `already_cancelled_booking` with an object in `error_details`. A booking may in theory be
  answered with status 1, so the outcome follows the status of the answer.
- **Every room group.** The map books rooms of every MyITMO group through the same call and body
  ([Which rooms the app books](map.md#which-rooms-the-app-books)); this module has nothing per group. Only a room of
  group 4 has been booked live so far.
- **Co-bookers.** The [form](map.md#form) can include friends (#706). `RoomBookingRequest.coBookers` is a
  snapshot of their distinct ISU numbers. MyItmoApi sends these as `co_bookers` (an empty array if none).
  The gateway refuses invalid numbers, a missing organizer or the organizer's own ISU when adding co-bookers.
  The number of participants is independent. Backend receives no booking details.
- **No retry.** A network failure or a 5xx after sending is uncertain: the booking is looked for in `bookings/my`
  (an own active booking of the same room, day and hours, `check`) and the cancel is confirmed only by status 7;
  nothing is sent again. A booking still not found is `Unconfirmed`; the form offers `Проверить ещё раз`.
- **Refresh.** After a write `bookings/my` is read at once and once more after 1 s in the app's scope (it outlives
  the screen; MyITMO often answers the first read with the state from before the write). Each read ticks `changes`:
  the map reads the room's busy time again, and this screen and the Профиль row follow the stored answer. Each read
  also asks the schedule widgets for a new snapshot (`ScheduleWidgetRefreshRequester`), since they show the own
  bookings as rows.
- **Schedule rows.** `observeOwn()` (the own bookings with their room and address) and `refreshOwn()` feed the
  [room booking rows](schedule.md#room-booking-rows) of the schedule, Сегодня and the schedule widgets.
- **Personal data.** `RoomBookingRequest` and the form's state hide the phone, title and co-bookers in `toString`;
  nothing here logs. The phone is not stored: the form keeps it in memory and sends it; `users/status` is read for
  every form and not cached.

## iOS

`RoomBookingsScreen` is a SwiftUI screen over the same view model (`Routes+Booking.swift`, `RouteFeature.BOOKING`);
the Профиль row comes from the same `ProfileEntrySource` through `MeViewModel`. Snapshot tests:
`iosApp/Tests/SnapshotTests/Features/RoomBookingsSnapshotTests.swift` over `RoomBookingsSamples`.

## Tests

- `RoomBookingAgendaTest` (`commonTest`): the order and the split, every status, an end before the start.
- `RoomBookingsViewModelTest`, `RoomBookingsProfileEntryTest`, `BookingDemoGateTest` (`androidHostTest`): the real
  MyItmoApi client over a Ktor `MockEngine` with synthetic fixtures in `src/androidHostTest/resources/myitmo/booking/`,
  a fixed clock and a fake file system: the order regardless of my.itmo's, a co-booked booking, an end before the
  start, an unknown status, none and a null list, offline with the age, an ITMO error, an undecodable answer, what
  the stored file keeps, sign-out (also while a request is on its way), another account's and a corrupt file.
- `RoomBookingGatewayImplTest` (`androidHostTest`, the same `MockEngine` with MyItmoApi's synthetic write answers):
  the ISU-only co-booker list and rejection of the organizer,
  a booking and its follow-up read, the refusals, MyITMO's own text, a 4xx, a lost answer found in `bookings/my` or
  not (never resent), a 5xx, a booking of another room or someone else not matched, a cancel, an already cancelled
  one, a lost cancel, the phone, the demo without requests. `RoomBookingsViewModelTest` covers which bookings can be
  cancelled, the question, one send at a time and the messages.
- `RoomBookingsScreenTest` (texts, the fold and touch targets), `BookingScreenshotTest` (baselines in
  `shared/feature-booking/screenshots/`), `BookingModuleTest`.
