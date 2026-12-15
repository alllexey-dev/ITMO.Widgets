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
  `WideNavigationRail` on `surface`, the same labels and icons, the items from the top). The tab roots end after the
  rail (`LocalTabChromeWidth`); the demo banner, the only thing the bar area shows besides the tabs, moves to the
  bottom of the roots' column and pads the navigation bar, so `LocalTabChromeHeight` is the banner's height (or the
  navigation bar's without it). The snackbar sits beside the rail.
- **Everything else** (phones in portrait and landscape, a flip phone's cover and inner screens, a book half-folded to
  a medium width): the bottom bar as before.
- What stays the same at every width: the selected tab, each tab's back stack and state, select and reselect, Back,
  the transitions. Pushed screens cover the rail as they cover the bar, so the predictive Back uncovers it. Sheets and
  dialogs are windows of their own and lie over the rail with their scrim.
- The height classes change nothing yet; they are there for the cover screen of a flip phone (compact height,
  #728).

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

**Left for later.** The tabletop posture (#726), two panes for list and detail (#727, where a detail may stop covering the rail) and the
cover screen (#728) build on this model and record their own breakpoints here or in a new ADR.

**Checks.** `WindowLayoutTest` (the classes at each breakpoint, which windows get the rail), `ItmoNavigationRailTest`,
`AppShellTest` (bar and rail across a recreation at another width with the tab, the stack and the state kept; the
banner beside the rail), the foldable shell captures `ShellBar_unfolded`, `ShellDemoBanner_unfolded` and
`ShellPassSheet_unfolded`, the tab roots' `unfolded` captures and the wide ones of a settings page, `Оформление`, a
Зачётка subject and the campus map ([testing](../testing.md#foldable-windows)); on iOS the wide `Оформление`
snapshot.
