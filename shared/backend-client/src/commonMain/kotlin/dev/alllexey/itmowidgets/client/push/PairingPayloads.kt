package dev.alllexey.itmowidgets.client.push

import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.json.StrictEnumSerializer
import dev.alllexey.itmowidgets.client.json.UuidSerializer
import dev.alllexey.itmowidgets.client.json.WireInstantSerializer
import dev.alllexey.itmowidgets.client.sport.model.SportLessonDto
import kotlinx.serialization.Serializable
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * `DEVICE_CONNECTED_PAYLOAD`, sent after every claim of a new connection. [connectionId] is the row of «Устройства»;
 * [name] is the client's own. A [client] this app does not know is [ConnectionClient.UNKNOWN] and shows as a generic
 * device. Expires 12 hours after [connectedAt].
 */
@Serializable
data class DeviceConnectedPayload(
    @Serializable(with = UuidSerializer::class) val connectionId: Uuid,
    val client: ConnectionClient,
    val name: String,
    @Serializable(with = WireInstantSerializer::class) val connectedAt: Instant,
) {
    companion object {
        const val TYPE: String = "DEVICE_CONNECTED_PAYLOAD"
    }
}

/**
 * `SPORT_AGENT_BOOKED_PAYLOAD`: the user's agent [agentName] booked [sportLessons] (one lesson). Nothing to book
 * on the phone; the message expires at the end of the lesson.
 */
@Serializable
data class SportAgentBookedPayload(
    val sportLessons: List<SportLessonDto>,
    val agentName: String,
) {
    companion object {
        const val TYPE: String = "SPORT_AGENT_BOOKED_PAYLOAD"
    }
}

/** A final refusal of one current attempt. The phone must not retry the sign-up. */
@Serializable
data class SportAgentRejectedPayload(val sportLessons: List<SportLessonDto>) {
    init {
        require(sportLessons.size == 1)
    }

    companion object {
        const val TYPE: String = "SPORT_AGENT_REJECTED_PAYLOAD"
    }
}

/** A background hint, never a notification or an instruction to accept an agent's result. */
@Serializable
data class CheckRequestPayload(val kinds: List<CheckKind>) {
    init {
        require(kinds.size in 1..5)
    }

    companion object {
        const val TYPE: String = "CHECK_REQUEST_PAYLOAD"
    }
}

/** An unknown kind invalidates the entire batch, not just that entry. */
@Serializable(with = CheckKindSerializer::class)
enum class CheckKind { SCHEDULE, MARKS, BARS, SHEETS, QR }

internal object CheckKindSerializer : StrictEnumSerializer<CheckKind>("CheckKind", CheckKind.entries) {
    override fun wireName(value: CheckKind): String = value.name.lowercase()
}
