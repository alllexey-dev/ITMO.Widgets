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

### Scholarship

**Стипендия**:
What ITMO pays the student, as one Профиль row and screen: the assigned scholarships and every Выплата, including
the one-time support payments my.itmo lists with them.
_Avoid_: стипуха, grant, stipend (in UI text)

**Выплата**:
One payment date of the scholarship: what reached the student's bank account that day, made of one or more
Начисления.
_Avoid_: платёж (that is a Платёж of a Договор), поступление, transfer

**Начисление**:
One accrual kind of a Выплата as my.itmo names it (the academic scholarship, an allowance, a support payment) with
its amount.
_Avoid_: статья, item, deduction

**Назначенная стипендия**:
A scholarship assigned to the student for one or more periods, with its amount; my.itmo may list none even while it
pays.
_Avoid_: активная стипендия, appointment

### Campus map

**Исходный план ИТМО**:
The floor plan supplied by ITMO, before any local corrections or additions.
_Avoid_: опубликованный план (for the upstream plan)

**Опубликованный план**:
The floor plan students see: ITMO's plan with the accepted updates, the Поправки and the added objects. A building can
also be drawn without an Исходный план ИТМО.
_Avoid_: исходный план ИТМО (for the student-facing plan)

**Поправка**:
A local change to what ITMO supplied, such as a corrected room number or a moved wall. An added desk is not a Поправка.
_Avoid_: дополнение (for a correction)

**Объект карты**:
A place, item or area with its own identity on the campus map: a room, a wall, a desk, a chair, a socket. Moving it,
renaming it or changing its look does not make it a different object.
_Avoid_: метка (for the object itself)

**Тип объекта**:
What an Объект карты is, such as a printer or a socket. Two printers are of one type even if only one has a known price
per page.
_Avoid_: шаблон (for the kind of object)

**Рабочее место**:
A space for one person to work, `Место` in the editor: neither the desk nor the chair. One desk may have several, and
each may be offered for a Бронь on its own.
_Avoid_: стол, стул

**Привязка на плане**:
What an Объект карты follows when it moves: a wall, a corner or another object. A door follows its wall, a Рабочее место
its desk.
_Avoid_: вложенность, связь

**Шаблон**:
A saved arrangement of several map objects, such as a desk with its chairs or rows of desks, placed as a copy.
_Avoid_: набор объектов, тип объекта

**Черновик карты**:
An editor's unpublished changes. A moderator publishes them, and only then they reach the Опубликованный план.
_Avoid_: заявка (reserved for university requests)

### Room booking

**Бронь**:
A room, a coworking or a single seat the student booked in my.itmo for a time, or was added to by another student.
_Avoid_: бронирование (for one booking), reservation

**Соорганизатор**:
A student another student added to their Бронь; only the owner, the организатор, may change or cancel it.
_Avoid_: участник, co-owner

**Согласование**:
The review by ITMO staff that every new Бронь goes through: until it is decided the Бронь stays `Отправлена`
(status 2). The app's form says so before sending. A group's `can_book_unconfirmed` is not about it: it only lets others
ask for time that someone else's Бронь holds until that one is `Согласована`.
_Avoid_: подтверждение, модерация, approval process (in UI text)

**Ваши брони**:
The student's own upcoming Брони of one room, listed on the campus map's room card; co-booked ones are not among them.
_Avoid_: мои брони, мои бронирования

### Requests

**Заявка**:
A request the student files with a university office through My ITMO, such as a **Справка** or an application; it has
my.itmo's status and the office's comment.
_Avoid_: обращение, application (in UI text), ticket

**Справка**:
A certificate the university issues on a Заявка: a document confirming study, a scholarship and the like.
_Avoid_: certificate (in Russian UI text), документ

**Заявка в работе**:
A Заявка whose status is not known to be final; the count Профиль shows.
Both `Обработана` and `Отклонена` are final.
_Avoid_: открытая, активная, незакрытая

**Заявление**:
The PDF my.itmo generates from a Заявка's entered fields; the print file whose download id is the request's own.
_Avoid_: бланк, application PDF (in UI text)

**Готовый документ**:
Any other print file of a Заявка, attached by the office as the result (a signed Справка, say).
_Avoid_: результат, вложение

**Шаблон заявки** (template):
A kind of Заявка in my.itmo's catalog with its own form; the app files every template from its own form unless it
has a field of a kind the app does not know. The separate v2 forms (**v2 form**, opened by an alias) are filed on
my.itmo.ru.
_Avoid_: тип заявки, форма (for the template itself)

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
| Бронь (аудитории) | Room booking | reservation |
| Соорганизатор | co-booker | co-organizer, co-owner |
| Заявка, справка | request, certificate | application, petition, reference |
| Преподаватель | Teacher | lecturer, instructor |

Contractions (`don’t`, `didn’t`) are used throughout, with the typographic apostrophe; an ellipsis is `…`.

### Pre-reform Russian

The `values-b+ru+Cyrs` catalog (ADR 0043): Russian as a clerk of 1910 would write an app. A key it leaves out shows
in modern Russian, so a new string needs no pre-reform text.

Orthography:

- ъ after a word-final hard consonant: «Входъ», «съ», «мартъ»; never after ь or й: «сентябрь», «май».
- і before a vowel and й: «Росписаніе», «Россія», «синій».
- ѣ in its historical roots and endings: «нѣтъ», «мѣсто», «гдѣ», «въ книжицѣ»; «время» has none. When unsure,
  check a dictionary of the time.
- ѳ in Greek names, ѵ only in «мѵро»; neither elsewhere.
- без-, раз-, воз- keep з before a voiceless consonant: «безплатно», «разсказъ», «безпроводный».
- Endings: adjectives -аго/-яго in the genitive (новаго), -ыя/-ія in the feminine and neuter plural (новыя).

Words:

| Modern | Pre-reform | _Avoid_ |
|---|---|---|
| Сегодня | Нынѣ | |
| Расписание | Росписаніе | |
| Спорт | Гимнастика | Спортъ, Тѣлесныя упражненія (too long for a tab) |
| Зачётка | Зачетная книжица | |
| Профиль | Личное дѣло | |
| Настройки | Уставъ | |
| Оформление | Убранство | |
| Уведомления | Извѣщенія | |
| Пропуск | Подорожная | |
| Виджеты | Окошечки | |
| Друзья | Сотоварищи | |
| Войти / Выйти | Войти / Откланяться | |
| Отмена / Готово | Отставить / Исполнено | |
| Удалить | Изничтожить | |
| Повторить | Паки | |
| Ошибка | Оплошность | |
| Сервер | Вычислительная машина | |
| Интернет | Телеграфъ | |
| Wi-Fi | Безпроводный телеграфъ | |
| Телефон | Телефонный аппаратъ | |
| Устройство | Аппаратъ | |
| Преподаватель | Наставникъ | |
| Пользователь | Подданный | |
| Онлайн | По телеграфу | |
| Окно (между парами) | Перемѣна | |
| Неделя | Седмица | |
| Заявка | Прошеніе | |
| Модерация | Цензура | |
| Тема (светлая/тёмная) | Освѣщеніе: дневное, ночное | |
