# Year recap

`Год в ИТМО`: the student's year as a full-screen page of glowing lights, opened from a card on Сегодня or a row in
Профиль. Temporary: it lives in one module, `:shared:feature-recap`, and is [deleted](#after-the-season) when the season
is over.

The pictures are a WebGL2 page, not the app's code. The app opens it, hands it the year of one student and takes the
picture or the video it makes.

## When it is offered

`RecapRepository.observeOffered()` (`YearRecapRepository`) decides for the card and the row alike.

- Backend decides for a student: `visible` of `GET /api/recap/2026`, which an admin switches between nobody, admins and
  everyone. `BackendRecapSource` (`data/backend`) asks it when the card or the row is looked at and the last answer is older
  than 3 hours, only with the opt-in (`BackendGate`): without it there is neither a card nor a row. The last "yes" is kept in
  `<noBackup>/recap-shown`, so the card is there at once on the next start and a lost connection does not take it away; a
  "no", a 404 (the season is over), sign-out and turning the opt-in off do.
- A year with neither lessons, hours, closed disciplines nor sport is not offered: once every part has answered with nothing,
  the card and the row go, and `<noBackup>/recap-shown` remembers it until sign-out.
- The [demo session](demo.md) is always offered the year of an invented student (`data/demo/DemoRecap`) and asks nobody.

### Switching it

There is no button in the web admin. An admin opens the cabinet, `https://widgets.alllexey.dev/app/` (or
`dev.widgets.alllexey.dev`), and runs this in the browser's console:

```js
recap = async (mode) => {
  const r = await fetch('/api/admin/system/recap', {
    method: mode ? 'PUT' : 'GET',
    headers: { 'Content-Type': 'application/json', 'X-Web-Request': '1' },
    body: mode && JSON.stringify({ mode }),
  });
  const { data, error } = await r.json();
  console.log(data ? data.mode : error.code);
};
```

`recap('ADMINS')`, `recap('ALL')` and `recap('OFF')` change who sees it, `recap()` says who does now. `reauth_required`
means the phone has to approve this browser again. A running app asks Backend at most every 3 hours, a restarted one at
once.

## Data of the page

`RecapPageBuilder` (`data/page`) puts together one JSON object, which the app hands to the page; the page counts and
words everything itself. The year is January 1 to December 23, 2026.

| Part | Source |
|---|---|
| hours, place, nights, people on the streams, BARS total | ITMO's recap, [below](#official-numbers) |
| pairs with their subject, teacher, room and building | My ITMO's schedule of the whole year in one answer: lectures, practices and labs |
| closed disciplines and their points | the record book of the semesters of 2025/2026 and 2026/2027, 60 points and more, by the exam date |
| sport points, visits by section, contests | the sport score of the same semesters |
| friends, the student's number, sign-ups, totals of all users | Backend, `GET /api/recap/2026` |

`RecapYearReader` (`data/year`) asks My ITMO through MyItmoApi, as the other features keep only the weeks and semesters
they show. All parts are asked at once. Without the schedule there is no recap; any other part that failed leaves only its
pages out. A year without gaps stays in memory until sign-out; one with gaps for 2 minutes, so a tap opens what the card has
collected, and is asked again after that.

```
{ "student": { "start", "people", "hours": { "n", "place", "nights" }, "bars", "subjects", "teachers",
               "lessons": [[day, building, room, subject, teacher or -1, kind]], "grades": [{ "name", "points", "sem" }],
               "sport": { "points", "visits": [[name, count]], "contests" }, "friends": [{ "first", "last", "n" }],
               "widgets": { "rank", "faculty", "auto": { section: count }, "line": { section: count } } },
  "all": { "students", "sportSignUps" } }
```

A day is counted from 0 on January 1; `kind` is 0 for a lecture, 1 for a practice, 2 for a lab; `start` is the first day
of a student who came in autumn, else 0. A missing number is not written.

The city of the page is made from OpenStreetMap (ODbL). The page, its picture and its video do not caption it: the source
is named in `Лицензии` ([settings](../settings.md)).

## Official numbers

Five numbers come from ITMO's own recap (`Итоги года` of the My ITMO app), read on the phone
([ADR 0054](../adr/0054-official-recap-reader.md)): `OfficialRecapSource` in `data/official`.

| Number | Animation (`column`) | Text layer |
|---|---|---|
| hours in the buildings | `hours` | `Счётчик часов`, the last keyframe |
| place in the university by them | `hours_place` | `place` |
| nights in the buildings | `nights` | `count` |
| people on the student's streams | `student_common` | `count` |
| points in BARS | `student_bars` | `score` |

- `GET https://actual.itmo.su/v1/misc/relevant` with the My ITMO token and `x-app-version: 4.14.0` lists the pages of
  the recap; without that version the server answers with a card that asks to update ITMO's app. Each page has layers,
  and a personal one is an animation (Lottie) at `functions.yandexcloud.net`. The app asks only the five above, about
  150 KB together, and reads the text of one layer in each.
- A complete answer is kept in `<noBackup>/recap-official.json` (the numbers and the ISU number of their owner) and
  never asked again: ITMO shows its recap until January 20, 2027. An answer with a gap is kept and asked again next
  time. Sign-out removes the file, and another account does not see it.
- A number the student does not have, or one whose layer changed, is null, and its page is left out. No recap at ITMO is
  an empty answer that is not kept. The demo asks nothing.

## Card on Сегодня

The first item of the day on both platforms, above the lessons. "2026" gathers from lights once in a run of the app and
then stands still: no frame is drawn after that. With animations turned off in the system it stands still from the start.

- `RecapParticles` (`presentation`) holds the lights and where each is at a moment; Android (`ui/RecapCard.kt`) and iOS
  (`iosApp/Sources/Features/Recap/RecapCard.swift`) only draw them. The digits are 2000 points taken from the page's own
  font (`RecapDigits`).
- A tap opens the recap. The close button hides the card for good on this device (`recap_2026_card_hidden` in
  `app_preferences`, `RecapPreferences`); the row in Профиль stays. The choice is not of an account: sign-out keeps it.
- While the card is on screen the year is collected (`RecapRepository.prepare()`), and a second after the animation the
  page's files are fetched: a web view that is not shown opens the page at `#ahead`, which only downloads and starts no
  WebGL, and is destroyed when the page says so or after a minute.
- Сегодня knows nothing of the recap: `TodayRoute` takes a `banner` and the shell passes the card (`recapBanner` in
  `app/shell/entries/RecapEntries.kt`); on iOS `TodayScreen` holds the card's model.

## Row in Профиль

`RecapProfileEntrySource` gives `Год в ИТМО` through `core/profile/ProfileEntrySource` ([Profile](me.md)) while the recap
is offered, with nothing at the end.

## Screen

`RecapRoutes.Recap` over `RecapViewModel`. Android: an entry on the whole window. iOS: `RouteTarget.cover`, a full-screen
cover over the shell, so the system's back swipe does not take the page's swipes. The screen is the page's night colour
(`#070818`) from the first frame, and the page fades in when its first picture is drawn.

| `RecapPhase` | When | Shows |
|---|---|---|
| `OPENING` | the first 0.7 s of a load | nothing, so a quick load does not blink |
| `LOADING` | then | the loading indicator |
| `SLOW` | 15 s later | `Загрузка идёт дольше обычного`, `Повторить`; the page goes on loading under it |
| `SHOWN` | the page said `drawn` | the page |
| `OFFLINE` | no connection | `Нет связи. Проверьте интернет.`, `Повторить` |
| `FAILED` | the server, the year or the page failed | `Не удалось загрузить`, `Повторить` |
| `OUTDATED` | the web view cannot draw the page or talk to it | `Обновите приложение «Android System WebView»`, `Повторить` |

- `Повторить` makes a new web view. When the system kills the page's process the screen makes one itself, on the page
  where the student was, up to three times; then it is `FAILED`.
- The close button stands in the gap the page leaves for it between the line of its pages and the title. System back
  closes the screen too. The screen stays on while it is open, and phones keep it upright.
- In the background the page is paused. Leaving the screen destroys the web view.

## Web view

Android `ui/RecapBrowser.kt`, iOS `RecapBrowser.swift`; not the browser of the [ITMO websites](itmo-web.md).

- Its storage is its own: the profile `itmo-recap` on Android, a `WKWebsiteDataStore(forIdentifier:)` on iOS. Cookies
  are off, so it neither sees the sessions of the other web views nor keeps any.
- An Android web view without profiles (Huawei stays at Chromium 114) shows the page in the common storage. The page
  keeps nothing there. The cookies stay on, since the sign-in pages live on them.
- How old an engine may be the page decides itself: without WebGL2 or `DecompressionStream("deflate-raw")` (Chromium
  103) it says `old`. It says `broken` after that, so only the first `failed` of a load counts.
- It opens nothing except the page's own origin, and the bridge answers only to the main frame of that origin
  (`WebViewCompat.addWebMessageListener` with the origin; on iOS `WKScriptMessage.frameInfo`).
- The year goes to the page through the bridge, never in the address, a log or a file.
- The address is `RecapAddress`: `https://widgets.alllexey.dev/recap/2026/`, in a debug build
  `http://localhost:8847/app/index.html`. Cleartext is allowed only in debug builds and only for `localhost`
  (`app/src/debug/res/xml/debug_network_security.xml`); iOS allows `localhost` by itself.

## Bridge

JSON texts with a `type` (`RecapMessages`; the page's side is its `app.js`). The page talks through the object
`itmoRecap` (`window.itmoRecap` on Android, the message handler of that name on iOS). The app answers through the same
object on Android and `window.itmoRecapHear(text)` on iOS. Without the object the page is in a browser and works by
itself.

| From the page | Meaning | The app answers |
|---|---|---|
| `ready` | the scripts run, the year can come | `start {year, top, bottom, language}` |
| `drawn` | the first picture is on the screen | |
| `ahead` | opened at `#ahead`: the files are in the cache | |
| `failed {reason}` | `offline`, `broken` or `old` (no WebGL2) | |
| `file {name, mime, size}` | a picture or a video is about to come | `next` or `refused` |
| `piece {data}` | the next 768 KB of it in base64 | `next` or `refused` |
| `share` | that was all of it | the share sheet, then `shared {done}`, or `refused` |

- `year` is `RecapPage.data`, the [data of the page](#data-of-the-page).
- `top` and `bottom` are the heights of the system bars in CSS pixels. The page draws under them and keeps its words clear.
- `language` is `ru` or `en`, the language of the app; pre-reform Russian is `ru`. The page is Russian without it. Names
  of subjects, teachers and sports stay as ITMO has them.
- `next` comes when the piece is on the disk, so a video never waits in memory twice.

## Files

`RecapFileCache` keeps one file in `cache/recap`, up to 400 MB, and shares it as it is (Android through the app's
`FileProvider`). iOS deletes it when the share sheet closes. Android does not tell when the other app has read it, so it
goes 10 minutes later, when the recap is opened again, before the next file or on sign-out.

`NSPhotoLibraryAddUsageDescription` is there for `Сохранить изображение` and `Сохранить видео` in the iOS share sheet,
which end the app without it.

## Working on it

The page is served on the developer's computer; an emulator reaches it after `adb reverse tcp:8847 tcp:8847`, a simulator
as it is. Without the server a debug build shows `OFFLINE`, unless the web view still has the page's files.

- A debug build outside the demo talks to the dev Backend, so the recap has to be switched on there.
- The published page lives in `web/recap` of
  [itmo-widgets-web](https://github.com/alllexey-dev/itmo-widgets-web/blob/main/docs/site.md). Its files are cached for good
  under a folder named by their hash, so the web view keeps them between the fetch ahead and the visit; fonts are its own, and it asks
  nothing outside its origin. A change of the page goes out with the site, without a release of the app.
- `profiles.js` holds the sample students of the prototype and must not be published (the build of the site fails with it);
  the app never asks for it.
- The recap is the one thing of the demo that needs the network: a release build loads the page from the site. The
  invented year stays on the device.
- The card is on Сегодня in store screenshots taken during the season.

Tests: `shared/feature-recap/src/commonTest` for the data (`YearRecapRepositoryTest`, `RecapPageBuilderTest`, `PageDataTest`,
`BackendRecapSourceTest`, `OfficialRecapFormatTest`, `OfficialRecapSourceTest`, `RecapYearTest`, `RecapYearReaderTest`,
`DemoRecapTest`), over invented answers in ITMO's shape; `src/androidHostTest` for the screens (`RecapViewModelTest`,
`RecapCardViewModelTest`, `RecapParticlesTest`, `RecapUiTest`, `RecapModuleTest`, `RecapScreenshotTest`); iOS
`RecapSnapshotTests`, `RecapBrowserTests` and the cover in `RouterTests`.

## After the season

Delete:

- the area `recap` of `shared/backend-client` and its claims, once Backend has no route for it; `LICENSE_OSM` of the
  licences page with its string;
- `shared/feature-recap` and its lines in `settings.gradle.kts`, `app/build.gradle.kts`, `shared/ios/build.gradle.kts`,
  `KoinModules.kt` and `IosKoinModules.kt`;
- Android: `app/shell/entries/RecapEntries.kt`, `recapEntries()` in `ShellEntries.kt`, the banner in `HomeEntries.kt`,
  `RecapRoutes` in `MainActivity.kt`, the `recap` path in `res/xml/file_paths.xml`,
  `networkSecurityConfig` in the debug manifest with `debug_network_security.xml`;
- the recap in the app's tests: `HomeEntriesTest`, `RegistryCompletenessTest`, `PreferenceKeyParityTest`,
  `StringOwnershipTest`;
- iOS: `Sources/Features/Recap`, `Routes+Recap.swift`, `RECAP` in `IosRoutes.kt`, the banner in `TodayScreen.swift`,
  `RecapSnapshotTests` with its pictures, `RecapBrowserTests`, the recap in `RouterTests`;
- iOS strings: `strings_ios_recap.xml` in three languages, `NSPhotoLibraryAddUsageDescription` in
  `iosApp/Resources/Info/ITMOWidgets-Info.plist` and `apple-tables.properties`, `strings_recap.xcstrings`; then
  `./gradlew :app:exportAppleStrings`;
- `banner` of `TodayRoute` and `TodayScreen`, and `RouteTarget.cover` with `AppRouter.cover` and its cases in `RouterTests`
  and `AccountTests`, unless something else uses them by then;
- this page, its lines in [docs/README.md](../README.md), [architecture](../architecture.md), [Сегодня](home.md),
  [Профиль](me.md) and [demo](demo.md).

Add `recap_2026_card_hidden` to `RetiredPreferenceKeys`. The bindings of `DebugBuild` in both Koin graphs may stay. The
page at `/recap/2026/` has to answer until the app versions that open it are gone.
