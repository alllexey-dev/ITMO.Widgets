package dev.alllexey.itmowidgets.feature.requests.domain

/**
 * One own request as its sheet shows it, from `getMyRequest`: [name] and [status] are my.itmo's own texts
 * (`request_name`, `request_status`), [statusTag] its machine tag (`processed`, `rejected` or another one for a request
 * in work), [fields] the values entered when it was filed in the template's order and [files] its print files.
 * Fields and names are personal: [toString] carries none of them.
 */
data class RequestDetails(
    val id: Long,
    val name: String,
    val status: String,
    val statusTag: String,
    val fields: List<RequestField>,
    val files: List<RequestFile>,
) {
    /** Open while the tag is not a final one: the list's rule ([RequestStatus.isOpen]) for a request the list lacks. */
    val isOpen: Boolean get() = statusTag !in FINAL_TAGS

    override fun toString(): String = "RequestDetails($id, ${fields.size} fields, ${files.size} files)"

    private companion object {
        val FINAL_TAGS = setOf("processed", "rejected")
    }
}

/**
 * A value entered in a request: [name] is the field's label, [value] my.itmo's display text of it, empty when the
 * field was left empty. A [RequestFieldKind.FILE] field has [value] the stored file to download
 * (`downloadMyRequestFile`, known only from the site's code), empty when my.itmo sends none (as seen live), and
 * [fileName] its name; a [RequestFieldKind.BLOCKS] field has its [blocks].
 */
data class RequestField(
    val name: String,
    val kind: RequestFieldKind,
    val value: String,
    val fileName: String = "",
    val blocks: RequestEnteredBlocks? = null,
) {
    override fun toString(): String = "RequestField($kind)"
}

/**
 * The blocks of a `multiple_field` as entered: [headers] the sub-fields' names, [rows] one per block with the display
 * value of each header (null for one the block does not show). Known only from the site's code.
 */
data class RequestEnteredBlocks(val headers: List<String>, val rows: List<List<String?>>) {
    override fun toString(): String = "RequestEnteredBlocks(${rows.size})"
}

/** The field types of a request as the sheet tells them apart. */
enum class RequestFieldKind {
    /** Free text, also a number. */
    TEXT,

    /** A date, `DD.MM.YYYY` on the wire. */
    DATE,

    /** A date with a time, `DD.MM.YYYY HH:mm` on the wire. */
    DATE_TIME,

    /** One or several options of a dictionary, as my.itmo's text of them. */
    OPTION,

    /** A file uploaded with the request. */
    FILE,

    /** Repeatable blocks (`multiple_field`). */
    BLOCKS,

    /** A type the app does not know: its text as given. */
    OTHER,
}

/**
 * A print file of a request (`print_files`): [name] my.itmo's file name, [downloadId] the id `downloadMyRequest`
 * takes, null when my.itmo's path is no number (never seen live). Every print file seen live was the request's own
 * application ([downloadId] is the request's id); any other id is a document the office prepared, a ready file.
 */
data class RequestFile(val name: String, val downloadId: Long?) {
    override fun toString(): String = "RequestFile($downloadId)"
}

/**
 * A file of a request or a template to download and open: a print file of the request [Print.requestId], a file the
 * student attached ([Entered.data], `RequestEnteredField.data`) or a template's attachment ([Template.fileId]).
 * [name] is the name to save it under.
 */
sealed interface RequestFileSource {
    val name: String

    data class Print(val requestId: Long, val file: RequestFile) : RequestFileSource {
        override val name: String get() = file.name.ifBlank { "${file.downloadId}" }
    }

    data class Entered(val data: String, override val name: String) : RequestFileSource {
        override fun toString(): String = "Entered"
    }

    data class Template(val fileId: String, override val name: String) : RequestFileSource {
        override fun toString(): String = "Template"
    }
}

/** A downloaded print file saved on the device for the system viewer: [uri] is `content://` or `file://`. */
data class OpenedRequestFile(val uri: String, val mimeType: String)
