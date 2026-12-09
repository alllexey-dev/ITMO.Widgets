package dev.alllexey.itmowidgets.core.social

/** The kind of a My ITMO directory contact, as far as a screen outside the person card tells contacts apart. */
enum class PersonContactKind { EMAIL, PHONE, TELEGRAM, VK, OTHER }

/**
 * The kinds of contacts a person lists in the My ITMO directory, read on the device and independent of the Backend
 * opt-in, as the person card reads them. The values stay with the person card: Профиль only marks which kinds the
 * user has. The implementation belongs to the feature that reads the directory (`feature/social/data`).
 */
interface PersonContactsRepository {
    /** The kinds this session already knows for [isu], in the directory's order, each once; null before a read. */
    fun cachedContactKinds(isu: Int): List<PersonContactKind>?

    /** Asks the directory. A person it does not list and a failure return null; cancellation propagates. */
    suspend fun contactKinds(isu: Int): List<PersonContactKind>?
}
