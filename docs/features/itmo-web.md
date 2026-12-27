# ITMO websites in the app

Product behaviour: [Как это работает: вход и аккаунт](../how-it-works/account.md#сайты-итмо-в-приложении).

`feature/web` opens the university's websites in the app's browser, signed in with the phone's ITMO.ID session, for
everything the app does not show natively. Each site keeps its own browser session: the app injects no token and no
cookie, adds no JavaScript bridge and logs no console output or page address. Its only additions to a page are its
own bundled [page scripts](#page-scripts) ([ADR 0044](../adr/0044-browser-page-scripts.md)). App sign-in is a separate WebView
([Sign-in](auth.md)); the isolated browser of a client's sign-in (`ClientSignInPage`,
[connected clients](connections.md)) is not part of this.

## Sites

`ItmoSite` (`:shared:feature-account`, `feature/web/domain/ItmoSites.kt`) is the list: id, icon, start page, hosts.
It is code, not a setting and not Backend data. `ItmoSites.cards` are the two cards of the hub,
`ItmoSites.more(vtStudent)` the rows under `Ещё`.

| Site | Icon (`AppIcon`) | Start page | Hosts | Sign-in |
|---|---|---|---|---|
| My ITMO | `BRAND_MY_ITMO` | `https://my.itmo.ru/` | `my.itmo.ru` | ITMO.ID, client `student-personal-cabinet` |
| ИСУ | `BRAND_ITMO` | `https://isu.ifmo.ru/` | `isu.ifmo.ru`, `isu.itmo.ru` | ITMO.ID, client `isu` |
| БАРС | `SIGNAL_CELLULAR_ALT` | `https://bars.itmo.ru/` | `bars.itmo.ru` | ITMO.ID, client `bars` |
| Helpdesk | `SUPPORT` | `https://helpdesk.itmo.ru/servicedesk/customer/portals` | `helpdesk.itmo.ru` | ITMO.ID, client `db-jira` |
| Физика | `BRAND_PHYSICS` | `https://study.physics.itmo.ru/` | `study.physics.itmo.ru` | the ITMO.ID button of Moodle, client `physics-study` |
| se.ifmo.ru | `BRAND_VT` | `https://se.ifmo.ru/` | `se.ifmo.ru` | the site's own login; `/passwd` through ITMO.ID, client `se-ifmo` |
| LMS кафедры ВТ | `BRAND_VT_LMS` | `https://spa.tuxedo.se.ifmo.ru/` (the student cabinet) | `spa.`, `lms.`, `sso.` and `api.tuxedo.se.ifmo.ru` | the site's own Keycloak behind ITMO.ID; the sign-in returns to `spa.` |

Each site has a mark of its own: the `BRAND_*` ones are custom one-colour glyphs (the registry,
`docs/design/icons.tsv`; symbol images on iOS), БАРС and Helpdesk are Material Symbols (on iOS БАРС is a symbol
image of the same glyph, `custom.signal_cellular_alt`: SF's `chart.bar.fill` is far heavier than the other marks;
Helpdesk is SF's `lifepreserver`). The hub, the ISU screen and the two buttons of Профиль's `Сервисы ИТМО` row
([Profile](me.md#screen)) draw the same ones.

A new site needs an `ItmoSite` entry with every host its main frame passes through, a place in `ItmoSites` and a
line here. Each site has a title (`itmo_site_<id>`). The two cards show only the mark and title; only rows under
`Ещё` need `itmo_site_<id>_subtitle`. `ItmoWebPolicyTest` checks that every site's start page is internal and pins
the host list.

### VT entries

The last two sites belong to the VT department. The hub lists them, and the row `Учётная запись ВТ`, only for a
student of the department's faculty, ФПИиКТ:

- The rule is `ItmoSites.isVtStudent(groupNames)`: one of the user's groups has a name that starts with the Latin
  letter `P` (`P3219`), in either case, surrounding spaces ignored. The first letter of an ITMO group number is the
  faculty. The faculty's name (`facultyShortName`) is not read.
- The groups are `ownGroups` (`core/session`), the same ones the header of Профиль shows: the `groups` claim of the
  ITMO.ID id token the phone holds (`CurrentUser.groups`, read by `IdTokenCurrentUserProvider`,
  [Sign-in](auth.md#id-token-claims)), so the entries need no ITMO.Widgets server. `ItmoServicesViewModel`
  follows `SessionRepository.state` and sets `ItmoServicesUiState.vtStudent`; `ItmoServicesUiState.more` is
  `ItmoSites.more(vtStudent)`: БАРС, Helpdesk, Физика, then for a VT student se.ifmo.ru and LMS кафедры ВТ.
- Only when the token names no group (an employee, a token without the claim) do the groups of the own profile
  Backend returned decide (`SocialRepository.observeCurrentUser()`, the social cache). The hub does not ask
  Backend itself: Профиль, which it is pushed from, loads the profile. With neither source there are no VT entries.
- The groups stay on the phone: the rule sends them nowhere and nothing logs them.
- Only the hub's entries are gated. The hosts of both sites stay in `ItmoWebPolicy.hosts` for everyone, and the
  key `AppRoutes.SeAccount` opens for anyone who reaches it.

## Session

The browser lives in the web store of the ITMO.ID sign-in (Android `CookieManager`, iOS
`WKWebsiteDataStore.default()`), which the app's sign-in leaves in place
([ADR 0012](../adr/0012-bars-background-renewal.md)). The SSO cookie of `id.itmo.ru` is already there, so a site that
signs in through ITMO.ID opens signed in after its own redirect. A sign-in by refresh token leaves no cookie, and the
cookie expires on its own.

`ItmoServicesViewModel` reads the cookies of `https://id.itmo.ru/auth/realms/itmo/` through `ItmoIdCookies` and sets
`signInNeeded` when there is no `KEYCLOAK_IDENTITY` (a failed read counts as none). It reads again each time the hub
shows and after a sign-in. The demo is never asked. iOS reads the Keychain copy of the cookies that the sign-in
leaves ([Wi-Fi](wifi.md)), and the browser puts the sign-in of that copy back into WebKit before its first page, since
WebKit may have forgotten it with the last launch
([ADR 0012](../adr/0012-bars-background-renewal.md#ios-restores-the-itmoid-session-after-a-restart)).

## Hub

- Key `AppRoutes.ItmoServices`, the `Сервисы ИТМО` row of Профиль ([Profile](me.md)); the row's two buttons open
  My ITMO and the ISU screen past the hub, and `Мои контакты` opens the native screen ([My contacts](my-contacts.md)), whose `Открыть в ИСУ` opens ISU's
  profile page in the browser. Android
  `ItmoServicesScreen` (`:shared:feature-account`), iOS `ItmoServicesScreen` (`iosApp/Sources/Features/ItmoWeb/`).
- Two equal cards, `My ITMO` and `ИСУ`, then the group `Ещё` with `ItmoServicesUiState.more`: БАРС, Helpdesk and
  Физика for everyone, then se.ifmo.ru and LMS кафедры ВТ for a VT student ([VT entries](#vt-entries)). The `ИСУ`
  card opens the ISU screen (`AppRoutes.Isu`: messages, Wi-Fi and the site, [Profile](me.md#isu)); every other
  entry opens its start page in the browser (`ItmoSite.route`). On Android the rows of `Ещё` have bare icons, as on
  the ISU screen and Профиль.
- Right under `se.ifmo.ru`, so only for a VT student, the group has one row that is not a site: `Учётная запись ВТ`
  opens the sheet `AppRoutes.SeAccount` with the login and the password that site's `/passwd` page shows
  ([VT account](se-account.md)). The sheet reads the page itself, without the browser.
- With `signInNeeded` a notice `Сайты попросят войти` stands above the cards. `Войти через ITMO.ID` opens the
  existing ITMO.ID sign-in (the BARS sign-in page, which refuses another account); a completed sign-in reads the
  session again.
- The demo opens the hub and the ISU screen; a site is refused by `ShellGate` with the usual message. The demo
  user's group is `K3221`, so the demo hub has no VT entries.

## Browser

- Key `AppRoutes.ItmoWeb(url)`; `AppRoutes.ItmoWeb.myItmo(path)` is a section of my.itmo.ru (the dormitory at
  `/services/dormitories`). `ItmoWebPolicy.startUrl(url)` keeps the first page on the list: an address that is not
  internal becomes the home page of my.itmo.ru. The demo session refuses the key before it opens (`ShellGate`). No
  ViewModel: the WebView is the state.
- The bar: close, the page's title over its host, reload, and a menu with `Вперёд`, `Открыть в браузере` (the page
  on screen), `Скопировать ссылку` and `Поделиться`, and on a page of a listed site the check item `Версия для ПК`.
  Before the page has a title the bar shows the site's name (`ItmoSites.of(host)`).
- `Версия для ПК` is remembered per site (`ItmoSite.id`; Android `DeviceHintPreferences.observeDesktopSites`, iOS
  `ItmoWebDesktopSites` in `UserDefaults`), kept on sign-out. It sends a computer's user agent (Android: the
  WebView's Chrome version on Linux, `desktopUserAgent`; iOS: `preferredContentMode = .desktop`) and lays the page
  out 1280 px wide through the `desktop-viewport` page script, since sites ask for the phone's width even then.
- A page that paints no background of its own is white, as in a browser, not the app's surface colour.
- Android: `ItmoBrowser` (`:app`) derives `ItmoWebState` (`Loading`, `Shown`, `Failed`) from WebView callbacks. The
  browser slot is never removed from composition, so the WebView survives every state; in `Failed` the host hides it
  from touches and TalkBack. Retry and refresh load the last trusted page.
- Back goes through the web history; the entry takes Back only while `ItmoBrowser.canGoBack`, so without history
  the system gesture previews closing.
- Recreation (a fold or unfold, a resize, a rotation) restores from `rememberSaveable`: web history
  (`itmo_web_browser`), last trusted URL (`itmo_web_url`) and the error flag (`itmo_web_error`). The page on screen
  loads again: its scroll position and anything typed into its forms are lost. Accepted, not fixed.
- Buttons of the app that lead to an ITMO page with no payment open the browser: `Открыть ИСУ` of the Wi-Fi sheet
  ([Wi-Fi](wifi.md)), the dormitory's `Выбрать дату заселения` and `Загрузить`, and `My ITMO` and `ИСУ` of the
  person card, which open that person's page there ([person profile](social.md#person-profile)). `Оплатить` of the
  dormitory and of tuition stays in the system browser: the bank's pages are not on the list.

## Page scripts

`ItmoWebScripts` (`:shared:feature-account`) holds the only scripts the browser adds to pages
([ADR 0044](../adr/0044-browser-page-scripts.md)). They are part of the app, run before a page's own scripts on the
hosts they name only (Android: `addDocumentStartJavaScript` with those origins; iOS: a `WKUserScript` that checks
`location.host` first), call no app code and send nothing anywhere. A script that finds nothing does nothing.

- `auto-sign-in-bars`: presses «Войти через ITMO ID» on bars.itmo.ru.
- `auto-sign-in-physics`: on a Moodle page of a guest (`notloggedin`), presses the ITMO.ID button (the OAuth 2 link)
  or, on the front page, «Вход», which leads to it.
- Each presses at most once per page path and tab (`sessionStorage`), so a failing sign-in never loops. A sign-out
  is followed by one automatic sign-in on that page; after that the page stays signed out in that tab.
- `desktop-viewport`: while `Версия для ПК` is on for the site.

My ITMO, ISU and Helpdesk sign in by redirect on their own; the LMS signs in when its cabinet opens.

## Navigation policy

`ItmoWebPolicy` (`:shared:feature-account`) decides every request:

- `INTERNAL`: HTTPS on a host of `ItmoWebPolicy.hosts` exactly (every `ItmoSite` host and `id.itmo.ru`), port 443 or
  none, no user info. Only these load inside.
- `EXTERNAL`: another HTTPS URL with a host and no user info, for a user-gesture main-frame navigation. Opens in an
  external app.
- `BLOCKED`: everything else, including redirects and frames that try to leave. A blocked main frame shows the error
  state.

A page that starts outside `INTERNAL` is stopped; a main-frame network, HTTP or TLS error shows the error state (an
HTTP failure before `onPageStarted` is not hidden by a late start). A new window opens in the same view.

WebView settings: JavaScript and DOM storage on; file and content access, mixed content, automatic and multiple
windows off; cookies on, third-party cookies off; console messages swallowed. Pages get no camera, microphone or
location.

## Files

- A download from an internal address is saved to the app's cache and opened by the system viewer, as an ISU
  message attachment is. Only the last file is kept; sign-out deletes it.
- Android: the WebView's download listener hands a `WebDownload` to `WebFileDownloader` (`:app`), which repeats the
  request with the store's cookies for each hop, follows at most five redirects, each of them internal, stops at
  100 MiB and writes `cacheDir/web-files/`. The file opens through the `FileProvider` path `web`. `blob:` downloads
  are not supported: they would need a script bridge.
- iOS: `WKDownload` into the `web-files` folder of the temporary directory (`ItmoWebFiles`), shown in Quick Look.
  A response is a file when WebKit cannot show its type or the server sends `Content-Disposition: attachment`.
- A file field of a form opens the system picker (Android `onShowFileChooser`, iOS WebKit's own).

## Session data

`WebSessionDataCleaner` (`SessionDataCleaner`): sign-out and account change delete all `WebStorage` data, the HTTP
cache and all cookies, flush the cookie store and clear `WebFileDownloader`. No site's session outlives the app
session, and the app's refresh token never reaches a website.

## iOS

SwiftUI `ItmoWebScreen` and `ItmoServicesScreen` (`iosApp/Sources/Features/ItmoWeb/`); `ShellGate` refuses the
browser in the demo.

- `ItmoWebBrowser` runs one `WKWebView` on `WKWebsiteDataStore.default()`, the store the ITMO.ID sign-in uses;
  sign-out clears it and `ItmoWebFiles` (`AppPlatform.clearWebsiteData`). No token injection, script bridge or
  console logging; automatic windows off, `target="_blank"` loads in the same view.
- Every navigation goes through `ItmoWebPolicy` (`ItmoWebDecision`); `EXTERNAL` means
  `WKNavigationType.linkActivated`. A main frame with HTTP 400 or above, a load failure or a start outside the
  official origins shows the error.
- The system back button replaces Android's close; the menu also has `Назад`. The edge swipe inside the page goes
  back in its history.
- `alert`, `confirm` and `prompt` of a page are native alerts titled with the asking host (ISU's APEX pages ask
  before they send or delete); a panel that cannot be shown answers the page with a refusal.
- The page is not restored after the app is recreated: the route opens its start page again.

## Limits

- The sites were checked without a session (their redirects to ITMO.ID); what a signed-in page of each site loads is
  not verified one by one.
- A frame from a host outside the list stays blocked, so an embedded player of another site does not load inside.
- The id token is read when the session starts (app start, sign-in): a group ITMO.ID adds later decides after the
  next start of the app.
- The group letter covers the whole faculty ФПИиКТ, not only the VT department's programmes.
- ISU's sign-in drops the address it was asked for: the first open of a page inside ISU (`/person/<isu>` from the
  person card) in a fresh session can land on ISU's start page. The next open goes to the page.
