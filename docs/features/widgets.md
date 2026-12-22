# Widgets

Product behaviour: [Как это работает: виджеты](../how-it-works/widgets.md). Settings: [the widgets
gallery](../settings.md#widgets-gallery).

Six home-screen widgets: the next lesson (`Пара`, small and medium), the day (`Расписание на день`, large), the
cards (`Карточки`, Android 4 x 2 to 4 x 4, iOS medium and large) and sport (`Спорт`, small and medium), labelled beta (`(бета)` in the
picker names, a `бета` pill in the gallery); the classic list `Список пар` of 2.2; and the QR pass (Android resizable from 100 x 100 dp, iOS small, medium and large). From Android 12 each declares its default cells (`targetCellWidth`/`Height`: the cards and the day 4 x 4, the next lesson, the list and sport 4 x 2, the QR pass 2 x 2) and, so a wide launcher grid does not stretch it, a largest width (`maxResizeWidth`, 640 dp, the content column's). Android draws them as RemoteViews (ADR 0027) from
WorkManager workers and alarms; the app never registers a widget host. iOS draws them in WidgetKit from App Group
timelines ([iOS widgets](../ios.md#widgets)).

## Schedule widgets

- `ScheduleWidgetDataProvider` reads the own `ScheduleDays` of today and the six days after it (the days Сегодня and the
  schedule draw: the found changes, cancelled lessons, sport bookings and, while `Автозапись на спорт` and the
  services are on, the sport queues; while `Брони аудиторий` is on, the own room bookings). `load(refresh = true)` fetches first; `load(refresh = false)` reads the cache
  only.
- `ScheduleWidgetSelector.select` builds one `ScheduleWidgetSnapshot` at an instant:
  - `next`: the lesson to go to with its moment (`NOW`, `FIRST`, `NEXT`, `TOMORROW`), the countdown target `until`
    and the current lesson's `since`. A queue or a room booking never becomes the lesson to go to and a cancelled
    lesson is skipped.
    After the last lesson it is tomorrow's first lesson; `Следующая пара заранее` switches 15 minutes before the end.
  - `day`: the lessons of today or, once today is over and `Завтрашние пары вечером` is on, tomorrow, with their
    state and marks, the gaps of an hour or more, the time axis and the `сейчас` minute `now` (from an hour before
    the first lesson to the end of the last, null on tomorrow's day).
  - `week`: the six days after today (`WEEK_AHEAD`), tomorrow first, each a planned `DayWidgetContent` (summary
    `PLANNED`, every lesson upcoming, no `now`), the pages of the cards widget. An additive field: a file or timeline
    without it reads with no days ahead.
  - Each `WidgetLesson` carries the `LessonDetailsArgs` or `PendingSportDetailsArgs` its tap opens; a room booking
    row has `roomBooking`, `unconfirmed` and its place in `map` instead. Summaries count lessons only, and their end
    is the lessons' end (a booking after them does not move it); a day of bookings alone says `бронь`. Additive
    fields: a file or timeline without them reads as no booking.
  - A snapshot with a queue has an exact official-only `officialFallback` and `pendingValidUntil`; the store shows
    the fallback once the queue rows are off or the deadline passed.
- Android draws the snapshot at the moment of drawing: the countdown text and the progress of the next-lesson widget come from
  `until` and `since` and the clock. While `ScheduleWidgetSnapshot.isLive` (a countdown or the `сейчас` line), a
  non-waking alarm (`ScheduleWidgetWork.scheduleTick`) redraws both widgets every minute from the cache, without a
  request; the next boundary (a start, an end, the early switch, an hour before a first lesson, a midnight), the
  hourly periodic work and, only while a queue shows (`pendingValidUntil`) with the auto sign and the opt-in on, the
  7-minute queue refresh run the worker with a fetch. The queue's booking itself arrives by push. The providers set
  `updatePeriodMillis="0"`: the periodic work is their only hourly source (the QR widget keeps its hourly one).
- Android publishes a snapshot, renders the widgets and sets the next alarms under the same lock.
  A late minute tick or failed load cannot replace a completed refresh. When two refreshes overlap,
  the later publisher reselects from the current cache, including the time of the next boundary.
  Neither the network fetch nor this second selection holds the publication lock.
- The next-lesson widget is one provider (`SingleLessonWidgetProvider`) with two layouts: from API 31 a responsive `RemoteViews(Map)`
  (small from 110 dp, medium from 250 dp wide); below it the layout of the widget's narrowest width.
- The day widget (`DayTimelineWidgetProvider`): from API 31 one layout per launcher size (`OPTION_APPWIDGET_SIZES`)
  with the hours, gaps, lessons and the `сейчас` line placed at their minutes (`DayTimelineLayout`: a lesson keeps at
  least two lines' height, an hour at most 32 dp times the text size, so a short day stays compact at the top). The
  `сейчас` line never crosses a lesson's text (iOS draws the same). Below API 31 the lessons stack in a list.
- The classic list (`DayScheduleWidgetProvider`, `Список пар`) is 2.2's list widget on the same snapshot:
  `ScheduleListRows` turns `day` into a header, a row per lesson and the end marker, or one message row. The rows are
  inline `RemoteCollectionItems` with ids from their identity; `ScheduleWidgetRemoteViewsService` serves the same rows
  to a launcher that still binds 2.2's adapter. The end marker stays only when every row, measured at the launcher's
  smallest size, fits above it, so it never shows cut. It reads the day widget's settings (`full_widget_*`). The list
  draws no clock, so the minute tick skips it; the minute tick redraws the next-lesson, day and cards widgets.
- The cards widget (`CardsWidgetProvider`, `Карточки`) pages through `cardsPages()`: the day `day` shows (today,
  or tomorrow once today is over), then the days of `week` after it, through the sixth day after today. The title is
  `Сегодня`, `Завтра` or the weekday; the subtitle the date and `ещё 3 пары`, `4 пары и спорт`, `на сегодня всё` or
  `пар нет`. A card per lesson (today's past ones are left out, whatever `скрывать прошедшие пары` says): the start
  over the end, the subject, the type chip (`отменена`, the queue and `ждёт согласования` on the warning tone) and `room · teacher` (the
  teacher per the day widget's setting). The current lesson, or else the next one, sits on the primary container;
  the current one adds the wavy progress (`widget_progress_wave` over `widget_progress_track`, clip drawables moved
  by `setImageLevel` on the minute tick) and `ещё N мин`. No scrolling: from API 31 one layout per launcher size, the
  cards that fit (estimated heights per text size, `CardsWidgetRenderer.fit`) and a last row `13:30 · Лабораторная`
  with `ещё 2 пары` for the rest; at least one card.
- Its arrows send `ACTION_PAGE` to the provider with the target page; `CardsWidgetPageStore` keeps
  `cards_widget_page_<appWidgetId>` (page and tap time) in `app_preferences`, and the widget redraws at once. The page
  holds 5 minutes after the last tap (`CardsWidgetPage.RESET_AFTER`) and ends at midnight or when the clock goes
  back; a turned widget that draws no clock gets one more tick at the reset, a live one returns on its minute tick.
  Removing a widget forgets its page. Settings are the day widget's (`full_widget_*`).
- Placed widgets keep their provider: a list placed in 2.2 is `DayScheduleWidgetProvider` and stays a list; the day widget is a
  new provider that no release had shipped (ADR 0027, amended 2026-10-18).
- Snapshot: kotlinx JSON in `noBackupFilesDir/widgets/schedule_snapshot.json` (`ScheduleWidgetSnapshotStoreImpl`,
  `AtomicTextFile`), `formatVersion` 3 written first; another version (2.2's file, version 2) reads as loading
  until the next update. The store is a session cleaner: cleanup invalidates in-flight worker tickets before
  clearing disk, so an old account's snapshot cannot land in a new session. `AndroidSessionLifecycleEffects`
  cancels widget work before a session change and renders signed-out placeholders after.
- Taps go through the route queue of `MainActivity` ([navigation](../architecture.md#navigation)), each target
  with its own data URI (`WidgetIntents`): a lesson opens its sheet (`ACTION_OPEN_LESSON`), a queue its sport lesson
  (`ACTION_OPEN_SPORT` with the lesson), a room booking its room on the campus map (`ACTION_OPEN_ROOM` with the
  place as `LessonDetailsArgs` JSON), the day header and the rest of the widget the schedule.
- Sport actions, preference changes and the services gate force an update through `WidgetRefreshCoordinator`; a
  sport action adds a follow-up 1 s later because MyITMO may first return the old schedule. Failed refreshes log
  a `ScheduleWidget` diagnostics warning.
- Text size (`WidgetTextSize`) is in the snapshot per format and applied on every render.

### Timeline (WidgetKit)

`ScheduleWidgetSelector.timeline` (via `ScheduleWidgetDataProvider.loadTimeline`) emits an entry at the start and at
every boundary, merging neighbours that differ only in the `сейчас` minute; an entry whose day shows the line
carries `nowTicks` (every 5 minutes, `{at, minute}`), from which the reader shows the entry with that `now`.
`ScheduleWidgetTimelineJson`, version 2: `{"version", "generatedAt", "validUntil", "palette", "entries":
[{"validFrom", "snapshot", "nowTicks"}]}`, nulls omitted, defaults written, ISO-8601 UTC. `version` stays for
additive fields and goes up for a rename or removal; readers accept only their own. Fixture:
`shared/feature-schedule/fixtures/schedule-widget-timeline-v2.json`. Countdowns are system live text on iOS
(`until`, `since`); Swift takes no time decision.

The iOS lesson progress is value-based (`WidgetLessonProgress`): `ProgressView(value:)` in the home-screen widget
and a `Gauge` on the Lock Screen at the entry's date (the frozen sample's in the gallery), so it moves at the
5-minute ticks and the lesson boundaries. A timer `ProgressView(timerInterval:)` behind a custom style turned the
small and medium widgets blank during a lesson on devices. The bar takes the footer's width left of the countdown, at
least 24 pt; the countdown keeps its width first and shrinks with the line.

## Sport widget

The score ring uses the widget theme's tertiary colour for visits and primary colour for bonuses.

- `SportWidgetDataProvider` fetches as `Моё` does: the score from My ITMO, the bookings with their queues (the queues
  only through the custom-services gate of `SportDataRepository`; demo data in a demo session). Signed out it
  starts no request.
- `SportWidgetSelector` makes `SportWidgetSnapshot`: `visits`, the credited `bonus` (at most 40), their `total`, and
  up to two bookings or waiting queues that have not ended, nearest first, with their day (`TODAY`, `TOMORROW`,
  `LATER`), time, section, MyITMO's building address and status (`BOOKED` `записаны`, `QUEUE` `очередь 2 из 5`,
  `UNPUBLISHED` `ждём расписание`). `done` (100 or more) closes the ring in green. No score: `ERROR`; no bookings:
  the ring alone.
- Android: hourly periodic work, an update after every sport action, and an RTC alarm at the snapshot's next change
  by itself (a booking ends, a midnight; `SportWidgetLoad.nextChange`). The snapshot is kept in
  `noBackupFilesDir/widgets/sport_snapshot.json` (`formatVersion` 1, `SportWidgetSnapshotStoreImpl`, a session cleaner) for launcher
  redraws. The ring is three white `ALPHA_8` arc bitmaps tinted per render, so it follows light and dark like the
  text. Small and medium are one responsive provider, as the next-lesson widget.
- iOS reads the App Group file sport-widget-v1.json (`SportWidgetTimeline`, entries at each booking end and midnight),
  which `SportWidgetWriter` (`shared/feature-sport/src/iosMain`) computes a week ahead on the session, the widget
  theme, after a sport action and as the `sport-widget` background step; fixture
  `shared/feature-sport/fixtures/sport-widget-timeline-v1.json`. Details: [iOS app](../ios.md#widgets).
- Taps: the widget opens Спорт, a booking row its lesson (`ACTION_OPEN_SPORT` with the lesson id).

## QR widget

Settings: the `Пропуск` sheet of the gallery ([settings](../settings.md#qr-widget)).

- Widget, worker and renderer stay in `:app`; the pass, cache and per-widget reveal state
  (`qr_widget_state_<appWidgetId>`) are `QrCodeRepository` and `QrWidgetStateStore` of `:shared:feature-qr`, shared
  with the pass screen ([QR pass](qr.md#data)).
- Android initially shows a pass icon with no code. If the launcher restores a widget after the process died
  during an animation, the worker redraws it and restores its tap action. It leaves a running animation alone.
- The widget draws the last cached code at any age (`currentQrHex(allowExpired = true)`), with no caption, until
  `QrWidgetUpdateWorker` or a tap fetches a new one; the one-hour freshness of the cache never blanks it. iOS draws
  the same way ([iOS app](../ios.md#widgets)).
- iOS has no hourly worker: the background runner's QR step fetches a pass older than an hour while a QR widget is
  placed, when iOS wakes the app, at launch and on return to the app ([background refresh](../ios.md#background-refresh)).
- The sheet's preview uses the real bitmap and animation renderers on a labelled sample payload, never an active
  pass; no network request or widget registration. It reflects every change at once; a tap reveals or hides the
  sample, a changed animation plays once, motion stops when the screen is hidden.
- Animation and custom-image rows are disabled while the spoiler is off.
- Size: placed at 2 x 2 from Android 12 (`targetCellWidth`/`Height`), resizable from 100 x 100 dp to 400 x 400 dp.
  The code is a square of the shorter side (the image scales to fit); `QrWidgetLayout` keeps an 8 dp margin, 4 dp
  when the shorter side is under 140 dp, set on every render from the launcher's sizes (`widgetShortSide`,
  `WidgetSizes.kt`). A resize (`onAppWidgetOptionsChanged`) redraws from the cache in the same state, with no
  request; during a reveal the frames keep the margin and the settled render applies the new one.
- Samsung's Flex Window (the Flip5's and later cover screen) lists a widget only with Samsung's
  `com.samsung.android.appwidget.provider` meta-data and a `keyguard` provider of at least 352 x 339 dp, which would
  change the widget everywhere else; it is not declared, so the widget needs Good Lock there
  ([ADR 0045](../adr/0045-adaptive-layout.md)).
- Custom spoiler image (`core/qr/CustomSpoilerManager`): the photo picker (document picker on older devices), then a
  square crop with cancel, rotate and confirm; cancelling either step keeps the old image. Saved atomically as a
  bounded 420 x 420 PNG; widgets refresh only after success, a failed replacement keeps the previous image.
  `Сбросить изображение спойлера` removes it.
- `Добавить в шторку` (Android 13+, while the device flag `qr_tile_added` is off) shows the system dialog
  (`StatusBarManager.requestAddTileService`). Added or already added: the flag is set and the row leaves (already
  added also says `Плитка уже в шторке`); declined or in progress: nothing; other errors: `Не удалось добавить
  плитку`. The flag survives sign-out; removing the tile from the shade clears it. The tile keeps the system's style.
- The spoiler is noise in the code's colours, never derived from the pass: on Android small rounded squares in the
  shades between them (`QrBitmapRenderer.renderNoise`), unless a custom image replaces it.
- iOS: `Динамические цвета`, the spoiler and the custom image, no animation; the noise is random modules drawn
  like the code, and the code fades in instead of the circle ([degradations](../ios.md#degradations)). The image
  comes from `PhotosPicker` and a square crop with cancel, rotate and confirm, saved as the same 420 x 420 rounded PNG
  into the App Group, and shows in full colour only: tinted and clear home screens draw the noise
  ([iOS app](../ios.md#widgets)). The switches and the image reach placed widgets at once.

## Theme colours

`Виджеты в цвет темы` (`widgets_follow_app_theme`, on by default,
[settings](../settings.md#widgets-in-the-apps-colours)).

- On, the next-lesson, day, sport and QR widgets draw with the scheme `Оформление` gives (accent or `Свой цвет`,
  style, contrast; with `Как обои` at the default style and contrast the wallpaper's scheme on Android 12+, the brand
  scheme elsewhere). The widgets keep their layouts, shapes, lesson type colours and status tones
  (`очередь`, `записаны`). The switch controls the palette.
- Android widgets and full-colour iOS Home Screen widgets use `Тема` in `Оформление` while the switch is on.
  With the switch off, widgets use their default palette and the system's mode. Tinted and clear iOS widgets
  and the Lock Screen use the system's rendering.
- `Чёрный фон` does not reach the widgets: a widget is a card on the home screen, so it keeps the surface tone (a black
  tile would vanish on a dark wallpaper).
- One resolver: `ThemeSpec.widgetPalette()` (`:shared:core`, `core/settings/ThemeSeeds.kt`, built without Compose from
  material-color-utilities) -> `WidgetPalette`. Android calls `widgetPalette(context)` (`:shared:designsystem`), which
  takes the wallpaper's own scheme where the app does; iOS writes the core palette into every App Group file
  (`palette`). Android's `WidgetThemeSource` supplies the mode and the optional palette. `WidgetPalettesTest` holds the core
  palette equal to the roles of `resolveColorScheme` for every seeded appearance.
- `WidgetColors` resolves colours in the app's chosen mode for `Светлая` and `Тёмная`. In `Системная`, the launcher
  selects resources and light/dark pairs on Android 12+. Older launchers and the QR bitmap use the system mode at
  the last render.
- QR precedence (`QrColorResolver`): without `Динамические цвета` the code is black on white (it always scans).
  With them the code and spoiler use the same palette and mode rules as the other widgets.
- The switch or any `Оформление` change redraws installed widgets at once (`WidgetRefreshRequester.refreshAll`); the
  gallery's previews follow both.

## Previews

- Launcher picker: `previewImage` PNGs (`res/drawable{,-night}-420dpi/widget_*_preview.png`) are the real
  renderers on the sample day, written by `WidgetPreviewImagesTest` with `ITMO_WRITE_WIDGET_PREVIEWS=1`; the Android
  12+ `previewLayout`s show the same images. Regenerate them whenever a widget layout changes.
- Android 15+ picker: `WidgetPickerPreviews` replaces those images for `Пара`, `Расписание на день`, `Карточки`,
  `Список пар` and `Спорт` with the sample drawn with the current widget settings and theme (`AppWidgetManager.setWidgetPreview`).
  The system rate-limits the call, so it runs only when an input changed since the system last took them (stored in
  `DeviceHintPreferences`): the app's install or update time, the effective light/dark mode, the widget palette, the schedule
  widget settings; checked at app start, on a configuration change and with every `refreshAll`, two seconds after
  the last call. A refused call is retried at the next check. The pass keeps its static image.
- Pin dialog: `Добавить` passes `EXTRA_APPWIDGET_PREVIEW` (`WidgetPinPreviews`), the widget as it will be placed:
  the schedule from the cache (`ScheduleWidgetDataProvider.load(refresh = false)`, without queued sport rows), sport
  from its last snapshot, the pass under its spoiler whatever the setting. Without data (signed out, nothing cached,
  no sport snapshot yet) it is the sample. Nothing starts a request, and a demo session shows its demo data. The
  classic list has no dialog preview below Android 12L (its compat rows need a placed widget's id). The cards show
  their first page. A launcher may
  ignore the extra and show the static preview.
- The gallery's previews: real renderers on sample data via `core/ui/widget.WidgetPreviewFactory`, each laid out at
  its launcher size and shrunk as a whole to its card's width; `QrPreviewBitmapCache` holds at most four bitmap
  pairs, off the main thread. Previews never register a host, create PendingIntents, touch the network or write
  snapshots.
- Android's gallery, pin dialog and dynamically published picker previews use the same mode as placed widgets.
  On iOS the in-app widget previews inherit the app's appearance.
  WidgetKit's picker reads the saved mode for the widget preview. iOS draws the picker interface in its own appearance.
