package dev.alllexey.itmowidgets.core.model

import kotlinx.serialization.Serializable

/**
 * A person's gender as ITMO.ID states it. The app keeps it for one thing: the grammatical form of a text about
 * the person ("принял" or "приняла").
 */
@Serializable
enum class Gender {
    MALE,
    FEMALE;

    companion object {
        /** ITMO.ID's `male` or `female`; null for anything else, a missing value included. */
        fun fromWire(value: String?): Gender? = when (value?.trim()?.lowercase()) {
            "male" -> MALE
            "female" -> FEMALE
            else -> null
        }
    }
}

/**
 * The form of a text about a person of this gender: [feminine] for a woman, [masculine] for a man and for a person
 * whose gender Backend does not know.
 */
fun <T> Gender?.form(masculine: T, feminine: T): T = if (this == Gender.FEMALE) feminine else masculine
