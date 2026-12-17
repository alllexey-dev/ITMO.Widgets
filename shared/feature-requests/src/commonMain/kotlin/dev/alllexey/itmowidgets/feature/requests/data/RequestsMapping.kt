package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.requests.RequestSummary
import dev.alllexey.itmoapi.myitmo.requests.RequestDetails as ApiRequestDetails
import dev.alllexey.itmoapi.myitmo.requests.RequestFieldKind as ApiFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.feature.requests.domain.RequestEnteredBlocks
import dev.alllexey.itmowidgets.feature.requests.domain.RequestField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import kotlin.time.Instant

/** A request as stored; my.itmo's absent texts are MyItmoApi's empty strings. */
internal fun RequestSummary.toStored() = StoredRequest(
    id = id,
    name = name,
    notice = notice,
    status = status,
    statusName = statusName,
    templateId = templateId,
    createdAt = createdAt.toEpochMilliseconds(),
    updatedAt = updatedAt.toEpochMilliseconds(),
)

internal fun StoredRequest.toRequest() = Request(
    id = id,
    name = name,
    notice = notice,
    status = status,
    statusName = statusName,
    templateId = templateId,
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    updatedAt = Instant.fromEpochMilliseconds(updatedAt),
)

internal fun StoredRequests.toAnswer() = RequestsAnswer(
    requests = requests.map { it.toRequest() },
    fetchedAt = Instant.fromEpochMilliseconds(fetchedAt),
)

/**
 * The sheet's request: texts trimmed, fields in my.itmo's order, print files without blanks and without a second
 * file of the same download id (the same bytes).
 */
internal fun ApiRequestDetails.toDetails(id: Long) = RequestDetails(
    id = id,
    name = requestName.trim(),
    status = requestStatus.trim(),
    statusTag = requestStatusTag.trim(),
    fields = enteredFields.map { field ->
        RequestField(
            name = field.name.trim(),
            kind = field.kind.toKind(),
            value = field.data.trim(),
            fileName = field.fileName.trim(),
            blocks = field.multipleData?.let { blocks ->
                RequestEnteredBlocks(blocks.headers.map { it.name.trim() }, blocks.values.map { row -> row.map { it?.trim() } })
            },
        )
    },
    files = printFiles
        .filter { it.printFileName.isNotBlank() || it.downloadId != null }
        .map { RequestFile(it.printFileName.trim(), it.downloadId) }
        .distinctBy { it.downloadId ?: it },
)

private fun ApiFieldKind.toKind(): RequestFieldKind = when (this) {
    ApiFieldKind.TEXT, ApiFieldKind.NUMBER -> RequestFieldKind.TEXT
    ApiFieldKind.DATE -> RequestFieldKind.DATE
    ApiFieldKind.DATE_TIME -> RequestFieldKind.DATE_TIME
    ApiFieldKind.DICTIONARY -> RequestFieldKind.OPTION
    ApiFieldKind.FILE -> RequestFieldKind.FILE
    ApiFieldKind.MULTIPLE_FIELD -> RequestFieldKind.BLOCKS
    ApiFieldKind.UNKNOWN -> RequestFieldKind.OTHER
}
