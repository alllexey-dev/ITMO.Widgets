package dev.alllexey.itmowidgets.core.network

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element

/**
 * The form of an APEX page (`form#wwvFlowForm`, posted to `wwv_flow.accept`) as the server rendered it, kept so that
 * the app can submit it the way a browser would: every successful control in document order, with the request the
 * page's button names and only the values the user changed.
 *
 * A page item is a hidden `p_arg_names` (the item's id in APEX) followed by its control `p_tNN`, and a protected
 * one by its `p_arg_checksums`; APEX pairs them by position, so nothing is reordered, added or dropped here. What
 * cannot be replayed with confidence is refused ([parse] returns null), never guessed: a submit with a wrong set of
 * fields could overwrite other parts of the page.
 *
 * Only the served HTML is known here. Controls a page's scripts add in the browser (ISU's search box `f50`, the
 * editor's own inputs) are not part of it.
 */
class ApexForm private constructor(
    val ids: ApexPageIds,
    private val multipart: Boolean,
    private val controls: List<Control>,
) {
    /** The value the page shows in the control with the element id [id]; null when the page has no such control. */
    fun value(id: String): String? = controls.firstOrNull { it.id == id }?.value

    /** The value of the one-line text input with the element id [id], the kind [submission] changes; null otherwise. */
    fun textValue(id: String): String? = controls.singleOrNull { it.id == id }?.takeIf { it.text }?.value

    /**
     * The form as a browser would send it after `apex.submit(request)`: the hidden `p_request` set to [request] and
     * the controls with the ids of [changes] set to their new values; null when one of those ids is not a text input
     * of this form or the form has no `p_request`.
     *
     * @param boundary the multipart boundary; a caller passes a fresh random one, a test a fixed one.
     */
    fun submission(request: String, changes: Map<String, String>, boundary: String): ApexSubmission? {
        val editable = controls.filter { it.id in changes.keys }
        if (editable.size != changes.size || editable.any { !it.text || it.file }) return null
        // A one-line input drops line breaks as it takes them; a value with one is not what the user could type there.
        if (changes.values.any { '\n' in it || '\r' in it }) return null
        if (controls.count { it.name == REQUEST } != 1) return null
        val fields = controls.filter { it.successful }.map { control ->
            val value = when {
                control.name == REQUEST -> request
                control.id != null && control.id in changes.keys -> changes.getValue(control.id)
                else -> control.value
            }
            ApexField(control.name, value, control.file)
        }
        return if (multipart) ApexSubmission.multipart(fields, boundary) else ApexSubmission.urlEncoded(fields)
    }

    /** The element ids of the page items (the controls named `p_tNN`), in document order; null for one without an id. */
    val itemIds: List<String?> get() = controls.filter { ITEM_NAME.matches(it.name) }.map { it.id }

    /**
     * The form as the page's own scripts leave it once loaded, before the user touches it: the items [cleared] as
     * APEX's `$s(item, "")` clears them (a text or hidden input empty; a select keeps no option, so the browser chooses
     * its first enabled one again unless one has an empty value; a popup LOV its `<id>_HIDDENVALUE`), and the items of
     * [set] holding their values.
     * Null when one of them is not a control this form can set that way.
     */
    fun afterLoad(cleared: Collection<String>, set: Map<String, String>): ApexForm? {
        val targets = cleared.associateWith { id ->
            controls.singleOrNull { it.id == id } ?: controls.singleOrNull { it.id == "${id}_HIDDENVALUE" } ?: return null
        }
        if (set.keys.any { id -> controls.singleOrNull { it.id == id }?.takeIf { it.text || it.hidden } == null }) return null
        val loaded = controls.map { control ->
            val id = control.id
            when {
                id != null && id in set -> control.copy(value = set.getValue(id))
                targets.values.none { it === control } -> control
                // `$s` marks the option whose value is empty, or none: then the browser selects the first one again.
                control.options != null -> (control.options.firstOrNull { it.isEmpty() } ?: control.options.firstOrNull()).let { chosen ->
                    control.copy(value = chosen.orEmpty(), successful = chosen != null)
                }
                control.text || control.hidden -> control.copy(value = "")
                else -> return null
            }
        }
        return ApexForm(ids, multipart, loaded)
    }

    override fun toString(): String = "ApexForm(redacted)"

    /**
     * One control with a name. [successful] is false for a control a browser leaves out of the submit: an unchecked
     * checkbox or radio button, a select without a chosen option. [options] are a select's enabled options' values.
     */
    private data class Control(
        val id: String?,
        val name: String,
        val value: String,
        val successful: Boolean,
        val text: Boolean,
        val file: Boolean,
        val hidden: Boolean = false,
        val options: List<String>? = null,
    ) {
        override fun toString(): String = "Control(redacted)"
    }

    companion object {
        private const val FORM_ID = "wwvFlowForm"
        private const val ACTION = "wwv_flow.accept"
        private const val REQUEST = "p_request"
        private const val CONTROLS = "input, select, textarea, button, object, keygen"
        private val NEVER_SENT = setOf("submit", "image", "reset", "button")
        private val TEXT_TYPES = setOf("", "text", "url", "tel", "email", "search")
        private val ITEM_NAME = Regex("p_t[0-9]{2,3}")

        /**
         * The form of the page [html]; null when the page has no `form#wwvFlowForm` posted to `wwv_flow.accept`, when
         * it lacks the ids of the page, or when it holds something this class does not replay as a browser would.
         */
        fun parse(html: String): ApexForm? {
            val document = runCatching { Ksoup.parse(html) }.getOrNull() ?: return null
            val form = document.getElementById(FORM_ID)?.takeIf { it.tagName().equals("form", ignoreCase = true) }
                ?: return null
            if (!form.attr("method").equals("post", ignoreCase = true) || form.attr("action") != ACTION) return null
            val multipart = when (form.attr("enctype").lowercase()) {
                "multipart/form-data" -> true
                "", "application/x-www-form-urlencoded" -> false
                else -> return null
            }
            val inside = form.select(CONTROLS)
            // A control the browser would attach to this form from elsewhere, or to another form from here.
            if (document.select(CONTROLS).size != inside.size || document.select("form").size != 1) return null
            if (inside.any { it.hasAttr("form") }) return null
            val controls = inside.mapNotNull { element ->
                when (val outcome = control(element, form)) {
                    is Outcome.Sent -> outcome.control
                    Outcome.Skipped -> null
                    Outcome.Refused -> return null
                }
            }
            val ids = ApexPageIds(
                flow = controls.single("pFlowId") ?: return null,
                page = controls.single("pFlowStepId") ?: return null,
                instance = controls.single("pInstance") ?: return null,
            )
            return ApexForm(ids, multipart, controls)
        }

        private fun List<Control>.single(id: String): String? =
            singleOrNull { it.id == id }?.value?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }

        private fun control(element: Element, form: Element): Outcome {
            val tag = element.tagName().lowercase()
            val type = element.attr("type").trim().lowercase()
            val name = element.attr("name")
            if (tag == "object" || tag == "keygen") return if (name.isEmpty()) Outcome.Skipped else Outcome.Refused
            if (tag == "button" || name.isEmpty() || tag == "input" && type in NEVER_SENT) return Outcome.Skipped
            if (element.disabled(form)) return Outcome.Skipped
            if (element.parents().any { it.tagName().equals("datalist", ignoreCase = true) }) return Outcome.Skipped
            // The browser rewrites these while it builds the form data.
            if (name == "_charset_" || name == "isindex" || element.hasAttr("dirname")) return Outcome.Refused
            val id = element.id().takeIf { it.isNotEmpty() }
            return when (tag) {
                "select" -> select(element, id, name)
                "textarea" -> {
                    val text = element.wholeText()
                    // A parser may or may not have dropped the line break a browser ignores after the tag.
                    if (text.startsWith("\n") || text.startsWith("\r")) return Outcome.Refused
                    Outcome.Sent(Control(id, name, text.crlf(), successful = true, text = false, file = false))
                }
                else -> when (type) {
                    "checkbox", "radio" -> {
                        val value = if (element.hasAttr("value")) element.attr("value") else "on"
                        Outcome.Sent(Control(id, name, value, element.hasAttr("checked"), text = false, file = false))
                    }
                    // No file is ever chosen: the browser sends the part with an empty name and no content.
                    "file" -> Outcome.Sent(Control(id, name, "", successful = true, text = false, file = true))
                    "hidden" -> Outcome.Sent(
                        Control(id, name, element.attr("value").crlf(), successful = true, text = false, file = false, hidden = true),
                    )
                    else -> {
                        val value = element.attr("value")
                        // A one-line input drops line breaks; a page that serves them there is not what this reads.
                        if ('\n' in value || '\r' in value) return Outcome.Refused
                        Outcome.Sent(Control(id, name, value, successful = true, text = type in TEXT_TYPES, file = false))
                    }
                }
            }
        }

        /** A single select sends its chosen option, or the first one when none is marked; without options nothing. */
        private fun select(element: Element, id: String?, name: String): Outcome {
            if (element.hasAttr("multiple")) return Outcome.Refused
            if (element.attr("size").toIntOrNull()?.let { it > 1 } == true) return Outcome.Refused
            val options = element.select("option")
            val chosen = options.lastOrNull { it.hasAttr("selected") }
                ?: options.firstOrNull { !it.hasAttr("disabled") && it.parent()?.hasAttr("disabled") != true }
            val value = chosen?.let { it.optionValue() }
            val enabled = options.filter { !it.hasAttr("disabled") && it.parent()?.hasAttr("disabled") != true }.map { it.optionValue() }
            return Outcome.Sent(
                Control(id, name, value.orEmpty(), successful = chosen != null, text = false, file = false, options = enabled),
            )
        }

        private fun Element.optionValue(): String = if (hasAttr("value")) attr("value") else text()

        /** Disabled by itself or by a `fieldset disabled` around it (its first legend aside, which pages here lack). */
        private fun Element.disabled(form: Element): Boolean {
            if (hasAttr("disabled")) return true
            var parent = parent()
            while (parent != null && parent !== form) {
                if (parent.tagName().equals("fieldset", ignoreCase = true) && parent.hasAttr("disabled")) return true
                parent = parent.parent()
            }
            return false
        }

        private fun String.crlf(): String = replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\r\n")
    }

    /** What one element of the form is: a control, an element a browser does not submit, or a reason to refuse. */
    private sealed interface Outcome {
        class Sent(val control: Control) : Outcome
        data object Skipped : Outcome
        data object Refused : Outcome
    }
}

/** One name and value of a form submit; [file] is a file input, sent with an empty file name and no content. */
internal class ApexField(val name: String, val value: String, val file: Boolean)

/** The body of a form submit with its content type. It holds the user's values and the session: never logged. */
class ApexSubmission internal constructor(val contentType: String, val body: ByteArray) {
    override fun toString(): String = "ApexSubmission(redacted)"

    internal companion object {
        /** `multipart/form-data` as browsers write it: one part per field, a file part with an empty file name. */
        fun multipart(fields: List<ApexField>, boundary: String): ApexSubmission {
            val text = buildString {
                fields.forEach { field ->
                    append("--").append(boundary).append("\r\n")
                    append("Content-Disposition: form-data; name=\"").append(field.name.quoted()).append('"')
                    if (field.file) append("; filename=\"\"\r\nContent-Type: application/octet-stream")
                    append("\r\n\r\n").append(field.value).append("\r\n")
                }
                append("--").append(boundary).append("--\r\n")
            }
            return ApexSubmission("multipart/form-data; boundary=$boundary", text.encodeToByteArray())
        }

        /** `application/x-www-form-urlencoded` as browsers write it; a file input sends its (empty) file name. */
        fun urlEncoded(fields: List<ApexField>): ApexSubmission {
            val text = fields.joinToString("&") { "${formEncode(it.name)}=${formEncode(it.value)}" }
            return ApexSubmission("application/x-www-form-urlencoded", text.encodeToByteArray())
        }

        /** The name of a part: a quote and line breaks escaped the way browsers do. */
        private fun String.quoted(): String = replace("\"", "%22").replace("\r", "%0D").replace("\n", "%0A")

        /** The URL standard's form encoding: letters, digits and `*-._` stay, a space is `+`. */
        private fun formEncode(value: String): String = buildString(value.length) {
            value.encodeToByteArray().forEach { byte ->
                val code = byte.toInt() and 0xFF
                val char = code.toChar()
                when {
                    code < 0x80 && (char.isLetterOrDigit() || char in "*-._") -> append(char)
                    char == ' ' -> append('+')
                    else -> append('%').append(HEX[code shr 4]).append(HEX[code and 0x0F])
                }
            }
        }

        private const val HEX = "0123456789ABCDEF"
    }
}
