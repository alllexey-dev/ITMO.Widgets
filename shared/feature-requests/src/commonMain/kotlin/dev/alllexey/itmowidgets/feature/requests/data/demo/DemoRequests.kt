package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.feature.requests.domain.RequestEnteredBlocks
import dev.alllexey.itmowidgets.feature.requests.domain.RequestField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileSource
import dev.alllexey.itmowidgets.feature.requests.domain.RequestStatus
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * The demo session's Заявки, fictional and dated back from the moment asked: one in work, the rest processed, one
 * with a long office comment. Ids are far from any real request; the in-work status number is made up. Each request
 * has a sheet with fictional fields; the print files are small PDFs built on the device ([DemoPdf]), the processed
 * certificate also with a ready file of its own id.
 */
internal object DemoRequests {
    /** A made-up status number of a request in work; any number but [RequestStatus.PROCESSED] counts as open. */
    private const val IN_WORK = 900

    /** The print file id of the processed certificate's ready document: another id than any request's. */
    private const val READY_CERTIFICATE = 990_103L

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

    /** The sheet of the demo request [id]; null for any other id. */
    fun details(id: Long): RequestDetails? = when (id) {
        990_004L -> RequestDetails(
            id, "Справка об обучении для военкомата", "В работе", "in_work",
            fields = listOf(
                RequestField("Язык справки", RequestFieldKind.OPTION, "Русский"),
                RequestField("Количество экземпляров", RequestFieldKind.TEXT, "1"),
                RequestField("Куда предоставляется", RequestFieldKind.TEXT, "Военный комиссариат Петроградского района"),
                RequestField("Способ получения", RequestFieldKind.OPTION, "Лично в студенческом офисе"),
            ),
            files = listOf(RequestFile("Заявление.pdf", id)),
        )
        990_003L -> RequestDetails(
            id, "Справка об обучении", "Обработана", "processed",
            fields = listOf(
                RequestField("Язык справки", RequestFieldKind.OPTION, "Русский, английский"),
                RequestField("Количество экземпляров", RequestFieldKind.TEXT, "2"),
                RequestField("Период обучения с", RequestFieldKind.DATE, "01.09.2025"),
                RequestField("Согласие на обработку данных", RequestFieldKind.FILE, ENTERED_FILE, fileName = "Согласие.pdf"),
                RequestField(
                    "Предыдущие места учёбы", RequestFieldKind.BLOCKS, "",
                    blocks = RequestEnteredBlocks(
                        headers = listOf("Учебное заведение", "Год окончания"),
                        rows = listOf(listOf("Лицей № 000", "2022"), listOf("Колледж информатики", null)),
                    ),
                ),
                RequestField("Комментарий", RequestFieldKind.TEXT, ""),
            ),
            files = listOf(RequestFile("Заявление.pdf", id), RequestFile("Справка об обучении.pdf", READY_CERTIFICATE)),
        )
        990_002L -> RequestDetails(
            id, "Справка о размере стипендии", "Обработана", "processed",
            fields = listOf(
                RequestField("Период", RequestFieldKind.OPTION, "Последние 6 месяцев"),
                RequestField("Электронная почта", RequestFieldKind.TEXT, "demo@example.org"),
            ),
            files = listOf(RequestFile("Заявление.pdf", id)),
        )
        990_001L -> RequestDetails(
            id, "Копия приказа о зачислении", "Обработана", "processed",
            fields = listOf(RequestField("Когда удобно забрать", RequestFieldKind.DATE_TIME, "15.09.2025 14:30")),
            files = emptyList(),
        )
        else -> null
    }

    /** The stored name of the demo's attached file. */
    private const val ENTERED_FILE = "demo-entered-file"

    /** The bytes of a demo file: a print file, the attached file or a template's sample; null for any other. */
    fun file(source: RequestFileSource): ByteArray? = when (source) {
        is RequestFileSource.Print -> source.file.downloadId?.let(::pdf)
        is RequestFileSource.Entered -> if (source.data == ENTERED_FILE) {
            DemoPdf.document("Attached file", listOf("ITMO.Widgets demo session.", "A fictional attachment."))
        } else {
            null
        }
        is RequestFileSource.Template -> DemoRequestForms.attachment(source.fileId)
    }

    /** The PDF of the print file [downloadId] of a demo request; null for any other id. */
    fun pdf(downloadId: Long): ByteArray? = when {
        downloadId == READY_CERTIFICATE -> DemoPdf.document(
            "Certificate of study",
            listOf("ITMO.Widgets demo session.", "A fictional certificate: no real student, no real office."),
        )
        details(downloadId) != null -> DemoPdf.document(
            "Application No. $downloadId",
            listOf("ITMO.Widgets demo session.", "A fictional application: no real student, no real office."),
        )
        else -> null
    }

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
