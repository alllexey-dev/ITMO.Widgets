package dev.alllexey.itmowidgets.feature.web.domain

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.text.AppIcon

/**
 * The university websites the app's browser opens (docs/features/itmo-web.md). [url] is the page a site starts at,
 * [hosts] every host its pages and its sign-in load from in the main frame; `ItmoWebPolicy` keeps the browser on
 * them. [icon] is its mark; every site has a name, only the rows under `Ещё` have a subtitle.
 * The list is code: neither a setting nor Backend adds a host.
 */
enum class ItmoSite(val id: String, val icon: AppIcon, val url: String, val hosts: Set<String>) {
    /** The student portal; signs in with ITMO.ID (`student-personal-cabinet`). */
    MY_ITMO("my_itmo", AppIcon.BRAND_MY_ITMO, AppRoutes.ItmoWeb.MY_ITMO_HOME, setOf("my.itmo.ru")),

    /** ISU, Oracle APEX; signs in with ITMO.ID (`isu`). `isu.itmo.ru` only redirects to it. */
    ISU("isu", AppIcon.BRAND_ITMO, "https://isu.ifmo.ru/", setOf("isu.ifmo.ru", "isu.itmo.ru")),

    /** BARS: the points of the current semester; signs in with ITMO.ID (`bars`). */
    BARS("bars", AppIcon.SIGNAL_CELLULAR_ALT, "https://bars.itmo.ru/", setOf("bars.itmo.ru")),

    /** The service desk; signs in with ITMO.ID (`db-jira`). */
    HELPDESK("helpdesk", AppIcon.SUPPORT, "https://helpdesk.itmo.ru/servicedesk/customer/portals", setOf("helpdesk.itmo.ru")),

    /**
     * The site of the computer engineering department: public pages, `/passwd` behind ITMO.ID (`se-ifmo`) and the
     * portal's own sign-in.
     */
    SE("se", AppIcon.BRAND_VT, "https://se.ifmo.ru/", setOf("se.ifmo.ru")),

    /**
     * The department's course platform; signs in at its own Keycloak, through its gateway. It starts at the student's
     * cabinet (`spa.`, «ЛК Студента», the programmes a student studies), where the sign-in also returns; `lms.` is
     * the public catalogue.
     */
    SE_LMS(
        "se_lms",
        AppIcon.BRAND_VT_LMS,
        "https://spa.tuxedo.se.ifmo.ru/",
        setOf("spa.tuxedo.se.ifmo.ru", "lms.tuxedo.se.ifmo.ru", "sso.tuxedo.se.ifmo.ru", "api.tuxedo.se.ifmo.ru"),
    ),

    /** The physics faculty's Moodle; its sign-in page has an ITMO.ID button (`physics-study`). */
    PHYSICS("physics", AppIcon.BRAND_PHYSICS, "https://study.physics.itmo.ru/", setOf("study.physics.itmo.ru"));

    /** The browser's route to the site's start page. */
    val route: AppRoutes.ItmoWeb get() = AppRoutes.ItmoWeb(url)
    val titleKey: String get() = "itmo_site_$id"
    val subtitleKey: String? get() = if (this in ItmoSites.cards) null else "itmo_site_${id}_subtitle"
}

/**
 * How `Сервисы ИТМО` lays the sites out: two cards, then the rest as one group. The sites of the VT department are
 * listed only for a student of its faculty; the browser's host list (`ItmoWebPolicy`) does not depend on that.
 */
object ItmoSites {
    /** The two cards at the top, side by side. */
    val cards: List<ItmoSite> = listOf(ItmoSite.MY_ITMO, ItmoSite.ISU)

    /** The rows under `Ещё` every user sees. */
    private val common: List<ItmoSite> = listOf(ItmoSite.BARS, ItmoSite.HELPDESK, ItmoSite.PHYSICS)

    /**
     * The sites of the VT department, after the common rows. The row `Учётная запись ВТ` (docs/features/se-account.md)
     * is no site: the screens draw it right under [ItmoSite.SE], so it shows exactly when these do.
     */
    private val vt: List<ItmoSite> = listOf(ItmoSite.SE, ItmoSite.SE_LMS)

    /** The rows under `Ещё`: the common ones, then the VT department's for a [vtStudent] ([isVtStudent]). */
    fun more(vtStudent: Boolean): List<ItmoSite> = if (vtStudent) common + vt else common

    /**
     * Whether the VT department's entries are for the user with these group names: a student of the faculty ФПИиКТ.
     * The first letter of an ITMO group number is the faculty, and ФПИиКТ is the Latin `P` (`P3219`), in either
     * case and after surrounding spaces. Any one of the groups is enough; no groups (an id token that names none
     * and no loaded profile) is not a student of the faculty.
     */
    fun isVtStudent(groupNames: List<String>): Boolean =
        groupNames.any { it.trim().startsWith(VT_FACULTY_LETTER, ignoreCase = true) }

    private const val VT_FACULTY_LETTER = "P"

    /** The site whose pages load from [host], for the browser's bar; null for ITMO.ID and unknown hosts. */
    fun of(host: String?): ItmoSite? {
        val name = host?.lowercase() ?: return null
        return ItmoSite.entries.firstOrNull { name in it.hosts }
    }
}
