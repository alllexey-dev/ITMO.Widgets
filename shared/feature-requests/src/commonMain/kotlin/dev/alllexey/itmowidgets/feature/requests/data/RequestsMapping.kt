package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.requests.RequestSummary
import dev.alllexey.itmowidgets.feature.requests.domain.Request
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
