package dev.alllexey.itmowidgets.feature.home.ui.preview

import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.lesson.DayLesson
import dev.alllexey.itmowidgets.core.lesson.LessonChange
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.lesson.QueuePlace
import dev.alllexey.itmowidgets.core.lesson.RoomBookingMark
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.model.Birthday
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.navigation.LessonDetailsArgs
import dev.alllexey.itmowidgets.core.navigation.TabRequest
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.schedule.ROOM_BOOKING_TYPE_ID
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.today.TodayTodo
import dev.alllexey.itmowidgets.core.preview.PreviewFixtures
import dev.alllexey.itmowidgets.feature.home.presentation.BellRow
import dev.alllexey.itmowidgets.feature.home.presentation.BellUiState
import dev.alllexey.itmowidgets.feature.home.presentation.TodayPresenter
import dev.alllexey.itmowidgets.feature.home.presentation.TodayRefresh
import dev.alllexey.itmowidgets.feature.home.presentation.TodayUiState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/**
 * Synthetic days for Сегодня's previews and the iOS snapshot tests, through the real presenter: Monday 7 September
 * 2026 with five lessons, Tuesday with three; the bell's events.
 */
object TodaySamples {
    private val Monday = LocalDate(2026, 9, 7)
    private val Tuesday = LocalDate(2026, 9, 8)
    private val Zone = TimeZone.of("Europe/Moscow")

    private fun lesson(
        start: String,
        end: String,
        subject: String,
        typeId: Int,
        teacher: String?,
        room: String?,
        building: String?,
        online: Boolean = false,
        change: LessonChange? = null,
        sport: SportMark? = null,
    ) = DayLesson(
        start = LocalTime.parse(start),
        end = LocalTime.parse(end),
        subject = subject,
        typeId = typeId,
        teacher = teacher,
        room = room,
        building = building,
        online = online,
        target = LessonTarget.Lesson(
            LessonDetailsArgs(1, Monday.toString(), subject, typeId, "", start, end, teacher, null, room, building, null, null, null, null, null, null),
        ),
        videoUrl = if (online) "https://example.org/meet" else null,
        change = change,
        sport = sport,
    )

    private val today = listOf(
        lesson("08:20", "09:50", "Физика", 1, "Смирнова Елена Андреевна", "331", "Ломоносова ул., 9"),
        lesson(
            "10:00", "11:30", "Базы данных", 2, "Орлова Наталья Викторовна", "2202", "Кронверкский пр., 49",
            change = LessonChange(LocalDateTime(2026, 9, 6, 20, 14), previousRoom = "1506"),
        ),
        lesson("11:40", "13:10", PreviewFixtures.LongSubjectName, 3, "Лебедев Алексей Сергеевич", "1506", "Кронверкский пр., 49"),
        // MyITMO puts a placeholder in the room of a remote lesson: no place line.
        lesson("15:20", "16:50", "Английский язык", 3, "Петрова Анна Викторовна", "дистант", null, online = true),
        lesson("17:00", "18:30", "Волейбол", 11, "Захаров Николай Иванович", "спортзал", "Ломоносова ул., 9", sport = SportMark.BOOKED),
    )

    private val tomorrow = listOf(
        lesson("10:00", "11:30", "Алгоритмы и структуры данных", 1, "Белов Павел Игоревич", "1404", "Биржевая линия, 14"),
        lesson("11:40", "13:10", "История", 3, "Орлова Наталья Сергеевна", "311", "Чайковского ул., 11"),
        lesson("15:20", "16:50", "Плавание", 11, "Захаров Николай Иванович", "бассейн", "Ломоносова ул., 9", sport = SportMark.QUEUED).copy(queue = QueuePlace(2, 5)),
    )

    private val days = listOf(
        LessonDay(Monday, today, Instant.parse("2026-09-07T08:44:00Z")),
        LessonDay(Tuesday, tomorrow, Instant.parse("2026-09-07T08:44:00Z")),
    )

    val BarsTodo = TodayTodo(
        id = "bars-sign-in",
        icon = AppIcon.LOGIN,
        title = UiText.Dynamic("Войдите в БАРС заново"),
        reason = UiText.Dynamic("Сессия закончилась, баллы БАРС не обновляются с 09:40"),
        action = UiText.Dynamic("Войти"),
        target = EntryRoute(AppTab.HOME),
    )

    /** The sport debt's item as `SportDebtTodoSource` makes it (feature-sport), its texts written out here. */
    val SportDebtTodo = TodayTodo(
        id = "sport-debt",
        icon = AppIcon.SPRINT,
        title = UiText.Dynamic("Закройте долг по физкультуре"),
        reason = UiText.Dynamic("Нужно набрать 20 баллов"),
        action = UiText.Dynamic("Открыть"),
        target = EntryRoute(AppTab.SPORT, request = TabRequest.SportMine),
    )

    private fun friend(isu: Int, name: String, month: Int, day: Int) =
        UserSummary(isu, name, pictureUrl = null, groups = emptyList(), sharing = UserSharing(sport = false, schedule = false), birthday = Birthday(month, day))

    /** Friends with a birthday on Monday, on Tuesday and on Friday, and one outside the week. */
    val Friends = listOf(
        friend(100003, "Орлов Дмитрий", 9, 11),
        friend(100001, "Каримов Тимур", 9, 7),
        friend(100004, "Белова Анна", 10, 2),
        friend(100002, "Соколова Вера", 9, 8),
    )

    fun at(
        time: String,
        todos: List<TodayTodo> = emptyList(),
        refresh: TodayRefresh = TodayRefresh.Done,
        friends: List<UserSummary> = emptyList(),
    ): TodayUiState =
        TodayPresenter.state(LocalDateTime(Monday, LocalTime.parse(time)), days, todos, friends, refresh, refreshing = false, Zone)

    /** The whole feed: the lessons that are over, one that runs, the rest of the day, tomorrow, a thing to do, birthdays. */
    val Feed: TodayUiState = at("12:22", todos = listOf(BarsTodo), friends = Friends)

    /** An own room booking as the schedule makes its row: never the lesson to go to, `ждёт согласования` until agreed. */
    private fun booking(start: String, end: String, room: String, number: String, title: String, mark: RoomBookingMark) = DayLesson(
        start = LocalTime.parse(start),
        end = LocalTime.parse(end),
        subject = room,
        typeId = ROOM_BOOKING_TYPE_ID,
        teacher = null,
        room = number,
        building = "Кронверкский пр., 49",
        online = false,
        target = LessonTarget.RoomBooking(
            LessonDetailsArgs(-1, Monday.toString(), room, ROOM_BOOKING_TYPE_ID, "", start, end, null, null, number, "Кронверкский пр., 49", null, null, null, null, null, null),
        ),
        note = title,
        roomBooking = mark,
    )

    /**
     * Monday at 13:20 with an agreed meeting room before the online lesson and a coworking seat that waits for approval
     * in the evening: the hero is the lesson, not the booking in between.
     */
    val Bookings: TodayUiState = TodayPresenter.state(
        LocalDateTime(Monday, LocalTime(13, 20)),
        listOf(
            LessonDay(
                Monday,
                (
                    today +
                        booking("13:30", "15:00", "Переговорная", "1410", "Подготовка к хакатону", RoomBookingMark.AGREED) +
                        booking("18:40", "20:00", "Рабочее место 05", "1302", "Курсовая работа", RoomBookingMark.UNCONFIRMED)
                    ).sortedBy { it.start },
                Instant.parse("2026-09-07T08:44:00Z"),
            ),
            LessonDay(Tuesday, tomorrow, Instant.parse("2026-09-07T08:44:00Z")),
        ),
        emptyList(),
        emptyList(),
        TodayRefresh.Done,
        refreshing = false,
        Zone,
    )

    val Overlap: TodayUiState = TodayPresenter.state(
        LocalDateTime(Monday, LocalTime(18, 38)),
        listOf(
            LessonDay(
                Monday,
                listOf(
                    lesson("17:10", "18:40", "Языки программирования", 1, "Белов Павел Игоревич", null, null, online = true),
                    lesson(
                        "18:30", "20:00", "Велоспорт", 11, "Захаров Николай Иванович", "спортзал", "Ломоносова ул., 9",
                        sport = SportMark.BOOKED,
                    ),
                ),
                null,
            ),
        ),
        emptyList(),
        emptyList(),
        TodayRefresh.Done,
        refreshing = false,
        Zone,
    )

    /** Five friends with a birthday this week: two rows and the rest folded. */
    val ManyBirthdays: TodayUiState = at(
        "12:22",
        friends = Friends + friend(100005, "Ким Сергей", 9, 9) + friend(100006, "Лебедева Ольга", 9, 12),
    )

    /** No lessons on Monday, three on Tuesday: tomorrow's timeline under `Сегодня пар нет`. */
    val FreeToday: TodayUiState = TodayPresenter.state(
        LocalDateTime(Monday, LocalTime(9, 0)),
        listOf(LessonDay(Monday, emptyList(), null), LessonDay(Tuesday, tomorrow, null)),
        emptyList(),
        emptyList(),
        TodayRefresh.Done,
        refreshing = false,
        Zone,
    )

    /** The next lesson in a room with a long name: its button wraps on a narrow phone. */
    val LongRoom: TodayUiState = TodayPresenter.state(
        LocalDateTime(Monday, LocalTime(9, 30)),
        listOf(
            LessonDay(
                Monday,
                listOf(lesson("10:00", "11:30", "Физика", 1, "Смирнова Елена Андреевна", "Актовый зал", "Ломоносова ул., 9")),
                Instant.parse("2026-09-07T06:20:00Z"),
            ),
        ),
        emptyList(),
        emptyList(),
        TodayRefresh.Done,
        refreshing = false,
        Zone,
    )

    val Empty: TodayUiState = TodayPresenter.state(
        LocalDateTime(Monday, LocalTime(9, 0)), emptyList(), emptyList(), emptyList(), TodayRefresh.Done, refreshing = false, Zone,
    )

    /** A day without lessons that still has a thing to do and birthdays. */
    val FreeFeed: TodayUiState = TodayPresenter.state(
        LocalDateTime(Monday, LocalTime(9, 0)), emptyList(), listOf(BarsTodo), Friends, TodayRefresh.Done, refreshing = false, Zone,
    )

    val Failed: TodayUiState = TodayUiState.Failed(AppError.Network, retrying = false)

    private val at = Instant.parse("2026-09-07T09:05:00Z")

    private val mark = BellItem(
        id = "mark", kind = BellKind.MARK, at = at,
        title = UiText.Dynamic("Матанализ: контрольная работа 2"), text = UiText.Dynamic("9 из 10, итого 74"), lead = "+9",
    )
    private val request = BellItem(
        id = "friend", kind = BellKind.FRIEND_REQUEST, at = at,
        title = UiText.Dynamic("${PreviewFixtures.LongPersonName} хочет добавить вас в друзья"), text = UiText.Dynamic("M3205"),
        lead = PreviewFixtures.LongPersonName, request = 123456,
    )
    private val sport = BellItem(
        id = "sport", kind = BellKind.SPORT, at = at,
        title = UiText.Dynamic("Волейбол: вы записаны"), text = UiText.Dynamic("Очередь на чт, 10 сентября, 15:20"),
    )
    private val change = BellItem(
        id = "change", kind = BellKind.SCHEDULE_CHANGE, at = at,
        title = UiText.Dynamic("Физика: пара перенесена"),
        was = UiText.Dynamic("чт, 10 сент., 10:00, 1506, Кронва"), now = UiText.Dynamic("ср, 9 сент., 10:00, 2202, Кронва"),
    )
    private val oldMark = BellItem(
        id = "old-mark", kind = BellKind.MARK, at = Instant.parse("2026-09-06T12:00:00Z"),
        title = UiText.Dynamic("ППРИС: лабораторная 3"), text = UiText.Dynamic("18 из 20, итого 63,5"), lead = "+18",
    )
    private val refused = BellItem(
        id = "refused", kind = BellKind.SPORT, at = Instant.parse("2026-09-06T12:00:00Z"),
        title = UiText.Dynamic("Плавание: не удалось записать"), text = UiText.Dynamic("Очередь на вт, 8 сентября, 15:20"),
        failed = true,
    )

    val BellNew = BellUiState(
        loading = false,
        fresh = listOf(request, mark, sport, change).map { BellRow(it, new = true, time = it.at?.let { UiText.Dynamic("12:05") }) },
        earlier = listOf(oldMark, refused).map { BellRow(it, new = false, time = UiText.Dynamic("вчера")) },
    )

    val BellRead = BellUiState(
        loading = false,
        earlier = listOf(mark, change, oldMark).map { BellRow(it, new = false, time = UiText.Dynamic("12:05")) },
    )

    val BellEmpty = BellUiState(loading = false)

    private val birthdayQuestion = BellItem(
        id = "ask", kind = BellKind.BIRTHDAY, at = null,
        title = UiText.Dynamic("Показывать друзьям день рождения?"), text = UiText.Dynamic("12 марта, без года"),
        lead = "Александрова Мария", initials = "АМ", leading = true,
    )

    /** The question who sees the own birthday, above an earlier mark. */
    val BellBirthdayQuestion = BellUiState(
        loading = false,
        fresh = listOf(BellRow(birthdayQuestion, new = true)),
        earlier = listOf(oldMark).map { BellRow(it, new = false, time = UiText.Dynamic("вчера")) },
    )

    /** The events of the check `Общежитие и оплата`: a queue move, an assigned dormitory and a paid Платёж. */
    val BellDormitoryPayments = BellUiState(
        loading = false,
        fresh = listOf(
            BellItem(
                id = "queue", kind = BellKind.DORMITORY, at = at,
                title = UiText.Dynamic("Место в очереди на общежитие"), was = UiText.Dynamic("42"), now = UiText.Dynamic("37"),
            ),
            BellItem(
                id = "assigned", kind = BellKind.DORMITORY, at = at,
                title = UiText.Dynamic("Назначено общежитие"), text = UiText.Dynamic("Общежитие на Вяземском, 5/7"),
            ),
        ).map { BellRow(it, new = true, time = UiText.Dynamic("12:05")) },
        earlier = listOf(
            BellItem(
                id = "paid", kind = BellKind.PAYMENT, at = Instant.parse("2026-09-06T12:00:00Z"),
                title = UiText.Dynamic("Платёж зачислен"), text = UiText.Dynamic("Договор найма · Сентябрь 2026 · 1\u00A0500\u00A0₽"),
            ),
        ).map { BellRow(it, new = false, time = UiText.Dynamic("вчера")) },
    )

    /** A status change of an own request: its name with my.itmo's label before and after. */
    val BellRequests = BellUiState(
        loading = false,
        fresh = listOf(
            BellItem(
                id = "request", kind = BellKind.REQUEST, at = at,
                title = UiText.Dynamic("Справка об обучении"),
                was = UiText.Dynamic("На рассмотрении"), now = UiText.Dynamic("Готова к выдаче"),
            ),
        ).map { BellRow(it, new = true, time = UiText.Dynamic("12:05")) },
    )
}
