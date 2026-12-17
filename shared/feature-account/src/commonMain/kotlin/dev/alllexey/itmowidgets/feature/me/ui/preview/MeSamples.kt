package dev.alllexey.itmowidgets.feature.me.ui.preview

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.connections.DevicesSummary
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.me.presentation.MeContacts
import dev.alllexey.itmowidgets.feature.me.presentation.MeFriendsSummary
import dev.alllexey.itmowidgets.feature.me.presentation.MeHeader
import dev.alllexey.itmowidgets.feature.me.presentation.MeUiState
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings

/**
 * Мария's Профиль (the design lab's synthetic data) at the lab's axes, for the Android previews and the iOS snapshot
 * tests: the connection on or off, incoming requests or none, the contacts she lists, the features' rows, and a long
 * name.
 */
object MeSamples {
    private const val ISU = 284731
    private const val NAME = "Александрова Мария"
    private const val LONG_NAME = "Константинопольская-Преображенская Александра"

    private fun header(name: String) = MeHeader(
        name = UiText.Dynamic(name),
        initials = "АМ",
        group = UiText.Res(AccountStrings.me_group_format, listOf("M3205", 2, "ФИТиП")),
        isu = ISU,
    )

    /** [connection] `on` or `off`, [requests] `yes` or `no`. The directory lists Telegram, a mail and VK. */
    fun state(connection: String = "on", requests: String = "yes"): MeUiState = MeUiState(
        header = header(NAME),
        contacts = MeContacts(listOf(PersonContactKind.TELEGRAM, PersonContactKind.EMAIL, PersonContactKind.VK)),
        devices = DevicesSummary(count = 3, warning = null),
        friends = when {
            connection == "off" -> MeFriendsSummary.Disabled
            requests == "yes" -> MeFriendsSummary.Content(friends = 3, incomingRequests = 1)
            else -> MeFriendsSummary.Content(friends = 3, incomingRequests = 0)
        },
    )

    val loading: MeUiState = MeUiState(header = header(NAME), friends = MeFriendsSummary.Loading)

    /**
     * The rows features add after the map: `Общежитие` with its stage at the end, `Стипендия` and `Оплата обучения`
     * with none.
     */
    val university: MeUiState = state(requests = "no").copy(
        entries = listOf(
            ProfileEntry("dormitory", AppIcon.APARTMENT, UiText.Dynamic("Общежитие"), UiText.Dynamic("Заселён"), AppRoutes.Dormitory),
            ProfileEntry("scholarship", AppIcon.ACCOUNT_BALANCE, UiText.Dynamic("Стипендия"), null, AppRoutes.Scholarship),
            ProfileEntry("tuition", AppIcon.PAYMENTS, UiText.Dynamic("Оплата обучения"), null, AppRoutes.Tuition),
        ),
    )

    /** A long name, and a directory that lists no contact: the row offers `Добавить`. */
    val longName: MeUiState = state(requests = "no").copy(
        header = header(LONG_NAME).copy(initials = "КА"),
        contacts = MeContacts(emptyList()),
    )

    /** Everything at once, for the narrow screen with a large font: requests, the features' rows, a device warning. */
    val full: MeUiState = university.copy(
        friends = MeFriendsSummary.Content(friends = 12, incomingRequests = 1),
        devices = DevicesSummary(count = 3, warning = UiText.Res(AccountStrings.devices_summary_closed, listOf("Claude"))),
    )
}
