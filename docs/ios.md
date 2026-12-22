# iOS app

The iOS client lives in `iosApp/` and links one Kotlin umbrella framework, `Shared`, built from `shared/ios/`
([ADR 0023](adr/0023-ios-client.md)). It has three bundles: the app, a WidgetKit extension and a notification
service extension. The app is a SwiftUI shell with five tabs (recordbook, schedule, today, sport, profile); every screen
is SwiftUI over a shared ViewModel and no route hosts Compose ([ADR 0031](adr/0031-swiftui-ios-screens.md),
[ADR 0035](adr/0035-ios-without-compose.md)). A new screen: [Adding a SwiftUI screen](recipes/ios-host.md).

## Prerequisites

| Tool | Pin | Where it is pinned |
|---|---|---|
| Xcode | 27.0 (27A266a) at `/Applications/Xcode.app` | `scripts/ios/env.sh` |
| Simulator | iPhone 17, iOS 27.0 runtime | `scripts/ios/env.sh` |
| XcodeGen | 2.46.0 (`brew install xcodegen`) | `scripts/ios/env.sh` |
| JDK | 21 for Gradle | `scripts/ios/env.sh` |
| Deployment target | iOS 26.1 | `iosApp/Config/Base.xcconfig` |

`scripts/ios/env.sh` warns when the local Xcode or XcodeGen differs from the pin; CI selects exactly the pinned Xcode.
A CI image with another Xcode presets the `ITMO_*` variables instead of editing the file.

## Layout

| Path | Contents |
|---|---|
| `iosApp/project.yml` | XcodeGen spec: targets, the Kotlin Run Script, the `ITMOWidgets` scheme; the `.xcodeproj` is generated and ignored |
| `iosApp/Config/` | `Base.xcconfig` (identifiers, versions, signing defaults) and one xcconfig per target |
| `iosApp/Resources/` | `Info/` plists and per-target entitlements, unsigned and `.signed` |
| `iosApp/Sources/` | the app target: `App/` (entry, shell, router, Debug fixtures), `Bridge/` (Swift glue to Kotlin), `DesignSystem/`, `Features/<Feature>/`, `Intents/`, `Background/`, `Push/`, `Support/` |
| `iosApp/Extensions/Widgets/` | the widget extension (WidgetKit, Controls), no Kotlin |
| `iosApp/Extensions/NotificationService/` | the notification service extension, no Kotlin |
| `iosApp/Shared/` | sources of all three targets: generated string tables and `AppSymbol.swift`, brand symbol images, `WidgetSnapshots/` (App Group readers), `Intents/` |
| `iosApp/Strings/` | `strings_ios*.xml`: Russian iOS-only copy, with English in `values-en/` |
| `iosApp/Tests/` | `UnitTests/` and `SnapshotTests/` (hosted in the app), `UITests/` (XCUITest) |
| `shared/ios/` | the static framework `Shared` with SKIE: the Koin start, `IosPlatform`, the ViewModel store, the widget gallery's samples |
| `scripts/ios/` | `env.sh`, `test.sh`, `check-*.sh`, `gen-tokens.py`, `screenshots.sh`, `archive.sh` |

Targets use directory globs: a new Swift file needs no `project.yml` edit. The app target also compiles the extension
sources (without their entry points), so hosted tests reach them.

## Targets and processes

Each bundle runs in its own process; they share only the App Group container and the Keychain group.

| Target | Kotlin | Does |
|---|---|---|
| `ITMOWidgets` (app) | `Shared` | every screen and network request, DataStore, the Keychain session, the App Group writers, background refresh, local notifications, push registration |
| `ITMOWidgetsWidgets` | none | next-lesson, day, cards, sport and QR widgets and the QR Control; reads App Group files, never calls the network |
| `ITMOWidgetsNotificationService` | none | the sport booking of a push and its text; Swift micro-client for MyITMO and Backend |

- Only the app has DataStore and a Koin graph. An extension that needs a fact reads a versioned JSON file the app
  wrote; session-v1.json carries the session state, the demo flag and the `X-Client` install id, never a token.
- The widget extension has about 30 MB, which the Kotlin runtime alone would use up, so it links no Kotlin. The
  notification service stays Swift-only for the same reason.
- Extensions compute no academic time: the app writes timelines with their instants and WidgetKit picks the entry.

## Shell and routes

The root is the SwiftUI shell in `iosApp/Sources/App/Shell/`.

- Session gate. `ShellSession` maps the shared `SessionRepository.state` and the first-run flag onto the loading gate,
  the sign-in screen (`AuthScreen`), the first-run flow (`OnboardingScreen`) or the tabs. The demo session shows the
  tabs with `ItmoDemoBanner` below each tab's stack.
- Beta notice. On the tabs of a real session (never the demo or a fixture) `ShellView` shows `BetaNoticeSheet`
  (`Features/Onboarding/`) until it is closed once, a `UserDefaults` flag (`BetaNotice.shownKey`) that outlives
  sign-out: no notifications yet, sport auto-booking only through
  [itmo-widgets-agent](https://github.com/alllexey-dev/itmo-widgets-agent), widgets asking to sign in after some
  sideloading tools (AltStore keeps them working, SideStore and Sideloadly do not), questions in the Telegram channel. `О приложении`
  opens it again from an iOS-only row above the shared section. Only sideloaded and debug builds have the notice and
  the row (`BetaNotice.applies` by the build's distribution): TestFlight and the App Store have push.
- Tabs. `ShellTabs` is the glass `TabView` of iOS 26 in the bar order of the shared `AppTab` (recordbook, schedule,
  today, sport, profile), with its names and icons; a tab shows only while `PlatformCapabilities` offers its
  feature. `ShellTab`'s raw values are the frozen route ids, so today is `home` and profile is `me`. Tabs switch by
  the tab bar only, no swipe ([Tab switching](design.md#tab-switching-and-back)); a pushed screen keeps the bar,
  except a `RouteTarget.fullScreen` route (the campus map): while it is on top, `ShellView` hides the tab
  bar and the shell leaves out the pass accessory and the demo banner (`AppRouter.isFullScreen`).
- Pass accessory. While today is selected, `tabViewBottomAccessory` shows `QR-пропуск` (`ShellPassAccessory`), which
  opens the pass sheet (`AppRoutes.QrPass`, `QrPassSheet`), the same sheet widgets, the Control and shortcuts open;
  full brightness while it is on screen.
- Root header. Every tab root takes `.itmoRootHeader(title:subtitle:titleMenu:titleMenuLabel:actions:)`; with
  `titleMenu` the title is a button with a chevron (the schedule's month sheet). The system's `.inlineLarge` title
  collapses to `.inline` on scroll, so the root hides the navigation bar and draws the header in a `safeAreaBar` that
  the content scrolls under; the navigation title stays for a pushed screen's back button. Today's root
  (`TodayScreen`, `Features/Home/`) shows the academic date and the bell (`ItmoBellButton`, today only), which opens
  `BellSheet` ([the bell](features/home.md#the-bell)).
- Stacks and sheets. Each tab has one `NavigationStack` whose path `AppRouter` holds. One router sheet shows at a
  time; `replaceSheet(with:)` swaps it.
- Router (`Sources/App/Router/`) on the shared route model of `:shared:core`. Every URL, App Intent and notification
  becomes an `EntryRoute` (`RouteURL` over `EntryRouteParser`) and waits in the shared `RouteQueue` until the tabs are
  on screen; a tap opens an `AppRoute` key with `AppRouter.open(_:)`. Results return through `open(_:onResult:)` and
  `deliver(_:from:)`.
- Route map. `Routes.target(for:)` switches over `RouteFeature` and delegates to the feature's `Routes+<Feature>.swift`,
  which returns `.swiftUI` (pushed under the native bar), `.sheet`, `.swiftUISheet`, a tab,
  the gate or `.notOnIOS`. `RouterTests` fails for a key no feature claims.
- Debug launch arguments replace Android's debug tools: `-itmoDemo`, `-itmoSignedOut`, `-itmoShellSession <state>`,
  `-itmoOnboarding`, `-itmoRunRefresh`, `-itmoNotificationFixture <kind>`, `-itmoBarsLogin`,
  `-itmoAcademicDate <yyyy-mm-dd>` (the academic date at the real wall time, Android's test academic date),
  `-itmoSlowRefresh` (a pull's spinner stays 5 s).

| Route id | URL | Opens |
|---|---|---|
| `home` (today), `schedule`, `recordbook`, `sport`, `me` (profile) | `itmowidgets://route/<root>` | that root |
| `qr_pass` | `itmowidgets://route/qr_pass` | the pass sheet over today |
| `today` | `itmowidgets://route/today` | the schedule root on today |
| `lesson` | `itmowidgets://route/lesson?args=<base64url LessonDetailsArgs JSON>` | the lesson sheet over the schedule (without readable `args`, the schedule) |
| `room` | `itmowidgets://route/room?args=<base64url LessonDetailsArgs JSON>` | a room booking's room on the campus map over the schedule (without readable `args`, the schedule) |
| `sport` with `lesson` | `itmowidgets://route/sport?lesson=<id>[&predicted=1]` | Sport on that lesson (`TabRequest.SportLesson`) |
| any other id | `itmowidgets://route/<id>` | the damaged-link sheet over today |

The scheme is the build setting `APP_URL_SCHEME`. Placed widgets and Controls keep their URLs, so the scheme, the route
ids and the query names `args`, `lesson`, `predicted` are frozen (`StableIdentifiersTests`). Widgets build them in
`WidgetRoute` (`Extensions/Widgets/Common/`); `RouteURL` reads them through `IosRoutes.lessonRoute` and `sportRoute`.
Shared `https` links (`/u/<isu>`, `/sport/<id>`, `/sport/p/<id>`, `/pair`) arrive in the same `.onOpenURL` as Universal
Links in signed builds and go through `IosRoutes.linkRoute` ([app links](features/app-links.md#ios)).

## Swift bridge and screens

Swift reaches Kotlin through `Shared` and SKIE (`shared/ios/build.gradle.kts`): a sealed type switches through
`onEnum(of:)`, a suspend function is `async throws`, a `Flow` is an `AsyncSequence`, a `StateFlow` has `value`.

- Exports. `:shared:core`, `:shared:feature-account`, `:shared:feature-settings`, `:shared:feature-recordbook`,
  `:shared:feature-qr` and `:shared:feature-home` are exported, so their types keep their names in Swift. A feature whose ViewModel SwiftUI owns exports its module.
- Koin. `App.init` selects the shared text language from the app bundle, then calls `startKoinIos(platform: AppPlatform())`: one graph
  over `IosKoinModules.all(platform)`, `allowOverride(false)`. iOS bindings live in
  `shared/feature-<x>/src/iosMain/.../di/<Area>IosModule.kt`. Swift reads the graph with
  `IosKoin.shared.get(protocol:)` or `get(type:)`.
- `IosPlatform` is the one Kotlin interface Swift implements (`Sources/Bridge/AppPlatform.swift`): WidgetKit reloads,
  the top view controller, WebKit clearing and cookies, the hidden BARS web view, pairing's CryptoKit HPKE and
  LocalAuthentication (`PairingHost`), the kinds of the placed widgets (`PlacedWidgetKinds`, for the QR step), and
  `resolveText`, the catalog text from the string tables.
- SwiftUI screens. `ObservableViewModel<Model, State>` (`Sources/Bridge/ObservableViewModel.swift`) is `@Observable`,
  owns a `ScreenViewModelStore`, resolves the ViewModel from Koin on first use, follows `uiState` with
  `.observing(model)` and delivers events with `.onEvents(of:_:perform:)`. Its `deinit` clears the store, which
  cancels `viewModelScope`. Arguments are Koin parameters; there is no `SavedStateHandle` on this path.
- Pull to refresh. Every `.refreshable` awaits `model.pullRefresh({ $0.refresh(mode: .pull) }, while:)` with the
  ViewModel's `refreshing` flag, so the system spinner stays until the refresh ends (at least 0.5 s, at most 60 s). The
  wait runs in its own task: SwiftUI cancels the refresh action once the state it shows changes. The root header sets
  the inline title mode on its hidden bar, since with the default large title SwiftUI moves the scroll view's refresh
  control into the hidden bar and nothing is drawn (`RefreshUITests`). SwiftUI gives a refresh control to every
  scroll view under `.refreshable` that is not inside another one, horizontal ones too, and a horizontal pager with
  it bounces vertically and drags on both axes; so a screen with a pager takes the action in its content's actions
  and applies `.refreshable` below the pager (the schedule's feed, each page of `Спорт`), and `PagerAxesTests`
  checks that no pager holds one.
- `UiText` resolves in Swift with `text.resolved` (`Sources/Support/UiText+Resolve.swift`), icons with
  `AppIcon.symbol` and `AppSymbol.image`. Kotlin cannot resolve it: Kotlin/Native turns the table's `NSString` into a
  Kotlin `String` and drops the `.stringsdict` plural rules ([ADR 0035](adr/0035-ios-without-compose.md)).

## Settings and diagnostics

Settings are SwiftUI: `Routes+Settings.swift` maps each `AppRoutes.Settings(page)` key to `SettingsScreen`, which owns
the page's shared `SettingsViewModel` and renders it with `SettingsForm` under `itmoDetailHeader`: each section is a
`SettingSectionView` (`ItmoSectionHeader`, `ItmoListGroup` of `ItmoRow` / `ItmoSwitchRow` with the row's icon in a
neutral tile, `ItmoSegmentedChoice` for a lone short choice, `ItmoGroupNote`), as on the profile and the notifications
page; the widgets gallery draws its rows with the same view. Page providers hide what `PlatformCapabilities` does not offer. `SettingsIosCopy` replaces texts that name
Android with `strings_ios*.xml` rows; the background work row is Background App Refresh. The screen reports the
notification permission and Background App Refresh to the ViewModel on appear and on every return to the app. The
calendar switch asks EventKit for access in Swift (`Features/Calendar/`). `DiagnosticsScreen` lists `AppDiagnostics`
records and shares the journal.

The `SERVICES` key (and the old `PRIVACY`) opens `ConnectionDataScreen` (`Features/Connection/`, with
`ServicesConsentSheet`, shared with the first-run flow), `NOTIFICATIONS` opens `NotificationSettingsScreen`, which
without the filtering entitlement lists no push switch ([Degradations](#degradations)), and `APPEARANCE` opens
`AppearanceScreen` over `AppearanceViewModel`. The first two report the system state as `SettingsScreen` does. The
app's own screens keep the system's colours (`PlatformCapabilities.appColors` is off), so `AppearanceScreen` draws its
sample as a widget, the one thing the colours reach, from `AppearanceColors` (the widgets' scheme, without Compose),
and offers no black background ([settings](settings.md#ios-1)). Its `Тема` reaches the app through `ShellView`, which
follows `AppearancePreferences.observeTheme()` and sets `preferredColorScheme` on the root, so sheets and alerts take
it too. The widget previews in settings inherit that appearance.

The gallery's pass sheet lists the custom spoiler image rows (`settings_qr_custom_image_title`,
`settings_qr_reset_image_title`). `SettingsScreen` owns the shared `CustomSpoilerViewModel` on the widgets page, as
Android's gallery entry does. The image row opens the system `PhotosPicker` (no photo library permission), presented
from the sheet by `CustomSpoilerPicker` (`Features/Settings/Spoiler/`): the picked file is decoded through ImageIO at
a reduced size with its EXIF orientation (`SpoilerDownsampling`: the shorter side about 1260 pixels, at most 4096
across, so a 48 MP photo is never decoded whole; JPEG, HEIC, PNG, GIF, TIFF, WebP, AVIF and RAW), and nothing of it is
copied. `SpoilerCropScreen` is a full-screen square crop with the saved image's rounded corners: drag and pinch (or
VoiceOver's zoom action), the photo always covering the square, at most 5x; cancel, rotate by 90 degrees, done.
Cancelling the picker or the crop keeps the old image; a photo ImageIO cannot read says
`settings_qr_custom_image_failed`. `SpoilerImageRenderer` draws the crop into a 420 x 420 8-bit sRGB PNG with 6 %
corners, Android's `CustomSpoilerManager` output, written to a temporary file that `IosCustomSpoilerRepository` checks
(a 420 x 420 PNG of at most 2 MB), moves into the App Group and deletes in every case. The picked photo is never
logged or uploaded.

## Connected clients

The profile's `Устройства` row (`AppRoutes.Devices`) pushes `DevicesScreen` (`Features/Connections/`) over the shared
`DevicesViewModel`; a client pushes `ConnectedClientScreen` (`AppRoutes.Connection`) over `ConnectedClientViewModel`
(Koin parameters `ConnectionsIosParameters.connection(id)`), and `AppRoutes.Pairing` is the route sheet
`PairingSheet` over `PairingViewModel` ([connected clients](features/connections.md)). With `itmo:sso` granted,
`ClientSignInPage` reads `KEYCLOAK_IDENTITY` from its `nonPersistent()` store (`ItmoIdentityCookie`) when it catches
the callback, before calling `onSignInCallback`.

- The scanner is VisionKit's `DataScannerViewController` (`PairingScanner`), behind the camera permission; without it
  the sheet takes a pasted link.
- The screen lock (`DeviceUnlock`) and HPKE are the app's `PairingHost` (`Pairing.swift`: LocalAuthentication,
  CryptoKit), bound in Koin by `connectionsIosModule`.
- A client's ITMO.ID sign-in (`ClientSignInPage`) is a full-screen `WKWebView` on `WKWebsiteDataStore.nonPersistent()`
  with the ViewModel's User-Agent; every main-frame navigation goes to `onSignInNavigation` first, and only https
  loads. The app's own sign-in page (`ItmoSignInBrowser`) sets its User-Agent with `appSignInUserAgent` from the
  `devices_browser_like` switch.

## Strings and icons

Swift reads the generated catalogs from the Android-syntax source and translation files
([ADR 0042](adr/0042-app-localization.md)).

- `./gradlew :app:exportAppleStrings` writes `iosApp/Shared/Strings/*.xcstrings`, one table per catalog file;
  `strings_platform.xml` and `iosApp/Strings/strings_ios*.xml` go to `Localizable` (APNs resolves `loc-key` only
  there); `InfoPlist` and `AppShortcuts` rows come from `build-logic/strings/apple-tables.properties`. Commit the
  result; never edit a table by hand.
- Every app and extension bundle contains `ru` and `en` with Russian as the development language.
  The system selects the bundle localization and Swift formats values in that language.
- Kotlin reads the same tables: the graph's `UiTextResolver` (notifications, the widget files, shares, the widget
  gallery's samples) calls `IosPlatform.resolveText`, which is `text.resolved`. No CMP resource is packed into the app
  ([ADR 0035](adr/0035-ios-without-compose.md)); Kotlin/Native tests use `KeyTextResolver`, which gives keys.
- Swift uses generated symbols: `Text(.StringsCommon.scheduleLessonCount(5))`; App Intents take a key literal.
- Icons: `iosApp/Shared/Symbols/AppSymbol.swift` is generated from `docs/design/icons.tsv` and names an SF Symbol per
  row; `custom.*` names are symbol images in `Brands.xcassets`. A symbol image made from a 24 dp Android drawable
  maps that box to 120 units of the 100 pt template (5 units per dp, the box centred on the cap height's middle,
  the margins at its sides): the 20 dp live area is then as large as SF's circle (99.5 units), so the mark is as
  large beside SF Symbols as its drawable is beside Material Symbols. The GitHub mark, which fills the whole box,
  keeps 84 units.
- `scripts/ios/check-sources.sh` fails on Cyrillic in Swift, on App Group or team ID literals, and on stale tables.

## Design system

SwiftUI screens and the system surfaces (widgets, the Control, quick actions) follow Apple's HIG for iOS 26: native
controls and Liquid Glass tinted with the shared tokens, Dynamic Type text styles, no fixed sizes. The kit is
`iosApp/Sources/DesignSystem/`, the twin of Android's M3 Expressive kit ([design.md](design.md#the-m3-expressive-kit)),
which iOS never draws; M3 Expressive stays Android's only.

- `scripts/ios/gen-tokens.py` turns `shared/designsystem/tokens/itmo-tokens.json` into `Tokens.generated.swift`
  (`ItmoColor`, `Font.itmo`, `ItmoSpacing`, shapes, motion). `check-tokens.sh` fails while the file is stale.
- Type roles map onto the nearest Dynamic Type text style (`Font.itmo(.bodyLarge)`), so text scales. Touch targets
  are at least `ItmoMetrics.touchTarget`. `ItmoMotion.animation(_:reduceMotion:)` respects Reduce Motion.
- Frames: `.itmoRootHeader(title:subtitle:)` (static, never collapses), `.itmoDetailHeader(title:subtitle:)` (a pushed
  screen: the system bar keeps back and the toolbar, the title and subtitle under it wrap in full), `ItmoScreenStack`
  (the scrolling column, at most `ItmoKit.maxContentWidth`, 640 pt, centred in a wider window: an iPad-sized or
  foldable one; [design](design.md#wide-windows)), `ItmoSheet` with `ItmoSheetHeight` (`.content`, never cut, sized without the keyboard; `.tall` at 0.82,
  draggable to full; `.full` below the status bar), `ItmoBellButton`. A form (an editor, a report) is a `NavigationStack` with a
  `Form`, cancel and the action in the toolbar.
- Layout: side margin `ItmoKit.margin` (16), `ItmoKit.gap` between cards, cards and groups at iOS 26's inset grouped
  corner (26 pt), separators inset 56 under icons and 68 under 40 pt avatars.
- Blocks: `ItmoCard` (at most one hero per screen, `ItmoCard(tone: .primary, hero: true)`), `ItmoSectionHeader`,
  `ItmoListGroup` with `ItmoRow`, `ItmoIconTile` and `ItmoGroupNote`; `ItmoStatusPill` over `ItmoPill`, `ItmoAvatar`,
  `ItmoFlow`; `ItmoSegmentedChoice` (the native segmented picker) for two to four options and in-screen tabs. One
  prominent button per area (`ItmoProminentButton`, `.glassProminent` in the primary role; `.controlSize(.small)` next
  to a hero's big text), others `.glass` or `.bordered`. The person card alone is denser
  (`ItmoCompactActions.swift`): `ItmoCompactButtonStyle` (a 36 pt glass capsule in a full touch target),
  `ItmoCompactButtonRow` (halves, stacked when a label does not fit) and `ItmoIconTileButton` (an icon link).
- Rows with actions, on Профиль only (`ItmoRowActions.swift`): `ItmoActionsRow` is a row with its own target and
  a slot of `ItmoRowIconButton`s (a 36 pt circle in a full touch target) or an `ItmoRowButton` at its end, which
  move under the title when it does not fit on one line beside them; `ItmoStatusRow` does the same with a row's
  trailing state ([design.md](design.md#the-m3-expressive-kit)).
- Tones (`ItmoTone`: `neutral`, `primary`, `tertiary`, `ok`, `warn`, `bad`) colour cards, pills and tiles from the
  shared roles.
- Lessons: `ItmoLesson` is what a lesson says, resolved by the caller; a day's list is `ItmoLessonTimeline` (rail,
  now marker, the time left on the current lesson, gap rows, change and overlap notes, the end mark with the time
  the day ends), a single lesson `ItmoLessonCard`; the kind is in its type's colour, the room beside a pin.
- Filters (`ItmoFilters.swift`): `ItmoSearchField`, `ItmoChips`, `ItmoWeekStrip` (pages by weeks; its indicator
  slides with `matchedGeometryEffect`, off under Reduce Motion), `ItmoSwitchRow`, `ItmoOccupancy`.
- Numbers (`ItmoScores.swift`): `ItmoValueWithSource`, `ItmoProgressBar` (a 4 pt capsule, one element for
  VoiceOver), `ItmoPointsMeter`, `ItmoSportRing`, `ItmoGradeScale`, `ItmoVotePill`. Every track is the environment's
  `itmoTrack`: the tone's colour (or the label colour on neutral surfaces) at `ItmoKit.trackOpacity` (0.16), a
  groove in its container's hue, never the system grey on a light wash.
- States: `ItmoLoadingView`, `ItmoEmptyView` and `ItmoErrorView` (the system's unavailable view with one glass
  button), `ItmoGateCard`, `ItmoActionCard`, `ItmoLockNote`, `ItmoStale`, `itmoLoadingPulse`; settings pages keep
  `ItmoFormSection` and the form rows. `ItmoProgressButton`, `ItmoDemoBanner`. Banners stay
  `SettingsMessageBanner.lifetime` (2 s).
- Texts reach the kit resolved, so the kit holds no copy; icons come only from `AppSymbol` (SF Symbols).

## Identifiers and signing

Frozen from the first TestFlight build; `iosApp/Tests/UnitTests/StableIdentifiersTests.swift` pins them
([ADR 0016](adr/0016-parity-rewrite.md)).

| Identifier | Value |
|---|---|
| Bundle IDs | `dev.alllexey.itmowidgets`, `.widgets`, `.notification-service` |
| App Group | `group.dev.alllexey.itmowidgets` (all three) |
| Keychain access group | `$(AppIdentifierPrefix)dev.alllexey.itmowidgets.shared` (app and notification service) |
| Widget kinds | `dev.alllexey.itmowidgets.widget.qr`, `.widget.single-lesson` (next lesson and Lock Screen), `.widget.day-schedule` (the classic list, the day widget of the first builds), `.widget.day-timeline` (the day to scale), `.widget.cards`, `.widget.sport` |
| Control kind | `dev.alllexey.itmowidgets.control.qr` |
| Quick action types | `dev.alllexey.itmowidgets.qr_pass`, `dev.alllexey.itmowidgets.today` |
| Background task | `dev.alllexey.itmowidgets.refresh` |

App Group and Keychain group are build settings (`APP_GROUP_ID`, `KEYCHAIN_GROUP` in `Base.xcconfig`), expanded into
each bundle's Info.plist (`AppGroupID`, `KeychainGroup`) and entitlements; code reads them from its own
`Bundle.main`. `BACKEND_BASE_URL` is dev for Debug and production for Release.

Builds are unsigned by default, which is all the simulator and CI need. The ignored
`iosApp/Config/Signing.local.xcconfig` (included by `Base.xcconfig`) sets `DEVELOPMENT_TEAM`,
`ITMO_CODE_SIGN_IDENTITY = Apple Development` and `ITMO_ENTITLEMENTS_VARIANT = .signed`, which switches every target to
its `.signed` entitlements, the only place for push and associated domains. No team ID is committed. The owner's copy
also sets `ITMO_BUILD_CHANNEL = official` ([build identity](building.md#build-identity)); nobody else sets it.

### App Store

- Push needs the app's `aps-environment` (`ITMOWidgets.signed.entitlements`, `development`; the App Store export
  switches it to production), the iOS app of the Firebase project `itmo-widgets` with the APNs auth key (`.p8`) of
  the team, and its GoogleService-Info.plist in `iosApp/Resources/`, tracked like Android's `google-services.json`. A
  build without the plist builds and runs without push.
- `iosApp/Resources/PrivacyInfo.xcprivacy` declares the required-reason APIs of the app binary (UserDefaults
  `CA92.1`, file timestamps `C617.1`, found with `nm -u` on a Release archive; the extensions link none) and the
  data Backend stores with the services opt-in, as the privacy policy lists it. A new required-reason API in Swift or
  Kotlin needs its entry, or App Store Connect rejects the upload.
- Universal Links need the app's `com.apple.developer.associated-domains` (`ITMOWidgets.signed.entitlements`,
  `applinks:` for both hosts), the Associated Domains capability on the App ID in the Apple Developer account and
  a provisioning profile that includes it, and the site's `apple-app-site-association` for the same team
  ([app links](features/app-links.md#ios)).
- `ITSAppUsesNonExemptEncryption = NO`: the app uses only the system's HTTPS and Keychain.
- App Store Connect takes only `N.N.N` as the marketing version: `archive.sh --signed` drops the pre-release suffix
  of `MARKETING_VERSION` (`2.3.0-beta.4` -> `2.3.0`); the unsigned `.ipa` keeps it.

## Data sharing

Kotlin platform classes live in `shared/core/src/iosMain/` and run only in the app. App files, cache and no-backup
files are in the app container (`IosAppDirectories`); DataStore never leaves it.

App Group files (`AppGroupDirectory`; an unsigned build without the group falls back to a private directory and the
extensions see nothing). Each process looks the container up by its own `AppGroupID`, then `ALTAppGroups`, then the
groups of its own `embedded.mobileprovision`: AltStore and SideStore re-sign the group into `<group>.<TEAMID>`, and
SideStore (since its 2026-09-15 builds) no longer lists it in `ALTAppGroups` (`BundleIdentifiers`,
`AppGroupSnapshot.groupCandidates`). Only AltStore is confirmed: on a SideStore install of 2.3.0-beta.5 the widgets
stay signed out (owner, 2026-11-11), so the profile lookup is not known to help; it is not investigated further,
since iOS moves to the App Store. Snapshots are `{"version": N, ...}`, written to a temporary file and renamed, then the
writer reloads the widget kinds through `WidgetReloader`. A reader treats a missing, corrupt or newer file as its
placeholder state (`AppGroupSnapshot`, `SnapshotReaderTests`).

| File | Written by | Read by |
|---|---|---|
| session-v1.json | `SessionSnapshotWriter` on every session change, reloading every widget kind | widgets, notification service |
| qr-pass-v1.json | `QrPassSnapshotWriter` (`:shared:feature-qr`) | QR widget |
| qr-widget-v1.json | `RevealQrIntent` in the widget extension | QR widget |
| cards-widget-v1.json | `TurnCardsPageIntent` in the widget extension | cards widget |
| schedule-timeline-v2.json | `ScheduleTimelineWriter` (`:shared:feature-schedule`) on the session, widget options, foreground, cached schedule and after a booking | next-lesson, day, classic list and cards widgets |
| sport-widget-v1.json | `SportWidgetWriter` (`:shared:feature-sport`) on the session and widget theme, after a booking and as the `sport-widget` refresh step | sport widget |
| `locks/<name>.lock` | `FileCrossProcessLock` (`flock`), held only around the guarded call and, in the app, only under a background task | app, notification service |
| .qr-spoiler-v1.png | `IosCustomSpoilerRepository` (`:shared:feature-settings`) from the crop sheet's PNG, replaced whole, then a QR widget reload; the only copy of the picked image | QR widget, the gallery's pass preview |
| `sport-results/<lesson>-<millis>.json` | `SportResultInbox` in the notification service, one per booked or refused queue lesson, moved in place whole | `AppGroupSportResultInbox` (`:shared:feature-sport`), which moves each into the bell's `SportResultLog` and deletes it |

Keychain (`KeychainSecureStore`, `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, never synchronised or restored
from a backup on another device): `myitmo_tokens` (app and
notification service; refreshed inside the `myitmo-refresh` lock), `bars_tokens.enc` and `itmo_id_cookies` (app);
`wifi_credentials.enc`, which earlier builds kept, is deleted on the Wi-Fi sheet's first read and on sign-out.
Sign-out clears the Keychain items, the App Group files (keeping `locks`, system metadata and the hidden device
settings .widget-theme-v1.json and .qr-spoiler-v1.png) and WebKit's data. The spoiler image stays as on Android,
where no sign-out cleaner deletes `filesDir/qr_custom_spoiler/`: it is a choice for the phone, not the account.

iOS kills a process that is suspended while it holds a `flock` on an App Group file (termination `0xdead10cc`), and
a token refresh waits for the network with `locks/myitmo-refresh.lock` taken. So in the app `FileCrossProcessLock`
takes and releases the file inside a `SuspensionGuard` (`ExpiringSuspensionGuard` over `UiBackgroundTime`, a UIKit
background task, wired in `IosCoreModule`): the app is not suspended while the file is locked, also when the system
launched it in the background, and when the background time runs out the guarded call is cancelled, the file is
unlocked and only then the task is ended. The stopped call fails with `ProcessSuspendingException`, an `IOException`,
so a refresh is tried again later and the session is not dropped. The notification service takes the same file with
its own Swift `FileLock` for the length of one push.

## Widgets

The widget extension reads App Group files on each timeline request and makes no network call.

- `ShellView` saves the widget mode with `WidgetThemeMode` in the App Group and requests a WidgetKit reload after
  a change. The mode comes from `Тема` while `Виджеты в цвет темы` is on and is `Системная` when it is off.
  The Home Screen timelines and WidgetKit's picker read that mode for their full-colour views.
  A missing or unreadable file means `Системная`, and the device preference survives sign-out.
- QR widget (`Extensions/Widgets/Qr/`): signed out, no pass yet (a tap opens the pass sheet), spoiler and revealed
  states; the spoiler is a `Button(intent: RevealQrIntent())` that shows the code for 30 s. It draws noise, as
  Android does: random modules (`QrNoise`, seeded with the entry's hour, never with the pass) in the code's colours
  and place, holes in a light plate like the code on a tinted or clear home screen. Options come from
  qr-pass-v1.json, which holds the last pass at any age, as Android's widget draws it: a code older than an hour
  shows like a fresh one, with no caption. Sign-out removes the file with the rest of the App Group container.
  A custom spoiler image (.qr-spoiler-v1.png, `QrSpoilerImage`) replaces the noise in the code's square in full
  colour. On the tinted and clear home screens (accented) and the faded Mac desktop (vibrant) the system keeps only
  alpha, so the opaque photo would be a flat white plate: the widget draws the noise plate there instead, which
  `WidgetSnapshotTests` checks; `widgetAccentedRenderingMode(.accentedDesaturated)` would show a tinted photo, but
  the snapshot tests cannot draw it, so it is not used. The in-app pass sheet (`QrPassSheet`) shows the code with no
  spoiler, as Android's pass sheet does; the image shows in the widget and in the gallery's pass preview.
  Small, medium and large (Android's widget resizes freely from 100 x 100 dp): every size draws the same states,
  the code and the spoiler a square centred in the tile at its height, with the tile's background on both sides of
  the wide medium one and nothing beside it, as on Android; the large tile draws the symbols and captions bigger.
  The gallery previews the small size.
- Next-lesson widget (`NextLessonWidget`, kind `.widget.single-lesson`): small, medium (two more lessons on the
  right), and on the Lock Screen the line beside the date, the rectangle and the countdown ring. The day widget
  (`DayWidget`, large only) draws the day to scale (`DayAxis`: linear time, every lesson at least one readable row, an hour at most 36 pt so a short day stays compact at the top),
  gaps, and the now line (kind `.widget.day-timeline`). The classic list (`ClassicListWidget`, kind
  `.widget.day-schedule`, medium and large) draws the same day content as rows: the header, the lessons that fit (done
  ones leave first) and the end. All three read schedule-timeline-v2.json in `Extensions/Widgets/Schedule/`: Swift picks the entry
  whose `validFrom` has passed and, inside it, the last `nowTicks` minute; countdowns are the system's live text on
  `until` (`WidgetCountdown`) and the lesson's progress is drawn at each entry's date (`WidgetLessonProgress`), so
  Swift computes no time. On a Mac (the iPhone app from TestFlight or the App Store, `isiOSAppOnMac`) the ticks are
  thinned to one per half hour (`ScheduleWidgetTimeline.macTickSpacing`): macOS archives every entry of a timeline
  at once inside the extension, and a tick every five minutes (about 140 drawings per widget) took more processor
  time than it allows, so the schedule widgets stayed on the system placeholder. The entry at the moment of the
  request is exact and every switch of a lesson stays; between them the now line and the progress move in half-hour
  steps there, while the countdown stays live.
- Cards widget (`CardsWidget`, kind `.widget.cards`, medium and large): Android's `Карточки` on the same timeline.
  Its pages are `cardsPages` (the day widget's day, then the snapshot's `week`); the cards that fit in the size the
  widget gets (`CardsLayout.fit`, Android's rule) and the row folding the rest; the current lesson's wavy progress
  (`WavyProgress`, a `WaveLine` shape trimmed at the entry's `now` minute, so it moves at the 5-minute ticks) and its
  live minutes when the next-lesson content counts down to its end. The arrows are `Button(intent:
  TurnCardsPageIntent(page:base:))`: a widget has no instance id, so every placed cards widget turns together; the
  intent writes cards-widget-v1.json (page, `until` 5 minutes on, the first page's date), and `CardsWidgetTimeline`
  shows the page in the entries before `until` whose first page is still that date (a midnight or the end of today
  turns back) and adds an entry at `until`. Each tap reloads the timeline, a small part of the daily budget.
- Sport widget (`Extensions/Widgets/Sport/`, medium and small): the score ring, the remaining points and the nearest
  bookings or queues from sport-widget-v1.json.
- The picker names of the next-lesson, day, cards and sport widgets end in `(бета)` (`widget_*_name`), as the gallery's `бета`
  pills.
- The pass widget and the pass Control (`Extensions/Widgets/Controls/`) are titled `settings_widget_pass_title`; the
  Control opens the pass sheet through `OpenRouteIntent`.
- Every widget shows a calm placeholder signed out, in the demo, without a file or a container (unsigned builds), and
  for the loading and error snapshots. The app's palette (`settings_widgets_theme_title`) reaches every file as
  `palette`.
- The widget sources (minus `WidgetsBundle.swift`) compile into the app too: the widgets gallery
  (`Sources/Features/Settings/WidgetGalleryForm.swift`) draws the real entry views on the shared sample, which
  `IosWidgetPreviews` (`shared/ios`) writes as the App Group files the writers would leave for the gallery's settings
  and theme, frozen at 12:22 on the sample Monday. The gallery counts placed widgets per kind through
  `WidgetCenter.currentConfigurations()` (`PlacedWidgets`) when it appears, when the app becomes active and every
  3 seconds while it shows, because WidgetKit's list lags a widget added or removed; a list WidgetKit cannot give
  counts as none. It offers how to add one, the Lock Screen widgets and the Control.
- A widget's tile is its `containerBackground` alone (`widgetTile`), which the system draws edge to edge and removes
  in StandBy and the tinted and clear styles. Outside WidgetKit, which ignores it, the gallery's `WidgetStage` and
  the snapshot tests set `paintsWidgetTile` so the entry view paints the same colour under its content, in full
  colour only.
- Rendering modes (`widgetRenderingMode`): full colour on the light and dark Home Screen and on a focused Mac
  desktop; accented on the tinted and clear Home Screen (iOS 18 and 26) and in macOS's tinted and clear widget
  styles; vibrant on the Lock Screen and on a Mac desktop while another window is in front (Apple's "Preparing
  widgets for additional platforms, contexts, and appearances" and the HIG's Widgets page). Outside full colour the
  system drops the hues and keeps only each pixel's alpha (accented, then tinted white) or makes alpha and
  brightness the strength of its vibrant effect, so an opaque card became a solid plate as strong as its text and
  hid it. The entry views build `WidgetColors(palette:renderingMode:)`: in full colour the theme's roles, otherwise
  white at a few opacities - text, glyphs, the type bars and the now line opaque, secondary text 0.72, cards,
  buttons and pills as washes (a lesson 0.14, the current one 0.3, a chip 0.2), so the current lesson still stands
  out and no fill covers its text; the semantic colours (warning, success, error, the lesson types) go through it
  too. The QR widget keeps its plate with the code as holes and draws its symbols and captions white
  (`QrWidgetStyle.foreground`). The Lock Screen families were built for vibrant and stay as they are.
  `WidgetSnapshotTests` draws every widget in both modes through `SystemWidgetLook`: the entry view's alpha in white
  over a wallpaper, the accented treatment, which also reproduces the faded Mac desktop the bug was reported on; the
  real glass and vibrant blur are not drawn.
- Every Home Screen widget sets `.contentMarginsDisabled()`: the entry views keep their own inset, the same in the
  gallery, the snapshot tests and on the Home Screen.

## System entries

The QR Control, the App Shortcuts (`ITMOWidgetsShortcuts`, `Sources/Intents/`) and the static quick actions open a
route id (`qr_pass`, `today`) through `RouteInbox` (`Shared/Intents/`), which the app connects to the router.

## Background refresh

One app refresh task, `dev.alllexey.itmowidgets.refresh`. `BackgroundRunner` (`shared/ios`) is the entry point of the
task, of every foreground launch and every return to the foreground. A cold background wake does not start
a full run alongside the task or requested check. The runner runs the bound `RefreshStep`s in `RefreshStepKeys.ORDER`
(widget snapshots, the sport widget at most every 30 minutes, the QR pass, schedule changes, marks with the BARS
cookie renewal, calendar sync), keeps Android's periods in
`UserDefaultsRefreshStepLog`, and stops after 25 s. `IosAppNotifier` posts local notifications; anything found between
00:00 and 06:00 Moscow time is scheduled for 06:00.

The QR pass step (`QrPassRefresh`, `:shared:feature-qr`) is Android's hourly `QrWidgetUpdateWorker`: while
WidgetKit lists a QR widget (`IosPlatform.placedWidgetKinds`, `getCurrentConfigurations`), a pass older than
`QrCodeSnapshot.FRESH_MILLIS` is fetched again and written to qr-pass-v1.json with a widget reload. It is skipped in
the demo, signed out and with no QR widget placed; a list WidgetKit cannot give does not skip it. A failed fetch keeps
the last pass. The app refresh task runs when iOS decides, often hours apart and rarely for an app the user seldom
opens, so this narrows the gap to Android's hourly worker but does not close it: the widget may still show a pass
older than an hour.

## Notifications

- Token. Backend sends through FCM, which reaches iOS through APNs. At launch `PushRegistration` starts Firebase
  (only with a GoogleService-Info.plist, never in the unit-test host) and registers with APNs, which shows no prompt;
  the app delegate passes the APNs token to Firebase Messaging (swizzling is off, `FirebaseAppDelegateProxyEnabled`),
  and the FCM token goes to `IosPushDevice`. Unsigned and re-signed builds get no APNs token, so no push.
- [Requested checks](features/notifications.md#requested-checks) are
  [background updates](https://developer.apple.com/documentation/usernotifications/pushing-background-updates-to-your-app).
  The app declares `remote-notification`; its
  [app delegate](https://firebase.google.com/docs/cloud-messaging/ios/receive-messages)
  accepts only a silent `aps` with `content-available: 1`. No notification service extension, tap or alert.
  `BackgroundCheckFetch` cancels a late refresh and completes once on the main actor after at most 27 seconds,
  reserving time within the system's 30-second budget. iOS may throttle or discard these pushes.
- Registration. `PushDeviceRegistration` registers the FCM token with Backend (`platform = IOS`, `alertsAllowed`,
  app version) only with the services opt-in, a signed-in ISU and a token, on every new token and every return to
  the foreground. Each return to the foreground refreshes
  the notification settings into session-v1.json.
- Taps. `NotificationTaps` reads the route from `userInfo` (`NotificationTapRoutes`) and hands it to the router, so a
  cold-start tap waits for the shell.
- Notification service (Swift micro-client). `PushHandler` drops pushes for another ISU, signed out or the demo;
  it ignores the types switched off in the app (`disabledPushes`) until `honorsDisabledPushes` comes with the
  filtering entitlement (a sport push would still book first); shows friendship pushes as Backend sent them, but a woman's acceptance of a request, whose body it rewrites in the feminine form (`notification_friend_accepted_female`, by the actor's `gender` in the payload; Backend's alert is masculine); books sport pushes through `SportPushBooker` on MyITMO and reports
  the outcome to Backend with the app's `X-App-Version` and `X-Client` (the install id from session-v1.json).
  A final agent refusal is already an outcome: rewrite the existing sport alert, never book or report again.
- Sport alert level. A booking or MyITMO's refusal (`notification_sport_success`, `_failure`) is delivered
  `active` with the default sound, whatever `interruption-level` Backend sent. Every other outcome keeps
  Backend's level: a failure before MyITMO's answer (`network`, `timeout`, `auth`, `myitmo_error`, a refusal whose
  calendar cannot be read, no ITMO.ID token) shows Backend's alert as sent, a passive one without its sound; a full
  lesson, one booked already and an ended one are dropped, which iOS shows as Backend sent them until the filtering
  entitlement. The extension never makes an attempt quieter, so which attempts are quiet is Backend's choice
  ([notifications](features/notifications.md#ios-sport-alert)). When the time limit comes first, Backend's alert is
  delivered at Backend's level, or, once MyITMO has answered, the raised booking or refusal. The request identifier,
  so Backend's `apns-collapse-id`, and the thread are never changed: repeated attempts of an entry replace one card.
  The outcome is `active` on purpose, not Time Sensitive (owner, 2026-12-17): a banner with a sound that does not
  pass a Focus or Scheduled Summary, since nothing is left to do about a booking that is already made. No target
  declares `com.apple.developer.usernotifications.time-sensitive`, so a `time-sensitive` push of Backend is shown
  as an active one too.
- Attempt reports. A sport push's `attempt` key (read by name, like `recipient_isu`) makes the extension send one
  attempt report per lesson ([notifications](features/notifications.md#attempt-reports)): `receivedAt` is when
  `didReceive` ran, `priority` and `originalPriority` are left out (APNs has no FCM priority), the reason of a failed
  sign-up comes from `SportSignAnswer` (`URLError.timedOut` is `timeout`, another transport failure `network`, HTTP 401
  `auth`, any other answer without a decision `myitmo_error`). It goes out concurrently with the settle call, or alone,
  and is dropped when it fails, when no ITMO.ID token can be had or when the extension's time runs out: nothing is
  left for the app, so a phone offline during the push reports nothing (Android queues it). Tests replay the Kotlin
  golden `report` lines of `push.txt`.
  `MyItmoAccess` refreshes the token under the `myitmo-refresh` lock. Tests replay the Kotlin
  golden fixtures (`NotificationServiceTests`), since `simctl push` never runs an extension.

## Degradations

| Surface | On iOS | Why |
|---|---|---|
| Tabs | native tab bar only, no swipe | paging between tabs is not an iOS convention |
| Pass entry | the `QR-пропуск` tab bar accessory instead of the `Пропуск` FAB | the accessory is the iOS 26 place for it |
| Colours | static brand scheme | iOS has no wallpaper colours |
| Placing a widget | the app shows how to add one | iOS lets no app place a widget |
| QR widget | fade instead of the circle reveal | WidgetKit animates only between entries |
| QR custom spoiler image | full colour only; the noise on tinted and clear home screens | there the system keeps only alpha, which turns a photo into a flat plate |
| Widget countdowns | the minutes in the system's full words (`48 минут`), not `48 мин` | the live offset text has no abbreviated style |
| Widget gallery of the system | the user's own data or a placeholder, no sample | the sample comes from Kotlin, which the extension does not link |
| QR tile | the Control opens the pass, cannot draw the code | a Control shows only a symbol and a title |
| Widget refresh | no seven-minute pending sport refresh | WidgetKit allows about 40 to 70 reloads a day |
| Background checks | when iOS wakes the app, at launch and on return | iOS has no WorkManager |
| BARS in the background | only through the Keychain cookie copy | a background run has about 30 s and no window |
| Notification channels | one switch | iOS has no channels |
| Push, dropped-push filtering | not available in unsigned builds | they need the Apple developer account |
| Universal Links | only in builds signed by the owner's team (App Store, TestFlight, the owner's signed builds); unsigned and sideloaded builds open `https://widgets.alllexey.dev/u/*`, `/sport/*`, `/pair` in Safari | the site's `apple-app-site-association` names only that team's app ID ([app links](features/app-links.md#ios)) |
| Wi-Fi quick connect | none: the sheet has no `Подключиться`, the password is copied and pasted in the Wi-Fi settings by hand | `NEHotspotConfiguration` needs the Hotspot Configuration capability, which re-signed builds do not get; iOS has no public Wi-Fi settings URL |
| Push switches (`Спорт`, `Друзья`, `Новые устройства`) | hidden, every push shows | dropping a push needs `com.apple.developer.usernotifications.filtering`, not granted yet |
| Update offer | the App Store page of `APP_STORE_ID` only (set in `Base.xcconfig`; a build without it never checks or offers) | no other channel on iOS |
| Debug tools | launch arguments instead | the debug tools are Android-only (ADR 0016) |

## Build and test

Commands: [testing.md](testing.md#ios); `./gradlew verifyIosKlibs` compiles the Kotlin/Native klibs only.

- The app target's Run Script builds `Shared` with `./gradlew :shared:ios:embedAndSignAppleFrameworkForXcode`.
- `test.sh` runs `xcodebuild build-for-testing`, then `test-without-building`, so the scheme (and Gradle) builds
  once. The simulator boots only for the test step: on the 3-vCPU CI runner a boot during the build slowed the
  build by as much as it saved.
- Each test has an execution time allowance (2 minutes, 10 in `ui`): a hung test fails with a spindump in the
  result bundle and the run goes on ([iOS test timeouts](testing.md#ios-test-timeouts)).
- To open the project in Xcode run `xcodegen generate --spec iosApp/project.yml` first.
- MyItmoApi comes from Maven Central; `MYITMOAPI_DIR` builds against a local checkout.
- CI (see [testing.md](testing.md#ci)): `ci.yml` builds the app without tests (`scripts/ios/test.sh --ci build`) on
  PRs that change iOS inputs, and runs the unit and snapshot tests (`test.sh --ci`) on pushes to `master` that change
  iOS inputs or `shared/` and on manual runs; `nightly.yml` runs every module's `kn` tests nightly and all `UITests`
  on Sundays. The macOS jobs share `.github/actions/ios-setup`.
- Release builds: `scripts/ios/archive.sh --unsigned` (an `.ipa` for self-signing) or `--signed [--upload]` with
  `Signing.local.xcconfig` ([App Store](#app-store)). The build number is Android's `versionCode` from `app/build.gradle.kts`, and the build identity
  (`BuildChannel`, `BuildSource`, `BuildCommit`) is in [building](building.md#build-identity). Uploads are manual
  steps; `dist.yml` builds the unsigned `.ipa` on demand and attaches it to every published release.

## Visual verification

- SwiftUI screens and widget entry views have swift-snapshot-testing references in `__Snapshots__/` beside each test:
  `assertAppearances(of:named:)` renders light at Dynamic Type L, 375 pt wide (iPhone SE, the narrowest iPhone of
  iOS 26), and dark or AX1 where the test opts in ([which and why](testing.md#ios-snapshot-appearances)). `test.sh --ci` never records; when CI (on `master`, a PR only builds) disagrees with a
  local recording, the CI images win. The system spinner starts on a frame picked by the time it appears, so layer
  renders draw an indeterminate `ProgressView` with a still stand-in (`StillSpinnerStyle` in `AssertAppearances.swift`).
- Whole screens with system chrome (the glass tab bar, navigation bars, presented sheets) use
  `assertScreenAppearances(of:named:)`, which draws the view in a window of its own at 375 x 667 pt with UIKit
  animations off; a layer render misses that chrome (`ShellSnapshotTests`, `ScheduleSnapshotTests`).
