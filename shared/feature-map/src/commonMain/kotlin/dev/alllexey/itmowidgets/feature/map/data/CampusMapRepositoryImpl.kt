package dev.alllexey.itmowidgets.feature.map.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.data.mirror.CampusMapApi
import dev.alllexey.itmowidgets.feature.map.data.mirror.MirrorException
import dev.alllexey.itmowidgets.feature.map.data.plan.PlanFile
import dev.alllexey.itmowidgets.feature.map.data.plan.PlanManifest
import dev.alllexey.itmowidgets.feature.map.data.plan.PlanReader
import dev.alllexey.itmowidgets.feature.map.domain.CampusMapRepository
import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapCatalog
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * The published plans on the device, under `cache/campus_plans`: the last manifest and the files it names, each
 * checked against its sha256. A stored manifest serves at once, so the map opens without waiting for the network;
 * [refresh] asks for a newer one once per process. Files are immutable, so a stored file is never fetched again, and
 * the files of older manifests are deleted. Map data is the same for everyone: nothing here belongs to the session.
 */
class CampusMapRepositoryImpl internal constructor(
    private val api: CampusMapApi,
    private val cache: Path,
    private val fileSystem: FileSystem,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
) : CampusMapRepository {

    constructor(api: CampusMapApi, directories: AppDirectories, time: AcademicTimeProvider, dispatchers: AppDispatchers) :
        this(api, directories.cache, MapFileSystem, time, dispatchers)

    private val root = cache / DIRECTORY
    private val lock = Mutex()
    private var manifest: PlanManifest? = null
    private var fresh = false
    private val plans = HashMap<String, LoadedPlan>()

    override suspend fun catalog(): AppResult<MapCatalog> = load { MapCatalog(manifest().shown.map { it.toModel() }) }

    override suspend fun refresh(): AppResult<Boolean> = load {
        if (lock.withLock { fresh }) return@load false
        val before = manifest().shown.map { it.key }
        if (!lock.withLock { fresh }) fetch() ?: throw MirrorException(null)
        manifest().shown.map { it.key } != before
    }

    override suspend fun plan(buildingId: Int): AppResult<LoadedPlan> = load {
        try {
            read(manifest(), buildingId)
        } catch (error: MirrorException) {
            // The stored list may name files the server no longer has.
            if (error.status != 404 || lock.withLock { fresh }) throw error
            read(fetch() ?: throw error, buildingId)
        }
    }

    private suspend fun read(manifest: PlanManifest, buildingId: Int): LoadedPlan {
        val entry = manifest.shown.firstOrNull { it.toModel().id == buildingId } ?: throw MirrorException(404)
        lock.withLock { plans[entry.key] }?.let { return it }
        val (plan, objects, types, graph) = texts(entry.files.all)
        return withContext(dispatchers.default) {
            PlanReader.plan(entry.toModel(), entry.key, PlanReader.objects(plan, objects, types, time.now()), types, graph)
        }.also { lock.withLock { plans[entry.key] = it } }
    }

    override suspend fun allRooms(): AppResult<Map<Int, List<MapRoom>>> = load {
        manifest().shown.associate { entry ->
            val building = entry.toModel()
            val loaded = lock.withLock { plans[entry.key] }
            building.id to (loaded?.rooms ?: run {
                val (plan, objects, types) = texts(listOf(entry.files.plan, entry.files.objects, entry.files.types))
                withContext(dispatchers.default) { PlanReader.rooms(building, PlanReader.objects(plan, objects, types, time.now()), types) }
            })
        }
    }

    /** The contents of [files], the missing ones downloaded side by side. */
    private suspend fun texts(files: List<PlanFile>): List<String> = coroutineScope {
        files.map { async { read(stored(it)) } }.map { it.await() }
    }

    private suspend fun <T> load(block: suspend () -> T): AppResult<T> = try {
        AppResult.Success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: MirrorException) {
        AppResult.Failure(if (error.status == 404) AppError.NotFound else AppError.Network)
    } catch (error: IOException) {
        AppResult.Failure(AppError.Unknown(error))
    } catch (error: SerializationException) {
        AppResult.Failure(AppError.Unknown(error))
    } catch (error: IllegalArgumentException) {
        AppResult.Failure(AppError.Unknown(error))
    }

    /** The manifest known so far, the stored one first; without any it is fetched. */
    private suspend fun manifest(): PlanManifest {
        lock.withLock { manifest }?.let { return it }
        val stored = withContext(dispatchers.io) { storedManifest() }
        if (stored != null) return lock.withLock { manifest ?: stored.also { manifest = it } }
        return fetch() ?: throw MirrorException(null)
    }

    /** Asks the server for the manifest; null when it cannot be reached or answers with something else. */
    private suspend fun fetch(): PlanManifest? {
        val (text, parsed) = try {
            api.manifest().let { it to PlanManifest.decode(it) }
        } catch (error: MirrorException) {
            return null
        } catch (error: SerializationException) {
            return null
        }
        if (parsed.schema != PlanManifest.SCHEMA) return null
        return lock.withLock {
            withContext(dispatchers.io) {
                writeAtomically(root / MANIFEST, text.encodeToByteArray())
                prune(parsed)
            }
            manifest = parsed
            fresh = true
            parsed
        }
    }

    private fun storedManifest(): PlanManifest? {
        val path = root / MANIFEST
        if (!fileSystem.exists(path)) return null
        return try {
            PlanManifest.decode(fileSystem.read(path) { readUtf8() }).takeIf { it.schema == PlanManifest.SCHEMA }
        } catch (error: SerializationException) {
            null
        }
    }

    /** The local copy of [file], downloaded and checked first when missing. */
    private suspend fun stored(file: PlanFile): Path {
        if (!file.isValid) throw MirrorException(null)
        val path = root / FILES / file.file.substringAfterLast('/')
        if (withContext(dispatchers.io) { fileSystem.exists(path) }) return path
        val bytes = api.file(file.file)
        // A building's files are megabytes: hashing them on the main thread froze the screen.
        val hash = withContext(dispatchers.default) { bytes.toByteString().sha256().hex() }
        if (hash != file.sha256) throw MirrorException(null)
        withContext(dispatchers.io) { writeAtomically(path, bytes) }
        return path
    }

    private suspend fun read(path: Path): String = withContext(dispatchers.io) { fileSystem.read(path) { readUtf8() } }

    private fun writeAtomically(path: Path, bytes: ByteArray) {
        path.parent?.let(fileSystem::createDirectories)
        val temporary = path.parent!! / "${path.name}.tmp"
        fileSystem.write(temporary) { write(bytes) }
        fileSystem.atomicMove(temporary, path)
    }

    private fun prune(current: PlanManifest) {
        // What the versions before the published plans kept: ITMO's tiles.
        if (fileSystem.exists(cache / OLD_DIRECTORY)) fileSystem.deleteRecursively(cache / OLD_DIRECTORY)
        val directory = root / FILES
        if (!fileSystem.exists(directory)) return
        val keep = current.shown.flatMap { it.files.all }.mapTo(HashSet()) { it.file.substringAfterLast('/') }
        fileSystem.list(directory).filterNot { it.name in keep }.forEach(fileSystem::delete)
    }

    private companion object {
        const val DIRECTORY = "campus_plans"
        const val OLD_DIRECTORY = "campus_map"
        const val FILES = "files"
        const val MANIFEST = "manifest.json"
    }
}
