package dev.alllexey.itmowidgets.feature.recap.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.debug.DebugBuild
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.recap.data.backend.BackendRecapSource
import dev.alllexey.itmowidgets.feature.recap.data.demo.DemoRecap
import dev.alllexey.itmowidgets.feature.recap.data.page.RecapPageBuilder
import dev.alllexey.itmowidgets.feature.recap.domain.RecapPage
import dev.alllexey.itmowidgets.feature.recap.domain.RecapRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/**
 * The recap of the signed-in student: Backend says whether it is offered ([BackendRecapSource]), [RecapPageBuilder]
 * collects the year. The demo session is always offered the year of an invented student ([DemoRecap]) and asks nobody.
 */
internal class YearRecapRepository internal constructor(
    private val demo: DemoMode,
    private val build: DebugBuild,
    private val backend: BackendRecapSource,
    private val years: RecapPageBuilder,
    private val dispatchers: AppDispatchers,
) : RecapRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeOffered(): Flow<Boolean> =
        demo.observeActive().flatMapLatest { if (it) flowOf(true) else backend.observeShown() }.distinctUntilChanged()

    override suspend fun prepare() {
        page()
    }

    override suspend fun page(): AppResult<RecapPage> {
        if (demo.isActive()) return AppResult.Success(RecapPage(RecapAddress.of(build), DemoRecap.year))
        val year = when (val answer = years.build()) {
            is AppResult.Success -> answer.value
            is AppResult.Failure -> return answer
        }
        if (year.data.isEmpty) {
            // With a gap the rest may still come; without one there is no year to show.
            if (year.whole) backend.hideEmpty()
            return AppResult.Failure(if (year.whole) AppError.NotFound else AppError.Unknown())
        }
        return AppResult.Success(RecapPage(RecapAddress.of(build), withContext(dispatchers.default) { year.data.toJson() }))
    }
}
