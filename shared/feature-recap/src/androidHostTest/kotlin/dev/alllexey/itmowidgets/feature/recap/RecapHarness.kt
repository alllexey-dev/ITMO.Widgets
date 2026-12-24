package dev.alllexey.itmowidgets.feature.recap

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.recap.data.RecapFileCache
import dev.alllexey.itmowidgets.feature.recap.domain.RecapPage
import dev.alllexey.itmowidgets.feature.recap.domain.RecapRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** The recap over a page of its own and files in memory. */
class RecapHarness(private val dispatcher: TestDispatcher) {

    val fileSystem = FakeFileSystem()
    val directory = "/cache/recap".toPath()
    val dispatchers = AppDispatchers(io = dispatcher, default = dispatcher, main = dispatcher)
    val repository = FakeRecapRepository()

    fun files(scope: TestScope): RecapFileCache = RecapFileCache(directory, fileSystem, dispatchers, scope.backgroundScope)

    /** The name of the only file in the cache; null for none. */
    fun fileName(): String? = fileSystem.listOrNull(directory)?.singleOrNull()?.name
}

class FakeRecapRepository(offered: Boolean = true) : RecapRepository {

    val offered = MutableStateFlow(offered)
    var prepared = 0
    var answer: AppResult<RecapPage> = AppResult.Success(RecapPage(URL, YEAR))

    override fun observeOffered(): Flow<Boolean> = offered

    override suspend fun prepare() {
        prepared++
    }

    override suspend fun page(): AppResult<RecapPage> = answer

    companion object {
        const val URL = "https://recap.example/2026/"
        const val YEAR = """{"student":{"people":3},"all":null}"""
    }
}
