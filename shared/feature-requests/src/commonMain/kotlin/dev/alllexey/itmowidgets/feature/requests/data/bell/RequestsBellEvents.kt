package dev.alllexey.itmowidgets.feature.requests.data.bell

import dev.alllexey.itmowidgets.core.bell.BellEvent
import dev.alllexey.itmowidgets.core.bell.BellEventStore
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsFeature
import kotlin.time.Clock

/**
 * The requests' bell events, `noBackup/requests_bell.json`: an own request whose status changed between two stored
 * answers, whoever asked (the screen, Профиль or the check `Общежитие и оплата`), so the bell works with the
 * notifications off. my.itmo has no dictionary of its status numbers, so a change is a new `status_name` of the same
 * request id; a new status number under the same label is none. The first answer is a baseline; a request that is new
 * (just filed) or gone, a new status without a label and a change of anything else (the comment, the dates) record
 * nothing, and so does a request the student withdrew in the app (`quiet` of [record]): their own cancellation is no
 * news. An event holds the request's id, its name and both labels; never a field or a comment.
 */
class RequestsBellEvents internal constructor(file: AtomicTextFile, clock: Clock, dispatchers: AppDispatchers) :
    BellEventStore(file, clock, dispatchers) {

    constructor(directories: AppDirectories, clock: Clock, dispatchers: AppDispatchers) :
        this(AtomicTextFile(directories.noBackup / FILE_NAME), clock, dispatchers)

    /** Records the status changes from [previous] to [current], except those of the requests in [quiet]. */
    suspend fun record(previous: RequestsAnswer?, current: RequestsAnswer, quiet: Set<Long> = emptySet()) {
        if (previous != null) add(between(previous, current, quiet))
    }

    private fun between(previous: RequestsAnswer, current: RequestsAnswer, quiet: Set<Long>): List<BellEvent> {
        val at = current.fetchedAt.toEpochMilliseconds()
        val was = previous.requests.associate { it.id to it.statusName.trim() }
        return current.requests.mapNotNull { request ->
            if (request.id in quiet) return@mapNotNull null
            val old = was[request.id] ?: return@mapNotNull null
            val new = request.statusName.trim()
            if (new.isEmpty() || new == old) return@mapNotNull null
            BellEvent(
                id = "${RequestsFeature.KEY}:status:${request.id}:$at",
                type = STATUS_CHANGED,
                at = at,
                values = listOf(request.id.toString(), request.name.trim(), old, new),
            )
        }
    }

    companion object {
        const val FILE_NAME = "requests_bell.json"

        /** Values: the request id, its name, the label before (may be empty) and the new label. */
        const val STATUS_CHANGED = "status-changed"
    }
}
