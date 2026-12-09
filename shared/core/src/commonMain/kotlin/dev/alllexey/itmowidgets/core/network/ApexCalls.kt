package dev.alllexey.itmowidgets.core.network

/**
 * One request to APEX's `wwv_flow.show` with the body the page's own JavaScript would send, byte for byte.
 * [script] marks a jQuery request (`X-Requested-With`, a charset in the content type); the legacy `htmldb_Get` is a
 * bare `XMLHttpRequest` and sends neither. The body holds the session number and the user's values: never logged.
 */
class ApexCall internal constructor(val body: String, val script: Boolean) {
    val contentType: String
        get() = if (script) "application/x-www-form-urlencoded; charset=UTF-8" else "application/x-www-form-urlencoded"

    override fun toString(): String = "ApexCall(redacted)"
}

/** The page's own identity, as its hidden inputs `pFlowId`, `pFlowStepId` and `pInstance` carry it. */
data class ApexPageIds(val flow: String, val page: String, val instance: String) {
    override fun toString(): String = "ApexPageIds(redacted)"
}

/**
 * The two ways a page of ISU (Oracle APEX 4.2) calls the server without a page submit, rebuilt from the scripts ISU
 * serves (`/i/libraries/apex/minified/desktop_all.min.js` of 4.2.6, `/i/libraries/frontend/ajax/ajax.js`).
 */
object ApexCalls {

    /**
     * An on-demand process as `runAsyncAjaxRequest3({process, param})` of ISU's `ajax.js` asks it: `htmldb_Get` with
     * the request `APPLICATION_PROCESS=<process>` and one `p_arg_names` / `p_arg_values` pair per page item, in the
     * order the page names them. `htmldb_Get` escapes with its own table ([htmldbEscape]) and sends the rest, Cyrillic
     * included, as it is.
     */
    fun process(ids: ApexPageIds, process: String, items: List<Pair<String, String>>): ApexCall {
        val body = buildString {
            append("p_request=").append(htmldbEscape("APPLICATION_PROCESS=$process"))
            append("&p_instance=").append(htmldbEscape(ids.instance))
            append("&p_flow_id=").append(htmldbEscape(ids.flow))
            append("&p_flow_step_id=").append(htmldbEscape(ids.page))
            items.forEach { (name, value) ->
                append("&p_arg_names=").append(htmldbEscape(name))
                append("&p_arg_values=").append(htmldbEscape(value))
            }
        }
        return ApexCall(body, script = false)
    }

    /**
     * The PL/SQL of a dynamic action (`apex.da.executePlSqlCode` -> `apex.server.plugin`): jQuery posts
     * `PLUGIN=<ajaxIdentifier>` with the page's ids, an empty `p_debug` (the pages have no `pdebug` item) and the
     * items the action submits, serialized by `jQuery.param` in its traditional mode ([jqueryEncode]).
     */
    fun plugin(ids: ApexPageIds, ajaxIdentifier: String, items: List<Pair<String, String>>): ApexCall {
        val body = buildString {
            append("p_request=").append(jqueryEncode("PLUGIN=$ajaxIdentifier"))
            append("&p_flow_id=").append(jqueryEncode(ids.flow))
            append("&p_flow_step_id=").append(jqueryEncode(ids.page))
            append("&p_instance=").append(jqueryEncode(ids.instance))
            append("&p_debug=")
            items.forEach { (name, _) -> append("&p_arg_names=").append(jqueryEncode(name)) }
            items.forEach { (_, value) -> append("&p_arg_values=").append(jqueryEncode(value)) }
        }
        return ApexCall(body, script = true)
    }

    /**
     * `htmldb_Get_escape` of APEX 4.2: `%` first, then this list of ASCII marks; everything else stays, so a
     * quote, a bracket and every non-ASCII character go out unescaped, as the page sends them.
     */
    internal fun htmldbEscape(value: String): String = buildString(value.length) {
        value.forEach { char -> append(HTMLDB_ESCAPES[char] ?: char) }
    }

    /** `encodeURIComponent` with `%20` as `+`, which is what `jQuery.param` writes. */
    internal fun jqueryEncode(value: String): String = buildString(value.length) {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            val char = code.toChar()
            when {
                code < 0x80 && (char.isLetterOrDigit() || char in URI_COMPONENT_MARKS) -> append(char)
                char == ' ' -> append('+')
                else -> append('%').append(HEX[code shr 4]).append(HEX[code and 0x0F])
            }
        }
    }

    private const val HEX = "0123456789ABCDEF"
    private const val URI_COMPONENT_MARKS = "-_.!~*'()"

    private val HTMLDB_ESCAPES: Map<Char, String> = mapOf(
        '%' to "%25", '+' to "%2B", ' ' to "%20", '.' to "%2E", '*' to "%2A", '?' to "%3F", '\\' to "%5C",
        '/' to "%2F", '>' to "%3E", '<' to "%3C", '{' to "%7B", '}' to "%7D", '~' to "%7E", '[' to "%5B",
        ']' to "%5D", '`' to "%60", ';' to "%3B", '@' to "%40", '&' to "%26", '#' to "%23", '|' to "%7C",
        '^' to "%5E", ':' to "%3A", '=' to "%3D", '$' to "%24",
    )
}
