package dev.alllexey.itmowidgets.feature.web.presentation

import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites

/**
 * What `Сервисы ИТМО` shows besides the two cards: [signInNeeded] while the phone holds no ITMO.ID session for the
 * browser (a refresh-token sign-in, an expired session), so every site would ask for the password itself;
 * [vtStudent] for a student of the faculty ФПИиКТ (`ItmoSites.isVtStudent`), who also gets the VT department's
 * sites and the row `Учётная запись ВТ`. Until the user's groups are known it is false.
 */
data class ItmoServicesUiState(val signInNeeded: Boolean = false, val vtStudent: Boolean = false) {
    /** The rows under `Ещё`, in order. */
    val more: List<ItmoSite> get() = ItmoSites.more(vtStudent)
}
