# Schedule

Product behaviour: [Как это работает: расписание](../how-it-works/schedule.md).

`feature/schedule` is the Расписание tab: an infinite feed of days with a week strip, the month sheet, the
friend picker and a friend's or a teacher's schedule in the same feed, and the lesson sheet (`Лист пары`) that every lesson list
opens. The background change check is in [schedule changes](schedule-changes.md), the phone calendar and `.ics`
export in [calendar](calendar.md).

## Modules

- `:shared:feature-schedule` holds domain, Compose-free view models ([ADR 0031](../adr/0031-swiftui-ios-screens.md)),
  the Android screens in `androidMain` ([ADR 0035](../adr/0035-ios-without-compose.md)) and data. `:app` keeps
  only the Android widgets, workers, the change notification and the phone calendar; `ScheduleRulesTest` (`:konsist`)
  keeps them there. iOS draws the same view models in SwiftUI (`iosApp/Sources/Features/Schedule/`).
- My ITMO comes through MyItmoApi, Backend through Core 2.0's `ScheduleApi`: `syncLessons` (best-effort upload of
  own lessons, skipped while Backend already accepted the same snapshot within 24 h, `BackendUploadPreferences`),
  `userLessons` (another user's schedule) and `friendsOnLesson`, all behind `BackendGate`. Every
  network call checks `DemoMode` first (`DemoSchedule`).
- Screens take state and callbacks only; the entry performs effects (the meeting link, profiles, Спорт, navigation).

### Files

All schedule files are kotlinx JSON (`ScheduleStoreJson`) with the keys 2.2 wrote, so 2.2 files read unchanged in
both directions (`app/src/androidTest/.../upgrade/stores/`). Stores write through `AtomicTextFile` (`<name>.new`,
sync, atomic move).

| File | Format |
|---|---|
| `cacheDir/schedule_cache/<isu or default>_<date>.json` | gzipped day; a file that does not decode is a cache miss |
| `filesDir/schedule_changes/state.json` | `format` 1 ([storage](schedule-changes.md#storage)) |
| `filesDir/teacher_lessons/weeks.json` | `format` 1 ([lessons with a teacher](#lessons-with-a-teacher)) |
| `filesDir/calendar_sync/state.json` | `format` 1 ([synchronization](calendar.md#synchronization)) |
| `noBackupFilesDir/widgets/schedule_snapshot.json` | top-level `formatVersion` 2 ([widgets](widgets.md#schedule-widgets)) |

## Data

- `ScheduleDaysImpl` joins the cache of one user with the found changes (the newest on each occurrence; a cancelled
  lesson of the own schedule stays on its old day, struck through) and, for the own schedule, the sport queues while
  their rows are on; for another user it marks `Вы` on the occurrences the own cache has too. The join runs on the
  default dispatcher.
- Cache: a file per user and date, kept however old until a refresh replaces it or a clear removes it: offline or
  while MyITMO is down the screens and widgets show the last known days, and `LessonDay.cachedAt` says when they were
  saved (Сегодня's stale label). Memory holds each day decoded once; an observer emits only when one of its own days
  changes. A refresh keeps the loaded range (including pages fetched by
  scrolling) and replaces it with one snapshot after success; partial lists are never published. Dates missing from
  the response are removed; other ranges and users are kept. For overlapping refreshes of one user, the latest
  started successful request wins each date, even an empty or omitted one. An older response still fills the rest
  of its range in one snapshot. Refreshing the own schedule skips sport requests while queue rows are off.
- `Forbidden` for a foreign schedule removes that user's cache and invalidates their outstanding requests.
  Clearing the session invalidates all outstanding requests. A late success or denial from an invalidated request
  cannot change the new cache. Ordinary network failures keep cached content.
- One instance of each repository, gateway and source per process (`scheduleDataModule`); workers, widgets and the
  list adapter reach Koin through `KoinStarter`. Sign-out runs four `SessionDataCleaner`s: cache, change history,
  teacher weeks, calendar sync.
- A room booking comes from MyITMO as a lesson of the plain type in the booking flow (`flow_type_id` 5): the
  schedule gives it `ROOM_BOOKING_TYPE_ID`, named `Бронь помещения`.

## Lessons with a teacher

`core/schedule/TeacherLessonsGateway.taughtBy(teacherIsu)` feeds the [review editor](reviews.md#editor): subjects of
the viewer's own academic lessons with that teacher (newest first) and their `flowId`s. `TeacherLessonsGatewayImpl`
samples the personal My ITMO schedule by Monday-Sunday weeks (`StudyWeeks.sampled`): in the current and 3 previous
academic years the weeks containing 25 September, 3 December, 24 February and 5 March (not starting after today),
plus the current week once. At most 17 requests, all in parallel. Keeps `flowTypeId == 2` lessons with that
`teacherId`. Read only: never uploaded, never touches the schedule cache.

- The result is a flow: after each week it emits everything so far, newer weeks first. A failed week is skipped and
  retried next time; only when all fail is the single emission an error.
- Past weeks never change: `TeacherWeeksFileStore` keeps them in `filesDir/teacher_lessons/weeks.json` (format 1,
  atomic, excluded from backup); weeks no longer sampled are dropped on write. The current week is always requested.
  A corrupt or foreign-format file is ignored and replaced.
- `clearSessionData()` deletes the file; an answer requested before the clear is not stored. The recordbook is not
  used (its teachers carry no ISU).

## What a teacher gives now

`core/schedule/TeacherNowGateway.lessonOf(teacherIsu)` is the data of the person card's first fact, `Сейчас: ауд. 1506, до 13:10`. It asks My
ITMO's teacher timetable (`ScheduleApi.getTeacherSchedule`, `/api/schedule/teacher/{isu}`) for today on every call;
the caller decides how often. The lesson running at academic now, else the next one today, else null; room bookings
(`flowTypeId` 5) are left out and lessons with the same time, subject and place for several groups merge into one.
A student's or unknown ISU answers with days without lessons, so null. Demo answers from the demo week. Read only:
never uploaded, nothing cached.

## A teacher's timetable

`AppRoutes.TeacherSchedule(isu, name)` (from `Расписание занятий` on the [person card](social.md#person-profile)) is
the pushed feed of `AppRoutes.UserSchedule` with `ScheduleFeedViewModel.ARG_TEACHER`: the view model reads
`TeacherScheduleDays` instead of `ScheduleDays`. `TeacherScheduleDaysImpl` asks My ITMO's teacher timetable
(`ScheduleApi.getTeacherSchedule`) for each range the feed loads and keeps the answers in memory, one instance per
feed: nothing on disk, nothing uploaded, no Backend opt-in needed. Room bookings (`flowTypeId` 5) are left out;
lessons with the same time, subject and place for several groups are one `DayLesson` with every group in `groups`
(the row's `Лекция · M3206, M3207`, the sheet's flow), the same grouping as
[what a teacher gives now](#what-a-teacher-gives-now). A student's or unknown ISU answers with days without lessons.
Demo answers from the demo week.

## The feed

`ScheduleFeedViewModel` reads a window of whole weeks around the visible day from `ScheduleDays` (the same source as
Сегодня's `DayLessonsGateway`), re-evaluated every minute.

- Every day the refresh answered for is represented: a day with lessons is a sticky header over the
  shared lesson timeline (`core/lesson/LessonTimelines`, the rules of Сегодня), whose rail ends in a mark with the
  time the day's lessons end (`Конец пар`, then `Пары закончились` on today) and whose current lesson says
  `ещё 41 мин`; a weekday without lessons is one
  short row; a free Saturday and Sunday are one `Выходные` row. Days no refresh answered for yet are left out,
  so a missing day never reads as free.
- `StudyCalendar` uses the common dates in appendix 1 of ITMO's [2025/26](https://edu.itmo.ru/files/896)
  and [2026/27](https://edu.itmo.ru/files/934) calendars. A holiday, or a winter or summer break in the own
  timetable, gets one named row across consecutive known dates, even across a week boundary. It names the
  published period, not an assurance of free time. Lessons, cancellations, sport and bookings inside it stay
  visible and reachable. Graduation-only breaks are excluded. Add the next year only after ITMO publishes it.
- The toolbar and week heading use the same number. In these two academic years, week one contains 1 September
  or 4 February. When MyITMO reports exactly one more than the calendar, the feed shows the calendar number.
  For example the week containing 4 November 2026 is week 10 in the [public timetable](https://itmo.ru/ru/schedule/3/306984/raspisanie_zanyatiy.htm),
  but `week_number` was 11. Other numbers, missing weeks and the stored responses are unchanged.
- The week strip pages by weeks with a swipe: settling on a week shows its Monday (today on the current week), a tap
  shows that day. Pages and settled callbacks identify a week by its Monday, never by a mutable index. Only a settled
  user gesture selects a week; programmatic synchronization and prepending pages do not. A new date jump wins over a
  stale settled callback; a later user gesture takes over from the old jump.
  Each day shows up to five dots for lessons that are taking place, in start-time order, using the timeline's
  lesson type colours. Each changed lesson has an outline. If only cancelled or hidden lessons changed,
  the last dot becomes a solid warning instead (a single warning on an otherwise empty day).
- The view reports the day at its top and its ends: the window grows by two weeks there. A jump (a strip day, the
  month sheet, `Сегодня`, the `today` link) brings the day's weeks in and scrolls there once (`FeedJump`). A free
  Sunday lands on its `Выходные` row. Each direction has at most one expansion in flight; identical range requests
  share their load within one owner generation, and switching away and back starts a new generation. On iOS a lazy
  list positions a jump twice after layout; cancellation stops the old jump before its second pass, and visible-day
  callbacks cannot overwrite a jump still pending in the ViewModel.
- The first show loads the window once; each return of the app to the foreground (`AppForeground`) reloads it
  silently, a tab switch, a pop or a sheet closing does not. A pull reloads it and, on the own schedule, brings the
  phone's calendar up to date when it is synced. Nothing cached and a failed load: the error state; a failure behind
  content: a snackbar (Android) or a banner (iOS).
- A friend's schedule is the same feed with `Вы` on the lessons the viewer's own cache has on the same occurrence and
  `Вернуться к своему`. The friend survives process death (`SavedStateHandle`). A schedule closed to the viewer
  (`Forbidden`, `NotFound`, ...) is the error state. `AppRoutes.UserSchedule` (from a profile) is the same feed on a
  pushed screen, without the month sheet and picker.
- `TabRequest.ScheduleToday` (the `today` shortcut, the widget) waits in the navigator until `ScheduleTabRoot`
  consumes it once: the own schedule on today. Another user's schedule never reads it.

## The month sheet

`AppRoutes.ScheduleMonth(date, userIsu)`: the month of the visible day with a dot per lesson (at most four; cancelled
lessons and queues do not count). Each month shown is refreshed once in the background. `Открыть` answers the feed
with `DatePick` (Android's result bus, iOS `AppRouter.open(_:onResult:)`) and closes the sheet.

## Friend picker

`AppRoutes.FriendSelector(selectedIsu)` (`FriendSelectionContract.NO_USER_ISU` for the own schedule), content height,
opened by the feed's friends button. Friendships and privacy are in [Social](social.md); whether a schedule is open is
Backend's answer (`sharing.schedule`), the picker never decides it.

- `FriendPickerViewModel` reads `FriendRepository` (social's, behind the opt-in): `Моё` first, then the friends whose
  schedule is open by name, then the others by name. Each open row says where the person is now from today's
  lessons of their schedule (refreshed once per opening); nothing until today is known.
- A friend whose schedule is closed to the viewer is dimmed and cannot be picked; no lock and no reason (someone
  else's privacy is not a gate). No people search.
- Without the connection a gate offers `Подключить`; an error offers `Повторить`.
- One tap sends one `FriendPick` and closes the sheet (Android: the Navigation 3 result bus, taken by
  `ScheduleTabRoot`; iOS: `AppRouter.deliver(_:from:)`). Closing delivers nothing.

## Pending sport rows

`Автозапись на спорт` (`SchedulePreferencesRepository`, default on; a stored off stays off) adds the own active sport
queues to the schedule, Сегодня and both schedule widgets, as lessons with `очередь 2 из 5` (Backend's place in the
queue; plain `очередь` while the place is unknown or the lesson is only predicted).

- `PendingSportBookingsRepository` (`core/sport`) excludes cancelled, terminal, started and already-signed entries;
  queues on the same lesson collapse into one row; unpublished predictions use prototype dates plus two weeks.
  Its observers share one projection kept current in the application scope from the first observer on, so a screen
  that subscribes again starts from the known queues, not from an empty list.
- Observed only when the preference is on and only for the own schedule; never for friends or the official cache.
  The Backend opt-in stays an independent gate in the data layer.
- A queue is never `идёт` or `далее` and does not count as a lesson (the day's count, the strip's and the month's
  dots). An error or empty snapshot from this source only removes the queues.

## Room booking rows

`Брони аудиторий` (`SchedulePreferencesRepository.observeRoomBookingsEnabled`, key `schedule_room_bookings_enabled`,
default on; a stored off stays off) adds the own room bookings from MyITMO to the own schedule, Сегодня and both
schedule widgets, as rows of the day they start on.

- The source is core's `RoomBookingGateway.observeOwn()`, implemented by [room booking](booking.md); the schedule
  does not import that module. The own schedule's refresh also reads the bookings (`refreshOwn`) while the rows are
  on, in parallel with the sport queues; a failure there does not fail the schedule.
- Only the student's own bookings, not ones where the student is a co-booker. Rejected (status 3) and cancelled (7)
  ones are left out; agreed (1) and done (8) show as they are; every other status (sent, under review, draft, needs
  editing, unknown) carries the warning pill `ждёт согласования` (`LessonPillKind.UNCONFIRMED`).
- A row (`toScheduleRow` in `domain/RoomBookingRows.kt`): the room's name (else its number, the event, `#id`) as the
  subject, `Бронь помещения` as the type (`ROOM_BOOKING_TYPE_ID`), the room number and the address, the event as the
  note. A booking past midnight ends at 23:59 of its day. When MyITMO's schedule already lists the booking as a lesson
  of its booking flow at the same time in the same room, the row is not repeated.
- A row is never `идёт` or `далее`, does not count as a lesson (`DayLesson.countsAsLesson`: the day's count, the
  strip's and the month's dots, Сегодня's countdown and route button, the widgets' lesson to go to and their counts) and
  never notifies. The rail's end mark follows the last row, so it stays in order after a late booking.
- A tap opens the room on the [campus map](map.md) (`LessonTarget.RoomBooking`, `AppRoutes.CampusMap` with the
  row's place).
- Never for a friend's or a teacher's schedule. The demo has its fixture bookings (`DemoRoomBookings`): an agreed
  meeting room tomorrow and a coworking seat under review in three days.

## Lesson sheet

`Лист пары` is one sheet for every lesson list (the feed, Сегодня, the bell, the subject's Пары):
`AppRoutes.LessonDetails` for a timetable lesson, `AppRoutes.PendingSportDetails` for an own sport queue. The
lesson travels in the route's arguments (`LessonSheetArgs`, one JSON string in the `SavedStateHandle`); nothing is
fetched for the lesson itself. On Android the feed and Сегодня open a sport lesson or an own queue through
`SportDetailsRedirect`: the sport tab's lesson sheet when `SportBookingsHolder` finds the booking, this sheet
otherwise; iOS always opens this sheet.

- The room big (`Онлайн` for an online lesson) with the building's full address (`BuildingDirectory`, else MyITMO's
  text). Actions, only the relevant ones: `Маршрут` for an in-person lesson (the [campus map](map.md) with the route
  from the day's previous lesson), `Видео` (opens the meeting link; the row `Скопировать ссылку на встречу` below copies
  it, the link itself is never shown), `Друзья`, `Ссылки` and `Предмет`
  from the first `LessonSubjectSource` that knows the subject (an open set in `core/lesson`).
- The tiles never reflow once shown: their row keeps its height until the opt-in and the subject are known (the
  subject at most 1 s), and `Друзья` stays in place, disabled, while the friends load and when nobody is on the
  lesson.
- The recordbook's source (`RecordbookLessonSubjects`) takes the record book subject of the lesson's half-year that
  the subject page would bind (`SubjectContextResolver`: a confirmed binding or the same id, else the one subject of
  that name not bound elsewhere). `Предмет` opens its [page](subject-page.md), `Ссылки` the page on `Материалы`;
  both stay hidden when no record book subject matches.
- The sheet opens often, so this source reads caches and may be stale: the record book list is the repository's
  memory cache, the links are the ones stored on the device. Only a subject whose links the device has never loaded
  gets one links request (`SubjectLinksRepository.refresh`, behind the opt-in) when its sheet opens.
- The newest found [change](schedule-changes.md) of the occurrence, field by field.
- The teacher with a directory photo (`core/social/PersonPhotosRepository`, no Backend opt-in) and the tone of
  the reviews in words (`TeacherLevelsRepository`, behind the opt-in), which opens the person; an own queue or a
  booked sport lesson as a row that leads to Спорт. `LessonSheetViewModel` seeds the cached photo URL and loads it
  independently of the lesson's other content, publishing `LessonTeacher.pictureUrl`; both platforms use their
  standard avatar components, falling back to initials without a photo or a known ISU.
- `Друзья на паре`: `GET /api/schedule/lessons/{pairId}/friends?date=`; Backend returns accepted friends who attend
  and share their schedule with the viewer. Absent without the opt-in or on an error.

## iOS

SwiftUI over the same view models ([iOS app](../ios.md)): `ScheduleScreen.swift` has the feed, `ScheduleSheets.swift`
the lesson sheet, the month sheet and the friend picker (`Routes+Schedule.swift`). The week strip stays a few points
off the bar above it: a scroll view touching the bar's edge takes the bar's height as a vertical content inset and
draws its days outside its clip (`ScheduleUITests.testWeekStripIsDrawnOnLaunchAndAfterATabSwitch` checks the
pixels). iOS animates programmatic week changes unless Reduce Motion is on. See also
[schedule changes](schedule-changes.md#ios), [calendar](calendar.md#ios), [widgets](widgets.md#timeline-widgetkit).

The feed has no `scrollPosition` binding: it reads the visible rows with `onScrollTargetVisibilityChange`, so a sheet
presenting or dismissing never re-anchors a lazy section. A date jump scrolls to the day's header (`jump-<key>`, the
timeline has its own id) and stays pending until the rows above it load; a vertical drag or a lesson tap cancels it.
The visible date and edge loading follow only the user's own scrolling. A sheet's identity is its whole route with
the arguments, so another lesson opened while the last one is still closing gets its own view model
(`ScheduleUITests.testRepeatedLessonSheetsKeepTheFeedPosition`,
`testReplacingALessonBeforeDismissalSettlesShowsTheNewDetails`).
