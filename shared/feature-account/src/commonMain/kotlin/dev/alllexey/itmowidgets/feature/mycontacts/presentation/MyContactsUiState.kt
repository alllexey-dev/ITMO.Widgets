package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContact
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactProblem
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings

/** The screen `Мои контакты`: where reading ISU stands and the contacts it showed. */
data class MyContactsUiState(val status: MyContactsStatus = MyContactsStatus.Loading) {
    /** ISU's own page of the profile, the quiet way to everything this screen does not do. */
    val isuRoute: AppRoute get() = AppRoutes.ItmoWeb(AppRoutes.MyContacts.ISU_PAGE)

    /** `Добавить`: the editor of a new contact, once the list is read. */
    val addRoute: AppRoute? get() = (status as? MyContactsStatus.Ready)?.let { AppRoutes.MyContactEditor() }
}

sealed interface MyContactsStatus {
    data object Loading : MyContactsStatus

    /**
     * The contacts, in the order of the list ([MyContactKind.ORDER]); [socialEditable] false when ISU's page of social
     * networks did not read, and then a line says they are changed in ISU.
     */
    data class Ready(val rows: List<MyContactRow>, val socialEditable: Boolean) : MyContactsStatus

    /** The phone has no ITMO.ID session for ISU; `Войти через ITMO.ID` signs in and the screen reads again. */
    data object SignInRequired : MyContactsStatus

    /** ISU's page is not what the app reads: `Открыть в ИСУ` is the way. */
    data object Unreadable : MyContactsStatus

    data class Failed(val error: AppError) : MyContactsStatus
}

/** One line of the list: the kind's mark and name, the value, and the editor it opens. */
data class MyContactRow(val id: String, val kind: MyContactKind, val value: String) {
    val icon: AppIcon get() = kind.icon
    val label: UiText get() = kind.label
    val route: AppRoute get() = AppRoutes.MyContactEditor(id)

    override fun toString(): String = "MyContactRow($kind, redacted)"

    companion object {
        fun of(contact: MyContact): MyContactRow = MyContactRow(contact.id, contact.kind, contact.value)
    }
}

val MyContactKind.icon: AppIcon
    get() = when (this) {
        MyContactKind.EMAIL -> AppIcon.MAIL
        MyContactKind.PHONE -> AppIcon.CALL
        MyContactKind.TELEGRAM -> AppIcon.BRAND_TELEGRAM
        MyContactKind.VK -> AppIcon.BRAND_VK
        MyContactKind.OTHER -> AppIcon.INFO
        else -> AppIcon.LINK
    }

val MyContactKind.label: UiText
    get() = UiText.Res(
        when (this) {
            MyContactKind.EMAIL -> AccountStrings.my_contacts_kind_email
            MyContactKind.PHONE -> AccountStrings.my_contacts_kind_phone
            MyContactKind.SITE -> AccountStrings.my_contacts_kind_site
            MyContactKind.TELEGRAM -> AccountStrings.my_contacts_kind_telegram
            MyContactKind.VK -> AccountStrings.my_contacts_kind_vk
            MyContactKind.TWITTER -> AccountStrings.my_contacts_kind_twitter
            MyContactKind.LINKEDIN -> AccountStrings.my_contacts_kind_linkedin
            MyContactKind.FACEBOOK -> AccountStrings.my_contacts_kind_facebook
            MyContactKind.SKYPE -> AccountStrings.my_contacts_kind_skype
            MyContactKind.GOOGLE -> AccountStrings.my_contacts_kind_google
            MyContactKind.LIVEJOURNAL -> AccountStrings.my_contacts_kind_livejournal
            MyContactKind.OTHER -> AccountStrings.my_contacts_kind_other
        },
    )

/** The keyboard a kind's field brings up. */
enum class MyContactKeyboard { EMAIL, PHONE, URL, TEXT }

val MyContactKind.keyboard: MyContactKeyboard
    get() = when (this) {
        MyContactKind.EMAIL -> MyContactKeyboard.EMAIL
        MyContactKind.PHONE -> MyContactKeyboard.PHONE
        MyContactKind.TELEGRAM, MyContactKind.SKYPE, MyContactKind.OTHER -> MyContactKeyboard.TEXT
        else -> MyContactKeyboard.URL
    }

val MyContactProblem.hint: UiText
    get() = UiText.Res(
        when (this) {
            MyContactProblem.EMPTY -> AccountStrings.my_contacts_problem_empty
            MyContactProblem.EMAIL -> AccountStrings.my_contacts_problem_email
            MyContactProblem.PHONE -> AccountStrings.my_contacts_problem_phone
            MyContactProblem.TOO_LONG -> AccountStrings.my_contacts_problem_too_long
        },
    )
