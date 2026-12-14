# Sign-in

Product behaviour: [Как это работает: вход и аккаунт](../how-it-works/account.md).

`feature/auth` signs the user in to ITMO.ID, keeps the session and signs out.
Credentials are typed only on the official ITMO pages; the app receives the
tokens ITMO.ID issues and never sees a password. See also
[Demo session](demo.md) and [First-run flow](onboarding.md).

## Screen

- Gate key `AppRoutes.Auth`, shown by `ShellGate.surface` for `SignedOut`,
  `SigningOut` and `ReauthenticationRequired`.
- `AuthRoute`/`AuthScreen` in `:shared:feature-account`; `AccountEntries.kt`
  launches `LoginActivity` for a result and plays the demo confirmation.
- `AuthUiState` follows `SessionRepository.state`; errors map in
  `toAuthText` (a malformed token response counts as `Unauthorized`).
- One main path, `Войти через ITMO.ID`; `Другие способы входа` opens a sheet with the refresh token
  card. The demo entry is five taps on the mark (ADR 0015); nothing on the screen names it.

## ITMO.ID page

`LoginActivity` hosts the shared `LoginScreen` with a WebView in a
`SwipeRefreshLayout` (Compose's pull-to-refresh cannot see a WebView scroll).

- Every fresh open clears WebView history, cache, `WebStorage` and all
  cookies, then loads `https://my.itmo.ru/`. JavaScript and DOM storage are on;
  file and content access, pop-ups, mixed content, the HTTP cache and
  third-party cookies are off.
- Navigation: any HTTPS page with a host stays inside
  (`HttpsNavigationPolicy`), so ITMO.ID can hand over to VK or another
  provider. Other links open externally only when HTTPS; a page that starts
  outside the policy is stopped and shows the error.
- Tokens: when a page starts at exactly `https://my.itmo.ru/login/callback`
  (`ItmoAuthUrlPolicy.isTokenCallback`), the asset
  `token_refresh_interceptor.js` watches `XMLHttpRequest` for the token
  endpoint and passes the response to the `ItmoAuthBridge` JS interface, which
  accepts it only while the WebView is still on the callback page.
- Recreation (a fold or unfold, a resize): `onSaveInstanceState` keeps the WebView's back-forward list
  (`WebViewRecreation` in `:app`), and the recreated activity loads the page the user was on, with the cookies of
  the sign-in in progress; what was typed into its form is lost. Only in the same process: after process death,
  or when nothing was saved, it starts a clean sign-in as on a fresh open. `BarsLoginActivity` does the same.

## Session

`SessionRepositoryImpl` implements `core/session/SessionRepository`.

- Refresh-token sign-in: the `Другие способы входа` sheet keeps the token in
  `remember` (SwiftUI `@State`) only, never in saved state, and drops it when it
  closes; `signInWithRefreshToken` refreshes it once via the stateless
  `identity.refresh`, and the current session stays until that succeeds.
- `initialize()`: an active demo restores the demo; no refresh token is
  `SignedOut`; an expired one is `ReauthenticationRequired`; otherwise
  `SignedIn` from the ID token, then the Backend sync.
- Tokens refresh on demand only: MyItmoApi's `TokenManager` refreshes an access
  token expiring within 30 s before a request, and a My ITMO 401 gets one forced
  refresh and one retry. No refresh timer; widgets and workers keep the session
  alive by their requests.
- A refresh ITMO.ID rejects ends the session while the app runs:
  `ReauthenticationRequired`, tokens, caches and settings left until the next
  sign-in. "Rejected" is a `MyItmoException.Auth` inside the refresh
  (`RefreshRejections.guard`): a non-5xx OAuth `error` JSON or a locally
  expired refresh token. Timeouts, I/O, ITMO.ID 5xx, garbled answers and My
  ITMO's own 401/403 are not rejections: the request fails retriably.
- ITMO.ID lifetimes (observed 2026-10-11): access 30 minutes, refresh 30 days,
  sliding with every refresh; a rotation does not revoke the old refresh token.
- Sign-in accepts a token response of at most 32 KiB
  (`MAX_TOKEN_RESPONSE_LENGTH`) with non-blank tokens and positive expirations.
  Then: prepare widgets, run every `SessionDataCleaner` (the ITMO.ID page's
  sign-in skips the web store's `WebStoreDataCleaner`, see below), clear the demo flag,
  store tokens, publish `SignedIn`, run signed-in effects, sync Backend
  identity, the FCM token and device registration (their failures never fail
  the sign-in). A failure before that clears tokens and data and ends
  `SignedOut`.
- `signOut()` publishes `SigningOut` first (no screen renders cleared caches),
  then ends the ITMO.ID session, unregisters the device, prepares widgets, runs
  the cleaners, clears tokens, runs signed-out effects, ends `SignedOut`
  (confirm: [profile](me.md)).
- Ending the session is MyItmoApi's `ItmoIdClient.logout` with the stored
  refresh token (OIDC logout), so the session leaves `id.itmo.ru/activity` and
  its refresh tokens and SSO cookies die; other sessions of the account live.
  Best effort: a failure or no answer within 5 seconds is logged and the
  sign-out goes on, leaving the session to expire at ITMO.ID. The demo holds no
  tokens and never calls it.

## ID token claims

The id token ITMO.ID issued stays in the token store. The app decodes its payload on the phone, unverified and for
display only, never for authorization; the token and its payload are never logged.

- `IdTokenCurrentUserProvider` (shared core) builds `CurrentUser`, the user of `SessionState.SignedIn`, when the
  session starts (`initialize()`, a sign-in):
  - `isu`;
  - `family_name`, `given_name`, `middle_name` and `name` (the name and the avatar letters,
    [Social](social.md#identity-publication));
  - `picture`;
  - `birthdate`, of which only the day and month are kept ([ADR 0041](../adr/0041-birthdays.md));
  - `groups`: an array of `{ name, course, faculty: { short_name } }`, kept as `CurrentUser.groups`
    (`StudyGroup`: the name, the course, the faculty's short name). An item without a name or that is not an object
    is skipped, a missing `course` or `faculty` leaves that part null, and an absent, empty or malformed claim is
    no groups (an employee, an old token); it never costs the user. The groups give the group line of Профиль
    ([Profile](me.md#screen)) and the VT entries of `Сервисы ИТМО` ([VT entries](itmo-web.md#vt-entries)); the
    app sends them nowhere. The access token has no such claim.
- `IdTokenClaims` (`feature/connections`) reads `sid` (`session_state` of older tokens), `isu` and `exp` to tell
  sessions and accounts apart ([Connections](connections.md)).
- Every other claim is ignored on the phone. Backend receives the whole token through the identity publication
  ([Social](social.md#identity-publication)) and reads its own set there; that is behind the opt-in and unchanged
  by what the phone reads.
- The demo session has no token: its user is `DemoPeople.ME`, whose one group is the demo person's (`K3221`).

## iOS

Same shared ViewModels and `SessionRepository` under SwiftUI
([iOS app](../ios.md#data-sharing)).

- `DefaultBackendIdentitySync` in shared core publishes the current ID token through
  `PUT /api/users/me/id-token`, after refreshing an expiring access token. Android
  retries failures with WorkManager; iOS retries on each `AppForeground` return
  while signed in. Initialization, sign-in and enabling custom services sync on
  both platforms. Demo and disabled custom services send nothing.
- `AuthScreen` (`iosApp/Sources/Features/Auth/`) with the same look; the refresh token
  is `AuthOtherWaysSheet`. `ItmoSignInScreen`: `WKWebView` on the default data store with the same
  `token_refresh_interceptor.js`, accepted only from the main frame of
  `https://my.itmo.ru` on `/login/callback`. As on Android, every load (a
  fresh page, a retry) first clears WebKit's website data
  (`AppPlatform.removeWebsiteData`) and loads the page only after that; the
  sign-in itself keeps the store.
- Tokens are one Keychain item, `myitmo_tokens` (Android: `myitmo_tokens.enc` in `noBackupFilesDir`,
  Keystore alias `itmo_widgets_myitmo_tokens_v1`); `TokenManager` refreshes them
  under a cross-process file lock. Sign-out also clears the Keychain, the App
  Group container and WebKit's website data.
- The demo entry is the same five taps ([demo](demo.md#ios)).

## Web store after sign-in

The ITMO.ID page's sign-in (`completeItmoIdLogin`) keeps the web store: the
`WebStoreDataCleaner` (`WebSessionDataCleaner` on Android,
`WebsiteDataSessionDataCleaner` on iOS) is the one cleaner it skips. The page
ran in that store after it was cleared (both platforms clear it when the page
opens), so its ITMO.ID SSO cookies belong to the account of the new tokens,
and the BARS sign-in and renewal use them
([ADR 0012](../adr/0012-bars-background-renewal.md#the-sign-in-keeps-the-itmoid-session)).
A refresh-token sign-in, the demo, sign-out and a failed sign-in clear it as
before.
