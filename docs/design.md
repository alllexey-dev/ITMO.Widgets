# Design guide

One visual language across the application, grown from the screens the user
already likes: the schedule and the sport cards. Quiet surfaces, compact layout,
clear hierarchy, small meaningful accents. This is the contract for every
screen. Android screens are Compose (in each feature's `androidMain`): they take
every value from `ItmoTheme` in `:shared:designsystem` ([Tokens](#tokens)) and
their parts from its kits ([Shared components](#shared-components),
[The M3 Expressive kit](#the-m3-expressive-kit)) inside the [shell](#shell). iOS
draws its own SwiftUI screens on the same tokens ([iOS app](ios.md#design-system)).
Views remain only where the system or a library draws ([System surfaces](#system-surfaces)).

## Principle

**One visual language, not identical screens.**

- Information over decoration. Colour, size and motion explain meaning.
- A compact card has one focus object and secondary context.
- Hierarchy comes from surfaces, typography and spacing, not shadows.
- Never stack a filled surface, a coloured stroke, a large status, a badge and a
  decorative progress on one element.
- A look change goes through the tokens and the kit, not screen by screen
  ([ADR 0021](adr/0021-m3-expressive-order.md)).

## Tokens

`ItmoTheme` (`shared/designsystem`, package `dev.alllexey.itmowidgets.designsystem`)
is the one source of design values for Compose: `colorScheme`, `extendedColors`
(lesson types, recordbook, sport, teacher levels, the kit's `success` and
`warning` roles), `shapes`, `spacing`, `typography` with `emphasizedTypography`,
and `motion`. The schema has the Material 3 Expressive shape from the start, so
component APIs do not change when the values do. The values themselves are in
the code and in the export below.

- Components and screens read tokens only through `ItmoTheme.*`. No raw colour,
  `.dp` spacing or font size outside `shared/designsystem`; experimental and
  expressive Material APIs only inside it, behind `Itmo*` wrappers.
- The type scale is pinned to MDC 1.13's `TextAppearance.Material3.*` values, so a
  material3 bump cannot change a screen's text. Components move on
  `MotionScheme.standard()`; `MotionScheme.expressive()` only for heroes
  (`ItmoTheme.heroMotionScheme`).
- `cardSummary` is 28 dp like `cardHero` while the PE sport card is its page's
  hero; if it stops being the hero it becomes 20 dp.
- `ItmoTheme(expressive = true)` is the default: the expressive variants of
  [Expressive components](#expressive-components) are on for every screen.
- Reduced motion: `rememberReducedMotion()` is true when the system animator
  duration scale is 0; a kit animation then shows its end state at once.
- Equality with the Android resources the widgets and system surfaces use is
  tested: `DesignTokensParityTest` (`:app`) keeps extended colours, spacing and
  shapes equal to `res/values` except its listed divergences, `ThemeParityTest`
  the dynamic and seeded schemes and the M3 baseline the widgets keep on API
  26-30, and `TypographyParityTest` the type scale.
- `shared/designsystem/tokens/itmo-tokens.json` exports the tokens (schemes by
  role, extended colours with their derivation rules, shapes, spacing, type,
  motion; `schemaVersion` grows with a breaking change). The iOS client reads it
  instead of copying values. It is generated, never edited or merged by hand:
  after a token change or a rebase run
  `./gradlew :shared:designsystem:exportDesignTokens`;
  `DesignTokensExportTest` fails while it is stale.

## Colour and surfaces

Material 3 colour roles, named here by their `ItmoTheme.colorScheme` token. On
Android 12+ the screens take the wallpaper's dynamic scheme, the same values the
View theme (`Theme.Material3.DynamicColors.DayNight`) gives the remaining Views.
Below Android 12 the screens take the brand static scheme while the widgets keep
the M3 baseline `#6750A4`; the window background follows the brand scheme there
(`theme_static_background`), so no seam shows behind the status bar. Every
screen must work in light, dark and dynamic palettes; never assume the
wallpaper.

The user picks the colours on `Оформление` ([settings](settings.md#appearance)),
stored as one `ThemeSpec` (accent, custom colour, palette style, contrast,
black background, light or dark mode). `resolveColorScheme(spec, dark, wallpaper)` in
`designsystem/theme/ThemeSchemes.kt` is the one way from it to a scheme:
`ItmoTheme` without a `colorSource` reads `AppColorSource.current`, which the
Android app feeds from `AppearancePreferences.observeTheme()` at start. The
widgets take the same roles from core's `ThemeSpec.widgetPalette()` (the seeds
live in `core/settings/ThemeSeeds.kt`), which builds the scheme without
Compose; Android's `widgetPalette(context)` keeps the wallpaper's own scheme
where the app does ([widgets](features/widgets.md#theme-colours)).

`ThemeSpec.mode` (`Системная`, `Светлая`, `Тёмная`) is not part of the scheme:
it decides `dark`. Android applies it as AppCompat's night mode in
`ItmoWidgetsApplication` (read before the first activity starts, then followed),
so the activity's configuration carries it: `isSystemInDarkTheme()`, the
default of `ItmoTheme(dark = ...)`, the Views, the system bars and the WebViews
all read it; a change recreates the activities. iOS sets `preferredColorScheme`
on `ShellView`. Never read the phone's own mode for an app screen. Full-colour
widgets and their [previews](features/widgets.md#previews) use the app's mode
with `Виджеты в цвет темы` on, and the system's mode with it off.

- The seed: `Как обои` the wallpaper's (`system_accent1_500`, the brand blue
  without one), `Фирменный` the brand blue `#4984E2`, `Свой цвет` the user's,
  and six presets around the brand blue (`ThemeSeeds.kt`). TonalSpot keeps only
  a seed's hue, so no grey preset is offered; `Монохром` is the grey look.
- The scheme: MaterialKolor's `dynamicColorScheme` from the seed with the
  style's `PaletteStyle` and the contrast level, 2021 spec. `Спокойная` at
  `Обычный` is the brand scheme's recipe; `Как обои` at `Спокойная` and
  `Обычный` is the system's dynamic scheme unchanged, any other style or
  contrast rebuilds it from the wallpaper's seed.
- `Чёрный фон` sets `background`, `surface`, `surfaceDim` and
  `surfaceContainerLowest` to black in the dark scheme only; the containers
  keep their tones, so cards stay apart from the page.

Every style and contrast keeps `onSurface` on `surface` at 4.5:1 or more (7:1
at `Высокий`) and the on-primary pairs at 3:1 or more (`ThemeSchemesTest`).
The View screens that remain, the QR tile, notifications and the launcher
icon keep their colours (a themed launcher icon is the launcher's own).
`AccentSamplesPreview`, `ThemeStylesPreview` and `ThemeContrastPreview` show a
sample screen across seeds, styles and contrasts.

| Role | Rule |
|---|---|
| Screen background | `surface`; never override the window background with a fixed colour |
| Ordinary card | `surfaceContainerLow`, elevation 0 dp |
| Nested neutral panel | a surface-container level such as `surfaceContainerHighest` |
| Primary text | `onSurface` |
| Metadata and decorative icons | `onSurfaceVariant` |
| Action, current item, small accent | `primary` |
| Selected contextual surface | `secondaryContainer` with `onSecondaryContainer` |
| Quiet stroke and divider | `outlineVariant` |

`on…Container` colours are used only on their container. Do not fill large
cards with `primary` to make them prominent; the user rejects heavy tonal
fills. Lesson types, grades, sport statuses and ring sectors are domain
semantics with their own deliberate light and dark values and contrast checks;
a status is also readable by text or icon, never by colour alone.

The tone of a teacher's AI summary is such a stable colour of meaning:
`teacher_level_*` from red to green (`very_negative`, `negative`, `mixed`,
`positive`, `very_positive`), only harmonized towards the primary colour (`teacherLevel*` in
`ItmoTheme.extendedColors`, drawn by the kit's `ToneDot`), so every palette
keeps five distinct tones. The dot is decorative; its row says the tone in
words.

## Geometry and the card family

The grid is 4 dp; the margins, gaps and paddings are `ItmoTheme.spacing`, cards
have elevation 0 dp. Compactness never shrinks the 48 x 48 dp touch target.

The card family below names the variants the docs and the kit's KDoc refer to;
their shapes are `ItmoTheme.shapes` tokens.

| Variant | Shape | Use |
|---|---|---|
| `Card.Content` | `cardContent` 20 dp, `surfaceContainerLow`, no stroke | Subject, control and user rows |
| `Card.Content.Outlined` | 20 dp, 1 dp `outlineVariant` | Sport lesson and booking cards, debug cards |
| `Card.Content.Tonal` | 20 dp, `surfaceContainerLow`, no stroke | The AI summary of a teacher's reviews above the reviews |
| `Card.CompactSummary` | `cardContent` 20 dp | The recordbook summary row |
| `Card.Summary` | `cardSummary` 28 dp, 20 dp padding | The sport score card of `Моё` and the formula of `Откуда баллы` (`ScoreCard`, `ItmoCard(hero = true)`) |
| `Card.Hero` | `cardHero` 28 dp, `surfaceContainer`, no stroke | The subject result, above the page's connected groups |
| `Card.ScheduleDay` | `scheduleDay` 16 dp, 16 dp between days | A day of lessons with its timeline (`ScheduleDayCard`) |

### Connected groups

A list section of a contextual page (the subject page, the links sheet) is a
heading over one connected group, not a card per row and not rows on the bare
background:

- The heading (the kit's `SectionHeader`): `titleMedium` in `onSurface`, 4 dp
  in from the group's edge, 8 dp above on top of the list's own spacing, an
  optional neutral count at the end; a heading for TalkBack.
- The rows: one surface, `surfaceContainerLow` (the surface of schedule days;
  `surfaceContainerHigh` inside a sheet, which is itself `surfaceContainerLow`),
  2 dp apart; the first and the last row round 20 dp outside, every corner
  between rows is 4 dp (the `ItmoTheme.shapes` group tokens).
  `Modifier.connectedGroupItem(position, surface)` draws a row by its
  `GroupPosition` (single, first, middle, last) on its `GroupSurface` and clips
  it, so a `clickable` after it ripples in the same shape. A row is at least
  56 dp high with 16 dp of content padding.
- A group right after another group without a heading keeps 12 dp to it.
- Own and others' items share the row style; an own one is told by a small
  `моя` badge (`secondaryContainer`), never by a different surface or
  outline. Others' links and reviews carry the one vote pill, like and dislike
  thumbs around the score (`VotePill`: a 32 dp pill inside 48 dp targets).
- Captions put a second fact on a second line or join facts with a comma; no
  « · ». The last row that leads further (`Все ссылки, N`, `Все пары, N`,
  `Добавить ссылку`) is the kit's `GroupActionRow` or, on the redesigned
  screens, a `ListRow` with a chevron.

Chips, date tiles and avatars have their own geometry. Vertical padding is
symmetric; height grows with content and font scale. Clipped text is fixed
through constraints, wrapping, font metrics and insets, never with a fixed height.

## Typography and content

- Card title `titleMedium`; time as the scanning anchor `titleSmall`; metadata
  `bodySmall`/`bodyMedium`. Settings rows keep `bodyLarge` titles and
  `bodyMedium` descriptions.
- A small set of Material roles; not every label is bold.
- Long titles wrap; secondary metadata may be shortened when the full value is
  in the details; an important status is never shortened into ambiguity.
- User-visible strings live in the owning module's `composeResources/values/strings_<file>.xml`, with
  English in the matching `values-en/` catalog. Shared text goes in `:shared:core`. Use the same key and
  positional arguments in both languages. Remote names are trimmed at the mapper.
- Copy is short and says what the user needs, not how the app works: no
  instructions for standard gestures (pull to refresh, tap), no descriptions or
  footers that repeat the title, no internals (matching rules, token handling,
  sync mechanics) outside the consent and privacy screens.
- A text about a person takes the form of their gender: `Gender.form(masculine, feminine)` picks the key, the
  feminine one is the same key with `_female` (`notification_friend_accepted_female`, «приняла вашу заявку»). Backend
  gives the gender in `UserData` (`UserSummary.gender`); without it the masculine form stays. A text that can be
  phrased without a gendered word is phrased so, and needs no second key.
- Fixed names: the university site is `My ITMO`; the project server and its
  settings page are `Сервер ITMO.Widgets` (not "сервисы").
- Grade codes are contiguous: `2FX`, `3E`, `3D`. Short status plus number pairs
  do not wrap into ambiguous lines. One number is not repeated in neighbouring views.

## Icons, actions and selection

- Official Material Symbols Rounded, one family (weight 400, optical size 24,
  FILL 0), named after the symbol (`ic_calendar_add`). One meaning, one symbol.
  No emoji or text glyphs.
- A 960 viewport drawn at 24 dp: `<group android:translateY="960">`, fill
  `#FF000000`, no `android:tint` or theme colour in the drawable; the tint is
  set at the use site, through semantic attributes or `ItmoTheme` roles;
  teacher and location icons are neutral.
- The registry is `docs/design/icons.tsv` (`id`, `symbol`, `fill`, `kind`,
  `sf_symbol`, `note`), and `scripts/icons-fetch.py` writes the icons; never
  draw a Material Symbol by hand. Kinds: `shared` (fetched by the script),
  `custom` (drawn by hand, own glyph and fills) and `android` (system-tinted
  masks of shortcuts, notifications and the tile, exempt from the format);
  `sf_symbol` names the iOS SF Symbol, or with `custom.` a symbol image of
  `Brands.xcassets`. Code names an icon with `AppIcon`.
- FILL 1 only for a selected or active state (the selected navigation tab).
- A button may look smaller than 48 dp through insets; its touch area stays 48 dp.
- Filled button for the strong primary action, tonal (`TonalButton`, the
  primary family) for an ordinary prominent action, outlined or text for
  secondary and contextual ones. An action that deletes, cancels or signs out is
  outlined in the error colour (`ProgressButtonStyle.Danger`). At the foot of a
  form the strong action stands last.
- Every actionable icon has a localized `contentDescription`; decorative ones `@null`.
- Selection is shown by a check or a container surface plus `selected` or
  `checkable` state for TalkBack, and the whole row is the target. A closed or
  private row never looks selectable.
- The bottom navigation is M3E's `ShortNavigationBar` with a label on every tab;
  a long label ellipsizes instead of overlapping its neighbours. Tab roots have
  the root header ([Shell](#shell)); pushed screens use `ItmoDetailScreen`
  (back, the title and its subtitle). `AppTopBar` stays only on the WebView
  screens with a close button (the ITMO websites browser, the web sign-in).

## Refresh and loading

| Screen | Contract |
|---|---|
| Every screen with pull-to-refresh | The kit's `AppRefreshBox`: the contained expressive loading indicator ([Expressive components](#expressive-components)) |
| ITMO.ID web sign-in | Explicit exception: the WebView slot's `SwipeRefreshLayout` with the library default indicator. The window follows the app theme (light or dark); only the ITMO.ID page inside it is light |

- First load without any cache: the kit's `Skeleton` (`SkeletonStyle.List` or
  `.Cards`) in the bounded content area that the content will take, pulsing
  between 55 % and full opacity every 1.2 s and static when the system has
  animations off; no flash of an empty state before it. A screen that has a
  cached answer never shows it: the cache renders in the first frame and the
  refresh reports through the pull-to-refresh indicator over the content.
- Refresh: existing data and scroll position stay. Only a refresh the user asked
  for (pull-to-refresh, `Повторить`) shows the indicator; the automatic refresh
  on entry, on resume, after a period change or the BARS switch is silent and
  the new data simply replaces the old. A skeleton is therefore never followed
  by an indicator. The schedule keeps its loaded range including
  pagination and replaces it with one snapshot; an error keeps the old data.
- A value on screen that a slower source is about to replace (My ITMO's points
  while the first BARS answer of the period runs) pulses like the skeleton in
  place (`LoadingPulse`, iOS `itmoLoadingPulse`) and keeps its geometry, so the
  answer changes the number without moving anything.
- Card actions show local progress inside their button without changing its
  geometry and ignore a second tap.
- Score rings and capacity bars are not loading indicators.
- Settings root and offline pages render persisted values immediately; only the
  privacy page has a network state, visible at least 300 ms. Settings QR previews open
  ready or with an error, never with an intermediate spinner.

## Empty, error and feedback states

One family with two sizes: a full state in the content area (64 dp icon) and a
compact one inside a section (56 dp icon), each with optional icon, title,
description and optional action: the kit's `ContentState` and
`ContentStateLoading` (`ContentStateSize.Full` and `.Compact`).

- Loading, content, empty and error occupy the same bounded area.
- Empty has an icon and a title, an error the error icon; a description only when the reason or the next step is
  not obvious from it. An error is never shown as
  "nothing found"; an unknown value is never shown as zero.
- Retry is a tonal action; a primary action leading out of an empty screen may be
  filled; a text button is fine in a compact secondary message.
- A refresh error with data on screen keeps the data and shows a snackbar with
  retry. Toasts are not used for recoverable errors.
- Snackbars go through the kit's `ItmoSnackbarHost`: 2 s for a plain confirmation, 5 s with an action,
  whatever the call asks; an indefinite one waits for its answer.
- One state drives the whole area, so list and placeholder switch in one frame;
  no message under the previous list on an intermediate frame.

## Screen behaviour

- Five bottom tabs, pushed screens above them ([Shell](#shell)).
  Ordinary state changes do not recreate the screen or lose scroll position.
  Root selection or reselection closes every pushed screen, sheet and dialog.
- Motion explains a change and honours the system animator scale (scale 0
  shows the end state at once). Components move with springs from
  `MotionScheme.standard()` (`ItmoTheme.motion.scheme`), hero moments with
  `ItmoTheme.heroMotionScheme`; the few fixed durations come from
  `ItmoTheme.motion`. A colour that appears or
  disappears fades its own alpha; never animate a colour to or from
  `Color.Transparent`, which is transparent black and greys the colour half
  way. Do not animate unchanged text or flash the screen on refresh. `Моё` and
  `Запись` of sport switch by their `SegmentedChoice` and by a swipe (a
  `HorizontalPager`); the sport week strip pages by weeks.
- Past schedule days fade their card content once to 0.72 (`ScheduleDayCard`);
  today and future days 1.0; inner lesson rows get no second alpha layer.
- Schedule timeline markers: a hollow neutral circle for a lesson not yet
  started, a filled dot for a past one, a circle with an inner dot in
  `primary` for the next official lesson in the loaded range, a filled accent
  marker for the lesson in progress. Markers are 12 dp in a 14 dp stable area and
  cover the line with the day surface. Auto-sign rows use the same row and a
  short text note, not a separate card style. States recompute on return and at
  the minute boundary without network or scroll reset.
- On Android, the segmented sport score ring keeps a constant angular gap between attendance and bonus,
  a visible minimum for every non-zero sector and identical geometry on the first and later frames.
  The sport tab and recordbook show a closed ring in the success colour at 100 credited points or more.
- The friend picker is modal: recent chips, bounded search, the whole row as the
  target, explicit confirmation. Selection is a `secondaryContainer` row
  surface; a closed schedule shows a lock and leads to the profile.
- Settings and the profile use quiet group cards with stable row updates.
- Widgets and the QR pass keep their own launcher-adapted palette and readability
  rules; sign-in branding is a separate exception.
- Сегодня has no hero: the day is one rail, the lessons that are over folded into one line each, the rest as the
  timeline with tomorrow as its last line, then `Нужно сделать` and `Дни рождения`, each only when there is
  something ([Сегодня](features/home.md#сегодня)). A lesson's button sits in its row and only while it matters. The
  lesson in progress sits on a light `primary` tint, with `ещё 41 мин` beside a bar in place of the `идёт` pill. A list under the `Пропуск` button ends with
  `ItmoTheme.spacing.fabClearance` of bottom content padding, one under a stack
  of FABs (the schedule) with `fabStackClearance`, so its last item scrolls
  clear of them. The university's websites are behind the `Сервисы ИТМО` row of Профиль.

### Tab switching and Back

Android only; iOS has its native tab bar and `NavigationStack`s ([iOS app](ios.md#design-system)).

1. The five bottom tabs switch by a tap on the bar only. There is no swipe
   between tabs on either platform; horizontal content in a screen (the sport
   pager, chip rows) scrolls or pages inside the screen.
2. A tab switch is an M3 fade through: the old root fades out in 90 ms, the new
   one fades in over 210 ms after it, growing from 92 % (`ShellMotion`). Each
   tab keeps its scroll, saveable state and view models across switches.
3. A pushed screen comes and goes on the shared X axis: both screens move a
   tenth of the width and fade through, on the standard scheme's spatial spring.
   It covers the bar, which stays in place under it.
4. Back on a pushed screen is Material's back preview (`ShellBack`, as MDC's
   main container draws it): under the finger the top screen shrinks to 90 %,
   moves towards the far side and rounds its corners to 28 dp over the already
   composed screen under it. On release it dissolves from where the finger left
   it (300 ms, 5 % smaller), whatever the progress, so a fling never ends in a
   blink; nothing fades while the finger is down. Back on another tab's root has
   no preview and fades through to Сегодня; Back on Сегодня's root leaves the
   app with the system's back-to-home animation.
5. Sheets and dialogs are their own windows with the system's predictive Back.
6. System gestures win: no gesture exclusion, the back edges stay the system's
   (`GestureRulesTest` in `konsist/`).
7. Entry points land on screens: widgets, links, notifications and shortcuts
   open a route with its tab, never a page index.
8. The system animator scale applies: with animations off every switch is
   instant.

## Shared components

Compose screens build from the kit in `shared/designsystem`
(`designsystem/components/`): stateless components over primitives (state and
callbacks in; text, icons and formatted dates as parameters; no feature or
`core` domain types, no network or clock), each with previews (synthetic data,
long Russian names, only in `@Preview` functions and `designsystem/preview/`)
and baselines in the three phone appearances under
`shared/designsystem/screenshots/`. A screen uses the kit and grows it instead of
drawing its own variant.

| Component | Use |
|---|---|
| `AppTopBar`, `AppTopBarAction` | The WebView screens with a close button (the ITMO websites browser, the web sign-in): close, a title of up to two lines (one over an optional one-line subtitle, the page's host), trailing actions; every other pushed screen is `ItmoDetailScreen` |
| `ItmoNavigationBar`, `ItmoNavigationBarItem` | Root tabs: M3E's `ShortNavigationBar`, a label on every tab, the FILL 1 icon on the selected one; `compact` (a short window) 48 dp with the icons alone, each read with its label |
| `ItmoNavigationRail`, `ItmoNavigationRailItem` | Root tabs on an expanded window (ADR 0045): M3E's collapsed `WideNavigationRail` on `surface`, the items centred along it, labelled as on the bar |
| `ContentState`, `ContentStateLoading` | Full and compact loading, empty and error states with an optional action |
| `Skeleton` | First load without a cache: `List` for rows with an avatar or an icon, `Cards` for the rest; `padding = 0.dp` where the caller already pads its content |
| `LoadingPulse` | A shown value that a slower source is about to replace |
| `AppRefreshBox` | Pull-to-refresh that the user asked for |
| `ProgressButton` | A button with its own progress, same size, second tap ignored |
| `ItmoSwitch` | The shared switch for rows, permissions and standalone controls. The checked thumb uses a contrasting primary check. With no callback the row carries the toggle. |
| `ItmoActivityIndicator` | A small inline wait that must not change its slot (a switch's slot, a row) |
| `ButtonRow` | Two buttons side by side in equal halves, stacked at full width when a label does not fit its half |
| `Pill` | The `моя` badge, a count, a status in its tone over a 12 % wash; a neutral one keeps the full pill shape. The app's own statuses are lower-case (`моя`, `бета`, `на модерации`), a server's status is shown as the server wrote it |
| `ToneDot` | The review tone dot, an empty slot until the tone arrives |
| `Avatar` | A photo from the given URL through the host's image loader, initials otherwise: surname and given name by `personInitials`, from ITMO.ID's name parts when the caller passes `initials`; M3 Expressive's nine-sided cookie with the expressive switch, a circle otherwise |
| `Modifier.connectedGroupItem`, `GroupPosition`, `GroupSurface` | A row of a connected group, drawn by its position, on a screen or in a sheet |
| `GroupActionRow` | The last row of a group that leads further |
| `LinkRow`, `VotePill` | A link with its own badge; the one vote pill of links and reviews: like and dislike thumbs around the score, the own vote filled and in `primary`, only the score when voting is not allowed |
| `DetailsHeader` | The head of every details sheet |
| `SheetScaffold`, `SheetHandle` | A bottom sheet body: handle, header (the title centred on the line of the close button), one bounded content area (288 dp minimum where states switch), footer; `SheetClose(back = true)` draws a back arrow for a step inside the sheet |
| `ConfirmDialog`, `ChoiceDialog`, `MultiChoiceDialog`, `ReportDialog` | A confirmation (`danger` puts the confirming action in the error colour: deleting, signing out, cancelling), a single choice, several choices with `Готово`, reporting a review or a link |
| `InfoDialog` | A message with one button |
| `ItmoMenu`, `ItmoMenuGroup`, `ItmoMenuItem` | The one Android menu anchored to its parent, for actions and pickers: groups with separators and an optional label, two-line items with supporting text and Material's 12 dp around them, the current choice checked, destructive items in the error colour; no screen draws `DropdownMenu` itself |
| `ScoreRing` | The sport score ring |
| `GradeScale` | A 0-100 bar with grade ticks |
| `TimelineMarker`, `TimelineLine` | The schedule timeline |
| `StepsIndicator` | Progress dots of a flow |

Experimental and expressive Material components reach screens only through
`Itmo*` wrappers in `shared/designsystem` (`designsystem/components/expressive/`),
so a material3 line switch stays in the module. `ItmoTheme(expressive)` is the
one switch; heroes read `ItmoTheme.heroMotionScheme`. Where each is used:
[Expressive components](#expressive-components).

| Wrapper | Use |
|---|---|
| `ItmoLoadingIndicator` | A wait shorter than about 5 s outside a button; `contained` in pull-to-refresh |
| `ItmoButtonGroup` | A single choice of two to four short options with a selection required; under expressive the kit's `SegmentedChoice` |
| `ItmoWavyProgress` | Determinate progress of a hero only, linear or circular |
| `ItmoMarkTile`, `ItmoMark` | The app mark's tile on the sign-in screen, the twelve-sided cookie; the mark drawn on it |
| `ServicesConsentSheet`, `StoredDataGroup` | The consent before connecting to ITMO.Widgets and the list of what the server keeps (`ServicesStoredData`), shared by «Сервер ITMO.Widgets» and the first-run flow |
| `ItmoSplitButton` | A primary action with a menu of its variants |
| `ItmoFabMenu` | A FAB that opens a menu of actions above it |
| `ItmoFloatingToolbar` | More than two icon actions floating over the content, never docked with the navigation bar |

Sheets and dialogs are overlay scenes of the Navigation 3 shell that render a
`SheetScaffold` body. Shared helpers that are not
drawing (texts, formatters) belong to `:shared:core`; screen-specific parts to
the feature's `ui/`. Extract only rules that genuinely repeat; do not build a
universal renderer.

## Shell

The Android shell (`app/shell/`, [architecture](architecture.md#navigation)) is the frame every screen sits in.

- Five tabs in this order, close to My ITMO: Зачётка, Расписание, Сегодня (the centre and the start tab), Спорт,
  Профиль (`AppTab`, which also names each tab's label key and its outlined and FILL 1 icons: `book_2`,
  `calendar_month`, `today`, `sprint`, `person`). The bar is `ItmoNavigationBar` (M3E `ShortNavigationBar`) with
  labels.
- On an expanded window that is not of a compact height (an unfolded book-style foldable, a tablet; never a phone
  in landscape) the tabs are on a rail at the start side instead: `ItmoNavigationRail` (M3E's collapsed
  `WideNavigationRail` on `surface`), the same labels and icons, centred along it. The roots sit beside it at the full
  height; the demo banner is at the bottom of their column. The shell provides the window's size classes as
  `LocalWindowLayout` ([ADR 0045](adr/0045-adaptive-layout.md)); the content is capped ([Wide windows](#wide-windows)).
- Every tab root has the root header (`ItmoRootScreen`, `app/shell/entries/TabRootFrames.kt`), one line: the title (`titleLarge`) and its subtitle (`bodyMedium`) on one baseline on the
  left, the actions in the same row, centred on the title block; 56 dp. When the subtitle does not fit next to the
  title (a narrow window, a large font) it goes under it; the title never truncates, the header grows instead. It is
  static: it never collapses, the content scrolls under it (except on a short window, [Short windows](#short-windows)). Сегодня shows the date
  (`понедельник, 7 сентября`, `TodayHeaderViewModel`) and the bell with the count of unseen events, which is in this
  header only and opens the bell's sheet ([the bell](features/home.md#the-bell)). Every other tab draws its own root
  header (Расписание the month `Сентябрь ▾` over the week, Зачётка the period, Спорт and Профиль their actions).
- The `Пропуск` extended FAB is on Сегодня only and opens the pass sheet; the widgets, the tile and the shortcut open
  the same sheet.
- Pushed screens cover the bar (or the rail, except in a pair of [two panes](#two-panes)): back, a title, no navigation bar. The bar stays in place under them,
  so the predictive Back uncovers the root with its bar. The title and its subtitle flow as one paragraph
  (`ItmoDetailScreen`, 64 dp in one line) and a long title wraps in full, never truncated.
- Sheets come in three sizes (`SheetPolicy.Height`): content height (`FIT_CONTENT`, the pass, the links, the month
  sheet, the friend picker), 82 % of the window (`TALL`, the bell's sheet, the sport lesson sheet, a request's sheet) or the whole height
  below the status bar (`FULL`, the lesson sheet, so the friends arriving later never resize it); none goes under the
  status bar.

### Short windows

On a window under 480 dp tall (a flip phone's cover screen, about 360 x 374 dp; a phone in landscape) the chrome is
compact, so it does not leave only about 200 dp of content ([ADR 0045](adr/0045-adaptive-layout.md),
`WindowLayout.chromeHeight`). The rule is the window's height, never the device.

- The root header is 48 dp and scrolls away with the content (M3's `enterAlways`): up with the content, back on
  any scroll down. Pushed screens keep their header.
- The bar is 48 dp, the icons alone; TalkBack still reads each tab's name. It is never hidden.
- The demo banner keeps to one line, ellipsized, at 48 dp.
- The pass sheet fits its code to the height left under the holder (down to 160 dp), so the whole code shows
  without scrolling; the instruction and `Обновить` follow under it.

### Wide windows

A line of text or a card stretched across an unfolded foldable or a tablet is hard to read, so the content of a
screen is a column of at most 640 dp (`MaxContentWidth`, [ADR 0045](adr/0045-adaptive-layout.md)), centred in the
width the screen has (after the rail on a wide window). The screen margin is inside it; a narrower window (every
phone in portrait) is the column, so nothing changes there.

- `ItmoRootScreen` and `ItmoDetailScreen` cap every screen on them, with no code in the screen: their content's
  padding has a gutter on each side, so a body that applies the padding is the column. The header's surface and the
  background span the width; the header's row (title, back, actions) and the floating button line up with the column.
  The scroll gestures and pull-to-refresh work within the column.
- A pager swipes from either edge: its screen takes the frame's padding without the gutters (`fullBleed()`) and caps
  what it shows with `Modifier.contentColumn()`: the tabs over it and each page (Спорт, a Зачётка subject), the week
  strip's weeks and the feed under it (Расписание). The divider under the week strip spans the width.
- The campus map is full width, under the status bar too: the plan, the chips over it, the floors at the edge. The back
  button with the search and the panel at the bottom (the results, a room, the route) are capped and centred
  (`contentColumn()`), so the results sit under their search.
- Sheets and dialogs keep their own widths: M3's bottom sheet stops at 640 dp and is centred, a dialog at 560 dp.
- On iOS `ItmoScreenStack`, the scrolling column most screens are built on, caps the same way at 640 pt; the screens
  with a list or a pager of their own are not capped yet.
- The swatches of `Оформление` are three to a row on a phone and as many 96 dp cells as fit in a wider column (five
  in the capped one), on both platforms.

#### Two panes

Where the rail is (an unfolded book, a tablet; never a phone in landscape), a list and the screen it opens sit side
by side after the rail, like the Play Store (Android only; iOS is unchanged):

- The first pane is the list, up to 412 dp wide (half the width after the rail when that is less); a 1 dp
  `outlineVariant` divider; the second pane takes the rest. Each pane has its own header and caps its content at
  640 dp; only the second pane's header has the back arrow (`LocalFirstPane` hides the first pane's).
- Before anything is opened, a list stands beside a placeholder (`EmptyPane`): its own icon in a tinted circle and
  one or two lines saying what opens here (`Выберите предмет, чтобы увидеть баллы, пары и материалы`), centred and
  read once as plain text. The placeholder is not a screen: it never enters the back stack or the saved state.
- Opening a screen from the list replaces the placeholder, or the screen beside it, with a crossfade and no push;
  Back (a gesture, the system Back, the arrow) closes the second pane first and brings the placeholder back, and Back
  again leaves the list as on a phone. The predictive Back shrinks the second pane only.
- The deep-stack rule: the first pane is the nearest list under the top screen, and the top screen is the second
  pane, so a screen opened from the second pane takes its place and Back brings the previous one back.
- Each key declares its role (`AppRoute.paneRole`): a list (`LIST`, with its placeholder), a screen that goes in
  the second pane (`DETAIL`, the default for pushed screens), or one that keeps the whole window
  (`FULL_WINDOW`). The lists: Зачётка, Расписание, Профиль, `Настройки` (its root; its pages are details), `Друзья`
  (own and a person's), a person's card (its schedule, friends and sport open beside it), `Устройства`, `ИСУ`. Whole
  window: Сегодня and Спорт (they open only sheets), the campus map, the ITMO browser and the app update gate;
  sign-in and onboarding are activities or gates outside the stack. A full-window screen opened from a pair covers
  it, rail included, and Back restores the pair.
- A pair does not cover the rail; the `Пропуск` FAB stays on Сегодня, which is never paired. Sheets and dialogs lie
  over the whole window with their scrim, and a screen opened from a sheet of the first pane goes beside that pane.
- Folding to a narrower window turns the pair into a push (the same stack, the second screen on top) and unfolding
  pairs it again; a list without a second screen just shows alone.

## The M3 Expressive kit

`designsystem.kit` (`shared/designsystem/.../kit/`) is the kit of the redesigned Android screens, ported from the
design lab: Material 3 Expressive; iOS draws the same screens in SwiftUI ([ADR 0031](adr/0031-swiftui-ios-screens.md)). Its components take formatted text, icons and colours;
what a lesson says and which pills it gets is decided by shared presentation: `core/lesson/LessonTimelines` builds
`LessonUi` and `TimelineItem` (states, pills, gaps of an hour or more, progress, the time left, change notes, the end
mark) for every
lesson list;
a lesson is online by MyITMO's remote format or by a placeholder room (`дистант`, `онлайн`, `DayLesson.isOnline`),
and the kit's `LessonMapping.kt` draws them. Both kits are current: a screen takes a part from `kit` where it has
one, otherwise from [Shared components](#shared-components).

| Component | Use |
|---|---|
| `Tone`, `container()`, `onContainer()` | The semantic colour of a pill, tile or card: `Neutral`, `Primary`, `Tertiary`, `Success`, `Warning`, `Error`; a neutral fill inside a sheet is a tint of the text colour, so a tile or a pill stays visible on the sheet's cards. The word carries the meaning |
| `LocalOnSheet`, `cardSurface()` | True inside a `SheetScaffold`: cards and groups step one surface up |
| `ItmoRootScreen`, `HeaderAction` | A tab root with the static root header (optionally a title menu, `Сентябрь ▾`) and an optional FAB; the body is clipped at the header's edge, so nothing scrolled shows above it; the content capped on a wide window ([Wide windows](#wide-windows)); on a short window a 48 dp header that scrolls away ([Short windows](#short-windows)); an icon action with an optional badge |
| `ItmoDetailScreen` | A pushed screen: back, the title (`titleMedium`) and its quiet subtitle as one paragraph that wraps in full, actions; static; the content capped as on a root |
| `EmptyPane`, `LocalFirstPane` | The placeholder of an empty second pane ([Two panes](#two-panes)): an icon in a 72 dp `surfaceContainerHigh` circle over a centred `bodyLarge` line, read once as plain text; true in the first pane of a pair, where the headers drop their back arrow |
| `MaxContentWidth`, `Modifier.contentColumn()`, `PaddingValues.fullBleed()` | The 640 dp content column of a wide window: the cap, a modifier that caps and centres what a frame does not (a pager's pages, the map's card), the frames' padding without the gutters for a body that spans the width |
| `TonalButton`, `tonalButtonColors()` | The kit's tonal button in the primary family (`primaryContainer`): an active secondary action in light and dark (`Записаться` in a sport row, `Повторить`, an action card's fix); `ProgressButton`'s tonal style uses the same colours. Material's `secondaryContainer` default reads as a disabled grey pill under the app's schemes |
| `SmallButton` | An extra-small M3E button with a short label and an optional icon: one line (a longer label ends in an ellipsis); filled for the one action of an area (`Подключиться` on the online lesson that runs on Сегодня), `tonal` (`tonalButtonColors()`) for a quiet quick action beside other content (`Подключить` in a row, the way to the room on Сегодня) |
| `CompactButton`, `CompactButtonRow`, `IconTileButton` (`kit/CompactActions.kt`; iOS `ItmoCompactButtonStyle`, `ItmoCompactButtonRow`, `ItmoIconTileButton`) | The dense actions of the person card only. A button that is 36 dp to the eye inside a 48 dp target, filled for the one strong action, else tonal, one line of `labelLarge` with an optional 18 dp icon; the row gives one or two of them equal halves and stacks them at full width when a label does not fit its half, so no label is cut at 320 dp with a large font. An icon-only link: a 40 dp neutral `IconTile` inside a 48 dp target, named for a screen reader, with an optional long press action. This bends two rules on purpose: the button is lower than Material's 40 dp and a link has no caption. The owner accepted the denser card (design lab `profile-2026-12`, take 3); it stays an exception, so other screens keep `ButtonRow`, `TonalButton` and captioned rows. A third rule bends on the same card only: a contact line of its facts copies on a tap and is as dense as a plain fact, so its target is the line and half of the 8 dp gap on each side (28 dp for one line) instead of 48 dp, since a 48 dp row made the contacts twice as tall as the facts beside them; each line still is one button named with its value for a screen reader. The row `Ещё 2 контакта` that opens the contacts beyond the first is such a line too. The card's screenshot previews that show such lines run ATF without `TouchTargetSizeCheck` (`denseTouchTargetExemptions` in `SocialScreenshotTest`), its screen tests skip the lines by their tag (`assertTouchTargets(except = ...)`); every other target of the card stays 48 dp |
| `RowIconButton`, `AdaptiveListRow` (`kit/RowActions.kt`; iOS `ItmoRowIconButton`, `ItmoActionsRow`, `ItmoRowButton`, `ItmoStatusRow` in `ItmoRowActions.swift`) | The rows of Профиль that act without being opened. `RowIconButton`: a 36 dp circle (`surfaceContainerHighest`, an 18 dp icon, `primary` with `accent`) inside a 48 dp target, a separate element with its own name for a screen reader; the circles stand 12 dp apart because the targets do not overlap. `AdaptiveListRow`: a `ListRow` whose end holds a badge, a status (`bodyMedium`, up to 160 dp), a row of such buttons or a `SmallButton`, and a chevron; they stay beside the title while its longest word fits, otherwise the status becomes a line under the title and the buttons a line under that, so nothing is cut at 320 dp with font scale 1.3 (iOS decides by whether the title, and in `ItmoStatusRow` the status too, fits on one line). The row itself stays one target beside its buttons. This bends three rules on purpose: several targets in one row, buttons lower than 40 dp, and a screen of groups without section headings or subtitles. The owner accepted the denser Профиль (design lab `profile-2026-12`, take 3); it stays an exception, so other screens keep `ListRow` with one target and headed sections |
| `ItmoTheme.progressTrack` | The track of every progress bar, meter, scale and ring (`ItmoWavyProgress`, `GradeScale`, `ScoreRing`, `PointsMeter`, the score rows): the surrounding content colour (the card's "on" colour, `onBackground` on the screen) at alpha 0.16, a groove in the container's hue in light and dark |
| `ItmoTheme.quietContent` | The quiet text of a component that stands on a plain surface and on a tonal card alike (`GradeScale`, the caption of the sport ring, `SwitchListRow`): `onSurfaceVariant` on a surface, the container's own "on" colour on a tone |
| `ItmoCard`, `IconTile` | One topic per card (`cardContent`), a tonal card (`wash` for a 12 % wash of the tone over the card's surface: marked among its neighbours, not louder than them, as the AI card of the sheet's total), the one hero (`cardHero`), with `onClick` (and its `onClickLabel` for TalkBack) a target as a whole; an icon in a tone's tile |
| `StatusPill`, `PillSpec` | `идёт`, `далее`, `изменена`, `отменена`, `очередь 2 из 5`, `записаны`, `онлайн`; `solid` for `идёт` |
| `SegmentedChoice` | The one choice pattern for two to four options and in-screen tabs: connected toggle buttons, a check on the chosen one up to three options. With `fitLabels`, drop the check and share width by label length before scrolling |
| `ExpandableGroup`, `ExpandableRow` | Connected rows or inline details under one heading. Show the count or value before the rotating chevron, announce the expanded state, and snap when motion is reduced. In an `ExpandableRow` the value leads (`titleMedium`), as in a payment row |
| `ListGroup`, `ListRow`, `SwitchListRow`, `PersonListRow`, `ListGroupNote` | Connected groups of rows: icon tile or avatar, title (cut after a few lines when asked; in `titleMedium` for a row that heads the rows under it, a folding category of `Новая заявка`), subtitle, lines below it, count, value, accessory, chevron, destructive, an optional long press action (`onLongClick`, named by `onLongClickLabel`); a switch row; a person with a 40 dp avatar, the one row for people in every list; a caption |
| `ValueRow`, `ValueRowButton`, `HiddenValue` | A row of a group that shows a value to read or copy (the logins and passwords of the Wi-Fi and VT account sheets): the label over the value, icon buttons at the end (show, hide, copy); a hidden value is the same eight dots and is not read out |
| `GateCard`, `ActionCard`, `LockNote`, `StaleContent` | Gated (what, why, one fix), worth doing (its button can show its own progress), locked without a fix, cached data at full contrast under a history icon and its date; empty and error stay `ContentState` |
| `LessonView`, `LessonCard` | One lesson outside a day list: subject; `тип · преподаватель` with the type in its colour (the dot's, pulled towards the text colour); `аудитория, корпус` in the text colour beside a pin (none online); note; pills; friends; with `onClick` the card opens the lesson |
| `TimelineRow`, `LessonTimeline` | A day's lessons on the rail: a dot per lesson in its type's colour, the elapsed part in `primary` (one clock: it grows monotonically, so overlapping lessons get one `сейчас` marker), `Окно 2 ч 10 мин` rows, a change note and an `одновременно с «…»` note under a lesson; the lesson that runs sits on a light `primary` tint and says `ещё 41 мин` beside a bar of its elapsed share instead of the `идёт` pill (a `LessonCard` keeps the pill); the rail ends in a hollow mark with the time of the day's latest end (the last lesson then leaves its end time out), in `primary` once reached, on today with `Конец пар` and then `Пары закончились`; with `onLessonClick` each lesson is a target. `TimelineRow.Brief` folds a lesson that is over into one quiet line on the passed rail (not a target); `lessonAction` gives a lesson row its own `SmallButton` (`TimelineAction`) under its lines; `TimelineLink` is a line under the rail that leads on (`Завтра 2 пары, с 10:00, 1404`) |
| `toLessonView`, `toTimelineRows`, `lessonTypeAccent` | The shared lesson presentation (`core/lesson`) drawn by the kit: texts resolved, pills toned (`идёт` and `через 15 мин` solid `Primary`, `далее` `Neutral`, `изменена` and `очередь` `Warning`, `отменена` `Error`, `записаны` `Success`, `онлайн` `Neutral` with the camera), lesson types coloured |
| `SectionHeader`, `TextTile` | A section's title with a neutral count at the end; a short text (`+9`) in a tone's tile, the size of an `IconTile` |
| `ValueWithSource`, `PointsMeter`, `SportRing`, `Tone.ink()` | A row's number over its quiet source (`БАРС`, `My ITMO`, `таблица`; a warning colour when stale, tappable to its sources); points over a 0-100 bar in a tone; the sport points in a small ring of visits and bonus; text in a tone on a plain surface |
| `SearchField`, `FilterChips`, `ItmoFilterChip`, `ChipSpec`, `OccupancyBar` | The search of a list as a pill with a clear button and a trailing action with a badge (more filters); filter chips in a sideways row or wrapped, a chosen one a check on `primaryContainer` (`ItmoFilterChip`, also the one chip of the editors); places taken as a bar (88 dp, down to 44 dp in a tight row; the text never wraps) and `22 из 24` in a tone |
| `WeekStrip`, `WeekStripDay` | Past weekday/date labels are dimmed on both platforms; today and the selected day (including a past selection) keep full emphasis. One week as seven targets: weekday, date, up to five dots per day in lesson start order (with the lesson type colours in Schedule), today in `primary`, the chosen day on a `primary` indicator that slides on the scheme's default spatial spring while the colours crossfade (a week gaining or losing the choice fades it in place; snaps under reduced motion); a pager of these pages by weeks |

## Expressive components

Android screens use the Material 3 Expressive look
([ADR 0021](adr/0021-m3-expressive-order.md)) through the `Itmo*`
wrappers only; a new screen follows the rules below.

- **Intensity: Foundational.** The quiet surfaces stay. Emphasis comes from
  type, shape and motion on a few elements, never from colour fills.
- **At most two hero moments per flow.** Only a hero gets expressive motion,
  wavy progress, emphasized display type or a `MaterialShapes` mask (the
  profile avatar only). A list row never does. The heroes:
  - the QR pass: a code that arrives into an empty area while the screen is
    open grows and fades in on the hero motion scheme (`QrPassSheetContent`); a
    refreshed code replaces the shown one at once, which never dims;
  - the sport score card of `Моё`: the ring of visits and the counted bonus;
  - the subject page's hero card: the points in `displayMedium` over the
    grade scale;

  A hero that is already there on the first frame, and every hero under
  reduced motion, shows at once; scrolling it away and back never replays it.
  Onboarding, sign-in, settings, the links and reviews sheets and the schedule
  tab have no hero.
- **Loading.** `ItmoLoadingIndicator` for a wait shorter than about 5 s outside
  a button (a section, a sheet, a dialog), the contained one in pull-to-refresh
  (`AppRefreshBox`). Both are `ItmoMorphingIndicator`: Material's
  `LoadingIndicator` size and colours, morphing through `ItmoLoadingShapes` on
  one eased curve without Material's spring snap; under reduced motion it stays
  on its first shape. Never inside a button (`ProgressButton` keeps its small
  circular indicator) and not where an inline wait must keep its slot
  (`ItmoActivityIndicator`). First loads keep the skeleton; determinate progress
  in dense rows stays a flat linear bar.
- **Tabs and toggles.** In-screen tabs are a `SegmentedChoice` (`Моё` /
  `Запись`, the subject's tabs). A segmented toggle becomes
  `ItmoButtonGroup`, single-select with a selection required (the friend
  picker's scope); so may a single-select chip set of up to four options.
  Filter chips stay chips (link categories, review subjects),
  and a choice in a dialog or with second lines stays radios. Detail screens
  get no tabs.
- **Buttons and toolbars.** A split button only where a primary action has a
  menu of variants; none does today (the `.ics` sheet is a choice of ranges,
  each showing its days). A floating toolbar only for more than two actions,
  never docked together with the navigation bar; top bars with up to two
  actions stay top bars. The schedule's FAB pair stays two stacked FABs (below).
- **Motion in spring terms.** Fixed tweens become springs (the schedule's
  scroll-to-top FAB, the sport week strip and score collapse, the onboarding
  step change); connected groups keep the expressive connected-list shape.
- **Flexible bars.** `ShortNavigationBar` is the bar. Both headers are the
  kit's own and static: the large flexible bar puts actions above the title,
  and the medium one truncates a long subject name. Expressive list items, the
  `SearchBar` state and `FlexibleBottomAppBar` are not used. The material3
  alpha line is approved for production behind the wrappers.
- **Fixed choices.** Static colours below Android 12 and on iOS use the brand
  blue `#4984E2` (TonalSpot); widgets keep `#6750A4`. The schedule keeps two
  stacked FABs, not a FAB menu; Сегодня has the one extended `Пропуск` button.
  Navigation labels show on every tab.

## Verification

Screens and kit components are checked by JVM screenshot baselines in all
recorded appearances, with accessibility checks on every capture; an emulator
is used only for what the JVM cannot render (widgets, the tile, WebView,
notifications). Commands and re-recording: [testing.md](testing.md#screenshot-tests).
A look change (a token, a kit component) re-records the affected baselines in
one PR; the diff is the review. Before a release, check light, dark and a
dynamic palette, font scale 1.0 and 1.3 on a narrow width, long Russian names
and every state (loading, content, empty, error) on a device.

## System surfaces

The surfaces the system draws stay Views with their own look; the expressive
rules do not apply to them.

- Widgets: RemoteViews with their own launcher-adapted palette (the
  `widget_*` colours with the containers the new widgets use: the wallpaper's
  on Android 12+, the M3 baseline `#6750A4` below; the status tones of
  `очередь` and `записаны` are fixed); on Android 12+ they follow the launcher's widget corner
  radius. The cards widget adds lesson type chips (the type colour faint behind its name, the name darkened on
  light and lightened on dark) and M3 Expressive's wavy progress on the current lesson (ADR 0021, amended).
  Rules in [Widgets](features/widgets.md).
- The app mark: four shapes on a 2 x 2 grid in a 108 x 108 box, a dot (`#EE215B`), an arc (`#F7B500`), an arc
  (`#22B217`) and a circle (`#1846C7`), My ITMO's colours. The launcher icon is an adaptive icon: the mark on white
  (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`) and the same shapes in one colour as the
  `monochrome` layer (`ic_launcher_monochrome.xml`), which the launcher tints from the wallpaper when the user
  turns themed icons on (Android 13+). The two drawables keep one geometry. iOS has light, dark (lighter colours on
  a transparent background) and tinted (greys) images (`iosApp/Resources/AppIcon.xcassets`). The sign-in screens
  draw the mark on their tile, with no plate of its own and in the lighter colours on a dark surface: the kit's
  `ItmoMark`, iOS `ItmoMark.swift`. The README shows `docs/images/readme/icon.png`.
- The quick-settings tile icon `res/drawable/ic_tile_qr.xml` (Material Symbols
  `qr_code`, white, no theme tint: SystemUI colours tile icons and resolves no
  app theme attributes).
- The shortcut icons `res/drawable/ic_shortcut_qr.xml` and
  `ic_shortcut_today.xml`: adaptive icons without a tint (white background like
  the launcher icon, `qr_code` and `schedule` 36 dp in `#4984E2` in the safe
  zone of the 108 dp foreground); notification icons are system-tinted masks.
- The WebView slots of the ITMO.ID and BARS sign-in pages and the spoiler
  image crop screen keep the View theme around content the app does not draw.

## Reference implementations

The screens that show a rule of this guide best; read them before building a similar one.

- Tab roots on the M3 Expressive kit: `TodayScreen` (`:shared:feature-home`, the day's rail with its buttons and `Нужно сделать`),
  `ScheduleFeedScreen` (`:shared:feature-schedule`, the title menu, `WeekStrip` pager, sticky days over
  `LessonTimeline`), `SportScreen` (`:shared:feature-sport`, `Моё` / `Запись`, `SearchField`, `FilterChips`,
  `OccupancyBar`), `RecordbookScreen` (`:shared:feature-recordbook`, `ValueWithSource` rows).
- Pushed screens on `ItmoDetailScreen`: `RecordbookSubjectScreen` (tabs, the hero with `GradeScale`, `GateCard`),
  `UserProfileScreen` (`:shared:feature-social`, an empty title; the header at the leading side, two
  `CompactButton`s, a centred row of `IconTileButton`s, one card of facts as plain lines), `SportPointsScreen`.
- Sheets on `SheetScaffold`: `BellSheetContent`, `SheetScoresSheet` (one bounded area of at least 288 dp for loading,
  failures and the steps; the chosen value on top, the washed AI card and the totals as radio rows that keep their places, one button, pages with a back arrow), `IcsExportSheetContent`, `SubjectLinksSheetContent`, the lesson sheet (`ui/lesson/LessonSheet.kt`,
  the `Изменения` group with `было -> стало` rows).
- Settings: `SettingsScreen` (every page of `SettingsViewModel`, its rows through `SettingSectionView`: `ListGroup`,
  `ListRow` / `SwitchListRow` with the row's icon in a neutral tile, `SegmentedChoice`, `ListGroupNote`),
  `AppearanceScreen` (the light and dark sample, named colour circles, the palettes as a sideways row),
  `ConnectionScreen`, `NotificationSettingsScreen` and `DiagnosticsScreen` (`:shared:feature-settings`), all on
  `ItmoDetailScreen`.
- Reviews: `TeacherReviewRow`, `OwnTeacherReviewRow` (a status pill as a 12 % wash of its tone: content-based palettes
  make `...Container` colours too dark as text), `TeacherSummaryCard` (`Card.Content.Tonal`), `ReviewEditorSheet`
  (asks `Не сохранять отзыв?` only when something changed).
- `Avatar` shows the initials until the photo loads and whenever it fails; each URL is its own request, so a late
  failure of an earlier URL never replaces a newer photo.
