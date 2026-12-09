package dev.alllexey.itmowidgets.feature.mycontacts.domain

import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.coroutines.flow.StateFlow

/**
 * The kinds of the user's own contacts in ISU (docs/features/my-contacts.md). E-mails, phones and sites are a list of
 * their own in ISU (any number of each); every social network is one field. [OTHER] is a row of ISU's list under a
 * type ISU names nowhere: it is shown and can be deleted, never added.
 */
enum class MyContactKind {
    EMAIL,
    PHONE,
    SITE,
    TELEGRAM,
    VK,
    TWITTER,
    LINKEDIN,
    FACEBOOK,
    SKYPE,
    GOOGLE,
    LIVEJOURNAL,
    OTHER,
    ;

    /** One field of ISU's social networks: set, changed or cleared in place. */
    val social: Boolean get() = this in SOCIAL

    companion object {
        val SOCIAL: List<MyContactKind> = listOf(TELEGRAM, VK, TWITTER, LINKEDIN, FACEBOOK, SKYPE, GOOGLE, LIVEJOURNAL)

        /** The kinds the add sheet offers first; the rest of [SOCIAL] wait behind `Ещё`. */
        val COMMON: List<MyContactKind> = listOf(EMAIL, PHONE, SITE, TELEGRAM, VK)

        /** The order of the list: the kinds ISU lists, then the social networks, then the rest. */
        val ORDER: List<MyContactKind> = listOf(EMAIL, PHONE, SITE) + SOCIAL + OTHER
    }
}

/**
 * One contact as ISU holds it. [id] names it for a change: ISU's own id of a listed contact, the kind's name for a
 * social network. The value is the user's data: never part of [toString].
 */
data class MyContact(val id: String, val kind: MyContactKind, val value: String) {
    override fun toString(): String = "MyContact($kind, redacted)"
}

/**
 * The user's contacts as ISU showed them on the last read, in [MyContactKind.ORDER]. [socialEditable] is false when
 * ISU's page of social networks did not read as expected: they are then neither shown nor offered, and ISU's own page
 * remains the way to them.
 */
data class MyContacts(val contacts: List<MyContact>, val socialEditable: Boolean = true) {
    fun find(id: String): MyContact? = contacts.firstOrNull { it.id == id }

    /** The kinds the add sheet may offer: every listed kind, and the social networks not set yet. */
    val addable: List<MyContactKind>
        get() = listOf(MyContactKind.EMAIL, MyContactKind.PHONE, MyContactKind.SITE) +
            if (socialEditable) MyContactKind.SOCIAL.filter { kind -> contacts.none { it.kind == kind } } else emptyList()
}

/** What a read of the user's contacts in ISU ended with. */
sealed interface MyContactsRead {
    data class Ready(val contacts: MyContacts) : MyContactsRead

    /** The phone holds no ITMO.ID session ISU signs in with (a refresh-token sign-in has none). */
    data object SignInRequired : MyContactsRead

    /** ISU's page of contacts is not what the app reads: ISU's own page is the way to them. */
    data object Unreadable : MyContactsRead
}

/** What a change of a contact in ISU ended with. */
sealed interface MyContactsWrite {
    /** ISU took the change; [contacts] are read again after it, null when that read failed. */
    data class Saved(val contacts: MyContacts?) : MyContactsWrite

    /** ISU refused the value with [text], its own text; nothing changed. */
    data class Rejected(val text: String) : MyContactsWrite

    /**
     * The new value of a replaced e-mail, phone or site was added, but the old one could not be deleted after it:
     * both are in ISU now ([contacts], null when the read after it failed).
     */
    data class OldKept(val contacts: MyContacts?) : MyContactsWrite

    data object SignInRequired : MyContactsWrite

    /** ISU's page is not what the app reads, so no request was sent. */
    data object Unreadable : MyContactsWrite
}

/**
 * The user's own contacts in ISU, read and changed with the user's own ISU session on the phone (ADR 0037): never
 * Backend, nothing kept on disk. Every change is sent only on the user's action and checked by a read after it.
 */
interface MyContactsRepository {
    /** The last read, in memory while the app runs; null before the first one and after sign-out. */
    val contacts: StateFlow<MyContacts?>

    suspend fun load(): AppResult<MyContactsRead>

    /** Adds an e-mail, phone or site, or sets a social network that is not set; [value] is already checked. */
    suspend fun add(kind: MyContactKind, value: String): AppResult<MyContactsWrite>

    /**
     * Replaces the contact [id] with [value]: a social network is changed in place, an e-mail, phone or site is added
     * anew and the old one deleted only after the new one is in ISU.
     */
    suspend fun replace(id: String, value: String): AppResult<MyContactsWrite>

    /** Deletes the contact [id]; a social network is cleared. */
    suspend fun delete(id: String): AppResult<MyContactsWrite>
}
