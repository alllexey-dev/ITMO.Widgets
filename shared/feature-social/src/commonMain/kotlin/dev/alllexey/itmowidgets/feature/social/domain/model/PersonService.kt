package dev.alllexey.itmowidgets.feature.social.domain.model

/**
 * A university service with a page of its own for every person, addressed by the ISU. Both sign in with ITMO.ID and
 * load from hosts the app's browser keeps (docs/features/itmo-web.md), so the person card opens them through
 * `AppRoutes.ItmoWeb`. The list is code, like the browser's hosts.
 */
enum class PersonService(val id: String, private val page: String) {
    /** The person's page of the student portal. */
    MY_ITMO("my_itmo", "https://my.itmo.ru/persons/"),

    /**
     * The person's page of ISU. ISU's sign-in drops the address it was asked for, so the first open of a fresh
     * session can land on ISU's start page.
     */
    ISU("isu", "https://isu.ifmo.ru/person/");

    /** The page of the person with [isu]; null for an ISU that is not positive. */
    fun url(isu: Int): String? = if (isu > 0) "$page$isu" else null
}
