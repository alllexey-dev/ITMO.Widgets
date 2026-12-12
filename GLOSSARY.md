# ITMO.Widgets

The language of a student's university life as the app shows it: study, campus services and what the student owes
ITMO.

## Language

### Dormitory

**Этап общежития**:
Where a student is in getting and keeping a dormitory place: `В очереди`, `Место предоставлено`, `Дата заселения
выбрана`, `Заселён`.
_Avoid_: dormitory status, statusId

**Место предоставлено**:
The stage at which ITMO has offered a place and the student must pick a settlement date within a short window or lose
it.
_Avoid_: place assigned, stage 2

**Документы для заселения**:
The medical documents ITMO must confirm before a student can settle in.
_Avoid_: medical certificates, справки

### Payments

**Договор**:
An agreement under which the student pays ITMO: a **Договор найма** for a dormitory place or a **Договор об
обучении** for paid study.
_Avoid_: contract (in UI text), agreement

**Платёж**:
One line of a Договор's schedule: an amount and the date it must be paid by.
_Avoid_: installment, invoice

**Долг**:
A Договор with a negative balance or at least one overdue unpaid Платёж.
_Avoid_: задолженность, недоплата, arrears

### English interface

The English catalog (`values-en/`, ADR 0042) uses one term for each of these. The Russian is the source text.

| Russian | English | _Avoid_ |
|---|---|---|
| Войти, вход | Sign in, sign-in | log in, login, input, entry |
| Выйти | Sign out | log out |
| Повторить | Retry | Repeat, Try again (on a button) |
| Пара, занятие | class | lesson, pair |
| Записаться, запись (спорт) | Book, booking | sign up, entry, record, write down |
| Очередь (спорт) | waitlist | queue |
| Автозапись | auto-booking | automatic registration, autorecord |
| Вход (сессия) | sign-in, session | entry, entrance, login |
| Очередь (общежитие) | waiting list | queue |
| Зачёт (форма контроля) | Pass/fail | Test, credit |
| Зачёт (оценка) | Pass | Test, credit |
| Зачёт (спорт) | PE credit, for credit | test |
| Баллы | points | score, scores |
| Оценка | grade | mark, score |
| Зачётка | Record book | grade book |
| Пропуск | Pass, QR pass | QR Pass |
| Оформление | Appearance | Registration, design |
| Общежитие | Dormitory | dorm, hostel |
| Преподаватель | Teacher | lecturer, instructor |

Contractions (`don’t`, `didn’t`) are used throughout, with the typographic apostrophe; an ellipsis is `…`.
