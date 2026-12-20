package dev.alllexey.itmowidgets.feature.resources.presentation

import dev.alllexey.itmowidgets.core.resources.LinkAudience
import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.resources.domain.AudienceMatch
import dev.alllexey.itmowidgets.feature.resources.domain.LinkFit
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

data class LinkAudienceHint(
    val size: UiText?,
    val count: UiText?,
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
    val editing: Boolean = false,
    val matches: List<AudienceMatch> = emptyList(),
    val keptAudience: Boolean = false,
) {
    val canSave: Boolean get() = url.isNotBlank() && category != null && !saving
    val selected: LinkAudienceOption get() = options.firstOrNull { it.visibility == visibility && it.flowId == flowId }
        ?: LinkAudienceOption.Private

    val sheetCaption: UiText?
        get() {
            if (visibility == LinkVisibility.PRIVATE) return null
            val people = matches.mapNotNull { it.sheetPeople }.distinct().singleOrNull() ?: return null
            return UiText.Res(ResourcesStrings.links_match_sheet_size, listOf(peopleText(people)))
        }

    private fun peopleText(count: Int) = UiText.Plural(ResourcesPlurals.links_match_people, count, listOf(count))

    fun hint(option: LinkAudienceOption): LinkAudienceHint? {
        if (visibility == LinkVisibility.PRIVATE || option == LinkAudienceOption.Private) return null
        val result = matches.firstOrNull { it.flowId == option.flowId } ?: return null
        // Compare the people who would see the link with the sheet. A large lecture group can
        // include more students from the sheet but still be a worse fit than a small practice group.
        val count = if (result.matched != null && result.audienceSize != null) {
            val key = if (option == LinkAudienceOption.All) ResourcesStrings.links_match_all_counts
                else ResourcesStrings.links_match_counts
            UiText.Res(key, listOf(result.matched, result.audienceSize))
        } else null
        val size = result.audienceSize?.takeIf { count == null }?.let {
            val people = peopleText(it)
            if (option == LinkAudienceOption.All) UiText.Res(ResourcesStrings.links_match_approx, listOf(people))
            else people
        }
        val verdict = when (result.level) {
            LinkFit.STRONG -> ResourcesStrings.links_match_strong
            LinkFit.PARTIAL -> ResourcesStrings.links_match_partial
            LinkFit.MISMATCH -> ResourcesStrings.links_match_mismatch
            LinkFit.UNKNOWN -> null
        }?.let { UiText.Res(it) }
        if (size == null && count == null && verdict == null) return null
        return LinkAudienceHint(size, count, verdict, result.level, result.suggested)
    }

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
