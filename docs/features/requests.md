# Requests

`Заявки и справки` lists the student's own Заявки from my.itmo (certificates, applications) with their status and the
handling office's comment; a request opens its sheet with the fields as entered and the application PDF. A status
change goes to the bell and, from the background check, to a notification. The catalog (`Новая заявка`) offers
native forms except for enrollment changes, v2 forms and unsupported fields. A request in work can be
cancelled from its sheet.
The code is the `:shared:feature-requests` module; the spec is issue #592 (the list #708, the sheet #709, the bell
#710, the form #712, the cancel and the website templates #713). Vocabulary:
[GLOSSARY.md](../../GLOSSARY.md#requests).

## Open requests

my.itmo can list a rejected request as `Обработана` with a different number from the usual `PROCESSED` (1).
The sheet can say `Отклонена` for the same request.

`RequestStatus.isOpen` treats code 1 or an exact `status_name` of `Обработана` or `Отклонена` as final, ignoring
case and surrounding whitespace. Otherwise the request stays open, including `Принята в обработку` and unknown
codes with no label. The count needs only the list, including a stored answer, and never parses office comments.

The list always shows my.itmo's own `status_name`; the app maps no number to a word. An empty label
shows `Статус не указан`.

The list and sheet share `RequestStatusTone`. Open requests use the primary colour. Final requests use the success
colour unless the label is `Отклонена` or the label is `Обработана` and the decoded office comment starts with
`Заявка отклонена` as whole words, including before a comma or dash. These rejections use the error colour
(red). The list makes no extra requests for details.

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
  (dates in Moscow, the year only outside the current one); my.itmo's status in a pill and the office's comment
  with character references decoded (`htmlText`). Android previews up to two
  lines and keeps the full comment in the sheet and accessibility text. iOS shows it in full.
- A row is one element for TalkBack and VoiceOver; a tap opens the request's sheet. The row draws no chevron.
- States: loading (no stored answer yet); `Заявок нет` for none; `Не удалось загрузить` with the error and `Повторить`
  when nothing is stored and the request failed. Pull to refresh on both platforms.

## Sheet

`AppRoutes.RequestDetails(requestId)`, a sheet at the tall height (`SheetPolicy.TALL`, so it does not jump when the
fields arrive) over `RequestSheetViewModel` (Android `ui/RequestSheet.kt` and `RequestSheetRoute.kt`,
iOS `iosApp/Sources/Features/Requests/RequestSheet.swift`). `RequestSheetPresenter` builds every text. Top to bottom:

1. **Header**: the request's name as a heading, the list's dates line and my.itmo's status in a pill,
   read as one heading. The stored list supplies it at once. The sheet's answer then supplies the status.
   Its `rejected` or `processed` tag wins over any label or comment. The pill uses a matching label from the
   sheet or list, otherwise a localized outcome, so a refusal is visible and spoken even without a comment.
   For a direct link without a list entry, the name and status come from the sheet alone, with no dates line.
   A missing tag leaves a known label's colour intact but does not change the cancel rule.
   A request the student withdrew here gets a neutral pill. On Android the name and the dates are the sheet's own
   title (`Заявка` until the name is known); on iOS the bar says `Заявка` and the header stands under it.
   Under it, `Отменить заявку` ([Cancel](#cancel)) while my.itmo's answer says the request is open.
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
| `file` with `data` | a file row with my.itmo's file name (`Приложенный файл`): a tap downloads and opens it, as a print file |
| `file` without `data` | the file name my.itmo gives, else `Файл - в My ITMO`, in the secondary colour; nothing to download |
| `multiple_field` with its blocks | each block numbered (`Дисциплина 1`), its sub-fields as label and value; an empty sub-value is left out |
| empty value of any kind | `Не заполнено` in the secondary colour |

The format of a field with several options was not seen live; the sheet shows whatever text my.itmo sends. A file
field seen live had no `data`. The download of an entered file (`requests.downloadMyRequestFile(data)`) and the blocks
of an entered `multiple_field` (`multiple_data`) are known only from the site's code and were never read live.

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

## Cancel

`Отменить заявку`, an outlined button under the sheet's header (`RequestSheetViewModel.askCancel`,
`RequestSheetPresenter.cancel`), withdraws an own request through MyItmoApi's `requests.cancelMyRequest(id)`
(`DELETE /api/requests/my/{id}`). A cancel cannot be undone: a withdrawn request is not restored, the student files a
new one.

**When it shows.** Only from my.itmo's answer for the sheet (`getMyRequest`), while its tag is neither `processed`
nor `rejected` (`RequestDetails.isOpen`): the rule MyItmoApi documents for `cancelMyRequest` ("the server allows it
while the tag is neither `processed` nor `rejected`"). The list's numeric status is not used: my.itmo publishes no
dictionary of it ([Open requests](#open-requests)). Before the answer, and when it failed, there is no button. The
server still decides: a request the office has taken up may be refused, and the refusal is shown.

**The question.** `Отменить заявку?` with `Заявка «<name>» будет отозвана. Вернуть её нельзя: понадобится подать
новую` (the list's name, else my.itmo's), `Назад` and `Отменить заявку`: Android `ConfirmDialog`, iOS `.alert` with a
destructive button.

**One write.** `RequestsRepository.cancel` mirrors the form's submit: it reads the own requests first (nothing is sent
when that fails, or when the request is not in the list), sends the cancel once and never again by itself, and runs to
its end when the sheet closes (`NonCancellable`). While it runs the button shows a spinner and taps do nothing. Then:

- **Withdrawn** (my.itmo answered): `Заявка отменена` in a pill instead of the button, and the list is read again,
  so the screen behind and Профиль update. The sheet's in-memory answer is dropped, so the next opening asks my.itmo.
- **Refused** (an ITMO error with a message): the message as my.itmo wrote it in red under the button, which stays.
- **Failed before anything changed** (offline before the send, the session, a 4xx without a text, the demo): the
  error under the button.
- **The answer was lost** (no connection mid-request, a timeout, a 5xx without a message, an undecodable answer): the
  app reads the own requests again and compares the request's status label with the one read just before the send
  (`RequestsRepository.checkCancelled`):
  - the request is gone from the list: `Заявка отменена` with `My ITMO не ответил вовремя, но заявки больше нет в
    списке`; the header, which only has my.itmo's answer from before, says `Заявка отменена` in place of the old status;
  - the same label: it was not withdrawn, the button stays with `My ITMO не ответил, а заявка осталась в списке с
    прежним статусом: она не отменена. Можно попробовать ещё раз`;
  - another label: my.itmo publishes no label of a withdrawn request, so the app cannot tell: `My ITMO не ответил, а
    статус заявки теперь «<label>». Отменена ли она, неизвестно` with `Проверить ещё раз`;
  - the list does not load: `Неизвестно, отменена ли заявка` with `Проверить ещё раз`, which reads the list again and
    sends nothing.

What my.itmo does with a withdrawn request in `GET /api/requests/my` (drops it, or keeps it under another label) was
not seen live; both are handled as above.

**Bell.** The student's own cancellation is not a status change for the bell or a notification: from the moment the
cancel may go out, the repository passes the request's id to `RequestsBellEvents.record` as `quiet`, and the list is
read again at once, so the stored answer already has the new label. An id leaves the set after a refusal, an error or
a lost answer with the label unchanged; the set lives in memory and is cleared on sign-out. If the read right after
the cancel fails and the app is killed before another one, a later refresh in a new process records the change.

**Demo.** `DemoMode` is checked before the client: the demo's request in work shows the button, and the cancel fails
with `AppError.DemoUnavailable` before any request leaves the device.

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
## New request

`AppRoutes.RequestCatalog`, a screen titled `Новая заявка` pushed from the list's `+` in the header and from the
button of its empty state, over `RequestCatalogViewModel` (Android `ui/RequestCatalogScreen.kt`, iOS
`RequestCatalogScreen.swift`). It lists every template of my.itmo's live catalog (`requests.getRequestCatalog()`), in
my.itmo's names, categories and order. The live catalog is long (86 templates in 16 categories on 2026-12-17), so the
screen folds it and searches it; `RequestCatalogPresenter` builds the state, the view model keeps the query and the
unfolded categories while the screen lives (a rotation, a fold, a form opened and closed), never across launches.

- **Search.** `Поиск заявки` stays on top while the list scrolls, shown only over a list (not over loading, an error
  or an empty catalog). A query matches a template when each of its words starts a word of the template's name or
  of its category, in any order, letter case and `ё` aside (`спр мест` finds `Справка с места учебы`, `здоров` every
  template of `Здоровье`); a word is a run of letters and digits (`RequestCatalogMatcher`). The results are one flat
  list in the groups' order, each row with its category under the name; none is `Ничего не найдено` with a hint. A
  query without a word shows the groups.
- **Groups.** Without a query each category is a group headed by its name, its number of templates and an arrow; a
  tap on the header unfolds or folds it in place (the group grows on the motion scheme's spatial spring on Android,
  a spring on iOS; at once under reduced motion). TalkBack and VoiceOver read the header as a heading button with
  `Заказ документов, 17 заявок` and `развёрнуто` or `свёрнуто`.
- **The first view.** Every category is folded, so the first screen lists them all instead of one long group;
  `Заказ документов`, where the certificates are, comes first and the others follow in my.itmo's order. The category
  is the one holding most of the certificates' template ids (`RequestCatalogPresenter.CERTIFICATES`, the native ones
  as read on 2026-12-15), else the one named `Заказ документов`; without either the order is my.itmo's. My ITMO's
  catalog has a category id too, but its value for this category was never read. A catalog of at most 12 templates
  (the demo's) opens with every category unfolded.
- A template's name takes at most three lines and then ends in an ellipsis.

- an ordinary **template** has a chevron and opens the form (`AppRoutes.RequestForm(id)`); a template whose
  fields the app cannot fill says so there ([Form](#form)), so a deep link by id follows the same rule;
- an **enrollment change** (academic leave, expulsion, transfer or reinstatement) has the website icon in both
  the catalog and search. It opens `/requests/new/<id>` on My ITMO. The category matters: a transfer questionnaire
  need not mention a transfer in its name;
- a **v2 form** (`RequestCatalogRow.website`) is filed on my.itmo.ru. My ITMO keeps these in a separate catalog
  (`requests.getRequestFormsV2()`), which the app reads after the v1 one and merges as the site does: a v2 category
  joins the v1 category of the same name (letter case and spaces aside) after its templates, one the v1 catalog
  lacks becomes a group at the end in My ITMO's `sortOrder` (those without one last) (`mergeV2` in
  `RequestFormMapping.kt`). A v2 row has the open-in-new icon in place of the chevron, as other rows that leave for
  the browser (the dormitory's map), with `Откроется сайт My ITMO` for TalkBack and VoiceOver, and opens
  `AppRoutes.ItmoWeb.myItmo("/requests/new/<alias>")` (`RequestFormPresenter.websiteV2`; the form's id when it has no
  alias). The search finds v2 rows as it finds the others. A failed v2 read leaves the v1 catalog as it is; a failed
  v1 read fails the screen.
- In the demo the catalog is `DemoRequestForms`' and there are no v2 rows (`RequestFormRepositoryImpl.catalog`):
  `ShellGate` refuses my.itmo.ru pages there. The search works there too.

When the catalog lists nothing the screen says `Заявок пока нет`.

Read live on 2026-12-17 (reads only, nothing was filed): the 84 v1 templates use only the kinds `text`, `number`,
`date`, `date_time`, `dictionary`, `file` and `multiple_field`, all of which the form fills.

## Form

`AppRoutes.RequestForm(templateId)`, a screen pushed over the catalog, over `RequestFormViewModel` (Android
`ui/RequestFormScreen.kt`, iOS `RequestFormScreen.swift`; `RequestFormPresenter` builds every text). It checks
the template against the v1 catalog, reading it on a cold direct open. A website-only entry never loads its
fields. For other entries `requests.getRequestTemplate` supplies the live form. The detailed name can also
identify an enrollment change, in which case the app shows only the website action and loads no dictionaries.

**Before the form.**

- `user_can_apply_now = false`: `Сейчас эту заявку не подать` with the template's name and my.itmo's own reason, no
  form.
- A visible or required field of a kind the app does not know (none of the kinds below, or a `multiple_field` with
  such a sub-field or without sub-fields), now or after a visibility update: `Эта заявка подаётся в My ITMO` with `Открыть My ITMO`, which opens the template's own form on
  my.itmo.ru in the app's browser (`AppRoutes.ItmoWeb.myItmo("/requests/new/<id>")`, the address the site's catalog
  links to). The demo refuses the browser, as everywhere.

**1. Fields.** The name, my.itmo's description as plain text and `Обрабатывает: ...`, then the visible fields in
my.itmo's order, a required one marked `*`, my.itmo's hint under it.

| my.itmo kind | Control |
| --- | --- |
| `text` | a text field; one line on Android, up to six on iOS |
| `number` | a numeric text field; `1,5` and `1.5` are both accepted, anything else is `Введите число` |
| `date` | a date picker; an empty one starts at today (`AcademicTimeProvider`) |
| `date_time` | a date, then a time |
| `dictionary`, one choice | a list of my.itmo's options for the field (`requests.getRequestDictionary`) |
| `dictionary`, `multiple` | a list with checkboxes and `Готово` (Android `MultiChoiceDialog`) |
| `dictionary` with `dep` | its options are asked with the value of the field it depends on; a change of that field empties it and asks again |
| `dictionary`, searched | a picker with a search field: My ITMO is asked with `q` 400 ms after the last keystroke, the results replace the list (Android `SearchChoiceDialog`, iOS a sheet with `.searchable`) |
| `file` | `Прикрепить файл` with a menu of `Документ` (the system document picker) and `Фото из галереи` (the photo picker); see [Files](#files) |
| `multiple_field` | numbered blocks of its sub-fields; see [Blocks](#blocks) |

Prefilled values (`init`: the e-mail, the name, a language) come filled in; a disabled field is shown and not
editable. A required dictionary with exactly one option is chosen for the student. Options load when the field
shows: a loading line, `Не удалось загрузить варианты. Нажмите, чтобы повторить` (a tap asks again) or
`Нет вариантов`.

A dictionary is searched when its first answer is a full page (20 options, as people dictionaries answer) or empty
while it depends on no field (an events dictionary answers only to a search). The search starts with the first
answer; `Начните вводить, чтобы найти` when that is empty, `Ничего не найдено` for a query without results, and a
failed search asks again on a tap. A multiple choice keeps its checked options across queries and is sent as the ids
comma-joined (MyItmoApi's `RequestFormValue.options`). The template's own files (`template_files`: a sample, an
instruction) are listed above the fields under `Файлы к заявке`; a tap downloads one
(`requests.downloadRequestTemplateFile`) and opens it as a print file is opened.

### Files

A file field takes one file. Picking one replaces the one there and uploads it at once
(`requests.uploadRequestFile`, multipart with one `file` part, not bound to a template): the name with
`Загружаем...` while it runs, then the name and the size (`340 КБ`, `1,2 МБ`) with `Заменить` and a remove icon. A
failed upload shows the reason with `Повторить` (it reads the file again) and `Заменить`. The app's own limit is
`RequestFileLimits.MAX_BYTES`, 25 MB (My ITMO's is unknown; templates state theirs only in their hint, shown under
the field): a larger file is never sent and says `Файл больше 25 МБ: выберите другой`. Any type is accepted. The
stored name My ITMO answers becomes the field's value, goes to `form_update` and to the send; `Далее` waits for a
running upload, and a required field without a file is `Заполните поле`. The bytes are read only for the upload
(Android through the `ContentResolver`, `ui/ContentPickedFile.kt`; iOS in Kotlin, `RequestPickedFiles` in `iosMain`)
and never written to storage; names and sizes are never logged. An upload can be repeated freely: it files nothing.

### Blocks

A `multiple_field` starts with one empty block of its sub-fields (`text`, `number`, `date`, `dictionary`, `file`),
numbered `<field> 1`, and `Добавить «<field>»` adds one up to `multiple_field_max_block`. MyItmoApi reads an absent
key and `null` alike, so the app treats both as no limit (the site's code allows one block when the key is absent).
A block is removed with its icon while more than one is left. A sub-field dictionary is asked with the block field's
id, and with the value of the top-level field it depends on. The value is sent as MyItmoApi's
`RequestFormValue.blocks`: a JSON array of blocks, each the sub-values in order (text as typed, numbers with a point,
dates `dd.MM.yyyy`, an option's id, a file's stored name, `""` when empty). My ITMO's errors of a block
(`obj_list`: a block number and a sub-field number) go under that sub-field, or under the block's title without a
sub-field; numbers that resolve to nothing join the field's own error.

**Known only from the site's code, never sent live:** the upload, the encoding of blocks and their errors, and the two
downloads (a template's file, an entered file). No request was filed to verify them.

**Visibility** follows my.itmo's `form_update`: after every change (a typed text after a 600 ms pause) the app sends
the changed field with every field of the template in `current_values` and shows and hides what the answer names.
Updates run one at a time. A failed update keeps the fields as they are and shows a red banner with `Повторить`;
`Далее` waits for running updates and does nothing while one has failed. A hidden field keeps its value for the next
update but is never sent.

**2. Confirmation.** `Далее` checks that every visible required field is filled (`Заполните поле`) and the numbers,
then shows `Проверьте заявку`: the name and every visible field with its value (`Не заполнено` when empty), with
`Изменить` and `Отправить`. Back on this step returns to the fields.

**3. Result.** `Отправить` checks the v1 catalog again before writing. If a form moved to a website-only
category while the confirmation was open, the app offers its website instead. If the check fails, nothing
is submitted. Otherwise it sends once (`requests.submitRequest`, only the visible fields, an empty one as `""`); a
second tap while it runs does nothing, and so does Back. Then:

- **Filed** (my.itmo answered with the id): `Заявка отправлена`, the list is read again; `К заявкам` closes the form
  and the catalog.
- **My ITMO named fields** (`error_list`): back to the fields, each error under its field, an error without a field
  in the banner (`My ITMO не принял заявку: проверьте поля` when it gave no
text).
- **Refused** (an ITMO error with a message): the message as my.itmo wrote it on the confirmation, which stays.
- **Failed before sending** (offline, the session): the error on the confirmation; nothing went out.
- **The answer was lost** (no connection mid-request, a timeout, a 5xx without a message, an answer that does not
  decode): the app does not know whether the office got it. It reads the own requests again and compares them with
  the list read just before the send (`RequestFormRepositoryImpl.check`): a new request of this template (its
  `template_id`, or its name when my.itmo gives none) means `Заявка отправлена` with `My ITMO не ответил вовремя, но
  заявка появилась в списке`; none means `Заявки нет в списке` with `Проверить ещё раз` and `Вернуться к заявке` (to the
  confirmation, where the student sends again by hand); a list that does not load either means `Неизвестно, ушла ли
  заявка` with the reason, `Проверить ещё раз` and `К заявкам`. The app never retries a send by itself and never
  offers a send without the student seeing the list first.

The list read before the send is the baseline: when it fails, nothing is sent and the error shows on the
confirmation.

### Form data

`RequestFormRepositoryImpl` (`requestsModule`) is the only place that files a request: it maps the catalog and the template
(`RequestFormMapping.kt`), keeps the loaded templates in memory, encodes the values with MyItmoApi's
`RequestFormValue` builders (`dd.MM.yyyy`, `dd.MM.yyyy HH:mm`, the options as `{id, text}`) and classifies the
answer (`classifyWriteFailure`, shared with the cancel). The values are personal: memory only, never logged, never sent to Backend; the form's models hide them in
`toString`. In the demo the catalog and the forms come from `DemoRequestForms` (eight templates, one closed; one with
a multiple choice, blocks, a required file and a sample attachment, one with a file and a date, one with a searched
people dictionary and a multiple choice; synthetic data), an upload stays on the device (`DemoMode` is checked
before the client) and `Отправить` fails with `AppError.DemoUnavailable` before any client.

## Data

`RequestsRepositoryImpl` (one instance, `requestsModule`) calls MyItmoApi's `requests.getMyRequests()`
(`GET /api/requests/my`) on every refresh and keeps `id`, `name`, `notice`, `status`, `statusName`, `templateId`,
`createdAt` and `updatedAt`. It is also the only place that cancels ([Cancel](#cancel)).

- **Stored answer.** The last successful answer is kept in requests/requests.json in the no-backup directory
  (`RequestsFileStore`) with its wall-clock time and the account's ISU. The screen and the Профиль row read it
  first, so they open offline. A file of another account or a corrupt one is removed. Sign-out removes it
  (`SessionDataCleaner` `requests`); an answer that lands after sign-out is dropped.
- **Offline and errors.** A failed refresh keeps the stored answer and the screen shows it under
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
`AppRouter` (a SwiftUI sheet). The bar's `+` opens `RequestCatalogScreen`; the form `RequestFormScreen` is a native
`Form` whose pickers open in a sheet (my.itmo's options, a graphical date picker, `Очистить` for a field that is not
required, a searched dictionary with `.searchable`); a file comes from `fileImporter` or `PhotosPicker` and goes to
`RequestPickedFiles` unread; a block is a `Section` of its own; an attachment opens in Quick Look; `К заявкам`
closes the catalog with `AppRouter.close`. Snapshot tests:
`iosApp/Tests/SnapshotTests/Features/RequestsSnapshotTests.swift` over `RequestsSamples` and `RequestSheetSamples`,
the list and the sheet also at AX1, the sheet with a refused cancel, a withdrawn request and a lost answer; `RequestFormSnapshotTests.swift` over `RequestFormSamples`, every step and
result, the catalog and the form also at AX1, file fields in each state, two blocks with errors, the search and
multiple-choice pickers and the website action for an enrollment change; the catalog also long (`RequestCatalogFixture`, made up: 16 categories,
86 templates) as it opens (folded), its first screen at AX1, with a middle category unfolded, searched and with nothing found.

## Tests

- `RequestStatusToneTest` (`commonTest`): refusal boundaries, ambiguous comments, missing tags and conflicts
  between a final tag and the labels from the list and sheet.
- `RequestCountTest` (`commonTest`): rejected requests mixed with pending ones, final labels and unknown statuses.
- `RequestsViewModelTest`, `RequestsProfileEntryTest`, `RequestsDemoGateTest` (`androidHostTest`): the real MyItmoApi
  client over a Ktor `MockEngine` for my.itmo.ru with synthetic fixtures in
  `src/androidHostTest/resources/myitmo/requests/`, a fixed clock and a fake file system. They cover the order, the
  dates, the open rule with an unknown number and an empty label, none, offline from the stored answer with its age,
  an ITMO error and an undecodable answer, a write failure, sign-out (also while a request is on its way) and another
  account's file; the row with and without a count, before any answer, and its 3-hour refresh. The list and
  profile both count two open requests beside two refusals, including from disk offline.
- `RequestsBellEventsTest` and `RequestsCheckTest` (`androidHostTest`): the diff (baseline, a new label, a new number
  under the same label, a new, gone or otherwise changed request, a lost label), the bell row and its route, and the
  check with the requests' part: one notification per change on the channel `requests`, its own switch (and the
  dormitory's switch not silencing it), the cadence over open requests, the demo and a signed-out device.
- `RequestSheetViewModelTest`: every field type and an empty request, an entered file opened by its `data` and blocks, the header from my.itmo for a request the list
  lacks, offline and `Повторить`, the memory-only answer, the application and a ready file downloaded and opened, a
  failed download and its retry, no viewer, bytes that are no PDF, sign-out and another account removing the files.
  `RequestsDemoGateTest` also opens every demo file.
- `RequestFormViewModelTest`: the real client over the `MockEngine` with synthetic catalog, template, dictionary,
  `form_update` and `send` fixtures in `myitmo/requests/form/`: the catalog's order, website-only enrollment changes,
  direct and restored routes, reclassification before submission, the
  v2 forms merged and searched, a failed v2 read leaving v1, prefilled values,
  the `form_update` body with every field, the typing pause, a dependent dictionary, a field of an unknown kind that
  shows or is required, a closed template, the checks, one send of the visible
  fields, a lost answer with the request in the list, not in it (500, 502) and a list that fails then a recheck,
  named errors, a refusal as written, offline sending nothing, Back, and `toString` without values.
  `RequestFormFilesBlocksTest` (template 9003 of `form/template-blocks.json`): the upload on pick, its failure and
  retry, the limit with a known and an unknown size, an unreadable file, a removed file whose answer comes late,
  `Далее` waiting for an upload, blocks added to the most and removed, the send's encoding of blocks, files and
  several options, block errors on their sub-field and the rest on the field, the search's pause and retry, and the
  template's attachment. `RequestFormMappingTest`: which kinds are native, an unknown one visible, required or hidden,
  blocks with an unknown sub-field, the encodings and the v2 merge.
  `RequestsDemoGateTest` also opens the demo catalog and forms, uploads, adds a block and searches in the demo, and
  checks that the demo submit sends nothing.
  `RequestFormScreenTest`: texts, touch targets, a picker, `Далее` and `Отправить`, a file field's menu, remove,
  retry and replace, blocks added and removed, the search picker and an attachment; the catalog's headers (heading,
  count and state for TalkBack, the toggle), the search field and its results, no field without a list.
- `RequestCatalogTest`: the matcher (word starts in any order, `ё`, punctuation, the category, a query without
  words), the results' order, the documents category found by its templates, by its name or absent, a long catalog
  folded and a small one unfolded, and the view model (folded at first, toggles, a query and its clearing keeping
  the folding, a failed catalog and its retry).
- `RequestCancelTest`: the real client over the `MockEngine` with the fixtures in `myitmo/requests/cancel/`: the
  button only from my.itmo's open answer, the question naming the request and `Назад` sending nothing, one `DELETE`
  with the list read before and after, no bell event for the own cancellation, a refusal as written, a list that
  fails before sending nothing, a lost answer with the request gone, unchanged (502), under another label, and with
  the list failing then `Проверить ещё раз`, and a status change after a refused cancel still recorded.
  `RequestsDemoGateTest` checks that the demo cancel and catalog send nothing and list no website row.
- `RequestsScreenTest` (texts, touch targets, a row opening its sheet), `RequestSheetTest` (texts, touch targets,
  a refusal without a comment read once in the heading,
  a file tap, `Повторить`, the cancel with its question, a refusal and `Проверить ещё раз`), `RequestsScreenshotTest` (baselines in `shared/feature-requests/screenshots/`),
  `RequestsModuleTest`; app `AttachmentFoldersTest` (every folder is a FileProvider path).
