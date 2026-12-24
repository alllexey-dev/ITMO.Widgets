# Profile tab

Product behaviour: [Как это работает: аккаунт](../how-it-works/account.md).

`feature/me` is the last bottom-bar tab, the Профиль hub: the own identity and contacts, entries to the social
screens, the university's websites and the settings, the project's links and sign-out. It owns no data;
`MeViewModel` (`:shared:feature-account`) combines the session, the custom-services opt-in, `SocialRepository` and
the reader of the own contacts, and builds every text of the screen (`MeUiState`), so the Compose and SwiftUI views
only lay it out. Social screens: [Social](social.md); devices: [Connected clients](connections.md); settings:
[Settings](../settings.md).

## Screen

Four groups of rows without headings and without subtitles: what a row has to say stands at its end (design lab
`profile-2026-12`, take 3; the kit pieces are in [Design](../design.md#the-m3-expressive-kit)).

- The root header with `Поделиться` (a positive ISU shares `ShareLinkFactory.profile`,
  [App Links and sharing](app-links.md#sharing)).
- The identity row: the avatar with `personInitials` of ITMO.ID's family and given name, the name from the ID-token
  user, else Backend's own profile; the study group line from the id token's `groups` claim (`CurrentUser.groups`),
  so it shows without the ITMO.Widgets server, and from Backend's own profile only when the token names no group
  (`ownGroups`). Of several groups the one with the highest course is shown, then by name (`primaryGroup`, the
  choice Backend's groups get everywhere else); a token group without the course or the faculty shows only its
  name. The ISU copies
  itself on a tap (its own 48 dp target). With a positive ISU the row opens the own person card
  (`MeHeader.card`, `AppRoutes.UserProfile(isu)`, [Social](social.md)) and has a chevron; without one it is plain.
- `Мои контакты`, in the same group: the marks of the kinds of contacts ISU has (`MeContacts.icons`: mail, phone,
  Telegram, VK, a link for the rest; marks that do not fit are dropped) and the action `Изменить`, or `Добавить`
  when the read answered with none. The row pushes `Мои контакты` (`AppRoutes.MyContacts`,
  [My contacts](my-contacts.md)), which reads and changes the contacts in ISU on the device. The kinds come from `PersonContactsRepository` (`core/social`), the port
  to the on-device read of a person the person card uses ([Person contacts](../adr/0039-person-contacts.md)):
  never Backend, the fixture in the demo. `MeViewModel` takes it as an optional dependency (`getOrNull()`), shows
  the cached kinds first and reads once per ISU; a pending, failed or absent read is the row without marks and
  never a loading or an error state of the screen.
- `Друзья` with the number of friends at the end and the incoming requests as a badge (nothing at the end with no
  friends, `Не загрузились` after a failed read). Without the connection (`MeFriendsSummary.Disabled`) the row
  says `Сервер не подключён` and carries the button `Подключить`, which opens «Сервер ITMO.Widgets»; the row
  itself opens nothing.
- `Сервисы ИТМО` opens the hub (`AppRoutes.ItmoServices`, [ITMO websites in the app](itmo-web.md#hub)) and carries
  two round icon buttons before the chevron, `MeService` in order: My ITMO (`AppRoutes.ItmoWeb()`) and ИСУ
  (`AppRoutes.Isu`, the screen [below](#isu)), with the icons and names of the hub's cards. The demo treats them
  as the hub does (`ShellGate`).
- `Карта` (`AppRoutes.CampusMap()`, [campus map](map.md)), then the rows features add without Профиль depending on
  them, each a `ProfileEntry` (`core/profile`: id, icon, title, status, route) from a `ProfileEntrySource` the
  feature registers under its own qualifier; `MeViewModel` reads `getAll()` and shows a row while its source has
  one, ordered by id: `Брони аудиторий` ([Room booking](booking.md)) while the student has a room booking, with the
  nearest upcoming one at the end, `Общежитие` ([Dormitory](dormitory.md)) while the student has a Этап общежития or a Договор
  найма, with the stage at the end, `Год в ИТМО` ([Year recap](recap.md)) while it is offered, `Заявки и справки` ([Requests](requests.md)) always, with the number of
  requests in work at the end, `Стипендия` ([Finances](finances.md#scholarship)) while the student has a Выплата or an
  assigned scholarship, and `Оплата обучения` ([Finances](finances.md)) while the student has a Договор об обучении;
  these two have nothing at the end, so no amount shows on Профиль.
- `Виджеты` (the gallery), `Устройства` (installs, connected clients and ITMO.ID sessions, with the count and a
  warning (a wrapping line in the warning colour on Android, a pill on iOS), [connected clients](connections.md)), `Настройки` (every setting, the connection, privacy and
  notifications included), developer tools only in Android debug builds ([Debug tools](debug.md)), and
  `О проекте`: the row opens «О приложении» (`AppRoutes.Settings(ABOUT)`) and carries three round icon buttons,
  the Telegram channel, GitHub and `Написать нам`.
- `Написать нам` opens the feedback site (`ProjectLinks.feedbackUrl`) with the form prefilled: `platform`, the app
  version and the device model (Android `Build.MANUFACTURER` and `MODEL`, iOS the model identifier such as
  `iPhone17,1`), never the device's own name, the account or the ISU. `kind` is left to the site's default.
- `Выйти`, a group of its own.
- A row with a status or with buttons keeps them beside the title while the title fits; on a narrow screen or with
  a large font the status goes to a line under the title and the buttons to a line under that, so no word is cut
  (Android `AdaptiveListRow`, iOS `ItmoActionsRow` and `ItmoStatusRow`). Every icon button is a 36 dp circle inside a 48 dp target
  with its own name for TalkBack and VoiceOver, a separate element from its row.
- The rows name no route themselves: the state names the routes of the own card, the contacts editor, the
  services and the feature rows, and `MeActions` reaches the host, which maps the rest: `Подключить` to
  `AppRoutes.Settings(SERVICES)`, widgets to `AppRoutes.Settings(WIDGETS)`, settings to the root, `О проекте` to
  `AppRoutes.Settings(ABOUT)`.
- The first frame shows the cached state; a recreated tab is never blank. `StoreScreenshotCapture` sets
  `MeHost.releaseLook`, so a debug build shows the release screen without the developer tools row.

## ISU

`AppRoutes.Isu`, a screen pushed from the `ИСУ` card of `Сервисы ИТМО`: one group with `Сообщения`
(`AppRoutes.IsuMessages`, [ISU messages](isu-messages.md)), `Wi-Fi` (`AppRoutes.Wifi`, [Wi-Fi](wifi.md)) and
`Сайт ИСУ` (isu.ifmo.ru in the app's browser, `ItmoSite.ISU.route`, [ITMO websites in the app](itmo-web.md)). It
holds no state and reads nothing from ISU itself: Android `IsuHubScreen` (`:shared:feature-account`) with
`IsuHubActions` mapped by the account entries, iOS `IsuHubScreen` (`iosApp/Sources/Features/Social/`) opening the
keys through the router. The demo opens it and the first two entries; it refuses the site.

## Sign-out

After a confirmation, `MeViewModel.signOut()` runs `SessionRepository.signOut()` once and ignores the row until it
ends; the session returns the app to sign-in ([Sign-in](auth.md#session)).

## Refresh

`MeViewModel` refreshes once when it is created (the tab's first show), silently; every opt-in change refreshes
again. Coming back from a pushed screen or another tab does not: relationship actions fold their answers into the
repository, which the summary follows, and Сегодня's bell refreshes the friend requests on each return of the app to
the foreground (`FriendRequestsBellSource`).

The own contacts are read when the ISU is first known and again on a pull or a retry, never on a silent refresh.
Opening `Мои контакты` marks them stale (`contactsEditorOpened()`), and the next show of the tab (`shown()`)
reads them once more, so a change made there reaches the row; a failed read keeps the marks that were shown. The
marks come from My ITMO's directory, which may show a change later than ISU: the row says nothing about that and
shows what the directory answers.

## iOS

The tab root is the SwiftUI `MeTabScreen` (`iosApp/Sources/Features/Social/`) over the same `MeViewModel`
([iOS app](../ios.md)). Sharing goes through `SocialShares`, links through `PlatformActions.openLink`, the ISU copy
through `SocialMessages`; there is no developer tools row. The rows with buttons are `ItmoActionsRow`, the feature
rows `ItmoStatusRow` (`iosApp/Sources/DesignSystem/ItmoRowActions.swift`): the two buttons of `Сервисы ИТМО` stand
beside the title on a 375 pt phone and on a line under it at an accessibility text size (Android: under it at
320 dp with font scale 1.3).
