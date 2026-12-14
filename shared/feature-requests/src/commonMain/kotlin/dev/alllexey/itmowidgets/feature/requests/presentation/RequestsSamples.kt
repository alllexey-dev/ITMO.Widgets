package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestStatus
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Synthetic `Заявки и справки` screens for the Android previews and the iOS snapshot tests, built by the same presenter
 * as the app. Names, comments and ids are made up; the open status numbers are too.
 */
object RequestsSamples {
    private val now = Instant.parse("2026-12-15T09:00:00Z")

    /** The academic time standing at [now], 12:00 in Moscow. */
    private val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

        override fun today(): LocalDate = now.toLocalDateTime(timeZone).date

        override fun now(): Instant = now
    }

    private fun request(id: Long, name: String, status: Int, statusName: String, created: String, updated: String, notice: String = "") =
        Request(
            id = id,
            name = name,
            notice = notice,
            status = status,
            statusName = statusName,
            templateId = null,
            createdAt = Instant.parse(created),
            updatedAt = Instant.parse(updated),
        )

    private val requests = listOf(
        request(
            1005, "Справка об обучении для предоставления в военный комиссариат", 91, "На рассмотрении",
            "2026-12-13T10:15:00+03:00", "2026-12-13T10:15:00+03:00",
        ),
        request(
            1004, "Справка об обучении", RequestStatus.PROCESSED, "Обработана",
            "2026-12-01T11:00:00+03:00", "2026-12-03T16:40:00+03:00",
            notice = "Справка подписана и готова. Оригинал можно забрать в студенческом офисе по будням с 10:00 до " +
                "17:00, перерыв с 13:00 до 14:00; при себе иметь студенческий билет или паспорт. Если оригинал нужен " +
                "в другой город, напишите в ответ на это сообщение адрес и индекс: отправим Почтой России. " +
                "Электронная копия приложена к заявке.",
        ),
        request(
            1003, "Заявление на материальную помощь", 7, "",
            "2026-11-20T09:30:00+03:00", "2026-11-25T12:00:00+03:00",
        ),
        request(
            1002, "Справка о размере стипендии", RequestStatus.PROCESSED, "Обработана",
            "2026-11-10T14:20:00+03:00", "2026-11-11T09:05:00+03:00",
            notice = "Справка направлена на корпоративную почту.",
        ),
        request(
            1001, "Академическая справка", RequestStatus.PROCESSED, "Обработана",
            "2025-10-20T12:00:00+03:00", "2025-10-20T17:30:00+03:00",
        ),
    )

    private fun shown(requests: List<Request>, failure: AppError? = null, age: Int = 0) =
        RequestsPresenter.present(RequestsAnswer(requests, now - age.hours), failure, refreshing = false, time = time)

    /** Two requests in work (one without a status label), the rest processed; one with a long office comment. */
    val list: RequestsUiState = shown(requests)

    /** Offline: the stored answer from 2 hours ago. */
    val offline: RequestsUiState = shown(requests.drop(1), AppError.Network, age = 2)

    val empty: RequestsUiState = shown(emptyList())

    val failed: RequestsUiState = RequestsPresenter.present(null, AppError.Network, refreshing = false, time = time)

    val loading: RequestsUiState = RequestsUiState()
}
