package dev.alllexey.itmowidgets.feature.mycontacts.data

import dev.alllexey.itmowidgets.core.network.IsuWebClient
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.testing.IsuContactFixtures
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException

/**
 * ISU's pages 26 and 7 over a [MockEngine], with the user's contacts as state: `ADD_CONT` adds a row, the delete
 * action's call removes one, a submit of page 7 sets the social networks it carries. Every page is the anonymized
 * fixture of [IsuContactFixtures]; [requests] are every request in order.
 */
internal class FakeIsuContacts {
    val rows = mutableListOf(
        Row(9100001, EMAIL, "anna.example@example.com"),
        Row(9100002, EMAIL, "a.example@example.org"),
        Row(9100003, SITE, "example.com/anna"),
        Row(9100004, PHONE, "+7(921)000-00-00"),
        Row(9100005, UNTITLED, "anna_example"),
    )

    /** Page 7's social items by their `p_t` name: Telegram is `p_t13`, VK `p_t07`. */
    val social = mutableMapOf(TELEGRAM to "anna_example", VK to "")

    val requests = mutableListOf<HttpRequestData>()
    var cookie: String? = "KEYCLOAK_IDENTITY=sso"
    var signIns = 0

    /** What `ADD_CONT` answers; anything but `OK` adds nothing. */
    var addAnswer = "OK"

    /** What the delete call answers (ISU answers an empty body); an answer with `error` deletes nothing. */
    var deleteAnswer = ""

    /** A submit of page 7 changes nothing and answers with this page at `wwv_flow.accept` itself. */
    var submitRefusal: String? = null

    /** A submit of page 7 is taken, but ISU keeps the old values. */
    var submitIgnored = false

    /** The next page requests answer ITMO.ID's sign-in form: the session is lost. */
    var losesSession = 0

    var contactsPage: (String?) -> String = { IsuContactFixtures.contactsPage(it) }
    var socialPage: () -> String = {
        IsuContactFixtures.socialPage(telegram = social.getValue(TELEGRAM))
            .replace("""id="P7_E_VK" name="p_t07" class="text_field" value=""""", """id="P7_E_VK" name="p_t07" class="text_field" value="${social.getValue(VK)}"""")
    }
    var offline = false

    private var nextId = 9100100

    val client: IsuWebClient
        get() = IsuWebClient(MockEngine { request -> requests += request; answer(request) }, Cookies())

    /** The posts that change something: `ADD_CONT`, the delete call, the submit of page 7. */
    val changes: List<String>
        get() = requests.filter { it.url.encodedPath.endsWith("wwv_flow.show") || it.url.encodedPath.endsWith("wwv_flow.accept") }
            .map { request ->
                val body = request.bodyText()
                when {
                    "ADD_CONT" in body -> "add " + arguments(body).getValue("P26_CONT_TYPE")
                    "PLUGIN" in body -> "delete " + arguments(body).getValue("P26_CONT_ID")
                    else -> "save"
                }
            }

    fun HttpRequestData.bodyText(): String = (body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()

    private fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        if (offline) throw IOException("offline")
        val url = request.url.toString()
        val query = request.url.encodedQuery.decodeURLQueryComponent()
        return when {
            url == "$APEX/f?p=2143:1" -> redirect(AUTH)
            request.url.host == "id.itmo.ru" -> redirect("$APEX/f?p=2143:1:${IsuContactFixtures.SESSION}").also { signIns++ }
            url == "$APEX/f?p=2143:1:${IsuContactFixtures.SESSION}" -> respond("<html>portal</html>")
            losesSession > 0 && query.startsWith("p=2437:") -> respond("""<form id="kc-form-login"></form>""").also { losesSession-- }
            query.startsWith("p=2437:26:${IsuContactFixtures.SESSION}") -> respond(contactsPage(rowsHtml()))
            query.startsWith("p=2437:7:${IsuContactFixtures.SESSION}") -> respond(socialPage())
            request.url.encodedPath.endsWith("wwv_flow.show") -> respond(call(request.bodyText()))
            request.url.encodedPath.endsWith("wwv_flow.accept") -> submit(request.bodyText())
            else -> error("Unexpected request")
        }
    }

    private fun call(body: String): String {
        val arguments = arguments(body)
        if ("ADD_CONT" in body) {
            if (addAnswer != "OK") return addAnswer
            val type = arguments.getValue("P26_CONT_TYPE")
            val value = when (type) {
                "email" -> arguments.getValue("P26_CONT_EMAIL")
                // ISU stores a site without its scheme.
                "web" -> arguments.getValue("P26_CONT_WEB").removePrefix("https://").removePrefix("http://")
                else -> arguments.getValue("P26_CONT_PHONE")
            }
            rows += Row(nextId++, mapOf("email" to EMAIL, "web" to SITE, "phone" to PHONE).getValue(type), value)
            return "OK"
        }
        if ("\"error\"" !in deleteAnswer) rows.removeAll { it.id.toString() == arguments.getValue("P26_CONT_ID") }
        return deleteAnswer
    }

    private fun MockRequestHandleScope.submit(body: String): HttpResponseData {
        submitRefusal?.let { return respond("""<html><div class="htmldbUlErr">$it</div></html>""") }
        if (!submitIgnored) {
            social.keys.toList().forEach { name ->
                Regex("""name="$name"\r\n\r\n(.*?)\r\n--""").find(body)?.let { social[name] = it.groupValues[1] }
            }
        }
        return redirect("$APEX/f?p=2437:7:${IsuContactFixtures.SESSION}::NO::")
    }

    private fun rowsHtml(): String? = rows.takeIf { it.isNotEmpty() }
        ?.groupBy { it.group }
        ?.entries
        ?.sortedBy { listOf(EMAIL, SITE, PHONE, UNTITLED).indexOf(it.key) }
        ?.joinToString("\n") { (group, rows) ->
            (listOf(IsuContactFixtures.group(group)) + rows.map { IsuContactFixtures.row(it.id, it.value) }).joinToString("\n")
        }

    private fun MockRequestHandleScope.redirect(location: String): HttpResponseData =
        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, location))

    private inner class Cookies : ItmoIdCookies {
        override suspend fun cookieHeader(url: String): String? = cookie

        override suspend fun store(url: String, setCookies: List<String>) = Unit
    }

    data class Row(val id: Int, val group: String, val value: String)

    companion object {
        const val APEX = "https://isu.ifmo.ru/pls/apex"
        const val AUTH = "https://id.itmo.ru/auth/realms/itmo/protocol/openid-connect/auth?client_id=isu"
        const val EMAIL = "2. E-mail"
        const val SITE = "3. Сайт"
        const val PHONE = "4. Телефон"
        const val UNTITLED = "&nbsp;"
        const val TELEGRAM = "p_t13"
        const val VK = "p_t07"

        /** The `p_arg_names` / `p_arg_values` pairs of a form-encoded call, decoded. */
        fun arguments(body: String): Map<String, String> {
            val pairs = body.split("&").map { it.substringBefore("=") to it.substringAfter("=").decodeURLQueryComponent() }
            val names = pairs.filter { it.first == "p_arg_names" }.map { it.second }
            val values = pairs.filter { it.first == "p_arg_values" }.map { it.second }
            return names.zip(values).toMap()
        }
    }
}
