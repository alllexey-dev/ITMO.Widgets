package dev.alllexey.itmowidgets.feature.web.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.ItmoCard
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.kit.SmallButton
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.kit.ink
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites
import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesUiState
import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesViewModel
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_key
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import org.jetbrains.compose.resources.painterResource

/** What `Сервисы ИТМО` asks its host: the cards and the rows name no route, the host maps each site. */
data class ItmoServicesActions(
    val onBack: () -> Unit = {},
    /** The ITMO.ID sign-in that leaves the browser its session. */
    val onSignIn: () -> Unit = {},
    val onOpenSite: (ItmoSite) -> Unit = {},
    /** The sheet `Учётная запись ВТ`: the login and the password of se.ifmo.ru and helios. */
    val onOpenSeAccount: () -> Unit = {},
)

/** Tags for host tests. */
object ItmoServicesTestTags {
    const val ROOT = "itmo_services"
    const val SIGN_IN = "itmo_services_sign_in"
    const val SIGN_IN_ACTION = "itmo_services_sign_in_action"
    fun card(site: ItmoSite) = "itmo_services_card_${site.id}"
    fun row(site: ItmoSite) = "itmo_services_site_${site.id}"
    const val SE_ACCOUNT = "itmo_services_se_account"
}

/** `Сервисы ИТМО` over its ViewModel; every return to the screen looks for the ITMO.ID session again. */
@Composable
fun ItmoServicesRoute(viewModel: ItmoServicesViewModel, actions: ItmoServicesActions, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    ItmoServicesScreen(state, actions, modifier)
}

/**
 * `Сервисы ИТМО`, pushed from Профиль (docs/features/itmo-web.md): the sign-in notice while the phone has no ITMO.ID
 * session, My ITMO and ISU as two cards side by side, the other sites as one group under `Ещё` (`state.more`). For
 * a student of the VT department's faculty the group ends with its sites, and the row `Учётная запись ВТ`
 * (docs/features/se-account.md) follows the site it belongs to, `se.ifmo.ru`.
 */
@Composable
fun ItmoServicesScreen(state: ItmoServicesUiState, actions: ItmoServicesActions, modifier: Modifier = Modifier) {
    ItmoDetailScreen(
        title = text(AccountStrings.itmo_services_title),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag(ItmoServicesTestTags.ROOT),
            contentPadding = PaddingValues(
                start = ItmoTheme.spacing.screenMargin,
                end = ItmoTheme.spacing.screenMargin,
                top = ItmoTheme.spacing.related,
                bottom = ItmoTheme.spacing.section,
            ),
            verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
        ) {
            // One item: the session is read after the first frame, and a notice added as an item of its own above
            // the first visible one would stay scrolled off the top.
            item(key = "top") {
                Column(verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content)) {
                    if (state.signInNeeded) SignInNotice(actions.onSignIn)
                    Row(
                        Modifier.height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.content),
                    ) {
                        ItmoSites.cards.forEach { site ->
                            SiteCard(site, Modifier.weight(1f).fillMaxHeight()) { actions.onOpenSite(site) }
                        }
                    }
                }
            }
            item(key = "more_header") { SectionHeader(text(AccountStrings.itmo_services_more)) }
            item(key = "more") {
                ListGroup {
                    state.more.forEach { site ->
                        item {
                            ListRow(
                                text(site.titleKey),
                                Modifier.testTag(ItmoServicesTestTags.row(site)),
                                subtitle = site.subtitleKey?.let { text(it) },
                                icon = painterResource(site.icon.drawable),
                                iconTone = Tone.Neutral,
                                chevron = true,
                                onClick = { actions.onOpenSite(site) },
                            )
                        }
                        if (site == ItmoSite.SE) item { SeAccountRow(actions.onOpenSeAccount) }
                    }
                }
            }
        }
    }
}

/** Not a site: the sheet with the login and the password the site `se.ifmo.ru` shows on its `/passwd` page. */
@Composable
private fun SeAccountRow(onClick: () -> Unit) {
    ListRow(
        text(AccountStrings.se_account_title),
        Modifier.testTag(ItmoServicesTestTags.SE_ACCOUNT),
        subtitle = text(AccountStrings.se_account_subtitle),
        icon = painterResource(Res.drawable.ic_key),
        iconTone = Tone.Neutral,
        chevron = true,
        onClick = onClick,
    )
}

@Composable
private fun SignInNotice(onSignIn: () -> Unit) {
    ItmoCard(Modifier.testTag(ItmoServicesTestTags.SIGN_IN), tone = Tone.Warning, wash = true) {
        Text(text(AccountStrings.itmo_services_sign_in_title), style = ItmoTheme.typography.titleSmall)
        Text(
            text(AccountStrings.itmo_services_sign_in_text),
            style = ItmoTheme.typography.bodyMedium,
            color = ItmoTheme.colorScheme.onSurfaceVariant,
        )
        SmallButton(
            text(CoreStrings.auth_login_itmo_id),
            onSignIn,
            Modifier.testTag(ItmoServicesTestTags.SIGN_IN_ACTION),
        )
    }
}

@Composable
private fun SiteCard(site: ItmoSite, modifier: Modifier, onClick: () -> Unit) {
    val tone = if (site == ItmoSite.ISU) Tone.Tertiary else Tone.Primary
    ItmoCard(modifier.testTag(ItmoServicesTestTags.card(site)), tone = tone, wash = true, onClick = onClick) {
        Icon(
            painterResource(site.icon.drawable),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterHorizontally).size(ItmoTheme.spacing.touchTarget),
            tint = tone.ink(),
        )
        Text(
            text(site.titleKey),
            modifier = Modifier.align(Alignment.CenterHorizontally),
            style = ItmoTheme.emphasizedTypography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
