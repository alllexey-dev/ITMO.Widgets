# Testing

What kinds of tests exist, where they live, how to run and re-record them,
and what CI runs. Commands run from the repository root. Fixtures, previews
and screenshots use synthetic data only.

## Kinds of tests

| Kind | Where | Runs on |
|---|---|---|
| Shared unit and UI tests | `shared/<module>/src/commonTest` | JVM through `androidHostTest`, and the iOS simulator through `iosTest` |
| Shared host tests | `shared/<module>/src/androidHostTest` | JVM with Robolectric: data sources over Ktor `MockEngine`, Compose UI tests, Koin `verify()` (`<X>ModuleTest`) |
| Shared iOS tests | `shared/<module>/src/iosTest` | iOS simulator (`iosSimulatorArm64Test`): iOS ports, the widget timeline writer |
| JVM screenshot tests | `*ScreenshotTest` in `androidHostTest` (shared) and `app/src/test` | JVM with Roborazzi; baselines in `<module>/screenshots/` |
| App unit tests | `app/src/test` (all variants), `app/src/testDebug`, `app/src/testGithub` | JVM: Android ports, workers, the Koin graph (`di/bridge/`), `StableIdentifiersTest`, string and icon catalogs |
| Konsist | `konsist/src/test` | JVM, reads the sources of `app/` and `shared/` |
| Build-logic tests | `build-logic/strings/src/test` | JVM, the string export |
| Instrumented tests | `app/src/androidTest`, `app/src/androidTestPlay` | Android emulator: the shell, widgets, the tile, Keystore, WorkManager, notifications, the 2.2 upgrade |
| iOS unit tests | `iosApp/Tests/UnitTests` (target `ITMOWidgetsTests`) | iOS simulator: router, intents, Keychain, widget snapshots, stable identifiers |
| iOS snapshot tests | `iosApp/Tests/SnapshotTests` | iOS simulator, swift-snapshot-testing; references in `__Snapshots__/` |
| iOS UI tests | `iosApp/Tests/UITests` | XCUITest on the simulator |

Conventions:

- JVM tests are the default; reach for an emulator only for what the JVM
  cannot do.
- Fakes over mocks. Fakes of `:shared:core` contracts live once in
  `shared/core/src/testFixtures/kotlin`, which the core and feature modules
  compile into their tests; a feature's own fakes stay in its tests.
- Time is a fixed `Clock` or `AcademicTimeProvider`, never the wall clock.
- View models are created inside the test body after the main dispatcher is
  set (`MainDispatcherRule` in `app/src/test`).

## JVM tests

```bash
./gradlew verifyQuick                                   # everything below except screenshots, plus lintGithubDebug and both debug APKs
./gradlew verifyFull                                    # verifyQuick plus lintPlayDebug
./gradlew verifyIosKlibs                                # the iOS main and test klibs compile (no Xcode needed)
scripts/verify.sh checks                                # Gradle-free checks: docs links, ui-report and ci-plan self-tests
./gradlew :shared:feature-schedule:testAndroidHostTest  # one shared module (commonTest and androidHostTest)
./gradlew :app:testGithubDebugUnitTest                  # app tests of the github flavour
./gradlew :app:testPlayDebugUnitTest                    # app tests of the play flavour
./gradlew :konsist:test                                 # architecture rules
```

Add `--tests '*ScheduleRepositoryImplTest'` to run one class.

Robolectric starts in Russian for UI tests. Use additive qualifiers such as
`@Config(qualifiers = "+w320dp-h891dp")` or `"+night"` to keep that language.
A qualifier without `+` replaces the configuration, including its locale.
Use a test tag for actions and `testString(Res.string.common_back)` for a
localized label. Resolve labels inside the test after Robolectric starts.
Use `@Config(qualifiers = "+en")` to exercise a case in English.

## Screenshot tests

Each module renders every `@Preview` of its `androidMain` with Roborazzi on
Robolectric: one line, `class <X>ScreenshotTest : PreviewScreenshotTest()`, in
`androidHostTest`. Regular test runs exclude screenshot tests; they run only
through `verify.sh shots`.

```bash
scripts/verify.sh shots feature-schedule                # compare with the baselines
scripts/verify.sh shots feature-schedule --record       # re-record after a deliberate change
scripts/verify.sh shots feature-schedule --record -Pshots.appearance=full  # also the narrow appearance
scripts/verify.sh shots app                             # :app (shell chrome, debug screens, widget theme)
scripts/verify.sh shots all                             # every module plus :app, as CI does
scripts/verify.sh shots all --gallery /tmp/shots        # render everything into a new directory, no compare
scripts/verify.sh shots feature-reviews --gallery /tmp/shots-en -Pshots.locale=en
scripts/verify.sh shots feature-home --gallery /tmp/shots-old -Pshots.locale=ru-Cyrs
```

- `-Pshots.locale` sets the Robolectric locale, and each capture selects the
  matching `AppLanguage` (`CaptureSize.configure`), so dates and numbers formatted
  in sample states follow it as the strings do.
- Baselines are `<module>/screenshots/<Preview>_<appearance>.png`. A run also
  fails on a stale baseline or a preview without one.
- Look at every new or changed PNG before committing it. A baseline changes
  only together with the code behind it.
- A failed comparison writes `<name>_compare.png` (reference, diff, new) to
  `<module>/build/outputs/roborazzi/`; CI uploads them as `screenshot-diffs-*`.
- Baselines recorded on macOS verify on CI's Linux runner under a small
  per-pixel tolerance, and a capture may have up to 0.01% such pixels (thin vector
  strokes anti-alias differently; `ShotsCompare` in `shared/testing`). Record on a Mac.
- Captures also run accessibility checks (touch targets, labels, contrast). A suite may switch the 48 dp target
  check off for named previews, only for an exception [the design rules](design.md) list: `narrowTouchTargetExemptions`
  for their 320 dp captures, `denseTouchTargetExemptions` for every capture (`PreviewScreenshots`).
- Galleries are for review only; never copy a gallery PNG into `screenshots/`.
- Baselines use Russian. English captures require a gallery so that recording
  them leaves the Russian baselines intact. Sample names and user content stay
  in their original language.

### Appearances

A preview is captured in the phone appearances of `PreviewAppearance.All`, at the 411 dp phone width unless noted:

| Appearance | What it checks | Which previews |
|---|---|---|
| `light` | the layout in the platform scheme | every preview |
| `dark` | the dark scheme: contrast, surfaces, tints | every preview |
| `green-narrow` | 320 dp at font scale 1.3 in a seeded green scheme: wrapping, stacking, truncation, an accent other than the platform one | the ones that opt in |

- A run captures light and dark, and `green-narrow` for a preview that already has a `green-narrow` baseline.
  `-Pshots.appearance=full` captures it for every preview, so `--record -Pshots.appearance=full` opts a screen in
  (keep only the new files you want; restore the rest with `git checkout`). `allAppearances` of
  `@PreviewScreenshots` opts in a whole module: the kit (`shared/designsystem`) and `feature-schedule`.
- Opt a screen in when its layout reacts to the width or the font: rows that wrap or stack, long names, button
  rows, sheets. A screen whose layout only grows is checked enough in light and dark.
- There is no dark narrow appearance. Until December 2026 one existed, and a dark narrow baseline never changed
  without its `green-narrow` twin: the narrow layout is the same in both themes, and dark is checked at the phone
  width.
- The kit's previews show the states and extremes screens do not reach: disabled, in progress, errors, long text,
  every tone and accent, the token sets. A kit component in its ordinary state is checked through the screens that
  use it, so a kit preview that only repeats a screen's state does not belong in `shared/designsystem`.
- As of December 2026: 1215 phone baselines (458 previews in light and dark, 299 of them also in `green-narrow`)
  and 34 foldable ones, 118 MB in all. `shared/designsystem` has 93 previews and 279 baselines.

### Foldable windows

Besides the phone appearances, a screen can be captured in three foldable windows, light only
(`PreviewAppearance.Foldables`): `unfolded` (840 x 700 dp, a book-style inner screen such as the Pixel Fold's),
`cover` (360 x 374 dp, the Galaxy Z Flip5 and Flip6 cover screen) and `tall-flip` (360 x 880 dp, their inner
screen). They run in every `shots` run, without `-Pshots.appearance=full`.

- Only the shell chrome (`ShellBar`, `ShellDemoBanner`, `ShellPassSheet`) and one state of each tab root
  (`TodayScreen_now`, `ScheduleFeed_today`, `RecordbookScreen_semester`, `SportScreen_my-active`, `MeScreen_full`)
  opt in, so the set stays small. The shell's `unfolded` captures show the tabs on the rail and Сегодня's capped
  column (ADR 0045); the tab roots' captures are the screens alone, without the shell's chrome (`TodayScreen_now`
  without its frame, so it is not capped there).
- The compact chrome of a short window ([design](design.md#short-windows)) shows in the `cover` captures: the
  48 dp root header and bar, the one-line demo banner, the pass sheet's code fitted to its height. `ShellScrolled`
  (a `coverOnly` case of `ShellChromeScreenshotTest`) is the one capture in `cover` alone: Сегодня scrolled up, the
  header gone. `ItmoPreview` provides a foldable appearance's size classes as `LocalWindowLayout`, so the tab roots'
  `cover` captures have the compact header too; the phone appearances get a phone.
- The two panes have `unfolded` captures only (`ShellPanesScreenshotTest`, real screens over their samples):
  `ShellPaneList` (Зачётка beside its placeholder), `ShellPaneRecordbook` (Зачётка and a subject),
  `ShellPaneSchedule` (Расписание and a person's card), `ShellPaneSettings` (`Настройки` and `О приложении`),
  `ShellPaneProfile` (Профиль and `Друзья`).
- A screen whose only wide concern is the capped content column opts in to `unfolded` alone: `wide` of
  `@PreviewScreenshots` (`SettingsScreen_root`, `AppearanceScreen_default`, `RecordbookSubjectScreen_scores-bars`,
  `CampusMap_search`). The 360 dp windows would only repeat the phone there.
- Opt a screen in when a change touches how it uses the width or the height: the tab roots, a screen that gets a
  two-pane or width-capped layout, a sheet or a pager that must fit the cover screen. One state per screen is
  enough; the phone appearances keep covering the rest.
- To opt in a preview, add its base name to `foldables` (or `wide`) of the module's `@PreviewScreenshots`; a `:app` shell case
  sets `foldable = true` (`ShellChromeScreenshotTest`). Then record the module and keep only the new
  `*_unfolded`, `*_cover` and `*_tall-flip` files (a record rewrites every file of the module; restore the
  untouched ones with `git checkout`). A foldable baseline of a preview that is no longer opted in fails the run
  as stale.
- `narrowTouchTargetExemptions` cover the 360 dp windows too, as any window narrower than the 411 dp phone.

## Instrumented tests

They run only on an emulator, because they clear app data. Start one (Android
Studio's Device Manager or `emulator -avd <name>`), then:

```bash
ANDROID_SERIAL=emulator-5554 scripts/verify.sh ui WidgetRenderingTest
ANDROID_SERIAL=emulator-5554 scripts/verify.sh ui ShellSuite
ANDROID_SERIAL=emulator-5554 scripts/verify.sh ui all
ANDROID_SERIAL=emulator-5554 scripts/verify.sh ui @platform   # app/src/androidTest/platform-tests.txt under Test Orchestrator
```

- `verify.sh ui` takes bare class names, FQCNs or `Class#method`, comma
  separated, and runs `:app:connectedGithubDebugAndroidTest`. It refuses a
  serial that is not an emulator.
- It ends with `scripts/ui-report.py`, which lists every run of every test, so
  a suite member that fails once and passes later still fails the run.
- `ShellSuite` (`app/src/androidTest/java/dev/alllexey/itmowidgets/app/shell/ShellSuite.kt`)
  groups the navigation tests: entry intents, App Links, session routing,
  the demo flow, shortcuts, the QR tile, notifications, insets, and Back and the
  predictive Back through pushed screens, sheets and tabs (`ShellNavigationTest`).
- `UpgradeFrom22Test` reads the 2.2 data captured in
  `app/src/androidTest/assets/upgrade-2.2/`. A change that moves or reformats
  stored data updates its checker in `upgrade/stores/`, never the assets.
- The Play update tests in `app/src/androidTestPlay` run with
  `:app:connectedPlayDebugAndroidTest`.

Instrumented tests share one app process and the real Koin graph. Sign in
through `TestSession` (`app/src/androidTest/java/dev/alllexey/itmowidgets/testing/TestSession.kt`)
and read the graph through `TestGraph`, never by writing token files directly.

## iOS

```bash
scripts/ios/test.sh                                            # checks, xcodegen, build, unit and snapshot tests
scripts/ios/test.sh --only ITMOWidgetsTests/RouterTests        # one class
scripts/ios/test.sh --record --only SnapshotTests/SampleSnapshotTests  # re-record snapshot references
scripts/ios/test.sh build                                      # checks, xcodegen, build-for-testing only (a PR's ios build)
scripts/ios/test.sh ui                                         # all UITests (slower)
scripts/ios/test.sh ui SmokeUITests                            # some UITests classes
scripts/ios/test.sh kn core feature-schedule                   # Kotlin iosSimulatorArm64Test of shared modules (all without names)
scripts/ios/screenshots.sh                                     # review screenshots in light and dark, nothing compared
scripts/ios/test.sh --cleanup                                  # delete this checkout's simulator
```

- `test.sh` first runs `scripts/ios/check-sources.sh` (no Cyrillic in Swift,
  generated string tables fresh) and `scripts/ios/check-tokens.sh` (Swift
  tokens match `itmo-tokens.json`).
- It creates one simulator per checkout (`itmo-<directory>`) from the pinned
  device type and runtime and leaves other simulators alone.
- The `kn` run uses one Gradle worker, as in iOS CI. Linking all the Kotlin/Native
  test binaries in parallel can exhaust the local Gradle heap before any test runs.
- Results go to `iosApp/build/test-results/`, snapshot failure images to
  `iosApp/build/snapshot-artifacts/`.
- Unit tests never run the real `WKWebsiteDataStore.removeData`: on a CI
  simulator it also deletes Screen Time web history, hangs for minutes and
  stalls the WebKit cookie store after it. A test that builds a core graph
  passes `FakeCoreHost`, which counts the clears; a test that signs out through
  the app's graph or loads the ITMO.ID sign-in page replaces
  `AppPlatform.removeWebsiteData`. UI tests launch a Debug build with
  `-itmoUITests` (`XCUIApplication.itmo`, `itmoSignedOut`), which makes that
  removal complete at once; Release builds ignore it.
- Only the BARS cookie export and restore tests need a WebKit store. They supply their own
  `WKWebsiteDataStore.nonPersistent()` to the app's code, keeping the
  real WebKit and Keychain round trip without reading a simulator login or
  waiting for WebKit to flush cookies to disk on a busy runner.
- The first WebKit page on a cold CI simulator can take more than a minute.
  `AuthTests` waits up to 105 seconds for the local page's own message after
  its scripts run. A missing or malformed report, a wrong URL or an unexpected
  navigation fails the test before the next JavaScript call. The model and
  gate checks keep their 60-second limit.
- UI tests run on a pinned academic date, this week's Wednesday
  (`XCUIApplication.academicDate`, launch argument `-itmoAcademicDate`), so the
  demo's day has lessons on any weekday; a test that needs another day passes
  `itmo(academicDate:)`. Element checks that guard a blank render use
  `isDrawn` (`isShown` in scroll loops, `waitUntilDrawn`), not only
  `isHittable`: a SwiftUI view can take taps while nothing of it is drawn.
- `test.sh ui` waits for SpringBoard's notification server to take in the
  installed apps (two minutes after the simulator boots; an app installed
  earlier never gets the notification dialog nor its scheduled notifications),
  then deletes the app, so each run starts with notifications unasked. Nothing
  else resets that answer, so `FirstRunUITests`, which asserts the dialog,
  sorts before `NotificationTapUITests`, which only answers it.
- Window snapshots (`assertScreenAppearances`) draw with UIKit animations off.
  At cold start the window snapshots and pager tests let the main loop run
  for up to five seconds if the host scene has not connected yet. A missing
  scene fails the test instead of crashing the host.
  The snapshot window is visible above the app without requesting keyboard
  focus for each appearance. The host app keeps its key window.
- `WidgetSnapshotsTests` starts the pass sheet's shared model in the app's
  graph to exercise the App Group files and the widget timeline. It does
  not need a second window or a brightness change. `QrPassUITests` checks
  that the real sheet opens, displays the demo code, refreshes and closes.
- Snapshots draw spinners with the still `StillSpinnerStyle`, since the system
  spinner keeps turning with animations off. A sheet's content does not inherit
  the style from its presenter, so a window test of a sheet sets it inside the
  sheet (`SheetScoresSnapshotTests`).
- The last line is `test.sh: ios[-only|-ui|-kn|-build] PASS|FAIL <secs>s <sha>`.
- Every test has an execution time allowance, so a hung test fails and the run
  goes on ([iOS test timeouts](#ios-test-timeouts)).
- Xcode prints a script phase's output only when the phase ends, so the log is
  silent while Gradle builds the Kotlin framework. With `--ci` the script says
  every 5 minutes of `build-for-testing` what the runner is doing
  (`test.sh: still building: load ..., swap ...` and the heaviest processes), so
  a build that stalls until the job's time limit shows where it stood. The
  time allowance above covers tests only, not the build.
- With `--ci` the script links the Kotlin framework with Gradle
  (`:shared:ios:linkDebugFrameworkIosSimulatorArm64`) before `xcodebuild` and
  stops the daemon. The runner has 7 GB and no swap: with that build running
  inside `xcodebuild`, next to the compilation of the Swift packages, the
  runner froze until the job's time limit. The script phase then finds the
  framework up to date, and Gradle's output is in the log as it goes.
  CI caps Xcode at two concurrent build operations. A clean build must
  produce one simulator `.xctestrun` for the app, even in the PR compile check.
  The embed phase in `iosApp/project.yml` can start another Gradle daemon,
  so the script stops Gradle again after compilation, before simulator boot.
- With `--ci` the script boots the simulator (`xcrun simctl bootstatus -b`)
  before `test-without-building`, so the first boot has its own lines in the
  log. It runs the `.xctestrun` directly instead of reopening the project
  and resolving Swift packages a second time during first boot. The same
  target filters and execution time limits apply. The tests' output also goes to
  `iosApp/build/test-results/<label>.log`; when it has not grown for
  5 minutes, the script prints `test.sh: no test output for 5 minutes` with
  the load, the swap, the heaviest processes and a call graph of the host app
  (`sample`). A host app that starts and never runs a test is silent for more
  than half an hour before XCTest gives up (`Timed out while preparing
  execution worker`), and the time allowance of a test does not cover it.

### iOS test timeouts

`scripts/ios/test.sh` runs `test-without-building` with `-test-timeouts-enabled YES` and one allowance as both the
default and the maximum, locally and in CI:

| Run | Allowance | Slowest test that passes |
|---|---|---|
| the default run and `--only` (`ITMOWidgetsTests`, `SnapshotTests`) | 2 minutes | about 9 s on a Mac, 15 s on the CI runner (window snapshots of sheets) |
| `ui` (`UITests`) | 10 minutes | about 2.5 minutes on the CI runner (`NotificationTapUITests`, `ScheduleUITests`) |

Xcode counts allowances in whole minutes. A test cannot raise its own `executionTimeAllowance` above the maximum.

A test that runs longer fails like this, and the run ends with `FAIL` and the test among the failures:

```text
Test Case '-[SnapshotTests.QrPassSheetSnapshotTests testEmpty]' exceeded execution time allowance of 2 minutes. The test may have hung; ...
Restarting after unexpected exit, crash, or test timeout; summary will include totals from previous launches.
```

Xcode kills the test host and starts a new one for the remaining tests, so one hang costs about three minutes, not
the run. (On a Mac with a Russian system language the message reads `2 минуты`.)

To investigate a hang:

- Xcode attaches a spindump of the whole simulator, taken when the allowance ran out, to the failed test in the result
  bundle (`iosApp/build/test-results/<label>.xcresult`; CI uploads it as the `ios-results` artifact on failure or when the job ran out of time). Export
  it with `xcrun xcresulttool export attachments --path <bundle> --output-path <dir>`; `<dir>/manifest.json` names
  the test of each `Spindump` file. In the spindump, find `Process: ITMOWidgets` (the host of the hosted tests) and its main
  thread: the test's frame and what it is blocked in (a lock, a `drawHierarchy`, a run loop that keeps turning).
- Look at the machine too: `uptime` and `ps -Ao pcpu,comm -r | head` during a run. A freshly booted simulator spends
  its first minute or two on its own daemons (wallpaper posters, search, data migration) with the load average far
  above the core count, while the first tests run.
- Re-run the class alone (`--only SnapshotTests/<Class>`) to tell a test that always hangs from one that hung once.

The test helpers wait only with a bound: `assertScreenAppearances` turns the run loop for a fixed `settle`.
For a cold system control in a sheet, pass `waitForSheet: true`, as in the alternative sign-in and bell tests.
The helper waits up to eight seconds for the presented controller to attach to a window before starting
the layout interval. A missing presentation fails the test. There is no image retry or change of tolerance.
The snapshot library gives up after 5 seconds with `Exceeded timeout of 5 seconds waiting for
snapshot`. A new wait in a test needs a timeout of its own as well (`wait(for:timeout:)`, `waitForExistence`).

### iOS snapshot appearances

A snapshot test records a view in the appearances it passes to `assertAppearances` or `assertScreenAppearances`
(`iosApp/Tests/SnapshotTests/Support/AssertAppearances.swift`), 375 pt wide:

| Appearance | What it checks | Which tests |
|---|---|---|
| `light` | the layout at Dynamic Type L in the light theme | every test |
| `dark` | the dark theme: contrast, surfaces, tints, the glass | the anchors and colour screens below |
| `light-ax1` | Dynamic Type AX1: wrapping, stacking, truncation | the ones that opt in |
| `dark-ax1` | both at once | the widgets' first state of each kind and `SampleSnapshotTests` |

- Light only is the default, so a new test costs one capture. A test opts in with a named list: `.themed` (light and
  dark), `.largeText` (light at L and AX1), `.themedLargeText` (both) or `.all` (all four).
- Dark belongs to the anchors, the screens that show the theme's colours, and to screens whose point is colour:
  - anchors: `TodaySnapshotTests` (every state), `ScheduleSnapshotTests` (the feed, and the lesson sheet as the
    bottom sheet; not the month and friend sheets), `QrPassSheetSnapshotTests`, `SocialSnapshotTests` (the Профиль
    tab only) and `WidgetSnapshotTests` (every widget: the theme is the point of a widget);
  - colour: `AppearanceSnapshotTests` (the theme picker), `SpoilerCropSnapshotTests` (dark only, as the system's
    photo editors are), `RecordbookSnapshotTests.testSemester` and `RecordbookSubjectSnapshotTests.testScoresFromBars`
    (the points meters, the sport ring and the grade scale in their tones);
  - the kit: `KitSnapshotTests` (the tones, the glass and prominent buttons), `DesignSystemSnapshotTests.testError`
    and `testProgressButton`, since the one regression only dark showed was a kit button's label (below).
- Opt in to AX1 when a layout reacts to the text size: settings rows and forms, rows with long names or values,
  sheets whose text wraps, buttons that stack. A screen stays at L when an anchor already shows its components at
  AX1: the shell's tab roots and sheet heights (`TodaySnapshotTests`, `ScheduleSnapshotTests`,
  `QrPassSheetSnapshotTests`), the kit's timeline, the unavailable view of empty and error states
  (`DesignSystemSnapshotTests`).
- There is no dark AX1 outside the widgets and the harness proof: the AX1 layout is the same in both themes, and dark
  is checked at L.
- Why: from October to December 2026, 99 commits re-recorded iOS baselines. One changed dark baselines for a reason
  light did not show, the label of the prominent button in the error and empty states of the dark theme (#400); the
  other dark-only re-records were pixel for pixel the same. AX1 changed without L in the recordbook rows (#467), the
  pass sheet (#631), the next-lesson widget and the room bookings (#766); those captures keep AX1. A dark AX1 baseline
  never changed without its light AX1 or dark twin.
- As of December 2026: 689 baselines (426 `light`, 155 `dark`, 95 `light-ax1`, 13 `dark-ax1`), 107 MB; 222 of them
  are the widgets'. Before this rule, 1080 (426, 401, 133, 120), 177 MB.
- Time on one Mac (one run each): the `SnapshotTests` target took 21.4 min before and 11.7 min after, the whole
  test step of a local `scripts/ios/test.sh` 23.8 min before and 13.3 min after.
- The `ios tests` CI job on `master` took about 50 minutes before this rule (49 min 47 s and 51 min 27 s in two
  runs) and 36 min 33 s in the first run after it; of that, the `test.sh --ci` step took 47 min before and 34 min
  after.

## Baseline profiles

Release and `minifiedSmoke` builds ship the committed baseline and startup profiles from
`app/src/main/generated/baselineProfiles/`, so ART compiles the tab roots, the shell and startup ahead of time
(`androidx.profileinstaller` covers sideloaded APKs at the next background dexopt). `:baselineprofile` drives the demo
session with UiAutomator (`DemoJourneys.kt`: the logo taps, every tab, the pass sheet, `Друзья` pushed and popped),
finding the shell by the test tags `ShellHost` exposes as resource ids. Regenerate after a change to the shell, a tab
root or startup, on an emulator with API 33 or later, and commit both files (only the github flavour runs; `main`
serves `play` too):

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew :app:generateBaselineProfile \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=BaselineProfile
```

No CI job generates or checks the profiles: regenerate them before every release ([release](release.md), Android
build). Judge smoothness on a release or `minifiedSmoke` build, never on a debug build.

## CI

All workflows are in `.github/workflows/` and need no secrets. None is a
required check. A PR runs only what is fast and catches most breakage; the
emulator, release and Kotlin/Native suites run nightly on `master` instead.
`scripts/ci-plan.sh` decides from the changed paths what `ci.yml` runs
(`scripts/ci-plan.sh --self-test` lists the cases); Markdown outside a `src/`
folder, such as a module README, runs nothing. The macOS jobs share one setup,
`.github/actions/ios-setup` (the pinned Xcode and XcodeGen, JDK, Gradle,
`~/.konan`).

Every CI job resolves Maven Central through Google's mirror first: both setup
actions copy `.github/gradle/maven-central-mirror.init.gradle.kts` into the
Gradle home, and it puts the mirror before `mavenCentral()` and before the
Gradle Plugin Portal (which redirects to Maven Central for what it does not
host) in every build. An artifact the mirror lacks still comes from where it
lives. A cached miss for a newly published version can keep Gradle on Maven
Central even after the mirror catches up. If Central rate-limits the Android
setup dry run (HTTP 429), one of the existing retries uses
`--refresh-dependencies` to check the mirror again. No tests are retried.
Local builds are not affected.

| Workflow | When | What |
|---|---|---|
| `ci.yml` | every PR into `master` | When an Android input changed: `app` (`:app:testGithubDebugUnitTest`, Konsist, the build-logic tests, the androidTest compile, `:app:assembleGithubDebug`) and `unit-shared` (the shared host tests); the screenshot tests of the changed modules (all of them in 3 shards when `designsystem`, `core`, `testing` or the build changed); `verifyIosKlibs` (the iOS main and test klibs). When an iOS input changed (`iosApp/`, `scripts/ios/`, an iOS source set, the build): `ios build` (`scripts/ios/test.sh --ci build`: checks, xcodegen, build-for-testing, no tests). `verify.sh checks` runs on every PR, docs-only included |
| `ci.yml` | pushes to `master` | `verifyFull` (`app`, `unit-shared`, `lint-github`, `lint-play`), every screenshot module in 3 shards, and `ios tests` (`scripts/ios/test.sh --ci`: the unit and snapshot tests) when an iOS input or any `shared/` module changed; these runs write the build caches PRs read. A newer push cancels an older run; the diff base is the last successful `master` run |
| `ci.yml` | on demand: `gh workflow run ci.yml --ref <branch>` | Everything, as if every path changed, iOS with all its tests |
| `nightly.yml` | nightly on `master`; on demand | `platform`: the platform list on a Gradle Managed Device. `ui`: `verify.sh ui all` in 6 shards on an emulator without a cutout, `ShellSuite` in 2 shards with a tall cutout. `ship`: release checks without the key (`scripts/ship-check.sh` stages version, unsigned release builds with `check-play-policy.sh`, the upgrade from v2.2 and the shrunk builds on an emulator). `ios-kn`: `test.sh --ci kn` (every module with an iOS target). Advisory, never failing the run: `build-health` (the `buildHealth` report) and, on Sundays, `ios-ui` (all `UITests`) |
| `dist.yml` | on demand; published releases | Builds without the key ([building](building.md)): the self-signed `githubRelease` APK (on demand only) and `archive.sh --unsigned`, whose `.ipa` a release gets attached |

- **The full suite on a branch.** For a risky PR (build changes, the shell,
  navigation, release or CI scripts) run `gh workflow run ci.yml --ref <branch>`
  for the full `ci.yml`, and the slow suites with
  `gh workflow run nightly.yml --ref <branch> -f suites="ui ship"` (suites:
  `platform`, `ui`, `ship`, `ios-kn`, `build-health`, `ios-ui`,
  or `all`, the default).
- **iOS snapshots.** A PR only builds the iOS app; the snapshot tests run on
  `master`, so a snapshot regression shows up there. To check a PR's snapshots,
  run `scripts/ios/test.sh` locally or dispatch `ci.yml` on the branch.
- **Nightly runs.** A scheduled night is skipped when the previous scheduled
  run already tested the same `master` head (`ios-ui` still runs on Sundays).
  A failed night is reported only by GitHub's own "run failed" notification;
  fix it before the next release.
- **Forks.** Pushes and scheduled runs build nothing outside
  `alllexey-dev/ITMO.Widgets`, so a fork's sync with upstream costs it no
  minutes; manual runs and the fork's own PRs run as upstream.
- **A newer push cancels** the older `ci.yml` run of the same ref, on `master`
  too; the next `master` run diffs against the last successful one, so nothing
  goes untested.

On failure the jobs upload test reports, screenshot diffs or the `.xcresult`
as artifacts. Each nightly `ui` shard uploads `ui-<config>-<shard>-a<attempt>`
with the full device logcat, the Gradle log and the `ui-report` lines, the
instrumentation results and reports, and Espresso's screenshot of a failed
view action (`view-op-error-<n>.png` under
`app/build/outputs/connected_android_test_additional_output/`).

## Known flaky areas

- **Instrumented order.** One run is one app process, so session state outlives
  a test class. A class that fails in a full run is re-run alone before the
  change is blamed; `ui-report.py` names which run failed.
- **iOS CI memory.** The macOS runner has 7 GB and the Kotlin/Native
  link peaks near it; Gradle runs one worker there. An out-of-memory kill
  looks like a crashed `xcodebuild`.
- **Screenshot tolerance.** A curved edge or text that anti-aliases differently
  between macOS and Linux can exceed the tolerance after a font or Compose
  update; re-record on a Mac and check the diff.
- **Sheets and dialogs.** A sheet (`ModalBottomSheet`) or a dialog is a window
  of its own, added and focused a moment after `ShellProbe` names it, and again
  after a recreation. Espresso's default root picked in that moment is the
  activity's window, which never gets the focus back: the action fails with
  `RootViewWithoutFocusException` after 10 s. Act on a sheet through its root,
  `onView(isRoot()).inRoot(isDialog())`, which waits for its window and focus
  (`MainActivityDeepLinkTest.closePass`).
- **Network in tests.** The instrumented runner (`OfflineHostsTestRunner`)
  makes the real ITMO and Backend hosts fail at once; a test that hangs on the
  network is a bug in the test.
