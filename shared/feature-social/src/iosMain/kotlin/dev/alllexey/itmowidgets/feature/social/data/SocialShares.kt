package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmowidgets.core.navigation.ShareLinkFactory
import dev.alllexey.itmowidgets.core.platform.PlatformActions
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.UiTextResolver
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.social.SocialStrings

/**
 * Shares profiles and invitations from the social screens and the Me tab through the system share sheet
 * ([PlatformActions]). [texts] resolves the catalog texts.
 * Called on the main thread; false when no sheet could be shown.
 */
class SocialShares(
    private val actions: PlatformActions,
    private val links: ShareLinkFactory,
    private val texts: UiTextResolver,
) {

    suspend fun profile(name: String, isu: Int): Boolean = actions.shareText(
        text(CoreStrings.share_profile_title),
        text(CoreStrings.share_profile_text, name, links.profile(isu)),
    )

    suspend fun invitation(): Boolean = actions.shareText(
        text(SocialStrings.user_search_invite_chooser),
        text(SocialStrings.user_search_invite_text, ShareLinkFactory.INVITATION_URL),
    )

    private suspend fun text(key: String, vararg arguments: Any): String =
        texts.resolve(UiText.Res(key, arguments.toList()))
}
