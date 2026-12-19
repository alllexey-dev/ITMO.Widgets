# First-run flow

Product behaviour: [Как это работает: вход и аккаунт](../how-it-works/account.md).

The flow runs inside `MainActivity` as the gate key `AppRoutes.Onboarding`, not a separate activity, after
[sign-in](auth.md). Every choice is written through its own repository the moment it is made, so leaving at any point
leaves a consistent app and nothing is replayed at the end.

## The gate

- `OnboardingRepository` (`core/onboarding`, over `UtilityStorage`) stores one flag per installation. It survives
  sign-out: a second account on the device does not repeat the flow.
- `OnboardingGateViewModel` combines the session with the flag into `Unknown`, `Required`, `Passed`
  (`OnboardingGate`). `Unknown` is the frame before DataStore answers; `ShellGate.surface` keeps
  `ShellSurface.Progress` during it instead of flashing Home.
- While `Required` the flow owns the window (`ShellSurface.Onboarding`): no bottom bar or overlays, `ShellGate.check`
  ignores every open, the update offer is not checked, and an entry intent waits in the `RouteQueue` until the tabs
  show.

## Steps

Two steps, the same on both platforms over one `OnboardingViewModel` (`:shared:feature-account`,
`feature/onboarding`). Back (the system back on Android, the back button on iOS) goes one step back. There is no
`Включить всё` and no `Пропустить`: `Далее` works without any permission, and `Не сейчас` is a valid answer on the
last step. The screen sits on a `Surface`, so text without a colour of its own is `onSurface` in both themes.

1. `Разрешения` (`OnboardingStep.PERMISSIONS`), topped by the card of who signed in, from the ID token
   (`OnboardingMe`): the full name (`family_name given_name middle_name`, else the token's `name`) and the ISU. The
   group is Backend's, off on a first run, so the card has none; without a name in the token there is no card. Then
   each permission with its own button, or a pill once granted. Notifications ask once (Android 13+
   `RequestPermission`, iOS `requestAuthorization`); after a refusal the button opens the system page. The calendar
   (where `PlatformCapabilities.calendarExport`) asks for access and then turns on the calendar sync
   (`CalendarSync.enable`, [calendar](calendar.md)).
2. `Друзья и очередь` (`CONNECTION`), the consent in short (owner, 2026-11-27), sized to fit a 360 x 640 dp phone
   and an iPhone SE without scrolling: one line on what the server gives; a group with `Сервер будет хранить` over
   the short names of `ServicesStoredData`, including the day and month of birth. A note names what friends see
   by default on new accounts (schedule, sport bookings and the day and month of birth) and where to hide it.
   With large text or a compact height the actions can scroll with the note. `Подробнее` opens the full consent sheet
   (`ServicesConsentSheet`, the one of «Сервер ITMO.Widgets», [settings](../settings.md)) to read; then, in the
   footer, the line that `Подключить` agrees to keeping this data, `Подключить` and `Не сейчас`. `Подключить` is the
   consent: one tap turns the opt-in on (`OnboardingViewModel.connect`, which records the consent on Backend as any
   enable does) and ends the flow; the sheet's own `Подключить` does the same. Already connected (a replay), the step
   says it is connected, without the consent line, and the button is `Готово`.

- The entry (`AccountEntries.kt`, `OnboardingContent` in `:app`) does what only Android can: the notification and
  calendar permissions and the details sheet kept in its saved state. Its events are one queue with one collector.
- **The stored-data list must match the Backend schema.** `ServicesStoredData` (`core/services`) mirrors the tables
  `users`, `user_groups`, `lessons`, `user_sport_lessons`, `sport_*_sign_entries`, private links, `sheet_sync` and
  `devices`. Each has a `services_stored_*` string. The first-run summary lists only data that can be stored
  on a fresh account (`services_stored_*_short`). The full list also describes sheet settings with an agent.

## Replay

`Повторить первоначальную настройку` calls `OnboardingRepository.reset()`; the gate flips to `Required`. The ViewModel
lives in the flow entry's store, so a replay starts on the first step with nothing carried over.

## iOS

- `OnboardingScreen` (SwiftUI, `iosApp/Sources/Features/Onboarding/`) runs the shared `OnboardingViewModel` with a
  fresh `SavedStateHandle` (`OnboardingIosParameters`) per launch; the shell's session gate reads the flag ([iOS
  app](../ios.md#data-sharing)).
- The same two steps; the calendar asks through `CalendarAccess`, `Подробнее` opens the SwiftUI
  `ServicesConsentSheet`.
- Notifications ask via `UNUserNotificationCenter`, re-read on foreground.
- Debug: `-itmoOnboarding` shows the flow over the demo session.
- After the flow, the first real session's tabs show the iPhone beta notice once (`BetaNoticeSheet`, [iOS
  app](../ios.md#shell-and-routes)); `О приложении` opens it again.
