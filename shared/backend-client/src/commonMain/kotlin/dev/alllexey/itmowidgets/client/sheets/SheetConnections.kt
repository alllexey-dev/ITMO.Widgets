package dev.alllexey.itmowidgets.client.sheets

import dev.alllexey.itmowidgets.client.json.StrictEnumSerializer
import dev.alllexey.itmowidgets.client.json.UuidSerializer
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

internal val SHEET_PERIOD = Regex("[1-9][0-9]{3}-[12]")

/** A partial or unknown snapshot must never be treated as an empty list of choices. */
@Serializable
data class SheetConnections(
    val enabled: Boolean,
    @Serializable(with = UuidSerializer::class) val generation: Uuid?,
    val revision: Long,
    val entries: List<SheetConnectionEntry>,
) {
    init {
        require(enabled == (generation != null) && generation != Uuid.NIL)
        require(revision >= 0 && (enabled || revision == 0L))
        require(entries.size <= 128 && (revision > 0 || entries.isEmpty()))
        require(entries.distinctBy { it.subjectId to it.periodKey }.size == entries.size)
    }

    override fun toString(): String = "SheetConnections(enabled=$enabled, entries=${entries.size})"
}

@Serializable
data class SheetConnectionEntry(val subjectId: Long, val periodKey: String, val connection: SheetConnection) {
    init {
        require(subjectId > 0 && SHEET_PERIOD.matches(periodKey))
    }
}

@Serializable
data class PutSheetConnectionRequest(val connection: SheetConnection)

/** Format 2 has no row, user id, headers, readings or baseline. Unsupported formats fail the whole read. */
@Serializable
data class SheetConnection(
    val format: Int,
    val sheetId: String,
    @Serializable(with = UuidSerializer::class) val linkId: Uuid?,
    val tabGid: Long,
    val keyColumn: Int,
    val choice: SheetConnectionChoice,
    val formula: SheetConnectionFormula,
    val official: SheetConnectionFormula?,
) {
    init {
        require(format == 2 && ID.matches(sheetId) && linkId != Uuid.NIL)
        require(tabGid in 0..999_999_999_999L && keyColumn in 0..18_277)
    }

    override fun toString(): String = "SheetConnection(format=$format)"

    private companion object {
        val ID = Regex("[A-Za-z0-9_-]{20,128}")
    }
}

@Serializable(with = SheetConnectionChoiceSerializer::class)
enum class SheetConnectionChoice { AUTO, AUTO_CHECK, MANUAL, AI }

internal object SheetConnectionChoiceSerializer :
    StrictEnumSerializer<SheetConnectionChoice>("SheetConnectionChoice", SheetConnectionChoice.entries)

/** The server uses an inline oneOf for each formula and each node, not a Kotlin type discriminator. */
@Serializable
data class SheetConnectionFormula(val kind: String, val node: SheetConnectionNode, val blanks: String?) {
    init {
        require(
            when (kind) {
                "direct" -> node.op == "cell" && blanks == null
                "computed" -> blanks == "PRESERVE" || blanks == "IGNORE_BLANK_INPUTS"
                else -> false
            },
        )
    }
}

@Serializable
data class SheetConnectionNode(
    val op: String,
    val gid: Long? = null,
    val column: Int? = null,
    val headerHash: String? = null,
    val value: Double? = null,
    val args: List<SheetConnectionNode>? = null,
    val digits: Int? = null,
) {
    init {
        if (op != "cell") require(gid == null && column == null && headerHash == null)
        if (op != "number") require(value == null)
        if (op != "round") require(digits == null)
        when (op) {
            "cell" -> {
                require(args == null && gid != null && gid in 0..999_999_999_999L)
                require(column != null && column in 0..18_277 && headerHash != null && HASH.matches(headerHash))
            }
            "number" -> require(args == null && value != null && value in -1e6..1e6)
            "sum", "multiply", "min", "max" -> require(args != null && args.size in 1..64)
            "subtract", "divide" -> require(args?.size == 2)
            "round" -> require(args?.size == 1 && digits != null && digits in 0..6)
            else -> throw IllegalArgumentException("Unknown sheet operation")
        }
    }

    override fun toString(): String = "SheetConnectionNode(op=$op)"

    private companion object {
        val HASH = Regex("[a-f0-9]{64}")
    }
}
