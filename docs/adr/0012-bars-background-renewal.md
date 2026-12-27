# 0012 BARS is renewed in the background by replaying ITMO.ID with cookies

**Decision (2026-09-30).** The background mark check renews the BARS token
without a WebView: it repeats the official ITMO.ID authorization request of the
`bars` client through OkHttp with the ITMO.ID cookies the app's WebView already
holds, and exchanges the returned code through the library's
`BarsCodeSupplier`. This is the only background renewal path. Screens keep
renewing in a hidden WebView (`BarsWebSilentLogin`).

**Why a renewal at all.** The BARS token lives 30 minutes, has no refresh token
and cannot be exchanged from a My ITMO token. The ITMO.ID session in the app's
WebView lives about 90 days. A check every 3 hours therefore always needs a new
BARS token, and only that session can give one without the user.

**Boundaries.** `BarsCookieSilentLogin` reads the `Cookie` header that
`CookieManager` holds for the `bars` authorization URL and sends it only there,
over HTTPS, with redirects off and without the client's own cookie jar or
cache. Only a redirect to the exact callback with the same `state` gives a code;
a page of ITMO.ID means the user is needed; any other address is rejected. The
answer's `Set-Cookie` values go back to `CookieManager` for that URL only, as
the WebView would store them. Codes, cookies and tokens never reach the log,
exceptions, `toString()`, files or Backend; a code is exchanged at once.

**Parsing in MyItmoApi.** MyItmoApi is the only client of the official ITMO.ID
and BARS endpoints, so the request and the reading of its answer are
`BarsLogin.requestCodeWithCookies(state, cookieHeader)` in the library:
`CODE`, `LOGIN_REQUIRED`, `REJECTED` or `HTTP_ERROR`, and a network failure
as an exception. The app adds no second HTTP client for
ITMO.ID.

**Ended session versus failure.** Only no cookies or `LOGIN_REQUIRED` end the
session. A rejected callback, an HTTP error or no network is a failure: the
saved BARS header stays, the run is retried later, and nothing asks the user to
sign in. An ended session posts one `Войдите в БАРС` notification; after it the
app stays silent until the next successful BARS answer, while every run still
tries the cookies once in case the ITMO.ID session came back.

**The user's period and the device.** Reading marks selects the half-year on
the BARS server, a selection shared with web BARS; the read selects the user's
previous period back afterwards. BARS data, like the token and the cookies,
stays on the device.

**Rejected alternatives.**

- `BarsAuthHelper.obtainCodeFromSession`: it returns `null` both for the
  sign-in form and for a 5xx answer, so a server failure would become a false
  `Войдите в БАРС`.
- A hidden WebView in the worker: it needs the main thread of a process that
  has no screen at that moment and is heavy there, while the cookie request
  gets the same code with one HTTP request.
- Backend: it would need the user's ITMO.ID cookies or BARS token and a copy
  of the marks on the server, which the privacy boundary rules out, and it
  would make the check depend on `Подключение к ITMO.Widgets`.

## The sign-in keeps the ITMO.ID session

**Amendment (2026-10-13).** The app's ITMO.ID sign-in keeps the web store it
ran in, so the BARS sign-in that follows needs no second password. Before,
`SessionTransitions.signIn` ran every `SessionDataCleaner`, the web store's
included, right after the sign-in page: the ITMO.ID SSO cookies it had just
set were gone, `Подключить` showed the ITMO.ID form again on both platforms,
and iOS's `ItmoIdCookieExport` copied an empty store to the Keychain.

- The sign-in page and the BARS page share one store: Android's
  `CookieManager`, iOS's `WKWebsiteDataStore.default()`. BARS signs in with the
  official OIDC request of its own `bars` client in the same ITMO.ID realm, so
  the SSO session answers it with a code at once, as in a browser.
- `WebStoreDataCleaner` marks the web store's cleaner;
  `completeItmoIdLogin` alone skips it. Its tokens came from the page that ran
  in that store after the store was cleared: both platforms clear it when the
  sign-in page opens and load the page only after that, so the SSO cookies there
  belong to the same account, also after an expired session followed by
  another account. BARS still checks the ISU (`Forbidden` for another account).
- Unchanged: a refresh-token sign-in has no page behind it and clears the
  store; the demo, sign-out and a failed sign-in clear it; the cookies never
  leave the device.

Rejected: a BARS token from the app's ITMO.ID tokens (BARS has no token
exchange and accepts only a code for its own client); the system browser
(a Custom Tab or `ASWebAuthenticationSession`) for both sign-ins (the app
reads the My ITMO tokens from its own WebView, and the background renewal needs
the cookies in the app's store).

## iOS restores the ITMO.ID session after a restart

**Amendment (2026-12-27).** Before a page that signs in with the ITMO.ID session loads in WebKit's default store
(the hidden BARS renewal, the first page of `BarsLoginSheet`, the app's browser), `ItmoIdCookieRestore` puts
`KEYCLOAK_IDENTITY` of the Keychain copy back if the store has none.

- ITMO.ID sends `KEYCLOAK_IDENTITY` with a lifetime only when `Запомнить меня` was ticked; the box is off by default,
  and VK ID and Yandex have none. Otherwise it is a session cookie, although the session itself lives on the server.
- WebKit keeps session cookies only while the app's process lives. Android's `CookieManager` writes them to disk, so
  Android was not affected.
- So after a restart the first renewal on screen, at most 30 minutes after the last BARS answer, got the sign-in form
  and reported an ended session. The copy that followed it then removed the sign-in from the Keychain as well, and
  the background check, ISU and Wi-Fi lost it too.
- Only `KEYCLOAK_IDENTITY` is restored: it alone signs in, and the long-lived cookies are still in WebKit.
- After a restore WebKit's store is the truth again: an ended session, whose cookie ITMO.ID expires, leaves the
  Keychain too, and a page that did not load leaves the copy as it was. Without a restore nothing is copied back.

Rejected: ticking `Запомнить меня` for the user (a script on the official form, and no help for VK ID and Yandex);
renewing on screen through the cookie replay only (the sign-in sheet and the app's browser would still ask to sign in).
