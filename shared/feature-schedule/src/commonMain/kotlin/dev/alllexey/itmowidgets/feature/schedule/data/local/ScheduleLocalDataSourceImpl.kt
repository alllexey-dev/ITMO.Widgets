package dev.alllexey.itmowidgets.feature.schedule.data.local

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.schedule.ScheduleUtil
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.feature.schedule.domain.model.DaySchedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.gzip
import okio.use
import kotlin.time.Clock

private fun datesBetween(start: LocalDate, end: LocalDate): List<LocalDate> = ScheduleUtil.generateDates(start, end)

/**
 * Days of the signed-in account and of friends in `cacheDir/schedule_cache` ([AppDirectories.cache]), one gzipped
 * [StoredCacheEntry] per user and date as 2.2 wrote it. A day stays until a refresh replaces it or a clear removes
 * it, however old: offline or while MyITMO is down the last known schedule is what the screens show, and its
 * timestamp (the wall [clock] at the save) says how old it is.
 *
 * Memory holds each day decoded, once: an observer looks its days up by key and decodes nothing, and a write to other
 * days or another user leaves its entries as they were, so it does not emit.
 */
class ScheduleLocalDataSourceImpl internal constructor(
    private val clock: Clock,
    internal val cacheDir: Path,
    private val dispatchers: AppDispatchers,
    private val fileSystem: FileSystem
) : ScheduleLocalDataSource {

    constructor(clock: Clock, directories: AppDirectories, dispatchers: AppDispatchers) :
        this(clock, directories.cache / "schedule_cache", dispatchers, ScheduleFileSystem)

    // A map is published only after a complete mutation. Null remembers a cache miss. An entry is replaced on every
    // write, never changed in place, so an unchanged reference means an unchanged day.
    private val memoryCache = MutableStateFlow<Map<String, CachedDay?>>(emptyMap())
    private val cacheMutex = Mutex()

    init {
        try {
            fileSystem.createDirectories(cacheDir)
        } catch (_: Exception) {}
    }

    /** Reading the cache touches the disk, so the lazy range hydration runs on the IO dispatcher. */
    override fun observeRange(
        userIsu: Int?,
        start: LocalDate,
        end: LocalDate
    ): Flow<List<DaySchedule>> {

        val keys = datesBetween(start, end).map { key(userIsu, it) }

        return flow {
            cacheMutex.withLock {
                val snapshot = memoryCache.value
                val missing = keys.filterNot(snapshot::containsKey)
                if (missing.isNotEmpty()) {
                    memoryCache.value = snapshot + missing.associateWith { readFromDisk(it)?.toCachedDay() }
                }
            }
            emitAll(
                memoryCache
                    .map { snapshot -> keys.map(snapshot::get) }
                    .distinctUntilChanged(::sameEntries)
                    .map { entries -> entries.mapNotNull { it?.schedule } }
                    // A refresh that brings the same days changes the entries but not what the observer shows.
                    .distinctUntilChanged()
            )
        }.flowOn(dispatchers.io)
    }

    override fun peekRange(userIsu: Int?, start: LocalDate, end: LocalDate): List<DaySchedule>? {
        val snapshot = memoryCache.value
        val keys = datesBetween(start, end).map { key(userIsu, it) }
        if (!keys.all(snapshot::containsKey)) return null
        return keys.mapNotNull { key -> snapshot[key]?.schedule }
    }

    override suspend fun save(schedule: DaySchedule, userIsu: Int?) {
        withContext(dispatchers.io) {
            cacheMutex.withLock {
                val key = key(userIsu, schedule.date)
                val day = CachedDay(nowMillis(), schedule)
                writeToDisk(key, day, userIsu)
                memoryCache.value = memoryCache.value + (key to day)
            }
        }
    }

    override suspend fun replaceRange(
        userIsu: Int?,
        start: LocalDate,
        end: LocalDate,
        schedules: List<DaySchedule>,
        excludedDates: Set<LocalDate>,
    ) {
        val dates = datesBetween(start, end).filterNot(excludedDates::contains)
        if (dates.isEmpty()) return
        withContext(dispatchers.io) {
            cacheMutex.withLock {
                val timestamp = nowMillis()
                val replacement = schedules
                    .filter { it.date in start..end }
                    .associate { key(userIsu, it.date) to CachedDay(timestamp, it) }
                val updated = memoryCache.value.toMutableMap()
                dates.forEach { date ->
                    val key = key(userIsu, date)
                    val day = replacement[key]
                    if (day == null) delete(file(key)) else writeToDisk(key, day, userIsu)
                    updated[key] = day
                }
                memoryCache.value = updated
            }
        }
    }

    override fun peekTimestamp(userIsu: Int?, date: LocalDate): Long? =
        memoryCache.value[key(userIsu, date)]?.timestamp

    override suspend fun get(userIsu: Int?, date: LocalDate): CacheEntry? {
        val key = key(userIsu, date)
        return withContext(dispatchers.io) {
            cacheMutex.withLock { readFromDisk(key)?.entry }
        }
    }

    override suspend fun clearUser(userIsu: Int) {
        withContext(dispatchers.io) {
            cacheMutex.withLock {
                val prefix = "${userIsu}_"
                try {
                    fileSystem.listOrNull(cacheDir)?.filter { it.name.startsWith(prefix) }?.forEach(fileSystem::delete)
                } finally {
                    memoryCache.value = memoryCache.value.filterKeys { !it.startsWith(prefix) }
                }
            }
        }
    }

    /**
     * Existing observers remain attached to the same snapshot flow across a clear. A failed delete throws: the days
     * left on disk would be read again, so the sign-in that clears them must stop.
     */
    override suspend fun clear() {
        withContext(dispatchers.io) {
            cacheMutex.withLock {
                try {
                    fileSystem.deleteRecursively(cacheDir)
                    fileSystem.createDirectories(cacheDir)
                } finally {
                    memoryCache.value = emptyMap()
                }
            }
        }
    }

    private fun nowMillis(): Long = clock.now().toEpochMilliseconds()

    private fun key(userIsu: Int?, date: LocalDate) =
        "${userIsu ?: "default"}_$date"

    private fun file(key: String) = cacheDir / "$key.json"

    private fun delete(file: Path) {
        try {
            fileSystem.delete(file)
        } catch (_: Exception) {}
    }

    private fun writeToDisk(key: String, day: CachedDay, userIsu: Int?) {
        try {
            val entry = StoredCacheEntry(
                userIsu = userIsu,
                date = day.schedule.date.toString(),
                timestamp = day.timestamp,
                data = ScheduleStoreJson.encodeToString(day.schedule.toStored()),
            )
            val json = ScheduleStoreJson.encodeToString(entry)
            fileSystem.sink(file(key)).gzip().buffer().use { it.writeUtf8(json) }
        } catch (_: Exception) {}
    }

    /** A missing, unreadable or undecodable entry is a miss; a day that is read is decoded once, here. */
    private fun readFromDisk(key: String): DiskDay? {
        return try {
            val json = fileSystem.source(file(key)).gzip().buffer().use { it.readUtf8() }
            val entry = ScheduleStoreJson.decodeFromString<StoredCacheEntry>(json).toEntry()
            DiskDay(entry, ScheduleStoreJson.decodeFromString<StoredDaySchedule>(entry.data).toModel())
        } catch (_: Exception) {
            null
        }
    }

    /** A decoded day in memory and when it was saved, in epoch milliseconds. */
    private class CachedDay(val timestamp: Long, val schedule: DaySchedule)

    private class DiskDay(val entry: CacheEntry, val schedule: DaySchedule) {
        fun toCachedDay() = CachedDay(entry.timestamp, schedule)
    }

    private companion object {
        /** The same entry objects in the same order: nothing this observer shows was written. */
        fun sameEntries(old: List<CachedDay?>, new: List<CachedDay?>): Boolean =
            old.size == new.size && old.indices.all { old[it] === new[it] }
    }
}

/** A cached day as stored on disk; [data] is the JSON of a [StoredDaySchedule]. */
data class CacheEntry(
    val userIsu: Int?,
    val date: LocalDate,
    val timestamp: Long,
    val data: String
)
