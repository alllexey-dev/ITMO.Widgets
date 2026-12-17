package dev.alllexey.itmowidgets.feature.requests

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.files.AttachmentFiles
import dev.alllexey.itmowidgets.core.files.AttachmentFolder
import dev.alllexey.itmowidgets.core.files.AttachmentFolders
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.data.RequestFormRepositoryImpl
import dev.alllexey.itmowidgets.feature.requests.data.RequestsFileStore
import dev.alllexey.itmowidgets.feature.requests.data.RequestsRepositoryImpl
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestsBellEvents
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.IOException
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * Requests over the real MyItmoApi client on a `MockEngine`: my.itmo.ru answers [MY] with [answer], a request's
 * details with [details] and its print file with [downloads]; the stored token outlives every test. A fixed [clock]
 * (15 December 2026, 12:00 in Moscow), and a fake file system and print-file folder ([saved]) that outlive a
 * [repository] as the device's files outlive the process. [offline] makes every request fail before an answer.
 */
class RequestsHarness(private val dispatcher: CoroutineDispatcher, demo: Boolean = false) {
    val clock = FakeClock(Instant.parse("2026-12-15T09:00:00Z"))

    /** The academic time over [clock], in Moscow. */
    val time = object : AcademicTimeProvider {
        override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

        override fun today(): LocalDate = now().toLocalDateTime(timeZone).date

        override fun now(): Instant = clock.now()
    }
    val files: FileSystem = FakeFileSystem()
    val requests = mutableListOf<HttpRequestData>()
    var answer: String? = null

    /** The JSON of `my/{id}` by request id. */
    val details = mutableMapOf<Long, String>()

    /** The bytes of `my/{id}/download` by print file id. */
    val downloads = mutableMapOf<Long, ByteArray>()

    /** The print-file folder of the requests: the one file saved last, as the platform keeps it. */
    val saved = SavedFiles()
    var offline = false
    var isu: Int? = OWNER
    val demoMode = FakeDemoMode(active = demo)

    /** The native form's answers: the catalog, templates by id, dictionaries by id and `dep`, `form_update`. */
    var catalog: String? = null
    val templates = mutableMapOf<Long, String>()
    val dictionaries = mutableMapOf<Pair<Long, String?>, String>()
    var formUpdate: (String) -> String = { fixture("form/form-update-null.json") }

    /** The v2 forms; null answers with a server error. */
    var formsV2: String? = EMPTY_LIST

    /** Dictionary answers to a search by `(dictionary, q)`; a search without one gets a server error. */
    val searches = mutableMapOf<Pair<Long, String>, String>()

    /** The answer to an upload; null fails the test. Uploads are counted in [paths] as [UPLOAD]. */
    var upload: (suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData)? = null

    /** The bytes of a template attachment by file id, and of a submitted request's file by its `data`. */
    val templateFiles = mutableMapOf<String, ByteArray>()
    val enteredFiles = mutableMapOf<String, ByteArray>()

    /** The answer to `send`; null fails the test, so no test files a request it did not mean to. */
    var send: (suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData)? = null

    /** The answer to the cancel (`DELETE my/{id}`); null fails the test, so no test withdraws a request by accident. */
    var cancel: (suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData)? = null

    /** The JSON bodies sent, by path. */
    val bodies = mutableListOf<Pair<String, String>>()

    /** Runs once before the next my.itmo answer is sent, then clears itself: sign-out while a request is on its way. */
    var beforeAnswer: (suspend () -> Unit)? = null

    // On the test's dispatcher, so `advanceUntilIdle` waits for the answers too.
    private val engine = MockEngine(
        MockEngineConfig().apply {
            dispatcher = this@RequestsHarness.dispatcher
            addHandler { request ->
                requests += request
                if (offline) throw IOException("offline")
                beforeAnswer?.let { beforeAnswer = null; it() }
                val path = request.url.encodedPath
                val download = DOWNLOAD.matchEntire(path)?.groupValues?.get(1)?.toLong()
                val details = DETAILS.matchEntire(path)?.groupValues?.get(1)?.toLong()
                val template = TEMPLATE.matchEntire(path)?.groupValues?.get(1)?.toLong()
                val dictionary = DICTIONARY.matchEntire(path)?.groupValues?.get(1)?.toLong()
                (request.body as? TextContent)?.let { bodies += path to it.text }
                when {
                    request.url.host != "my.itmo.ru" -> throw AssertionError("Unexpected host ${request.url.host}")
                    path == MY -> respondJson(answer ?: throw AssertionError("No answer for $MY"))
                    path == CATALOG -> respondJson(catalog ?: throw AssertionError("No catalog"))
                    path == FORM_UPDATE -> respondJson(formUpdate((request.body as TextContent).text))
                    path == FORMS_V2 -> formsV2?.let { respondJson(it) } ?: respond("", HttpStatusCode.InternalServerError)
                    path == UPLOAD -> (upload ?: throw AssertionError("Unexpected upload"))(request)
                    path.startsWith(TEMPLATE_FILE) -> respondFile(templateFiles[path.removePrefix(TEMPLATE_FILE)])
                    path.startsWith(ENTERED_FILE) -> respondFile(enteredFiles[path.removePrefix(ENTERED_FILE)])
                    dictionary != null && !request.url.parameters["q"].isNullOrEmpty() -> respondJson(
                        searches[dictionary to request.url.parameters["q"]!!] ?: return@addHandler respond("", HttpStatusCode.InternalServerError),
                    )
                    path == SEND -> (send ?: throw AssertionError("Unexpected send"))(request)
                    request.method == HttpMethod.Delete && details != null ->
                        (cancel ?: throw AssertionError("Unexpected cancel of $details"))(request)
                    template != null -> respondJson(templates[template] ?: throw AssertionError("No template $template"))
                    dictionary != null -> respondJson(
                        dictionaries[dictionary to request.url.parameters["dep"]]
                            ?: throw AssertionError("No dictionary $dictionary for ${request.url.parameters["dep"]}"),
                    )
                    download != null -> respond(
                        downloads[download] ?: throw AssertionError("No file $download"),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/pdf"),
                    )
                    details != null -> respondJson(this@RequestsHarness.details[details] ?: throw AssertionError("No request $details"))
                    else -> throw AssertionError("Unexpected MyITMO request $path")
                }
            }
        },
    )

    private fun MockRequestHandleScope.respondFile(bytes: ByteArray?) =
        if (bytes == null) respond("", HttpStatusCode.NotFound) else respond(bytes, HttpStatusCode.OK)

    private val client = MyItmoClient(
        MyItmoConfiguration.DEFAULT,
        storage = InMemoryTokenStorage(TokenSet("stored-access", clock.now() + 365.days, "stored-refresh", clock.now() + 365.days, "header.payload.signature")),
        engine = engine,
        clock = clock,
    )

    private val user = object : CurrentUserProvider {
        override suspend fun getCurrentUser(): CurrentUser? = CurrentUser(isu, null, null)
    }

    val dispatchers = AppDispatchers(io = dispatcher, default = dispatcher, main = dispatcher)

    /** The bell events every [repository] of the test writes. */
    val bell = RequestsBellEvents(AtomicTextFile("/no-backup/requests_bell.json".toPath(), files), clock, dispatchers)

    /** A new repository over the same files: a restart of the app. */
    fun repository() = RequestsRepositoryImpl(
        client,
        demoMode,
        RequestsFileStore("/no-backup/requests".toPath(), files),
        bell,
        user,
        clock,
        dispatchers,
        AttachmentFolders { folder ->
            check(folder == AttachmentFolder.REQUESTS) { "Requests saved into $folder" }
            saved
        },
    )

    /** The native form's repository over [requests], the list's repository. */
    fun formRepository(requests: RequestsRepositoryImpl) = RequestFormRepositoryImpl(client, demoMode, requests, dispatchers)

    /** my.itmo answers [MY] with the fixture [name]. */
    fun answers(name: String) {
        answer = fixture(name)
    }

    /** my.itmo answers `my/{id}` with the fixture [name]. */
    fun details(id: Long, name: String) {
        details[id] = fixture(name)
    }

    fun paths(): List<String> = requests.filter { it.url.host == "my.itmo.ru" }.map { it.url.encodedPath }

    /** The cancels sent: `DELETE my/{id}`. */
    fun cancels(): Int = requests.count { it.method == HttpMethod.Delete }

    fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/myitmo/requests/$name")) { "No fixture $name" }
            .use { it.readBytes().decodeToString() }

    /** Keeps only the last saved file, as `AndroidAttachmentFiles` and `IosAttachmentFiles` do. */
    class SavedFiles : AttachmentFiles {
        /** The saved file's name, MIME type and bytes; null when nothing is saved. */
        var file: Triple<String, String, ByteArray>? = null
        var cleared = 0

        override suspend fun save(name: String, mimeType: String, bytes: ByteArray): String {
            file = Triple(name, mimeType, bytes)
            return "content://test.files/requests/$name"
        }

        override suspend fun clear() {
            file = null
            cleared++
        }
    }

    private class InMemoryTokenStorage(private var tokens: TokenSet?) : TokenStorage {

        override suspend fun read(): TokenSet? = tokens

        override suspend fun write(tokens: TokenSet?) {
            this.tokens = tokens
        }
    }

    companion object {
        const val OWNER = 100001
        const val MY = "/api/requests/my"
        private val DETAILS = Regex("/api/requests/my/(\\d+)")
        private val DOWNLOAD = Regex("/api/requests/my/(\\d+)/download")
        const val CATALOG = "/api/requests/all"
        const val FORM_UPDATE = "/api/requests/form_update"
        const val SEND = "/api/requests/send"
        const val FORMS_V2 = "/api/requests/v2/forms"
        const val UPLOAD = "/api/requests/upload"
        const val TEMPLATE_FILE = "/api/requests/file/"
        const val ENTERED_FILE = "/api/requests/files/my/"
        const val EMPTY_LIST = """{"error_code": 0, "error_message": null, "result": []}"""
        private val TEMPLATE = Regex("/api/requests/(\\d+)")
        private val DICTIONARY = Regex("/api/requests/dict/(\\d+)")
    }
}
