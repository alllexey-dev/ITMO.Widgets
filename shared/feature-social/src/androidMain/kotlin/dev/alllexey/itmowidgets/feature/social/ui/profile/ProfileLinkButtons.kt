package dev.alllexey.itmowidgets.feature.social.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.IconTileButton
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.social.presentation.ProfileLink
import dev.alllexey.itmowidgets.feature.social.ui.text
import dev.alllexey.itmowidgets.shared.feature.social.SocialStrings
import org.jetbrains.compose.resources.painterResource

/**
 * The person's links as a centred row of icons in tonal tiles, without captions: the pages of the university
 * services (`My ITMO`, `ИСУ`) first, then a contact each. A tap hands the link to [onOpen]; a long press on a
 * contact hands the value it shows to [onCopy]. Each icon is a 48 dp target named for a screen reader by the link's
 * spoken label. The row wraps when the links do not fit one line. Nothing without [links]. It knows nothing of the
 * card around it, so it can move.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileLinkButtons(
    links: List<ProfileLink>,
    onOpen: (ProfileLink) -> Unit,
    onCopy: (value: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (links.isEmpty()) return
    val copyLabel = text(SocialStrings.person_contact_copy)
    FlowRow(
        modifier.fillMaxWidth().testTag(ProfileLinkTestTags.ROW),
        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related, Alignment.CenterHorizontally),
    ) {
        links.forEach { link ->
            val value = link.copyValue
            IconTileButton(
                painterResource(link.icon.drawable),
                link.spokenLabel.asString(),
                onClick = { onOpen(link) },
                modifier = Modifier.testTag(ProfileLinkTestTags.button(link)),
                onLongClick = value?.let { { onCopy(it) } },
                onLongClickLabel = copyLabel.takeIf { value != null },
            )
        }
    }
}

/** Test tags of [ProfileLinkButtons]. */
object ProfileLinkTestTags {
    const val ROW = "user_profile_services"

    /** `user_profile_service_my_itmo`, `user_profile_service_isu`; a contact is `user_profile_link_<icon id>`. */
    fun button(link: ProfileLink): String =
        link.service?.let { "user_profile_service_${it.id}" } ?: "user_profile_link_${link.icon.id}"
}
