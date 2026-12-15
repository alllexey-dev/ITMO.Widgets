package dev.alllexey.itmowidgets.feature.settings.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.settings.CustomSpoilerRepository
import dev.alllexey.itmowidgets.core.storage.AppGroupDirectory
import dev.alllexey.itmowidgets.core.storage.WidgetReloader
import kotlin.random.Random
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSURL

/**
 * The QR widget's custom spoiler image on iOS: one PNG in the App Group container, [FILE_NAME], which the widget
 * extension reads (`QrSpoilerImage` in Swift); the extension cannot read the app's own container, so this is the only
 * copy. The app's crop sheet (`SpoilerCropScreen`) makes the 420 x 420 rounded PNG Android's `CustomSpoilerManager`
 * makes and hands it over as a temporary `file://` URL; [saveImage] consumes that file: it is deleted whatever the
 * outcome, so the picked photo leaves no other copy on the device. The image is never logged or uploaded.
 *
 * The name is hidden (a leading dot), so `AppGroupSessionDataCleaner` keeps it on sign-out, as Android keeps
 * `filesDir/qr_custom_spoiler/` (no sign-out cleaner deletes it): the image is a device setting, like the widget theme.
 *
 * A save replaces the file as a whole (written beside it, then renamed over it), so the extension reads the old or the
 * new image, never a partial one, and a failed save keeps the old image. The QR widget is reloaded only after the file
 * really changed.
 */
class IosCustomSpoilerRepository(
    private val directory: AppGroupDirectory,
    private val reloader: WidgetReloader,
    private val dispatchers: AppDispatchers,
    private val fileSystem: FileSystem = FileSystem.SYSTEM
) : CustomSpoilerRepository {

    private val image: Path
        get() = directory.file(FILE_NAME)

    override suspend fun hasImage(): Boolean = withContext(dispatchers.io) { fileSystem.exists(image) }

    override suspend fun saveImage(sourceUri: String): Boolean = changed {
        val source = filePath(sourceUri) ?: return@changed false
        try {
            val bytes = try {
                fileSystem.read(source) { readByteArray() }
            } catch (_: IOException) {
                return@changed false
            }
            if (!isSpoilerPng(bytes)) return@changed false
            replace(bytes)
        } finally {
            deleteQuietly(source)
        }
    }

    override suspend fun resetImage(): Boolean = changed {
        try {
            fileSystem.delete(image)
            true
        } catch (_: IOException) {
            false
        }
    }

    private suspend fun changed(block: () -> Boolean): Boolean {
        val changed = withContext(dispatchers.io) { block() }
        if (changed) reloader.reload(QR_WIDGET_KIND)
        return changed
    }

    /** A temporary file of its own per write, then renamed over [image]; the temporary file never outlives a failure. */
    private fun replace(bytes: ByteArray): Boolean {
        val temporary = directory.file(".$FILE_NAME.${Random.nextLong().toULong().toString(RADIX)}.tmp")
        return try {
            fileSystem.createDirectories(directory.root)
            fileSystem.write(temporary, mustCreate = true) { write(bytes) }
            fileSystem.atomicMove(temporary, image)
            true
        } catch (_: IOException) {
            deleteQuietly(temporary)
            false
        }
    }

    private fun deleteQuietly(path: Path) {
        try {
            fileSystem.delete(path)
        } catch (_: IOException) {
            // A leftover temporary file is harmless: nothing reads it and the next save writes its own.
        }
    }

    companion object {
        /** The file in the App Group container; Swift's `QrSpoilerImage.fileName` (`SpoilerImageTests` pins both). */
        const val FILE_NAME = ".qr-spoiler-v1.png"

        /** The image's side in pixels, as Android's `CustomSpoilerManager` saves it. */
        const val SIDE = 420

        /** A 420 x 420 RGBA PNG is at most about 0.7 MB uncompressed; anything larger is not one of ours. */
        const val MAX_BYTES = 2 * 1024 * 1024

        /** `QrWidget.kind` (`StableIdentifiersTests`). */
        const val QR_WIDGET_KIND = "dev.alllexey.itmowidgets.widget.qr"

        private const val RADIX = 36
        private val PNG_SIGNATURE = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10).toByteString()

        /** The local path of a `file://` [uri]; anything else is not the crop sheet's file. */
        internal fun filePath(uri: String): Path? {
            val url = NSURL.URLWithString(uri) ?: return null
            if (!url.isFileURL()) return null
            return url.path?.takeIf { it.isNotEmpty() }?.toPath()
        }

        /** A PNG of at most [MAX_BYTES] whose header says [SIDE] x [SIDE]. */
        internal fun isSpoilerPng(bytes: ByteArray): Boolean {
            if (bytes.size < PNG_HEADER || bytes.size > MAX_BYTES) return false
            if (bytes.toByteString(0, PNG_SIGNATURE.size) != PNG_SIGNATURE) return false
            return bigEndian(bytes, WIDTH_OFFSET) == SIDE && bigEndian(bytes, HEIGHT_OFFSET) == SIDE
        }

        private fun bigEndian(bytes: ByteArray, offset: Int): Int =
            (0 until 4).fold(0) { value, index -> (value shl 8) or (bytes[offset + index].toInt() and 0xFF) }

        /** The signature, the IHDR chunk's length and type, its width and height. */
        private const val PNG_HEADER = 24
        private const val WIDTH_OFFSET = 16
        private const val HEIGHT_OFFSET = 20
    }
}
