package dev.alllexey.itmowidgets.feature.resources.ui

import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.feature.resources.domain.AudienceMatch
import dev.alllexey.itmowidgets.feature.resources.domain.LinkFit
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatchIssue
import dev.alllexey.itmowidgets.feature.resources.presentation.LinkAudienceOption
import dev.alllexey.itmowidgets.feature.resources.presentation.LinkEditorUiState
import dev.alllexey.itmowidgets.feature.resources.presentation.LinkFieldError

/**
 * Synthetic editor states for the previews and host tests, built on [SubjectLinksSamples]: the states of the
 * references (a new link with its category guessed from the site and three nested flows, the own `own-scores` link,
 * no connection, an address that is not https) plus a title over the limit and a save in progress.
 */
object LinkEditorSamples {
    const val SHEET_URL = "https://docs.google.com/spreadsheets/d/1SyntheticSheetForVisualTests_0123456/edit"
    const val CHAT_URL = "https://t.me/synthetic_chat"

    /** Everybody first, then the viewer's flows down the tree, the author alone last, as the view model orders them. */
    val options: List<LinkAudienceOption> = listOf(LinkAudienceOption.All) +
        SubjectLinksSamples.snapshot.audiences.map(LinkAudienceOption::Flow) + LinkAudienceOption.Private

    val new = LinkEditorUiState(url = SHEET_URL, category = LinkCategory.SCORES, options = options)

    val matchAll = new.copy(
        visibility = LinkVisibility.ALL,
        matches = listOf(
            AudienceMatch(null, 180, 22, 21, LinkFit.MISMATCH),
            AudienceMatch(7101, 64, 22, 21, LinkFit.PARTIAL),
            AudienceMatch(7102, 23, 22, 20, LinkFit.STRONG, suggested = true),
            AudienceMatch(7103, 11, 22, 3, LinkFit.MISMATCH),
        ),
    )
    val matchFlow = matchAll.copy(visibility = LinkVisibility.FLOW, flowId = 7102)
    val matchScale = matchFlow.copy(
        matches = listOf(
            AudienceMatch(null, 200, 150, 70, LinkFit.PARTIAL),
            AudienceMatch(7101, 130, 150, 65, LinkFit.PARTIAL),
            AudienceMatch(7102, 80, 150, 64, LinkFit.PARTIAL, suggested = true),
            AudienceMatch(7103, 50, 150, 49, LinkFit.PARTIAL),
        ),
    )
    val matchFull = matchAll.copy(
        matches = listOf(
            AudienceMatch(null, 180, 150, 112, LinkFit.STRONG),
            AudienceMatch(7101, 64, 150, 64, LinkFit.PARTIAL, suggested = true),
            AudienceMatch(7102, 23, 150, 23, LinkFit.PARTIAL),
            AudienceMatch(7103, 11, 150, 11, LinkFit.PARTIAL),
        ),
    )
    val matchPrivate = matchScale.copy(visibility = LinkVisibility.PRIVATE, flowId = null)
    /** Too few students of other flows are known to estimate everybody. */
    val matchAllUnknown = matchFlow.copy(matches = matchFlow.matches.map {
        if (it.flowId == null) AudienceMatch(null, null, null, null, LinkFit.UNKNOWN, issue = LinkMatchIssue.NO_AUDIENCE) else it
    })
    val matchMismatch = matchFlow.copy(flowId = 7103)
    val matching = matchFlow.copy(matches = emptyList(), checkingAudience = true)
    val matchTimeout = matchFlow.copy(matches = matchFlow.matches.map {
        AudienceMatch(it.flowId, it.audienceSize, null, null, LinkFit.UNKNOWN, issue = LinkMatchIssue.TIMEOUT)
    })

    val edit: LinkEditorUiState = SubjectLinksSamples.snapshot.mine.first { it.id == "own-scores" }.let { link ->
        LinkEditorUiState(
            url = link.url,
            category = link.category,
            title = link.title.orEmpty(),
            visibility = link.visibility,
            flowId = link.flowId,
            options = options,
            editing = true,
        )
    }

    val offline = LinkEditorUiState(url = CHAT_URL, category = LinkCategory.CHAT)

    val urlError = LinkEditorUiState(
        url = "http://example.org/notes",
        category = LinkCategory.NOTES,
        options = options,
        urlError = LinkFieldError.URL_NOT_HTTPS,
    )

    /** Two of the longest titles: wrapped to the six lines the field allows, over the 120 characters it accepts. */
    val longTitle = LinkEditorUiState(
        url = "https://www.notion.so/synthetic",
        category = LinkCategory.NOTES,
        title = "${SubjectLinksSamples.LONG_TITLE}. ${SubjectLinksSamples.LONG_TITLE}",
        options = options,
        titleError = LinkFieldError.TITLE_TOO_LONG,
    )

    val saving = edit.copy(saving = true)

    val deleting = edit.copy(deleting = true)
}
