package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestStatus
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * The demo session's Заявки, fictional and dated back from the moment asked: one in work, the rest processed, one
 * with a long office comment. Ids are far from any real request; the in-work status number is made up.
 */
internal object DemoRequests {
    /** A made-up status number of a request in work; any number but [RequestStatus.PROCESSED] counts as open. */
    private const val IN_WORK = 900

    fun answer(now: Instant) = RequestsAnswer(
        requests = listOf(
            request(
                id = 990_004, name = "Справка об обучении для военкомата", status = IN_WORK, statusName = "В работе",
                created = now - 1.days, updated = now - 1.days, notice = "",
            ),
            request(
                id = 990_003, name = "Справка об обучении", status = RequestStatus.PROCESSED, statusName = "Обработана",
                created = now - 12.days, updated = now - 10.days,
                notice = "Справка готова. Забрать оригинал можно в студенческом офисе (Кронверкский пр., 49, ауд. 1000) " +
                    "с 10:00 до 17:00 по будням, с собой нужен студенческий билет или паспорт. Электронная копия " +
                    "приложена к заявке.",
            ),
            request(
                id = 990_002, name = "Справка о размере стипендии", status = RequestStatus.PROCESSED, statusName = "Обработана",
                created = now - 40.days, updated = now - 38.days, notice = "Справка направлена на электронную почту.",
            ),
            request(
                id = 990_001, name = "Копия приказа о зачислении", status = RequestStatus.PROCESSED, statusName = "Обработана",
                created = now - 300.days, updated = now - 299.days - 3.hours, notice = "",
            ),
        ),
        fetchedAt = now,
    )

    private fun request(
        id: Long,
        name: String,
        status: Int,
        statusName: String,
        created: Instant,
        updated: Instant,
        notice: String,
    ) = Request(id, name, notice, status, statusName, templateId = null, createdAt = created, updatedAt = updated)
}
