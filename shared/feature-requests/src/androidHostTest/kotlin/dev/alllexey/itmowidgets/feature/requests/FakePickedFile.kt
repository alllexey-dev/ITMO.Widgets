package dev.alllexey.itmowidgets.feature.requests

import dev.alllexey.itmowidgets.feature.requests.domain.RequestPickedFile

/**
 * A picked file of [bytes] for tests: [size] is what the platform reports ([bytes]' size unless set), [reads]
 * counts the reads, and [fail] makes a read throw as an unreadable file does.
 */
class FakePickedFile(
    override val name: String,
    private val bytes: ByteArray,
    override val mimeType: String = "application/pdf",
    override val size: Long? = bytes.size.toLong(),
    var fail: Boolean = false,
) : RequestPickedFile {
    var reads = 0

    override fun read(limit: Long): ByteArray? {
        reads++
        if (fail) throw IllegalStateException("unreadable")
        return if (bytes.size > limit) null else bytes
    }
}
