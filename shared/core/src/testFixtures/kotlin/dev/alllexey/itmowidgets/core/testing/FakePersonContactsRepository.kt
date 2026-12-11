package dev.alllexey.itmowidgets.core.testing

import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.social.PersonContactsRepository

/** Directory contact kinds by ISU and a controllable suspended read, without MyItmoApi. */
class FakePersonContactsRepository : PersonContactsRepository {
    var kinds: Map<Int, List<PersonContactKind>> = emptyMap()
    var cached: Map<Int, List<PersonContactKind>> = emptyMap()
    var read: suspend (Int) -> List<PersonContactKind>? = { kinds[it] }
    val calls = mutableListOf<Int>()

    override fun cachedContactKinds(isu: Int): List<PersonContactKind>? = cached[isu]

    override suspend fun contactKinds(isu: Int): List<PersonContactKind>? {
        calls += isu
        return read(isu)
    }
}
