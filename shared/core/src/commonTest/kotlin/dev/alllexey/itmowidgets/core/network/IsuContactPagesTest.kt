package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.DELETE_IDENTIFIER
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.PAGE_7_URL
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.SESSION
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.USER
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.contactsPage
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.group
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.row
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures.socialPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ISU's contact pages over hand-made fixtures of their 2026-12-09 shape: what is read, and the requests built. */
class IsuContactPagesTest {

    @Test
    fun page26ListsEveryKindWithItsIdAndTheUntitledGroup() {
        val page = assertNotNull(IsuContactsPage.parse(contactsPage()))

        assertEquals(ApexPageIds("2437", "26", SESSION), page.ids)
        assertEquals(USER, page.userId)
        assertEquals(
            listOf(
                Row("9100001", "E-mail", IsuContactType.EMAIL, "anna.example@example.com"),
                Row("9100002", "E-mail", IsuContactType.EMAIL, "a.example@example.org"),
                Row("9100003", "Сайт", IsuContactType.WEB, "example.com/anna"),
                Row("9100004", "Телефон", IsuContactType.PHONE, "+7(921)000-00-00"),
                Row("9100005", "", null, "anna_example"),
            ),
            page.contacts.map { Row(it.id, it.group, it.type, it.value) },
        )
    }

    @Test
    fun aRegionWithoutItsTableIsAnEmptyList() {
        assertEquals(emptyList(), assertNotNull(IsuContactsPage.parse(contactsPage(rows = null))).contacts)
    }

    @Test
    fun aChangedPage26IsNotRead() {
        val changed = listOf(
            "the add call names no type" to contactsPage(addParams = "'P26_CONT_WEB', 'P26_CONT_EMAIL', 'P26_CONT_PHONE'"),
            "the add call names an item twice" to contactsPage(addParams = "'P26_CONT_TYPE', 'P26_CONT_TYPE', 'P26_CONT_WEB', 'P26_CONT_EMAIL', 'P26_CONT_PHONE'"),
            "the add call names an item the page lacks" to contactsPage(addParams = "${IsuContactFixtures.ADD_PARAMS}, 'P26_CONT_NEW'"),
            "the delete submits another item" to contactsPage(deleteSubmits = "#P26_CONT_OTHER"),
            "the delete submits no selector" to contactsPage(deleteSubmits = "P26_CONT_ID"),
            "the type select lacks the phone" to contactsPage(typeOptions = """<option value="email">E-mail</option><option value="web">Сайт</option>"""),
            "a row has no id" to contactsPage(rows = group("2. E-mail") + """<tr><td class="report_column">x@example.com</td><td class="report_column"></td></tr>"""),
            "a row has a non-numeric id" to contactsPage(rows = group("2. E-mail") + row(1, "x@example.com").replace("cont_id=\"1\"", "cont_id=\"x1\"")),
            "a row comes before any group" to contactsPage(rows = row(9100001, "x@example.com")),
            "a row is empty" to contactsPage(rows = group("2. E-mail") + row(9100001, "")),
            "no contacts region" to contactsPage(rows = null).replace("id=\"cont_in\"", "id=\"other\""),
            "not ISU at all" to "<html><body>Сервис недоступен</body></html>",
        )
        changed.forEach { (why, html) -> assertNull(IsuContactsPage.parse(html), why) }
    }

    @Test
    fun theAddCallIsHtmldbGetsBodyWithTheTypeAndTheServedValuesOfTheOtherFields() {
        val page = assertNotNull(IsuContactsPage.parse(contactsPage()))

        val email = page.addCall(IsuContactType.EMAIL, "анна@пример.рф")
        assertEquals(
            "p_request=APPLICATION_PROCESS%3DADD_CONT&p_instance=$SESSION&p_flow_id=2437&p_flow_step_id=26" +
                "&p_arg_names=P26_CONT_TYPE&p_arg_values=email&p_arg_names=P26_CONT_WEB&p_arg_values=" +
                "&p_arg_names=P26_CONT_EMAIL&p_arg_values=анна%40пример%2Eрф&p_arg_names=P26_CONT_PHONE&p_arg_values=7" +
                "&p_arg_names=P26_CONT_PERSONA&p_arg_values=",
            email.body,
        )
        assertFalse(email.script)
        assertEquals("application/x-www-form-urlencoded", email.contentType)

        assertEquals(
            "p_request=APPLICATION_PROCESS%3DADD_CONT&p_instance=$SESSION&p_flow_id=2437&p_flow_step_id=26" +
                "&p_arg_names=P26_CONT_TYPE&p_arg_values=phone&p_arg_names=P26_CONT_WEB&p_arg_values=" +
                "&p_arg_names=P26_CONT_EMAIL&p_arg_values=&p_arg_names=P26_CONT_PHONE&p_arg_values=%2B7(921)123-45-67" +
                "&p_arg_names=P26_CONT_PERSONA&p_arg_values=",
            page.addCall(IsuContactType.PHONE, "+7(921)123-45-67").body,
        )
        assertTrue(
            "&p_arg_names=P26_CONT_TYPE&p_arg_values=web&p_arg_names=P26_CONT_WEB&p_arg_values=https%3A%2F%2Fexample%2Ecom%2Fa%20b%3Fq%3D1%26r%3D%232" in
                page.addCall(IsuContactType.WEB, "https://example.com/a b?q=1&r=#2").body,
        )
    }

    @Test
    fun theDeleteCallIsTheDynamicActionsPluginCallWithTheRowsId() {
        val page = assertNotNull(IsuContactsPage.parse(contactsPage()))

        val delete = assertNotNull(page.deleteCall("9100003"))
        assertEquals(
            "p_request=PLUGIN%3D$DELETE_IDENTIFIER&p_flow_id=2437&p_flow_step_id=26&p_instance=$SESSION&p_debug=" +
                "&p_arg_names=P26_CONT_ID&p_arg_values=9100003",
            delete.body,
        )
        assertTrue(delete.script)
        assertEquals("application/x-www-form-urlencoded; charset=UTF-8", delete.contentType)
        assertNull(page.deleteCall("9100999"), "a contact the page does not list")
    }

    @Test
    fun aDeleteThatSubmitsMoreItemsSendsTheirServedValuesNamesFirst() {
        val page = assertNotNull(IsuContactsPage.parse(contactsPage(deleteSubmits = "#P26_CONT_ID,#P26_CONT_PHONE")))

        assertTrue(
            assertNotNull(page.deleteCall("9100001")).body
                .endsWith("&p_arg_names=P26_CONT_ID&p_arg_names=P26_CONT_PHONE&p_arg_values=9100001&p_arg_values=7"),
        )
    }

    @Test
    fun page7ReadsTheSocialItems() {
        val page = assertNotNull(IsuSocialPage.parse(socialPage(), PAGE_7_URL))

        assertEquals(ApexPageIds("2437", "7", SESSION), page.ids)
        assertEquals(USER, page.userId)
        assertEquals("anna_example", page.values[IsuSocial.TELEGRAM])
        assertEquals(IsuSocial.entries.toSet(), page.values.keys)
        assertTrue(IsuSocial.entries.filter { it != IsuSocial.TELEGRAM }.all { page.values[it] == "" })
    }

    @Test
    fun theSaveReplaysTheFormAsTheBrowserLeavesItWithOnlyTheChangedSocialItems() {
        val page = assertNotNull(IsuSocialPage.parse(socialPage(), PAGE_7_URL))

        val save = assertNotNull(page.saveSubmission(mapOf(IsuSocial.VK to "https://vk.com/анна", IsuSocial.TELEGRAM to ""), BOUNDARY))

        assertEquals("multipart/form-data; boundary=$BOUNDARY", save.contentType)
        val expected = listOf(
            "p_flow_id" to "2437",
            "p_flow_step_id" to "7",
            "p_instance" to SESSION,
            "p_page_submission_id" to "81234567890123",
            "p_request" to "E_S_SAVE",
            "p_arg_names" to "61000000000001", "p_t01" to "Личный кабинет", "p_arg_checksums" to "61000000000001_AB12CD34EF56",
            "p_arg_names" to "61000000000002", "p_t02" to USER, "p_arg_checksums" to "61000000000002_0123456789AB",
            "p_arg_names" to "61000000000003", FILE to "p_t03",
            // The page's `ready` action writes the address into the hidden item.
            "p_arg_names" to "61000000000004", "p_t04" to PAGE_7_URL,
            // A browser sends a textarea's line breaks as CRLF.
            "p_arg_names" to "61000000000005", "p_t05" to "Учусь на ИТМО.\r\nЛюблю «задачи».",
            // The checked checkbox; the unchecked one and the one without a name are not sent.
            "f01" to "1",
            "p_arg_names" to "61000000000006", "p_t06" to "",
            "p_arg_names" to "61000000000007", "p_t07" to "https://vk.com/анна",
            "p_arg_names" to "61000000000008", "p_t08" to "",
            "p_arg_names" to "61000000000009", "p_t09" to "",
            "p_arg_names" to "61000000000010", "p_t10" to "",
            "p_arg_names" to "61000000000011", "p_t11" to "",
            "p_arg_names" to "61000000000012", "p_t12" to "",
            "p_arg_names" to "61000000000013", "p_t13" to "",
            "p_arg_names" to "61000000000014", "p_t14" to "",
            // The disabled input is not sent; its name before it is.
            "p_arg_names" to "61000000000015",
            // The consultation items as the page's clear on load leaves them: the select back on its first option.
            "p_arg_names" to "61000000000016", "p_t16" to "",
            "p_arg_names" to "61000000000017", "p_t17" to "1",
            "p_arg_names" to "61000000000018", "p_t18" to "",
            "p_arg_names" to "61000000000019", "p_t19" to "",
            "p_arg_names" to "61000000000020", "p_t20" to "",
            "p_md5_checksum" to "",
            "p_page_checksum" to "F1E2D3C4B5A69788",
        )
        assertEquals(multipart(expected), save.body.decodeToString())
    }

    @Test
    fun theMultipartBodyIsWrittenAsBrowsersWriteIt() {
        val page = assertNotNull(IsuSocialPage.parse(socialPage(), PAGE_7_URL))
        val body = assertNotNull(page.saveSubmission(emptyMap(), BOUNDARY)).body.decodeToString()

        assertTrue(body.startsWith("--$BOUNDARY\r\nContent-Disposition: form-data; name=\"p_flow_id\"\r\n\r\n2437\r\n--$BOUNDARY\r\n"))
        assertTrue("Content-Disposition: form-data; name=\"p_t03\"; filename=\"\"\r\nContent-Type: application/octet-stream\r\n\r\n\r\n" in body)
        assertTrue(body.endsWith("--$BOUNDARY--\r\n"))
        assertTrue("name=\"p_t13\"\r\n\r\nanna_example\r\n" in body, "an unchanged item keeps its value")
    }

    @Test
    fun aChangedPage7IsNotReplayed() {
        val refused = listOf(
            "an item the page never had" to socialPage(
                extraItem = """<input type="hidden" name="p_arg_names" value="61000000000099" /><input type="text" id="P7_NEW_THING" name="p_t99" value="" />""",
            ),
            "a masked field with a value its mask would rewrite" to socialPage(consultTime = "1230"),
            "another script on ready that sets an item" to socialPage(readyScript = "\$s('P7_E_VK', 'x');"),
            "a ready script that writes a value" to socialPage(readyScript = "\$('#P7_E_VK').val('x');"),
            "a biography the editor would cut" to socialPage(biography = "a".repeat(16_000)),
            "a page without the save button" to socialPage().replace("apex.submit('E_S_SAVE')", "apex.submit('E_R_SAVE')"),
            "a second form" to socialPage().replace("</body>", "<form id=\"other\"><input name=\"x\"></form></body>"),
            "a control outside the form" to socialPage().replace("</body>", "<input name=\"x\" value=\"1\"></body>"),
            "another page" to socialPage().replace("name=\"p_flow_step_id\" value=\"7\"", "name=\"p_flow_step_id\" value=\"8\""),
            "an item that is not a text input" to socialPage().replace("type=\"text\" id=\"P7_E_SKYPE\"", "type=\"number\" id=\"P7_E_SKYPE\""),
        )
        refused.forEach { (why, html) -> assertNull(IsuSocialPage.parse(html, PAGE_7_URL), why) }
    }

    @Test
    fun aSaveWithALineBreakOrAnItemThatIsNotSocialIsRefused() {
        val page = assertNotNull(IsuSocialPage.parse(socialPage(), PAGE_7_URL))

        assertNull(page.saveSubmission(mapOf(IsuSocial.VK to "a\nb"), BOUNDARY))
    }

    @Test
    fun isuMessagesAreReadFromTheTemplatesAndTheCallAnswers() {
        assertEquals(
            "Неверный формат\nПовторите",
            IsuMessages.error("""<div class="t_notification"><ul class="htmldbUlErr"><li>Неверный&nbsp;формат</li></ul></div><div id="apex_error">Повторите</div>"""),
        )
        assertNull(IsuMessages.error(socialPage()))

        assertNull(IsuMessages.callError("{}"))
        assertNull(IsuMessages.callError("""{"item":[]}"""))
        assertNull(IsuMessages.callError(""))
        assertEquals("ORA-20001: нельзя \"удалить\"", IsuMessages.callError("""{"error":"ORA-20001: нельзя \"удалить\""}"""))
        assertEquals(IsuMessages.ANSWER_UNREADABLE, IsuMessages.callError("<html>login</html>"))
    }

    private data class Row(val id: String, val group: String, val type: IsuContactType?, val value: String)

    private fun multipart(fields: List<Pair<String, String>>): String = buildString {
        fields.forEach { (name, value) ->
            append("--").append(BOUNDARY).append("\r\n")
            if (name == FILE) {
                append("Content-Disposition: form-data; name=\"").append(value).append("\"; filename=\"\"\r\n")
                append("Content-Type: application/octet-stream\r\n\r\n\r\n")
            } else {
                append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n").append(value).append("\r\n")
            }
        }
        append("--").append(BOUNDARY).append("--\r\n")
    }

    private companion object {
        const val BOUNDARY = "----WebKitFormBoundaryAbCdEfGhIjKlMnOp"
        const val FILE = "\u0000file"
    }
}
