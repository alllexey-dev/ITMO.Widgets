package dev.alllexey.itmowidgets.feature.resources.domain

import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.url.StrictUri

/** Only shared sheets are eligible. Retain neither the pasted URL nor its query or fragment. */
@ConsistentCopyVisibility
data class SharedSheet private constructor(val sheetId: String, val flowIds: List<Long>) {
    override fun toString(): String = "SharedSheet(flows=${flowIds.size})"

    companion object {
        fun from(url: String, category: LinkCategory?, visibility: LinkVisibility, flowIds: List<Long>): SharedSheet? {
            if (visibility == LinkVisibility.PRIVATE || flowIds.isEmpty()) return null
            val sheet = when (category) {
                LinkCategory.SCORES -> GoogleSheetUrl.parse(url)
                LinkCategory.QUEUE -> GoogleSheetUrl.parseSheets(url)
                else -> null
            } ?: return null
            val uri = StrictUri.parse(url.trim()) ?: return null
            if (uri.rawUserInfo != null || uri.port != null && uri.port != 443 || sheet.spreadsheetId.length > 128) return null
            return SharedSheet(sheet.spreadsheetId, flowIds)
        }
    }
}

enum class LinkFit { STRONG, PARTIAL, MISMATCH, UNKNOWN }

/** Null flow is everyone on the subject. Null counts are withheld, not zero. */
data class AudienceMatch(
    val flowId: Long?,
    val audienceSize: Int?,
    val sheetPeople: Int?,
    val matched: Int?,
    val level: LinkFit,
    val suggested: Boolean = false,
    val tie: Boolean = false,
)

/** An empty response leaves the ordinary editor in place. Never use a preview to authorise publication. */
fun interface LinkMatcher {
    suspend fun preview(scope: ResourceScope, sheet: SharedSheet): List<AudienceMatch>
}
