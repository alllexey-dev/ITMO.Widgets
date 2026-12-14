package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * `Заявки и справки` in Профиль: always shown, since every student can file a request; `2 в работе` at its end while
 * the stored answer has requests not known to be final, nothing otherwise and before the first answer. A Профиль that
 * finds no answer or one older than [REFRESH_AFTER] asks my.itmo again; a failure leaves the stored answer as it is.
 */
class RequestsProfileEntrySource(
    private val repository: RequestsRepository,
    private val clock: Clock,
) : ProfileEntrySource {

    override fun observe(): Flow<ProfileEntry?> = channelFlow {
        launch { if (isOld(repository.observe().first())) repository.refresh() }
        repository.observe().map(::entry).collect { send(it) }
    }.distinctUntilChanged()

    private fun isOld(answer: RequestsAnswer?): Boolean = answer == null || clock.now() - answer.fetchedAt >= REFRESH_AFTER

    private fun entry(answer: RequestsAnswer?) = ProfileEntry(
        id = ID,
        icon = AppIcon.ASSIGNMENT,
        title = UiText.Res(RequestsStrings.requests_title),
        status = answer?.let { RequestsPresenter.openText(it.openCount) },
        route = AppRoutes.Requests,
    )

    private companion object {
        const val ID = "requests"
        val REFRESH_AFTER = 3.hours
    }
}
