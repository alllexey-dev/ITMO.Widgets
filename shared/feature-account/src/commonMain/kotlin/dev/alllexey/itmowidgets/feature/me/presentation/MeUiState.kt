package dev.alllexey.itmowidgets.feature.me.presentation

import dev.alllexey.itmowidgets.core.connections.DevicesSummary
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings

/** What the friends row can say before or after Backend answered. */
sealed interface MeFriendsSummary {
    /** No connection to ITMO.Widgets: the friends row says so and offers `Подключить`. */
    data object Disabled : MeFriendsSummary
    data object Loading : MeFriendsSummary
    data object Error : MeFriendsSummary
    data class Content(val friends: Int, val incomingRequests: Int) : MeFriendsSummary
}

/**
 * The hub's identity card: the name (the placeholder until either source knows it), the avatar letters from
 * ITMO.ID's name parts, the study group line (the id token's group, else Backend's) and the ISU, which [shareable]
 * and [card] need.
 */
data class MeHeader(
    val name: UiText = UiText.Res(AccountStrings.me_unknown_user),
    val initials: String? = null,
    val pictureUrl: String? = null,
    val group: UiText? = null,
    val isu: Int? = null,
) {
    val shareable: Boolean get() = isu != null && isu > 0

    /** The user's own person card, which a tap on the header opens; null while the ISU is unknown, and then no tap. */
    val card: AppRoute? get() = isu?.takeIf { it > 0 }?.let { AppRoutes.UserProfile(it) }
}

/**
 * The `Мои контакты` row under the header: which kinds of contacts the user lists in the My ITMO directory, as
 * small marks, and the way to the screen that edits them in ISU. [kinds] is null until the directory answered (and after
 * a failed read): the row then shows no marks and offers `Изменить`.
 */
data class MeContacts(val kinds: List<PersonContactKind>? = null) {
    /** One mark per kind, in the directory's order. */
    val icons: List<AppIcon> get() = kinds.orEmpty().map { it.icon }.distinct()

    /** `Добавить` only once the directory said the user lists nothing. */
    val action: UiText
        get() = UiText.Res(if (kinds?.isEmpty() == true) AccountStrings.me_contacts_add else AccountStrings.me_contacts_edit)

    /** `Мои контакты`, where the contacts are read from ISU and changed there (docs/features/my-contacts.md). */
    val route: AppRoute get() = AppRoutes.MyContacts
}

private val PersonContactKind.icon: AppIcon
    get() = when (this) {
        PersonContactKind.EMAIL -> AppIcon.MAIL
        PersonContactKind.PHONE -> AppIcon.CALL
        PersonContactKind.TELEGRAM -> AppIcon.BRAND_TELEGRAM
        PersonContactKind.VK -> AppIcon.BRAND_VK
        PersonContactKind.OTHER -> AppIcon.LINK
    }

/**
 * The two services the `Сервисы ИТМО` row opens without the hub. They repeat `ItmoSite` (feature `web`) by hand,
 * since features do not import each other; `MeServiceTest` holds the two together. [route] of ISU is the app's own
 * `ИСУ` screen, as in the hub.
 */
enum class MeService(val icon: AppIcon, val titleKey: String, val route: AppRoute) {
    MY_ITMO(AppIcon.BRAND_MY_ITMO, AccountStrings.itmo_site_my_itmo, AppRoutes.ItmoWeb()),
    ISU(AppIcon.BRAND_ITMO, AccountStrings.itmo_site_isu, AppRoutes.Isu);

    val title: UiText get() = UiText.Res(titleKey)
}

/**
 * The Профиль tab (docs/features/me.md): the header with the contacts row, the people and university rows, the app
 * rows and the sign-out. Every text is built here, so the Compose and SwiftUI views only lay it out.
 */
data class MeUiState(
    val header: MeHeader = MeHeader(),
    val contacts: MeContacts = MeContacts(),
    val friends: MeFriendsSummary = MeFriendsSummary.Loading,
    val signOutInProgress: Boolean = false,
    /** The «Устройства» row: its count and a client's sign-in that needs the user. */
    val devices: DevicesSummary = DevicesSummary(count = null, warning = null),
    /** The rows features add (`Общежитие`), ordered by id, after the map. */
    val entries: List<ProfileEntry> = emptyList(),
) {
    /** The end of the friends row: how many friends there are, or that they did not load; null with nothing to say. */
    val friendsStatus: UiText?
        get() = when (friends) {
            MeFriendsSummary.Error -> UiText.Res(AccountStrings.me_friends_error)
            is MeFriendsSummary.Content -> friends.friends.takeIf { it > 0 }?.let { UiText.Dynamic(it.toString()) }
            MeFriendsSummary.Loading, MeFriendsSummary.Disabled -> null
        }

    /** The badge on the friends row: incoming requests. */
    val incomingRequests: Int get() = (friends as? MeFriendsSummary.Content)?.incomingRequests ?: 0

    /** Without the connection the friends row offers `Подключить` in place of the way to the friends. */
    val friendsNeedServer: Boolean get() = friends == MeFriendsSummary.Disabled
}
