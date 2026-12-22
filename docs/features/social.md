# Social

Product behaviour: [Как это работает: друзья](../how-it-works/friends.md).

Friends, requests, people search and the person card. Backend is the authority
for relationships and access; the app only renders viewer-scoped capabilities
and never enforces privacy itself. Backend data requires
`Подключение к ITMO.Widgets`; the My ITMO part of a person's profile works
without it. The device fetches that profile directly through MyItmoApi; Backend
does not proxy it or call My ITMO with the viewer's token. Its service account
still resolves current study groups in `UserData`, see
[Current study groups on read](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/contracts/friendships.md#current-study-groups-on-read).

The friend picker is the schedule's ([friend picker](schedule.md#friend-picker)); `app/` keeps only
`FriendshipPushHandler` ([notifications](notifications.md)) and debug fixtures.

## Privacy

The owner sets three audiences on «Сервер ITMO.Widgets» -> `Кто видит`
([settings](../settings.md#privacy)): `Расписание`, `Спорт` and `Список друзей`,
each `Все`, `Друзья` or `Никто`.

- Name, group and ISU are always visible to authenticated users; nothing in the
  app implies these official identity fields can be hidden.
- `День рождения` is a fourth audience with its own rules: [birthdays](#birthdays).
- Defaults: `Друзья` for schedule and sport (new users), `Все` for the friends
  list (existing and new accounts).
- `Все` allows any authenticated app user, regardless of the viewer's own
  choices; `Друзья` requires mutual friendship; `Никто` allows only the owner.
  There is no reciprocal sharing requirement.
- Upgrading never silently broadens an audience: enabled legacy settings became
  `Друзья`, disabled ones `Никто`.
- Backend, not the app, enforces audiences and friendship (decision
  [0004](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/decisions/0004-privacy-audiences.md)).
  Only the owner privacy endpoint returns audience settings; other responses
  carry viewer-scoped permissions. Unknown settings are disabled and shown
  without an invented audience; a failed save restores the confirmed values.
- Connecting reloads the audiences; loading and retry (`Сервер не ответил`,
  `Повторить`) stay visible at least 300 ms to avoid a flash, without delaying
  the request. Disconnecting forgets them at once.
- Friends are explicit: a request stays pending until the other side accepts or
  rejects or the sender cancels; a crossed request becomes a friendship at once.
  Blocking does not exist and a rejected request is not a block.
- There is no review-visibility setting: the author chooses `Анонимно` per
  review ([teacher reviews](reviews.md#editor)).

## Birthdays

Decision: [ADR 0041](../adr/0041-birthdays.md). A birthday is a day and a month (`core/model/Birthday`); the year is
never kept, in the app or on Backend.

- Backend reads it from the id token the app already uploads ([identity publication](#identity-publication)) and
  sends `UserData.birthday` (`MM-DD`) only to the owner and to friends of an owner who shares it; the mapper turns
  it into `UserSummary.birthday`. The own one also comes from the local id token (`CurrentUser.birthday`).
- `Кто видит` -> `День рождения` is `Друзья` or `Никто` (`PrivacyTopic.BIRTHDAY.options`), never `Все`. New accounts
  start with `Друзья` on Backend, even when created by an old client ([ADR 0048](../adr/0048-birthday-default.md)).
  An existing unchosen audience stays hidden with `Не выбрано` and no choice marked; choosing `Никто` then
  is saved as an answer. A `null` audience is left out of the `PUT` body, so saving another audience never chooses
  this one.
- The question: `BirthdayAudienceBellSource` (`feature-settings`) shows `Показывать друзьям день рождения?` with the
  date (`12 марта, без года`) while the audience is unchosen, only with the connection and for an account whose
  token has a birthdate. It leads to `Сервер ITMO.Widgets` and goes away with either answer.
- The person card shows the fact `День рождения 12 марта` (`ProfileFactKind.BIRTHDAY`) whenever Backend sent one:
  on the own card always, on a friend's when they share it.
- The reminder is Сегодня's section `Дни рождения` ([home](home.md#сегодня)): the loaded friends whose
  `Birthday.daysUntil` the academic day is under seven, the nearest first; a row opens the person. It is not a bell
  event. 29 February is 28 February in a year without it. There is no push.

## Repositories

- `SocialRepository` loads friends, incoming and outgoing requests and the own
  Backend profile in one refresh and caches them as `LoadState` flows. Every
  action returns the fresh `UserProfile` and folds it into the cached lists, so
  screens never refresh after acting.
- `PeopleSearchRepository` searches by name through
  `MyItmoClient.personalities.searchPersonalities` (20 per page) and annotates
  registered users through Backend lookup in chunks of 50. Phone and e-mail from
  the directory never leave the data layer. See decision
  [0006](https://github.com/alllexey-dev/itmo-widgets-backend/blob/dev/docs/decisions/0006-people-search.md).
  My ITMO tells `е` from `ё` and takes every word but the last as a whole word, so `семен головин` finds nobody
  named `Семён` and `федоров` misses `Фёдоров`. Every page therefore asks the query as typed and its other
  spellings (`yoVariants`: a typed `ё` read as `е` first, then at most one `ё` per word, fewest first, at most 6)
  at the same offset in parallel and joins the hits: the typed spelling first, each person once; the next page
  follows while any spelling has more. `Друзья` also keeps a person once across pages.
- `PersonRepository` (`PersonRepositoryImpl`) calls
  `MyItmoClient.personalities.getPersonality(isu)` independently of the opt-in,
  with a memory cache by ISU. The mapper keeps name, photo, positions, rooms and
  education and contacts; gender and exchange status are discarded. Contacts
  stay on the device and are not sent to Backend. `NotFound` is: HTTP 404,
  this endpoint's HTTP 400 with numeric `error_code=100` and explicit
  `result=null`, a successful null result, or a mismatched result ISU. Other
  400s stay errors; MyItmoApi itself keeps the HTTP error unchanged.
- `core/social/PersonPhotosRepository` is the cross-feature directory-photo port. Its shared implementation,
  `PersonPhotosRepositoryImpl`, reuses `PersonRepository`'s session cache (including people without a photo),
  coalesces concurrent lookups by ISU and limits them to four. Failures leave initials and can retry on the next
  screen visit; the demo follows `DemoSocial`, and a signed-out real session makes no lookup. It stores no second
  photo cache. The lesson sheet and subject page ViewModels put `pictureUrl` into their state on both platforms;
  Android uses `PersonListRow`, iOS the standard `ItmoAvatar`/`AsyncImage`, with no directory calls from a View.
- `core/social/PersonContactsRepository` is the cross-feature port to the kinds of a person's contacts; the
  Profile tab marks the user's own contacts with it ([Me](me.md)). Its implementation, `PersonContactsRepositoryImpl`
  (`data/`, bound in `socialModule` for both platforms), asks the same `PersonRepository` as the card. The cache
  supplies the initial marks; an explicit read always asks the directory (demo: the fixture), never Backend.
  When two reads of one person overlap, a slow earlier lookup cannot replace the newer successful answer in
  the cache or return stale contacts to its caller. Sign-out also discards still pending answers. It hands out
  kinds only, in the directory's order and each once (`EMAIL`, `PHONE`, `TELEGRAM`, `VK`; a site and every other
  kind are `OTHER`); the values stay with the card. A person the directory does not list, a failed read and a
  non-positive ISU answer `null`, a person without contacts an empty list.
- One `SocialRepositoryImpl` serves the screens, the bell's friend requests, the
  schedule's friend picker (through `core/friend/FriendRepository`), the profile
  tab, `FriendshipPushHandler` and sport.

### Invariants

- Every repository checks `DemoMode` before a network call and answers from
  `DemoSocial`; Backend calls also pass `BackendGate.mayCallBackend()`.
- `cachedProfile`, `cachedUserFriends` and `cachedReviews` are unavailable while
  the opt-in is off or unknown. Disabling it clears the caches, turns friends and
  requests into `LoadState.Disabled` and clears the own Backend profile.
- `SocialRepositoryImpl` keeps lists, caches, opt-in and a request generation in
  one immutable snapshot changed only through `MutableStateFlow.update`: a late
  response from before disabling or sign-out cannot refill a cleared cache, even
  after re-enabling, and stale opt-in reads cannot clear or revive a newer
  connection. `PersonRepositoryImpl` keeps its cache the same way.
- Sign-out runs the `social`, `person` and `friend-history` session cleaners.
- Only `feature/social/data` reads MyItmoApi's personality models, and only data
  mappers and demo data build `UserSharing`; `SocialRulesTest` (`:konsist`)
  enforces both.
- `RelationshipState` is viewer-relative: `NONE`, `OUTGOING`, `INCOMING`,
  `FRIENDS`, `BLOCKED` (reserved, never produced). `UserSummary.sharing` carries
  the viewer's capabilities, not the owner's audiences.

### Identity publication

`BackendIdentitySync` uploads the ITMO.ID id token on cold start, after sign-in
and when services are enabled. Android retries a failed upload through `IdentitySyncWork`
with exponential backoff, up to six attempts; iOS retries on each return to the foreground
through `AppForeground`. Every failure goes to the diagnostics journal. Until it lands, `UserData.name` is empty and views render
`Пользователь ИСУ N` through `userDisplayName` (`core/text/UserNames.kt`).

People's names read «Фамилия Имя». ITMO.ID's `name` claim lacks one of the three parts and has no fixed order,
so the own profile's name is `personName` of `family_name` and `given_name` (`IdTokenCurrentUserProvider`), and
Backend builds `UserData.name` the same way on identity sync; the `name` claim is used only when a part is missing.
`UserData` carries the parts as `familyName` and `givenName` (null until the account uploads them); `UserSummary`
and `CurrentUser` keep them. Avatar initials (`personInitials` in `core/text/UserNames.kt`, also called by the iOS
screens through the shared framework) are the first letters of the two parts when both are there, never a split of
`name`; without them, and for My ITMO teachers («Фамилия Имя Отчество»), words 1 and 2 of the name.

## Screens

- Profile tab: [me.md](me.md).
- Друзья (`FriendsViewModel`): the only home of friends and requests. The people search sits on top; while the
  query is blank the lists show: `Заявки` (incoming and sent), `Друзья` (rows open the card; removing a friend lives
  in the card) and `Поделиться профилем`. Without the connection the screen is a gate with `Подключить`. A row in
  flight keeps its buttons inert. A request's status line says when it was sent from `UserProfile.requestedAt`
  through the shared `eventMoment`, the bell's wording; without the time it is the status alone. On Android `Принять`
  is the filled button in the list and in the search, every other action of a row is tonal.
- People search, in Друзья: a query searches 300 ms after the last keystroke through `PeopleSearchRepository` and
  stands in place of the lists (`PeopleSearchResults`: `В ITMO.Widgets` first, then `Остальные`, `Показать ещё`);
  clearing the field returns to the lists at once. Actions update the found row from the returned profile without a
  new search. `Пригласить` sends `FriendsEvent.Invite` and the host shares the invitation with the public site URL.
- Another user's friends (`UserFriendsRoute`, `UserFriendsViewModel`), gated by
  Backend's `canViewFriends`, under `Друзья` with the owner's name. A refresh keeps content on a network failure but
  discards it when authorization is revoked; returning to the screen rechecks access. A hidden list (403) shows as
  the plain empty state: someone else's privacy is not a gate. The target list is never stored in the viewer's own
  friends cache; `cachedUserFriends` keeps the last answer per ISU. Backend enforces the `Кто видит список друзей`
  choice (`Все` by default) and never exposes pending requests or the owner's raw audience.

## Person profile

`AppRoutes.UserProfile` (argument `UserScreenArgs.ISU`): `UserProfileRoute`
with `UserProfileViewModel`, rendered by `UserProfileScreen` (the person card). It
opens for any positive ISU and combines four independently loaded parts: `PersonRepository` (My ITMO identity,
positions, rooms, education), `SocialRepository.profile(isu)` (the ITMO.Widgets block), `TeacherReviewsRepository`
and, for someone My ITMO lists a position for, `TeacherLessonsGateway.taughtBy(isu)` (the viewer's own lessons with
them; the first positive answer is enough). Pull down on the card to refresh it on Android or iOS. Contacts reflect the My ITMO directory, which
can lag behind an edit in ISU. Returning to the Profile tab reuses the latest contact kinds from the own card.
If the initial lookup is still pending when the card appears, pulling starts a fresh request instead of
waiting for a deferred reply. Repeated pulls during that refresh share one request.
A card exists when either identity source succeeds. `userProfileUiState`
builds it:

- Name and photo come from My ITMO when the person exists, else from Backend;
  a missing photo uses initials, never another source's photo. Backend's group
  is used only without a My ITMO person.
- The layout is the design lab's take 3 (`vibe/design-lab/profile-2026-12/round2`), top to bottom: the header, up
  to two compact buttons, the centred row of icon links, one card of facts and contact lines, the rows that lead on,
  a teacher's reviews. It is denser than the rest of the app on purpose ([design](../design.md#the-m3-expressive-kit)).
- The header sits at the leading side: a 64 dp avatar, the full name (it wraps; a double surname breaks at its
  hyphen), the `headline` lines (each position as `Доцент, ПИиКТ`, then the first study group as
  `M3206, 2 курс, ФИТиП`) and `ИСУ N` with copy; the own card has no extra mark. The ISU line keeps the height of
  a text line; its 48 dp target is laid over it.
- The buttons (`actions`, at most two, `cardActions`) are 36 dp to the eye inside 48 dp targets and share the width
  in halves; they stack at full width when a label does not fit its half (`CompactButtonRow`, `ItmoCompactButtonRow`),
  so a narrow screen with a large font cuts nothing. The first one is filled unless its action is `quiet`.

  | Who | Buttons |
  |---|---|
  | A user of ITMO.Widgets, no friendship | `В друзья`, `Написать` |
  | A request the viewer sent | `Написать`, `Отменить заявку` (tonal) |
  | A request to the viewer | `Принять`, `Отклонить` (always the pair) |
  | A friend | `Написать`, `В друзьях` (tonal) |
  | A student Backend does not know (`SocialAbsence.NOT_REGISTERED`) | `Пригласить в` + the app mark, `Написать` |
  | Someone who teaches the viewer and may be reviewed | `Написать отзыв`, then the friendship step or `Написать` |
  | A teacher outside ITMO.Widgets | `Написать` |
  | The viewer is not connected (`NOT_CONNECTED`), or the demo's stranger | what is left: `Написать`, or nothing |
  | The own card | none |

  `Написать` (`CardAction.WRITE`) opens `write`: the person's Telegram, else their first mail or VK contact; a phone
  or a site alone gives no button, and without such a contact the row has one button or none. It takes only the
  room the friendship and the review leave, since the icon row reaches the same contact. `В друзьях`
  (`CardAction.FRIENDS`) is the friendship as a button: a tap asks (`ConfirmRemove`, the old dialog) and removes the
  friend; there is no separate `Удалить из друзей` row. A screen reader hears the full action (`spokenLabel`:
  `Добавить в друзья`, `Принять заявку`, `Написать: Telegram`, `Пригласить в ITMO.Widgets`) and `Удалить из друзей`
  as what a tap on `В друзьях` does. The connection is required for friendship and invitations. `onAction` ignores
  an action the card does not offer; `WRITE`, `WRITE_REVIEW` and `INVITE` are the host's.
- The icon row (`links`, `profileLinks`; `ProfileLinkButtons` on both platforms): icons in neutral tiles without
  captions, centred, 40 dp tiles in 48 dp targets; the row wraps. First the person's pages of `My ITMO` and `ИСУ`
  (`services`, `profileServices`, for any positive ISU, with the marks `AppIcon.BRAND_MY_ITMO` and
  `AppIcon.BRAND_ITMO`), then one icon per contact that leads somewhere: Telegram, VK, mail, phone, then the rest
  in the card's order. Each is named for a screen reader (`Профиль в My ITMO`, `Telegram, @handle`). `PersonService`
  (`feature/social/domain/model`) builds the person's page, `https://my.itmo.ru/persons/<isu>` and
  `https://isu.ifmo.ru/person/<isu>`, and the host opens it as `AppRoutes.ItmoWeb(url)` in the app's browser
  ([ITMO websites](itmo-web.md#browser)); `SocialEntriesTest` checks that the browser keeps both addresses. The demo
  session cannot open the browser: the shell refuses the key and says `error_demo_unavailable`, as for the hub.
  ISU's sign-in drops the address it was asked for, so the first open in a fresh session can land on ISU's start
  page; the icon works from the second open on. A contact icon opens the contact's destination outside the app; a
  long press (Android) or its context menu (iOS) copies the value.
- The facts (`facts`, `details`, `profileFacts`): one card of plain lines, each with a small glyph chosen by
  `ProfileFactKind`. Always shown: the lesson the teacher gives now (`TeacherNowLine` from the optional
  `TeacherNowGateway`, fetched with the lessons and dropped with them at the deadline) as the first line, with a dot
  instead of a glyph, `Сейчас: ауд. 1506, до 13:10` and under it the quiet subject line and the building (a lesson
  later today is `Сегодня в 15:20: ауд. 1506` with a clock); the subjects of the newest term they teach the viewer
  (`Ведёт у вас: Алгоритмы`); the first room; the birthday. `Подробнее` (`detailsExpanded`, kept in the saved
  state, `toggleDetails`) opens the rest: earlier terms (`Было у вас осенью 2025: ...`), other rooms and the study
  groups the header does not name. When the card has none of the always shown facts, the rest is shown outright and
  there is no `Подробнее`.
- The contact lines (`contactLines`, `ProfileContactLines`) close the facts card, after what `Подробнее` opened:
  every My ITMO contact as `Почта: value` with a small copy mark, in the card's order (`inCardOrder`): Telegram, then
  VK, then mail, then the rest in My ITMO's order (by `ContactKind`; the sort is stable, so contacts of one kind keep
  their order). One or two contacts show outright. With three or more only the first shows, followed by the row
  `Ещё 2 контакта` (the plural `user_profile_more_contacts`) with a chevron in `primary`, in line with the contact's
  text; a tap opens every contact in that order (`expandContacts`, `contactsExpanded`, kept in the saved state like
  `detailsExpanded`) and the row goes away. There is no `Свернуть` for the contacts: a second one would stand right
  above the card's own `Свернуть`, and the people search's `Показать ещё` also opens for good. A tap on a contact line
  copies the value (`person_contact_copy`, `person_contact_copied`: Android copies at once with a haptic, and the
  system or a toast confirms it; iOS shows the message). A contact line and the row are as dense as any other fact:
  the same line height, glyph column and 8 dp gap. Each is one button for a screen reader (`Почта: value` with the
  action `Скопировать`; `Ещё 2 контакта`) and comes in the reading order of the lines; its target is the line and
  half of the gap on each side, 28 dp for one line, below 48 dp on purpose
  ([the kit](../design.md#the-m3-expressive-kit), `CompactButton` row). `Подробнее` and `Свернуть` keep a 48 dp
  target whose label sits one gap of the lines under the last of them. A contact without a destination (Skype, a
  value with spaces) has no icon in the row and lives only here, so no value My ITMO gave is lost. A card with
  neither facts nor contacts (`hasFactsCard`) has no card.
- Contacts (`ProfileContact`): the data layer reads each `contact_alias` as a `ContactKind`; the line names it
  (`Почта`, `Телефон`, `Сайт`, `ВКонтакте`, `Telegram`, `LinkedIn`, `Skype`, `X (Twitter)`, `Facebook`,
  `LiveJournal`) and an unknown alias stays as it is. The value wins over the alias in one case (`personContact`,
  ADR 0039): a person's page on a service's own host (`t.me/<h>`, `vk.com/<h>`, `twitter.com/<h>` or `x.com/<h>`,
  `facebook.com/<h>`, `linkedin.com/in/<slug>`, with or without `https://`, `www.` or `m.`) is that service's
  contact whatever field it was typed into, since people keep their Telegram in the site field. Any other page of
  those hosts (an invitation `t.me/+<code>`, a post, an address with a query), another host and a bare handle in a
  foreign field keep the alias's kind. An e-mail address in any field is mail, and a link in the `skype` field is a
  site (My ITMO's Skype field mostly holds Strava profiles; a survey of 1200 people on 2026-12-09). A full Russian
  number is shown as `+7(921)123-45-67` (My ITMO stores most as `+7(921)1234567`). Destinations: `mailto:` and `tel:`; `https://vk.com/<h>`, `https://t.me/<h>`
  and `https://twitter.com/<h>` for a handle (shown as `@<h>`); `https://www.linkedin.com/in/<slug>` with the query
  and a trailing slash dropped (shown as the slug); `https://www.facebook.com/<h>` (shown as `<h>`); a `web` or `lj`
  value that is a single host-like token gets `https://`. Contacts with the same kind, shown value and destination
  are one contact (a `telegram` handle and the same `t.me` link in `web`); for an unknown kind the alias tells them
  apart. The icon is of where the contact leads (`mail`, `call`, the Telegram or VK mark, also for a `web` value
  that leads to another page of `t.me` or `vk.com`, else `link`); plain text has the neutral `info` glyph.
- The rows that lead on are one connected group of kit rows: `Расписание`, `Спорт` and `Друзья` as Backend's viewer
  capabilities allow (`StudyBlock`, all open to self; they lead to `AppRoutes.UserSchedule`, `UserSport` and
  `UserFriends` with the ISU and name) and `Расписание занятий` for anyone with a `TeachingBlock` (a position,
  lessons with the viewer or reviews; `AppRoutes.TeacherSchedule`,
  [the teacher's timetable](schedule.md#a-teachers-timetable)). `teachingFirst` puts the timetable first when they
  teach the viewer. The reviews follow.
- `Друзья` says how many friends the person has at its end (`friendCount`, `12`) and how many of them are the
  viewer's friends too as the quiet line under the title (`mutualFriends`, the plural `user_profile_mutual_friends`:
  `1 общий`, `3 общих`). Backend's profile carries neither number, so both come from the list behind the row:
  `SocialRepository.userFriends(isu)`, the call of the friends-of-a-person screen with its opt-in gate, demo answer
  and cache. `UserProfileViewModel.readFriends` asks for it only after Backend's profile says the viewer may see the
  friends (`sharing.friends`), beside the card and never as a part of its load: the card does not wait, an earlier
  visit's list (`cachedUserFriends`) shows at once, a failed read is silent and keeps what the row had, a refusal
  (`Forbidden`, the services turned off) takes the numbers away. The shared ones are the people of that list who are
  the viewer's friends: by the viewer's own list when the app has it (`observeFriends`, it follows a friendship that
  changed in this session), else by the relationship to the viewer that Backend puts on every listed profile. The
  list includes the viewer when they are friends. No list, an empty one or no shared friends leave that part out,
  so the row is the plain `Друзья` it was. The own card shows only the count, from the viewer's own list, with no
  call; no new Backend endpoint is involved.
- The card has no section headings, no pills and no filled card: positions and the group moved to the header, the
  birthday to a fact, the friendship to a button, the lesson now to the first fact.
- Someone else's hidden data is simply absent: no hint, no lock.
- The entry (`UserProfileExits`) shares the profile link (only with a `Content` page), copies the ISU and opens user
  screens, the review editor and report, the invitation, author profiles, source links and the person's pages of
  My ITMO and ISU in the app's browser.
- List items have stable keys, so a late part or a vote never moves what is already on screen.

### Reviews

The last section, only with the connection; see
[teacher reviews](reviews.md#the-profile-section). `UserProfileViewModel` runs
one review mutation at a time (`busyId`) and collects
`TeacherReviewsRepository.observeUpdates()` for its ISU, so a save in the
editor, a report or a mutation from another open profile updates the section in
place; such an update also delivers late reviews.

### Loading and failures

- First entry stays on a skeleton until all four parts leave `Loading` (reply
  or cached answer; a cached person without positions settles the lessons part at once). Once one identity is ready while another part loads, a
  3-second deadline (`PART_DEADLINE`) starts; it resets if no identity remains
  ready. Without any ready identity there is no deadline.
- At the deadline the ready page appears and middle blocks are never inserted
  later. Late reviews append at the bottom; a late person or social block stays
  in the repository cache, is not shown and counts as a partial failure; late lessons are dropped for this load, so
  they never reorder the blocks or the buttons. If the page loses its last ready identity, deferred replies apply
  normally again.
- Cache-seeded parts are replaced as replies arrive; only parts declared late
  are deferred. Visible-page retry is silent, incremental and has no deadline;
  retry from a full-screen error starts over with skeleton, seeds and deadline.
- A shown page never turns into a full-screen error until all three requests
  replied. Absent person plus absent Backend profile is `Профиль не найден`
  without retry; other identity failures without a page offer retry.
- My ITMO `NotFound` is quiet when Backend has a profile. Backend `NotFound` or
  `CustomServicesDisabled` hides its block; reviews `CustomServicesDisabled`
  hides the section. Any other failed part with a page shows one partial-failure
  snackbar after all three requests finish.

### Entry points

Android opens profiles through `Nav3AppNavigator.openUserProfile(isu)`, which
opens `AppRoutes.UserProfile` only for an ISU that `UserScreenArgs.profileIsu`
accepts (`1..Int.MAX_VALUE`; My ITMO `Long` ids pass through it). No ISU is
guessed from a name: rows without a usable ISU stay informational, without a
chevron. Sources: social lists and the search in Друзья, the bell, the friend picker,
friends and teachers in lesson and sport details, subject page `Преподаватели`.
Sheets dismiss before navigating. Friend-sport cards stay read-only. A
friendship push sends `AppEntryIntents.ACTION_OPEN_USER_PROFILE`, which
`EntryRouteParser` turns into the profile tab with the person above it; a
`https://<host>/u/{isu}` link does the same ([app-links.md](app-links.md)).

## iOS

The iOS app ([iOS app](../ios.md)) draws Друзья, the person card and another user's friends as SwiftUI screens over
the same view models (ADR 0031), in `iosApp/Sources/Features/Social/`; `Routes+Social.swift` maps the three routes
to `.swiftUI` targets and the Профиль root is the me tab ([profile tab](me.md#ios)). What differs:

- Entries: the Профиль tab, Сегодня's bell, a friendship push and a `/u/<ISU>` route; `https` links do not reach the
  app yet ([degradations](../ios.md#degradations)).
- The search is the kit's `ItmoSearchField` under the header (the navigation bar's drawer would put it above the title).
- Sharing goes through `SocialShares` and `PlatformActions`. The invitation links to the public site.
  Copying the ISU shows `person_isu_copied`, since iOS confirms nothing itself.
- The report of a review is a SwiftUI sheet over `ReportReviewViewModel` (`AppRoutes.ReportReview`), the review
  editor one over `ReviewEditorViewModel` ([reviews](reviews.md#ios)).
