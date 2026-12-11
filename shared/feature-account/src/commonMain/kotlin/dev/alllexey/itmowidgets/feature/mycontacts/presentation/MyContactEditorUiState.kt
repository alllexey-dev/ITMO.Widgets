package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactProblem
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings

/**
 * The editor's form. [kinds] are offered to a new contact (the first [MyContactKind.COMMON] ones, the rest after
 * `Ещё`); an edited one keeps its [kind]. [problem] is the app's check of the value, [refusal] ISU's own text.
 * [oldKept] and [unreadable] replace the form with what happened.
 */
data class MyContactEditorUiState(
    val editedId: String? = null,
    val kinds: List<MyContactKind> = emptyList(),
    val moreKinds: Boolean = false,
    val kind: MyContactKind? = null,
    val original: String = "",
    val text: String = "",
    val problem: MyContactProblem? = null,
    val refusal: String? = null,
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val confirmingDelete: Boolean = false,
    val oldKept: Boolean = false,
    val unreadable: Boolean = false,
) {
    val editing: Boolean get() = editedId != null
    val busy: Boolean get() = saving || deleting

    /** The kinds shown now: the common ones, and every other one once `Ещё` was tapped or one of them is chosen. */
    val shownKinds: List<MyContactKind>
        get() = if (moreKinds || kind != null && kind !in MyContactKind.COMMON) kinds else kinds.filter { it in MyContactKind.COMMON }

    /** `Ещё` is offered while some kinds wait behind it. */
    val hasMoreKinds: Boolean get() = shownKinds.size < kinds.size

    /** A row ISU lists under no known type can only be deleted. */
    val editable: Boolean get() = kind != null && kind != MyContactKind.OTHER && !oldKept && !unreadable

    val canSave: Boolean
        get() = editable && when {
            editing -> text.trim() != original.trim()
            else -> text.isNotBlank()
        }

    val canDelete: Boolean get() = editing && !oldKept && !unreadable

    val title: UiText
        get() = if (editing) checkNotNull(kind).label else UiText.Res(AccountStrings.my_contacts_new)

    /** The field's name, the chosen kind; a new contact shows no field before one is chosen. */
    val fieldLabel: UiText? get() = kind?.label

    val keyboard: MyContactKeyboard get() = kind?.keyboard ?: MyContactKeyboard.TEXT

    override fun toString(): String = "MyContactEditorUiState(kind=$kind, editing=$editing, redacted)"
}

sealed interface MyContactEditorEvent {
    /** The change is in ISU, or there was nothing to change: the host closes the sheet. */
    data object Closed : MyContactEditorEvent

    /** The change failed before ISU answered; the host shows [error], the form stays. */
    data class Failed(val error: AppError) : MyContactEditorEvent
}
