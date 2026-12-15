package dev.alllexey.itmowidgets.core.files

/**
 * Saves a downloaded file where the platform's viewer can open it, in one [AttachmentFolder]; the previous file of
 * the folder is removed, so a folder holds only the file opened last. The folders are in the app's cache (Android
 * `cacheDir`, iOS `tmp`), which no backup includes.
 */
interface AttachmentFiles {
    /** [name] is already one safe path segment ([AttachmentNames]); answers the `content://` or `file://` address. */
    suspend fun save(name: String, mimeType: String, bytes: ByteArray): String

    /** Removes the saved files (sign-out). */
    suspend fun clear()
}

/**
 * The folders of downloaded files, one per feature, so one feature's sign-out or next file never removes another's.
 * [directory] is the folder's name in the cache; Android's `FileProvider` shares exactly these
 * (`app/src/main/res/xml/file_paths.xml`), and a file of an existing folder keeps its address across app updates.
 */
enum class AttachmentFolder(val directory: String) {
    /** ISU message attachments (docs/features/isu-messages.md). */
    ISU_MESSAGES("isu-files"),

    /** The application PDF and the ready files of a request (docs/features/requests.md). */
    REQUESTS("request-files"),
}

/** The platform's [AttachmentFiles] of a folder: `AndroidAttachmentFiles` in `:app`, `IosAttachmentFiles` in core. */
fun interface AttachmentFolders {
    fun files(folder: AttachmentFolder): AttachmentFiles
}
