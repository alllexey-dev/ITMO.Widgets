package dev.alllexey.itmowidgets.feature.settings.presentation.connection

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.feature.settings.domain.SharingVisibility

/**
 * «Сервер ITMO.Widgets» (DECISIONS.md): the one home of the connection to ITMO.Widgets. [loaded] turns true with the
 * first stored opt-in, so the switch never animates from a made-up default.
 */
data class ConnectionUiState(
    val loaded: Boolean = false,
    val connected: Boolean = false,
    /** False in the demo: the switch shows the demo's opt-in and changes nothing. */
    val changeable: Boolean = true,
    val privacy: ConnectionPrivacy = ConnectionPrivacy.OnlyYou,
    /** Null when the account cannot use the optional sheet sync. */
    val sheetSync: ConnectionSheetSync? = null,
)

/** Never display a made-up "off" after a failed read or an unanswered write. */
sealed interface ConnectionSheetSync {
    data object Loading : ConnectionSheetSync
    data object Failed : ConnectionSheetSync
    data class Ready(
        val enabled: Boolean,
        val confirming: Boolean = false,
        val saving: Boolean = false,
    ) : ConnectionSheetSync
}

/** «Кто видит»: only the owner while not connected, else the audiences Backend keeps. */
sealed interface ConnectionPrivacy {
    data object OnlyYou : ConnectionPrivacy
    data object Loading : ConnectionPrivacy
    data object Failed : ConnectionPrivacy

    /** [updating] while a choice is being saved; the menus stay closed until the answer. */
    data class Audiences(
        val schedule: SharingVisibility,
        val sport: SharingVisibility,
        val friends: SharingVisibility,
        /** FRIENDS or NOBODY; null while the owner has not chosen: nobody sees it, and the row says `Не выбрано`. */
        val birthday: SharingVisibility? = null,
        val updating: Boolean = false,
    ) : ConnectionPrivacy
}

/** One privacy choice of «Кто видит». */
enum class PrivacyTopic {
    SCHEDULE,
    SPORT,
    FRIENDS,
    BIRTHDAY;

    /** The audiences the topic offers, in the menu's order: a birthday is never for everyone. */
    val options: List<SharingVisibility>
        get() = if (this == BIRTHDAY) listOf(SharingVisibility.FRIENDS, SharingVisibility.NOBODY) else SharingVisibility.entries
}

sealed interface ConnectionEvent {
    data class ShowError(val error: AppError) : ConnectionEvent

    /** The account deletion screen (`AppRoutes.AccountDeletion`). */
    data object OpenAccountDeletion : ConnectionEvent
}
