package dev.alllexey.itmowidgets.feature.recap.domain

/**
 * The picture or the video the page hands over: it comes in pieces and is kept in the app's cache only while it is
 * being shared. One file at a time; a new one replaces the last.
 */
interface RecapFiles {

    /** Starts a file of [size] bytes; false when [name] is not a plain file name or the size is out of bounds. */
    suspend fun begin(name: String, size: Long): Boolean

    /** Adds the next piece, base64; false when it does not fit the file or cannot be written. */
    suspend fun append(piece: String): Boolean

    /** The path of the whole file; null while a part of it is missing. */
    suspend fun finish(): String?

    /** Deletes the file now. */
    suspend fun clear()

    /** Deletes the file in a while: the app it was shared to may still be reading it. Survives the screen. */
    fun clearLater()
}
