package dev.alllexey.itmowidgets.feature.resources.presentation

import dev.alllexey.itmowidgets.core.resources.LinkAudience
import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.resources.domain.AudienceMatch
import dev.alllexey.itmowidgets.feature.resources.domain.LinkFit
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatchIssue
import dev.alllexey.itmowidgets.shared.feature.resources.ResourcesPlurals
import dev.alllexey.itmowidgets.shared.feature.resources.ResourcesStrings

/** One row of «Кто видит»: only me, one schedule flow of the viewer, or everybody. */
sealed interface LinkAudienceOption {
    val visibility: LinkVisibility
    val flowId: Long? get() = null

    data object Private : LinkAudienceOption {
        override val visibility = LinkVisibility.PRIVATE
    }

    data class Flow(val audience: LinkAudience) : LinkAudienceOption {
        override val visibility = LinkVisibility.FLOW
        override val flowId: Long get() = audience.flowId
    }

    data object All : LinkAudienceOption {
        override val visibility = LinkVisibility.ALL
    }
}

/** Why a field of the link form was not accepted; the view picks the text. */
enum class LinkFieldError {
    /** Only an https address with a host and without user info is a link. */
    URL_NOT_HTTPS,
    TITLE_TOO_LONG,
}

/** From this share on, nearly the whole group is in the sheet. */
private const val NEARLY_ALL_PERCENT = 90

/** The displayed share of the audience, independent of the sheet's fit and the suggested visibility. */
data class LinkCoverage(val text: UiText, val band: LinkCoverageBand)

enum class LinkCoverageBand { LOW, MODERATE, HIGH, VERY_HIGH }

data class LinkAudienceHint(
    val size: UiText?,
    val count: UiText?,
    val coverage: LinkCoverage?,
    val verdict: UiText?,
    val level: LinkFit,
    val suggested: Boolean,
)

data class LinkAudienceWarning(val text: UiText, val switchLabel: UiText?, val keepLabel: UiText)

data class LinkEditorUiState(
    val url: String = "",
    val category: LinkCategory? = null,
    val title: String = "",
    val visibility: LinkVisibility = LinkVisibility.PRIVATE,
    /** The chosen flow of a FLOW link; null otherwise. */
    val flowId: Long? = null,
    /** Only me, every flow of the viewer in the server's order, everybody; only me without the ITMO.Widgets connection. */
    val options: List<LinkAudienceOption> = listOf(LinkAudienceOption.Private),
    /** Links for everyone wait for review first. */
    val premoderation: Boolean = true,
    val urlError: LinkFieldError? = null,
    val titleError: LinkFieldError? = null,
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val editing: Boolean = false,
    val matches: List<AudienceMatch> = emptyList(),
    val keptAudience: Boolean = false,
    val checkingAudience: Boolean = false,
) {
    /** The link is on its way to the server or out of it; nothing else starts. */
    val busy: Boolean get() = saving || deleting
    val canSave: Boolean get() = url.isNotBlank() && category != null && !busy
    val selected: LinkAudienceOption get() = options.firstOrNull { it.visibility == visibility && it.flowId == flowId }
        ?: LinkAudienceOption.Private

    /** Why nothing was compared; a flow says it better than everybody, whose estimate may only lack students. */
    private val issue: LinkMatchIssue?
        get() = if (matches.any { it.matched != null }) null
        else matches.sortedBy { it.flowId == null }.firstNotNullOfOrNull { it.issue }

    val matchActionLabel: UiText?
        get() {
            if (busy || checkingAudience) return null
            return when (issue) {
                LinkMatchIssue.TIMEOUT, LinkMatchIssue.UNAVAILABLE -> UiText.Res(ResourcesStrings.links_match_retry)
                else -> null
            }
        }

    val sheetCaption: UiText?
        get() {
            if (checkingAudience) return UiText.Res(ResourcesStrings.links_match_checking)
            issue?.let { return it.explanation() }
            val people = matches.mapNotNull { it.sheetPeople }.distinct().singleOrNull() ?: return null
            return UiText.Res(ResourcesStrings.links_match_sheet_size, listOf(peopleText(people)))
        }

    private fun peopleText(count: Int) = UiText.Plural(ResourcesPlurals.links_match_people, count, listOf(count))

    fun hint(option: LinkAudienceOption): LinkAudienceHint? {
        if (option == LinkAudienceOption.Private) return null
        val result = matches.firstOrNull { it.flowId == option.flowId } ?: return null
        // Compare the people who would see the link with the sheet. A large lecture group can
        // include more students from the sheet but still be a worse fit than a small practice group.
        val total = result.audienceSize?.takeIf { it > 0 }
        val found = result.matched?.takeIf { total != null && it in 0..total }
        val count = if (found != null && total != null) {
            val key = if (option == LinkAudienceOption.All) ResourcesStrings.links_match_all_counts
                else ResourcesStrings.links_match_counts
            UiText.Res(key, listOf(found, total))
        } else null
        val percent = if (found != null && total != null) (found * 100L + total / 2) / total else null
        val coverage = if (percent != null && found != null && total != null) {
            val text = when {
                percent == 0L && found > 0 -> "<1%"
                percent == 100L && found < total -> ">99%"
                else -> "$percent%"
            }
            val band = when {
                percent >= NEARLY_ALL_PERCENT -> LinkCoverageBand.VERY_HIGH
                percent >= 70 -> LinkCoverageBand.HIGH
                percent >= 40 -> LinkCoverageBand.MODERATE
                else -> LinkCoverageBand.LOW
            }
            LinkCoverage(option.estimate(UiText.Dynamic(text)), band)
        } else null
        val size = total?.takeIf { count == null }?.let { option.estimate(peopleText(it)) }
        val verdict = when (result.level) {
            LinkFit.STRONG -> ResourcesStrings.links_match_strong
            // Nearly the whole group is in the sheet: only the other people in it keep the match from a full one.
            LinkFit.PARTIAL -> if (percent != null && percent >= NEARLY_ALL_PERCENT &&
                (result.sheetPeople ?: 0) > (found ?: 0)) {
                ResourcesStrings.links_match_wider
            } else ResourcesStrings.links_match_partial
            LinkFit.MISMATCH -> ResourcesStrings.links_match_mismatch
            LinkFit.UNKNOWN -> null
        }?.let { UiText.Res(it) } ?: result.issue?.takeIf { issue == null }?.let {
            // The flows are known from ISU, the rest of the subject only from the students of ITMO.Widgets.
            if (option == LinkAudienceOption.All && it == LinkMatchIssue.NO_AUDIENCE) {
                UiText.Res(ResourcesStrings.links_match_all_unknown)
            } else it.explanation()
        }
        if (size == null && count == null && verdict == null) return null
        return LinkAudienceHint(size, count, coverage, verdict, result.level, result.suggested)
    }

    private fun LinkAudienceOption.estimate(text: UiText): UiText =
        if (this == LinkAudienceOption.All) UiText.Res(ResourcesStrings.links_match_approx, listOf(text)) else text

    internal val suggestion: LinkAudienceOption?
        get() {
            val best = matches.singleOrNull { it.suggested } ?: return null
            return options.firstOrNull { it != LinkAudienceOption.Private && it.flowId == best.flowId && it != selected }
        }

    val warning: LinkAudienceWarning?
        get() {
            if (keptAudience || selected == LinkAudienceOption.Private) return null
            val picked = matches.firstOrNull { it.flowId == selected.flowId }
            val best = matches.singleOrNull { it.suggested }
            val target = suggestion
            val narrower = selected == LinkAudienceOption.All && target is LinkAudienceOption.Flow &&
                best?.level == LinkFit.STRONG
            if (!narrower && picked?.level != LinkFit.MISMATCH) return null
            val text = if (target is LinkAudienceOption.Flow) {
                val key = if (best?.tie == true) ResourcesStrings.links_match_tied else ResourcesStrings.links_match_better
                UiText.Res(key, listOf(target.audience.label))
            } else UiText.Res(ResourcesStrings.links_match_different)
            val action = when (target) {
                is LinkAudienceOption.Flow -> UiText.Res(ResourcesStrings.links_match_switch)
                LinkAudienceOption.All -> UiText.Res(ResourcesStrings.links_match_switch_all)
                else -> null
            }
            return LinkAudienceWarning(text, action, UiText.Res(ResourcesStrings.links_match_keep))
        }
}

private fun LinkMatchIssue.explanation() = UiText.Res(when (this) {
    LinkMatchIssue.TIMEOUT -> ResourcesStrings.links_match_timeout
    LinkMatchIssue.UNAVAILABLE -> ResourcesStrings.links_match_unavailable
    LinkMatchIssue.PRIVATE -> ResourcesStrings.links_match_private
    LinkMatchIssue.TOO_LARGE -> ResourcesStrings.links_match_too_large
    LinkMatchIssue.NOT_TABLE -> ResourcesStrings.links_match_not_table
    LinkMatchIssue.NO_PEOPLE -> ResourcesStrings.links_match_no_people
    LinkMatchIssue.TOO_FEW_PEOPLE -> ResourcesStrings.links_match_too_few
    LinkMatchIssue.NO_NAMES -> ResourcesStrings.links_match_no_names
    LinkMatchIssue.NO_AUDIENCE -> ResourcesStrings.links_match_no_audience
    LinkMatchIssue.RATE_LIMITED -> ResourcesStrings.links_match_rate_limited
})
