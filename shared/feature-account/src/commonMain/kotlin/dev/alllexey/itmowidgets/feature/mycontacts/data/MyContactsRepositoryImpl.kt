package dev.alllexey.itmowidgets.feature.mycontacts.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.IsuContactPages
import dev.alllexey.itmowidgets.core.network.IsuContactType
import dev.alllexey.itmowidgets.core.network.IsuContactsPage
import dev.alllexey.itmowidgets.core.network.IsuMessages
import dev.alllexey.itmowidgets.core.network.IsuSession
import dev.alllexey.itmowidgets.core.network.IsuSocial
import dev.alllexey.itmowidgets.core.network.IsuSocialPage
import dev.alllexey.itmowidgets.core.network.IsuWebClient
import dev.alllexey.itmowidgets.core.network.isCausedByNetworkFailure
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.mycontacts.domain.IsuPhoneMask
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContact
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRead
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRepository
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * The user's own contacts in ISU (application 2437) through the on-device [IsuWebClient] (ADR 0037,
 * docs/features/my-contacts.md):
 *
 * - a read opens page 26 (e-mails, phones, sites; [IsuContactsPage]) and page 7 (social networks; [IsuSocialPage]);
 *   their hidden `USER_ID`, when present, must be the ISU number of the ITMO.ID token, or the session is refused;
 * - a change reads its page afresh and sends the one request that page's own JavaScript sends: `ADD_CONT` to add,
 *   the delete action's PL/SQL call to delete, the page's form with `E_S_SAVE` for a social network. Nothing else is
 *   sent; a page that does not read as expected sends nothing ([MyContactsWrite.Unreadable]);
 * - after a change both pages are read again, and the change counts only when the new read shows it.
 *
 * ISU has no edit of an e-mail, phone or site: [replace] adds the new value and deletes the old one only once ISU took
 * the new one. One session is kept in memory for the token's ISU number; a session ISU lost is signed in again once
 * (a lost session answers before ISU runs anything, so nothing is sent twice); sign-out drops it with the last read.
 * The demo session edits [DemoMyContacts] and never reaches ISU. Nothing is written to disk or logged.
 */
class MyContactsRepositoryImpl(
    private val isu: IsuWebClient,
    private val users: CurrentUserProvider,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : MyContactsRepository, SessionDataCleaner {

    private val lock = Mutex()
    private val writes = Mutex()
    private var session: Owned? = null
    private val state = MutableStateFlow<MyContacts?>(null)
    private val demoContacts = DemoMyContacts()

    override val contacts: StateFlow<MyContacts?> = state.asStateFlow()

    override suspend fun load(): AppResult<MyContactsRead> {
        if (demo.isActive()) return AppResult.Success(MyContactsRead.Ready(demoContacts.contacts().also { state.value = it }))
        return when (val read = withSession { session, owner -> read(session, owner) }) {
            is AppResult.Success -> AppResult.Success(read.value.toRead())
            is AppResult.Failure -> if (read.error == SIGN_IN) AppResult.Success(MyContactsRead.SignInRequired) else read
        }
    }

    override suspend fun add(kind: MyContactKind, value: String): AppResult<MyContactsWrite> = write {
        if (demo.isActive()) return@write demoContacts.add(kind, value)
        if (kind.social) return@write setSocial(kind, value)
        val type = kind.isuType() ?: return@write AppResult.Failure(AppError.NotFound)
        when (val added = addListed(type, value)) {
            is Step.Done -> AppResult.Success(MyContactsWrite.Saved(readAfter()))
            is Step.Stopped -> AppResult.Success(added.write)
            is Step.Failed -> added.result
        }
    }

    override suspend fun replace(id: String, value: String): AppResult<MyContactsWrite> = write {
        if (demo.isActive()) return@write demoContacts.replace(id, value)
        val old = state.value?.find(id) ?: return@write AppResult.Failure(AppError.NotFound)
        if (old.kind.social) return@write setSocial(old.kind, value)
        val type = old.kind.isuType() ?: return@write AppResult.Failure(AppError.NotFound)
        when (val added = addListed(type, value)) {
            is Step.Stopped -> return@write AppResult.Success(added.write)
            is Step.Failed -> return@write added.result
            is Step.Done -> Unit
        }
        // The new value is in ISU; the old one goes only now, so a failure here leaves both, never neither.
        val deleted = deleteListed(id)
        val after = readAfter()
        when {
            // A failed read after it confirms nothing either way; the next read of the list shows what ISU holds.
            deleted is Step.Done && after?.find(id) == null -> AppResult.Success(MyContactsWrite.Saved(after))
            else -> AppResult.Success(MyContactsWrite.OldKept(after))
        }
    }

    override suspend fun delete(id: String): AppResult<MyContactsWrite> = write {
        if (demo.isActive()) return@write demoContacts.delete(id)
        val old = state.value?.find(id) ?: return@write AppResult.Failure(AppError.NotFound)
        if (old.kind.social) return@write setSocial(old.kind, "")
        when (val deleted = deleteListed(id)) {
            is Step.Stopped -> AppResult.Success(deleted.write)
            is Step.Failed -> deleted.result
            is Step.Done -> {
                val after = readAfter()
                if (after != null && after.find(id) != null) AppResult.Failure(AppError.Unknown()) else AppResult.Success(MyContactsWrite.Saved(after))
            }
        }
    }

    override suspend fun clearSessionData() {
        lock.withLock { session = null }
        state.value = null
        demoContacts.reset()
    }

    /** `ADD_CONT` of a fresh page 26; ISU answers `OK` or the text of its refusal. */
    private suspend fun addListed(type: IsuContactType, value: String): Step = step { session, owner ->
        val page = contactsPage(session, owner) ?: return@step null
        val contacts = page.value ?: return@step Step.Stopped(MyContactsWrite.Unreadable)
        val answer = session.call(contacts.addCall(type, value))?.trim() ?: return@step null
        when {
            answer == ADDED -> Step.Done
            answer.isNotEmpty() && !answer.startsWith("{") -> Step.Stopped(MyContactsWrite.Rejected(refusal(answer)))
            else -> Step.Failed(AppResult.Failure(AppError.Unknown()))
        }
    }

    /** The delete action's PL/SQL call on a fresh page 26; a contact the page no longer lists is gone already. */
    private suspend fun deleteListed(id: String): Step = step { session, owner ->
        val page = contactsPage(session, owner) ?: return@step null
        val contacts = page.value ?: return@step Step.Stopped(MyContactsWrite.Unreadable)
        val call = contacts.deleteCall(id) ?: return@step Step.Done
        val answer = session.call(call) ?: return@step null
        when (val error = IsuMessages.callError(answer)) {
            null -> Step.Done
            IsuMessages.ANSWER_UNREADABLE -> Step.Failed(AppResult.Failure(AppError.Unknown()))
            else -> Step.Stopped(MyContactsWrite.Rejected(refusal(error)))
        }
    }

    /**
     * Page 7's form with [value] in the item of [kind] (empty clears it), submitted with `E_S_SAVE`. ISU's answer to a
     * page submit has no fixed place for a refusal, so the read after it decides; its error text, when the page shows
     * one, is what the user sees then.
     */
    private suspend fun setSocial(kind: MyContactKind, value: String): AppResult<MyContactsWrite> {
        val social = kind.isuSocial() ?: return AppResult.Failure(AppError.NotFound)
        var pageError: String? = null
        val sent = step { session, owner ->
            val page = socialPage(session, owner) ?: return@step null
            val form = page.value ?: return@step Step.Stopped(MyContactsWrite.Unreadable)
            val submission = form.saveSubmission(mapOf(social to value), boundary())
                ?: return@step Step.Stopped(MyContactsWrite.Unreadable)
            val answer = session.submit(IsuContactPages.APP, submission) ?: return@step null
            pageError = IsuMessages.error(answer.html)
            Step.Done
        }
        when (sent) {
            is Step.Stopped -> return AppResult.Success(sent.write)
            is Step.Failed -> return sent.result
            Step.Done -> Unit
        }
        val after = readAfter()
        val shown = after?.contacts?.firstOrNull { it.kind == kind }?.value.orEmpty()
        return when {
            after != null && shown == value -> AppResult.Success(MyContactsWrite.Saved(after))
            pageError != null -> AppResult.Success(MyContactsWrite.Rejected(refusal(checkNotNull(pageError))))
            else -> AppResult.Failure(AppError.Unknown())
        }
    }

    /** Both pages read again after a change; null when that read fails (the change itself is then unconfirmed). */
    private suspend fun readAfter(): MyContacts? =
        ((withSession { session, owner -> read(session, owner) } as? AppResult.Success)?.value as? Reading.Ready)?.contacts

    private suspend fun read(session: IsuSession, owner: Int): Reading? {
        val contacts = contactsPage(session, owner) ?: return null
        val page = contacts.value ?: return Reading.Unreadable
        val social = socialPage(session, owner) ?: return null
        return Reading.Ready(MyContactsMapping.contacts(page, social.value).also { state.value = it })
    }

    /** Page 26 (null: the session is lost), parsed or not. */
    private suspend fun contactsPage(session: IsuSession, owner: Int): Parsed<IsuContactsPage>? {
        val html = session.open(IsuContactPages.APP, IsuContactPages.CONTACTS_PAGE.toString(), IsuContactPages.CONTACTS_ARGUMENTS)
            ?: return null
        val page = IsuContactsPage.parse(html.html)
        page?.userId?.let { if (it != owner.toString()) throw OtherAccount() }
        return Parsed(page)
    }

    /** Page 7 (null: the session is lost), parsed or not. */
    private suspend fun socialPage(session: IsuSession, owner: Int): Parsed<IsuSocialPage>? {
        val html = session.open(IsuContactPages.APP, IsuContactPages.SOCIAL_PAGE.toString()) ?: return null
        val page = IsuSocialPage.parse(html.html, html.url)
        page?.userId?.let { if (it != owner.toString()) throw OtherAccount() }
        return Parsed(page)
    }

    /**
     * One change at a time. A change runs to its end even when the screen that asked for it closes: a replace stopped
     * between its two requests would leave the old value without telling anyone.
     */
    private suspend fun write(block: suspend () -> AppResult<MyContactsWrite>): AppResult<MyContactsWrite> =
        writes.withLock {
            when (val result = withContext(NonCancellable) { block() }) {
                is AppResult.Failure -> if (result.error == SIGN_IN) AppResult.Success(MyContactsWrite.SignInRequired) else result
                is AppResult.Success -> result.also {
                    // The demo's list; a read of ISU publishes its own.
                    if (demo.isActive()) state.value = demoContacts.contacts()
                }
            }
        }

    /** [request] in the session; a failure is a [Step.Failed], a sign-in a failure with [SIGN_IN]. */
    private suspend fun step(request: suspend (IsuSession, Int) -> Step?): Step =
        when (val result = withSession(request)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> Step.Failed(result)
        }

    /**
     * Runs [request] in the session of the token's ISU number; a null answer means ISU lost the session, which is
     * signed in again once.
     */
    private suspend fun <T : Any> withSession(request: suspend (IsuSession, Int) -> T?): AppResult<T> {
        val owner = users.getCurrentUser()?.isu ?: return AppResult.Failure(AppError.Unauthorized)
        return guarded {
            withContext(dispatchers.io) {
                request(current(owner, renew = false) ?: throw SignInNeeded(), owner)
                    ?: request(current(owner, renew = true) ?: throw SignInNeeded(), owner)
                    ?: throw SignInNeeded()
            }
        }
    }

    /** The kept session of [owner], or a new one; null when ITMO.ID wants the user. */
    private suspend fun current(owner: Int, renew: Boolean): IsuSession? = lock.withLock {
        session?.takeIf { !renew && it.owner == owner }?.let { return@withLock it.session }
        session = null
        val fresh = isu.signIn() ?: return@withLock null
        session = Owned(owner, fresh)
        fresh
    }

    private suspend fun <T> guarded(block: suspend () -> T): AppResult<T> = try {
        AppResult.Success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        if (failure is SignInNeeded || failure is OtherAccount) lock.withLock { session = null }
        AppResult.Failure(
            when {
                failure is SignInNeeded -> SIGN_IN
                failure is OtherAccount -> AppError.Forbidden
                failure.isCausedByNetworkFailure() -> AppError.Network
                else -> AppError.Unknown()
            },
        )
    }

    private fun Reading.toRead(): MyContactsRead = when (this) {
        is Reading.Ready -> MyContactsRead.Ready(contacts)
        Reading.Unreadable -> MyContactsRead.Unreadable
    }

    private class Owned(val owner: Int, val session: IsuSession)

    private class Parsed<T>(val value: T?)

    private sealed interface Reading {
        class Ready(val contacts: MyContacts) : Reading
        data object Unreadable : Reading
    }

    /** One request of a change: done, stopped with what to tell the user, or failed. */
    private sealed interface Step {
        data object Done : Step
        class Stopped(val write: MyContactsWrite) : Step
        class Failed(val result: AppResult.Failure) : Step
    }

    /** ITMO.ID wants the user, or ISU keeps losing the session. */
    private class SignInNeeded : Exception("ISU sign-in needed")

    /** ISU's page names another account than the token. */
    private class OtherAccount : Exception("ISU shows another account")

    private companion object {
        /** What `ADD_CONT` answers when it added the contact. */
        const val ADDED = "OK"

        /** ISU's text of a refusal is shown as it is, cut to what a message can hold. */
        const val MAX_REFUSAL = 300

        /** The failure that stands for [MyContactsRead.SignInRequired] inside this class. */
        val SIGN_IN = AppError.Unauthorized

        fun refusal(text: String): String = text.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_REFUSAL)

        /** A boundary as Chromium writes one; only its uniqueness matters. */
        fun boundary(): String {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
            return "----WebKitFormBoundary" + (1..16).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
        }
    }
}

private fun MyContactKind.isuType(): IsuContactType? = when (this) {
    MyContactKind.EMAIL -> IsuContactType.EMAIL
    MyContactKind.PHONE -> IsuContactType.PHONE
    MyContactKind.SITE -> IsuContactType.WEB
    else -> null
}

internal fun MyContactKind.isuSocial(): IsuSocial? = when (this) {
    MyContactKind.TELEGRAM -> IsuSocial.TELEGRAM
    MyContactKind.VK -> IsuSocial.VK
    MyContactKind.TWITTER -> IsuSocial.TWITTER
    MyContactKind.LINKEDIN -> IsuSocial.LINKEDIN
    MyContactKind.FACEBOOK -> IsuSocial.FACEBOOK
    MyContactKind.SKYPE -> IsuSocial.SKYPE
    MyContactKind.GOOGLE -> IsuSocial.GOOGLE
    MyContactKind.LIVEJOURNAL -> IsuSocial.LIVEJOURNAL
    else -> null
}

/** ISU's two pages as the user's contacts. */
internal object MyContactsMapping {

    /**
     * The rows of page 26 and the set social networks of page 7, in [MyContactKind.ORDER]. ISU also lists every set
     * social network of page 7 in page 26 under a group without a title (seen for Telegram and LiveJournal); such a
     * row is the same contact and is shown once, as the social network. Without page 7 ([social] null) the social
     * networks are not shown, and every untitled row stays as it is.
     *
     * ISU stores a phone with fewer separators than its mask writes (`+7(900)0000000` for `+7(900)000-00-00`); a phone
     * one of the mask's formats takes is shown in it, any other as ISU holds it.
     */
    fun contacts(page: IsuContactsPage, social: IsuSocialPage?): MyContacts {
        val mirrored = social?.values.orEmpty().values.map(::handle).filter { it.isNotEmpty() }.toSet()
        val listed = page.contacts.mapNotNull { contact ->
            val kind = when (contact.type) {
                IsuContactType.EMAIL -> MyContactKind.EMAIL
                IsuContactType.PHONE -> MyContactKind.PHONE
                IsuContactType.WEB -> MyContactKind.SITE
                null -> if (contact.group.isEmpty() && handle(contact.value) in mirrored) return@mapNotNull null else MyContactKind.OTHER
            }
            val value = if (kind == MyContactKind.PHONE) IsuPhoneMask.format(contact.value) ?: contact.value else contact.value
            MyContact(contact.id, kind, value)
        }
        val socials = social?.values.orEmpty().mapNotNull { (item, value) ->
            val kind = MyContactKind.SOCIAL.firstOrNull { it.isuSocial() == item } ?: return@mapNotNull null
            value.trim().takeIf { it.isNotEmpty() }?.let { MyContact(kind.name, kind, it) }
        }
        val contacts = (listed + socials).sortedBy { MyContactKind.ORDER.indexOf(it.kind) }
        return MyContacts(contacts, socialEditable = social != null)
    }

    /** A social value without scheme, `www.`, a `t.me` address, `@` and case, for comparing the two lists. */
    private fun handle(value: String): String = value.trim()
        .removePrefix("https://").removePrefix("http://").removePrefix("www.")
        .removePrefix("t.me/").removePrefix("telegram.me/")
        .removePrefix("@")
        .trim('/')
        .lowercase()
}
