package dev.alllexey.itmowidgets.feature.seaccount.data

import dev.alllexey.itmowidgets.core.network.SeWebException
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials

/**
 * The page `se.ifmo.ru/passwd/` as a signed-in student gets it: a table whose rows `Username` and `Password` hold the
 * values in their second cells (`<td>Username</td><td><b><tt>s123456</tt></b></td>`). The login is `s` and the ISU
 * number. What a student without an account gets is not known, so a page without both values is [SeAccountAccess.NoAccount].
 */
internal object SePasswdPage {

    /**
     * @param owner the signed-in user's ISU; a page of another account is refused.
     * @throws SeWebException when the page shows another student's login.
     */
    fun parse(html: String, owner: Int?): SeAccountAccess {
        val login = cell(html, "Username")
        val password = cell(html, "Password")
        if (login.isNullOrEmpty() || password.isNullOrEmpty()) return SeAccountAccess.NoAccount
        val pageOwner = STUDENT_LOGIN.matchEntire(login)?.groupValues?.get(1)
        if (owner != null && pageOwner != null && pageOwner != owner.toString()) {
            throw SeWebException("se.ifmo.ru served another account's page")
        }
        return SeAccountAccess.Ready(SeCredentials(login, password))
    }

    /** The text of the cell after the cell [label]: its tags dropped, entities decoded. */
    private fun cell(html: String, label: String): String? =
        Regex("""<td[^>]*>\s*$label\s*</td>\s*<td[^>]*>([\s\S]*?)</td>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let { htmlText(TAG.replace(it, "")) }

    private val TAG = Regex("""<[^>]+>""")
    private val STUDENT_LOGIN = Regex("""s([0-9]+)""")
}
