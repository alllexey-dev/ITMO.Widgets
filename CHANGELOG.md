# Changelog

Reference documents in `docs/` describe the current state; this file records
what changed and when. Unreleased entries describe local development, not a
publication or deployment.

## Unreleased

- Sport: `Запись` shows the lessons after the published two weeks only when the server expects them, and none after the
  end of the sport term. The app used to copy every lesson two weeks ahead, so in late December it offered lessons that
  never came. Lessons for passing the standards are predicted too. Without the services only published lessons are
  shown ([docs](docs/features/sport.md#offer-policy)).
- Android: `Цвет` in `Оформление` shows three colours in a row on every phone. On screens such as 1080 px at 420 dpi the
  third one did not fit by a pixel and the colours stood in two columns with an empty third.
- README: the app as it is in 2.4, with whole phones in their real proportions, a home screen with widgets, the route to a
  room as an animation, and the features in the order people use them. No year recap: it is temporary.
- A lost consent to the services no longer leaves the app connected on the phone and refused by the server: it is sent
  again until the server confirms it. If the account was deleted elsewhere, the connection turns itself off.
- After the ITMO.ID sign-in has expired, background work no longer calls the server without a sign-in every hour.
- iOS: BARS no longer asks to sign in again after the app was restarted. ITMO.ID's sign-in without `Запомнить меня`, or
  through VK ID or Yandex, was forgotten with the app's process, and the next BARS renewal, 30 minutes later, lost the
  session. The app now restores it from the Keychain, for the sites of `Сервисы ИТМО` too. Whoever already lost the
  session signs in once more.
- Android: `Год в ИТМО` opens on web views without profiles, such as the one of Huawei phones (Chromium 114), instead
  of asking to update `Android System WebView`.
- An engine too old for `Год в ИТМО` gets `Обновите приложение «Android System WebView»` and no longer
  `Не удалось загрузить`.
- A slow or missing network during the BARS renewal shows `БАРС: не удалось загрузить` with `Повторить` in
  Зачётка, no longer `БАРС: сессия истекла`. `Повторить` in the BARS sign-in keeps the ITMO.ID sign-in after a network
  error and clears it only after a refused one, such as another account.
- The bell preserves the original capitalization of BARS checkpoint names on Android and iOS. For example,
  `ДОМАШНЕЕ ЗАДАНИЕ` no longer appears as `дОМАШНЕЕ ЗАДАНИЕ`.

## 2.4.2 — 2026-12-26

- A room keeps its letter and its whole part everywhere: `1122а`, `1120б/3`, `1220/12`, `1215-1`. The widgets, Сегодня,
  the lesson sheet, exams and schedule change notifications cut them to `1122`, `1120`, `1220/1` and `1215`, and
  another room may have that number. `Год в ИТМО` counts such rooms apart
  ([#906](https://github.com/alllexey-dev/ITMO.Widgets/issues/906)).
- The sheet of a lesson with a meeting has `Скопировать ссылку на встречу`; `Видео` still opens it
  ([#907](https://github.com/alllexey-dev/ITMO.Widgets/issues/907)).
- Зачётка of a student with several programmes (a transfer, a master's degree after a bachelor's) has a row over the
  list that picks one, and remembers it until sign-out. Before a choice it opens the one My ITMO marks as current
  ([#908](https://github.com/alllexey-dev/ITMO.Widgets/issues/908)).

## 2.4.1 — 2026-12-25

Android only; the iPhone app stays at 2.4.0.

- The campus map no longer crashes when it opens or shows a panel no taller than its collapsed part: a room
  that cannot be booked, a route, "the room is not on the plan". Material dropped the sheet's collapsed position while
  the sheet was still on its way to it.

## 2.4.0 — 2026-12-25

- [`Год в ИТМО`](docs/features/recap.md) on Android and iOS: the student's year as a full-screen page of glowing lights,
  with a picture and a video to share. It opens from a card on Сегодня, where "2026" gathers from lights once, and from a
  row in Профиль; the card can be closed for good, the row stays. The year is
  collected on the phone from the schedule, the record book, the sport points and ITMO's own recap, and Backend adds
  friends and ITMO.Widgets; Backend also switches it on. The demo session shows an invented student. The source of its
  city, OpenStreetMap, is named in `Лицензии`.
- New [campus map](docs/features/map.md) on Android and iOS: the plans are the ones published in the ITMO.Widgets
  editor, drawn by the app in its own light and dark look, with walls that rise as you zoom in. The plan fills the
  screen under floating controls; pinch, one-finger zoom, turning and tilting work, and a compass puts the plan upright.
  Another floor or a tap on a room leaves the camera where it was. The panel at the bottom follows the finger, the
  floors can be slid through, a tap also picks lifts, printers, food and other marks, and a route names the lift. The
  map opens at once from the stored plans and updates itself when a building changes. A seat on the plan is booked like
  a room, its card and form naming the room it is in
  ([#814](https://github.com/alllexey-dev/ITMO.Widgets/issues/814), [ADR 0053](docs/adr/0053-published-plans-native-map.md)).
- iOS: the sign-in page of connecting an agent or an MCP server no longer freezes the app when the keyboard appears.
  The fix of 2.3.0 did not reach the place where the sheet under the page measured itself: its height still counted
  the keyboard and it re-laid out without end until iOS killed the app
  ([#613](https://github.com/alllexey-dev/ITMO.Widgets/issues/613)).
- Android design clean-up after a pass over every screen: sheet titles sit on the line of the close button, sheets share
  16 dp sides, two buttons in a row are equal halves, the chosen filter chip is in the app's accent everywhere, neutral
  tiles, avatars and pills stay visible on a sheet's cards, quiet text on a coloured card is readable, sections have one
  kind of heading. Screens that opened with a spinner show the skeleton; empty and failed states have their icon.
  An action that deletes, signs out or cancels is red, and so is its confirmation; at the foot of a form the main button
  is the last one. A request's sheet is titled with the request's name.
  The warning of `Устройства` in Профиль has the warning colour, `Принять` is the filled button in people search too,
  payout amounts are as strong as in `Оплата обучения`, and past years of `Стипендия` no longer repeat each month above
  its only payout ([docs](docs/design.md)).
- On Android and iOS: a withdrawn request's pill is neutral, not green; the app's own statuses are lower-case (`оплачен`,
  `на проверке`, `бета`); one-sentence hints have no full stop; the site is `My ITMO` in the booking texts too. On iOS
  the icons of the `Сервер ITMO.Widgets` settings are on neutral tiles, as in the other settings.
- Профиль and Заявки и справки exclude rejected requests listed as `Обработана` from the count in work.
  The list keeps the original label and marks refusals in red, including comments with a comma or dash after
  `Заявка отклонена`. The sheet names a confirmed refusal in the heading, even without an office comment.
- On Android and iOS the [link editor](docs/features/resources.md#audience-preview)
  shows the share of each group found in a spreadsheet. The comparison runs in the
  background when you enter a sheet, even with only me selected. Changing who sees
  the link never restarts it. It starts as soon as the form holds a sheet, also for
  a prefilled clipboard link or a reopened one. Only saving submits the link. `Все потоки предмета`
  is an estimate over the students of other flows who use ITMO.Widgets (`Из других потоков: N из M`),
  and has no percentage when too few of them are known. A flow that is nearly whole in a wider sheet says
  `Есть и другие студенты` instead of `Частично`, and a missing roster says that it did not come from ISU.
  Percentages run from red to green by coverage, independently of the suggestion.
- `Удалить` for an own link is also in the link editor on Android and iOS, not only in the long-press menu.
- The subject page keeps its teachers after the last lesson of the semester: they come from the whole half-year
  of the own schedule, not only from the lessons ahead ([docs](docs/features/subject-page.md#teachers)).
- Choosing who can see a link dismisses the keyboard on Android and iOS so there is room
  for the group list and its suggestions.
- With a paired ITMO.Widgets agent, Android and iOS sync the selected sheet and calculation automatically.
  Settings are shared across the account, not per agent. Scores, rows and manually selected classmates
  stay local. Disconnecting the last agent clears the server copy. See [sheet scores](docs/features/sheet-scores.md#sync-boundary).
- The phone picks up a newly claimed agent after the pairing screen closes. Sheet edits reuse the
  last server reply. A quick disconnect also withdraws the first upload once it is confirmed.
- On Android and iOS, a slow list request no longer undoes a pairing, permission change or
  disconnection on the Devices screen. Signing out clears both device and login lists.
- Pairing and Devices now understand optional agent checks. Existing connections keep their permissions.
  The shared client mirrors the private sheet settings, link audience preview, agent check and sport
  refusal messages, and the disabled session delivery pilot. No sign-in or credentials are sent by this change.
- Disconnecting a client ends the login that was current at revocation, not a stale one from the screen.
  A missing ITMO.ID listing alone no longer counts as confirmation of logout.
- `Стипендия` in Профиль on Android and iOS: like `Оплата обучения`, the row shows no amount, and it opens the
  assigned scholarships with their periods and the payments by month with each month's total; a tap on a payment
  unfolds what it was made of. Earlier academic years fold into `Прошлые годы`. Kept on the phone for offline; the
  masked bank account my.itmo sends is never kept or shown. The row is hidden for a student with no payment and no
  assigned scholarship. The demo shows a few fictional months (#591) ([docs](docs/features/finances.md#scholarship)).
- A paired agent can [wake the phone](docs/features/notifications.md#requested-checks) to recheck
  the schedule, grades, sheet inputs or pass. No extra alert or change to periodic intervals.
  Overlapping checks no longer announce the same change twice, including morning delivery on iOS.
  A sport refusal reported by the agent shows the result without retrying the booking.
- A new scholarship payment reaches the bell and a notification of `Общежитие и оплата` (`Стипендия зачислена` with
  the date and amount; the lock screen shows the title only), found by the background check once a day; the first
  load only remembers the history. Android and iOS
  ([docs](docs/features/finances.md#scholarship-bell-and-notification)).
- Pairing on Android and iOS: when a client needs a newer app, show the update message instead of
  the device limit. Renewing a sign-in still requires a QR ([pilot](docs/adr/0051-agent-session-renewal.md)).
- Pairing links no longer enter saved navigation or input state. If ITMO.ID gives the client
  tokens without a session id, the app requests logout instead of leaving an unusable login open.
- Sheet scores on Android and iOS: a late check no longer overwrites a newly saved total or reports a
  change for a replaced connection. The [local file](docs/features/sheet-scores.md#storage) now dates
  the user's choice separately from the last reading.
- Sport queue on iOS: a booking or My ITMO's refusal now always alerts (a banner with a sound; it respects a Focus), even when
  Backend sends the attempt as a passive notification; an attempt that decided nothing stays at the level Backend
  sent, a passive one without a sound, so a later Backend can make those attempts quiet cards. When the extension's
  time runs out after My ITMO answered, the booking or refusal is shown instead of `Освободилось место на занятии`
  (#792) ([docs](docs/features/notifications.md#ios-sport-alert)).
- Sheet scores: explain when a link is under review or no longer shared. Keep manual totals available and
  avoid starting an analysis against an unpublished edit on Android and iOS.
- Session on Android and iOS: while `Сдано N из M` shows in Зачётка, the hero also names the next exam or credit
  from the own schedule under it, `Ближайший экзамен` with the subject, `пт, 15 января, 10:00 · 1229, Ломо` and
  the consultation before it; a tap opens the subject. The subject page's `Баллы` lists that subject's exam or credit
  ahead and its consultation, each opening the lesson sheet. The schedule is read ten weeks ahead in one request;
  nothing is added when no exam is ahead. The demo has its three exams with consultations in the session (#590)
  ([docs](docs/features/recordbook.md#next-exam)).
- Schedule on Android and iOS: ITMO holidays and common study breaks appear as named date ranges without
  hiding classes, sport or room bookings. The feed corrects the one-week offset in My ITMO when it can be
  checked against the [academic calendar](docs/features/schedule.md#the-feed).
- Android: shared animated disclosures for requests, bookings, scholarships, housing and tuition. Offline rows
  stay legible under their update time. Empty days use compact rows in the schedule and a single empty state on
  Today. Profile, messages, contacts and update notes have clearer headings and fewer icon tiles. Subject tabs,
  friend actions and dialog buttons adapt to narrow screens and larger fonts.
- Native request forms on Android and iOS now go beyond the simple certificates:
  file fields (a document or a photo, uploaded at once, with progress, retry, replace and remove, up to 25 MB),
  repeatable blocks with their own errors, dictionaries searched as one types, several options, and the template's
  own samples to download. Academic leave, expulsion, transfers and reinstatement open only on my.itmo.ru,
  including from search or a restored form. The separate v2 forms also open on the website. A request's
  sheet opens an attached file and shows entered blocks. The upload, the blocks and the two downloads follow
  the site's code and were not yet sent live ([docs](docs/features/requests.md#files)).
- `Новая заявка` on Android and iOS is readable with My ITMO's long catalog: `Поиск заявки` on top finds a request
  by the starts of the words of its name or category, in any order (`спр мест`), and shows each with its category;
  without a query the screen opens with every category folded, `Заказ документов` first, each header showing how
  many requests it has and unfolding its category in place. Long names take at most three lines
  ([docs](docs/features/requests.md#new-request)).
- Room booking on Android and iOS: choose friends as co-bookers and check their names before sending.
  Only My ITMO receives the booking. The participant count stays as entered (#706).
- Campus map on Android and iOS: `Забронировать` and the booking form for every room MyITMO lets the student book,
  the classrooms of `Общий аудиторный фонд` and `Аудиторный фонд факультетов`, the conference and assembly halls as
  well as the coworkings, so no room sends the student to my.itmo.ru any more; the days, the competing requests and
  the participants follow each room's group and category. The demo books its halls and every third classroom in the
  form too, and still sends nothing ([docs](docs/features/map.md#which-rooms-the-app-books)).
- Sport: the day and search keep own bookings and active queues even when the lesson is not open for free
  attendance. Resetting empty results also clears the search. Bound repeats keep their queue without a prototype.
- Спорт: a status area in `Моё` under the points ring on Android and iOS: `Попыток записи: 13 из 25` (in the error
  tone when none are left or My ITMO does not allow sign-ups), the health group as My ITMO names it, and while there is
  a debt `Долг: нужно 20 баллов`, whose sheet tells the points, the special attempts and that visits clear it. A part
  My ITMO did not answer is hidden. The lesson sheet says under `Записаться` that signing up spends an attempt and how
  many are left. A debt also puts `Закройте долг по физкультуре` into Сегодня's `Нужно сделать`, from the answer kept
  by the Спорт tab, with no request of its own (#589) ([docs](docs/features/sport.md#screens)).
- Sport on Android and iOS: the next auto-booking date is an estimate. If the server disables new auto-bookings,
  the app explains that instead of showing a date ([docs](docs/features/sport.md#queue-timing-and-limits)).
- Own room bookings in the schedule, Сегодня and the schedule widgets on Android and iOS: a row of its day with the
  room and the event, `ждёт согласования` until agreed, rejected and cancelled ones left out; never the next lesson
  and not counted; a tap opens the room on the map. `Брони аудиторий` in Настройки -> Разделы turns the rows off
  ([docs](docs/features/schedule.md#room-booking-rows)).
- `Брони аудиторий` in Профиль on Android and iOS: the own room bookings from my.itmo, upcoming first with the
  nearest on top, then the past and cancelled ones folded, each with its room, day and hours, event, organizer or
  co-bookers and status; kept on the device for offline, a fixture in the demo
  ([docs](docs/features/booking.md)).
- Android and iOS: a late [QR pass](docs/features/qr.md#data) reply can no longer bring back a
  previous account's pass after sign-out or replace a newer code from the same session.
- iOS: a placed QR widget gets a new pass in the background: when iOS wakes the app, or the app opens, and the pass
  is older than an hour, the app fetches it again, as Android's hourly refresh does, though iOS decides how often
  that happens.
- Android: pull down on a person card to refresh it. The Profile tab picks up the contact icons from a
  refreshed own card without copying private ISU contact values. On both platforms an earlier lookup can no
  longer bring back outdated contacts after a newer directory response or sign-out.
- Профиль has `Заявки и справки` for every student: the own requests from My ITMO, newest first, with the date filed
  and updated, My ITMO's own status and the office's comment in full, kept on the phone for offline. The row and the
  screen title say how many requests are in work, counting every request whose status is not known to be final.
  The demo shows four fictional requests. Android and iOS.
- A tap on a request opens its sheet: the status, the office's comment, the fields as entered (dates as dates, an
  empty field as `Не заполнено`) and the request's files. A tap on `Заявление` or a ready document downloads it and
  opens it in the system viewer, with a spinner while it loads and the reason when it fails. Opened files are kept
  only in the cache, the last one at a time, and are removed on sign-out. The demo sheets have fictional fields and a
  generated PDF. Android and iOS.
- A status change of an own request reaches the bell and a notification without opening the app: the request's name
  with My ITMO's status before and after (`Справка для военкомата`: `На рассмотрении` -> `Готова к выдаче`), and a
  tap opens the request's sheet. The background check asks My ITMO every three hours while a request is in work,
  otherwise once a day; the first load only remembers the statuses. New channel and switch `Заявки и справки` in
  `Уведомления`. Nothing in the demo. Android and iOS ([docs](docs/features/requests.md#bell-and-notification)).
- `Новая заявка` in `Заявки и справки`: six certificates are filed from a native form, in My ITMO's own names and
  order. The form shows and hides fields as My ITMO says, fills in what My ITMO prefills, picks dates and options
  natively, checks required fields and numbers, then shows the request once more before `Отправить`, which sends it
  once. My ITMO's errors show under their fields, a refusal as My ITMO wrote it. When My ITMO does not answer, the
  app reads the list again and says whether the request appeared, or that it cannot tell, and never sends again by
  itself. A template My ITMO closed shows its reason; one with fields the app does not fill opens my.itmo.ru. The
  demo fills the forms with fictional data and sends nothing. Android and iOS. For developers: routes
  `AppRoutes.RequestCatalog` and `AppRoutes.RequestForm`, the kit's `MultiChoiceDialog`, iOS `AppRouter.close`.
- A request in work can be cancelled from its sheet: `Отменить заявку` asks first, naming the request and saying it
  cannot be undone, then withdraws it once and reads the list again. My ITMO's refusal shows as it wrote it; when My
  ITMO does not answer, the app tells from the list whether the request is gone, or says it cannot tell, and never
  cancels again by itself. The own cancellation is no bell event or notification. `Новая заявка` now lists every
  template of My ITMO's catalog: the ones the app does not file itself open their page on my.itmo.ru, marked with
  the open-in-new icon. The demo refuses the cancel and lists only the native templates. Android and iOS
  ([docs](docs/features/requests.md#cancel)).
- iOS: the QR widget's spoiler draws noise in the code's colours, as on Android, instead of the pass symbol with
  its caption: random modules shaped like the code, a new pattern each hour, also on tinted and clear home screens.
- iOS: the QR widget keeps showing the last loaded pass at any age, as on Android, instead of asking to refresh an
  hour after the pass sheet loaded it; `qr-pass-v1.json` gains `savedAt`, the pass's load time.
- iOS: the QR widget comes in medium and large sizes as well, as Android's resizes: the code and its spoiler are a
  square centred in the tile, and the large tile draws the signed-out and no-pass messages bigger.
- iOS: the QR widget's spoiler can be your own picture, as on Android: `Изображение спойлера` in the pass settings
  opens the photo picker and a square crop with rotate; `Сбросить изображение спойлера` brings the noise back. The
  picture stays on the phone, survives sign-out as on Android, and shows in full colour; tinted and clear home
  screens keep the noise.
- Android and iOS: the connection step and consent sheet explain that on new server accounts accepted friends
  see the day and month of birth. Existing accounts keep their audience, including an unchosen (hidden) one (#736).
- Сегодня: the route button of a lesson names the building in short, `1506, Кронва`, like the lesson rows.
- Campus map: the card of a room MyITMO lets students book shows the bookable days and the picked day from 08:00 to
  23:00 in half hours, free and busy, with the free time in words; a new place chip `Можно забронировать` lists such
  rooms. Other people's bookings reach the app only as busy times, never cached; in the general classrooms someone
  else's booking that is not agreed yet leaves the time open, as on my.itmo.ru. Reads retry MyITMO's occasional
  HTTP 500. The demo offers its coworkings and meeting rooms with made-up busy hours.
- Campus map on Android and iOS: `Забронировать` on a coworking or meeting room, the quiet coworking included (MyITMO's
  group of coworkings and meeting rooms), opens a form with the day, start and end, name, participants and phone
  (prefilled from my.itmo); the app checks my.itmo.ru's rules before sending, says that staff will decide the booking,
  names the room and time for a last check, sends once, and after a lost answer looks for the booking
  in `bookings/my` instead of sending again. The card lists the student's own bookings of the room with
  `Отменить бронь`, which `Брони аудиторий` has too. The
  demo refuses writes ([docs](docs/features/map.md#booking)).
- Android, foldables: the ITMO.ID and BARS sign-in pages survive a fold or unfold (any activity recreation): the
  page the user was on loads again instead of a blank screen (ITMO.ID) or a fresh sign-in page (BARS). The campus map
  keeps its zoom and pan across recreation, and after process death also reopens the building, the floor and the
  selected room instead of the lesson's room.
- Android, foldables and tablets: on a window at least 840 dp wide and not phone-short (an unfolded book-style
  foldable, a tablet) the tabs move from the bottom bar to a navigation rail at the start side, centred along its
  height, with the demo banner under the content beside it; phones, in landscape too, and flip phones keep the
  bar. The shell provides the window's size classes to every screen as a plain model (ADR 0045).
- Foldables and tablets: on a window wider than 640 dp the content of every tab and pushed screen is a centred column
  of 640 dp beside the rail instead of stretching to the edges; the headers and the background still span the window,
  the pagers (Расписание's weeks, Спорт, a Зачётка subject) still swipe from either edge, the campus map stays full
  width with its search and bottom card capped, and `Оформление` fits five colours to a row there. On iOS the same cap applies to
  the screens on the shared scrolling column and to `Оформление`'s colours (#724).
- Android: two panes on an unfolded foldable or a tablet (where the rail is): a list (Зачётка, Расписание,
  Профиль, `Настройки`, `Друзья`, a person's card, `Устройства`, `ИСУ`) sits beside a placeholder until something
  is opened, then beside the screen it opened; Back closes the second pane first, folding turns the pair into a push
  and unfolding pairs it again. Сегодня, Спорт, the campus map, the ITMO browser and the app update keep the whole
  window ([design](docs/design.md#two-panes), [ADR 0045](docs/adr/0045-adaptive-layout.md)).
- Android, flip phones and phones in landscape: on a window under 480 dp tall (a flip phone's cover screen, about
  360 x 374 dp) the tab roots' header is 48 dp instead of 56 dp and scrolls away with the content, coming back on a
  scroll down; the bottom bar shows its icons without labels at 48 dp instead of 64 dp (TalkBack still reads each
  tab's name); the demo banner keeps to one line. On the cover screen the content of Сегодня under the demo banner
  grows from 206 dp to 230 dp, 278 dp once the header has scrolled away. The `Пропуск` sheet fits the code to the
  height left under the holder (down to 160 dp), so the whole code shows without scrolling there and on a phone in
  landscape (ADR 0045, #728).
- Android: restore the pass image and tap action after an interrupted QR widget animation.
- A delayed schedule response no longer replaces a newer lesson, its type or an empty day.
  On Android the minute tick also keeps a newer [schedule widget](docs/features/widgets.md#schedule-widgets)
  snapshot, lesson colours and next refresh time.
- Android widgets: from Android 12 every widget declares its default cells (`targetCellWidth`/`Height`: the cards
  and the day 4 x 4, the next lesson, the list and sport 4 x 2, the QR pass 2 x 2) and a largest size
  (`maxResizeWidth` 640 dp, the QR pass 400 x 400 dp). The QR widget redraws from its cache when it is resized and
  keeps a 4 dp margin instead of 8 dp below 140 dp, so the code is as large as a small widget allows; its reveal and
  spoiler are unchanged.
- `Обратная связь` opens the ideas board at its new address, `widgets.alllexey.dev/ideas/`. Released versions keep the
  old one, which redirects there with the same prefilled form
  ([#890](https://github.com/alllexey-dev/ITMO.Widgets/issues/890)).

For developers:

- Added an isolated [Android debug screen](docs/features/debug.md#one-day-coach-booking-check)
  to test consent and outcomes for a single coach booking. It is not connected to a live calendar.
- iOS snapshot tests wait for the alternative sign-in and bell sheets to appear before timing layout.
  A slow first presentation could otherwise leave a control missing in the image.
- On iOS, the QR widget integration test starts the pass model without presenting an extra window.
  The separate UI tests still exercise the sheet. Snapshot windows no longer request keyboard focus.
- The iOS CI job limits Xcode build concurrency, stops the embed phase's Gradle daemon before
  booting the simulator and runs the built test plan without resolving Swift packages again.
- The [agent renewal pilot](docs/features/connections.md#delivery-recovery) now signs, seals and
  publishes a test offer. A restarted phone can check for a lost reply and resume the same request.
  Normal QR messages are unchanged and the apps still renew by QR.
- For developers: `scripts/sync-backend-contract.sh` reads Backend's contract from either layout of the commit it is
  given: `contract/` at the root since Backend's Go port, with the version taken from the nearest release tag, and
  `src/test/resources/contract/` with the `build.gradle.kts` version for a commit of the Kotlin Backend. The
  vendored copy now tracks Backend 1.24.0; the JSON fixtures and OpenAPI snapshot are unchanged.
- For developers: route `AppRoutes.Scholarship`, entry action `ACTION_OPEN_SCHOLARSHIP`, `AppIcon.ACCOUNT_BALANCE`;
  MyItmoApi 2.8.0 (`getScholarshipPayouts`, `getScholarshipAssignments`).
- For developers: new module `:shared:feature-requests` and route `AppRoutes.Requests`.
- For developers: `AttachmentFiles` moved from `:shared:feature-messages` to core (`core.files`), one cache folder per
  feature (`AttachmentFolder`); the FileProvider keeps `isu-files` and gains `request-files`. New route
  `AppRoutes.RequestDetails`.
- Screenshots rendered in English or pre-reform Russian (`-Pshots.locale`) format dates in that language as well:
  the app language the shared formatters read now follows the capture's locale, so birthdays on Today read
  "Tomorrow, 8 September" instead of Russian month names.
- Screenshot tests capture the shell and the five tab roots in three foldable windows (unfolded 840 x 700 dp, a flip
  phone's cover 360 x 374 dp and its tall inner screen 360 x 880 dp), and a shell test recreates it at a wider window
  and back with the tab and the back stack kept.
- For developers: CI resolves Maven Central through Google's mirror first (an init script the setup actions put
  into the Gradle home), so a job that misses the Gradle home cache no longer fails on Maven Central's 429.
- For developers: the nightly `ui plain 0/6` shard no longer fails now and then in
  `MainActivityDeepLinkTest.routeRunsOnceAcrossRecreation`: Back on the QR pass sheet waited for the focus of the
  activity's window while the sheet's dialog, restored a moment later, held it. The test now sends Back to the sheet's
  window. The `ui` shards also upload Espresso's screenshot of a failed view action.
- Fewer Android screenshot baselines: 1622 phone baselines become 1215 (148 MB to 115 MB). The `dark-narrow`
  appearance is gone, since `green-narrow` already checks the narrow layout, and 27 kit previews that repeated a
  screen's state or another kit preview are gone from `shared/designsystem`.
- Fewer iOS snapshot baselines: 1080 become 689 (177 MB to 107 MB). A snapshot records light only unless its test
  opts in: dark stays on the anchors (Сегодня, the schedule feed and lesson sheet, the pass sheet, Профиль, the
  widgets) and the screens about colour, AX1 on rows, forms and long texts, and dark AX1 only on the widgets
  ([docs](docs/testing.md#ios-snapshot-appearances)).
- For developers: an iOS test that hangs no longer stalls `scripts/ios/test.sh`: each test has an execution time
  allowance (2 minutes, 10 in `ui`), after which it fails with a spindump in the result bundle and the run goes on
  ([docs](docs/testing.md#ios-test-timeouts)).
- For developers: in CI `scripts/ios/test.sh` says every 5 minutes of the build what the runner is doing (load, swap,
  the heaviest processes), so an iOS build that stalls until the job's time limit shows where it stood
  ([docs](docs/testing.md#ci)).
- For developers: in CI `scripts/ios/test.sh` links the Kotlin framework before `xcodebuild` and stops the Gradle
  daemon, so the two heaviest parts of the iOS build take turns on the 7 GB runner instead of freezing it
  ([docs](docs/testing.md#ci)).
- For developers: in CI `scripts/ios/test.sh` boots the simulator before the tests and, when the tests print nothing
  for 5 minutes, says the load, the heaviest processes and where the host app stands; a job stopped by its time limit
  uploads its results too ([docs](docs/testing.md#ci)).
- The iOS BARS cookie export test uses a private WebKit store in memory. It no longer clears the simulator's
  sign-in cookies or waits for WebKit to write them to disk (#737).

## 2.3.9 — 2026-12-13

- The schedule no longer empties itself when the last successful refresh is more than a day old: offline or while
  MyITMO is down, the feed, Сегодня and the widgets keep the last known lessons. The schedule cache decodes each day
  once and wakes only the screens whose days changed, and the feed joins lessons with changes off the main thread.
- A website among a person’s contacts shows a globe instead of the link icon.
- Your own profile card no longer shows the «это вы» pill.
- The app's browser of ITMO sites: BARS and Физика sign in with ITMO.ID by themselves, the LMS opens the student
  cabinet signed in (its sign-in returned to a host the browser blocked), `Версия для ПК` shows a site's desktop
  layout and is remembered per site, pages laid out by the screen height (My ITMO's sidebar) are no longer empty
  or cut off, and pages without a background of their own are white
  ([ADR 0044](docs/adr/0044-browser-page-scripts.md)).
- Android 17: the widgets gallery and widgets with a status pill no longer crash; the pill colour is a tint of
  its rounded background on Android 12 and later.
- Android and iOS can display the interface in English, including widgets and notifications. The app follows the
  selected system language and uses Russian as its fallback ([ADR 0042](docs/adr/0042-app-localization.md)).
  «Язык» in the settings opens the system's language choice on Android 13+ and iOS.
- Pre-reform Russian («Русскій дореформенный»), with the old orthography and archaic words, in the system's
  language list on iOS and in the app's own «Язык» choice on Android 13+, where the system list omits it
  ([ADR 0043](docs/adr/0043-pre-reform-russian.md)). It covers the whole app except the debug screen, Siri phrases,
  the consent and licence texts and the way back to «Русский».

- Home Screen widgets and their previews on Android and iOS follow the light, dark or system mode selected in
  `Оформление` while `Виджеты в цвет темы` is on.
- `Мои контакты`, a native screen on Android and iOS: the own e-mails, phones, sites and social networks of the ISU
  profile, read and changed on the phone with the user's own ISU session; the row of Профиль pushes it instead of
  opening ISU's page in the app's browser. A new contact picks its kind, then one field; a contact of the list is
  changed or deleted (after a question). E-mails, phones and sites are added anew and the old one deleted after ISU
  took the new one; a social network is saved with the page's own form. ISU's refusal is shown as ISU wrote it.
  Nothing goes to Backend or to disk; the demo edits fictional contacts in memory. `IsuWebClient` writes for the
  first time (ADR 0037 amended), only on the user's tap ([My contacts](docs/features/my-contacts.md)).
- The Telegram and VK marks, on Android and iOS: the plane and the letters alone, without the disc and the square
  they were cut out of; the icon row of the person card puts Telegram, VK, mail, then phone first, as its contact
  lines do.
- Person card contacts: an e-mail address typed into another field is mail, a link in My ITMO's Skype field (mostly
  Strava profiles) is a site, and a full Russian number reads `+7(921)123-45-67` instead of My ITMO's
  `+7(921)1234567`.
- `Сервисы ИТМО` in Профиль replaces the `ИСУ` and `My ITMO` rows, on Android and iOS: `My ITMO` and
  `ИСУ` as two cards, then `Ещё` with БАРС, Helpdesk and the physics courses. A student of the faculty ФПИиКТ (a
  group whose name starts with the Latin `P`) also gets se.ifmo.ru and LMS кафедры ВТ there. The groups are read
  on the phone from the `groups` claim of the ITMO.ID id token, so this needs no ITMO.Widgets server; the profile
  Backend returns decides only when the token names no group. The header of Профиль takes its group line from the
  same source, so it shows without the server too. The groups are not sent anywhere. A site opens in the app's browser signed in with
  the phone's ITMO.ID session; the app still injects nothing into pages. Without that session the screen offers
  `Войти через ITMO.ID`. The ISU screen gains `Сайт ИСУ`, and `Открыть ИСУ` of the Wi-Fi sheet opens the app's
  browser ([ITMO websites in the app](docs/features/itmo-web.md)).
- The app's browser: `AppRoutes.MyItmoWeb(path)` becomes `AppRoutes.ItmoWeb(url)` and `MyItmoWebPolicy` becomes
  `ItmoWebPolicy` with the hosts of `ItmoSite`; the bar shows the page's title and host, the menu has forward, open
  the current page in the browser, copy link and share; files download into the app's cache and open in the system
  viewer (only the last one is kept, sign-out deletes it); forms can pick a file on Android; iOS shows the pages'
  `alert` and `confirm`. Pages get no camera, microphone or location.
- Профиль, redrawn on Android and iOS (design lab `profile-2026-12`, take 3): groups of rows without headings and
  subtitles, a row's state at its end. The identity row opens the own person card and its ISU copies on a tap;
  `Мои контакты` under it shows the kinds of contacts ISU has as small marks and opens ISU's contacts page in the
  app's browser (`Изменить`, or `Добавить` with none). `Сервисы ИТМО` carries two round buttons, My ITMO and
  ИСУ, that open them past the hub; the links group became the row `О проекте`, which opens «О приложении»
  and carries the Telegram channel, GitHub and `Написать нам` (was `Обратная связь`) as buttons; without the server
  `Друзья` is one row with `Сервер не подключён` and `Подключить` instead of the gate card. On a narrow screen or
  with a large font the status and the buttons go under the title. `ProfileEntry.subtitle` became `status`
  ([Profile tab](docs/features/me.md)).
- The ITMO websites have their own marks in the hub, on the ISU screen and in Профиль: My ITMO's triangles, the
  ITMO letter for ИСУ, thin bars for БАРС (the same glyph on both platforms), a lifebuoy for Helpdesk, the physics
  faculty's mark, the VT duck for se.ifmo.ru and the duck in a graduation cap for its LMS (`AppIcon.BRAND_*`;
  symbol images on iOS, as large beside SF Symbols as the drawables are beside Material Symbols).
- Person card, redrawn on Android and iOS (design lab `profile-2026-12`, take 3): the header at the leading side
  (a 64 dp avatar, the name, the position or group line, the ISU with copy) instead of the centred one; two compact
  buttons, the main thing the viewer can do and the other (`Написать` and `В друзьях` for a friend, `В друзья` and
  `Написать` for a stranger, `Принять` and `Отклонить` for a request, `Написать отзыв` and `Написать` for a
  teacher); a centred row of icon links, `My ITMO` and `ИСУ` first (that person's page there,
  `https://my.itmo.ru/persons/<isu>` and `https://isu.ifmo.ru/person/<isu>`, in the app's browser; the demo session
  cannot open them, and ISU's sign-in can land on its start page on the first open), then an icon per contact; one
  card of facts as plain lines, with the lesson a teacher gives now as its first line (`Сейчас: ауд. 1506, до
  13:10`) instead of a filled card. `Написать` opens the person's Telegram, else mail or VK. A tap on `В друзьях`
  asks and removes the friend; the `Удалить из друзей` row is gone. `Подробнее` opens the rest of the facts and
  every contact value as a line that a tap copies, as dense as the other facts. The section headings, the role
  pills and the contact rows are gone ([person profile](docs/features/social.md#person-profile)).
- Person card: the `Друзья` row says how many friends the person has and how many are shared with the viewer (`12`
  at its end, `3 общих` under the title) once their list is known; the own card shows the count alone. The numbers
  come from the list the friends screen already loads, so a person who hides their friends has neither.
- Person card contacts: a Telegram, VK, X, Facebook or LinkedIn profile link typed into another field of My ITMO
  (most often `t.me/<handle>` in the site field, 22 of 58 Telegram contacts in a survey of 1124 cards) is shown as
  that service with `@handle`, not as `Сайт`; other pages of those hosts stay websites, and the same contact from
  two fields is one row ([ADR 0039](docs/adr/0039-person-contacts.md)).
- Person card contacts, on Android and iOS: the contact lines leave `Подробнее` and close the facts card in the
  order Telegram, VK, mail, then the rest as My ITMO lists them. One or two contacts show outright; with three or
  more only the first shows, then `Ещё 2 контакта` with a chevron, which opens every contact and goes away. The row
  is as dense as the contact lines and is one button for a screen reader
  ([person profile](docs/features/social.md#person-profile)).
- `Учётная запись ВТ` in `Сервисы ИТМО` -> `Ещё`, right after se.ifmo.ru and, like it, only for a student of the
  faculty ФПИиКТ, on Android and iOS: a sheet with the login and password of the VT department's services
  (se.ifmo.ru and helios), read on the phone from `se.ifmo.ru/passwd` with the phone's ITMO.ID session every time
  it opens. The password is dots until the eye button, copies are marked
  sensitive, and one line copies `ssh s123456@helios.cs.ifmo.ru -p 2222`. Nothing is stored or sent to Backend;
  without the ITMO.ID session the sheet offers `Войти через ITMO.ID`, a student without the account sees
  `Учётной записи нет`; the demo user is not of that faculty, so the demo has no row
  ([VT account](docs/features/se-account.md)).
- `IsuWebClient` and the new `SeWebClient` share the redirect walk `ItmoIdWebWalk` (ADR 0037, amended); the rows of
  the Wi-Fi sheet are now the kit's `ValueRow`, `ValueRowButton` and `HiddenValue`, on iOS `ItmoCredentialRow`.

- Android and iOS: the schedule's week strip colours each lesson dot by its type, in start-time order.
- The recordbook counts physical education as passed at 100 credited sport points, including at least 60
  from attendance, while the official result is pending.
- Android and iOS: adjacent current lessons share one tinted card in Сегодня and the schedule, with a thin divider and a
  separate countdown for each lesson.
- Sport queue pushes read My ITMO's refusal, on Android and iOS: the server answers it with code 137 on HTTP 400,
  which the app took for "no decision", so a refused lesson was retried up to ten times instead of cancelling the
  queue entry with a notice (attempt reports showed it as `FAILED` / `myitmo_error`). "No free places" as the only
  reason keeps the entry waiting; any other reason cancels it. MyItmoApi 2.5.2 carries the rule; the iOS extension
  has its Swift twin.
- A refused sport lesson that the personal calendar already has (another phone of the account, or the student, booked
  it first) is marked satisfied without a refusal notice; its attempt report is `SKIPPED` / `already_booked`.
- Cancelling a sport booking no longer shows an error after My ITMO has cancelled it: the server answers a withdrawal
  with a null result, which MyItmoApi 2.5.0 and 2.5.1 reported as a failure.
- iOS: `AppStoreScreenshotsUITests` captures the App Store screenshots from the demo in Russian, and the Debug launch
  argument `-itmoStoreScreenshots` hides the demo banner for them, as the Play screenshots hide it.
- The invitation button on the person card shows `Пригласить в` followed by the ITMO.Widgets mark on a white disc on
  Android and iOS. The buttons stack when the invitation and review actions need more room.
- Invitations from the person card and people search share `https://widgets.alllexey.dev/` on Android and iOS.
- iOS: the widgets gallery keeps its side margins when the Lock Screen preview loads on narrow iPhones.
- Birthdays ([ADR 0041](docs/adr/0041-birthdays.md)), on Android and iOS, with the Backend that serves them: `Кто
  видит` has a fourth choice, `День рождения` (`Друзья` or `Никто`, `Не выбрано` at first, which hides it); the bell
  asks once `Показывать друзьям день рождения?`; the person card shows `День рождения 12 марта`; friends' birthdays
  of the coming week are the section `Дни рождения` of Сегодня. Only the day and month are kept, never the year.
  The app's copy of Backend's contract is not synced yet (`scripts/sync-backend-contract.sh` needs the Backend
  commit).
- The physical education score ring in the recordbook turns solid green at 100 credited points or more, as in Спорт,
  on Android and iOS.
- Android and iOS: the now marker on the lesson timeline stays fully visible near row boundaries, including when one of
  two overlapping lessons ends.
- README: iPhone installs from the App Store (2.3.8 was released there on 2026-12-04); the unsigned `.ipa` stays as
  the second option, and the note about missing push and sport auto-booking through the agent now speaks only of
  that build. `docs/product/releases.md` records the App Store listing.
- Nightly `build-health` runs again: the dependency-analysis plugin goes from 3.20.1 to 3.21.0. 3.20.1 crashed in
  `:shared:core:computeActualUsageAndroidMain` (`Empty collection can't be reduced` in its new search for the lowest
  common ancestor of KMP source sets), so the advisory report was missing in every nightly since 2026-11-11.
- Сегодня is the day on one rail, with no big card for one lesson: the lessons that are over fold into one line
  each, the rest follow as the timeline, and `Завтра 2 пары, с 10:00, 1404` is its last line, which opens the
  schedule on tomorrow. The next lesson says `через 15 мин` within the hour, a running window `Окно, ещё 1 ч 40 мин`.
  A button only while a lesson matters: `Подключиться` on an online lesson from half an hour before it, the place
  itself (`1506, Кронверкский пр., 49`) as the way there from half an hour before an in-person lesson to a quarter
  of an hour into it; never for tomorrow. Once today is over, tomorrow's lessons follow under `Завтра, вторник`; a
  free day says `Сегодня пар нет` over them. Then `Нужно сделать` as rows with a small button and `Дни рождения`,
  two people and `Ещё 3 на неделе`. Android and iOS.
- The bell no longer shows a mark as new after its subject was opened, for example by a tap on the notification: an
  event read at its home is neither counted on the bell nor listed under `Новое` (`BellItem.read`). Android and iOS.

## 2.3.8 — 2026-12-04

- iOS: `Удалить аккаунт ITMO.Widgets` opens the deletion screen. The route had its SwiftUI screen but no feature
  in `IosRoutes`, so the router treated it as a key without an iOS screen and the tap did nothing; this is how
  2.3.7 (20307) was built. `RouterTests` caught it on `master`, where the run was already red.
- A new app icon on Android and iOS: the old shapes put on a grid, a dot, two arcs and a circle, in My ITMO's
  colours. The sign-in screen draws it on its tile without the white disc, lighter in the dark theme. Android: the
  launcher icon has a monochrome layer, so it follows the wallpaper's colours where the launcher offers themed
  icons (Android 13+).
- Android: the app no longer crashes on launch when a connected client's ITMO sign-in ends within 7 days or is
  closed. The reminder notification resolved its texts through Android resources, and `strings_connections.xml` was
  not exported to them (`No exported string "connection_reminder_closed"`), on every launch since 2.3.0. The file
  is exported now, and `NotificationStringsTest` fails when a file that builds a notification uses a key Android
  cannot resolve. iOS was not affected.
- Account deletion in the app (App Store 5.1.1(v)): `Удалить аккаунт ITMO.Widgets` opens a screen with what is
  deleted and what stays, a fresh ITMO.ID sign-in of the same account confirms it, then `DELETE /api/users/me` with
  that sign-in's token, the opt-in off and the ordinary sign-out; the site page stays for requests without the app.
- iOS widgets outside full colour: on a Mac desktop behind another window (vibrant) and on the tinted and clear Home
  Screen (accented) the system keeps only each pixel's strength, so the current lesson card, the cards arrow, the day
  widget's now chip and the sport row became solid light plates that hid their text. The widgets now draw white at a
  few opacities there: text opaque, cards and buttons as faint washes, the current lesson a stronger one; full colour
  is unchanged. Snapshot tests draw each widget in both modes with the alpha treatment.

## 2.3.6 — 2026-12-02

- Sport queue pushes: the phone tells Backend what became of each pushed attempt (`POST /api/sport/attempts/report`:
  booked, refused, full, failed with `network`, `timeout`, `auth` or `myitmo_error`, skipped as `lesson_ended` or
  `malformed`, with the receive, start and finish times and, on Android, the FCM priorities), so a push that never
  arrived can be told from one that could not book. Android queues each report as its own network-bound work outside
  the push chain (kept two days, at most 50); the iOS notification service sends it best effort and drops it when it
  fails. Diagnostics only: booking is unchanged. The consent list now names the attempt results.
- Android: the work that handles a push (a sport booking, a friendship event, every type) is expedited from
  Android 12 (API 31), so it starts at once and finishes on an idle phone at night. As ordinary work it ran in Doze
  only for the few seconds a high-priority push allows and was then stopped until the phone woke up: 42 auto-sign
  entries used all ten night pushes without booking. Out of expedited quota the push still runs as ordinary work;
  below API 31 nothing changes (no foreground service). The work's input also keeps the time the push arrived.
- Self-hosted agents are open to every user (alllexey-dev/itmo-widgets-backend#84): the README no longer calls itmo-widgets-agent a
  closed beta, and the pairing error for a 403 says «Сервер сейчас не подключает такие устройства» instead of
  «Такие устройства пока недоступны для вашего аккаунта», since Backend no longer gates agents per account. The
  error stays for a client kind switched off on the server or a suspended client app.
- Copy: 21 strings no longer join two sentences with a dash (sport queue sheets, new-device notifications, sign-in,
  the unsupported-version screen, a few hints); the dormitory texts name the site `My ITMO` instead of `my.itmo`.
- iOS on a Mac: the schedule widgets (day, cards, next lesson, the classic list) no longer stay on the grey system
  placeholder. macOS draws and archives every entry of a widget timeline at once, and the timeline's tick every five
  minutes (about 140 entries per widget) took more processor time than the extension is allowed (16 s of 20, four
  `cpu_resource` reports on 2.3.3 and 2.3.4). On a Mac one tick per half hour is kept: the now line and the lesson
  progress move in half-hour steps there, the countdown stays live, and an iPhone and an iPad keep every tick.
- iOS: the app is no longer killed in the background with `0xdead10cc` (TestFlight crash reports of 2.3.0-2.3.3:
  launched by the system after the phone was switched on, or left overnight, and killed while a token refresh
  waited for the network). iOS kills a process that is suspended with a lock on an App Group file, and
  `locks/myitmo-refresh.lock` was held across the refresh request with nothing keeping the app awake. The file lock
  is now taken inside a UIKit background task (`SuspensionGuard`, `ExpiringSuspensionGuard`, `UiBackgroundTime`): the
  app stays awake while the file is locked, and when that time runs out the refresh is cancelled and the lock
  released before the app is suspended; the refresh then fails like a network error and is tried again later.
- Person profile: a long press on a contact copies the value the row shows, on Android at once (with a haptic; the
  system or a toast confirms it) and on iOS through a `Скопировать` menu; a tap still opens its destination. Plain
  text contacts (Skype, unknown shapes) can be copied too. Kit: `ListRow` takes `onLongClick` and `onLongClickLabel`.
- The 2.2 line is closed: the `release/2.2` branch, which never left the `v2.2` tag, is deleted, and
  `scripts/ship-check.sh` checks that the head installs over the tag instead of the branch.
- Release tooling: `scripts/check-play-policy.sh` checks every `github` release APK that is there, the universal one
  or the per-ABI ones, and `docs/release.md` runs it with `SKIP_BUILD=1` after the release builds. Without that the
  script built the universal APK itself and replaced the per-ABI APKs of the release.

## 2.3.4 — 2026-11-29

- Sheet scores: the total's step no longer moves when a total is chosen. `Откуда брать итог` lists every total in its
  own place with a mark on the chosen one (a radio button on Android, a check on iOS); a tap moves the mark and the
  number in `Ваш итог`, whose card is now the same height for every total. Before, the chosen total left `Другой итог`
  for the block on top, the previous one fell back into the list and the block changed its height. The AI has one
  washed card `Формула ИИ` that is always first: `Посчитать с ИИ` while there is no rule, then the rule as a total to
  choose with `Итог преподавателя`, `Как считает` and `Пересчитать`; it was a card, a plain row or the block on top
  depending on the state. `Пересчитать` keeps a total chosen by hand, a picked column stays in the list when another
  one is picked, the same sum finished again is the saved total, and `Проверьте: …` stands on the automatic total's
  row. `ItmoCard` has `wash` for a 12 % wash of its tone.
- Texts about a person take the form of their gender, on Android and iOS: «Мария приняла вашу заявку» in the
  friendship notification, «записана» for a friend on a sport lesson, «а вы — её» in the question before removing a
  friend. The gender is the one Backend already returns in `UserData` (from ITMO.ID); a person without it keeps the
  masculine form. On iOS the notification service rewrites the body of a woman's acceptance, since Backend's alert
  is masculine. The demo students have a gender.
- iOS tests: `scripts/ios/test.sh` builds a `custom` build whatever `Signing.local.xcconfig` sets, so the about page's
  version row (`2.3.3 (1) · своя сборка`) is the same in a worktree, in CI and in the owner's checkout. Its snapshot
  was recorded as an official build since 2.3.1 and failed everywhere else, on `master` too.
- Connections: client platform step 2 (ADR 0040, needs the Backend change; its new fields are pending in the
  contract). A confidential client's card and screen say «Проверено ITMO.Widgets»; Backend's `identity` grant («Имя и
  номер ИСУ») is a switch in «ITMO.Widgets» and alone makes a connection; a client holding it has the row «Имя и номер
  ИСУ» in «Доступ», and «Доступ» is hidden for a client without scopes or identity. `itmo:refresh:student-personal-
  cabinet-dev` («Вход в тестовый My ITMO») is minted from the same sign-in: the first granted ITMO client signs in,
  each further one is a silent authorize (`prompt=none`) in the same isolated page, whose tokens must carry the same
  session and ISU, else every minted token is logged out and the pairing fails. After approving a pairing that came as
  an App Link, the registry's https `returnUrl` opens once and the result offers «Вернуться в {app name}». An `app`
  client is named by its registry entry; any ITMO refresh grant counts as an ITMO sign-in on the client screen.
- Connections: pairing protocol 2 (ADR 0040, needs the Backend change). The app opens every code with `?protocol=2`; a
  client that asks for grants gets a card of switches grouped «ITMO.Widgets» and «ИТМО»: required grants on and locked
  («Нужно для работы»), `itmo:sso` («Полный доступ к ITMO.ID») off every time with its warning and a confirmation,
  «Зачем: …» from the registry, an unknown ITMO grant «Другой доступ к ИТМО» with «обновите приложение». The sign-in
  runs only for a chosen ITMO grant; with `itmo:sso` the session's `KEYCLOAK_IDENTITY` is read from the isolated store
  at the callback, checked against the session's `sid` and sealed in the v2 bundle with the chosen items. Protocol 1
  keeps its card and v1 bundle. A client with an open ITMO sign-in has «Забрать доступ к ИТМО» on its screen: the phone
  ends its ITMO session and reports `itmo-closed`; a client without an ITMO sign-in shows «Входа в ИТМО нет» with «Войти
  в ИТМО» instead of «Вход закрыт» and no reminder.
- Settings: the tiles of `Уведомления` share one colour while on and turn grey while off, instead of a different
  colour per type.
- Moderation: the author of a subject link or a teacher review learns the outcome of a moderator's decision on it
  (published, rejected with the reason, hidden, visible again) in the bell and as a push on the new channel and
  switch `Модерация`; a tap opens the subject's links or the teacher's profile. Backend's
  `GET /api/users/me/moderation-notices` and `MODERATION_NOTICE_PAYLOAD`; the contract is synced from Backend's pull
  request branch (with `InstallInfo.signedOutAt` and `GET /api/schedule/friends`, not mirrored, from `dev`).
- Sheet scores: the AI no longer runs again when its total is chosen or the total is opened again. Opening the total
  reads the rule Backend already keeps for the sheet (`GET`, never an analysis) and shows it as a variant at once;
  only `Посчитать с ИИ` or the new `Пересчитать с ИИ` under an AI total ask for one (`POST`), and a stale rule is
  waited for while Backend checks it. The connected AI rule read again is that total, not a second variant.
- Sheet scores: `Посчитать с ИИ` is an action card right under `Ваш итог` that says what the AI reads,
  with its progress in the button, instead of a plain row at the bottom of the ways.
- Subject page: `Мои баллы из таблицы` stands right under the hero of `Баллы`, whose number the sheet would become,
  instead of at the end of the page beside the BARS offer.
- Subject page: a tap on the hero of `Баллы` with a connected sheet opens `Изменить итог`, which was only in its menu.
- Kit: `ActionCard` (iOS `ItmoActionCard`) can show its button's progress; `ItmoCard` takes an `onClickLabel`.
- Links: a `FLOW` or `ALL` link save sends Backend the flows the editor offered (`flowOptions` in
  `SaveSubjectLinkRequest`, at most 32), so that a moderator can move a `FLOW` link to another of the author's flows;
  a `PRIVATE` save sends none, and a Backend without the field ignores it.
- Recordbook: a Google Drive link to an uploaded spreadsheet (`drive.google.com/file/d/<id>`, an `.xlsx`) under
  `Баллы` now offers `Мои баллы`; the file is read by its id at the Sheets address. `Посчитать с ИИ` takes such a
  link too, Backend normalizes it to the sheet of its id (itmo-widgets-backend#76).
- iOS: shared links `https://widgets.alllexey.dev/u/<isu>`, `/sport/<id>`, `/sport/p/<id>` and `/pair` (and the dev
  host) open the app as Universal Links, as on Android: the signed entitlements get associated domains for both hosts.
  Needs the Associated Domains capability on the App ID, a new profile and the site's `apple-app-site-association`.
- Connections: pairing no longer asks to compare a six-digit code. A new connection's card says instead to approve
  only a QR or link opened on the user's own device (`pair_caution_title`, `pair_caution_text`); renewals have no
  caution, as only the owner's live connection can be renewed. The code checked only a QR other than the one on a
  genuine screen and never stopped phishing; the key commitment, the screen lock and the push after a new connection
  stay. `PairingCrypto.verificationCode`, `Confirm.code` and `SigningIn.code` are gone; the wire is unchanged.
- First run: the `Друзья и очередь` step connects with one tap. The step itself says what the server keeps (the
  short names of `ServicesStoredData`) and that `Подключить` agrees to it, so the button turns the connection on
  directly instead of opening the consent sheet for a second `Подключить`; `Подробнее` still opens the full sheet.
  The step fits a 360 x 640 dp phone and an iPhone SE without scrolling (Android and iOS). Backend's consent
  recording is unchanged.
- iOS: the cards and day widgets no longer crash on a Mac when a lesson is on. The Mac's archived live countdown
  reports an infinite width, which the cards' progress took; `FiniteProposal` now also caps an infinite size its
  content reports, around the countdown, the progress and the widgets' `GeometryReader`s.
- Sport: the `Запись` rows name the teacher (`Иванов И. И., Кронва`) instead of `Свободное`; other kinds keep their
  label and dot before the teacher, and standards lessons get a `Нормативы` pill. The lesson sheet is unchanged.
- iOS: the QR pass and the QR widget show no light seams in the concave corners between modules; every fillet of
  `QrModulesShape` now runs in the same direction as the modules.
- Recordbook: one BARS journal that does not map (a course project, an unknown shape) no longer fails BARS for the
  whole semester with `Причина неизвестна`; only its subject stays on My ITMO, with a warning in the error journal.
- iOS: the schedule widgets no longer crash on a Mac. Its widget host measures them with an infinite size, which
  the day timeline and the cards' progress took through `GeometryReader`; every entry view now gets infinite
  dimensions as unspecified (`FiniteProposal`).
- iOS: a tap on a notification that brought the app back from the background no longer closes it; the notification
  delegate finishes on the main thread.
- iOS: the iPhone beta notice and its `О приложении` row show only in sideloaded and debug builds; TestFlight and
  App Store builds have push and never show them.
- Demo: the seven students have picture avatars (`DemoAvatars`, `data:` URIs, no request to any host) instead of
  initials; teachers keep initials. `StoreScreenshotCapture` also saves the landing's `12-friend-picker` and
  `13-widgets` frames.

## 2.3.0 — 2026-11-24

The app is rebuilt on Kotlin Multiplatform: one shared Kotlin core (data, domain, view models) under Compose screens
on Android and native SwiftUI screens in a new iOS app. Android keeps the features and the data of 2.2.

### Prereleases

- `2.3.0-beta.1` (20291, 2026-10-10) and `2.3.0-beta.2` (20292, 2026-10-11): an APK in the Telegram channel.
- `2.3.0-beta.3` (20293, 2026-10-23): APKs per ABI (`arm64-v8a`, `armeabi-v7a`, `-Pitmo.abiSplit=true`) instead of
  one universal APK, and an unsigned `.ipa` with the marketing version `2.3.0-beta.3`, in the Telegram channel.
- `2.3.0-beta.4` (20294, 2026-11-06): per-ABI APKs and an unsigned `.ipa` as a GitHub release, and the first
  `play` bundle for the Google Play closed test.
- `2.3.0-beta.5` (20295, 2026-11-11): per-ABI APKs and an unsigned `.ipa` as a GitHub release, and the `play`
  bundle for the Google Play closed test.

### iOS app

- A new app for iOS 26.1 and later: a Liquid Glass tab bar `Сегодня`, `Расписание`, `Зачётка`, `Спорт`, `Профиль`,
  native SwiftUI screens over the same view models as Android; sheets open at the content's height, 0.82 of the
  screen or full.
- Sign-in through ITMO.ID or a refresh token, the demo session (five taps on the logo), the first run, `Устройства`
  and `Подключить устройство` with the system QR scanner, and My ITMO in the app's browser (other sites open in Safari).
- The QR pass at full brightness in a sheet from the `QR-пропуск` accessory over `Сегодня`, the `QR-пропуск` control
  in Control Center, on the Lock Screen and the Action button, App Shortcuts `QR-пропуск` and `Сегодня`, and quick
  actions on the app icon.
- Widgets `Пара`, `Расписание на день`, `Список пар`, `Спорт` and Lock Screen widgets read a timeline the app
  precomputes to the end of tomorrow, so they switch lessons without waking the app.
- The small and medium `Пара` widgets no longer go blank or flicker during a lesson: the progress bar and the Lock
  Screen ring move with the timeline's 5-minute ticks instead of a system timer; the countdown stays live.
- Background refresh checks schedule changes and new marks (My ITMO, BARS, connected sheets) with Android's periods
  and texts; what is found at night arrives at 06:00, and a tap on a notification opens the screen it is about.
- Push: the app registers with APNs and Firebase Messaging and sends the FCM token to Backend, so friend requests,
  new devices and sport places arrive on iOS in signed builds; a privacy manifest and the export-compliance flag
  for App Store Connect, and signed archives carry the marketing version without its pre-release suffix.
- The notification service books a freed sport place as Android does, never for another account, the demo or
  without the services opt-in. `Спорт`, `Друзья` and `Новые устройства` switches stay hidden until the app holds
  Apple's notification filtering entitlement; until then every push shows.
- Phone calendar sync into an `ITMO.Widgets` calendar and `.ics` export through the share sheet.
- A newer iOS release from Backend is offered with a link to the App Store; a Kotlin crash is saved to `Журнал
  ошибок`. The icon is Android's launcher icon with dark and tinted variants.
- The session and BARS Keychain items stay on this device only, so a backup no longer restores them on another one.
- `Бета для iPhone` once after the first sign-in and in `О приложении`: no notifications yet, sport auto-booking only
  through `itmo-widgets-agent`, widgets that ask to sign in after some sideloading tools, questions in
  the Telegram channel.

### Shell and look

- Five tabs `Зачётка`, `Расписание`, `Сегодня`, `Спорт`, `Профиль` with a static one-line header the content scrolls
  under; on Android the Material 3 Expressive bar, tabs switch by a tap only and keep their scroll and state.
- Android: one Navigation 3 shell replaces Fragments and XML layouts; pushed screens move over the bar, and the
  predictive Back (Android 13 and later) shows Material's back preview; My ITMO goes back in its web history first.
- Widget, notification, shortcut and App Link routes go through one parser on both platforms.
- New `Оформление` page, every choice on the page and applied at once: a sample of the app in the light and the dark
  theme, `Цвет` as named circles (`Как обои` on Android 12+, `Фирменный`, six presets, `Свой цвет` with its picker
  right under them), `Палитра` as small samples with a line on what the picked one does, `Контраст` as a segmented
  choice and `Чёрный фон`. Under `Монохром` the colours are dimmed with a line why. The defaults keep the look of 2.2;
  below Android 12 and on iOS the app is brand blue instead of the baseline purple. On iOS the colours reach the
  widgets only, which the page says.
- `Тема` on `Оформление`: `Системная` (the default), `Светлая` or `Тёмная` for the app on both platforms, applied at
  once and kept on sign-out. The sample shows only the kept theme on Android; `Светлая` hides `Чёрный фон`. Widgets
  stay light or dark as the system is.
- Material 3 Expressive: every bottom tab shows its label, the morphing loading indicator, a little expressive
  motion; reduced motion shows end states at once. Tonal buttons use the accent instead of a disabled-looking grey.
- Every icon is a Material Symbols Rounded glyph; the selected tab shows the filled one. Android avatars are M3
  Expressive cookies, iOS keeps circles; initials are the surname and the given name.
- The app speaks Russian on a phone in any language, plurals, notifications, widgets and the QR tile included.
- Snackbars and banners last 2 s, 5 s with an action.

### Сегодня and the bell

- Сегодня replaces the home feed: a hero with the lesson to go to now (the room in large type with the address, the
  time left, or `Онлайн` with `Войти`), the day as a timeline (done lessons dimmed, changes, cancellations, queues,
  gaps like `Окно 2 ч 10 мин`, the now marker), tomorrow in the evening, and `Нужно сделать` only when needed.
- `Пропуск` on Сегодня opens the pass in a sheet (code, name, group and ISU, the last code offline); `Разделы` can
  hide it.
- A placeholder room such as `дистант` counts as online everywhere. Overlapping lessons share one timeline with
  `одновременно с` on the later one; a room booking shows `Бронь помещения`.
- The bell opens a sheet with new marks and their values, schedule changes as `было` over `стало`, sport queue
  results and friend requests (with their time) with `Принять` and `Отклонить`; each row opens what it is about. The
  schedule changes history screen is gone; a change notification opens the bell.
- A marks notification about one subject carries the value in its title (`Матанализ: 9 из 10`).

### Расписание

- An endless feed of days with sticky headers under a week strip that swipes by weeks; the month opens a month sheet;
  `Сегодня` appears off the current week; empty days are `пар нет`, weekends collapse; past days are dimmed. Week
  parity is gone: `7-я неделя`.
- A booked sport lesson is a lesson with its status; an own queue shows `очередь 2 из 5`; a change sits on its
  lesson.
- `Чьё расписание` (the friends button): one tap, avatars, where each friend is now; a friend's schedule is the same
  feed with `Вы` on shared lessons. The old friend selector and its recent friends are gone.
- One lesson sheet everywhere: time, room and building in large type, `Предмет` and `Ссылки` (also for a subject
  never opened), `Видео`, `Друзья на паре`, the teacher with the tone of their reviews in words, `Маршрут`.
- A teacher's timetable from My ITMO: `Расписание занятий` in `Преподавание` on the person card opens the same feed
  with the groups in place of the teacher; lessons given to several groups at once are one lesson.
- A differentiated credit (My ITMO type 9) reads `Диф. зачёт` in the schedule, the lesson sheet and the widgets
  instead of a plain `Пара`.
- A day's timeline ends in a mark with the time the lessons end instead of a rail cut off under the last lesson;
  today it says `Конец пар`, then `Пары закончились` (also on Сегодня).
- The current lesson of a timeline sits on a light tint and says `ещё 41 мин` beside a bar instead of `идёт`.
- Every lesson row and card names the type in its colour (`Лекция · Белов П. И.`) and shows the room in the text
  colour beside a pin.

### Зачётка and subjects

- Rebuilt: what needs action first, each number over its source (`БАРС`, `My ITMO`, `таблица`, `Спорт`) with a 0-100
  bar, passed subjects as a result pill, `Сдано N из M`, the average only near the end of the semester. `Откуда
  баллы` shows every source side by side.
- BARS is optional: without it the list is complete from My ITMO; an ended BARS session keeps its numbers dimmed and
  offers `Войти`. Connecting BARS right after signing in no longer asks for the ITMO.ID password again.
- The most current source with a value wins (the sheet, then BARS, then a stale sheet, then My ITMO); a source
  without points never hides one with points.
- The subject page has tabs `Баллы`, `Пары` and `Материалы` that also turn by a swipe. The LMS link is gone.
- Connected sheets find the right total far more often (1805 of 1816 students on 13 real sheets); a doubtful total
  shows `Проверьте итог`.
- `Мои баллы` asks one question per step. The total's screen puts the number that will be shown on top (`Ваш итог`)
  with one line of where it comes from (`Столбец «Итог», лист «P3110»`) and what to check, then `Другой итог`: the
  other total columns with their values (the automatic one marked `Найден автоматически`) and `Выбрать столбец`,
  `Сложить столбцы` and, for a sheet a link shares with a flow or everybody, `Посчитать с ИИ`. One button saves the
  choice (`Сохранить`) or closes when nothing changes (`Готово`). The column list and the sum are pages with a back
  arrow; the sum offers only columns with points, computed on the phone. The AI's rule comes from Backend, the phone
  computes the accumulated points by it, puts them on top with the teacher's total and `Как считает ИИ`; nothing is
  saved before `Сохранить`. A non-number input gives a dash, never 0. The sheet store moves to format 2 (2.2 cannot
  read it).
- Links and teacher reviews vote with like and dislike thumbs; deleting an own link asks first; a flow link shows
  `после проверки` while Backend premoderates it.

### Спорт

- `Моё` and `Запись` under the static header, switched by a segmented choice or a swipe. `Моё` has the score ring,
  bookings and queues as lesson cards by day, and sections.
- Sections replace the device-local `Мои секции`: a booked lesson becomes a section, and Backend queues the same
  lesson every two weeks once auto-sign opens, within the monthly limit; each next date can be skipped.
- `Запись`: search by sport or teacher, chips (`Есть места`, `Утро`, `Вечер`, `Друзья`), a week strip up to the last
  published or predicted lesson, dense rows with places, friends and clashes; more filters (types, buildings,
  `Только мои секции`, `Доступные`) in a sheet.
- The lesson sheet shows the places large with one main action; `Встать в очередь?` explains the steps.
- `Откуда баллы` shows visits plus bonus up to 40 and My ITMO's awards by month.
- The score colours follow My ITMO: pink for visits, blue for bonus points.
- `Автозапись на спорт` (pending auto-sign in the own schedule and widgets) is on by default.
- Lessons whose My ITMO end falls on a wrong date end on their own day.

### Профиль, friends and people

- Профиль keeps the identity card, friends (or their gate), `Виджеты`, `Настройки`, the links (`Карта`, `ИСУ`,
  My ITMO, Telegram, GitHub, `Обратная связь`) and `Выйти`.
- `ИСУ` in Профиль (under `Карта`) opens a screen with `Сообщения` and `Wi-Fi`, which replace their two rows.
- `Обратная связь` opens fb.widgets.alllexey.dev with the platform, the app version and the device model filled in.
- `Выйти` ends the app's ITMO.ID session too, so old "Android, Chrome Mobile WebView" sessions no longer pile up on
  `id.itmo.ru/activity`. Without an answer from ITMO.ID within 5 seconds the sign-out goes on and the session expires
  there on its own (MyItmoApi 2.3.0).
- Друзья has the people search on top, requests with `Принять` and `Отклонить` in the row, sent ones with
  `Отменить`.
- One person card for any ISU: roles, the ISU with copy, `Написать отзыв`, `Добавить в друзья` or `Пригласить в
  ITMO.Widgets`, then `Преподавание` (the lesson they give now, the subjects they teach you, the AI summary and
  reviews) and `Учёба` (groups, schedule, sport and friends you may open). Someone's hidden data is simply absent.
- The person card lists the contacts My ITMO returns under `Контакты`, above a teacher's reviews, each named by its
  kind (`Почта`, `Телефон`, `Сайт`, `ВКонтакте`, `Telegram`, `LinkedIn` and others): e-mail, phone, sites and VK,
  Telegram, X, LinkedIn and Facebook profiles open in the app that takes them with an icon of their kind (mail,
  phone, the Telegram or VK mark, a link), handles read `@handle`; Skype and other values stay plain text. Contacts
  stay on the phone and never reach Backend.
- Another user's sport is titled `Спорт` with their given name after it and shows lesson cards.
- Reviews of sport coaches: the editor asks Backend for subject suggestions when it opens
  (`GET /api/teachers/{isu}/reviews/hints`), merged with the subjects of your own lessons; a new review of a coach
  starts with `Физическая культура`, which you can change. Backend verifies reviews of coaches of its sport catalog
  at once and lists coaches as teachers, so `Написать` appears in a coach's profile (Backend ADR 0037).
- Teachers in the lesson sheet and on the subject page show their My ITMO photo, initials without one.
- `Устройства` (a Профиль row with the count and a warning) lists this phone, your other app installs, connected
  clients (agents, MCP servers, browsers) and every other ITMO.ID sign-in of the account, with IP addresses as
  id.itmo.ru shows them. Installs and sign-ins open a sheet with `Выйти на этом устройстве` or `Завершить вход`;
  `Завершить все другие входы` ends the rest.
- `Подключить устройство` pairs an agent, an MCP server or a browser from its QR, a pasted link or an App Link, with
  a code to compare. An agent or MCP server gets its own ITMO.ID session: you sign in for it on the official page in
  a separate empty browser store, the password stays on the phone, and the session is sealed end to end to the
  device. A client's screen shows its ITMO sign-in, its access as switches (more access asks for the screen lock),
  `Обновить вход` and `Отключить`, which also ends its ITMO session.
- `Wi-Fi` (Профиль -> `ИСУ`) shows the `ITMO-Corp` login and password from ISU, read on the phone with the ITMO.ID
  sign-in it already has; the password is hidden until shown, both copy. On Android `Подключиться` saves the network
  with the system's dialog on 11+ (PEAP, the server checked by `wifi.it.itmo.ru`); elsewhere it copies the password
  and opens the Wi-Fi settings. On iOS the password is copied and pasted by hand. The password is read from ISU afresh
  each time the sheet opens and kept nowhere on the phone; without ISU the sheet shows an error, never an old
  password. The copy `2.3.0-beta.4` kept in secure storage (`wifi_credentials.enc`) is deleted the first time the
  sheet opens or on sign-out. Without an ITMO.ID sign-in on the phone the sheet offers `Войти через ITMO.ID` (the BARS
  sign-in, titled for ITMO.ID) and reads ISU again after it.
- 7 days before a client's ITMO sign-in ends, the bell and a notification remind you to renew it.
- `Выглядеть как обычный браузер` (on by default) decides how new sign-ins look on id.itmo.ru: as a browser, or as
  `ITMO Widgets ... bot`. It applies to the app's own sign-in too.
- The alpha web sign-in by code, the agent hand-off of the phone's own session and `Подключённые устройства` are
  gone.

### Settings

- The root starts with `Аккаунты` (`Сервер ITMO.Widgets` and `БАРС`), then `Уведомления`, `Виджеты`, `Оформление`,
  `Разделы` and `О приложении`. Every settings page, `Журнал ошибок` and another user's `Спорт` share the profile's
  look: the pushed header, rows with icons in connected groups.
- `Сервер ITMO.Widgets` has the switch and `Кто видит` while connected, `Что даёт подключение` before it; what the
  server keeps opens in a sheet. Turning it on sends the consent, which enrolls the account on Backend.
- `Уведомления` gives every type its own switch, pushes included; a switched-off push is dropped on the device.
- `Разделы` holds the `Сегодня`, `Расписание` and `Спорт` options.
- `Версия` shows the build number, the short commit and, for a custom build, its source; a tap copies the details.
- The sign-in has one main path and `Другие способы входа` in a sheet. The first run has two steps: `Разрешения` with
  the name and ISU, then `Друзья и очередь` with `Подключить` or `Не сейчас`.
- Old links and shortcuts to removed pages open their new places.

### Campus map

- A new campus map on both platforms (MapLibre) in ITMO's own style: the lesson's room on its floor, a route between
  any two rooms across floors, `По городу` in the system Maps between buildings, search across buildings, place
  chips, dark in the dark theme. `Маршрут` in the lesson sheet and on the Сегодня hero opens it.
- Plans come from the mirror on map.alllexey.dev and stay on the device (ADR 0033); `Лицензии` names their source.
- The Android app no longer declares MapLibre's location and Wi-Fi state permissions: the map never shows where you
  are, and `scripts/check-play-policy.sh` now rejects location permissions.
- Opened from Профиль, the map starts at Кронверкский пр., 49.
- A room opened from a place chip's list keeps the chip: closing the room, or Back on Android, shows the list again.
  Back on Android closes the map's layers one at a time (picking a route end, the route, the search, the room, the
  place chip) before it leaves the map.

### ISU messages

- A prototype `Сообщения ИСУ` in Профиль -> `ИСУ` on both platforms: the own ISU inbox and archive, read on the device through
  the shared ISU client (ADR 0037). Unread counter, ten messages a page, a message's text without HTML,
  links in the browser, attachments in the system viewer. Opening a message leaves it unread in ISU; nothing goes to
  Backend. The demo shows fictional messages. Without an ITMO.ID sign-in on the phone the screen offers
  `Войти через ITMO.ID` and loads again after it.
- The list goes by month with headings, the subject wraps to two lines, read messages are in regular weight so
  unread ones stand out, and the next page loads at the end of the list instead of behind `Показать ещё`. The first
  load shows the list skeleton on Android, the error and sign-in states have icons, and attachments show a download
  mark.

### Общежитие и оплата

- Профиль gets a `Университет` group below `Приложение`: `Карта`, `ИСУ` and `My ITMO` move there from the links, and the
  feature rows join them.
- `Общежитие` in Профиль (`Университет`) on both platforms while the student has a dormitory
  application: the Этап общежития (`В очереди` with the queue place, `Место предоставлено` with
  `Выбрать дату заселения`, `Дата заселения выбрана`, `Заселён`), the assigned dormitory with its address,
  `На карте` in the system map app and the settlement instructions as safe text, and the Документы для заселения
  with their status and `Загрузить` while a place is offered or a date is picked. Picking a date and uploading open
  my.itmo's dormitory section inside the app. The last answer is kept on the device: offline or on an error the
  screen shows it with `Обновлено N назад`; when only the Договоры fail, the new stage is shown beside the stored
  Договоры. The demo shows a settled resident and sends nothing. Read from my.itmo
  through MyItmoApi's dormitory area (MyItmoApi 2.4.0); nothing goes to Backend.
- `Общежитие` shows the Договор найма: its number and dates, the Долг or overpayment, and the schedule of
  Платежи with amounts, due dates and what is paid (`Оплачен`, `Сегодня`, `Через N дней`, `Просрочен`). Earlier
  academic years fold into `Прошлые годы`; a Долг from an earlier year stays in front. `Оплатить` opens my.itmo's
  dormitory section in the system browser, since the in-app view does not follow the redirect to the bank. The
  `Общежитие` row also appears for a student with a Договор найма but no dormitory application. The demo shows one
  Договор найма with one upcoming Платёж.
- `Нужно сделать` on Сегодня reminds about the dormitory on both platforms: `Выберите дату заселения` while
  `Место предоставлено`, with the time the app first saw that stage and a note that the window is limited (no
  deadline is computed), and one item per Документ для заселения ITMO has not confirmed. The items come from the
  stored answer, so they show offline; tapping opens `Общежитие`. The screen shows the same first-seen time.
- For developers: the ISU HTML parser moved to core as `SafeHtml`/`RichText` (with the kit's `RichTextParagraph`
  and iOS `ItmoRichText`), `AppRoutes.MyItmoWeb(path)` opens a section of my.itmo, and features add rows to
  Профиль through `ProfileEntrySource`. The payments domain shared by dormitory and tuition is in core
  (`core/payments`: `Contract`, `Payment`, `Money`, `PaymentState`, `ContractsByYear`; texts in
  `core/text/PaymentTexts.kt`).
- `Оплата обучения` in Профиль on both platforms for a student on paid study: each Договор об обучении with its
  balance, the Долг or overpayment, and the schedule of Платежи, drawn like the Договор найма; earlier years fold
  into `Прошлые годы`. `Оплатить` opens my.itmo's tuition page in the system browser. The row is hidden on a budget
  place and in the demo; the last answer is kept on the device with `Обновлено N назад`. Read from my.itmo through
  MyItmoApi's finances area; nothing goes to Backend.
- For developers: new module `:shared:feature-finances` (the scholarship joins it later). The Договор sections are
  shared: `ContractList` in core (`core/text/ContractCards.kt`), the kit's `ContractSections` on Android and
  `ItmoContractList` in the iOS DesignSystem; the stored answer's age is core's `updatedAgo`.
- `Нужно сделать` on Сегодня reminds about Платежи for the Договор найма and the Договор об обучении on both
  platforms: `Оплатить до 13 ноября, 1 000 ₽` from 7 days before an unpaid Платёж is due to its due day, with what
  is left of it, and `Погасить долг, 1 500 ₽` for each Договор with a Долг until it is paid off (an overdue Платёж
  is part of that item, not one of its own). The items come from the stored answers, so they show offline and Сегодня
  sends no request; tapping opens `Общежитие` or `Оплата обучения`. The demo shows none.
- One background check `Общежитие и оплата` on both platforms keeps the dormitory and tuition answers fresh: every
  3 hours while there is a Этап общежития or something left to pay, once a day otherwise (also a day after a failed
  request with nothing pending), so a new application is found within a day. It notifies `Место предоставлено` once when the app first sees it, and each Платёж 3 days
  before and on its due day (`Платёж через 3 дня`, `Сегодня последний день платежа`, with what is left to pay);
  nothing about a Долг, nothing between 00:00 and 06:00. The bell records a queue place that moved, an assigned
  dormitory and a Платёж that became paid. The new switch `Общежитие и оплата` in `Уведомления` (on by default) and
  the Android channel of the same name silence only the notifications; the bell and `Нужно сделать` keep working,
  and what came up while it was off is not posted once it is back on.
  The demo sends nothing and posts nothing; the debug tools have `Проверить общежитие и оплату`.
- For developers: the check is core's `PaymentsCheck` over each feature's `PaymentsCheckPart`; bell events of a
  stored answer go through core's `BellEventStore`, the paid Платёж rule is `PaymentBellEvents`, and `BellKind`
  has `DORMITORY` and `PAYMENT`.

### Widgets

- Rebuilt on one shared snapshot (RemoteViews on Android, WidgetKit on iOS): `Пара` with the lesson to go to and a
  live countdown, `Расписание на день` to scale with the `сейчас` line, `Список пар` (the classic list), and the new
  `Спорт` with the score ring and the nearest booking. `Пара`, `Расписание на день` and `Спорт` are beta.
- New `Карточки` widget (beta; Android 4 x 2 to 4 x 4, iPhone medium and large; in the gallery on both): the
  day's lessons as cards with the type chip, room and teacher; the current lesson with a wavy progress and the
  minutes left; what does not fit folds into `ещё N пары`. Arrows page through the week and return to today
  5 minutes after the last tap and at midnight.
- A lesson opens its sheet, a booking or queue its sport lesson.
- `Виджеты` is a gallery of whole live previews with `Добавить` (Android) or `Как добавить` (iOS) and each format's
  settings in a sheet; `Завтрашние пары вечером` is on by default.
- Android: `Добавить` shows your own widget in the launcher's dialog (the cached schedule, sport's last snapshot, the
  pass under its spoiler; the sample until there is data), and on Android 15+ the widget picker shows the widgets
  with the current settings and theme instead of fixed images.
- `Виджеты в цвет темы` (on by default) paints the widgets in the app's colours; with dynamic colours off the QR
  stays black on white.
- List widgets placed in 2.2 stay lists. Schedule widgets work again on Android 8-11 and follow the launcher's corner
  radius on Android 12+.
- Fewer background wake-ups on Android: the 7-minute widget refresh runs only while a sport queue shows, the
  schedule and sport widgets drop the launcher's hourly update (the hourly work already refreshes them), own lessons
  and sport bookings go to Backend only when they changed or a day passed.

### Fixes

- A lesson from an own sport queue no longer leaves its day for a moment when Сегодня or the schedule comes back
  after another screen; in the evening that also threw away the scroll of Сегодня. Every new observer of the queues
  started from an empty list; now they share one projection that stays current.
- The Google Play build offers an update only when Google Play has it for this phone: Backend's latest version moves
  with a GitHub release, and during a review, a staged rollout or a GitHub-only beta the offer led to a Play card
  without `Обновить`, every day. A build below the minimum version waits for Play the same way instead of showing a
  forced screen that cannot update. The offer there reads `Обновить` and `Обновление уже доступно в Google Play`,
  without Backend's note, and `Не удалось открыть Google Play` when nothing opens. The GitHub build and iOS are
  unchanged.
- People search finds names with `ё` typed with `е` and the other way round: `семен головин` finds `Семён Головин`,
  `федоров` lists the Фёдоровы after the Федоровы. Each page asks My ITMO for every spelling at once (at most 6
  more) and shows each person once.
- `Запись` predicts a repeat two weeks later only for a timetable lesson (My ITMO lesson type 2). The extra lessons
  of a term's first weeks no longer show a predicted lesson that never comes, with an auto-sign queue that could
  only wait.
- The QR pass stays readable while it refreshes: the shown code is no longer dimmed or covered by a spinner, the
  line under it says `Обновляется, код от 11:44`, and the new code replaces the old one in place, on Android and iOS.
- `Устройства`: `Отключить` ends the client's ITMO.ID session every time (MyItmoApi 2.3.1 accepts session ids with
  `_`); earlier sign-ins of the same phone no longer show as other devices; this phone is named as in its settings;
  the screen reloads a moment after a change; the pull indicator is no longer cut by the header.
- A list row with a long value (`Вход виден как`) wraps the value instead of squeezing the title, on both platforms.
- Android menus with two-line items (the `Зачётка` semester picker) give each item room: Material's 12 dp above and
  below, so the second line no longer touches the next item. Every Android menu is one `ItmoMenu` now: the semester
  picker, the map's building menu and the privacy audience menu mark the current choice with a check.
- Recordbook exams and coursework sharing a My ITMO entry ID keep their own labels, scores, attention state and
  subject pages on Android and iOS.
- When ITMO.ID rejects the refresh token the session ends with a message; a timeout or a server error keeps it.
- Android no longer deletes the stored session on a transient Keystore or file error.
- Sign-out forgets sport points, limits, queues and friends' bookings; a cache that cannot be deleted fails the
  sign-in, so the next account never sees the previous user's data.
- The prediction of a lesson you are booked on offers auto-sign again instead of showing as booked.
- A setting changed while a screen starts watching it is no longer lost until restart.
- Android sheets follow the finger and never go under the status bar or a cutout.
- Android vote thumbs of links and reviews are 18 dp instead of 24 dp, so they no longer fill the pill; the touch
  targets stay 48 dp.
- Android `Виджеты`: `Добавить` takes the kit's tonal colours instead of Material's grey, which read as disabled.
- iOS shows pull-to-refresh on every tab root until the refresh ends.
- iOS `Расписание` week strip and the `Моё`/`Запись` pager of `Спорт` move only sideways: they no longer follow a
  vertical or diagonal drag. Pull to refresh belongs to the feed and to each part of `Спорт` instead of the pagers.
- iOS `Подключить устройство` for an agent or an MCP server: the ITMO.ID page no longer freezes the app (no taps, no
  typing, the app killed when left). The page focuses its field and brings up the keyboard; the pairing sheet under
  it counted the keyboard into its content height and re-laid out without end. Sheets now size to their content
  without the keyboard (#613). The page also opens only once the app is active again after Face ID.
- iOS sideloading: the `Бета для iPhone` notice, README and docs recommend AltStore only. The widgets of an `.ipa`
  re-signed by SideStore stay in the signed-out state (2.3.0-beta.5), although the app and the widgets also look the
  App Group up in their provisioning profile; not investigated further, iOS moves to the App Store.
- iOS widgets draw one background edge to edge: the content no longer paints its own darker rectangle inside the
  system's tile (Home Screen, StandBy, tinted and clear styles, with `Виджеты в цвет темы` on or off).
- iOS widgets turn off WidgetKit's content margins like the pass widget: their content keeps its own inset instead of
  sitting inside the system margins as well, which left a wide empty border once the inner rectangle was gone.
- iOS `Виджеты` no longer counts widgets removed from the Home Screen: the gallery reads WidgetKit's list again every
  few seconds while it shows, and a list WidgetKit cannot give counts as none instead of keeping the last count.
- iOS widgets placed before sign-in leave the signed-out state as soon as the app signs in, not at their next
  hourly timeline.
- The `Виджеты` previews follow the phone's light or dark mode as placed widgets do, also when `Тема` forces the
  other one (Android and iOS).
- Android text without its own colour is never black in the dark theme: the theme gives every screen `onSurface`,
  not only the ones inside a `Surface`.
- Android `Новый отзыв` of a sport coach shows `Физическая культура` in `Предмет`, not only on the picked chip.
- `Мои баллы` connects a sheet that lists a group twice in one tab (the scores, then an attendance block under
  `PEOPLE IN CLASS`): the own ISU picks the topmost row instead of asking and then failing with `Строка не найдена`;
  a name in several rows stays a choice, and the chosen row is found again (`rowOccurrence` in the sheet store).

### For developers

- 16 shared Kotlin Multiplatform modules; Compose screens live in each feature's `androidMain`, iOS links no Compose
  (ADRs 0017, 0031, 0035). `:shared:designsystem` is the one source of the look and exports tokens for iOS and the
  web app.
- The Compose kit draws Material only: its unused iOS style (`ItmoPlatformStyle`, iOS tokens, alerts, haptics and
  `_ios-*` baselines) is gone.
- MyItmoApi 2.x and Core 2.0 (`:shared:backend-client`) over Ktor, Koin only; Retrofit, Gson, Hilt, Dagger and KSP
  are gone. MyItmoApi comes from Maven Central (`MYITMOAPI_DIR` for a local checkout).
- MyItmoApi 2.5.1 (`dev.alllexey:my-itmo-api`, formerly `my-itmo-api-kmp`): My ITMO calls return the
  payload and the app no longer unwraps envelopes; `MYITMOAPI_DIR` builds the checkout root.
- Every Backend request carries `X-App-Version` and `X-Client` (ADR 0034); every call checks the opt-in and demo.
- Every Backend request carries `Accept-Language` with the app's UI language; Core 2 has the connections area
  (Backend's `connections.md`) instead of the alpha pairing and web login; MyItmoApi 2.3.0 lists and ends ITMO.ID
  sessions.
- `IsuWebClient` (`core/network`) reads the user's own ISU pages on the device through ISU's ITMO.ID redirects with
  the WebView's SSO cookies (ADR 0037); the Wi-Fi sheet is its first user.
- Files and settings stay compatible with 2.2; `UpgradeFrom22Test` and `StableIdentifiersTest` guard the upgrade.
- Builds name their origin (`official` or `custom`, with source and commit); `dist.yml` builds a self-signed APK and
  an unsigned `.ipa` with no secrets, also in a fork.
- `scripts/verify.sh` is the one build entry point; a PR runs the fast checks for what it touches, the rest runs on
  `master` or nightly ([testing](docs/testing.md#ci)). Release builds ship baseline profiles.
- CI is three workflows: `ci.yml` (PRs, `master`, a full run of a branch on demand), `nightly.yml` (emulator,
  release, Kotlin/Native and advisory suites, any of them on demand) and `dist.yml`. On a PR iOS only builds; its
  tests run on `master`. A night with an unchanged `master` head is skipped, and a failed one opens no issue. The
  `full-ci` label is gone; Dependabot opens one grouped PR per ecosystem a month.
- The nightly `NavigationBenchmark` is removed; the baseline and startup profiles are regenerated by hand before each
  release (`docs/release.md`).
- `.idea` is no longer tracked, one root `.gitignore` replaces the per-module ones, and the unused
  `custom_style.css` and `ic_launcher-playstore.png` are removed.
- The schedule widgets' snapshot (Android's file and iOS timeline 2) carries the six days after today (`week`, an
  additive field) for day paging; widget refreshes fetch today through the sixth day after it.
- Gradle 9.7, AGP 9.3, Kotlin 2.4.20, compileSdk 37, minSdk 26, targetSdk 36.

## 2.2 — 2026-10-03

### 2026-10-03

- Pre-release visual pass (full matrix on emulator-5554) fixes: the home and
  schedule lists end with `design_fab_stack_clearance` so the last item
  scrolls clear of the FABs on short screens; `Принять заявку` and `Отклонить`
  stack instead of breaking inside a word (`ButtonRow`); a wrapped review
  author, source or `Анонимный отзыв` no longer overlaps the review text or
  runs past its row; the `.ics` sheet keeps one height at font scale 1.3;
  long lesson titles, teacher names, schedule change lines, summary scale
  names, the profile name and the sport points card labels hyphenate instead
  of breaking mid-word; `и ещё N`
  in the marks digest keeps the number with its words.
- Demo: the sport sign page always has a lesson to sign up for today, also
  late in the evening and on Sundays.

### 2026-10-02

- A hidden demo session for the Google Play review: five quick taps on the
  sign-in logo open the app as the fictional student «Анна Смирнова» with one
  consistent set of schedule, sport, recordbook, friends, links and reviews
  (`core/demo`, each feature's `data/demo`). No tokens, nothing reaches the
  network, no device registration, background work or update offer; writes
  and outside pages answer `Недоступно в демо`. The banner `Демо-режим ·
  вымышленные данные` with `Войти` sits above the bottom bar; the session
  survives process death until sign-out. Landing screenshots
  (`SiteScreenshotCapture`) and the debug home fixture read the same set.
- Every class that takes a My ITMO, BARS, Backend or public web client checks
  the demo gate before the call; the Konsist rule `network clients are gated by
  demo mode` enforces it, `debug code is gated` pins the `BuildConfig.DEBUG`
  checks of the debug stores and screens. The Konsist suite filters agent
  worktrees by the project path, so it no longer passes vacuously inside one.
- `Удалить аккаунт ITMO.Widgets` on the `Подключение к ITMO.Widgets` page
  (also with the switch off) opens `/delete-account` on the site; deletion is
  a request handled by hand with Backend's runbook. `Политика
  конфиденциальности` in `Обслуживание` opens `/privacy.html`; that group and
  the sign-in screen say `Неофициальное приложение. Не связано с
  Университетом ИТМО.`
- A shared link whose author deleted the account no longer offers the
  author's profile.
- Two distribution variants with one `applicationId` and key: `github` (APK,
  «Обновить» opens the latest GitHub release) and `play` (AAB, Google Play
  In-App Updates: flexible in the background with the `Обновление загружено` /
  `Перезапустить` snackbar, immediate below the minimum version, otherwise the
  Play card). `BuildConfig.DOWNLOAD_URL` replaces `latest_release_url`, also in
  the people-search invite. Gradle tasks now carry the variant
  (`testGithubDebugUnitTest`, `assembleGithubRelease`, `bundlePlayRelease`).
- WorkManager's unused foreground service and `FOREGROUND_SERVICE` are removed
  from the manifest. `scripts/check-play-policy.sh` checks the release
  manifests, `targetSdk` 36, 16 KB alignment and that the `play` bundle has no
  GitHub update link.
- Shared links open in the app: `https://widgets.alllexey.dev/u/{isu}` the
  person profile above the profile tab, `/sport/{lessonId}` the lesson card on
  `Запись` with its day selected, `/sport/p/{prototypeLessonId}` a predicted
  lesson rebuilt from the recipient's catalog (or its real repeat once it
  exists). Verified App Links on both hosts; the route waits for sign-in and
  the first-run flow and is not repeated from Recents. A damaged link shows
  `Ссылка не открывается`, an ended or missing lesson `Занятие недоступно`.
- `Поделиться` in the person profile, beside the own name on the profile tab
  and in the sport lesson card (real lessons, bookings and predictions that
  have not ended) opens the Sharesheet with a text and the link; debug builds
  share `dev.widgets.alllexey.dev` links.
- `Синхронизация с календарём` on the `Расписание` settings page keeps the
  own My ITMO schedule of today and the next 28 days in the app's own calendar
  `ITMO.Widgets` on the phone, which calendar apps reading the phone's
  calendars (Xiaomi, Samsung) show and Google and Yandex Calendar do not. Every
  lesson of the answer goes as it is, sport and room bookings included; new
  lessons are added, changed ones updated, vanished ones removed, past events
  stay, repeated syncs add no duplicates. It runs every 2 hours and right
  after turning on or a pull on the own schedule; turning it off deletes the
  calendar. A revoked permission or a deleted calendar turns it off with the
  reason under the switch. The calendar permission is asked only there.
- Google-account calendars are not written: Google brought back events the
  app deleted in bulk (Android's guard against too many deletions). A Google
  calendar picked in an earlier development build is left: the app's events
  there are deleted and swept again by the tag `ITMO.Widgets · <lesson>` in
  their description for 3 days, and synchronization is off until turned on.
- `Выгрузить в .ics` on the same page opens a sheet: a week, two weeks, the
  rest of the semester or chosen dates, each with its days; then the file
  (an RFC 5545 calendar with stable UIDs) with `Отправить`, `Открыть в
  календаре` and the advice to import it into a separate calendar; an empty
  range and a failure stay in the same sheet. The calendar permission is
  explained in a short Material dialog with `Разрешить` or, after a refusal for
  good, `Открыть настройки`.
- Core, Backend and MyItmoApi are unchanged for the calendar.
- The «QR-пропуск» quick-settings tile opens the QR pass above home; it is
  active with a session, and on a locked device it asks to unlock first. On
  Android 13+ the `Виджет QR-кода` settings page offers `Добавить в шторку`
  until the tile is added.
- Static app shortcuts «QR-пропуск» and «Сегодня»; «Сегодня» opens the own
  schedule on today's day, also from a friend's schedule.
- Widget, notification, tile and shortcut taps share one route queue: a route
  runs once, waits for sign-in and the first-run flow, and is not repeated when
  the app is reopened from Recents; Back leads home.
- After the first-run flow home becomes the navigation graph's start, so tabs
  keep their scroll and state instead of piling up in the back stack until the
  app restarts.
- Core, Backend and MyItmoApi are unchanged.
- The link actions sheet names the author of another student's link («Автор: …»);
  the row opens their profile.
- A link's second line says who sees it (`Все` or the flow) for others' links too,
  instead of the author's group.
- The link actions sheet votes with the same pill as the lists, at the end of its title;
  the vertical arrow column, whose arrows had come to overlap the score, is gone.
- Connected groups and the AI summary card moved to the quieter
  `colorSurfaceContainerLow` of schedule days; the hero cards keep
  `colorSurfaceContainer` and groups inside the links sheet stay on
  `colorSurfaceContainerHigh`.
- A review's footer stacks who wrote it over its verification («✓ Вёл у
  автора» or «Не подтверждён» as small text, no chip) with the votes centred
  beside; nothing ends flush with a row's edge.
- Who wrote a review (the author, the source link or `Анонимный отзыв`) moved
  from its top into its footer, before the verification and left of the votes;
  the top line is the caption with `⋮`. The own review is a group of its own
  above the others and every review row ends with the same padding.
- A vote no longer moves a row: profile reviews, the links sheet and the
  subject page's three links keep the order they were shown in until the screen
  is opened again or refreshed by hand.

### 2026-10-01

- The person profile follows the subject page: a result card with the photo,
  the name, one short line (`Преподаватель` instead of the full position and
  department, `M3234, 2 курс` for a student) and the ISU number that copies on
  a tap; the friendship badge, status and buttons sit in the card. `Должности`,
  `Где найти`, `ITMO.Widgets` (with `Удалить из друзей` for a friend) and
  `Учёба` are headings over connected groups; the `ИСУ` row is gone.
- Reviews are rows of one group under `Отзывы N` and `Написать`: the own one
  with `мой` and its status, others headed by the author, the Reviews source
  link or `Анонимный отзыв`, with the vote pill `▲ N ▼`. Captions use commas
  instead of « · ».

- The subject page is a result card and connected groups under accent
  headings: `Ссылки`, `Чаты`, `Контрольные точки`, `Преподаватели`,
  `Ближайшие пары`. The sheet total (or `Мои баллы из таблицы`) moved into the
  result card under a hairline. Links are rows instead of chips: at most three,
  the own one marked `моя`, others with the vote pill `▲ N ▼` that votes from
  the page, then `Все ссылки, N`, or `Добавить ссылку` without links. Control
  groups are headings with their sum over their own group of controls.
- The links sheet groups every category the same way; own and others' links
  share one row style (`моя` instead of a tonal row, the pill instead of the
  vote column), captions name the review state of an own link.
- « · » is gone from these screens: `Экзамен, 2 семестр`, `Все пары, N`,
  `путь, лист «Лист»`, comma-separated captions.

- `Мои баллы` for any subject link whose address is a public Google Sheet:
  the app downloads every tab on the device (CSV, or the HTML view when the
  export is forbidden; at most 5 MiB per answer), finds the own row by the ISU
  or the ITMO.ID name and the total by its header, and asks only when the sheet
  leaves a choice of row, tab or total. One connection per subject period,
  stored in `filesDir/sheet_scores/state.json`; names and marks of others are
  never stored, nothing reaches Backend, and `Подключение к ITMO.Widgets` is
  not needed (decision [0014](docs/adr/0014-sheet-scores-on-device.md)).
- The subject page shows the total under `Баллы` with the tab, the header and
  when it was read, `Нет связи`, `Таблица закрыта`, `Строка не найдена`,
  `Столбец не найден` or `Таблица слишком большая`, and `Открыть таблицу`,
  `Изменить итог`, `Отключить`; a subject with sheet links and no connection
  offers `Мои баллы из таблицы` (`Какая таблица?` for several). The recordbook
  list shows the total with a table mark while My ITMO and BARS have no points.
  A long list of people to choose from has `Поиск по фамилии`.
- Subject links have `Скопировать ссылку` in their actions.
- A changed total is a `Новые оценки` subject of the existing mark check
  behind the new switch `Оценки из таблиц` on the `Зачётка` page, on by
  default; a total already seen in the app is not notified.
- New explicit dependencies: OkHttp 4.12.0 (it came transitively before) and
  Jsoup 1.21.1. Core, Backend and MyItmoApi are unchanged.
- The app checks the own marks of the current half-year by itself: every
  3 hours with a network one background check reads the My ITMO recordbook
  (points and grade of every subject) and the BARS journals (checkpoint marks,
  additional points, the statement) and compares them with the last snapshot
  on the device. The first answer of each source after installation, sign-in,
  switching on or a new half-year only takes a snapshot; what is missing from
  an answer is carried over, so a short answer is never news. Android picks the
  moment of a check, so delivery is not immediate. Snapshots and unread
  subjects live in `filesDir/marks/state.json`; nothing reaches Backend, and
  the check does not need `Подключение к ITMO.Widgets`.
- One notification per check in the new `Оценки` channel: `Новые оценки` with
  the names of the unread subjects, up to three and `… и ещё N`, never the
  marks; the lock screen shows the title only. A subject that changed in both
  sources is named once, and a My ITMO change that only repeats BARS is not
  notified. Nothing from 00:00 to 06:00 Moscow time. A tap opens the subject
  page when one subject is unread, otherwise the recordbook.
- BARS is renewed in the background without a WebView, by repeating the
  official ITMO.ID request with the WebView's cookies (decision
  [0012](docs/adr/0012-bars-background-renewal.md)); the check selects
  the user's BARS period back after reading. When the ITMO.ID session has
  ended, one `Войдите в БАРС` notification opens the BARS sign-in, and nothing
  more until BARS answers again.
- The home card `Новые оценки` after `Изменения в расписании`: the number of
  unread subjects and their names; a tap opens the recordbook, the close button
  marks everything read. It can be hidden in `Главный экран`.
- In the recordbook a subject with unread marks has a dot until its page is
  opened; a list opened in the app advances the snapshots, so a mark already
  seen there is not notified later.
- The settings page `Зачётка`: `Оценки My ITMO`, on by default, and
  `Оценки БАРС`, which appears and turns on with the first successful BARS
  answer. Off forgets that source's snapshot; on without the notification
  permission asks for it.
- Both background checks (marks and schedule changes) treat a network failure
  before any answer as temporary, including a My ITMO token refresh that could
  not reach ITMO.ID: the run is retried, the snapshot stays, and nobody is asked
  to sign in. On Xiaomi the default battery mode cuts the network of a
  backgrounded app, so the `Расписание` and `Зачётка` settings show
  `Работа в фоне` (`Разрешите работу без ограничений.`) while Android restricts
  the app; it opens `Контроль активности` on Xiaomi and the battery
  optimisation list elsewhere. Turning a check on while restricted shows a
  one-time dialog.
- Debug tools: `Проверить оценки` runs one mark check,
  `Проверить продление БАРС` probes the cookie renewal and writes only its
  outcome to logcat.
- Needs MyItmoApi 1.8.2-SNAPSHOT (Maven Local) with
  `BarsAuthHelper.requestCodeWithCookies`; Core and Backend are unchanged.

### 2026-09-30

- The app checks the own schedule for changes by itself: every 2 hours with a
  network it asks My ITMO for today and the next 7 days and compares the
  academic lessons with the last snapshot on the device. Added, cancelled and
  moved lessons and changes of room, format and teacher are kept for 30 days in
  `filesDir/schedule_changes/state.json`; the first check after installation,
  sign-in or switching on only takes a snapshot, a single empty answer is held
  once, a new term landing on empty weeks is not a list of additions, and
  changes of lessons already over are dropped. Android picks the moment of a
  check, so delivery is not immediate. Nothing reaches Backend; see decision
  [0013](docs/adr/0013-schedule-changes-on-device.md).
- One notification per check in the new `Изменения расписания` channel,
  `Расписание изменилось: 3 пары` with the nearest change; with a sound only
  for today and tomorrow, nothing from 00:00 to 06:00 Moscow time (the first
  check after 06:00 delivers it). A tap opens the history over the schedule.
- The history `Изменения в расписании` groups changes by the day they were
  found, marks new ones with a dot and marks everything read while open. A
  change of one field reads as its `было → стало` line.
- The home card `Изменения в расписании` after `Сегодня`/`Завтра`: the number
  of unread changes and the latest one; the close button marks them read. It
  can be hidden in `Главный экран`.
- Changed lessons get a small mark in the own and in friends' schedules, and
  the lesson sheet shows `Изменения` with `было → стало` lines.
- `Изменения расписания` in the schedule settings, on by default: off cancels
  the check and forgets the snapshot, the history stays; on without the
  notification permission asks for it. An untitled settings group after
  another one now keeps the group gap.
- The lesson sheet shows the My ITMO flow of the lesson as `Поток` between the
  teacher and the room.
- Debug tools: `Проверить изменения расписания` runs one check.
- Core, Backend and MyItmoApi are unchanged.

### 2026-09-29

- Own teacher reviews in the person profile: `Написать` in the `Отзывы · N`
  heading when the viewer may write, has no review of the person yet and the
  person teaches (Backend's `knownTeacher` or a My ITMO position). The editor
  sheet (`Новый отзыв` / `Изменить отзыв` with the teacher's short name below)
  has an optional subject with filter-chip suggestions from the viewer's own
  lessons with the teacher from the personal schedule, a text of 30–3000
  characters and `Анонимно` on by default; unsaved changes ask
  `Не сохранять отзыв?`. Every version waits for moderation.
- The own review comes first on an outlined card with its status
  (`На проверке`, `Отклонён` with the reason, `Скрыт`), anonymity and, once
  published, its score; its menu edits or deletes it.
- Others' reviews and the Reviews copies are one list in Backend's order with
  +1/−1 votes. A named author heads the card as a link to their profile;
  `Вёл у автора` marks reviews Backend verified through ISU, every other own
  review shows `Не подтверждён`. `Пожаловаться` in the menu opens a report with
  `Оскорбления`, `Не тот преподаватель`, `Спам` or `Другое` and a comment.
- Mutations update every open profile of the teacher without a reload.
- Review suggestions and candidate flows come from up to 17 sampled weeks of the
  personal schedule instead of 8 whole study periods one after another: in the
  current and the 3 previous academic years the weeks of 25 September,
  3 December, 24 February and 5 March, plus the current week. All weeks are
  asked at once and suggestions appear as they answer; a save sends the flows
  collected by then. Finished weeks are kept in
  `filesDir/teacher_lessons/weeks.json` until the session is cleared and come
  without a request.
- The profile header shows one line under the name (position with a short
  department, or the group); `ИСУ N` moved to the end of the facts card.
- Needs Core and Backend `1.7.0-SNAPSHOT` with `saveMyTeacherReview` and V9
  (`V9__teacher_reviews.sql`, after `V8__service_credentials.sql`); an older
  Backend answers with `external`, which this build does not read.
- AI summary of a teacher's reviews first in the profile's `Отзывы`, on a tonal
  card (`Card.Content.Tonal`): `Сводка по N отзывам` with `ИИ`, the tone of the
  reviews with a coloured dot when Backend is confident enough, a short
  description, pros and cons, tags, and five scales in words collapsed by
  default behind `Подробнее`/`Свернуть`. The open state lives in the profile's
  saved state, so it survives recreation. Unknown tags are skipped.
- A tone dot next to the teacher in the lesson sheet and in the subject page's
  teacher rows, with its place reserved so a late dot moves nothing. Tones come
  from `GET /api/teachers/summary-levels` in batches of 50 behind the
  connection and are kept for a day in `filesDir/teacher_levels/levels.json`,
  cleared with the session.
- Needs Core and Backend `1.7.0-SNAPSHOT` with `summary`,
  `teacherSummaryLevels` and V10 (`V10__teacher_summaries.sql`); without V10 the
  reviews come without a summary and teachers without dots.

### 2026-09-28

- One person profile opens for any ISU: the device loads My ITMO name, photo,
  positions, rooms and education; registered users keep their ITMO.Widgets
  relationship and sharing block. Contacts, gender and exchange status are not
  shown. The endpoint's observed HTTP 400 / numeric 100 / explicit null result
  is interpreted as missing only in the personality repository.
- Older anonymous Reviews text appears at the bottom of the profile with its
  optional subject, month or before-year date and source link, without ratings
  or truncation. Needs Core and Backend `1.7.0-SNAPSHOT` with `teacherReviews`
  and `GET /api/teachers/{isu}/reviews` (existing Backend V7 schema).
- Teachers in lesson, pending-sport and sport details and on subject pages open
  the same profile when they have an ISU; both people-search sections do too.
  Informational rows without an ISU and friend-sport cards remain read-only.
- Backend profile/friends/review caches stay behind the connection and clear on
  opt-out or sign-out; local generations reject older replies after off/on.
  `SocialRepositoryImpl` and all session-cleaning repository implementations
  are singletons shared with their cleaners.
- The composite profile waits for complete initial parts, with a 3-second
  deadline once an identity is ready. Late reviews append; late identity blocks
  wait for retry instead of moving visible content. One snackbar reports partial
  failure. Avatar image errors show current initials.
- Synthetic emulator tests cover the profile, entry points, delayed replies,
  recycling, recreation, accessibility and full appearance matrices. Instrumented
  runs preserve installed APKs/data; snapshots wait for completed transitions.

### 2026-09-24

- `Добавить к себе` is gone: chips and rows are ranked by score, so saving
  another student's link changed nothing. The `+`/check button of list rows,
  `Добавить к себе` / `Убрать из своих` in the link actions sheet,
  `SubjectLink.isSaved` and `SubjectLinksRepository.setSaved` are removed.
  Needs Core and Backend `1.7.0-SNAPSHOT` without `setSubjectLinkSaved`
  (Backend `V6__drop_subject_link_saves.sql`).
- An own row in the links sheet is quieter: `colorSurfaceContainer`, one tonal
  step above the sheet's `colorSurfaceContainerLow`, instead of
  `colorSurfaceContainerHigh`. Subject page chips are unchanged.

- A link is shared with one schedule flow of the subject instead of the fixed
  `Группа` and `Поток`: `Кто видит` lists `Только я`, every flow of the viewer
  by nesting (`ФИЗ ПИИКТ 3`, `3.2`, `3.2.1`) with its kind of classes, and
  `Все`. Flow links are labelled with the flow name. Needs Core and Backend
  `1.7.0-SNAPSHOT` with `LinkVisibility` `PRIVATE`, `FLOW`, `ALL` and `flowId`.
- `Вход на сайт` in the profile (only with `Подключение к ITMO.Widgets`) signs a
  browser in to the web version at `/app/`: scan the QR with Google's code
  scanner (no camera permission, `barcode_ui` module installed with the app) or
  type the eight-character code, check the browser (`Chrome на macOS`) and the
  request time, then `Войти`. Codes live 2 minutes and are approved only with
  the app's ITMO.ID token. New `core/weblogin` and `feature/weblogin`; Core
  `1.7.0-SNAPSHOT` adds `webLoginPreview`, `approveWebLogin` and `myRoles`;
  Backend `1.7.0-SNAPSHOT` with `V5__web_sessions_and_admin.sql` is required.
- `expandToContent()` moved to `core/ui/BottomSheets.kt` for every sheet;
  `UiText.resolve()` resolves `UiText` arguments.
- `Кто видит` is ordered from the widest audience to the narrowest: `Все`, the
  flows from broad to nested, then `Только я`.
- Public `t.me` links (channels, posts, invites) open in the Telegram client
  through `tg://` (`core/util/TelegramLinks`) instead of the browser.
- The subject page's links start with a `Ссылки` header whose `Все` opens the
  links sheet even without links; `Ещё N` and `+` stay.
- Own links are no longer ranked first: chips go pin, `LMS`, then own, added
  and shared links together by score (newer first on ties), replacing the old
  own / added / flow / best-public-per-category order; the links sheet ranks
  each category the same way. Own chips are filled, own rows sit on a rounded
  `colorSurfaceContainerHigh` surface.
- The long-press sheet of another student's link has the vote arrows and the
  live score of the list row; an own shared link shows its score. A vote keeps
  the sheet open.

### 2026-09-23

- Trimmed app copy: no pull-to-refresh or tap instructions, no settings
  descriptions and footers that repeat their titles, shorter recordbook source,
  diagnostics, consent, privacy and auto-sign texts, title-only empty states
  where the title is enough.
- One name per thing: `My ITMO` for the university site and
  `Подключение к ITMO.Widgets` for the server opt-in.
- Builds as `2.2-SNAPSHOT` on Core `1.7.0-SNAPSHOT`; Backend `1.7.0-SNAPSHOT`
  with the `V4__subject_links.sql` schema is required for links.
- Recordbook rows are compact: the points with a thin bar, or a grade badge once
  the result is final, instead of rings. `Требуют внимания` lists no-shows,
  subjects with a known control under its minimum (from MyITMO or BARS controls
  already loaded), failed subjects and PE short of 100 sport points in the last
  28 days of its period or after it. The summary appears only in the session;
  the source info button is gone.
- The subject is one page without tabs: the name in the toolbar, the ITMO grade
  scale (5A/4B/4C/3D/3E, a plain credit at 60) with a hint to the next grade,
  link chips, chats, controls grouped by tree or by numbered names with the sum
  of known scores, teachers, and the two nearest lessons with `Все пары`.
  A control shows its minimum only when it is not met.
- Subject links: a category and a visibility (`Только я`, `Группа`, `Поток`,
  `Все`), chips on the subject page, a sheet with every link, chats and links
  from past years, an editor that pastes the copied link and guesses its
  category, an actions sheet (open, add to own, pin, edit, delete, report) and
  +1/−1 votes. Without the connection links stay private on the device and are
  uploaded on the next refresh with it.
- Shared `LinkOpener` and link texts in `core/ui`; the BARS repository keeps
  the controls it has read; the current sport period carries its end date.
- Instrumentation screenshots are exported before the test APK is uninstalled.

## 2.1.1 — 2026-09-21

### 2026-09-21
- Sign-in follows ITMO.ID to any https page, so VK and the other providers on
  the ITMO.ID page work inside the app; the token is still accepted only on
  `https://my.itmo.ru/login/callback`. The BARS sign-in does the same
  (`core/util/HttpsNavigationPolicy`).
- A user with several groups is shown with the highest-course one everywhere
  (`UserSummary.primaryGroup()`): feed, lesson sheet, profile, `Профиль`.
- Screens keep their content while they refresh instead of replacing it with
  an indicator: both sport tabs carry `refreshing` inside `Content` and a
  failed refresh keeps the last snapshot with a snackbar; the schedule renders
  its memory cache in the first frame (`ScheduleRepository.peekScheduleForRange`);
  the QR pass, the recordbook and its subject hub, a public profile and another
  user's friends open from the last answer (`RecordbookRepository` memory
  cache, `SocialRepository.cachedProfile` / `cachedUserFriends`, all cleared on
  sign-out). `UserFriendsFragment` no longer reloads on every start.
- Automatic refreshes are silent: the first load of a screen, a stale resume,
  a period change and the BARS switch no longer show the pull-to-refresh
  indicator over the content (or after the skeleton); only a pull or
  `Повторить` does. The sport catalogue shows its filters and week calendar
  before the lessons answer (`SportSignUiState.Content.initialLoading`).
- The subject hub shows its `Баллы` / `Расписание` tab strip at once for a
  current period instead of after the subject answers.
- A first load without any cache shows a skeleton (`core/ui/SkeletonView`,
  `SkeletonListAdapter` for the sport catalogue) instead of a circular
  indicator on the feed, schedule, both sport tabs, recordbook, subject hub,
  friends, people search, public profile, another user's friends and sport.
- Version `2.1.1` (version code 5); no Core, Backend or wire change.

## 2.1 — 2026-09-21

### 2026-09-21
- Version `2.1` (version code 4) on Core `1.2.0` and MyItmoApi `1.8.1`, both on
  Maven Central. Release signing reads `keystore.properties` (ignored; see
  `keystore.properties.example`), so `assembleRelease` produces a signed APK.

### 2026-09-20
- First-run flow: the QR widget step offers `Изображение спойлера`, the same
  photo picker and crop screen as settings, with `Выбрать другое` / `Вернуть
  стандартное` once an image is stored. The crop screen and the spoiler image
  contract moved to `core` (`core/ui/spoiler`, `core/settings`), and the
  repository now refreshes the widgets itself instead of the settings ViewModel.
- Home tab: a feed of cards instead of the placeholder. `Сегодня`/`Завтра` with
  the current lesson marked `сейчас`, the rest of the day, pending sport rows
  and a count of finished lessons; `Спорт` with the score progress and own
  queues; `Заявки в друзья`; dismissible hints for a missing widget, disabled
  notifications and disabled user services. Pull-to-refresh asks every source
  at once and a partial failure is one snackbar. Both FABs stay.
  `Настройки → Главный экран` hides card kinds (`home_hidden_cards`).
- The current lesson on the home card is marked by its accented time, the
  `сейчас` badge and a progress line instead of a filled row.
- Widget previews in the launcher picker match the current widgets: rebuilt
  Android 12+ preview layouts for all three widgets (the QR widget had none) and
  preview images rendered from the real widget renderers, with a night variant.
- The second fetch after a sport action (bookings, own schedule, schedule widgets)
  now runs 1 s later instead of 3 s and also reloads the sport catalogue, so a
  lesson that was full no longer stays full after cancelling.
- Every details sheet (lesson, pending sport, sport lesson) now starts with the
  same header: title, kind, the date with the time range and duration, teacher,
  place, `Открыть на карте`. A pending sport row on the home feed or in the
  schedule opens the sport tab's own sheet with the queue position, history and
  `Отменить`, and so does a booked sport lesson (matched by date and start, a confirmed
  booking before a queue for the same slot, then by section name);
  the sport data loads on first use exactly as the sport tab loads it; the schedule's simpler sheet remains only when the sport data has
  nothing about the queue. The QR pass screen shows the code at up to 300 dp
  instead of the full width.
- Subject hub in `Учёба`: a swipeable `Расписание` tab next to `Баллы` with the subject's upcoming lessons
  (next four weeks) with type, room and building, its teachers with the lesson
  types they run, and the LMS link when MyITMO sends one. A discipline whose
  id matches the schedule binds silently; a name-only match is offered as
  `Связать`, several matches ask which one, and confirmed links persist until
  sign-out.
- Lesson details: every schedule card opens a sheet with the subject, type and
  format, time, teacher, room and building, Zoom link and note; `Открыть на
  карте` hands the building to any map app through a `geo:` URI, using a
  curated directory of ITMO buildings with verified coordinates.
- Lessons with a meeting link get `Открыть видеозвонок` (no "Zoom" wording, the
  link itself is not shown) with the Material `videocam` icon, and schedule
  cards mark such lessons with the same icon. Pending sport rows open their own sheet with the status
  explanation, time, place and `Открыть в спорте`.
- `Друзья на паре` inside the sheet: the viewer's friends who attend the same
  lesson and share their schedule, from Backend `GET
  /api/schedule/lessons/{pairId}/friends?date=` (requires Core 1.2.0-SNAPSHOT
  with `friendsOnLesson`). Hidden without the opt-in; a row opens the profile.

### 2026-09-19
- Schedule widgets get a `Размер текста` choice per format (`Обычный`,
  `Крупный`, `Очень крупный`) on their settings pages and on the first-run
  widget steps; the preview follows it.
- After a sport sign-up or cancellation the app fetches the schedule and the
  bookings a second time 3 s later, outside the screen that asked, because
  MyITMO often answers the first fetch with the state from before the change.
- Schedule widget descriptors on Android 12+ ask only for the span the layouts
  need (180 dp minimum, explicit resize bounds, default span through
  `targetCellWidth/Height`), so a launcher with smaller cells has no reason to
  scale the widget down.
- Schedule widgets refresh a second time 3 s after a sport sign-up or
  cancellation, so a MyITMO reply that predates the change no longer leaves
  the widget stale until the next automatic update; failed widget refreshes
  are recorded in the diagnostics journal.
- Instrumentation runs skip the 45 s activity-lifecycle timeout that every
  `launchActivityForResult` close used to wait for.

### 2026-09-17
- First-run flow after sign-in: one screen per widget with its live preview,
  its own settings rows and a pin straight to the launcher; the ITMO.Widgets
  opt-in as a switch with the stored data named in full; the notification
  permission on its own step behind the opt-in. No summary screen. Every
  choice is stored when it is made, so skipping leaves a consistent app. The
  flow is a root destination gated on a per-installation flag that survives
  sign-out; `Повторить первоначальную настройку` in maintenance replays it.
- The single-lesson widget preview is now as tall as the widget; only the day
  list keeps the bounded preview area.
- Signed-out welcome now names what the app does in three lines instead of one
  sentence; the expired-session notice appears only when the session expired.

- People search shows Cyrillic names: MyItmoApi 1.8.1 sends `Accept-Language: ru`
  with every MyITMO request (without it the directory transliterates).

- Friend selector: recent chips no longer jump to the front on each tap. Their
  opening order and pending selection survive recreation; selection updates only
  its markers, and history changes after confirmation for the next opening.

### 2026-09-17
- Identity upload retries through WorkManager after a failure; an empty name
  from Backend renders as `Пользователь ИСУ N` instead of raw text.

### 2026-09-16
- Roadmap: BARS mark tracking and notifications added as Stages 37–38 inside
  v2.2; the QR quick-settings tile and static app shortcuts added to the home-feed
  stages; later stages renumbered to 39–45.
- Roadmap: Stages 11–45 now name files in the package-by-feature layout
  (`feature/<name>/{ui,presentation,domain,data,work}`, `app/`, `core/`) instead
  of the pre-refactor global `data`/`domain` packages; contextual destinations
  point at the overlay graph; Backend migrations renumbered after the existing
  `V3`; Core commands use JDK 17.
- Local diagnostics journal: `core/diagnostics` records warnings, errors and
  uncaught crashes to a bounded file after redacting tokens; `Журнал ошибок`
  in maintenance lists, copies and clears it. Sync, FCM, push and update
  failures that used to go to logcat now land there.

- Home MyITMO FAB opens an origin-restricted embedded browser with history,
  retry and external-browser fallback; web session data is cleared on sign-out
  or native account replacement, without exposing native tokens to JavaScript.
  Both home FABs are icon-only, with localized accessibility descriptions.

- Home QR FAB opens a full-screen pass with cached loading, refresh/retry and
  active cache-expiry handling; widget fallback semantics are unchanged.

- Sport details now offer sign in/out and queue actions in addition to the
  unchanged card controls, with one-shot routing and deadline revalidation.

- Public profiles now open viewer-scoped friends lists; independent friends
  privacy defaults to ALL and supports FRIENDS / NOBODY. Loading, empty, denied,
  retry and refresh-failure states use the shared social row and state styles.
- Profile: notifications and version rows removed (both remain in settings);
  compact GitHub and Telegram buttons with logos above sign-out, Telegram via
  `tg://` deep link with a web fallback.

- Split compact and full schedule-widget settings into independent pages, previews
  and preference keys, preserving existing choices. Early switching is compact-only;
  past/tomorrow controls are full-only; each has separate teacher visibility. The
  full list no longer removes an ongoing lesson because compact switched early.
- Another user's sport no longer waits for the merged sport schedule; it resolves
  confirmed lessons against the raw catalog, so it loads before the sport tab
  was ever opened in the process.
- FCM restored: messaging service, token sync, `sport` and `friends` channels,
  serialized WorkManager processing, sport auto-sign booking from pushes,
  friendship notifications that open the profile. Delivery is guarded by the
  recipient ISU and a signed-in session.
- Documentation restructured: tracked `AGENTS.md`, `docs/README.md` index,
  per-feature documents, decision records, English everywhere except README.

### 2026-09-15
- Social layer: `SocialRepository`, friends and requests screen, people search
  through MyITMO with Backend lookup, public profiles with schedule and sport
  entry points, another user's schedule and sport screens.
- Profile tab: study group, friends card with request badge, privacy,
  notifications and version rows.
- Friend picker aligned with the design language: quiet rows, container
  selection, `Друзья / Все` toggle, profile on long-press.
- BARS overlay on the recordbook behind a chip, using MyItmoApi 1.8.0.
- Resource and naming clean-up: one file per resource, semantic colours, uniform
  layout and view ids, one voice in user-facing strings.
- Real sport venues kept out of the building filter categories.

### 2026-09-08 — 2026-09-09
- Sharing audiences (`Все / Друзья / Никто`) with viewer capabilities from Core.
- Schedule timeline markers aligned; pending sport rows in the own schedule and
  both schedule widgets behind a default-off setting.
- Unified design pass: shared card styles, state styles, refresh helper,
  preserved schedule range and scroll on refresh.
- Sport session cards and details redesigned; collapsing score card.

### 2026-09-07
- Recordbook redesigned with live sport progress for physical education.
- Contextual overlay navigation stack; profile and settings with live widget
  previews; authentication and sign-out.

### 2026-07 — 2026-08
- QR widget and schedule widgets on the refactored architecture.
- Sport sign double-tap guard; friend schedule disabled without services.
