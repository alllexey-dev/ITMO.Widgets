# Requests

`Заявки и справки` lists the student's own Заявки from my.itmo (certificates, applications) with their status and the
handling office's comment. Read-only for now. The code is the `:shared:feature-requests` module; the spec is issue
#592 (this screen #708). Vocabulary: [GLOSSARY.md](../../GLOSSARY.md#requests).

Not here yet, each with its own issue: the request sheet with the fields and the application PDF (#709), the bell
event when a status changes (#710), filing a request from a native form (#712) and cancelling one (#713). The seams
they build on: `RequestRow.id` and `Request.templateId` name the request and its template, a row is a plain
`ListRow` that gains `onClick` for the sheet, and `RequestsRepositoryImpl.refresh` is where the previous and the new
answer meet, as `TuitionRepositoryImpl` hands them to its bell events.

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
  a few hundred characters and are not cut: there is no sheet to read the rest in yet.
- A row is one element for TalkBack and VoiceOver and opens nothing.
- States: loading (no stored answer yet); `Заявок нет` for none; `Не удалось загрузить` with the error and `Повторить`
  when nothing is stored and the request failed. Pull to refresh on both platforms.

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
- **Privacy.** Nothing goes to Backend or a widget, nothing is logged; exception messages carry no request text.
- **Demo.** `DemoMode` is checked before the client: the demo answers with `DemoRequests` (four fictional requests,
  one in work, one with a long comment) and sends nothing (`RequestsDemoGateTest`).

## iOS

`RequestsScreen` is a SwiftUI screen over the same view model (`Routes+Requests.swift`, `RouteFeature.REQUESTS`); the
Профиль row comes from the same `ProfileEntrySource` through `MeViewModel`. Snapshot tests:
`iosApp/Tests/SnapshotTests/Features/RequestsSnapshotTests.swift` over `RequestsSamples`, the list also at AX1.

## Tests

- `RequestsViewModelTest`, `RequestsProfileEntryTest`, `RequestsDemoGateTest` (`androidHostTest`): the real MyItmoApi
  client over a Ktor `MockEngine` for my.itmo.ru with synthetic fixtures in
  `src/androidHostTest/resources/myitmo/requests/`, a fixed clock and a fake file system. They cover the order, the
  dates, the open rule with an unknown number and an empty label, none, offline from the stored answer with its age,
  an ITMO error and an undecodable answer, a write failure, sign-out (also while a request is on its way) and another
  account's file; the row with and without a count, before any answer, and its 3-hour refresh.
- `RequestsScreenTest` (texts and touch targets), `RequestsScreenshotTest` (baselines in
  `shared/feature-requests/screenshots/`), `RequestsModuleTest`.
