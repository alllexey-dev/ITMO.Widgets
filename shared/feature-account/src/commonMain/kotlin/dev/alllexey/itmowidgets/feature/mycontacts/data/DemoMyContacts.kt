package dev.alllexey.itmowidgets.feature.mycontacts.data

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContact
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsWrite

/**
 * The demo session's contacts: a fictional e-mail and Telegram name, changed in memory only, so the screens work in
 * the demo without ISU. Sign-out ([reset]) brings the fixture back.
 */
internal class DemoMyContacts {
    private var list = INITIAL
    private var nextId = FIRST_ID

    fun contacts(): MyContacts = MyContacts(list.sortedBy { MyContactKind.ORDER.indexOf(it.kind) })

    fun add(kind: MyContactKind, value: String): AppResult<MyContactsWrite> {
        list = if (kind.social) {
            list.filterNot { it.kind == kind } + MyContact(kind.name, kind, value)
        } else {
            list + MyContact((nextId++).toString(), kind, value)
        }
        return saved()
    }

    fun replace(id: String, value: String): AppResult<MyContactsWrite> {
        val old = list.firstOrNull { it.id == id } ?: return AppResult.Failure(AppError.NotFound)
        list = list.filterNot { it.id == id } + if (old.kind.social) old.copy(value = value) else MyContact((nextId++).toString(), old.kind, value)
        return saved()
    }

    fun delete(id: String): AppResult<MyContactsWrite> {
        if (list.none { it.id == id }) return AppResult.Failure(AppError.NotFound)
        list = list.filterNot { it.id == id }
        return saved()
    }

    fun reset() {
        list = INITIAL
        nextId = FIRST_ID
    }

    private fun saved(): AppResult<MyContactsWrite> = AppResult.Success(MyContactsWrite.Saved(contacts()))

    private companion object {
        const val FIRST_ID = 900_003
        val INITIAL = listOf(
            MyContact("900001", MyContactKind.EMAIL, "anna.demo@example.com"),
            MyContact("900002", MyContactKind.SITE, "example.com/anna"),
            MyContact(MyContactKind.TELEGRAM.name, MyContactKind.TELEGRAM, "anna_demo"),
        )
    }
}
