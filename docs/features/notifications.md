# Notifications

Product behaviour: [Как это работает: уведомления](../how-it-works/notifications.md).

`core/notification` owns the FCM receiver, token sync, the payload dispatcher
and the notification contract. Feature handlers are `FcmPayloadHandler`
bindings (`di/ComponentBindingsModule.kt`). Local checks post through the same
contract ([schedule changes](#schedule-changes), [marks](#marks)).

## Wire contract

A data message: `data` holds the `{type, payload}` envelope from Core
(`FcmJsonWrapper`), `recipient_isu` names the target account. Types: `SPORT_FREE_SIGN_LESSONS_PAYLOAD` and `SPORT_AUTO_SIGN_LESSONS_PAYLOAD`
(`SportSignPushHandler`, `QueueKind.FREE`/`AUTO`), `FRIENDSHIP_EVENT_PAYLOAD`
(`FriendshipPushHandler`; an acceptance by a woman reads «приняла вашу заявку», by the actor's `gender`), `DEVICE_CONNECTED_PAYLOAD` (`DeviceConnectedPushHandler`: `Подключено новое
устройство`, the client's name or the site, opens `Устройства`) and `SPORT_AGENT_BOOKED_PAYLOAD`
(`SportAgentBookedPushHandler`: `Вы записаны на спорт` with `записал «<agent>»`, nothing booked) and
`MODERATION_NOTICE_PAYLOAD` (`ModerationNoticePushHandler`, [moderation](#moderation)). iOS shows
Backend's alert for a new connection (`notification_device_connected_title`, `_agent`, `_web`) and rewrites the
agent's booking with `notification_sport_agent_booked`. Unknown types and malformed payloads are logged by
type only and ignored; payloads above 4 KB (`FcmPayloadDispatcher.MAX_PAYLOAD_BYTES`) are dropped.

## Flow

1. `MyFirebaseMessagingService.onMessageReceived` enqueues `FcmMessageWorker`
   (`FcmWork.receive`): a serialized unique chain (`fcm-messages`, append) with
   a network constraint, so Firebase's short callback cannot interrupt a
   booking and two pushes never book the same lesson concurrently. The input
   carries the payload, `recipient_isu` and the device time the message was
   handed over (`received_at_ms`, `FcmWork.receivedAt`).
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
   `recipient_isu` equal to the current user's ISU. Token rotation inside the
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
| `moderation` | `Модерация ссылок и отзывов` | FCM |

- All seven are at default importance, created on start (`AppNotificationChannels`). Android owns the permission,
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

Local: `PaymentsCheck` (`shared/core`, `core/payments/check`) runs the parts of the dormitory and the tuition
(`PaymentsCheckPart`) and decides; rules in [dormitory](dormitory.md#background-check) and
[tuition](finances.md#background-check). Channel and tag `dormitory_payments`.

- `Место предоставлено`: once per time the app first saw the stage (a stage that leaves and comes back is told
  again); text `Выберите дату заселения в my.itmo - время на выбор ограничено`.
- A Платёж: `Платёж через 3 дня` (once, within three days of the due date; a Платёж first seen two days ahead gets
  `через 2 дня`) and `Сегодня последний день платежа` (once, on the due day). The text is `Договор найма · Ноябрь
  2026 · 1 000 ₽`, what is left to pay; the lock screen shows the title only (`publicTitle`). Both reminders of one
  Платёж share one id, so the due day's replaces the earlier one. Nothing for a Долг: an overdue Платёж has no
  reminder, `Нужно сделать` keeps it.
- Each notice is handled at most once: the keys go to payments_notices.json in the no-backup directory (ids and
  dates, never a number or an amount, beside the time of each part's last request), cleared on sign-out. The switch
  `Общежитие и оплата` gates the posting only; a notice found with it off is handled without a post, so turning the
  switch back on brings no backlog (no old `Место предоставлено`, no reminder of an earlier day).
- Nothing is shown 00:00-06:00 Moscow time; the first run after 06:00 posts what waited.
- Taps: `ACTION_OPEN_DORMITORY` and `ACTION_OPEN_TUITION` open `Общежитие` or `Оплата обучения` over Сегодня.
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
- `IosScheduleChangeNotifier`, `IosMarksNotifier` and `IosPaymentsNotifier` match Android. Checks run
  only on background refresh or app open, so they may be hours late; a find in
  00:00-06:00 is scheduled for 06:00 with a calendar trigger.
- Taps: `NotificationTapRoutes.userInfoOf` stores Android's action and extras;
  `NotificationTaps` reads a push's `data` envelope first, else the action via
  `EntryRouteParser`.
- Backend pushes arrive as `mutable-content` alerts; the notification service
  runs a Swift port of the [sport handler](#sport-handler) before showing. Another
  account, the demo and a missing opt-in drop the push. Dropped pushes are not
  hidden until the filtering entitlement exists; until then the types switched
  off in the app (`disabledPushes` of session-v1.json, written by
  `SessionSnapshotSync`) are ignored and their switches hidden
  ([settings](../settings.md#notifications)).
