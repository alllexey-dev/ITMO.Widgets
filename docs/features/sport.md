# Sport

Product behaviour: [Как это работает: спорт](../how-it-works/sport.md).

The Спорт tab is `Моё` and `Запись` under the static root header: a fixed `SegmentedChoice` over a pager of the two
parts, so a tap or a horizontal swipe switches them. The week strip keeps its swipes to the weeks and never switches
the part. `Откуда баллы` (`AppRoutes.SportPoints`) is a pushed screen. View models are shared and Compose-free
(`presentation/`, texts are `UiText` keys); Android draws them in Compose (`androidMain`), iOS in SwiftUI
(`iosApp/Sources/Features/Sport/`). Official data comes from MyItmoApi; queues, sections, friends' bookings and the
queue limit come from Backend behind the custom-services gate.

The score ring uses pink for visits and blue for bonus points below 100 credited points. At 100 or more it is solid
green, as in the recordbook.

## Screens

- `Моё` (`SportMyViewModel`): the score ring, bookings and queues as lesson cards by day, then `Секции`. Ended
  bookings and finished queues are not listed; queue results live in the bell.
- The status area of `Моё` (`SportStatusPresenter.lines`), a list group right under the ring, one row per known fact
  and in this order: the debt, the sign-up attempts, the health group. `Попыток записи: 13 из 25` is My ITMO's free of
  total (`/api/sport/personal/have_attempts`); with none left the row reads `Попытки записи закончились` and with
  `can_sign_in` false `My ITMO сейчас не даёт записаться`, both in the error tone with `Использовано N из M` below. The
  health group is My ITMO's name as sent (`/api/sport/personal/health_level`). The debt row
  (`/api/sport/personal/debt`) reads `Долг: нужно 20 баллов` in the error tone (a whole number without decimals, a
  fraction only when My ITMO sends one, `Долг по физкультуре` without a number) and opens the debt sheet
  (`SportDebtSheetUi`): the points, the special attempts when sent and that visits clear it. A row whose request
  failed or has no data is hidden; the area never makes the screen an error, and with nothing known it is gone.
- `Запись` (`SportSignViewModel`): search, quick chips, the week strip, the day's rows with one action. A row's
  second line is the teacher (`Иванов И. И.`, `shortPersonName`) and the building; a free lesson, almost every one,
  names no kind, other kinds lead with the kind and its dot (`• Секция, Иванов И. И., Кронва`), and a standards
  lesson (My ITMO's type 6, `SportLesson.isStandards`) has a `Нормативы` pill instead. A narrow row wraps the line
  rather than cut the teacher. The lesson sheet still names every kind. `Доступные`
  hides the lessons the viewer can neither sign up for nor queue for and keeps the own ones; `Есть места` keeps those
  bookable now and the own ones. Every filter starts off. A clash with an own lesson (MyITMO's `intersection`) names
  the lesson from the timetable cache (`DayLessonsGateway`); it only warns, never blocks.
- Search includes an own booking or active queue even outside free attendance when the catalog contains the lesson.
  A queue bound to a published lesson uses that lesson's id even after the prototype leaves the catalog. Resetting
  an empty result clears the search and filters but keeps the day; resetting the filter sheet keeps the search.
- The week strip runs from the current week to the week of the catalog's last lesson, published or predicted, at
  least to the next week and at most five weeks ahead (`MAX_WEEKS_FORWARD`). My ITMO publishes about two weeks ahead
  and answers `/api/sport/sign/schedule` with everything published from `date_start`, ignoring `date_end`; the
  queue's predictions add the two weeks after that.
- The building filter lists the buildings of My ITMO's dictionary that have lessons, then `Другие корпуса` for
  lessons outside it (My ITMO's `Другие объекты`, id 0, and buildings it does not list), then `Онлайн` for online
  rooms (id -1), each only when it has lessons.
- The lesson sheet (`SportLessonSheetPresenter`): places, status, the clash, one action, conditions, teacher (with
  the tone of the reviews from `TeacherLevelsRepository`, nothing without the opt-in, demo levels in the demo),
  friends, share. Under a plain `Записаться` a line says that signing up spends an attempt and how many are left
  (`SportStatusPresenter.signUpNote`); joining a queue is not a My ITMO booking, so it gets no such line.
- `Откуда баллы` (`SportPointsViewModel`) reads My ITMO's award history, `attendances` of `/api/sport/personal/score`.
  The total is visits plus at most 40 bonus points (`SportPointsUiState.BONUS_CAP`), a UI formula, not an official
  rule. The credit day is when that total first reaches 100. There is no forecast.

## Actions

- `SportLessonActions` runs a lesson's action for every screen: sign in, sign out, join or leave a queue. A busy
  lesson ignores another tap; a queue asks first (`SportPrompt`). A debug template lesson (negative id) reaches no
  server.
- The lesson sheet sends its one action once (`SportDetailsSubmission`) to the part that opened it, which runs it only
  while the lesson still offers it now (`SportLessonActions.runOffered`); otherwise `Занятие уже недоступно`. A sheet
  opened by the shell asks before a cancellation itself (`AppRoutes.CancelBookingConfirm`).
- A pending `TabRequest.SportLesson` selects `Запись` and opens the lesson's sheet once the catalog answers, also when
  the filters hide it (`SportSharedLessonResolver`). A prediction keeps its prototype's id, so a lookup prefers the
  shown day, then the linked lesson.
- `Поделиться` exists while the lesson has not ended, for ids > 0 and for predictions
  (`/sport/p/{prototypeLessonId}`, [app links](app-links.md)).

## Sections

A section is auto-sign for the auto-sign: the user makes a booked lesson a section, and Backend queues its slot, the
same lesson every two weeks, through an ordinary auto entry for each occurrence as soon as auto-sign for it opens (its
prototype, the lesson two weeks earlier, is published), in subscription order and only while the monthly limit has a
free slot. Semantics are in Backend's sport automation contract (Sections).

- `SportSectionRepository` calls `/api/sport/sections` behind the opt-in; the demo shows `DemoSport.sections` and
  refuses changes.
- `SportSectionsHolder` is the one app-wide holder of the sections, slots, in-flight changes and notices; `Моё` and
  every lesson sheet go through it.
- Only a booked lesson's sheet offers `Сделать секцией`; the slot's cap is a share of the lesson's places (Backend's
  rule).
- Each date of a section is `очередь 2 из 5` (the place in the lesson's auto-sign queue, where section and manual
  entries alternate, a section first), `запись не открыта`, `пропустим` (off, its queue cancelled, the place kept) or
  `лимит исчерпан` (not retried). Each date spends one queue of the monthly limit. Turning a section off keeps the
  queues it already made. Backend queues and cancels the dates inside the section request, so every section change
  reloads the queue entries at once.

## Loading states

- `Loading` exists only before the first answer; afterwards the parts keep content while refreshing, and a failed
  refresh keeps the last content with `partialError` and a notice.
- First load and background reloads are silent (`RefreshMode.Silent`); only a pull or `Повторить` shows the
  indicator.
- On Android the tab root keeps both view models in the root's store (`SportTabRoot`), so `Запись` keeps its week and
  filters across tab switches.

## Data

- MyITMO sends some lessons with a `date_end` on the wrong date (a weekly series ending two days before it starts).
  The MyItmoApi mappers take the end from MyItmoApi's `normalizedDateEnd`: an end that is not after the start or falls
  on another Moscow date is rebuilt on the start's Moscow date from the time slot end (else the raw time of day) and
  kept when 15 minutes to 6 hours long; when it gives no sane end the raw value stays. Backend applies the same rule
  to its catalog.
- Sign-out runs the session cleaners of `SportDataRepositoryImpl` and `SportBookingRepositoryImpl`; an in-flight
  response of the previous session is dropped, so another account or the demo never sees its data.
- The attempts, debt and health group are refreshed with the rest of the tab (`SportBookingsHolder.refreshAll`). The
  last debt answer is kept in sport_debt.json in the no-backup directory (`SportDebtStore`) and removed on sign-out; the demo keeps
  its debt in memory and never reads or writes the file.
- `SportDebtTodoSource` puts `Закройте долг по физкультуре` into Сегодня's `Нужно сделать` while the kept debt is
  there ([home](home.md#сегодня)); it reads only the kept answer and sends no request. Its button opens `Моё`
  (`TabRequest.SportMine`).
- `SportBookingDelegate` performs an action, then requests a schedule-widget refresh and refreshes the screens.
  MyITMO often answers the first fetch with the old state, so a MyITMO booking or cancellation re-fetches bookings,
  own schedule and catalogue once more after `FOLLOW_UP_DELAY` (1 s) in the application scope. Failed actions enqueue
  nothing. Queue mutations never invalidate the official schedule cache.

## Offer policy

- `SportBookingConditions` is the deterministic local offer policy shared by cards and the sheet. Academic
  intersections only warn; official booking conflicts, quotas, selection, credit and health-group restrictions block;
  a full or unpublished lesson can be waited for.
- A prediction is never a booking: it does not inherit the prototype's registration, `signed` counts only for a real
  lesson, and inferred restrictions are marked as coming from the previous lesson. An explicit MyITMO denial is a
  definite restriction even without an enum mapping.
- For real lessons the free queue closes 1 hour before start (`SportLessonActions.FREE_QUEUE_CLOSES_BEFORE`);
  force-sign relaxes only that deadline. Unknown capacity and predictions never render as zero-capacity lessons.
- The sheet renders the snapshot it was opened with; its action is rechecked by the screen that opened it.
- Unpublished lessons come only from Backend's forecast (`GET /api/sport/auto-sign/forecast`,
  `SportDataRepository.observeSportForecast`), refreshed with the queues. Each names its prototype, the published lesson
  two weeks earlier, whose section, teacher, room and levels it takes. The app predicts nothing itself: without the
  services, or with a Backend that has no sport queues (404), only published lessons are shown. A failed refresh keeps
  the last forecast. The student's own auto entry stays visible also when the forecast no longer has its lesson.
- The matching rules of auto-sign are Backend's
  ([contract](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/contracts/sport-automation.md#forecast)).

## Queue timing and limits

Three limits are independent: My ITMO's own sign-up attempts in `Моё`, Backend's auto-sign quota, and the number
of times Backend will ask a phone or agent to try one queue entry.

- The quota for **new auto entries**, including section occurrences, comes from
  `GET /api/sport/auto-sign/limits` (`SportAutoSignLimits`). Backend's `sport.auto_sign_limit` defaults to 10 and
  can be set to 0..100. Each non-cancelled waiting entry and each entry whose first reserved attempt was within
  the last 30 days counts once. Cancelling before the first attempt frees a slot; cancelling after it does not
  undo that usage. Retries do not consume another slot. When a positive quota is used up, `SportAutoSignFlow`
  presents `nextAvailableAt` as an estimate. With `limit = 0` it says new auto entries are disabled and gives no
  date. Leaving an existing queue or joining a real lesson's free queue needs no auto quota.

### Retry timing

Since Backend 1.25.0 the [scheduler](https://github.com/alllexey-dev/itmo-widgets-backend/pull/94)
waits 3 seconds after each limits pass (on a My ITMO failure: 3, 6, 12, 24, 48, then 60 seconds until
success). Both queues run on each successful pass. Each can reserve up to the number of available places per
lesson; a committed attempt counts even if delivery fails. Limits-based reconciliation of unresolved forecasts
runs at most once per minute. Neither a reservation nor a push guarantees a place.

For a still-active entry, the latest report for its latest push attempt can shorten the wait only if Backend
received it within 2 minutes of reservation. All intervals start at reservation, not the device timestamp.

| Last attempt | Earliest retry while a place is available |
|---|---|
| `FULL` or `REJECTED` | Next eligible pass, if the entry was not already cancelled |
| `FAILED` with `network`, `timeout` or `myitmo_error` | 1 minute |
| Agent attempt, no report, late report, `auth`, `SKIPPED` or unrecognised result | 15 minutes |

A push retry waits at least 5 minutes if any iPhone of the account can receive alerts, even if Android replied.
An accepted `BOOKED` report for a push satisfies only its owner's matching queue entry and lesson, without waiting
for booking sync. It cannot satisfy a new entry made after cancellation.

New entries allow up to 50 attempts. Existing entries keep their stored limit (normally 10).
[Missing reports](https://github.com/alllexey-dev/itmo-widgets-backend/pull/105) do not end an entry
early. Even if the phone is offline or runs a version without reports, it remains eligible after
the normal interval, subject to the deadline and attempt limit. Polling alone costs no attempts.

## Another user's sport

`AppRoutes.UserSport` (`UserSportViewModel`): confirmed lessons plus pending queues, read-only. `Forbidden` shows the
lock with nothing to retry. It reads `observeSportCatalog()`, the raw catalogue, not the merged schedule, which also
waits for the viewer's queues and friends that only the sport tab refreshes.

## Push handling

- `SportSignPushBooker` (`commonMain`, `feature/sport/data/push/`); iOS has a Swift port (`SportPushBooker`,
  `iosApp/Extensions/NotificationService/`). Per lesson it skips malformed, unnamed, repeated or ended ones, books
  through MyItmoApi's `SportApi.signInLesson`, which classifies the answer (`SportSignResult`): booked -> report, mark
  satisfied on Backend, refresh widgets; definite rejection -> report and cancel the queue entry; no free places ->
  the queue keeps waiting; network, auth and other failures -> no booking decision, Backend may retry. The demo
  and a missing opt-in book nothing. MyITMO refuses with code 137 on HTTP 400 and lists the reasons; "no free places"
  as the only reason is the full lesson, anything else a rejection. It refuses a repeated sign-up the same way (the
  day's lesson, the same time), so before a rejection counts the booker reads the personal calendar
  (`getPersonalSportCalendar` around the lesson's date): a lesson already there was booked by another device of the
  account or by the student, and is marked satisfied on Backend without a notice; a calendar that cannot be read
  leaves the lesson undecided for Backend's next attempt. Reports go to the `sport` channel and to `SportResultLog`
  (the JSON file sport_results.json in the no-backup directory), which the bell reads.
- With Backend's `attempt` key ([`PushReceipt`](notifications.md#attempt-reports)) each lesson also leaves an attempt
  report for Backend in a `SportAttemptReportQueue`, after the lesson's own calls: `Booked`, `Rejected` and `Full` as
  they are, `RetryLater` (and an unclassified failure) as `FAILED` with the reason its cause tells, an ended or
  malformed lesson and a refused one that is booked already as `SKIPPED`. Mapping and delivery: [notifications](notifications.md#attempt-reports).
- iOS shows a booking or a refusal as an `active` alert with a sound and leaves every other attempt at the level Backend
  sent it ([iOS sport alert](notifications.md#ios-sport-alert)). The queue timing change does not enable passive
  iOS attempts; those still need a device check.
- Android adapter: `SportSignPushHandler` (free and auto instances as named `FcmPayloadHandler`s, run by
  `FcmMessageWorker`). See [notifications](notifications.md).

## iOS

`SportTabScreen`, `SportPointsScreen` and `UserSportScreen` are SwiftUI over the same view models; `Моё` and `Запись`
are pages of a paging `ScrollView` synced with the segmented choice both ways. `sportIosModule` binds `SportApi` from
the one `BackendClient` and empty debug ports; loading `sportModule` also wires pending sport rows into the schedule
and Сегодня, the bell's queue results and the sign-out cleaners.
