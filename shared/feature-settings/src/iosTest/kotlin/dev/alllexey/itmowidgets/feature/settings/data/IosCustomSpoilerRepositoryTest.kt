package dev.alllexey.itmowidgets.feature.settings.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.platform.BundleIdentifiers
import dev.alllexey.itmowidgets.core.session.AppGroupSessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AppGroupDirectory
import dev.alllexey.itmowidgets.core.testing.RecordingAppLog
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path

/**
 * The spoiler image in a stand-in App Group container: a save consumes the crop sheet's temporary PNG, replaces the
 * image as a whole and reloads only the QR widget; anything that is not a 420 x 420 PNG keeps the old image; the image
 * survives sign-out's App Group cleaner. The PNGs are synthetic headers, never a photo.
 */
class IosCustomSpoilerRepositoryTest {

    private val root: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "itmo-spoiler-test-${Random.nextLong().toULong()}"
    private val log: AppLog = RecordingAppLog()
    private val directory = appGroup()
    private val reloads = mutableListOf<String>()
    private val repository = IosCustomSpoilerRepository(directory, { reloads += it }, dispatchers())

    @AfterTest
    fun deleteDevice() = FileSystem.SYSTEM.deleteRecursively(root)

    @Test
    fun aSavedImageIsTheOnlyCopyAndReloadsTheQrWidget() = runTest {
        val source = temporary(png(420, 420, fill = 1))

        assertTrue(repository.saveImage(fileUri(source)))

        assertTrue(repository.hasImage())
        assertContentEquals(png(420, 420, fill = 1), FileSystem.SYSTEM.read(image()) { readByteArray() })
        assertFalse(FileSystem.SYSTEM.exists(source))
        assertEquals(listOf(IosCustomSpoilerRepository.QR_WIDGET_KIND), reloads)
        assertEquals(listOf(IosCustomSpoilerRepository.FILE_NAME), FileSystem.SYSTEM.list(directory.root).map { it.name })
    }

    @Test
    fun aSecondSaveReplacesTheFirst() = runTest {
        repository.saveImage(fileUri(temporary(png(420, 420, fill = 1))))

        assertTrue(repository.saveImage(fileUri(temporary(png(420, 420, fill = 2)))))

        assertContentEquals(png(420, 420, fill = 2), FileSystem.SYSTEM.read(image()) { readByteArray() })
        assertEquals(2, reloads.size)
    }

    @Test
    fun anythingButASpoilerPngKeepsTheOldImageAndIsDeletedAnyway() = runTest {
        repository.saveImage(fileUri(temporary(png(420, 420, fill = 1))))
        reloads.clear()
        val rejected = listOf(
            png(421, 420, fill = 3),
            png(420, 419, fill = 3),
            byteArrayOf(-1, -40, -1, -32) + ByteArray(64),
            ByteArray(0),
            png(420, 420, fill = 3, extra = IosCustomSpoilerRepository.MAX_BYTES),
        )

        rejected.forEach { bytes ->
            val source = temporary(bytes)
            assertFalse(repository.saveImage(fileUri(source)))
            assertFalse(FileSystem.SYSTEM.exists(source))
        }

        assertContentEquals(png(420, 420, fill = 1), FileSystem.SYSTEM.read(image()) { readByteArray() })
        assertEquals(emptyList(), reloads)
    }

    @Test
    fun aMissingSourceOrAnotherSchemeSavesNothing() = runTest {
        assertFalse(repository.saveImage(fileUri(root / "missing.png")))
        assertFalse(repository.saveImage("https://example.invalid/spoiler.png"))
        assertFalse(repository.saveImage("not a uri"))

        assertFalse(repository.hasImage())
        assertEquals(emptyList(), reloads)
    }

    @Test
    fun aResetRemovesTheImageAndReloadsTheQrWidget() = runTest {
        repository.saveImage(fileUri(temporary(png(420, 420, fill = 1))))
        reloads.clear()

        assertTrue(repository.resetImage())

        assertFalse(repository.hasImage())
        assertEquals(listOf(IosCustomSpoilerRepository.QR_WIDGET_KIND), reloads)
    }

    /** Android keeps `filesDir/qr_custom_spoiler/` on sign-out; the App Group cleaner keeps the hidden file too. */
    @Test
    fun theImageSurvivesSignOut() = runTest {
        repository.saveImage(fileUri(temporary(png(420, 420, fill = 1))))
        FileSystem.SYSTEM.write(directory.file("qr-pass-v1.json")) { writeUtf8("{}") }

        AppGroupSessionDataCleaner(directory, dispatchers()).clearSessionData()

        assertTrue(repository.hasImage())
        assertFalse(FileSystem.SYSTEM.exists(directory.file("qr-pass-v1.json")))
    }

    @Test
    fun onlyFileUrisNameASource() {
        assertEquals("/tmp/a b.png", IosCustomSpoilerRepository.filePath("file:///tmp/a%20b.png").toString())
        assertNull(IosCustomSpoilerRepository.filePath("https://example.invalid/a.png"))
        assertNull(IosCustomSpoilerRepository.filePath("/tmp/a.png"))
    }

    private fun image(): Path = directory.file(IosCustomSpoilerRepository.FILE_NAME)

    private fun temporary(bytes: ByteArray): Path {
        val path = root / "tmp" / "qr-spoiler-${Random.nextLong().toULong()}.png"
        FileSystem.SYSTEM.createDirectories(path.parent!!)
        FileSystem.SYSTEM.write(path) { write(bytes) }
        return path
    }

    private fun fileUri(path: Path): String = "file://" + path.toString().replace(" ", "%20")

    private fun appGroup(): AppGroupDirectory = AppGroupDirectory.resolve(
        identifiers = BundleIdentifiers(appGroupId = "group.test.itmo", keychainGroup = null),
        appDirectories = object : AppDirectories {
            override val files = root / "files"
            override val cache = root / "caches"
            override val noBackup = root / "no-backup"
        },
        log = log,
        containerOf = { root / "group" },
    )

    private fun dispatchers() = AppDispatchers(Dispatchers.Default, Dispatchers.Default, Dispatchers.Default)

    private companion object {
        /** The PNG signature and an IHDR header of [width] x [height], then [fill] bytes standing in for the data. */
        fun png(width: Int, height: Int, fill: Byte, extra: Int = 32): ByteArray {
            val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
            val ihdr = byteArrayOf(0, 0, 0, 13, 73, 72, 68, 82) + int(width) + int(height)
            return signature + ihdr + ByteArray(extra) { fill }
        }

        fun int(value: Int) = byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte())
    }
}
