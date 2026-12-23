package dev.alllexey.itmowidgets.feature.map.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.MapFixtures
import dev.alllexey.itmowidgets.feature.map.data.mirror.CampusMapApi
import dev.alllexey.itmowidgets.feature.map.data.mirror.CampusMapEndpoint
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

class CampusMapRepositoryImplTest {
    private val requests = mutableListOf<String>()
    private var online = true
    private var manifest = MapFixtures.MANIFEST
    private var files = MapFixtures.FILES

    private val engine = MockEngine { request ->
        val path = request.url.encodedPath.removePrefix("/map/app/v2/")
        requests += path
        when {
            !online -> respondError(HttpStatusCode.ServiceUnavailable)
            path == "manifest.json" -> respond(manifest)
            path in files -> respond(files.getValue(path))
            else -> respondError(HttpStatusCode.NotFound)
        }
    }
    private val fileSystem = FakeFileSystem()

    private fun TestScope.repository(): CampusMapRepositoryImpl {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return CampusMapRepositoryImpl(
            CampusMapApi(HttpClient(engine), CampusMapEndpoint("https://site.example/map/app/v2"), FakeDemoMode()),
            "/cache".toPath(),
            fileSystem,
            TIME,
            AppDispatchers(dispatcher, dispatcher, dispatcher),
        )
    }

    private fun <T> AppResult<T>.value(): T = assertIs<AppResult.Success<T>>(this).value

    @Test
    fun aPlanIsDownloadedOnceAndRead() = runTest {
        val repository = repository()

        val plan = repository.plan(13).value()
        repository.plan(13)

        assertEquals("door", plan.plan.entrance?.id)
        assertEquals(listOf(0, 3), plan.levels)
        assertEquals(59L, plan.plan.room("2403")?.isuRoomId)
        assertEquals(1, requests.count { it == "manifest.json" })
        assertEquals(requests.distinct(), requests)
    }

    @Test
    fun theStoredPlansServeOffline() = runTest {
        repository().plan(13)
        online = false

        val offline = repository()

        assertIs<AppResult.Success<*>>(offline.plan(13))
        assertEquals(listOf(13, 273), offline.catalog().value().buildings.map { it.id })
        assertEquals(AppResult.Failure(AppError.Network), offline.refresh())
    }

    @Test
    fun aStoredListServesAtOnceAndARefreshBringsTheNewOne() = runTest {
        repository().plan(13)
        val stored = fileSystem.list(FILES).size
        requests.clear()
        val repository = repository()

        assertEquals(listOf(13, 273), repository.catalog().value().buildings.map { it.id })
        assertEquals(emptyList(), requests)

        manifest = MapFixtures.manifest(listOf(MapFixtures.LOMO))
        assertTrue(repository.refresh().value())
        assertEquals(listOf(273), repository.catalog().value().buildings.map { it.id })
        assertTrue(fileSystem.list(FILES).size < stored, "the files of the withdrawn plan are deleted")
        // Once per process.
        assertFalse(repository.refresh().value())
        assertEquals(listOf("manifest.json"), requests)
    }

    @Test
    fun aRefreshWithTheSamePlansChangesNothing() = runTest {
        repository().plan(13)

        assertFalse(repository().refresh().value())
    }

    @Test
    fun aWithdrawnBuildingIsNotShown() = runTest {
        manifest = MapFixtures.manifest(listOf(MapFixtures.KRON, MapFixtures.LOMO), withdrawn = listOf("lomo"))
        val repository = repository()

        assertEquals(listOf(13), repository.catalog().value().buildings.map { it.id })
        assertEquals(AppResult.Failure(AppError.NotFound), repository.plan(273))
    }

    @Test
    fun aFileThatDoesNotMatchItsHashIsRejected() = runTest {
        files = MapFixtures.FILES.mapValues { (_, body) -> if (body == MapFixtures.KRON.plan) "[]" else body }

        assertEquals(AppResult.Failure(AppError.Network), repository().plan(13))
        assertFalse(fileSystem.exists(FILES / "${MapFixtures.sha(MapFixtures.KRON.plan)}.json"))
    }

    @Test
    fun aNewerFormatIsNotRead() = runTest {
        manifest = MapFixtures.manifest(listOf(MapFixtures.KRON), schema = 3)

        assertEquals(AppResult.Failure(AppError.Network), repository().catalog())
    }

    @Test
    fun noServerAndNoCopyIsANetworkError() = runTest {
        online = false

        assertEquals(AppResult.Failure(AppError.Network), repository().catalog())
    }

    @Test
    fun theTilesOfOlderVersionsAreDeleted() = runTest {
        val old = "/cache/campus_map/files".toPath()
        fileSystem.createDirectories(old)
        fileSystem.write(old / "a.mbtiles") { writeUtf8("tiles") }

        repository().catalog()

        assertFalse(fileSystem.exists("/cache/campus_map".toPath()))
    }

    @Test
    fun allRoomsAreReadWithoutTheGraphs() = runTest {
        val rooms = repository().allRooms().value()

        assertEquals(setOf(13, 273), rooms.keys)
        assertEquals(listOf("lomo-door", "1124"), rooms.getValue(273).map { it.id })
        assertTrue("files/${MapFixtures.sha(MapFixtures.LOMO.graph)}.json" !in requests)
    }

    private companion object {
        val FILES = "/cache/campus_plans/files".toPath()
        val TIME = object : AcademicTimeProvider {
            override val timeZone: TimeZone = TimeZone.UTC

            override fun today(): LocalDate = LocalDate(2026, 12, 15)

            override fun now(): Instant = Instant.parse("2026-12-15T09:00:00Z")
        }
    }
}
