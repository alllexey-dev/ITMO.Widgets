package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.feature.requests.domain.RequestEnteredBlocks
import dev.alllexey.itmowidgets.feature.requests.domain.RequestField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestStatus
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetPresenter.CancelState
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Synthetic request sheets for the Android previews and the iOS snapshot tests, built by the same presenter as the
 * app on 15 December 2026. Names, fields, comments and ids are made up.
 */
object RequestSheetSamples {
    private val now = Instant.parse("2026-12-15T09:00:00Z")

    private val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

        override fun today(): LocalDate = now.toLocalDateTime(timeZone).date

        override fun now(): Instant = now
    }

    private const val ID = 1004L
    private const val READY = 1104L

    private val processed = Request(
        id = ID,
        name = "Справка об обучении",
        notice = "Справка подписана и готова. Оригинал можно забрать в студенческом офисе по будням с 10:00 до " +
            "17:00, перерыв с 13:00 до 14:00; при себе иметь студенческий билет или паспорт. Если оригинал нужен " +
            "в другой город, напишите в ответ на это сообщение адрес и индекс: отправим Почтой России. " +
            "Электронная копия приложена к заявке.",
        status = RequestStatus.PROCESSED,
        statusName = "Обработана",
        templateId = null,
        createdAt = Instant.parse("2026-12-01T11:00:00+03:00"),
        updatedAt = Instant.parse("2026-12-03T16:40:00+03:00"),
    )

    private val inWork = Request(
        id = 1005,
        name = "Справка об обучении для предоставления в военный комиссариат",
        notice = "",
        status = 91,
        statusName = "На рассмотрении",
        templateId = null,
        createdAt = Instant.parse("2026-12-13T10:15:00+03:00"),
        updatedAt = Instant.parse("2026-12-13T10:15:00+03:00"),
    )

    private val details = RequestDetails(
        id = ID,
        name = processed.name,
        status = processed.statusName,
        statusTag = "processed",
        fields = listOf(
            RequestField("Язык справки", RequestFieldKind.OPTION, "Русский"),
            RequestField("Куда предоставляется", RequestFieldKind.OPTION, "По месту работы, В банк, В визовый центр"),
            RequestField("Количество экземпляров", RequestFieldKind.TEXT, "2"),
            RequestField("Период обучения с", RequestFieldKind.DATE, "01.09.2025"),
            RequestField("Когда удобно забрать", RequestFieldKind.DATE_TIME, "18.12.2026 14:30"),
            RequestField("Скан паспорта", RequestFieldKind.FILE, ""),
            RequestField("Комментарий к заявке", RequestFieldKind.TEXT, ""),
        ),
        files = listOf(RequestFile("Заявление.pdf", ID), RequestFile("Справка об обучении.pdf", READY)),
    )

    private val inWorkDetails = RequestDetails(
        id = inWork.id,
        name = inWork.name,
        status = inWork.statusName,
        statusTag = "in_work",
        fields = listOf(
            RequestField("Язык справки", RequestFieldKind.OPTION, "Русский"),
            RequestField("Количество экземпляров", RequestFieldKind.TEXT, "1"),
        ),
        files = listOf(RequestFile("Заявление.pdf", inWork.id), RequestFile("print/form.pdf", null)),
    )

    /** Processed, with the long office comment, every field type and the application with a ready document. */
    val shown: RequestSheetUiState =
        RequestSheetPresenter.present(processed, details, null, null, emptyMap(), time)

    /** Neither the list nor the sheet names the refusal. Only the tag gives the outcome. */
    val rejected: RequestSheetUiState = RequestSheetPresenter.present(
        processed.copy(notice = ""),
        details.copy(statusTag = "rejected", files = details.files.take(1), fields = details.fields.take(3)),
        null, null, emptyMap(), time,
    )

    /** The application on its way, the ready document failed offline. */
    val downloading: RequestSheetUiState = RequestSheetPresenter.present(
        processed, details, null, downloading = ID.toString(),
        failed = mapOf(READY.toString() to UiText.Res(RequestsStrings.requests_file_offline)), time = time,
    )

    /** In work, no comment; the application failed to download, a print file without a download id. */
    val inWorkFailedFile: RequestSheetUiState = RequestSheetPresenter.present(
        inWork, inWorkDetails, null, null,
        failed = mapOf(inWork.id.toString() to UiText.Res(RequestsStrings.requests_file_failed)), time = time,
    )

    /** In work, the question before the cancel naming it. */
    val cancelQuestion: RequestSheetUiState = RequestSheetPresenter.present(
        inWork, inWorkDetails, null, null, emptyMap(), time, asking = true,
    )

    /** In work, My ITMO refused the cancel with its own text, shown as it wrote it. */
    val cancelRefused: RequestSheetUiState = RequestSheetPresenter.present(
        inWork, inWorkDetails, null, null, emptyMap(), time,
        cancel = CancelState.Done(RequestCancelOutcome.Refused("Заявка уже передана в работу, отменить её нельзя")),
    )

    /** Withdrawn: My ITMO's answer was lost, but the request is gone from the list. */
    val cancelled: RequestSheetUiState = RequestSheetPresenter.present(
        null, inWorkDetails, null, null, emptyMap(), time,
        cancel = CancelState.Done(RequestCancelOutcome.Unconfirmed(RequestCancelCheck.Gone)),
    )

    /** The answer was lost and the list did not load: nobody can tell, `Проверить ещё раз`. */
    val cancelUnknown: RequestSheetUiState = RequestSheetPresenter.present(
        inWork, inWorkDetails, null, null, emptyMap(), time,
        cancel = CancelState.Done(RequestCancelOutcome.Unconfirmed(RequestCancelCheck.Unknown(AppError.Network))),
    )

    private val recredit = Request(
        id = 1006,
        name = "Заявление на перезачёт",
        notice = "",
        status = 91,
        statusName = "На рассмотрении",
        templateId = null,
        createdAt = Instant.parse("2026-12-10T12:00:00+03:00"),
        updatedAt = Instant.parse("2026-12-10T12:00:00+03:00"),
    )

    private val recreditDetails = RequestDetails(
        id = recredit.id,
        name = recredit.name,
        status = recredit.statusName,
        statusTag = "in_work",
        fields = listOf(
            RequestField("Основания", RequestFieldKind.OPTION, "Обучение в другом университете"),
            RequestField(
                "Дисциплина", RequestFieldKind.BLOCKS, "",
                blocks = RequestEnteredBlocks(
                    headers = listOf("Название дисциплины", "Зачётные единицы", "Дата сдачи", "Оценка"),
                    rows = listOf(
                        listOf("Математический анализ (углублённый курс для инженерных направлений)", "6", "20.06.2025", "Отлично"),
                        listOf("Иностранный язык", "3", "", null),
                    ),
                ),
            ),
            RequestField("Справка об обучении", RequestFieldKind.FILE, "stored-file-1006", fileName = "Справка из прежнего университета.pdf"),
            RequestField("Скан паспорта", RequestFieldKind.FILE, "", fileName = "passport.jpg"),
        ),
        files = listOf(RequestFile("Заявление.pdf", recredit.id)),
    )

    /** An attached file to open and one my.itmo gives only by name, entered blocks with an empty and a missing value. */
    val withFileAndBlocks: RequestSheetUiState =
        RequestSheetPresenter.present(recredit, recreditDetails, null, null, emptyMap(), time)

    /** The list's request at once, my.itmo's answer on its way. */
    val loading: RequestSheetUiState = RequestSheetPresenter.present(processed, null, null, null, emptyMap(), time)

    /** Offline before my.itmo answered: the list's request with the error under it. */
    val failed: RequestSheetUiState =
        RequestSheetPresenter.present(processed, null, AppError.Network, null, emptyMap(), time)
}
