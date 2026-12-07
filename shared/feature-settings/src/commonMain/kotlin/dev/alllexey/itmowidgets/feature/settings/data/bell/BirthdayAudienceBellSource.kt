package dev.alllexey.itmowidgets.feature.settings.data.bell

import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.CustomServicesRepository
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.personInitials
import dev.alllexey.itmowidgets.feature.settings.domain.SettingsRepository
import dev.alllexey.itmowidgets.feature.settings.domain.SharingSettingsState
import dev.alllexey.itmowidgets.shared.feature.settings.SettingsStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * `Показывать друзьям день рождения?`: the one question of the birthday audience, in the bell while the owner has not
 * chosen it. Nobody sees a birthday before the owner answers (Backend keeps it unchosen), so the row leads to
 * `Кто видит` and goes away with the choice. Only with the connection, and only for an account whose id token has a
 * birthdate.
 */
class BirthdayAudienceBellSource(
    private val settings: SettingsRepository,
    private val services: CustomServicesRepository,
    private val currentUser: CurrentUserProvider,
) : BellSource {

    override fun observe(): Flow<List<BellItem>> = settings.observeSharingSettings().map { state ->
        val audiences = (state as? SharingSettingsState.Content)?.settings ?: return@map emptyList()
        if (audiences.birthdayVisibility != null) return@map emptyList()
        val user = currentUser.getCurrentUser()
        val birthday = user?.birthday ?: return@map emptyList()
        listOf(
            BellItem(
                id = ID,
                kind = BellKind.BIRTHDAY,
                at = null,
                title = UiText.Res(SettingsStrings.birthday_ask_title),
                text = UiText.Res(SettingsStrings.birthday_ask_text, listOf(birthday.dayMonth())),
                lead = user.name,
                pictureUrl = user.pictureUrl,
                target = EntryRoute(AppTab.HOME, overlay = AppRoutes.Settings(SERVICES_PAGE)),
                initials = user.initials(),
                leading = true,
            ),
        )
    }

    /** The audiences come from Backend; without the connection there is nothing to ask. */
    override suspend fun refresh(): AppResult<Unit> {
        if (services.isEnabled()) settings.refreshSharingSettings()
        return AppResult.Success(Unit)
    }

    private fun CurrentUser.initials(): String? = name?.let { personInitials(it, familyName, givenName) }

    companion object {
        const val ID = "birthday-audience"

        /** `SettingsPage.SERVICES`, `Сервер ITMO.Widgets`: a stable route argument, named here since data imports no presentation. */
        private const val SERVICES_PAGE = "SERVICES"
    }
}
