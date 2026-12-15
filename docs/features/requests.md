# Requests

`Заявки и справки` lists the student's own Заявки from my.itmo (certificates, applications) with their status and the
handling office's comment; a request opens its sheet with the fields as entered and the application PDF. A status
change goes to the bell and, from the background check, to a notification. Read-only for now. The code is the
`:shared:feature-requests` module; the spec is issue #592 (the list #708, the sheet #709, the bell #710).
Vocabulary: [GLOSSARY.md](../../GLOSSARY.md#requests).

Not here yet, each with its own issue: filing a request from a native form (#712) and cancelling one (#713). The seams
they build on: `RequestRow.id` and `Request.templateId` name the request and its template; `RequestDetails.isOpen` (the
sheet's tag is neither `processed` nor `rejected`) is where a cancel action would appear on the sheet, under the
header.

## Open requests

my.itmo publishes no dictionary of the numeric `status` of a request. The one value seen live is 1, `Обработана`
(the request sheet's tag `processed`, every request of one account checked on 2026-12-14); other numbers exist and
differ by request type.

**Rule:** a request is open while its status is not known to be final (`RequestStatus.isOpen`). Known final statuses
are `RequestStatus.FINAL`, today only `PROCESSED` (1). An unknown number counts as open rather than being guessed
done: the cost of an unknown final status (a rejected request, say) is a count one too high until its number is
added to `FINAL`, while guessing the other way would hide a request the office has not handled. Add a number only
after it is seen live with a final tag (`processed` or `rejected` in `getMyRequest`).

The status text on screen is always my.itmo's own `status_name`; the app maps no number to a word. An empty label
shows `Статус не указан`.

## Профиль row

`RequestsProfileEntrySource` contributes `Заявки и справки` to Профиль through `core/profile/ProfileEntrySource`
([Profile](me.md)): icon `ASSIGNMENT`, `AppRoutes.Requests` on tap. The row is always shown, since every student can
file a request; its status is `2 в работе` while the stored answer has open requests, nothing when all are final,
there are none, or no answer has come yet. A Профиль that finds no stored answer, or one older than 3 hours, asks
my.itmo again once; a failure keeps the stored answer and its count.

## Screen

`AppRoutes.Requests`, a screen pushed from Профиль, over `RequestsViewModel` (Android `ui/RequestsScreen.kt` in
`androidMain`, iOS `iosApp/Sources/Features/Requests/RequestsScreen.swift`). `RequestsPresenter` builds the state.

- The title carries `2 в работе` while a request is open.
- One group of rows, **newest filed first** (`createdAt` descending, then the larger id). Each row: the request's
  name; `Подана 12 ноября`, or `Подана 1 декабря · обновлена 3 декабря` when my.itmo changed it on a later day
  (dates in Moscow, the year only outside the current one); my.itmo's status in a pill, primary while open, success
  when final; the office's comment in full under it, with character references decoded (`htmlText`). Comments run to
  a few hundred characters and are not cut.
- A row is one element for TalkBack and VoiceOver; a tap opens the request's sheet. The row draws no chevron.
- States: loading (no stored answer yet); `Заявок нет` for none; `Не удалось загрузить` with the error and `Повторить`
  when nothing is stored and the request failed. Pull to refresh on both platforms.

## Sheet

`AppRoutes.RequestDetails(requestId)`, a sheet at the tall height (`SheetPolicy.TALL`, so it does not jump when the
fields arrive) titled `Заявка`, over `RequestSheetViewModel` (Android `ui/RequestSheet.kt` and `RequestSheetRoute.kt`,
iOS `iosApp/Sources/Features/Requests/RequestSheet.swift`). `RequestSheetPresenter` builds every text. Top to bottom:

1. **Header**: the request's name as a heading, the list's dates line and my.itmo's status in a pill (primary while
   open, success when final), read as one heading. It comes from the stored list at once; for a request the list lacks
   (a deep link to an id) the name and status come from my.itmo's answer and there is no dates line.
2. **Комментарий**: the office's comment from the stored list in full, selectable. Hidden without one.
3. **Файлы**: the request's print files (`print_files` of `GET /api/requests/my/{id}`), with their count. Hidden when
   my.itmo lists none.
4. **Данные заявки**: the fields as entered, in my.itmo's order, the label over the value. `My ITMO не показывает полей этой заявки`
   when the request has none.

While my.itmo answers, sections 3 and 4 are a spinner; a failure with nothing of this process kept is
`Не удалось загрузить`, the reason and `Повторить` in their place, while the header and the comment stay.

### Fields

Each field is my.itmo's `entered_fields` entry, label and value with character references decoded and trimmed:

| my.itmo kind | Shown |
| --- | --- |
| `text`, `number`, anything unknown | the text as entered |
| `date` (`dd.MM.yyyy`) | `1 сентября 2025`; a value that is no such date stays as written |
| `date_time` (`dd.MM.yyyy HH:mm`) | `18 декабря 2026, 14:30`; otherwise as written |
| `option` (one choice) | the chosen option's text as my.itmo sends it |
| several options | my.itmo's text as sent (`В банк, По месту работы`); the app does not split or reorder it |
| `file` | `Файл - в My ITMO` in the secondary colour: my.itmo gives no way to download an attached file |
| empty value of any kind | `Не заполнено` in the secondary colour |

The format of a field with several options was not seen live; the sheet shows whatever text my.itmo sends.

### Files: the application and ready documents

my.itmo lists print files per request; each has a name and a download id.

- **The application** (`Заявление`) is the file whose id is the request's own: the PDF my.itmo generates from the
  entered fields, the one my.itmo offers as "download the request". Every request seen live has exactly this one.
- **A ready document** (`Готовый документ`) is any other numeric id: a document the office attaches as the result
  (a signed certificate, say). Not seen live; it is downloaded the same way, by its own id.
- A file without a numeric id (a path) cannot be downloaded here: no action, `Открывается только в My ITMO` in a pill.

Two entries with the same id are the same bytes and show once. A tap downloads the file through
`requests.downloadMyRequest(id)` and opens it: Android an `ACTION_VIEW` intent on a `content://` URI with a read grant
(`Нет приложения для этого файла` on the file when no app opens it), iOS Quick Look. One file at a time:

- **In progress**: a spinner in place of the download icon; taps do nothing.
- **Failed**: a red pill on the file, `Нет сети` offline or `Не скачалось` for anything else, and a retry icon; a tap
  tries again. A file whose download lands after sign-out is not saved.
- **Offline**: the header and the comment show from the stored list; the fields and files show if this process has
  fetched them, else the error with `Повторить`; a file tap fails with `Нет сети`.

A downloaded file keeps my.itmo's name made safe (core's `AttachmentNames`), with `.pdf` added to a PDF (detected by
its `%PDF-` header) that lacks it; anything else opens as `application/octet-stream`.

## Bell and notification

A status change of an own request (`Справка готова`) is told in the bell and by a notification, without opening the
app.

- **Diff** (`RequestsBellEvents`, requests_bell.json in the no-backup directory, 60 days, at most 50 events, cleared
  on sign-out): every successful refresh, whoever asks (the screen, Профиль or the background check), compares the
  previous stored answer with the new one. my.itmo has no dictionary of the status numbers, so a change is a new
  `status_name` (trimmed) of the same request id; a new number under the same label is none. The first answer is a
  baseline. A request that is new (just filed) or gone, a new status without a label and a change of anything else
  (the comment, the dates) record nothing. An event holds the request's id, its name and both labels, never a field
  or a comment. The demo records nothing.
- **Bell** ([the bell](home.md#the-bell), qualifier `requests`, kind `REQUEST`, `RequestsBellSource`): the request's
  name with my.itmo's label `было` and `стало` (`Статус не указан` for an empty one before). A row opens the
  request's sheet over Сегодня (`AppRoutes.RequestDetails`).
- **Background check**: `RequestsCheckPart` is a part of the check `Общежитие и оплата`
  ([notifications](notifications.md#requests)), so it runs in the same Android work and the same iOS step
  (`RefreshStepKeys.PAYMENTS`). It asks my.itmo every run (three hours) while a request is not known to be final
  ([Open requests](#open-requests)), otherwise once a day. The demo and a signed-out device ask nothing.
- **Notification** (channel `requests`, switch `Заявки и справки`, [settings](../settings.md#notifications)): one per
  bell event, the request's name over `Новый статус: Готова к выдаче`; the lock screen shows `Статус заявки изменился`
  only. A newer status of the same request replaces its notification. A tap opens the request's sheet over Сегодня
  (`ACTION_OPEN_REQUEST` with the id; without a usable id `Заявки и справки` over Профиль). An event found by the
  screen is posted by the next run of the check too. With the switch off the bell still fills and nothing comes later.

## Data

`RequestsRepositoryImpl` (one instance, `requestsModule`) calls MyItmoApi's `requests.getMyRequests()`
(`GET /api/requests/my`) on every refresh and keeps `id`, `name`, `notice`, `status`, `statusName`, `templateId`,
`createdAt` and `updatedAt`.

- **Stored answer.** The last successful answer is kept in requests/requests.json in the no-backup directory
  (`RequestsFileStore`) with its wall-clock time and the account's ISU. The screen and the Профиль row read it
  first, so they open offline. A file of another account or a corrupt one is removed. Sign-out removes it
  (`SessionDataCleaner` `requests`); an answer that lands after sign-out is dropped.
- **Offline and errors.** A failed refresh keeps the stored answer and the screen shows it dimmed under
  `Обновлено N ч назад` (core's `updatedAgo`); a later successful refresh drops the line. Errors map in core's
  `toMyItmoAppError`; an answer MyItmoApi cannot decode is its redacted `MyItmoException.Decode`. A file that cannot
  be written is `AppError.Unknown` and changes nothing.
- **The sheet's answer** (`requests.getMyRequest(id)`, `GET /api/requests/my/{id}`) is kept in memory only, per
  request, for this process: it is shown at once on the next opening and asked again. Sign-out drops it; an answer
  that lands after sign-out is dropped.
- **Downloaded files.** Only the last opened file is kept, in the app's cache (Android `cacheDir/request-files`, iOS
  `tmp/request-files`), which no backup includes. Both platforms share core's `AttachmentFiles`
  ([ISU messages](isu-messages.md) use another folder of it). Sign-out removes the folder (`SessionDataCleaner`
  `requests`), and so does a stored list of another account found at the next sign-in.
- **Privacy.** Requests, fields and files are personal. Nothing goes to Backend or a widget, nothing is logged;
  exception messages and `toString` carry no request text.
- **Demo.** `DemoMode` is checked before the client: the demo answers with `DemoRequests` (four fictional requests,
  one in work, one with a long comment) and sends nothing (`RequestsDemoGateTest`). Their sheets have fictional
  fields of every kind and a small generated one-page PDF (`DemoPdf`) as the application; one has a ready document.

## iOS

`RequestsScreen` is a SwiftUI screen over the same view model (`Routes+Requests.swift`, `RouteFeature.REQUESTS`); the
Профиль row comes from the same `ProfileEntrySource` through `MeViewModel`. A row opens `RequestSheet` through
`AppRouter` (a SwiftUI sheet). Snapshot tests: `iosApp/Tests/SnapshotTests/Features/RequestsSnapshotTests.swift` over
`RequestsSamples` and `RequestSheetSamples`, the list and the sheet also at AX1.

## Tests

- `RequestsViewModelTest`, `RequestsProfileEntryTest`, `RequestsDemoGateTest` (`androidHostTest`): the real MyItmoApi
  client over a Ktor `MockEngine` for my.itmo.ru with synthetic fixtures in
  `src/androidHostTest/resources/myitmo/requests/`, a fixed clock and a fake file system. They cover the order, the
  dates, the open rule with an unknown number and an empty label, none, offline from the stored answer with its age,
  an ITMO error and an undecodable answer, a write failure, sign-out (also while a request is on its way) and another
  account's file; the row with and without a count, before any answer, and its 3-hour refresh.
- `RequestsBellEventsTest` and `RequestsCheckTest` (`androidHostTest`): the diff (baseline, a new label, a new number
  under the same label, a new, gone or otherwise changed request, a lost label), the bell row and its route, and the
  check with the requests' part: one notification per change on the channel `requests`, its own switch (and the
  dormitory's switch not silencing it), the cadence over open requests, the demo and a signed-out device.
- `RequestSheetViewModelTest`: every field type and an empty request, the header from my.itmo for a request the list
  lacks, offline and `Повторить`, the memory-only answer, the application and a ready file downloaded and opened, a
  failed download and its retry, no viewer, bytes that are no PDF, sign-out and another account removing the files.
  `RequestsDemoGateTest` also opens every demo file.
- `RequestsScreenTest` (texts, touch targets, a row opening its sheet), `RequestSheetTest` (texts, touch targets,
  a file tap, `Повторить`), `RequestsScreenshotTest` (baselines in `shared/feature-requests/screenshots/`),
  `RequestsModuleTest`; app `AttachmentFoldersTest` (every folder is a FileProvider path).
