package dev.alllexey.itmowidgets.core.files

/**
 * A file name a service gave (an ISU attachment, a request's print file), safe as one path segment: no separators,
 * control characters or leading dots, at most 120 characters with the extension kept.
 */
object AttachmentNames {

    fun safe(name: String): String {
        val cleaned = name.map { if (it in FORBIDDEN || it.code < 0x20) '_' else it }.joinToString("").trim().trimStart('.')
        if (cleaned.isEmpty()) return FALLBACK
        if (cleaned.length <= MAX_LENGTH) return cleaned
        val extension = cleaned.substringAfterLast('.', "").takeIf { it.length in 1..10 }?.let { ".$it" }.orEmpty()
        return cleaned.take(MAX_LENGTH - extension.length) + extension
    }

    private const val MAX_LENGTH = 120
    private const val FALLBACK = "file"
    private val FORBIDDEN = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
}
