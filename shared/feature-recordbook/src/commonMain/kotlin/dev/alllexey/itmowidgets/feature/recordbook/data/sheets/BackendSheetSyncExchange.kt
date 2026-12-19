package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.sheets.PutSheetConnectionRequest
import dev.alllexey.itmowidgets.client.sheets.SheetConnection
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionChoice
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionEntry
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionFormula
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionNode
import dev.alllexey.itmowidgets.client.sheets.SheetConnections
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionsApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.feature.recordbook.data.RecordbookStoreJson
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.BlankPolicy
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.ProjectedFormula
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.ProjectedNode
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheet
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetOp
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetProjection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncAction
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncContext
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalChoice
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8

/** One request per step. Only a verified projection crosses the boundary, never the local score file. */
internal class BackendSheetSyncExchange(
    private val api: SheetConnectionsApi,
    private val demo: DemoMode,
    private val backend: BackendGate,
    private val dispatchers: AppDispatchers,
) : SheetSyncExchange {
    override suspend fun exchange(step: SheetSyncStep): SheetSyncReply? = withContext(dispatchers.io) {
        if (demo.isActive() || !backend.mayCallBackend()) return@withContext null
        val write = step.write
        val result = try {
            if (write == null) api.sheetConnections() else {
                val (subject, period) = write.edit.key
                when (write) {
                    is SheetSyncAction.Upload -> api.putSheetConnection(
                        subject, period, write.ifMatch, PutSheetConnectionRequest(write.choice.toWire()),
                    )
                    is SheetSyncAction.DeleteRemote -> api.deleteSheetConnection(subject, period, write.ifMatch)
                }
            }
        } catch (error: BackendException.Http) {
            return@withContext if (write != null && error.status == 409) SheetSyncReply.Conflict else null
        } catch (_: BackendException) {
            return@withContext null
        }
        if (write != null && result.generation != write.edit.context.generation) return@withContext null
        SheetSyncReply.Snapshot(result.toSnapshot(step))
    }
}

private fun SheetConnections.toSnapshot(step: SheetSyncStep) = RemoteSheets(
    context = SheetSyncContext(step.owner, generation, step.session),
    revision = revision,
    entries = entries.associate { entry ->
        val choice = entry.toProjection()
        val value = if (choice.requiredTabs() != null) RemoteSheet.Live(choice) else RemoteSheet.Unsupported
        SheetSyncKey(entry.subjectId, entry.periodKey) to value
    },
    complete = true,
)

/** Local only: remember an upload withdrawn before its reply, without saving a second copy of the choice. */
internal fun SheetProjection.uploadFingerprint(): String =
    RecordbookStoreJson.encodeToString(PutSheetConnectionRequest(toWire())).encodeUtf8().sha256().hex()

private fun SheetProjection.toWire() = SheetConnection(
    format, sheetId, linkId, tabGid, keyColumn, SheetConnectionChoice.valueOf(choice.name),
    formula.toWire(), official?.toWire(),
)

private fun SheetConnectionEntry.toProjection() = SheetProjection(
    subjectId, periodKey, connection.sheetId, connection.linkId, connection.tabGid, connection.keyColumn,
    TotalChoice.valueOf(connection.choice.name), connection.formula.toDomain(), connection.official?.toDomain(),
    connection.format,
)

private fun ProjectedFormula.toWire() = SheetConnectionFormula(kind.name.lowercase(), node.toWire(), blanks?.name)

private fun SheetConnectionFormula.toDomain() = ProjectedFormula(
    ProjectedFormula.Kind.valueOf(kind.uppercase()), node.toDomain(), blanks?.let(BlankPolicy::valueOf),
)

private fun ProjectedNode.toWire(): SheetConnectionNode = when (this) {
    is ProjectedNode.Cell -> SheetConnectionNode("cell", gid, column, headerHash)
    is ProjectedNode.Number -> SheetConnectionNode("number", value = value)
    is ProjectedNode.Round -> SheetConnectionNode("round", args = listOf(arg.toWire()), digits = digits)
    is ProjectedNode.Apply -> SheetConnectionNode(op.name.lowercase(), args = args.map { it.toWire() })
}

private fun SheetConnectionNode.toDomain(): ProjectedNode = when (op) {
    "cell" -> ProjectedNode.Cell(requireNotNull(gid), requireNotNull(column), requireNotNull(headerHash))
    "number" -> ProjectedNode.Number(requireNotNull(value))
    "round" -> ProjectedNode.Round(requireNotNull(args).single().toDomain(), requireNotNull(digits))
    else -> ProjectedNode.Apply(SheetOp.valueOf(op.uppercase()), requireNotNull(args).map { it.toDomain() })
}
