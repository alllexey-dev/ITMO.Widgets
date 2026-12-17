package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipRepository
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * `Стипендия` in Профиль: shown while the stored answer has a Выплата or an assigned scholarship, hidden for a student
 * with neither and before any answer. Like `Оплата обучения` it has no status at its end: amounts show only on the
 * screen, never on Профиль for anyone looking over the student's shoulder. A Профиль that finds no answer or one older
 * than [REFRESH_AFTER] asks my.itmo again, so the row shows on its own; a failure leaves the stored answer as it is.
 */
class ScholarshipProfileEntrySource(
    private val repository: ScholarshipRepository,
    private val clock: Clock,
) : ProfileEntrySource {

    override fun observe(): Flow<ProfileEntry?> = channelFlow {
        launch { if (isOld(repository.observe().first())) repository.refresh() }
        repository.observe().map(::entry).collect { send(it) }
    }.distinctUntilChanged()

    private fun isOld(answer: ScholarshipAnswer?): Boolean = answer == null || clock.now() - answer.fetchedAt >= REFRESH_AFTER

    private fun entry(answer: ScholarshipAnswer?): ProfileEntry? {
        if (answer == null || !answer.hasAnything) return null
        return ProfileEntry(
            id = ID,
            icon = AppIcon.ACCOUNT_BALANCE,
            title = UiText.Res(FinancesStrings.scholarship_title),
            status = null,
            route = AppRoutes.Scholarship,
        )
    }

    private companion object {
        const val ID = "scholarship"
        val REFRESH_AFTER = 3.hours
    }
}
