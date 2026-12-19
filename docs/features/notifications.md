# Notifications

Product behaviour: [Как это работает: уведомления](../how-it-works/notifications.md).

`core/notification` owns the FCM receiver, token sync, the payload dispatcher
and the notification contract. Feature handlers are `FcmPayloadHandler`
bindings (`di/ComponentBindingsModule.kt`). Local checks post through the same
contract ([schedule changes](#schedule-changes), [marks](#marks)).

## Requested checks

[ADR 0049](../adr/0049-agent-hints.md) describes the optional agent hint.
`CHECK_REQUEST_PAYLOAD` is a silent wake-up, not a notification. Its `kinds`
select local checks: `schedule`, `marks` (My ITMO only), `bars`, `sheets` and
`qr`. `CheckPush` accepts one to five entries, runs each once and rejects the
whole batch on an unknown kind. It never trusts a mark, pass or change
from the agent. Both phones check the current non-demo session, recipient,
credentials and services opt-in before doing work. Ordinary periodic runs
remain the fallback if the hint is missed, expires or fails.

- Android: `RequestedChecks.enqueue` stores the recipient, receipt time, expiry and
  selected sources only. `requested-checks` is separate from `fcm-messages`,
  expedited from API 31 with normal work out of quota. The same processing
  tag cancels both queues on sign-out. The queue and the checks share the
  remaining [FCM TTL](https://firebase.google.com/docs/reference/android/com/google/firebase/messaging/RemoteMessage),
  capped at five minutes from sending. Missing or future send times are invalid.
  A cold worker reads the current identity without registering a device.
  It accepts the first matching sign-in during startup, not a session
  replacement, even for the same account.
- iOS: `IosBackgroundRefresh.runCheckPush` uses the same `runRequested` runner.
  APNs enforces the five-minute expiration. When a send timestamp is present
  the app also checks it; an invalid timestamp drops the batch. The remaining
  lifetime bounds the 25-second refresh budget, including time spent waiting
  for another refresh. The requested run changes neither
  due dates nor retry counters. Both paths wait for the saved session
  inside that deadline. Skip personal steps on sign-out or a session
  change without advancing their due dates. The notifier rechecks the
  session before posting, including after resolving localized text.
- A schedule hint also refreshes placed widgets and asks for a calendar
  sync when enabled. Mark sources share one digest. A QR hint bypasses
  the one-hour freshness rule without a notification.
- After posting or scheduling a digest, finish marking its records as
  notified even if the run is cancelled. Only this local write survives
  cancellation, not a subsequent sign-in reminder.

## Wire contract

A data message: `data` holds the `{type, payload}` envelope from Core
(`FcmJsonWrapper`), `recipient_isu` names the target account, and a sport queue push carries `attempt`, the key of
Backend's reserved attempt (`sport-free:42:3`), which the [attempt report](#attempt-reports) sends back; a push from
an older Backend has none and is booked as before. Types: `SPORT_FREE_SIGN_LESSONS_PAYLOAD` and `SPORT_AUTO_SIGN_LESSONS_PAYLOAD`
(`SportSignPushHandler`, `QueueKind.FREE`/`AUTO`), `FRIENDSHIP_EVENT_PAYLOAD`
(`FriendshipPushHandler`; an acceptance by a woman reads «приняла вашу заявку», by the actor's `gender`), `DEVICE_CONNECTED_PAYLOAD` (`DeviceConnectedPushHandler`: `Подключено новое
устройство`, the client's name or the site, opens `Устройства`) and `SPORT_AGENT_BOOKED_PAYLOAD`
(`SportAgentBookedPushHandler`: `Вы записаны на спорт` with `записал «<agent>»`, nothing booked),
`SPORT_AGENT_REJECTED_PAYLOAD` (a final refusal for one lesson, no retry or attempt report), and
`MODERATION_NOTICE_PAYLOAD` (`ModerationNoticePushHandler`, [moderation](#moderation)). iOS shows
Backend's alert for a new connection (`notification_device_connected_title`, `_agent`, `_web`) and rewrites the
agent's booking with `notification_sport_agent_booked`. Unknown types and malformed payloads are logged by
type only and ignored; payloads above 4 KB (`FcmPayloadDispatcher.MAX_PAYLOAD_BYTES`) are dropped.

## Flow

1. Except for [requested checks](#requested-checks), `MyFirebaseMessagingService.onMessageReceived` enqueues `FcmMessageWorker`
   (`FcmWork.receive`): a serialized unique chain (`fcm-messages`, append) with
   a network constraint, so Firebase's short callback cannot interrupt a
   booking and two pushes never book the same lesson concurrently. The input
   carries the payload, `recipient_isu`, the device time the message was
   handed over (`received_at_ms`, `FcmWork.receivedAt`), a sport push's
   `attempt` key and the FCM priorities it arrived and was sent with
   (`RemoteMessage.priority`, `originalPriority`); the worker adds the time it
   started and hands all of them to the handler as a `PushReceipt`.
   - From API 31 every push's work is expedited; out of quota it falls back to
     ordinary work. An expedited job starts at once and keeps running in Doze
     and in any standby bucket. Ordinary work runs in Doze only while the
     temporary allowlist of a high-priority push lasts (seconds): JobScheduler
     stopped it there after 10 s on an API 35 emulator, and it then waited for
     the end of Doze, which matches the night pushes that never booked.
   - Below API 31 the work stays ordinary: WorkManager would run expedited work
     there as a foreground service, which the app does not declare
     (`scripts/check-play-policy.sh`).
2. `FcmDeliveryGuard`: services enabled, a signed-in session, and
   `recipient_isu` equal to the current user's ISU. A push it drops is not
   reported: the device has no right or no credentials to tell Backend. Token rotation inside the
   same account never drops a queued message (Backend decision
   [0007](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/decisions/0007-push-guard.md)).
   Sign-out cancels queued work and clears shown notifications.
3. `FcmPayloadDispatcher` parses the envelope and calls the handler with the
   notifier. Each handler names its channel; while the user's switch of that
   channel is off (`PushCategoryPreferences`) the handler still runs (a sport
   push still books, a friendship push still refreshes) but gets a notifier
   that shows nothing. Backend has no per-type preference: the gate is on the
   device.
4. Handlers post `AppNotification` (channel, stable id, `UiText` title and
   text, destination, `silent`, `publicTitle`); `AndroidAppNotifier` renders
   it with the channel as tag and an immutable PendingIntent into
   `MainActivity`. Every notification is `VISIBILITY_PRIVATE`; `publicTitle`
   adds a public version with that title only. Taps go through
   `EntryRouteParser` and the `RouteQueue` ([navigation](../architecture.md#navigation)).

## Attempt reports

Each sport queue push with an `attempt` key leaves one report per pushed lesson (Backend's
[sport automation contract](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/contracts/sport-automation.md#attempt-reports);
`POST /api/sport/attempts/report`,
`SportAttemptReportRequest`). The report does not make a My ITMO booking. It is diagnostic only until the
[server update](sport.md#after-the-server-update); after that, Backend also uses it to time retries and a
`BOOKED` report can close the reporting owner's matching queue entry.

- Fields: `attempt` as received, `lessonId`, `outcome`, `reason`, `receivedAt` (Firebase handed the message over, or
  the iOS extension's `didReceive`), `startedAt` (the push's work began), `finishedAt` (MyITMO's answer or the decision
  to skip was known), all by the device clock; `priority` and `originalPriority` on Android only
  (`HIGH`, `NORMAL`, `UNKNOWN` for any other value), so a downgraded high-priority push shows.
- `SportSignPushBooker` produces them ([sport](sport.md#push-handling)); the iOS extension has the Swift twin.

| Outcome | Reason | When |
|---|---|---|
| `BOOKED` | - | MyITMO booked (`SportSignResult.Booked`) |
| `REJECTED` | - | MyITMO refused by a rule (`Rejected`) and the personal calendar does not have the lesson |
| `FULL` | - | no free place as the only reason (`Full`) |
| `FAILED` | `timeout` | no answer: a request or read timeout (Ktor's `HttpRequestTimeoutException`, `SocketTimeoutException`; iOS `URLError.timedOut`) |
| `FAILED` | `network` | no answer: any other I/O failure, a connect timeout included |
| `FAILED` | `auth` | MyITMO or ITMO.ID refused the session (`MyItmoException.Auth`, envelope code 401; iOS: HTTP 401) |
| `FAILED` | `myitmo_error` | any other answer that decides nothing: a status that is neither 2xx nor MyITMO's refusal (code 137 on HTTP 400), a body without `result`, an unreadable one, an unexpected client failure |
| `SKIPPED` | `lesson_ended` | the lesson ended before the work ran |
| `SKIPPED` | `malformed` | the lesson entry does not decode or has no section name, but has a positive `id` |
| `SKIPPED` | `already_booked` | MyITMO refused and the personal calendar has the lesson: another device of the account or the student booked it first |

A refusal whose calendar check fails is `FAILED` with the reason of that failure. The reason codes are an open set.

Never sent, by design: `signed_out`, `other_account` and `opt_out` (services off), since those pushes are dropped
before the booking with no right or no credentials to report (`FcmDeliveryGuard`, `PushHandler`); the demo; an entry
without a usable id, a repeated lesson, and a lesson whose booking stopped because the opt-in was turned off midway.
The `sport` notification switch does not stop the booking, so it is no `opt_out` either. On iOS a lesson for which no
ITMO.ID token could be had (a failed refresh) is not reported, since Backend needs the same bearer.

- Android: the booker hands each report to `SportAttemptReportQueue`, bound to `WorkManagerSportAttemptReportQueue`,
  after the lesson's own Backend calls. Each report is its own ordinary (never expedited) `SportAttemptReportWorker`
  with a network constraint, tag `sport-attempt-reports`, unique per attempt and lesson (`KEEP`), outside the
  `fcm-messages` chain, so a waiting report never delays the next push. `SportAttemptReportSender` (the repository:
  `DemoMode`, then `BackendGate`) sends it; no connection, a 5xx, 429 or 401 is retried with exponential backoff from
  one minute, any other refusal (400, 403, 404) drops it. A report is dropped once its `finishedAt` is two days old,
  after 20 runs, or when 50 already wait; sign-out cancels the waiting ones.
- iOS: the extension sends the report with the same bearer, `X-App-Version` and `X-Client` as the settle call,
  concurrently with it after a booking or a refusal, alone otherwise, best effort inside the extension's time. A failed
  request or the time limit drops it; nothing is kept for the app ([iOS](../ios.md#notifications)).

## Token sync

`DefaultFcmTokenSync` stores the SDK token in `UtilityStorage` and registers
the device with Backend when services are on, the user is signed in and the
registered token, owner or build (`X-App-Version`, `ClientVersion`) differs, so
an update registers once and an unchanged start sends nothing. It runs from
`FcmTokenWorker` on start and on `onNewToken`, and directly on sign-in and on
enabling services. Disabling services unregisters first; sign-out unregisters
before clearing credentials.

## Channels

| Channel | Name | Source |
|---|---|---|
| `sport` | `Спорт: автозапись` | FCM |
| `friends` | `Друзья` | FCM |
| `connections` | `Подключения устройств` | FCM |
| `schedule_changes` | `Изменения расписания` | the local schedule check |
| `marks` | `Оценки` | the local mark check |
| `dormitory_payments` | `Общежитие и оплата` | the local dormitory and payments check |
| `requests` | `Заявки и справки` | the requests' part of the same check |
| `moderation` | `Модерация ссылок и отзывов` | FCM |

- All eight are at default importance, created on start (`AppNotificationChannels`). Android owns the permission,
  sound and per-channel visibility. The switches of «Уведомления» ([settings](../settings.md#notifications)) switch
  the checks themselves and, for the pushes, whether the device shows them; they never change a channel.
- A denied notification permission suppresses only the visual alert, not sport automation already enabled or the
  background checks. Disabling user services suppresses FCM actions and unregisters this device.
- Friend notifications use the actor's ISU as id (a repeated request replaces the old one) and are grouped under a
  summary.

## Sport handler

Booking logic: [sport](sport.md#push-handling). A notification failure never
turns a successful booking into a cancellation. The friendship handler
refreshes `SocialRepository` if loaded; its tap carries
`ACTION_OPEN_USER_PROFILE` and the ISU.

## Schedule changes

Local, not a push: `ScheduleChangesCheck` (`feature/schedule`) decides after
every background run, `AndroidScheduleChangeNotifier` shows it (rules in
[schedule changes](schedule-changes.md#notification)).

- One summary, tag `schedule_changes`, id 1; today or tomorrow makes a sound,
  later changes are silent. Nothing is shown 00:00-06:00 Moscow time.
- Tap: `ACTION_OPEN_SCHEDULE_CHANGES` -> Сегодня with the bell's sheet
  (`AppRoutes.Bell`, [the bell](home.md#the-bell)); the pending route survives
  recreation.
- `ScheduleChangesRepository.markAllRead()` cancels it; opening the bell calls it. Without the
  permission nothing is shown, but changes still count as delivered.

## Marks

Local: `MarksCheck` (`feature/recordbook`) decides, `AndroidMarksNotifier`
shows (rules in [mark tracking](marks-tracking.md#notification)). Channel and
tag `marks`.

- Digest, id 1: one subject's value in the title (`Матанализ: 9 из 10`), else the subject names; a
  `publicTitle` so the lock screen shows neither;
  includes sheet total changes ([sheet
  scores](sheet-scores.md#background-check-of-sheets)).
- BARS sign-in prompt, id 2, shown once until the next successful BARS answer;
  a successful answer or switching BARS off cancels it.
- Nothing is shown 00:00-06:00 Moscow time.
- Tap on a one-subject digest: `ACTION_OPEN_RECORDBOOK_SUBJECT` with
  `RecordbookSubjectArgs.toBundle()`; `EntryRouteParser` validates them
  (`validOrNull`: positive ids, `YYYY/YYYY` study year, a journal given entirely
  or not at all), invalid ones open the tab alone. Other digests send
  `ACTION_OPEN_RECORDBOOK`, the prompt `ACTION_OPEN_BARS_LOGIN`.
- `markRead` leaving no unread subject and `markAllRead()` cancel the digest.
  Without the permission subjects count as delivered, the prompt as shown.

## Dormitory and payments

Local: `PaymentsCheck` (`shared/core`, `core/payments/check`) runs the parts of the dormitory, the tuition and the
scholarship (`PaymentsCheckPart`) and decides; rules in [dormitory](dormitory.md#background-check),
[tuition](finances.md#background-check) and [scholarship](finances.md#scholarship-bell-and-notification). Channel and
tag `dormitory_payments`.

- `Место предоставлено`: once per time the app first saw the stage (a stage that leaves and comes back is told
  again); text `Выберите дату заселения в My ITMO: время на выбор ограничено`.
- A Платёж: `Платёж через 3 дня` (once, within three days of the due date; a Платёж first seen two days ahead gets
  `через 2 дня`) and `Сегодня последний день платежа` (once, on the due day). The text is `Договор найма · Ноябрь
  2026 · 1 000 ₽`, what is left to pay; the lock screen shows the title only (`publicTitle`). Both reminders of one
  Платёж share one id, so the due day's replaces the earlier one. Nothing for a Долг: an overdue Платёж has no
  reminder, `Нужно сделать` keeps it.
- A new Выплата of the scholarship: `Стипендия зачислена`, text `25 ноября · 3 200 ₽`; the lock screen shows the title
  only (`publicTitle`), so the amount never does. One notification per payment date; the first answer after sign-in or
  an update is a baseline and posts nothing.
- Each notice is handled at most once: the keys go to payments_notices.json in the no-backup directory (ids and
  dates, never a number or an amount, beside the time of each part's last request), cleared on sign-out. The switch
  `Общежитие и оплата` gates the posting only; a notice found with it off is handled without a post, so turning the
  switch back on brings no backlog (no old `Место предоставлено`, no reminder of an earlier day).
- Nothing is shown 00:00-06:00 Moscow time; the first run after 06:00 posts what waited.
- Taps: `ACTION_OPEN_DORMITORY`, `ACTION_OPEN_TUITION` and `ACTION_OPEN_SCHOLARSHIP` open `Общежитие`, `Оплата
  обучения` or `Стипендия` over Сегодня.
- Without the permission the notices count as posted.

## Requests

Local: the requests' part (`RequestsCheckPart`, `feature-requests`) of the same `PaymentsCheck`; rules in
[requests](requests.md#bell-and-notification). Channel and tag `requests`, with its own switch `Заявки и справки`
(`PaymentsNotice.channel` picks the switch), so `Общежитие и оплата` off does not silence it, nor the other way round.

- A status change of an own request: title the request's name, text `Новый статус: <my.itmo's label>`; the lock
  screen shows `Статус заявки изменился` only (`publicTitle`). One id per request, so a newer status replaces the
  older notification.
- Handled once per bell event, in the same payments_notices.json; with the switch off it is handled unposted, so no
  backlog follows. The quiet hours are those of the check.
- Tap: `ACTION_OPEN_REQUEST` with `EXTRA_REQUEST` (iOS: `request` in `userInfo`) opens the request's sheet over
  Сегодня; without a usable id `Заявки и справки` over Профиль.
- Without the permission the notices count as posted.

## Moderation

Backend tells the author of a subject link or a teacher review the outcome of a moderation decision on it
(Backend `docs/contracts/notifications.md#moderation-notices`): approval of a pending submission, rejection with the
moderator's note, hiding and restoring. A moderator's decision arrives 11 minutes after it was taken (its undo window
and a minute); an undone one never arrives.

- The bell: `ModerationBellSource` (`feature-account`, `feature/me/moderation`) over `ModerationNoticesRepository`, which
  keeps Backend's `GET /api/users/me/moderation-notices` (the last 30 days) in memory, cleared with the session. The
  demo and a missing opt-in ask nothing. A row is `LINK_MODERATION` or `REVIEW_MODERATION`, red for a rejection or a
  hiding, and opens the subject's links (`AppRoutes.SubjectLinks`) or the teacher's profile.
- Texts (`ModerationNotice.title` and `text`, `notification_moderation_*` of `strings_platform.xml`): the title names
  the kind and the outcome (`Ссылка отклонена`, `Отзыв снова виден`); the text is `«<title or host>» · <subject>` or the
  teacher (the review's subject when the name is unknown), with `. Причина: <note>` for a rejection. Backend's iOS alert
  uses the same keys and arguments, so they are frozen.
- Android: `ModerationNoticePushHandler` adds the notice to the repository (the bell shows it at once) and, with the
  switch `Модерация` on, posts it on the `moderation` channel; the lock screen shows the title only. A tap sends
  `ACTION_OPEN_SUBJECT_LINKS` with the `SubjectLinksArgs` keys (a period that is not `YYYY-S` opens the recordbook
  alone) or `ACTION_OPEN_USER_PROFILE`. An unknown outcome is skipped.
- iOS: the notification service shows Backend's alert as is; `moderation` is its type's channel for `disabledPushes`.
  A tap routes by the payload (`NotificationTapRoutes`).

## iOS

See [iOS app](../ios.md#notifications) and
[background refresh](../ios.md#background-refresh).

- `IosAppNotifier` (`shared/core`, iosMain): identifier `<channel>-<id>`,
  thread = channel id, no sound when `silent`; `publicTitle` is unused. Sign-out
  removes shown and scheduled notifications.
- `IosScheduleChangeNotifier`, `IosMarksNotifier` and `IosPaymentsNotifier` match Android. Regular checks run
  on background refresh or app open, so they may be hours late; a find in
  00:00-06:00 is scheduled for 06:00 with a calendar trigger.
- Taps: `NotificationTapRoutes.userInfoOf` stores Android's action and extras;
  `NotificationTaps` reads a push's `data` envelope first, else the action via
  `EntryRouteParser`.
- Except for [requested checks](#requested-checks), Backend pushes arrive as `mutable-content` alerts; the notification service
  runs a Swift port of the [sport handler](#sport-handler) before showing. Another
  account, the demo and a missing opt-in drop the push. Dropped pushes are not
  hidden until the filtering entitlement exists; until then the types switched
  off in the app (`disabledPushes` of session-v1.json, written by
  `SessionSnapshotSync`) are ignored and their switches hidden
  ([settings](../settings.md#notifications)).

### iOS sport alert

Backend sets the sport queue alert's `interruption-level`, `sound` and `apns-collapse-id`; the notification service
only raises ([iOS app](../ios.md#notifications)).

| Outcome of the attempt | Delivered |
|---|---|
| booked (`BOOKED`) | `Вы записаны на спорт`, `active`, default sound |
| MyITMO's refusal (`REJECTED`, the calendar does not have the lesson) | `Не удалось записать на спорт`, `active`, default sound |
| no decision (`FAILED`: `network`, `timeout`, `auth`, `myitmo_error`; no ITMO.ID token) | Backend's alert at Backend's level; a passive one without a sound |
| full (`FULL`), booked already, ended or malformed (`SKIPPED`) | dropped: Backend's alert as sent until the filtering entitlement |
| the extension's time ran out | the booking or refusal if MyITMO answered, else Backend's alert at its level |

Backend still sends `time-sensitive` attempts. Changing the retry intervals does not switch them to `passive`.
That switch requires checking on an iPhone that the extension can raise a passive push to an audible outcome.
The outcome is `active`, not Time Sensitive: a banner with a sound that respects a Focus and Scheduled Summary.
