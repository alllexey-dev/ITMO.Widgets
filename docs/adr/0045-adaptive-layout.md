# 0045 Adaptive layout: window size classes in the shell, the rail on an expanded window

**Status.** Accepted (2026-12-15). Android only, except the content column, which iOS shares: the iOS app is
iPhone-only and portrait-only and draws no Compose ([0035](0035-ios-without-compose.md)).

**Decision.** The Android shell reads the window size class from `currentWindowAdaptiveInfo`
(`androidx.compose.material3.adaptive`, `:app` only) and provides it as `LocalWindowLayout`, a plain
`WindowLayout` of `designsystem.host` (`WindowWidthClass`, `WindowHeightClass`, `tabNavigation`). Shared code reads
that model and never an `androidx.window` type; outside the shell (previews, kit tests) it is a phone.

The breakpoints are Material's:

| Class | Width | Height |
|---|---|---|
| compact | below 600 dp | below 480 dp |
| medium | 600-839 dp | 480-899 dp |
| expanded | from 840 dp | from 900 dp |

What changes at each:

- **Expanded width, height not compact** (an unfolded book-style foldable, about 840 x 700 dp; a tablet): the five
  tabs move from the bottom bar to a rail at the start side (`ItmoNavigationRail`, M3E's collapsed
  `WideNavigationRail` on `surface`, the same labels and icons, the items centred along it). The tab roots end after the
  rail (`LocalTabChromeWidth`); the demo banner, the only thing the bar area shows besides the tabs, moves to the
  bottom of the roots' column and pads the navigation bar, so `LocalTabChromeHeight` is the banner's height (or the
  navigation bar's without it). The snackbar sits beside the rail.
- **Everything else** (phones in portrait and landscape, a flip phone's cover and inner screens, a book half-folded to
  a medium width): the bottom bar as before.
- What stays the same at every width: the selected tab, each tab's back stack and state, select and reselect, Back,
  the transitions. Pushed screens cover the rail as they cover the bar, so the predictive Back uncovers it. Sheets and
  dialogs are windows of their own and lie over the rail with their scrim.
- **Compact height** (below 480 dp: a flip phone's cover screen, about 360 x 374 dp; a phone in landscape,
  360-430 dp tall; any width): the chrome is compact (`WindowLayout.chromeHeight`, below
  `COMPACT_CHROME_HEIGHT_DP`): the root header, the bar and the demo banner take less height (the compact height,
  below).

**The content column (#724).** At any width the content of a root or pushed screen is a column of at most 640 dp
(`MaxContentWidth`), centred in the width the screen has: after the rail on a wide window, the whole window
otherwise. It is a width, not a size class, so a phone in landscape and a book half-folded to a medium width get it
too, and a window under 640 dp (every phone in portrait) is unchanged. The cap lives in `ItmoRootScreen` and
`ItmoDetailScreen`: the padding they give their content has a gutter on each side, so every screen that applies its
padding is capped without code of its own; the header's row and the FAB line up with the column, the header's surface
and the background span the width. The opt-outs are explicit: a pager takes the padding without the gutters
(`fullBleed()`) so its swipes start at either edge, and caps its tabs and pages with `Modifier.contentColumn()`; the
campus map has no frame and stays full width, its search and bottom card capped with the same modifier. Sheets and dialogs keep
M3's own limits (640 dp and 560 dp). On iOS `ItmoScreenStack` caps at the same 640 pt.

**Why 640 dp.** It is M3's bottom sheet width, so a sheet over a capped screen lines up with its column, and it keeps
a line of body text in a card at about 70 characters. On an unfolded book beside the rail (744 dp) it leaves 52 dp
on each side, so the column still reads as the screen, not as a card floating on it.

**Why 840 dp and not 600 dp.** A rail at 600 dp would take 96 dp from every phone in landscape and from a book
half-folded to a medium width, where the bar costs less: those windows are short rather than narrow. 840 dp is the
width of an unfolded book (the Pixel Fold is 841 x 701 dp), the device the rail is for.

**Why the height condition.** A large phone in landscape is expanded by width alone (850-930 dp wide), so 840 dp by
itself would give it the rail. Its height is compact (under 480 dp); requiring a height that is not compact keeps
phones in landscape on the bar, as the decision intends, while an unfolded book (about 700 dp tall) and tablets get
the rail.

**Two panes (#727).** Where the rail is, a list and the screen it opened sit side by side after the rail
([design](../design.md#two-panes)); everywhere else nothing changes, phones in landscape included. Android only: the
iOS app is iPhone-only and was not changed.

- Each key declares a role (`AppRoute.paneRole`, `PaneRole`): `LIST` (with a `PanePlaceholder`: a string resource
  and an icon), `DETAIL` (the default of a pushed screen) or `FULL_WINDOW` (the default of a tab root; the campus map,
  the ITMO browser, the app update gate, Сегодня and Спорт). Sheets, dialogs and gates have none. A new key gets
  `DETAIL` without code; a list overrides `paneRole` and `panePlaceholder`.
- The pair is derived from the one back stack (`ShellBackStack.panes`): the first pane is the nearest `LIST` under
  the top screen of the tab, walking past `DETAIL` screens and stopping at a `FULL_WINDOW` one; the second pane is the
  top screen, or the list's placeholder when the list is on top. The stack keeps the same shape at every width, so a
  fold, an unfold, a recreation and process death restore the same screens, and the placeholder never enters it.
- A screen opened from the first pane replaces the screens above it (`ShellBackStack.open(route, from)` with a
  navigator scoped to each entry); a screen opened from a sheet of the first pane goes beside that pane
  (`floatingOpener`). On a phone only the top screen opens anything, so the stacks there are unchanged.
- `PaneSceneStrategy` (`app/shell/ShellPanes.kt`) is a Navigation 3 `SceneStrategy` after the dialog and sheet
  ones, so overlays lie over the whole window. The scene's key is the first pane's entry: opening, replacing and
  closing the second pane keeps the scene and crossfades inside it, a new list pushes as before. The predictive Back
  of a scene whose Back keeps the list shrinks the second pane only and settles in place.
- The first pane is up to 412 dp (half the width after the rail when that is less), the second takes the rest; each
  caps its content at 640 dp. A pair leaves the rail uncovered; a full-window screen covers it as before.

**Why an own strategy and not Material's `ListDetailSceneStrategy`.** `androidx.compose.material3.adaptive:
adaptive-navigation3` does list, detail and extra panes with placeholders, but each entry has one fixed role (a
`listPane` or a `detailPane` in its metadata), while `Настройки` is a detail of Профиль and a list of its pages, and a
person's card is opened beside a lesson and lists its own screens; the deep-stack rule above needs the role of the
whole stack, not of the top two entries. It would also bring two artifacts not in the catalog (`adaptive-layout`,
`adaptive-navigation3`) on an experimental API, and the shell would still need its own predictive Back. The own
strategy is about 220 lines on the stable Navigation 3 API already in use and adds no dependency.

**Not supported.** The tabletop posture (a half-opened device, the hinge horizontal) has no layout of its own: a sheet
and the QR pass span the hinge. The pass is shown to a reader from the hand, so the posture has no real case here, and
it would cost an `androidx.window` dependency and a posture mode in the shell (#726, closed).

**The compact height (#728).** On the cover screen of a flip phone the root header (56 dp), the demo banner (48 dp)
and the bar (64 dp) left about 206 dp of content, and the pass sheet cut its code. Below a height of 480 dp the
chrome is compact (`ChromeHeight.COMPACT`, a third derived value of the same `WindowLayout`, read from the height
class alone, never from the width or the device):

- The root header (`ItmoRootScreen`) is 48 dp, the actions' touch target, and scrolls away with the content as M3's
  `enterAlways` top app bar: it slides up as the content scrolls up, comes back on any scroll down and snaps to
  shown or hidden. Pushed screens keep their header.
- The bar (`ItmoNavigationBar(compact = true)`) is 48 dp with the icons alone; each icon carries its tab's label for
  TalkBack. The bar stays: every tab is one tap away, as on a phone.
- The demo banner keeps to one line (ellipsized) at its 48 dp, the sign-in button's touch target.
- The pass sheet sizes its square to the height left under the holder, down to 160 dp, so the whole code shows
  without scrolling; the instruction and the refresh line follow under it. This one is a size rule, not the class: it
  binds wherever a sheet is that short and never on a phone in portrait.

On the cover screen the content under the demo banner grows from 206 dp to 230 dp, 278 dp with the header scrolled
away, and the code is 210 dp. **Why 480 dp.** It is Material's compact height, already the model's breakpoint: every
phone in portrait is taller (the smallest supported, 320 x 569 dp), every cover screen and phone in landscape
shorter. **A phone in landscape** (about 800 x 360 dp) gets the same compact chrome, which suits it for the same reason:
its height, not its width, is short. Its bar has 160 dp per tab, where labels would fit beside the icons, but a
second bar style for one case is not worth it; the icons are the same as in portrait.

**The QR widget on a Samsung Flex Window.** Samsung documents a widget for the Flip5's and later cover screen as a
`com.samsung.android.appwidget.provider` meta-data (`<samsung-appwidget-provider display="sub_screen">`) beside the
standard one, with no SDK. The same page requires the standard provider to declare
`widgetCategory="keyguard"` and a minimum of 352 x 339 dp, which would change the widget's size and category on
every other launcher; a second provider only for the cover screen would also appear as a lock screen widget where
Android offers those. Neither is added: on a Flex Window the QR widget still needs Good Lock (MultiStar).

**Checks.** `WindowLayoutTest` (the classes at each breakpoint, which windows get the rail and the compact chrome), `ItmoNavigationRailTest`,
`AppShellTest` (bar and rail across a recreation at another width with the tab, the stack and the state kept; the
banner beside the rail), `ShellPanesTest` (a list beside its placeholder, opening and closing the second pane, the
deep stack, a sheet over a pair, a full-window screen from a pair, folding and unfolding, the predictive Back, the
phone), `ShellBackStackTest` (the nearest-list rule, the opener), `RegistryCompletenessTest` and
`AppRouteSerializationTest` (every key has a decided role), the foldable shell captures `ShellBar_unfolded`,
`ShellDemoBanner_unfolded`, `ShellPassSheet_unfolded` and `ShellPane*_unfolded`, the cover screen's
`ShellBar_cover`, `ShellDemoBanner_cover`, `ShellPassSheet_cover` and `ShellScrolled_cover` (the header scrolled
away), the tab roots' `unfolded` and `cover` captures
and the wide ones of a settings page, `Оформление`, a Зачётка subject and the campus map
([testing](../testing.md#foldable-windows)); on iOS the wide `Оформление` snapshot.
