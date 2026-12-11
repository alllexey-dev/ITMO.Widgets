package dev.alllexey.itmowidgets.feature.web.data

import dev.alllexey.itmowidgets.core.testing.testAppDispatchers
import dev.alllexey.itmowidgets.feature.web.domain.WebDownload
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The browser's downloads: only official addresses are fetched, every hop gets its own cookies, the directory keeps
 * one file with a plain name, and a refusal, a foreign redirect or a file over the cap saves nothing.
 */
class WebFileDownloaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val requests = mutableListOf<FakeConnection>()
    private val answers = mutableMapOf<String, Answer>()

    private fun downloader() = WebFileDownloader(
        directory = File(folder.root, "web-files"),
        dispatchers = testAppDispatchers(dispatcher),
        cookies = { url -> "session=${URL(url).host}" },
        open = { url -> FakeConnection(url, answers[url.toString()] ?: Answer(404)).also { requests += it } },
        guessName = { url, disposition, _ ->
            disposition?.substringAfter("filename=", "")?.trim('"')?.ifEmpty { null } ?: url.substringAfterLast('/')
        },
    )

    @Test
    fun savesAnOfficialFileWithThePagesCookiesAndTheNameTheSiteGave() = runTest(dispatcher) {
        answers[FILE] = Answer(200, "pdf".toByteArray(), mapOf("Content-Type" to "application/pdf; charset=binary",
            "Content-Disposition" to "attachment; filename=\"../spravka.pdf\""))

        val saved = downloader().download(WebDownload(FILE, "agent", null, "text/html"))

        assertEquals("spravka.pdf", saved?.file?.name)
        assertEquals("application/pdf", saved?.mimeType)
        assertEquals("pdf", saved?.file?.readText())
        assertEquals(File(folder.root, "web-files"), saved?.file?.parentFile)
        val request = requests.single()
        assertEquals("session=my.itmo.ru", request.sent["Cookie"])
        assertEquals("agent", request.sent["User-Agent"])
        assertFalse(request.instanceFollowRedirects)
    }

    @Test
    fun followsOfficialRedirectsByHandAndGivesEachHostOnlyItsOwnCookies() = runTest(dispatcher) {
        answers[FILE] = Answer(302, headers = mapOf("Location" to "https://isu.ifmo.ru/files/a.txt"))
        answers["https://isu.ifmo.ru/files/a.txt"] = Answer(200, "a".toByteArray())

        val saved = downloader().download(WebDownload(FILE, null, null, "text/plain"))

        assertEquals("a.txt", saved?.file?.name)
        assertEquals("text/plain", saved?.mimeType)
        assertEquals(listOf("session=my.itmo.ru", "session=isu.ifmo.ru"), requests.map { it.sent["Cookie"] })
    }

    @Test
    fun aForeignAddressOrRedirectIsNeverAsked() = runTest(dispatcher) {
        answers[FILE] = Answer(302, headers = mapOf("Location" to "https://example.invalid/a.txt"))

        assertNull(downloader().download(WebDownload(FILE, null, null, null)))
        assertEquals(listOf(FILE), requests.map { it.url.toString() })

        requests.clear()
        for (url in listOf("https://example.invalid/a", "http://my.itmo.ru/a", "blob:https://my.itmo.ru/1", "data:text/plain,a")) {
            assertNull(url, downloader().download(WebDownload(url, null, null, null)))
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun aRefusalAnEndlessRedirectAndAFileOverTheCapSaveNothing() = runTest(dispatcher) {
        assertNull(downloader().download(WebDownload(FILE, null, null, null)))

        answers[FILE] = Answer(302, headers = mapOf("Location" to FILE))
        assertNull(downloader().download(WebDownload(FILE, null, null, null)))

        answers[FILE] = Answer(200, "x".toByteArray(), length = WebFileDownloader.MAX_BYTES + 1)
        assertNull(downloader().download(WebDownload(FILE, null, null, null)))

        answers[FILE] = Answer(200, failure = IOException("reset"))
        assertNull(downloader().download(WebDownload(FILE, null, null, null)))
        assertTrue(File(folder.root, "web-files").listFiles().isNullOrEmpty())
    }

    @Test
    fun theDirectoryKeepsOnlyTheLastFileAndClearEmptiesIt() = runTest(dispatcher) {
        val downloader = downloader()
        answers[FILE] = Answer(200, "1".toByteArray())
        answers[OTHER] = Answer(200, "2".toByteArray())

        downloader.download(WebDownload(FILE, null, null, null))
        downloader.download(WebDownload(OTHER, null, null, null))
        assertEquals(listOf("other.bin"), File(folder.root, "web-files").list()?.toList())

        downloader.clear()
        assertTrue(File(folder.root, "web-files").list().isNullOrEmpty())
    }

    @Test
    fun fileNamesArePlain() {
        assertEquals("a.pdf", WebFileDownloader.safeName("../../a.pdf"))
        assertEquals("a.pdf", WebFileDownloader.safeName("c:\\docs\\a.pdf"))
        assertEquals("hidden", WebFileDownloader.safeName(".hidden"))
        assertEquals("file", WebFileDownloader.safeName("  "))
        assertEquals("ab.txt", WebFileDownloader.safeName("a\u0000b?.txt"))
        val long = WebFileDownloader.safeName("x".repeat(300) + ".docx")
        assertEquals(120, long.length)
        assertTrue(long.endsWith(".docx"))
    }

    private class Answer(
        val code: Int,
        val body: ByteArray = ByteArray(0),
        val headers: Map<String, String> = emptyMap(),
        val length: Long? = null,
        val failure: IOException? = null,
    )

    private class FakeConnection(url: URL, private val answer: Answer) : HttpURLConnection(url) {
        val sent = mutableMapOf<String, String>()
        override fun setRequestProperty(key: String, value: String) { sent[key] = value }
        override fun getResponseCode(): Int = answer.code
        override fun getHeaderField(name: String): String? = answer.headers[name]
        override fun getContentType(): String? = answer.headers["Content-Type"]
        override fun getContentLengthLong(): Long = answer.length ?: answer.body.size.toLong()
        override fun getInputStream(): InputStream = answer.failure?.let { throw it } ?: ByteArrayInputStream(answer.body)
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
    }

    private companion object {
        const val FILE = "https://my.itmo.ru/files/file.bin"
        const val OTHER = "https://my.itmo.ru/files/other.bin"
    }
}
