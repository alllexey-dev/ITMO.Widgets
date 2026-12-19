# My contacts

Product behaviour: [Как это работает: мои контакты](../how-it-works/my-contacts.md).

`feature/mycontacts` (`:shared:feature-account`) shows and changes the user's own contacts in ISU: e-mails, phones,
sites and the social networks of the ISU profile. The row `Мои контакты` of Профиль ([Profile tab](me.md)) pushes the
screen, `AppRoutes.MyContacts`; a line or `Добавить контакт` opens the editor sheet, `AppRoutes.MyContactEditor(id)`
(no id: a new contact). Everything goes to ISU with the user's own ISU session on the phone
([ADR 0037](../adr/0037-on-device-isu-client.md)): never Backend, nothing on disk, nothing in logs.

## Data

ISU keeps the contacts on two pages of application 2437 (`IsuContactPages`, `core/network`):

- **Page 26** (`f?p=2437:26:<session>::NO:RP,26:P26_SETTINGS_TYPE:contact`) lists e-mails, phones and sites, each
  under a group (`2. E-mail`, `3. Сайт`, `4. Телефон`), each row with ISU's id in the delete mark's `cont_id`.
  `IsuContactsPage.parse` reads the rows, the page's ids (`p_instance`, `p_flow_id`, `p_flow_step_id`), the items
  the add call sends (from the page's own `saveCont()`) and the delete action's AJAX identifier (from the page's
  dynamic action on `.del_kont`). ISU also lists every set social network of page 7 there under a group without a
  title (seen for Telegram and LiveJournal); the list shows each once, as the social network. A row under an unknown
  title is `Другое`: shown, deletable, never added. ISU stores a phone with fewer separators than its mask writes
  (`+7(900)0000000` for `+7(900)000-00-00`); the list shows a phone the mask takes in the mask's form.
- **Page 7** (`f?p=2437:7:<session>`) is the profile form; eight of its text items are the social networks
  (`P7_E_TWITTER`, `P7_E_VK`, `P7_E_LINKEDIN`, `P7_E_FB`, `P7_E_SKYPE`, `P7_E_GOOGLE`, `P7_E_LJ`, `P7_TELEGRAM`).
  `IsuSocialPage.parse` reads the whole `#wwvFlowForm` (`ApexForm`) and the page's load-time effects that change
  what a browser submits.
- Both pages carry the hidden `USER_ID`, the ISU number; a page of another number than the ITMO.ID token's is
  refused (`Forbidden`) and the session dropped.

A page that does not read exactly as expected (a missing item, an unknown add parameter, a delete action that
submits something else, a social item that is not a plain text input, a line break in a value) is `Unreadable`: the
screen says so and offers ISU's own page, and no change request is sent from it.

## Requests

Every change reads its page afresh and sends the one request that page's own JavaScript sends, built from the page
just read (`ApexCalls`, `ApexForm`). `IsuSession.call` and `IsuSession.submit` are the only methods that change ISU;
they are used only here and only on the user's tap.

| Change | Request | Source |
|---|---|---|
| Add an e-mail, phone or site | `POST wwv_flow.show`, `application/x-www-form-urlencoded`, no `X-Requested-With`: `p_request=APPLICATION_PROCESS=ADD_CONT`, `p_instance`, `p_flow_id=2437`, `p_flow_step_id=26`, then `p_arg_names`/`p_arg_values` for `P26_CONT_TYPE` (`email`, `web`, `phone`) and the page's other add items as served (`P26_CONT_WEB`, `P26_CONT_EMAIL`, `P26_CONT_PHONE`, `P26_CONT_PERSONA`), the chosen kind's item holding the value, values escaped as `htmldb_Get` does | process, items and order seen in the page's `saveCont()` and ISU's `ajax.js`; the served value of the other items (`P26_CONT_PHONE` is served `7`) is inferred |
| Delete one | `POST wwv_flow.show`, `application/x-www-form-urlencoded; charset=UTF-8`, `X-Requested-With: XMLHttpRequest`: `p_request=PLUGIN=<the action's AJAX identifier>`, `p_flow_id`, `p_flow_step_id`, `p_instance`, `p_debug=`, then `p_arg_names=P26_CONT_ID`, `p_arg_values=<id>` | seen in the page's dynamic action (`.del_kont`, `NATIVE_EXECUTE_PLSQL_CODE` submitting `#P26_CONT_ID`) and APEX 4.2's `apex.server.plugin` |
| Set, change or clear a social network | `POST wwv_flow.accept`, `multipart/form-data`: the whole `#wwvFlowForm` of page 7 in document order as a browser builds it (hidden, text, textarea, checked boxes, selects, an empty file part, disabled items skipped, the load-time effects applied), `p_request=E_S_SAVE`, only the one social item changed | `apex.submit('E_S_SAVE')` of the page's save button seen; the form replay follows the HTML |

Answers: `ADD_CONT` answers `OK` (seen in `saveCont()` and on ISU); any other text is ISU's refusal and is shown as
it is (tags and extra spaces removed, at most 300 characters). The delete call answers an empty body on success
(seen on ISU) or APEX's JSON; an `error` member is the refusal. A submit is followed to the page APEX branches to. Where a refusal of a
submit appears is not known, so both pages are read again and decide: the new value there is a save; otherwise the
text of an APEX error region of the answer, if any, is the refusal, else an error. After every change both pages are
read again, and the list shows what ISU holds; a delete whose row is still there is an error.

ISU has no edit of an e-mail, phone or site. A replace adds the new value and deletes the old one only after ISU took
the new one; if the delete fails, both stay and the editor says so (`MyContactsWrite.OldKept`). A social network is
changed in place; clearing it is a delete and asks the same question.

A session ISU lost (a page instead of the answer, ITMO.ID's form) is signed in again once: a lost session answers
before ISU runs anything, so no change is sent twice. No SSO cookies (a refresh-token sign-in) is `SignInRequired`:
the screen offers `Войти через ITMO.ID`, the sign-in of the Wi-Fi sheet, and reads again after it.

## Repository

`MyContactsRepositoryImpl` holds one `IsuSession` in memory for the token's ISU number and the last read
(`contacts`, a `StateFlow` the list and the editor share). Changes run one at a time and to their end even when the
sheet closes (`NonCancellable`): a replace stopped between its two requests would leave the old value unsaid. Sign-out
(`SessionDataCleaner`) drops the session and the list. The demo session edits `DemoMyContacts` in memory and never
reaches ISU. Values are never part of a `toString()`.

`MyContactInput` checks a value as ISU's page does before anything is sent: ISU's own e-mail pattern, a phone in a
format ISU's input mask knows (`IsuPhoneMask`, sent as `+7(XXX)XXX-XX-XX`), at most 4000 characters; a site or a
social network is any text. ISU stores a site without its `https://` or `http://` and the list shows what ISU
holds, so an add or replace is confirmed by ISU's answer and the read after it, never by comparing the value sent.

## Screens

- **List.** The note above the contacts explains that people at ITMO see them through ISU, independently of
  the app's privacy settings. It scrolls with the list. Dense lines as on the
  person card, kind before value, in the order e-mail, phone, site, social networks, other; a line opens its editor.
  `Добавить контакт` in the header once the list is read. Loading, `Контактов нет` with `Добавить контакт`, the
  sign-in state, ISU's unknown page, an error with `Повторить`. `Открыть в ИСУ` under the list opens page 7 in the
  app's browser ([ITMO websites in the app](itmo-web.md)). Without page 7 the social networks are hidden and a line
  says they are changed in ISU.
- **Editor.** A new contact picks its kind first: `Почта`, `Телефон`, `Сайт`, `Telegram`, `ВКонтакте` (the social
  networks already set are not offered), the rest after `Ещё`; then one field with the kind's keyboard. A contact of
  the list has its kind as the title, its value in the field, `Удалить` and `Сохранить`. The app's check and ISU's
  refusal show under the field; the buttons show progress. A saved change closes the sheet and the list shows ISU's
  state after it; a failure before ISU answered shows a message over the sheet and keeps the form.

Android `MyContactsScreen`, `MyContactEditorSheetContent` (`feature/mycontacts/ui`); iOS `MyContactsScreen`,
`MyContactEditorSheet` (`iosApp/Sources/Features/MyContacts/`).

The marks of the `Мои контакты` row in Профиль come from My ITMO's directory (`PersonContactsRepository`), which may
show a change later than ISU; opening the screen marks them stale and the tab reads them again when it shows.

## Verification

Parser and request tests run on hand-anonymized pages (`IsuContactFixtures`, `core` test fixtures), repository tests
against a fake ISU over a `MockEngine`.

Seen on ISU (2026-12-09, test values on a real profile, written and removed by the client's own requests):

- a site, an e-mail and a phone added (`OK`) and deleted (an empty answer), each a new row under its own id, the
  list after it as before; a site is stored without its scheme, a phone as `+7(900)0000000`;
- the same e-mail added twice: ISU takes both (`OK`), so a duplicate is not refused;
- an empty social network (LiveJournal) set, changed and cleared by the `E_S_SAVE` replay: the page shows each value
  as sent, no other item of page 7 changes, page 26 gains an untitled row with the value and loses it on clear.

Not verified against ISU: ISU's refusal texts (none met), the page of a user without contacts, a session lost in the
middle of a change.
