package dev.alllexey.itmowidgets.feature.requests.data.demo

/**
 * A one-page PDF with a [title] and [lines] of plain ASCII text in Helvetica, built byte by byte so the demo session
 * has a real file to open without shipping one. Only for the demo's fictional documents.
 */
internal object DemoPdf {

    fun document(title: String, lines: List<String>): ByteArray {
        val text = buildString {
            append("BT /F1 20 Tf 72 760 Td (").append(escape(title)).append(") Tj ET\n")
            lines.forEachIndexed { index, line ->
                append("BT /F1 12 Tf 72 ").append(720 - index * 20).append(" Td (").append(escape(line)).append(") Tj ET\n")
            }
        }
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
            "<< /Length ${text.length} >>\nstream\n${text}endstream",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = objects.mapIndexed { index, body ->
            val offset = out.length
            out.append(index + 1).append(" 0 obj\n").append(body).append("\nendobj\n")
            offset
        }
        val xref = out.length
        out.append("xref\n0 ").append(objects.size + 1).append("\n0000000000 65535 f \n")
        offsets.forEach { out.append(it.toString().padStart(10, '0')).append(" 00000 n \n") }
        out.append("trailer\n<< /Size ").append(objects.size + 1).append(" /Root 1 0 R >>\nstartxref\n")
            .append(xref).append("\n%%EOF\n")
        return out.toString().encodeToByteArray()
    }

    /** PDF string escapes; anything outside printable ASCII becomes `?`, the text is ASCII by design. */
    private fun escape(text: String): String = buildString {
        text.forEach { char ->
            when {
                char == '(' || char == ')' || char == '\\' -> append('\\').append(char)
                char.code in 0x20..0x7e -> append(char)
                else -> append('?')
            }
        }
    }
}
