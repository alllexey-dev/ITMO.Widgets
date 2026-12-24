package dev.alllexey.itmowidgets.feature.recap.presentation

import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.recap.domain.RecapRepository
import dev.alllexey.itmowidgets.feature.recap.navigation.RecapRoutes
import dev.alllexey.itmowidgets.shared.feature.recap.RecapStrings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The recap in Профиль while it is offered, also after its card on Сегодня was closed. */
class RecapProfileEntrySource(private val repository: RecapRepository) : ProfileEntrySource {

    override fun observe(): Flow<ProfileEntry?> = repository.observeOffered().distinctUntilChanged().map { offered ->
        if (!offered) return@map null
        ProfileEntry(
            id = "recap",
            icon = AppIcon.HISTORY,
            title = UiText.Res(RecapStrings.recap_title),
            status = null,
            route = RecapRoutes.Recap,
        )
    }
}
