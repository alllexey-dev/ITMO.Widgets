package dev.alllexey.itmowidgets.core.network

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element

/**
 * The user's own contacts as ISU's profile pages show and change them (application 2437, docs/features/my-contacts.md):
 * page 26 lists the e-mails, phones and sites with their ids, adds one through the on-demand process `ADD_CONT` and
 * deletes one through a dynamic action's PL/SQL call; page 7 holds the social networks as eight text items saved by
 * the whole page's submit `E_S_SAVE`. Everything a request needs is read from the page each time (item names, the
 * dynamic action's `ajaxIdentifier`, the form); a page that does not look as expected is not parsed (null), so the
 * app offers ISU's own page instead of guessing a request.
 */
object IsuContactPages {
    const val APP = 2437
    const val CONTACTS_PAGE = 26
    const val SOCIAL_PAGE = 7

    /** How ISU's page 7 links page 26: its contacts region, with the page's cache cleared. */
    const val CONTACTS_ARGUMENTS = "::NO:RP,26:P26_SETTINGS_TYPE:contact"

    /** The request of page 7's `Сохранить` in the social networks dialog. */
    const val SOCIAL_SAVE = "E_S_SAVE"
}

/** A type of contact page 26 adds, by the value of its `P26_CONT_TYPE` select. */
enum class IsuContactType(val code: String) {
    EMAIL("email"),
    WEB("web"),
    PHONE("phone"),
}

/**
 * One row of page 26's list: [id] is the row's `cont_id` (what the delete call takes), [group] the list's group
 * heading without its number (`E-mail`, `Сайт`, empty for a type ISU names nowhere), [type] the type that heading
 * names in the add form's select, null for any other group.
 */
class IsuContact(val id: String, val group: String, val type: IsuContactType?, val value: String) {
    override fun toString(): String = "IsuContact(redacted)"
}

/**
 * Page 26 as ISU served it: the list, and the two calls the page's own JavaScript makes on it, rebuilt from the page.
 *
 * - Add: `saveCont()` -> `runAsyncAjaxRequest3({process: 'ADD_CONT', param: [...]})` -> `htmldb_Get` with one
 *   `p_arg_names` / `p_arg_values` pair per item of `param`, in its order, each with the value the form holds: the
 *   type's code, the typed value in the type's field, the served values in the others. ISU answers `OK` or an error
 *   text.
 * - Delete: the dynamic action on `.del_kont` sets `P26_CONT_ID` to the icon's `cont_id`, then runs its PL/SQL
 *   (`apex.da.executePlSqlCode` -> `apex.server.plugin(ajaxIdentifier, {pageItems: attribute01})`), submitting the
 *   items `attribute01` names with the values the form holds.
 */
class IsuContactsPage private constructor(
    val ids: ApexPageIds,
    /** The page's hidden `USER_ID`, the ISU number of the signed-in account; null when the page has none. */
    val userId: String?,
    val contacts: List<IsuContact>,
    private val addItems: List<String>,
    private val typeItem: String,
    private val fields: Map<IsuContactType, String>,
    private val served: Map<String, String>,
    private val deleteIdentifier: String,
    private val deleteItems: List<String>,
    private val deleteTarget: String,
) {
    /** The `ADD_CONT` call of `saveCont()` for a contact of [type] with [value], as the page sends it. */
    fun addCall(type: IsuContactType, value: String): ApexCall {
        val field = fields.getValue(type)
        val items = addItems.map { item ->
            item to when (item) {
                typeItem -> type.code
                field -> value
                else -> served.getValue(item)
            }
        }
        return ApexCalls.process(ids, ADD_PROCESS, items)
    }

    /** The dynamic action's PL/SQL call that deletes the contact [id]; null when the list has no such contact. */
    fun deleteCall(id: String): ApexCall? {
        if (contacts.none { it.id == id }) return null
        val items = deleteItems.map { item -> item to if (item == deleteTarget) id else served.getValue(item) }
        return ApexCalls.plugin(ids, deleteIdentifier, items)
    }

    override fun toString(): String = "IsuContactsPage(redacted)"

    companion object {
        const val ADD_PROCESS = "ADD_CONT"
        private const val TYPE_ITEM = "P26_CONT_TYPE"
        private const val USER_ID = "USER_ID"
        private val FIELD_ITEMS = mapOf(
            IsuContactType.EMAIL to "P26_CONT_EMAIL",
            IsuContactType.WEB to "P26_CONT_WEB",
            IsuContactType.PHONE to "P26_CONT_PHONE",
        )
        private val ADD_CALL = Regex("""process\s*:\s*'ADD_CONT'\s*,\s*param\s*:\s*\[([^\]]*)]""")
        private val DELETE_ACTION = Regex(""""triggeringElement"\s*:\s*"\.del_kont"([\s\S]*?)"action"\s*:\s*"NATIVE_EXECUTE_PLSQL_CODE"""")
        private val DELETE_SETS = Regex("""\$\('#([A-Za-z0-9_]+)'\)\.val\(\$\(this\.triggeringElement\)\.attr\('cont_id'\)\)""")
        private val IDENTIFIER = Regex(""""ajaxIdentifier"\s*:\s*"([0-9A-F]{16,128})"""")
        private val SUBMITTED = Regex(""""attribute01"\s*:\s*"([^"]*)"""")
        private val ITEM_NAME = Regex("[A-Z0-9_]+")
        private val ITEM_SELECTOR = Regex("#([A-Z0-9_]+)")
        private val NUMBERED = Regex("""^\d+\.\s*""")

        /** Page 26 when its list, its add form and its delete action are all as expected; null otherwise. */
        fun parse(html: String): IsuContactsPage? = runCatching { read(html) }.getOrNull()

        private fun read(html: String): IsuContactsPage? {
            val document = Ksoup.parse(html)
            val ids = document.pageIds() ?: return null
            val scripts = document.select("script").joinToString("\n") { it.data() }

            val addItems = ADD_CALL.find(scripts)?.groupValues?.get(1)
                ?.split(',')?.map { it.trim().removeSurrounding("'") }
                ?.takeIf { items -> items.all(ITEM_NAME::matches) && items.distinct().size == items.size }
                ?: return null
            if (TYPE_ITEM !in addItems || !addItems.containsAll(FIELD_ITEMS.values)) return null
            val select = document.getElementById(TYPE_ITEM)?.takeIf { it.tagName() == "select" } ?: return null
            val typeNames = IsuContactType.entries.associateWith { type ->
                select.select("option").firstOrNull { it.attr("value") == type.code }?.text()?.trim() ?: return null
            }

            val action = DELETE_ACTION.find(scripts)?.groupValues?.get(1) ?: return null
            val target = DELETE_SETS.find(action)?.groupValues?.get(1) ?: return null
            val identifier = IDENTIFIER.find(action)?.groupValues?.get(1) ?: return null
            val selectors = SUBMITTED.find(action)?.groupValues?.get(1)?.split(',')?.map { it.trim() } ?: return null
            val deleteItems = selectors.map { ITEM_SELECTOR.matchEntire(it)?.groupValues?.get(1) ?: return null }
            if (target !in deleteItems) return null

            val served = (addItems + deleteItems).distinct().associateWith { item -> document.servedValue(item) ?: return null }
            val contacts = document.contactRows(typeNames) ?: return null
            return IsuContactsPage(
                ids = ids,
                userId = document.getElementById(USER_ID)?.attr("value")?.trim()?.takeIf { it.isNotEmpty() },
                contacts = contacts,
                addItems = addItems,
                typeItem = TYPE_ITEM,
                fields = FIELD_ITEMS,
                served = served,
                deleteIdentifier = identifier,
                deleteItems = deleteItems,
                deleteTarget = target,
            )
        }

        /**
         * The rows of `table#report_cont_in`: a break row (`td.apex_report_break`) starts a group, a data row holds
         * the value and the delete icon `i.del_kont[cont_id]`. Null when the table is missing or a row is not one of
         * those two.
         */
        private fun Document.contactRows(typeNames: Map<IsuContactType, String>): List<IsuContact>? {
            val table = getElementById("report_cont_in") ?: return if (getElementById("cont_in") != null) emptyList() else null
            var group: String? = null
            val contacts = mutableListOf<IsuContact>()
            for (row in table.select("tr")) {
                if (row.parents().firstOrNull { it.tagName() == "table" } !== table) continue
                if (row.select("th").isNotEmpty()) continue
                val heading = row.selectFirst("td.apex_report_break")
                if (heading != null) {
                    group = heading.text().replace('\u00A0', ' ').trim().replace(NUMBERED, "")
                    continue
                }
                val cells = row.select("td.report_column")
                if (cells.isEmpty()) continue
                val value = cells.first()?.text()?.replace('\u00A0', ' ')?.trim().orEmpty()
                val id = row.selectFirst("i.del_kont")?.attr("cont_id")?.trim()
                // A row without its id cannot be deleted; one without a value means the list is not what this reads.
                if (id.isNullOrEmpty() || !id.all(Char::isDigit) || value.isEmpty()) return null
                val name = group ?: return null
                contacts += IsuContact(id, name, typeNames.entries.firstOrNull { it.value.equals(name, ignoreCase = true) }?.key, value)
            }
            return contacts
        }
    }
}

/** A social network item of page 7's `#esreg` dialog, by its APEX item. */
enum class IsuSocial(val item: String) {
    TELEGRAM("P7_TELEGRAM"),
    VK("P7_E_VK"),
    TWITTER("P7_E_TWITTER"),
    LINKEDIN("P7_E_LINKEDIN"),
    FACEBOOK("P7_E_FB"),
    SKYPE("P7_E_SKYPE"),
    GOOGLE("P7_E_GOOGLE"),
    LIVEJOURNAL("P7_E_LJ"),
}

/**
 * Page 7 as ISU served it: the eight social items ([values], every item present, empty when not set) and its form,
 * replayed for `apex.submit('E_S_SAVE')` with only the social values changed ([saveSubmission]).
 *
 * What the browser does before that submit, read from the page and its scripts on 2026-12-09:
 *
 * - on load, the dynamic actions that run then: a `ready` one sets `P0_CURRENT_URL` to the page's address, and a
 *   `NATIVE_CLEAR` with `executeOnPageInit` clears the consultation items ([ApexForm.afterLoad] replays both);
 * - on the submit, ISU's `override.js` runs `apex.extQueue`, where the biography editor (`Summer.prepare`) cuts its
 *   textarea to 15999 characters and, since `E_S_SAVE` is none of its submits, uploads nothing; then APEX's own
 *   `apex.submit` sets `p_request` and submits `#wwvFlowForm`.
 *
 * Anything else that could change a value before the submit is refused, not guessed: an item this page did not have
 * then, another kind of action on load, a value in a masked field (its mask rewrites it), a biography over the cut.
 */
class IsuSocialPage private constructor(val values: Map<IsuSocial, String>, private val form: ApexForm) {
    val ids: ApexPageIds get() = form.ids

    /** The page's hidden `USER_ID`, the ISU number of the signed-in account; null when the page has none. */
    val userId: String? get() = form.value("USER_ID")?.trim()?.takeIf { it.isNotEmpty() }

    /** The form of `apex.submit('E_S_SAVE')` with [changes] in the social items; null when the form refuses them. */
    fun saveSubmission(changes: Map<IsuSocial, String>, boundary: String): ApexSubmission? =
        form.submission(IsuContactPages.SOCIAL_SAVE, changes.mapKeys { it.key.item }, boundary)

    override fun toString(): String = "IsuSocialPage(redacted)"

    companion object {
        private const val EDITOR_CUT = 15999
        private const val CURRENT_URL = "P0_CURRENT_URL"
        private val SAVE_BUTTON = Regex("""apex\.submit\('${IsuContactPages.SOCIAL_SAVE}'\)""")
        private val MASKED = Regex("""PixelMask\.mask\["([A-Z0-9_]+)"]\s*=""")

        /**
         * The items of page 7's form on 2026-12-09, a student's page; a form with another item is a changed page.
         * Not every page has all of them (regions show by role), so fewer is fine.
         */
        private val KNOWN_ITEMS = setOf(
            "WFAPPNM", "USER_ID", "USER_FIO", "USER_AVA", "USER_HPK", "BCKSTRY", "P0_DEBUG", "P0_USER_ID",
            "P0_STAT_QUAL_URL", "P0_OF_ID", "P0_FAKE_FILE_REQ", "P0_FILE_ID", "P0_PAGE_LOAD_START", CURRENT_URL,
            "DEBUG_MODE_LK_COLLECTION", "P7_REFRESH_SCOPUS", "T_UID", "P0_LOG_CLICK", "P7_E_AB", "P7_E_TWITTER",
            "P7_E_LINKEDIN", "P7_E_VK", "P7_E_FB", "P7_E_SKYPE", "P7_E_GOOGLE", "P7_E_LJ", "P7_TELEGRAM",
            "P7_E_GSCHOLAR_A", "P7_E_GSCHOLAR_ID", "P7_E_GOOGLE_A", "P7_E_GOOGLE_ID", "P7_E_RINC_A", "P7_E_RINC_ID",
            "P7_E_RSCHR_A", "P7_E_RSCHR_ID", "P7_E_RSCHGT_A", "P7_E_RSCHGT_ID", "P7_E_OTH_A", "P7_E_OTH_ID",
            "P7_E_FFLANG", "P7_E_FFLNAME", "P7_E_FFFNAME", "P7_E_FFMNAME", "P7_E_CONSULT_ID", "P7_E_CONSULT_TYPE",
            "P7_E_CONSULT_CHAIR", "P7_E_CONSULT_DATE", "P7_E_CONSULT_TIME", "P7_E_CONSULT_MAX_STUD",
            "P7_E_CONSULT_FORMAT", "P7_E_CONSULT_BUILDING_HIDDENVALUE", "P7_E_CONSULT_ROOM_HIDDENVALUE",
            "P7_E_CONSULT_LINK", "P7_APP_CONS_ID", "P7_H_INDEX", "P7_COL_DOC", "P7_KOL_PARTS", "P7_COL_CIT",
            "P7_RINC_REG", "P7_ID_PROF", "P7_PROFILE_TYPE", "P7_SCOPUS_ID", "P7_RINC_ID", "P7_TASK_ID",
        )

        /**
         * Page 7, served at [url] (what its scripts read as `window.location.href`), when its form replays with
         * confidence and holds every social item; null otherwise.
         */
        fun parse(html: String, url: String): IsuSocialPage? = runCatching { read(html, url) }.getOrNull()

        private fun read(html: String, url: String): IsuSocialPage? {
            val document = Ksoup.parse(html)
            if (document.select("button[onclick]").none { SAVE_BUTTON.containsMatchIn(it.attr("onclick")) }) return null
            // The editor's own cut would change the biography; nothing here cuts a value.
            if (document.select("textarea.summernote-instance").any { it.wholeText().length > EDITOR_CUT }) return null
            val served = ApexForm.parse(html) ?: return null
            if (served.ids.flow != IsuContactPages.APP.toString() || served.ids.page != IsuContactPages.SOCIAL_PAGE.toString()) return null
            if (served.itemIds.any { it == null || it !in KNOWN_ITEMS }) return null
            val scripts = document.select("script").joinToString("\n") { it.data() }
            if (MASKED.findAll(scripts).any { served.value(it.groupValues[1]).orEmpty().isNotEmpty() }) return null
            val load = ApexLoadActions.read(scripts) ?: return null
            if (load.setsCurrentUrl && served.value(CURRENT_URL) == null) return null
            val form = served.afterLoad(load.cleared, if (load.setsCurrentUrl) mapOf(CURRENT_URL to url) else emptyMap())
                ?: return null
            val values = IsuSocial.entries.associateWith { social -> form.textValue(social.item) ?: return null }
            return IsuSocialPage(values, form)
        }
    }
}

/**
 * What a page's dynamic actions do to its items as it loads (`apex.da.gEventList`): the actions that run on page init
 * and those bound to `ready`. Only the kinds read here are known: clearing items, showing or hiding them, a PL/SQL call
 * that returns no item, and a `ready` script whose only setter is ISU's `P0_CURRENT_URL = window.location.href`;
 * anything else makes [read] answer null.
 */
private class ApexLoadActions(val cleared: Set<String>, val setsCurrentUrl: Boolean) {
    companion object {
        private val ACTION = Regex("""\{"eventResult"[\s\S]*?"action"\s*:\s*"([A-Z_]+)"\}""")
        private val ON_INIT = Regex(""""executeOnPageInit"\s*:\s*true""")
        private val AFFECTED = Regex(""""affectedElementsType"\s*:\s*"ITEM"\s*,\s*"affectedElements"\s*:\s*"([A-Z0-9_,]+)"""")
        private val RETURNS = Regex(""""attribute02"\s*:""")
        private val READY = Regex(""""bindEventType"\s*:\s*"ready"\s*,\s*actionList\s*:\s*\[""")
        private val SETTER = Regex("""\.val\(\s*[^)\s]|\${'$'}s\(|\.value\s*=[^=]""")
        private val CURRENT_URL_SETTERS = Regex(
            """\${'$'}\('#P0_CURRENT_URL'\)\.val\(window\.location\.href\);\s*\${'$'}s\('P0_CURRENT_URL',\s*window\.location\.href\);""",
        )
        private val SHOWS = setOf("NATIVE_SHOW", "NATIVE_HIDE")

        fun read(scripts: String): ApexLoadActions? {
            val list = scripts.substringAfter("apex.da.gEventList", missingDelimiterValue = "")
            val cleared = mutableSetOf<String>()
            var currentUrl = false
            // Every action that runs on page init.
            for (action in ACTION.findAll(list)) {
                val text = action.value
                if (!ON_INIT.containsMatchIn(text)) continue
                when (action.groupValues[1]) {
                    "NATIVE_CLEAR" -> cleared += AFFECTED.find(text)?.groupValues?.get(1)?.split(',') ?: return null
                    in SHOWS -> Unit
                    else -> return null
                }
            }
            // Every action bound to the page's `ready`.
            for (ready in READY.findAll(list)) {
                val rest = list.substring(ready.range.last + 1)
                val actions = rest.substring(0, closingBracket(rest) ?: return null)
                for (action in ACTION.findAll(actions)) {
                    val text = action.value
                    when (action.groupValues[1]) {
                        "NATIVE_JAVASCRIPT_CODE" -> {
                            val known = CURRENT_URL_SETTERS.find(text)
                            if (known != null) currentUrl = true
                            if (SETTER.containsMatchIn(text.replace(known?.value.orEmpty(), ""))) return null
                        }
                        "NATIVE_EXECUTE_PLSQL_CODE" -> if (RETURNS.containsMatchIn(text)) return null
                        in SHOWS -> Unit
                        else -> return null
                    }
                }
            }
            return ApexLoadActions(cleared, currentUrl)
        }

        /** Where the action list that [text] starts inside ends: its `]` at depth zero, outside strings. */
        private fun closingBracket(text: String): Int? {
            var depth = 0
            var quote: Char? = null
            var index = 0
            while (index < text.length) {
                val char = text[index]
                when {
                    quote != null && char == '\\' -> index++
                    quote != null && char == quote -> quote = null
                    quote != null -> Unit
                    char == '"' || char == '\'' -> quote = char
                    char == '[' || char == '{' || char == '(' -> depth++
                    char == ']' && depth == 0 -> return index
                    char == ']' || char == '}' || char == ')' -> depth--
                }
                index++
            }
            return null
        }
    }
}

/**
 * What ISU says on a page it answered a submit with: the text of its error messages, as far as the page's own
 * templates mark them (APEX's `htmldbUlErr` and `#apex_error`, the theme's `.t_notification` and `.notification`,
 * Bootstrap's `.alert-danger`); null when the page shows none.
 */
object IsuMessages {
    private const val ERRORS = ".htmldbUlErr, .htmldbStdErr, #apex_error, .t_notification, .notification, .alert-danger"

    fun error(html: String): String? = runCatching {
        Ksoup.parse(html).select(ERRORS)
            .map { it.text().replace('\u00A0', ' ').trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
            .takeIf { it.isNotEmpty() }
    }.getOrNull()

    /**
     * The text of an answer of a page's PL/SQL call (`apex.server`'s JSON): null when it is a JSON object without
     * `error`, the error otherwise; [ANSWER_UNREADABLE] when it is no JSON object at all.
     */
    fun callError(answer: String): String? {
        val text = answer.trim()
        if (text.isEmpty()) return null
        if (!text.startsWith("{") || !text.endsWith("}")) return ANSWER_UNREADABLE
        val error = Regex(""""error"\s*:\s*"((?:\\.|[^"\\])*)"""").find(text) ?: return null
        return error.groupValues[1].replace("\\n", "\n").replace("\\\"", "\"").replace("\\/", "/").replace("\\\\", "\\")
    }

    const val ANSWER_UNREADABLE = "\u0000unreadable"
}

/** The value an item's element (`#id`) holds as served: an input's `value`, a select's chosen option, a textarea's text. */
private fun Document.servedValue(id: String): String? {
    val element = getElementById(id) ?: return null
    return when (element.tagName()) {
        "input" -> element.attr("value")
        "textarea" -> element.wholeText()
        "select" -> element.chosenOption()
        else -> null
    }
}

private fun Element.chosenOption(): String? {
    val options = select("option")
    val chosen = options.lastOrNull { it.hasAttr("selected") } ?: options.firstOrNull() ?: return null
    return if (chosen.hasAttr("value")) chosen.attr("value") else chosen.text()
}

private fun Document.pageIds(): ApexPageIds? {
    fun hidden(id: String) = getElementById(id)?.attr("value")?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
    return ApexPageIds(hidden("pFlowId") ?: return null, hidden("pFlowStepId") ?: return null, hidden("pInstance") ?: return null)
}
