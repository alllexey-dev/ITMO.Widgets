package dev.alllexey.itmowidgets.feature.requests.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFiledCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormVisibility
import dev.alllexey.itmowidgets.feature.requests.domain.RequestSubmitOutcome
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormPresenter.OptionsState
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The native form of one template ([start] names it), step by step:
 *
 * 1. **Form.** The live template's fields with My ITMO's prefilled values. Every change replays My ITMO's
 *    `form_update` with every field, one at a time (typing waits for a pause), and the visible fields follow its
 *    answer; a field of a kind the app does not fill that becomes visible sends the student to my.itmo.ru. A
 *    dictionary's options load when it shows and again when the field it depends on changes, which also empties it.
 *    `Далее` waits for the replays, checks required and number fields and moves on.
 * 2. **Confirmation.** The name and the visible values as they will be sent; `Отправить` sends once.
 * 3. **Result.** Filed; or, when the answer was lost, whether the list read after it has a new request of the
 *    template, and when nobody can tell, it says so and offers no new send. My ITMO's field errors go back to the
 *    form under their fields; a refusal without fields stays on the confirmation as My ITMO wrote it.
 *
 * Values are personal: kept in memory only, never logged.
 */
class RequestFormViewModel(
    private val repository: RequestFormRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val model = MutableStateFlow(Model())
    private val sync = Mutex()
    private val textJobs = mutableMapOf<Long, Job>()
    private var loading: Job? = null

    val uiState: StateFlow<RequestFormUiState> = model
        .map { RequestFormUiState(present(it)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, RequestFormUiState())

    /** Opens the form of [templateId]; only the first call counts. */
    fun start(templateId: Long) {
        if (model.value.templateId != null) return
        model.value = Model(templateId = templateId)
        load()
    }

    /** `Повторить` after the template failed to load. */
    fun retry() = load()

    fun setText(fieldId: Long, text: String) {
        val field = editable(fieldId) ?: return
        if (field.kind != RequestFormFieldKind.TEXT && field.kind != RequestFormFieldKind.NUMBER) return
        if ((model.value.values[fieldId] as? RequestFormValue.Text)?.text == text) return
        model.update { it.copy(values = it.values + (fieldId to RequestFormValue.Text(text)), errors = it.errors - fieldId) }
        textJobs[fieldId]?.cancel()
        model.update { it.copy(pendingText = it.pendingText + fieldId) }
        textJobs[fieldId] = viewModelScope.launch {
            delay(TEXT_PAUSE_MS)
            replay(fieldId)
        }
    }

    fun setDate(fieldId: Long, year: Int, month: Int, day: Int) {
        val field = editable(fieldId) ?: return
        val moment = RequestFormMoment(year, month, day)
        val value = when (field.kind) {
            RequestFormFieldKind.DATE -> RequestFormValue.Date(RequestFormPresenter.date(moment) ?: return)
            RequestFormFieldKind.DATE_TIME -> {
                val old = (model.value.values[fieldId] as? RequestFormValue.DateTime)?.dateTime
                RequestFormValue.DateTime(RequestFormPresenter.dateTime(moment.copy(hour = old?.hour ?: 0, minute = old?.minute ?: 0)) ?: return)
            }
            else -> return
        }
        change(field, value)
    }

    fun setDateTime(fieldId: Long, year: Int, month: Int, day: Int, hour: Int, minute: Int) {
        val field = editable(fieldId) ?: return
        if (field.kind != RequestFormFieldKind.DATE_TIME) return
        val value = RequestFormPresenter.dateTime(RequestFormMoment(year, month, day, hour, minute)) ?: return
        change(field, RequestFormValue.DateTime(value))
    }

    /** Empties a date, a date-time or a choice. */
    fun clear(fieldId: Long) {
        val field = editable(fieldId) ?: return
        val empty = when (field.kind) {
            RequestFormFieldKind.DATE -> RequestFormValue.Date(null)
            RequestFormFieldKind.DATE_TIME -> RequestFormValue.DateTime(null)
            RequestFormFieldKind.CHOICE -> RequestFormValue.Choice(emptyList())
            else -> return
        }
        change(field, empty)
    }

    /** A tap on [optionId]: picks it in a single choice, toggles it in a multiple one. */
    fun select(fieldId: Long, optionId: String) {
        val field = editable(fieldId) ?: return
        if (field.kind != RequestFormFieldKind.CHOICE) return
        val option = readyOptions(fieldId)?.firstOrNull { it.id == optionId } ?: return
        val chosen = (model.value.values[fieldId] as? RequestFormValue.Choice)?.options.orEmpty()
        val next = when {
            !field.multiple -> listOf(option)
            chosen.any { it.id == optionId } -> chosen.filterNot { it.id == optionId }
            else -> chosen + option
        }
        change(field, RequestFormValue.Choice(next))
    }

    /** The options [optionIds] of a multiple choice, chosen at once (a dialog's `Готово`). */
    fun setChoices(fieldId: Long, optionIds: List<String>) {
        val field = editable(fieldId) ?: return
        if (field.kind != RequestFormFieldKind.CHOICE) return
        val options = readyOptions(fieldId) ?: return
        val next = optionIds.mapNotNull { id -> options.firstOrNull { it.id == id } }
        change(field, RequestFormValue.Choice(if (field.multiple) next else next.take(1)))
    }

    /** Asks for a dictionary's options again after they failed. */
    fun retryOptions(fieldId: Long) {
        val field = model.value.form?.fields?.firstOrNull { it.id == fieldId } ?: return
        ensureOptions(field, force = true)
    }

    /** `Повторить` after a visibility update failed. */
    fun retrySync() {
        val failed = model.value.syncFailed ?: return
        viewModelScope.launch { replay(failed) }
    }

    /** `Далее`: waits for the visibility updates, checks the fields and shows the confirmation. */
    fun next() {
        val state = model.value
        if (state.step != Step.FORM || state.form == null) return
        when {
            state.pendingText.isNotEmpty() -> {
                model.update { it.copy(continueRequested = true) }
                state.pendingText.forEach { id ->
                    textJobs.remove(id)?.cancel()
                    viewModelScope.launch { replay(id) }
                }
            }
            state.syncing > 0 -> model.update { it.copy(continueRequested = true) }
            state.syncFailed != null -> Unit
            else -> proceed()
        }
    }

    /** `Изменить`: back from the confirmation to the form. */
    fun edit() {
        if (model.value.step == Step.CONFIRM && !model.value.sending) model.update { it.copy(step = Step.FORM) }
    }

    /** System Back: the confirmation goes back to the form; nothing leaves while the request is on its way. */
    fun back(): Boolean = when {
        model.value.sending -> true
        model.value.step == Step.CONFIRM -> {
            edit()
            true
        }
        else -> false
    }

    /** `Отправить`: the one submit; a second tap while it runs does nothing. */
    fun send() {
        val state = model.value
        val templateId = state.templateId ?: return
        if (state.step != Step.CONFIRM || state.sending) return
        model.update { it.copy(sending = true, confirmBanner = null) }
        viewModelScope.launch {
            val outcome = repository.submit(templateId, state.values.filterKeys { it in state.visible }, state.visible)
            model.update { it.copy(sending = false) }
            when (outcome) {
                is RequestSubmitOutcome.Filed -> done(RequestFormResult.Filed(afterLostAnswer = false))
                is RequestSubmitOutcome.Unconfirmed -> done(result(outcome.check))
                is RequestSubmitOutcome.Invalid -> rejected(outcome)
                is RequestSubmitOutcome.Refused -> model.update { it.copy(confirmBanner = UiText.Dynamic(outcome.text)) }
                is RequestSubmitOutcome.Failed -> model.update { it.copy(confirmBanner = outcome.error.toUiText()) }
            }
        }
    }

    /** `Проверить ещё раз` after a lost answer: reads the list again, sends nothing. */
    fun recheck() {
        val state = model.value
        val templateId = state.templateId ?: return
        if (state.step != Step.DONE || state.checking || state.result is RequestFormResult.Filed) return
        model.update { it.copy(checking = true) }
        viewModelScope.launch {
            val check = repository.check(templateId)
            model.update { it.copy(checking = false, result = result(check)) }
        }
    }

    /** `Вернуться к заявке` when the list has no new request: the confirmation again, to send it once more. */
    fun returnToRequest() {
        val state = model.value
        if (state.step == Step.DONE && state.result == RequestFormResult.NotInList && !state.checking) {
            model.update { it.copy(step = Step.CONFIRM, result = null, confirmBanner = null) }
        }
    }

    private fun load() {
        val templateId = model.value.templateId ?: return
        if (loading?.isActive == true || model.value.form != null) return
        loading = viewModelScope.launch {
            model.update { it.copy(failure = null) }
            when (val result = repository.form(templateId)) {
                is AppResult.Failure -> model.update { it.copy(failure = result.error) }
                is AppResult.Success -> {
                    val form = result.value
                    model.update {
                        it.copy(
                            form = form,
                            values = form.fields.associate { field -> field.id to field.initial },
                            visible = form.fields.filter { field -> field.shownInitially }.map { field -> field.id }.toSet(),
                        )
                    }
                    if (form.availability == RequestFormAvailability.Open) visibleChoices().forEach { ensureOptions(it) }
                }
            }
        }
    }

    /** A field of the form the student may change, while the form is the step. */
    private fun editable(fieldId: Long): RequestFormField? {
        val state = model.value
        if (state.step != Step.FORM) return null
        return state.form?.fields?.firstOrNull { it.id == fieldId && !it.readOnly && it.kind.supported }
    }

    private fun readyOptions(fieldId: Long): List<RequestFormOption>? =
        (model.value.options[fieldId] as? OptionsState.Ready)?.options

    /** A new value of a picked field: its dependents empty, then My ITMO's visibility for it. */
    private fun change(field: RequestFormField, value: RequestFormValue) {
        if (model.value.values[field.id] == value) return
        model.update { state ->
            val values = emptyDependents(field.id, state.form?.fields.orEmpty(), state.values + (field.id to value))
            state.copy(values = values, errors = state.errors - field.id)
        }
        visibleChoices().filter { it.dependsOn != null }.forEach { ensureOptions(it) }
        textJobs.remove(field.id)?.cancel()
        viewModelScope.launch { replay(field.id) }
    }

    /** Every dictionary that depends on [parent], and on those, emptied: its options were for another value. */
    private fun emptyDependents(
        parent: Long,
        fields: List<RequestFormField>,
        values: Map<Long, RequestFormValue>,
    ): Map<Long, RequestFormValue> = fields
        .filter { it.dependsOn == parent && it.kind == RequestFormFieldKind.CHOICE }
        .fold(values) { next, child ->
            if ((next[child.id] as? RequestFormValue.Choice)?.options.isNullOrEmpty()) {
                next
            } else {
                emptyDependents(child.id, fields, next + (child.id to RequestFormValue.Choice(emptyList())))
            }
        }

    private fun visibleChoices(): List<RequestFormField> {
        val state = model.value
        return state.form?.fields.orEmpty().filter { it.kind == RequestFormFieldKind.CHOICE && it.id in state.visible }
    }

    /** Loads [field]'s options for the current value of the field it depends on, unless they are there. */
    private fun ensureOptions(field: RequestFormField, force: Boolean = false) {
        val templateId = model.value.templateId ?: return
        val dependsOn = dependencyKey(field, model.value.values)
        val current = model.value.options[field.id]
        if (!force && current != null && current.dependsOn == dependsOn && current !is OptionsState.Failed) return
        model.update { it.copy(options = it.options + (field.id to OptionsState.Loading(dependsOn))) }
        viewModelScope.launch {
            val result = repository.options(templateId, field.id, model.value.values)
            model.update { state ->
                // An answer for a value the parent no longer has is dropped.
                if (state.options[field.id]?.dependsOn != dependsOn) return@update state
                val options = when (result) {
                    is AppResult.Success -> OptionsState.Ready(dependsOn, result.value)
                    is AppResult.Failure -> OptionsState.Failed(dependsOn)
                }
                state.copy(options = state.options + (field.id to options))
            }
            if (result is AppResult.Success) fillTheOnlyOption(field, result.value)
        }
    }

    /** A required, empty dictionary with exactly one option takes it, as the reference client does. */
    private fun fillTheOnlyOption(field: RequestFormField, options: List<RequestFormOption>) {
        val state = model.value
        if (!field.required || field.readOnly || options.size != 1 || field.id !in state.visible) return
        if (state.values[field.id]?.isEmpty == false || state.step != Step.FORM) return
        change(field, RequestFormValue.Choice(options))
    }

    private fun dependencyKey(field: RequestFormField, values: Map<Long, RequestFormValue>): String {
        val parent = field.dependsOn ?: return ""
        return when (val value = values[parent]) {
            is RequestFormValue.Choice -> value.options.joinToString(",") { it.id }
            null -> ""
            else -> RequestFormPresenter.shown(value).orEmpty()
        }
    }

    /** My ITMO's `form_update` after [fieldId] changed, one at a time, with the values as they are then. */
    private suspend fun replay(fieldId: Long) {
        val templateId = model.value.templateId ?: return
        model.update { it.copy(syncing = it.syncing + 1, pendingText = it.pendingText - fieldId) }
        try {
            sync.withLock {
                when (val result = repository.visibility(templateId, fieldId, model.value.values)) {
                    is AppResult.Success -> apply(result.value)
                    is AppResult.Failure -> model.update { it.copy(syncFailed = fieldId) }
                }
            }
        } finally {
            model.update { it.copy(syncing = it.syncing - 1) }
        }
        val state = model.value
        if (state.continueRequested && state.syncing == 0 && state.pendingText.isEmpty()) {
            model.update { it.copy(continueRequested = false) }
            if (state.syncFailed == null) proceed()
        }
    }

    private fun apply(visibility: RequestFormVisibility) {
        model.update { state ->
            val visible = state.visible + visibility.show - visibility.hide
            val website = state.form?.fields.orEmpty().any { !it.kind.supported && it.id in visible }
            state.copy(visible = visible, syncFailed = null, website = state.website || website)
        }
        if (!model.value.website) visibleChoices().forEach { ensureOptions(it) }
    }

    /** The app's own check of the visible fields; the confirmation when it passes. */
    private fun proceed() {
        val state = model.value
        val form = state.form ?: return
        if (state.step != Step.FORM) return
        val errors = form.fields
            .filter { it.id in state.visible && it.kind.supported }
            .mapNotNull { field ->
                val value = state.values[field.id]
                val problem = when {
                    field.required && (value == null || value.isEmpty) -> RequestsStrings.requests_form_required
                    field.kind == RequestFormFieldKind.NUMBER && value is RequestFormValue.Text &&
                        value.text.isNotBlank() && !NUMBER.matches(value.text.trim()) -> RequestsStrings.requests_form_number
                    else -> null
                }
                problem?.let { field.id to UiText.Res(it) }
            }
            .toMap()
        if (errors.isNotEmpty()) {
            model.update { it.copy(errors = errors) }
        } else {
            model.update { it.copy(step = Step.CONFIRM, confirmBanner = null, banner = null) }
        }
    }

    private fun rejected(outcome: RequestSubmitOutcome.Invalid) {
        model.update { state ->
            val shown = state.form?.fields.orEmpty().filter { it.id in state.visible && it.kind.supported }.map { it.id }.toSet()
            val (named, other) = outcome.problems.partition { it.fieldId in shown }
            val texts = other.map { it.text }.filter { it.isNotEmpty() }
            state.copy(
                step = Step.FORM,
                errors = named.associate { it.fieldId!! to UiText.Dynamic(it.text.ifEmpty { "-" }) },
                banner = RequestFormBanner(
                    if (texts.isEmpty()) UiText.Res(RequestsStrings.requests_form_rejected) else UiText.Dynamic(texts.joinToString("\n")),
                ),
            )
        }
    }

    private fun done(result: RequestFormResult) {
        model.update { it.copy(step = Step.DONE, result = result) }
    }

    private fun result(check: RequestFiledCheck): RequestFormResult = when (check) {
        is RequestFiledCheck.Appeared -> RequestFormResult.Filed(afterLostAnswer = true)
        RequestFiledCheck.NotAppeared -> RequestFormResult.NotInList
        is RequestFiledCheck.Unknown -> RequestFormPresenter.unknown(check.error)
    }

    private fun present(state: Model): RequestFormContent {
        val form = state.form
            ?: return state.failure?.let { RequestFormContent.Failed(it.toUiText()) } ?: RequestFormContent.Loading
        val availability = form.availability
        return when {
            availability is RequestFormAvailability.Closed ->
                RequestFormContent.Closed(form.name, RequestFormPresenter.closedReason(availability.reason))
            availability == RequestFormAvailability.OnWebsite || state.website ->
                RequestFormContent.OnWebsite(form.name, RequestFormPresenter.website(state.templateId))
            state.step == Step.DONE && state.result != null -> RequestFormContent.Done(form.name, state.result, state.checking)
            state.step == Step.CONFIRM -> RequestFormContent.Confirming(
                header = RequestFormPresenter.header(form),
                rows = visibleFields(form, state).map { RequestFormPresenter.confirmRow(it, state.values[it.id]) },
                sending = state.sending,
                banner = state.confirmBanner,
            )
            else -> RequestFormContent.Editing(
                header = RequestFormPresenter.header(form),
                fields = visibleFields(form, state).mapNotNull {
                    RequestFormPresenter.field(it, state.values[it.id], state.options[it.id], state.errors[it.id])
                },
                banner = if (state.syncFailed != null) {
                    RequestFormBanner(UiText.Res(RequestsStrings.requests_form_sync_failed), retry = true)
                } else {
                    state.banner
                },
                busy = state.syncing > 0 || state.pendingText.isNotEmpty(),
                today = RequestFormPresenter.moment(time.today()),
            )
        }
    }

    private fun visibleFields(form: RequestForm, state: Model) = form.fields.filter { it.id in state.visible && it.kind.supported }

    private enum class Step { FORM, CONFIRM, DONE }

    private data class Model(
        val templateId: Long? = null,
        val form: RequestForm? = null,
        val failure: AppError? = null,
        /** A field the app does not fill became visible: the form is filed on the website. */
        val website: Boolean = false,
        val values: Map<Long, RequestFormValue> = emptyMap(),
        val visible: Set<Long> = emptySet(),
        val options: Map<Long, OptionsState> = emptyMap(),
        val errors: Map<Long, UiText> = emptyMap(),
        val banner: RequestFormBanner? = null,
        val syncing: Int = 0,
        /** Text fields typed into whose `form_update` waits for a pause. */
        val pendingText: Set<Long> = emptySet(),
        /** The field whose last `form_update` failed; the form cannot go on until one succeeds. */
        val syncFailed: Long? = null,
        val continueRequested: Boolean = false,
        val step: Step = Step.FORM,
        val sending: Boolean = false,
        val confirmBanner: UiText? = null,
        val result: RequestFormResult? = null,
        val checking: Boolean = false,
    ) {
        override fun toString(): String = "Model($templateId, $step)"
    }

    private companion object {
        const val TEXT_PAUSE_MS = 600L
        val NUMBER = Regex("""-?\d+([.,]\d+)?""")
    }
}
