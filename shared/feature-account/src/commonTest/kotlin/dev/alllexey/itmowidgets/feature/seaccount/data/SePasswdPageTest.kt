package dev.alllexey.itmowidgets.feature.seaccount.data

import dev.alllexey.itmowidgets.core.network.SeWebException
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The page `se.ifmo.ru/passwd/` in the shape it had on 2026-12-07, with synthetic values. */
class SePasswdPageTest {

    @Test
    fun readsTheLoginAndThePassword() {
        assertEquals(SeAccountAccess.Ready(SeCredentials("s123456", "Abcd(1234")), SePasswdPage.parse(page(), owner = 123456))
    }

    @Test
    fun readsThePageAsABrowserShowsIt() {
        val dom = """
            <h3>Student Name</h3><br>
            <p><table><tbody>
            <tr><td>Username</td><td><b><tt>s123456</tt></b></td></tr>
            <tr><td>Password</td><td><b><tt>Abcd(1234</tt></b></td></tr>
            </tbody></table>
        """.trimIndent()

        assertEquals(SeAccountAccess.Ready(SeCredentials("s123456", "Abcd(1234")), SePasswdPage.parse(dom, owner = 123456))
    }

    @Test
    fun decodesEntitiesAndKeepsPunctuation() {
        val access = SePasswdPage.parse(page(password = " a&amp;b&lt;c&#62;;)(!% "), owner = 123456)

        assertEquals(SeAccountAccess.Ready(SeCredentials("s123456", "a&b<c>;)(!%")), access)
    }

    @Test
    fun aPageWithoutTheTableOrAValueIsNoAccount() {
        assertEquals(SeAccountAccess.NoAccount, SePasswdPage.parse("<html><body><h3>Student Name</h3></body></html>", owner = 123456))
        assertEquals(SeAccountAccess.NoAccount, SePasswdPage.parse("403 Forbidden", owner = 123456))
        assertEquals(SeAccountAccess.NoAccount, SePasswdPage.parse(page(password = ""), owner = 123456))
        assertEquals(SeAccountAccess.NoAccount, SePasswdPage.parse(page(login = ""), owner = 123456))
    }

    @Test
    fun anotherStudentsPageIsRefused() {
        assertFailsWith<SeWebException> { SePasswdPage.parse(page(), owner = 654321) }
    }

    @Test
    fun aLoginThatIsNotAStudentNumberIsShownAsItIs() {
        val access = SePasswdPage.parse(page(login = "teacher"), owner = 123456)

        assertEquals(SeAccountAccess.Ready(SeCredentials("teacher", "Abcd(1234")), access)
    }

    @Test
    fun theSshCommandNamesTheLoginAndNeverThePassword() {
        val credentials = SeCredentials("s123456", "Abcd(1234")

        assertEquals("ssh s123456@helios.cs.ifmo.ru -p 2222", credentials.sshCommand)
        assertEquals("SeCredentials(redacted)", credentials.toString())
    }

    private fun page(login: String = "s123456", password: String = "Abcd(1234"): String = """
        <!DOCTYPE html>
        <html>
        <head><title>Student Name</title></head>
        <body><h3>Student Name</h3>Below are your credentials to access the following resources:<br>
        <a href="ssh://$login@helios.cs.ifmo.ru:2222">ssh://helios.cs.ifmo.ru:2222</a> and <a href="https://se.ifmo.ru">https://se.ifmo.ru</a>
        <p><table border="1"><tr><td>Username</td><td><b><tt>$login</tt></b></td></tr>
        <tr><td>Password</td><td><b><tt>$password</tt></b></td></tr>
        </table>
        <p>Looking for PostgreSQL password? Check the <code>~/.pgpass</code> file.</body></html>
    """.trimIndent()
}
