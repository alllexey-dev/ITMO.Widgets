package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContact
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRead
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRepository
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** A repository the test answers by hand: each call waits for [answer] / [write] and records what was asked. */
internal class FakeMyContactsRepository(initial: MyContacts? = null) : MyContactsRepository {
    override val contacts = MutableStateFlow(initial)
    val calls = mutableListOf<String>()
    private var load = CompletableDeferred<AppResult<MyContactsRead>>()
    private var change = CompletableDeferred<AppResult<MyContactsWrite>>()

    override suspend fun load(): AppResult<MyContactsRead> {
        calls += "load"
        return load.await().also { load = CompletableDeferred() }
    }

    override suspend fun add(kind: MyContactKind, value: String) = changed("add $kind $value")

    override suspend fun replace(id: String, value: String) = changed("replace $id $value")

    override suspend fun delete(id: String) = changed("delete $id")

    fun answer(result: AppResult<MyContactsRead>) {
        (result as? AppResult.Success)?.value?.let { if (it is MyContactsRead.Ready) contacts.value = it.contacts }
        load.complete(result)
    }

    fun write(result: AppResult<MyContactsWrite>) {
        (result as? AppResult.Success)?.value?.let { if (it is MyContactsWrite.Saved) it.contacts?.let { list -> contacts.value = list } }
        change.complete(result)
    }

    private suspend fun changed(call: String): AppResult<MyContactsWrite> {
        calls += call
        return change.await().also { change = CompletableDeferred() }
    }

    companion object {
        val EMAIL = MyContact("9100001", MyContactKind.EMAIL, "anna@example.com")
        val TELEGRAM = MyContact("TELEGRAM", MyContactKind.TELEGRAM, "anna_example")
        val OTHER = MyContact("9100005", MyContactKind.OTHER, "старый контакт")
        val LIST = MyContacts(listOf(EMAIL, TELEGRAM, OTHER))
    }
}
