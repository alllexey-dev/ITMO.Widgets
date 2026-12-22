# Finances

`Оплата обучения` shows a student on paid study each Договор об обучении with its balance and schedule of Платежи;
`Стипендия` ([below](#scholarship)) shows the assigned scholarships and the Выплаты. Both are read-only: paying
happens in my.itmo in the system browser. The code is the `:shared:feature-finances` module; the spec is issue #566
(the tuition screen #570, the scholarship #591). Vocabulary: [GLOSSARY.md](../../GLOSSARY.md).

## Профиль row

`TuitionProfileEntrySource` contributes the `Оплата обучения` row to Профиль through
`core/profile/ProfileEntrySource` ([Profile](me.md)): title `Оплата обучения`, no status at the row's end,
`AppRoutes.Tuition` on tap. The row is shown while the stored answer has at least one Договор об обучении, and hidden
on a budget place (my.itmo says tuition is not available, or lists no agreement) or before any answer. A Профиль that
finds no stored answer, or one older than 3 hours, asks my.itmo again once, so new agreements show up on their own; a
failure keeps the stored answer.

## Нужно сделать

`TuitionTodoSource` contributes to `Нужно сделать` on Сегодня ([Home](home.md)) through `core/today/TodayTodoSource`
(qualifier `tuition`). It reads only the stored answer, so the items show offline and Сегодня sends no tuition
request; the answer is refreshed by the screen, the Профиль row and the [background check](#background-check). The
items are core's `PaymentTodos`, the same as
the [dormitory's](dormitory.md#нужно-сделать) for the Договор найма:

| Item | While | Text |
|---|---|---|
| `Погасить долг, 60 000,50 ₽` | a Договор об обучении with a Долг, of any academic year, until it is paid off | `Договор об обучении № …` |
| `Оплатить до 13 ноября, 100 000 ₽` | an unpaid Платёж from 7 days before its due date to that day; the amount is what is left | `Договор об обучении · через 5 дней` or `· сегодня` |

An overdue Платёж is covered by its Договор's Долг item and never shown on its own. Each item's action is `Открыть`:
`EntryRoute(AppTab.HOME, overlay = AppRoutes.Tuition)`, `Оплата обучения` over Сегодня on both platforms. Ids are
`tuition-debt-<contract>` and `tuition-payment-<contract>-<due date>`. A budget place, the demo and a signed-out
device show none. Amounts are in the item text only: nothing is logged.

## Screen

`AppRoutes.Tuition`, a screen pushed from Профиль, over `TuitionViewModel` (Android `ui/TuitionScreen.kt` in
`androidMain`, iOS `iosApp/Sources/Features/Finances/TuitionScreen.swift`). `TuitionPresenter` builds the state;
the agreements are core's `ContractList` (`core/text/ContractCards.kt`), drawn by the kit's `ContractSections`
(`kit/Contracts.kt`) on Android and `ItmoContractList` (`iosApp/Sources/DesignSystem/ItmoContracts.swift`) on iOS,
the same sections the [dormitory](dormitory.md#договор-найма) draws for the Договор найма.

- Each Договор об обучении: its number and dates, one balance line (`Долг`, `Переплата` or `Баланс 0 ₽`),
  `Оплатить` while something is left to pay, then its Платежи with ITMO's period label, the due date, what is paid
  in part and the state pill (`Оплачен`, `Сегодня`, `Через N дней`, `Просрочен`); the rules are core's
  `Payment.stateOn` and `Contract.debtOn`, shared with the dormitory.
- Earlier academic years fold into `Прошлые годы` (`TuitionViewModel.togglePastYears`), read out as `развёрнуто` or
  `свёрнуто`; a Долг from an earlier year stays in front (`ContractsByYear`). An agreement's academic year is the one its start date falls in.
- `Оплатить` opens `https://my.itmo.ru/finances/education` (`TuitionWeb.PAY_URL`, the tuition page of the site's
  router, where my.itmo lists the agreements and starts a payment) in the system browser through
  `PlatformActions.openLink`: the in-app view does not follow the redirect to the bank, and its policy
  (`ItmoWebPolicy`) stays as it is. A snackbar says so when no browser can open it.
- States: loading (no stored answer yet); `Договоров об обучении нет` for a budget place; `Не удалось загрузить` with
  the error and `Повторить` when nothing is stored and the request failed. Pull to refresh on both platforms.

## Data

`TuitionRepositoryImpl` (one instance, `financesModule`) reads my.itmo through MyItmoApi's finances area:

| Call | When | Read |
|---|---|---|
| `getTuitionAvailability()` (`GET /api/finances/edupayments/availability`) | every refresh | whether tuition applies; `false` on a budget place, and nothing more is asked |
| `getTuitionPayments()` (`GET /api/finances/edupayments/payments`) | when available | `contractId`, `number`, `dateStart`, `dateEnd`, `active`, `balance`, `payments {sum, paid, payUntil, period}`; a null result is no agreement |

`getTuitionContracts()` is not read: the payments call carries every field the screen shows. The shapes of both
answers come from the my.itmo site bundle and are not yet verified on a live paid-study account; an answer MyItmoApi
cannot decode is its redacted `MyItmoException.Decode`, a retriable error that keeps the stored answer and touches no
other Профиль row. ITMO's rubles become kopecks and its dates Moscow calendar dates when stored.

- **Stored answer.** The last successful answer is kept in finances/tuition.json in the no-backup directory
  (`TuitionFileStore`) with its wall-clock time and the account's ISU. The screen and the Профиль row read it first,
  so they open offline. A file of another account or a corrupt one is removed. Sign-out removes it
  (`SessionDataCleaner` `tuition`); an answer that lands after sign-out is dropped.
- **Offline and errors.** A failed refresh keeps the stored answer and the screen shows it under
  `Обновлено N мин / ч назад` or `Обновлено N дней назад` (core's `updatedAgo`); a later successful refresh drops the
  line. Errors map in core's `toMyItmoAppError` (network first, then `MyItmoException`); a file that cannot be
  written is `AppError.Unknown` and changes nothing. A null list of agreements counts as none (MyItmoApi
  returns it as an empty list).
- **Privacy.** Nothing goes to Backend or a widget, nothing is logged; exception messages carry no student data.
  Agreement numbers and amounts are personal financial data: they stay in the no-backup file and on the screen.
- **Demo.** The demo session is on a budget place (`DemoTuition`): no Договор об обучении, no row, no request
  (`FinancesDemoGateTest`).

## Background check

`TuitionCheckPart` is this module's part of the one check `Общежитие и оплата` (rules in
[dormitory](dormitory.md#background-check)): the Договоры об обучении keep the 3-hour cadence while something is left
to pay, and a budget place is asked once a day. Each unpaid Платёж is reminded three days before and on its due day
(`Договор об обучении · Ноябрь 2026 · 100 000 ₽`), nothing for a Долг, nothing 00:00-06:00; a tap opens `Оплата
обучения` over Сегодня. Every successful refresh records `Платёж зачислен` in the bell when an unpaid Платёж became
paid (`TuitionBellEvents`, tuition_bell.json in the no-backup directory, qualifier `tuition`), with the switch off too; the first
answer is a baseline.

The scholarship's part of the same check is [below](#scholarship-bell-and-notification).

## Scholarship

### Профиль row

`ScholarshipProfileEntrySource` contributes `Стипендия` (icon `account_balance`) to Профиль through
`core/profile/ProfileEntrySource` (qualifier `scholarship`, so it stands between `Заявки и справки` and `Оплата
обучения`): like `Оплата обучения`, a title with nothing at the row's end, so no amount or date shows on Профиль
(amounts show only on the screen); `AppRoutes.Scholarship` on tap. The row is shown while the stored answer has a Выплата or an assigned scholarship, and
hidden for a student with neither and before any answer. A Профиль that finds no stored answer, or one older than 3
hours, asks my.itmo again once; a failure keeps the stored answer. There is no `Нужно сделать` item: nothing is
owed.

### Screen

`AppRoutes.Scholarship`, a screen pushed from Профиль and opened over Сегодня by the bell and the notification, over
`ScholarshipViewModel` (Android `ui/ScholarshipScreen.kt` in `androidMain`, iOS
`iosApp/Sources/Features/Finances/ScholarshipScreen.swift`). `ScholarshipPresenter` builds every text.

- `Назначенные стипендии`: each assigned scholarship with its amount (`Сумма не указана` without one) and its periods,
  one line each: `1 сентября 2026 – 31 января 2027`, `с 1 февраля 2027` for an open end, `по 31 января 2027` without a
  start. No section when my.itmo names none; under a scholarship without any Выплата yet, `Выплат пока не было`.
- The Выплаты by month, newest first: a header `Ноябрь 2026` with the month's total, then each Выплата with its date
  and amount. On Android each year is one list; only a month with several payments has a heading
  with its sum, in the past years too. A tap unfolds its Начисления (my.itmo's name and amount of each accrual kind) under it, and folds them
  again (`ScholarshipViewModel.togglePayout`); the row is read out as `развёрнуто` or `свёрнуто`.
- The shown academic year is the current one, or the latest with a Выплата while the current has none yet; earlier
  years fold into `Прошлые годы` (`togglePastYears`), each under `2025/2026 учебный год`, read out as the tuition's are.
- States: loading (no stored answer yet); `Стипендии нет` with no Выплата and no assigned scholarship; `Не удалось
  загрузить` with the error and `Повторить` when nothing is stored and the request failed; the stored answer
  under `Обновлено N ч назад` after a failed refresh. Pull to refresh on both platforms.

### Data

`ScholarshipRepositoryImpl` (one instance, `financesModule`) reads my.itmo through MyItmoApi's finances area (2.8.0):

| Call | When | Read |
|---|---|---|
| `getScholarshipPayouts()` (`GET /api/finances/scholarship/income`) | every refresh | the whole history: `payment_date`, `payment.income` (what reached the bank account) and `payment.income_details` (the Начисления), each item's `item_name` and `sum` |
| `getScholarshipAssignments()` (`GET /api/finances/scholarship/account`) | every refresh, after the Выплаты | `sum` and `payment_items {date_start, date_end}` |

`getScholarshipTotals()` is not read: the screen adds up the months itself.

- **Mapping.** One Выплата per payment date (two entries of one date add up). Its amount is the sum of `income`, or
  of the Начисления when `income` is empty; its Начисления are `income_details`, or the `income` items when my.itmo
  gives no breakdown, so every Выплата unfolds into something. An entry without a date or without any item is
  dropped. The masked bank account (`account`) and the accounting `comment` are dropped in the mapping
  (`ScholarshipMapping.kt`): they are never stored, shown, logged or put into a notification. An assigned
  scholarship without an amount and without a dated period is dropped.
- **Assigned scholarships are best-effort.** Their shape is known only from the site's code and a live answer was
  empty, so the feature is whole with the Выплаты alone: a failure of that call keeps the stored answer's
  assignments (none before the first) and does not fail the refresh. A failure of the Выплаты fails it.
- **Stored answer.** The last successful answer is kept in finances/scholarship.json in the no-backup directory
  (`ScholarshipFileStore`, beside the tuition's file, which its clear leaves alone) with its wall-clock time and the
  account's ISU; amounts in kopecks, dates as Moscow calendar dates. The screen and the Профиль row read it first, so
  they open offline. A file of another account or a corrupt one is removed. Sign-out removes it
  (`SessionDataCleaner` `scholarship`); an answer that lands after sign-out is dropped.
- **Offline and errors.** As the tuition's: core's `toMyItmoAppError`, the stored answer with `Обновлено ...`, a file
  that cannot be written is `AppError.Unknown` and changes nothing.
- **Privacy.** Nothing goes to Backend or a widget, nothing is logged. Amounts are personal financial data: they stay
  in the no-backup files, on the screen, in the bell and in the notification's text (never on the lock screen).
- **Demo.** `DemoScholarship`: a Выплата on the 25th of each of the last four months (the academic scholarship, one
  month with a one-time support payment) and the academic scholarship assigned for the current semester, dated from
  the day, so the row and the screen show; no request, no bell event, no notification (`FinancesDemoGateTest`).

## Scholarship: bell and notification

`ScholarshipCheckPart` is the scholarship's part of the check `Общежитие и оплата` (qualifier `scholarship`, rules in
[dormitory](dormitory.md#background-check)). Nothing is ever left to pay, so my.itmo is asked once a day.

- **Bell.** Every successful refresh, whoever asked (the screen, Профиль or the check), records `Стипендия
  зачислена` with `25 ноября · 3 200 ₽` for each payment date that was not in the previous stored answer
  (`ScholarshipBellEvents`, scholarship_bell.json in the no-backup directory, qualifier `scholarship`; event id
  `scholarship:payout:<date>`), with the switch off too. The first answer is a baseline: the history my.itmo returns
  on the first load, after sign-in or after an update records nothing. A known date records nothing again, even when
  its amount changes. A tap opens `Стипендия` over Сегодня. The bell row uses the payment tile (`BellKind.PAYMENT`).
- **Notification.** Each such event is one notice of the check on the `dormitory_payments` channel and its switch
  `Общежитие и оплата`: title `Стипендия зачислена`, text `25 ноября · 3 200 ₽`; the lock screen shows the title only
  (`publicTitle`). Handled once per event in payments_notices.json, so with the switch off it is handled unposted and
  no backlog follows; quiet hours as for the check. The tap is `ACTION_OPEN_SCHOLARSHIP`
  (`NotificationDestination.Scholarship`).

## iOS

`TuitionScreen` and `ScholarshipScreen` are SwiftUI screens over the same view models (`Routes+Finances.swift`,
`RouteFeature.FINANCES`); the Профиль rows come from the same `ProfileEntrySource`s through `MeViewModel`. Snapshot
tests: `iosApp/Tests/SnapshotTests/Features/TuitionSnapshotTests.swift` over `TuitionSamples` and
`ScholarshipSnapshotTests.swift` over `ScholarshipSamples`; the `Стипендия` row is in `MeSamples.university`
(`SocialSnapshotTests`).

## Tests

- `TuitionViewModelTest`, `TuitionProfileEntryTest`, `TuitionTodoSourceTest`, `FinancesDemoGateTest`
  (`androidHostTest`): the real MyItmoApi
  client over a Ktor `MockEngine` for my.itmo.ru with synthetic fixtures in
  `src/androidHostTest/resources/myitmo/finances/`, a fixed clock and a fake file system. They cover a budget
  student (no row, one request), a paid student with Платежи and a Долг, an overpayment and `Прошлые годы`, offline
  from the stored answer with its age, an ITMO error and an undecodable answer, sign-out (also while a request is on
  its way) and another account's file; the `Нужно сделать` items: a Долг until paid off, a Платёж due within a week,
  due today and then overdue as a Долг offline without a request, a budget place and sign-out.
- `TuitionPaymentsCheckTest` (`androidHostTest`): the check over the same harness: a Платёж reminded three days
  before and on the due day once each, no reminder for a Долг, the paid Платёж in the bell, the 3-hour cadence while
  something is left to pay, a budget place asked once a day, and the demo.
- `ScholarshipViewModelTest`, `ScholarshipPresenterTest`, `ScholarshipProfileEntryTest` (`androidHostTest`, the same
  harness with synthetic fixtures `scholarship-*.json`): months and their totals, a Выплата unfolded with and without
  a breakdown, `Прошлые годы` and the latest year shown before the first Выплата of the current one, the Выплаты
  without assigned scholarships and an assigned scholarship without Выплаты, the empty screen, a failed assignments
  call that keeps the stored ones, offline with the age, an ITMO error, a file that cannot be written, sign-out (also
  while a request is on its way, and leaving the tuition's file), another account's file, and no masked account or
  comment in the stored file or any UI state; the row without a status, for Выплаты and for an assigned scholarship only, hidden, and its refresh.
- `ScholarshipCheckTest` (`androidHostTest`): the first answer as a baseline, one bell event and one notification per
  new payment date with the lock screen's title only, a Выплата found by the screen and notified on the next run, the
  switch off, once a day, no account in the notice log, the bell file or a notification, and the demo.
- `TuitionScreenTest`, `ScholarshipScreenTest` (Compose actions, accessibility states and touch targets),
  `FinancesScreenshotTest` (baselines in `shared/feature-finances/screenshots/`), `FinancesModuleTest`.
