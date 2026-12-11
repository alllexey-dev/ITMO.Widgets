package dev.alllexey.itmowidgets.feature.seaccount.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.SeWebClient
import dev.alllexey.itmowidgets.core.network.isCausedByNetworkFailure
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountRepository
import kotlinx.coroutines.withContext

/**
 * The account of the VT department's services from `se.ifmo.ru/passwd` through the on-device [SeWebClient]: one
 * sign-in with the phone's ITMO.ID cookies and one page per [load], kept nowhere, so sign-out has nothing to delete.
 * The demo session answers [DemoSeAccount] and never reaches se.ifmo.ru.
 */
class SeAccountRepositoryImpl(
    private val se: SeWebClient,
    private val users: CurrentUserProvider,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : SeAccountRepository {

    override suspend fun load(): AppResult<SeAccountAccess> {
        if (demo.isActive()) return AppResult.Success(SeAccountAccess.Ready(DemoSeAccount.CREDENTIALS))
        return appResultOf(::errorOf) {
            withContext(dispatchers.io) {
                val owner = users.getCurrentUser()?.isu
                se.passwdPage()?.let { SePasswdPage.parse(it, owner) } ?: SeAccountAccess.SignInRequired
            }
        }
    }

    private fun errorOf(failure: Exception): AppError =
        if (failure.isCausedByNetworkFailure()) AppError.Network else AppError.Unknown()
}
