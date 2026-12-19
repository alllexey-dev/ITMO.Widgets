# Sheet scores

Part of the [recordbook](recordbook.md).
Product behaviour: [Как это работает: оценки](../how-it-works/grades.md).

The own total of a subject from a teacher's public Google Sheet. The downloaded sheet,
names and scores stay on the device. Local use does not require ITMO.Widgets
([0014](../adr/0014-sheet-scores-on-device.md)). With an agent, the verified settings
[sync automatically](#sync-boundary). Only `Посчитать с ИИ` for a sheet a link shares
with a flow or everybody asks Backend for an analysis, never with sheet data
(decision [0038](../adr/0038-ai-sheet-formula.md)). `feature/resources` only offers the action.

## Connecting

- A link is a sheet when `core/resources/GoogleSheetUrl` accepts it
  (`https://docs.google.com/spreadsheets/d/<id>` or `.../u/<n>/d/<id>`, `gid` from the fragment, then
  the parameter; published `/d/e/...` addresses are not sheets). A Google Drive file (`https://drive.google.com/file/d/<id>`,
  `.../u/<n>/d/<id>`, `/open?id=<id>`) is read by the same id at the Sheets address: an `.xlsx` uploaded to Drive
  exports and lists its tabs like a sheet. Its link offers `Мои баллы` only under `Баллы` (`SubjectLink.offersSheetScores`),
  elsewhere it may be a PDF; a file that is no spreadsheet fails as `Таблица закрыта`. `Посчитать с ИИ` takes a
  Drive file too: Backend's link policy normalizes it to the sheet of its id.
- `Мои баллы` opens `AppRoutes.SheetScores(SheetScoresArgs)` with the link's `ResourceScope`
  (`discipline_id` and period) and `linkId`, `SubjectLink.sharedLinkId`: the link's id when it is a Backend link
  shared with a flow or everybody, else null. One connection per scope; a new one replaces the old after a successful
  choice. The connection keeps the link id; `Изменить итог` passes it again (or the id of the subject's link with the
  same address).
- The workbook lives only in the view model, never in saved state; after process death it is
  downloaded again. A failed write keeps the choice.
- Name search appears for more than 8 student rows. Student rows start at the topmost name or ISU
  above the row in its column; empty cells and up to two other texts are skipped, a people title
  such as `ФИО` ends them. A name is 2-8 words.
- The sheet asks one question per step (`SheetScoresUiState`): several own rows `Какая строка ваша?` (`Ваше имя есть
  в нескольких строках`, the tab under each name); no own row `На каком листе ваша группа?` (`Не нашли вас по имени и
  ИСУ`), then that tab's rows with a back arrow to the tabs. A found total is saved at once and the sheet closes.
- A failure shows its title and one line why: `Таблица закрыта` (`Баллы читаются только из таблиц, открытых по
  ссылке`), `Таблица слишком большая` (`Каждый её лист больше 5 МБ`), `Строка не найдена` (`Возможно, её удалили или
  переименовали`), `Столбец не найден` (`Возможно, столбец или лист удалили`); only `Нет связи` has `Повторить`.

## Downloading

`PublicSheetClient` (`commonMain`, one Koin single) owns a Ktor client over the platform engine
(OkHttp / `darwinHttpEngine()`), without cookie store or cache:

- No `HttpCookies`; `HttpRedirect` never goes from HTTPS to HTTP; `HttpTimeout` 15 s connect, 30 s
  between bytes, 90 s per request.
- Requests only to `https://docs.google.com/`; nothing in the demo session. Bodies are streamed up to
  the limit. Addresses and bodies never reach the log or an exception.
- A tab: CSV `GET /spreadsheets/d/<id>/export?format=csv&gid=<gid>`. Not `text/csv`, 401 or 403 falls
  back to `GET /spreadsheets/d/<id>/htmlview/sheet?headers=false&gid=<gid>` (`SheetHtmlGrid`, Ksoup,
  `table.waffle`, `colspan`/`rowspan` spread).
- Tabs: `GET /spreadsheets/d/<id>/htmlview`, the `items.push({name, pageUrl, gid})` lines
  (`SheetTabsParser`). The link's tab first; at most 50 tabs, 4 at a time. `gviz/tq` and `pubhtml`
  are not used.
- Closed: a sign-in page (`accounts.google.com`, `/ServiceLogin...`, `/v3/signin...`) at any step,
  401/403 of the HTML tab, 404 of the tab list. 400/404 of a tab: the column is not found. No
  connection, 5xx and 429: `Нет связи`, the stored value stays.
- Limit 5 MiB per answer (`Content-Length` or counted). Such a tab is skipped while connecting; the
  sheet is too large only when every tab is.
- `CsvGrid`: RFC 4180, BOM, CRLF/LF, line breaks in quotes, ragged rows padded.

## Own row, header and total

- Own row: a cell equal to the ISU (`CurrentUser.isu`, spaces ignored) in any tab, else a cell equal to
  a form of the ITMO.ID name after `SheetText` normalisation (case, `ё`, spaces, the space after a
  dot): full, surname + name, `Фамилия И.О.`, `Фамилия И.`. The forms of the token's `family_name`,
  `given_name` and `middle_name` come first (a patronymic of several words included, and `Имя Фамилия`),
  then those of `name` with the surname first and last (its two words come in an unknown order).
- A person cell is an ISU or 2-8 words; titles such as `ФИО`, summary rows (`Итого по группе`,
  `Средний балл`, `PEOPLE IN CLASS`) and cells of initials only (`Ф.И.О.`) are not people.
- A tab may list its students twice (the scores, then an attendance block below). An ISU is one student, so its
  rows in one tab are one row: the topmost, under the header, is the own row, and the manual list shows it once. A
  name in several rows of a tab may be namesakes, so those rows stay a choice, told apart by their order from the
  top (`SheetRowMatch.occurrence`).
- The stored key is the ISU or the normalised name with that order (`rowOccurrence`, 0 for the topmost), never a row
  number; every reading finds the row again (`SheetRows.locate`: key column first, then any column; the topmost row
  of an ISU, the `rowOccurrence`-th of a name, none when there are fewer).
- Header (`SheetHeaders`): up to 6 rows above the first student row. A row whose only text is at or
  left of the key column is a title and skipped. Group titles span to the next title; the last
  header row does not span. Path segments join with ` · `; a column without one is
  `Столбец <буква>`.
- Total (`SheetTotals.decide`, over every tab holding the own row): the candidates are the cells under
  a keyword header, matched by word start: `итог`/`всего`, `σ`/`∑`, `сумма`/`сум`/`sum`, `total` name
  a total; `score`, `bars credits`/`барс` are weaker; `оценка`, `зачет` weakest. Candidates are ordered
  by: a column of points (not text, percentages or `#REF!`-style errors); a tab not named as a copy,
  template or archive (`Copy of`, `Копия`, `Шаблон`, `Архив`); not a column empty or zero for every
  student while another total of the tab has points (a semester not begun); the header's strength; a
  filled cell; the tab where the own row has more values; a segment that is the keyword itself
  (`ИТОГО`); the keyword's order; an earlier tab; a column further right.
- The decision carries a reason (`TotalReason`) and its confidence. Sure: the total is the sum of a run
  of at least two columns on one side of it in four of five student rows with points (at least 3),
  else just the strongest header. To check (`Проверьте итог`): the row is in several tabs whose
  totals differ, the column is empty for everyone while the row has points, only a weak header, or
  the column holds no points. Without any keyword header the viewer picks the cell.
- The choice is stored with the connection (`TotalChoice`): `AUTO`, `AUTO_CHECK` (found, but the
  subject page asks to check it), `MANUAL` or `AI`. Saving the automatic total again confirms it (`AUTO`), also in
  place of a hand-picked one.
- Issue 419 (АК): some students were also in `Copy of Общий список` of an earlier run under `Итого`,
  which beat `∑` of `Общий список`; the copy now loses to the current tab. The 13 sheets of the issue,
  anonymised, are fixtures in `shared/feature-recordbook/src/androidHostTest/resources/sheets/real`
  with the real total of each tab (`truth.tsv`); no test opens a sheet over the network.
- The total is a `SheetFormula` (`domain/sheets/SheetFormula.kt`): `Direct` (one cell) or `Computed` (a node tree
  over cells of the own row: `sum`, `multiply`, `min`, `max`, `subtract`, `divide`, `round`, numbers, with the
  rule's `blank_policy`). Every cell is stored as `gid` + header path; a reading finds the same path (nearest to the
  old index when repeated), falls back to the old index while the tab is that wide, else the column is not found.
  The own row is found again in every tab the formula reads (`SheetScoreRules.OwnCells`, `SheetRows.locate` by the
  stored key); each tab is downloaded once, one at a time.
- A direct value is shown as the sheet shows it, never recomputed. A computed one parses numbers (`7,5`, `-3`,
  spaces) and is written as the app writes numbers (`66,3`); as in Backend's analyzer (`evidence.py`) an empty input
  is skipped by a sum under `ignore_blank_inputs` (a sum of blanks only is 0, a rounded blank 0) and gives no value
  under `preserve`; text, a percentage, an error cell, a blank operand of another operation or a division by zero give
  no value (`—`), never a guessed 0. A missing tab, row or column fails the reading with its status.

## On the subject page

The connected sheet sits in the hero of `Баллы` with its menu (open, `Изменить итог`, disconnect); a tap anywhere
on the hero is `Изменить итог` too (TalkBack and VoiceOver name it so). Its total is the hero's number (`таблица, в 16:30`) by the
[recordbook's rule](recordbook.md#which-number-is-shown). The caption is the same source line as the sheet's:
`Столбец «ЛР › Итог», лист «…»`, or for a computed total `Сумма: ДЗ 1 + ДЗ 2 + … + Экзамен, лист «…»`; an AI rule
with the teacher's total adds `Итог преподавателя: 0`. The stored value shows
at once and the tab is downloaded on entry and on every pull. An `AUTO_CHECK` total read without a
failure adds `Проверьте итог`, which opens the review. Without a connection `Мои баллы из
таблицы` (`Если преподаватель ведёт таблицу`) stands right under the hero, whose number it would become, and offers
the subject's sheet links (several ask which); the BARS offer stays at the end of the page.

## The total

`Изменить итог` (the menu or a tap on the hero), `Проверьте итог` and a row without a total header open the total (`SheetScoresUiState.PickTotal`),
one screen that saves and two pages (`TotalPage`):

- On top (`hero`): `Ваш итог`, the chosen value as the sheet shows it (a sum or a rule as the app writes numbers)
  and one source line (`Столбец «ИТОГО баллов», лист «P3110»`, `Сумма: ЛР3 + ЛР4 + ЛР5`, the rule in words). Nothing
  chosen is a dash over `В таблице нет столбца «Итог»` or `В вашей строке пока нет баллов`. The source keeps two
  lines, so the card is the same height for every total and has no notes or buttons. The choice starts at the
  connected total, else the automatic one, else a rule Backend already has.
- `Откуда брать итог`: everything that can be the total, each in its own place whatever is chosen. A tap moves the
  mark (a radio button on Android, a check on iOS), changes the number on top and the button, and nothing else; it
  never asks Backend.
- First the AI's card (`aiCard`, `Формула ИИ`, `auto_awesome`), the one card with a 12 % wash of the primary colour;
  it is there for a shared sheet and for a connected AI total, and never among the rows:
  - without a rule: `ИИ разберёт листы, заголовки и формулы и найдёт, как считается итог` and the tonal
    `Посчитать с ИИ`; while Backend answers the button shows its progress over `Разбираем таблицу, обычно до минуты`;
    a failure takes the line (`ИИ не понял, как считаются баллы`) and the button asks again;
  - with a rule the card is a total to choose: the formula in words, the own value and the mark, `Итог преподавателя:
    0`, one line about an ask over the known rule (running, why it failed, `Формула не изменилась`), `Как считает`
    (`Посчитано по формуле ИИ, сверьте с таблицей`, the rule's summary and warnings) and `Пересчитать`.
- Then the ready totals as one group (`totals`): the automatic total (`Найден автоматически`), up to 4 total columns
  whose own value is a number, the connected column and every column picked from the list (`Столбец таблицы`), the
  saved sum and the sum made here (`Ваша сумма`), each with its value; the tab joins the caption when they span
  tabs. An automatic total waiting for a check says what to check on its row in the warning colour (`Проверьте: на
  другом листе у вас другой итог`, `... этот столбец пока пуст у всех`, `... в таблице нет столбца «Итог»`, `... в этом
  столбце не баллы`). A connected AI rule that a later ask replaced stays a row (`Прежняя формула ИИ`). A picked
  column or a finished sum joins the end of the group; nothing leaves it until the sheet closes.
- Then `Выбрать другой столбец` (`Выбрать столбец` while the group has no column) and `Сложить столбцы`.
- One button (`action`): `Сохранить` when the choice differs from the connected total or confirms one waiting for a
  check (choice `AUTO` for the automatic column, else `MANUAL`, `AI` for the rule); `Готово` closes without a
  write when nothing changes; none while nothing is chosen. On iOS it is the bar's confirmation button.
- `Выбрать столбец` (back arrow, Back on Android): tab chips when the row is in several tabs, every column of the own
  row (its last header segment over the group above it, the own value, a check on the chosen one); columns nobody
  has a value in fold under `Пустые у всех`. A tap chooses it and returns.
- `Сложить столбцы` (back arrow): the live sum on top with the columns in words (`Отметьте два столбца или больше`
  below two), then only the columns that can be added: the own value is a number, or empty in a column of numbers
  for others (no grades, percentages or text). `Готово` makes the sum the chosen total and returns. A hand-made sum
  opens with its columns checked; the same columns finished again are the saved total, not a second row. The sum is
  `SheetFormula.sum` with `ignore_blank_inputs`.

## AI rule

- The AI shows only with a link id and `SheetRulesRepository.available()` (the services opt-in, or the demo session).
- For the owner's own link, the sheet checks the cached review status by link id first. While the link is under
  review it explains when to try again; a rejected or hidden link explains the publication requirement. Neither
  reads nor asks for a rule: Backend might still return a rule for a previously approved URL. A private link has
  no offer. The saved total, the link id and manual column selection are independent of moderation.
- Otherwise opening the total reads the rule Backend already has: `GET /api/links/{id}/sheet-rule` once, which never starts an
  analysis. A usable rule (`READY`, or a stale one sent with `PENDING`/`RUNNING` while Backend checks it) is on the AI
  card at once, and the chosen total only while nothing else is. A missing rule or a transient error leaves the
  offer in place. Backend keeps one rule per sheet, so every student of the flow and
  every later opening reuse it.
- Only an explicit tap asks for an analysis: `Посчитать с ИИ` on the card without a rule, or `Пересчитать` on the
  card with one. It posts `POST /api/links/{id}/sheet-rule` (Backend queues an analysis only for a sheet without a verdict or
  with one checked over a day ago, else answers the stored rule), then polls `GET` every 4 s while Backend answers
  `PENDING`/`RUNNING`, a stale rule included, up to 3 minutes (a stale rule then stays); leaving the sheet stops it.
  Choosing the AI's total, reopening the sheet or saving never posts. While it runs the rest of the screen stays
  usable; an answer with the formula already known says `Формула не изменилась`, a failure keeps the rule known
  before.
- `SheetRulesRepositoryImpl` holds the client: the demo session calls nothing, has no stored rule (`state` is pending)
  and answers `DemoRecordbook.sheetRule()` to a request; otherwise every call passes `BackendGate.mayCallBackend()`. A
  route with an unknown purpose, kind, policy or node is dropped; no route left is a failure.
- READY: the route of the tab holding the own row (a workbook with a tab per group has a route per tab;
  `current_accumulated` first) is resolved against the downloaded tabs (gid, else tab name; each cell takes its header
  path there) and read over the own row. The card shows the own value, the formula in words (a sum of more than 4
  columns only as `Сумма 12 столбцов`) and `Итог преподавателя` from the `official_total` route; the rule's summary
  and the routes' warnings stay under `Как считает`. The answer to the first ask is the chosen total at once; asking
  again keeps the choice (the AI's total stays chosen, a total chosen by hand stays as it is). `Сохранить` saves it
  (choice `AI`); another total chosen over it drops nothing and saves nothing of it. The connected AI rule read again
  is that total, not another one: the card stands for the connected total, and `Готово` closes.
- A 404 explains that analysis needs a published link, without guessing its review status. A 409 on `GET` means
  Backend did not recognise the published URL as a sheet. Both replace the action with advice on manual selection.
  A 409 on `POST` can also mean analysis is disabled, so the message offers a later retry instead.
- INSUFFICIENT, FAILED, 429, no connection, a rule naming what
  the device does not see, or still pending after 3 minutes: a short Russian line on the AI card, whose button asks
  again.

## In the recordbook list

`RecordbookViewModel` only collects `SheetScoresRepository.observe()` and never downloads. Every
connection of the period goes to the list with its value and whether its last reading succeeded; a total
is the row's number with the source `таблица` by the
[recordbook's rule](recordbook.md#which-number-is-shown): over BARS and My ITMO while the subject is in
progress, behind BARS once a reading failed, never for PE or a no-show. `Откуда баллы` shows it beside My
ITMO and BARS.

## Background check of sheets

- `MarksCheck` runs `MarkTrackingRepository.checkSheets()` after My ITMO and BARS while
  `Оценки из таблиц` (`sheet_marks_enabled`, on by default, kept on sign-out) is on. It reads every
  connection of the current half-year (`StudyHalf.of(today).periodKey`), one at a time.
- A connection keeps `value` (last read, shown; the formula's value) and `baseline` (last non-empty); the official
  total of an AI rule is read along and never compared. Only a background
  read of a `tracked` connection with a new non-empty value different from the baseline is news:
  `MARK_ADDED` from an empty baseline, else `MARK_CHANGED` (`MarkSource.SHEETS`). An emptied cell is
  no news and keeps the baseline.
- Any successful read (connecting, opening the page, a pull) moves the baseline and tracks the
  connection, so a total seen in the app is not notified later. A failed read changes only the
  status; `Нет связи` is a run error (retry), other statuses are not.
- Switching `Оценки из таблиц` off keeps the totals and untracks every connection
  (`resetSource(SHEETS)` -> `untrack()`), so the first read after switching on is a baseline. A check
  started before the reset or a session clear writes nothing (`Stale`).

## Storage

- `SheetScoresFileStore`: `filesDir/sheet_scores/state.json`, format 2, `owner` is the ISU, written
  through `AtomicTextFile`; excluded from backup and device transfer. A connection holds `rowOccurrence` (absent for
  the topmost row), `formula` (`kind` `direct`
  or `computed` with `blanks`, a `node` tree of `op` `cell` (`gid`, `headerPath`, `column`), `number`, `sum`,
  `multiply`, `min`, `max`, `subtract`, `divide`, `round`), and for an AI rule `official`, `officialValue` and
  `summary`; `linkId` when known. Format 1 (2.2: `headerPath`, `columnIndex`) is read as a direct formula of
  `tabGid` and written back as format 2. 2.2 deletes a format 2 file, so a downgrade loses the connections
  ([0038](../adr/0038-ai-sheet-formula.md)). A corrupt file, another format, an invalid field or another
  account's file is deleted.
- `connectedAt` dates the connection. `editedAt` dates the last choice the user saved, including a
  change of total; it defaults to `connectedAt` in format 1 and older format 2 files. `updatedAt`
  dates the last successful reading. Reading a grade, updating a status or resetting tracking
  never counts as editing the choice.
- `SheetScoresRepositoryImpl` is one Koin single and a `SessionDataCleaner`: sign-out deletes the
  file. A late reading can update only the same in-memory score in the same account and session,
  outside demo mode. Reconnecting even with identical values in the same millisecond, changing
  the choice, publishing another reading or resetting tracking replaces that score. A discarded
  result contributes neither a mark change nor a retry error.
- Legacy files without a known owner cannot seed a sync. A background
  reading does not assign that file to the signed-in user. Start fresh
  after removing those connections or explicitly reconnecting the last one.

## Sync boundary

[Decision 0050](../adr/0050-sheet-connections.md): `BackendSheetSyncExchange` uses Core's
`SheetConnectionsApi` to send the selection and calculation, not the local file.
`SheetProjection.Verified.from` requires the current account and a fresh
workbook. An upload cannot use a stored key alone. The header fingerprint
is the lowercase SHA-256 hex of the UTF-8 bytes of `sheet-column-v1`, the
sheet id, the tab id in decimal and `SheetText.normalize(headerPath)`,
separated by single zero bytes. An ambiguous header or row cannot restore
by falling back to an old index.

The first pairing of the official agent starts a sync generation. The
account keeps its snapshot even when the agent is offline. Reading cells
requires the agent's `watch:marks` grant, not a separate sheet permission.
Without a paired agent, choices stay local. The last revocation clears the
server snapshot. The phone drops only its sync metadata. A new generation
does not reuse receipts, pending edits or attempts from the previous one.

The agent can request an [early sheet check](notifications.md#requested-checks).
The phone recomputes the total using its own current choice. The hint does not
carry the total, select a subject or change the settings.

- `SheetScoresRepositoryImpl.beginSync()` captures the owner and session.
  `applySync` accepts a complete snapshot, local subject scopes and fresh
  workbooks. A newer request, a local change or a session reset invalidates
  an outstanding reply. An absent, incomplete, older or unsupported snapshot
  makes no changes.
- Register `sheetAutoSync()` alongside the exchange. Only the app process
  calls `startSheetAutoSync()` after installing its crash handler. This
  starts one `SheetConnectionSync` collector after the first foreground.
  A cold silent push or worker launch alone does not start synchronization.
  A signed-in, non-demo session with custom services enabled reads the snapshot once.
  An explicit off answer skips further work until the list of agents changes
  or a new session starts. Failures are not cached as off. With an agent, foreground
  and network recovery refresh the snapshot. Local edits use the last full reply
  directly with its original If-Match, without another GET.
- Process wake-ups without cancelling an in-flight write. A session change
  or opt-out cancels the pass. Check the same signed-in owner against the
  current tokens and local file around each exchange. No timer, approval
  screen or separate setting.
- A restore resolves the discipline id and study half against local subject
  names, using the recordbook cache first and requesting only the corresponding
  semesters if needed. Read only the identity and formula tabs, including the
  optional official total. The next sync starts with no previously read grids.
- Before the first answer from Backend, a local save can record its key
  without a generation. These markers cannot carry a deletion, receipt
  or prior condition. An answer with no paired agent clears them.
  Verify only the next writable choice and consult the local subject
  names only for a restore. Workbook failures defer that choice, not
  other subjects. Never keep a workbook in the sync index.
- `FIRST_AGENT` stages existing choices by key only at revision zero.
  A missing workbook defers that key until a regular pass can verify it.
  Continue the batch across its own successful writes, not across another
  phone's edits. A nonzero revision blocks a new import even if every
  server entry is gone. A restore-only pass records the initial candidates
  at revision zero but sends nothing. A later writable pass can verify them.
- The optional `sync` section in the same format 2 file records the generation,
  latest revision and per-scope progress, without a second copy of any
  choice. Editing the total of the same confirmed row preserves its receipt
  for an offline disconnect. A private replacement drops the receipt.
  Disconnecting during the first upload leaves a local fingerprint of its settings.
  Only the identical choice at the very next revision confirms that removal
  can proceed. A different choice or generation cannot be deleted by that action.
  A routine reading, status change or tracking reset never stages a save.
- GET and successful writes return the entire snapshot. Before releasing
  a single PUT or DELETE with `If-Match: "<generation>:<revision>"`, commit
  the choice, marker and original revision together through `AtomicTextFile`.
  A failed commit releases no write. A fresh offline edit uses the current
  snapshot; a lost response permits a retry only with the original condition.
  If a workbook is missing, other choices can still sync. When the single
  next revision contains one expected edit, a different edit with the same
  condition could not have committed and can safely be staged again.
- After HTTP 200 replan from its snapshot. On revision conflict (409) GET
  a fresh snapshot. If only one revision elapsed and the two snapshots
  prove another subject changed, replan the rejected explicit edit once
  against the new snapshot. Never do this for startup imports, a lost
  answer, a changed generation or a change to the same subject. Otherwise
  accept the server's choice for the attempted key and leave other unsent
  edits pending. Restoration
  must verify the workbook and starts a fresh baseline without notification.
  Only a previously confirmed, unedited choice can be deleted by absence
  from an authoritative snapshot.

## iOS

`Мои баллы` is the SwiftUI `SheetScoresSheetView` (`iosApp/Sources/Features/Recordbook/SheetScoresSheet.swift`)
over the shared `SheetScoresViewModel`, resolved with `SheetScoresIosParameters` (the `SavedStateHandle` Android's
entry seeds): the same steps, the button in the bar, a chevron back on the column pages. A failed save shows a
banner over the sheet. The client runs on
`darwinHttpEngine()` with the same policy; storage is the same `filesDir/sheet_scores`. Links and
the offer come from the subject's links ([subject page](subject-page.md#ios),
[subject links](resources.md#ios)).
