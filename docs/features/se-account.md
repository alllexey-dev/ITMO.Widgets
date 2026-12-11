# VT account

Product behaviour: [Как это работает: учётная запись ВТ](../how-it-works/se-account.md).

`feature/seaccount` (`:shared:feature-account`) shows the account the VT department issues to its students: one login
and password for the site `se.ifmo.ru` (labs are handed in there) and for the server `helios.cs.ifmo.ru` over SSH,
port 2222. The row `Учётная запись ВТ` of `Сервисы ИТМО`, right under the site `se.ifmo.ru`
([ITMO websites in the app](itmo-web.md#hub)), opens it as a content-height sheet, `AppRoutes.SeAccount`. The row
and the department's sites are shown only to a student of the faculty ФПИиКТ: one of the user's groups starts with
the Latin `P`, and the groups are read on the phone from the ITMO.ID id token ([VT entries](itmo-web.md#vt-entries)).
The key itself is not gated.

## Data

- The only place that shows the account is `https://se.ifmo.ru/passwd/`. It signs in through ITMO.ID (the OIDC
  client `se-ifmo`) and answers a small page with a table: the rows `Username` and `Password` hold the values in
  their second cells. `SePasswdPage` parses it and decodes HTML entities; the login is `s` and the ISU number, and a
  page with another student's login is refused. The page only shows the password, it never changes it.
- The page is read on the device by `SeWebClient` (`core/network`, [ADR 0037](../adr/0037-on-device-isu-client.md)).
  It walks the page's redirects as `IsuWebClient` walks ISU's, through the shared `ItmoIdWebWalk`: `/passwd/` sets
  the session cookie `SelfServiceSessionID` and redirects to `id.itmo.ru`, which gets the phone's ITMO.ID SSO cookies
  (`ItmoIdCookies`) and comes back with a code; the page takes the code, redirects to itself and answers. The site's
  cookie lives in memory for one read and goes only to `se.ifmo.ru`; any other host and plain HTTP are refused. No SSO
  cookies (a refresh-token sign-in) or ITMO.ID's own page is `SignInRequired`.
- What the page shows a student without an account is not known. A page without both values is `NoAccount`, and so
  is a refusal (403, 404) after the sign-in; any other status is an error.
- `SeAccountRepositoryImpl.load()` reads the page on every call and keeps the credentials nowhere: no file, no
  Keychain item, no offline copy, so sign-out has nothing to delete. The password lives only in the sheet's state and
  never reaches logs, crash reports, analytics, Backend or widgets (`SeCredentials.toString()` is redacted).
- The demo answers `DemoSeAccount` (the demo ISU and a password no service accepts) and never reaches se.ifmo.ru.
  The demo user's group is `K3221`, so the demo hub has no row and the sheet is not reachable from the demo's
  screens; `DemoSeAccount` stays for the key, which the demo does not refuse.
- The sheet does not use the app's browser; the site itself is the row above it.

## Sheet

`SeAccountViewModel.start()` reads the page afresh each time the sheet opens (on Android also each time it starts
again) and shows loading until it answers; no earlier answer stays on screen. The answer is the credentials
(`SeAccountStatus.Ready`), `Учётной записи нет`, `Сайт se.ifmo.ru не открылся` or the error with a retry; a failed
read never shows an old password.

- The login and the password are rows of the kit's `ValueRow`, as in the [Wi-Fi sheet](wifi.md#sheet): the password
  is dots until the eye button, the copy buttons copy the login or the password (marked sensitive on Android,
  local-only and expiring in two minutes on iOS).
- One line under them says where the account works; its button copies `ssh s<isu>@helios.cs.ifmo.ru -p 2222`
  (`SeCredentials.sshCommand`, which holds no password).
- `Сайт se.ifmo.ru не открылся` offers `Войти через ITMO.ID`, the sign-in the Wi-Fi sheet offers
  (`BarsLoginActivity`, iOS `BarsLoginSheet`); a completed sign-in calls `start()` again.

Android `SeAccountSheetContent` and `SeAccountRoute` (`feature/seaccount/ui`), iOS `SeAccountSheet`
(`iosApp/Sources/Features/SeAccount/`).

Not verified: the page of a student who has no account, and the sheet on a device; the sign-in and the page of a
student with an account were read for real on 2026-12-07.
