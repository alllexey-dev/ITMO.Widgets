package dev.alllexey.itmowidgets.feature.requests.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDictionaryRef
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFiledCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormBlock
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormSubField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormVisibility
import dev.alllexey.itmowidgets.feature.requests.domain.RequestPickedFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestSubmitOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestUploadOutcome
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormPresenter.FileState
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormPresenter.OptionsState
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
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
 *    answer; a field of a kind the app does not render that becomes visible sends the student to my.itmo.ru. A
 *    dictionary's options load when it shows and again when the field it depends on changes, which also empties it; a
 *    searchable one asks My ITMO with the typed text after a pause ([search]). A picked file uploads at once
 *    ([pickFile]) and its stored name becomes the field's value; a `multiple_field` holds blocks of sub-fields
 *    ([addBlock], [removeBlock]). `Далее` waits for the replays and uploads, checks required and number fields and
 *    moves on.
 * 2. **Confirmation.** The name and the visible values as they will be sent; `Отправить` sends once.
 * 3. **Result.** Filed; or, when the answer was lost, whether the list read after it has a new request of the
 *    template, and when nobody can tell, it says so and offers no new send. My ITMO's field errors go back to the
 *    form under their fields (a block's under its sub-field); a refusal without fields stays on the confirmation as
 *    My ITMO wrote it.
 *
 * Values and picked files are personal: kept in memory only (a file's bytes only while it uploads), never logged.
 */
class RequestFormViewModel(
    private val repository: RequestFormRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val queue = EventQueue<RequestFormEvent>()

    /** What the screen asks of its platform: open a downloaded attachment. */
    val events: Flow<RequestFormEvent> = queue.events

    private val model = MutableStateFlow(Model())
    private val sync = Mutex()
    private val textJobs = mutableMapOf<Long, Job>()
    private val fileJobs = mutableMapOf<RequestFieldKey, Job>()
    private var searchJob: Job? = null
    private var loading: Job? = null
    private var nextBlockId = 1L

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

    fun setText(fieldId: Long, text: String) = setText(RequestFieldKey(fieldId), text)

    /** Typed text of a text or number field or sub-field; My ITMO's visibility follows after a pause. */
    fun setText(key: RequestFieldKey, text: String) {
        val slot = editable(key) ?: return
        if (slot.kind != RequestFormFieldKind.TEXT && slot.kind != RequestFormFieldKind.NUMBER) return
        if ((valueAt(model.value.values, key) as? RequestFormValue.Text)?.text == text) return
        model.update { it.copy(values = withValue(it.values, key, RequestFormValue.Text(text)), errors = it.errors - key) }
        val fieldId = key.fieldId
        textJobs[fieldId]?.cancel()
        model.update { it.copy(pendingText = it.pendingText + fieldId) }
        textJobs[fieldId] = viewModelScope.launch {
            delay(TEXT_PAUSE_MS)
            replay(fieldId)
        }
    }

    fun setDate(fieldId: Long, year: Int, month: Int, day: Int) = setDate(RequestFieldKey(fieldId), year, month, day)

    fun setDate(key: RequestFieldKey, year: Int, month: Int, day: Int) {
        val slot = editable(key) ?: return
        val moment = RequestFormMoment(year, month, day)
        val value = when (slot.kind) {
            RequestFormFieldKind.DATE -> RequestFormValue.Date(RequestFormPresenter.date(moment) ?: return)
            RequestFormFieldKind.DATE_TIME -> {
                val old = (valueAt(model.value.values, key) as? RequestFormValue.DateTime)?.dateTime
                RequestFormValue.DateTime(RequestFormPresenter.dateTime(moment.copy(hour = old?.hour ?: 0, minute = old?.minute ?: 0)) ?: return)
            }
            else -> return
        }
        change(key, value)
    }

    fun setDateTime(fieldId: Long, year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        setDateTime(RequestFieldKey(fieldId), year, month, day, hour, minute)

    fun setDateTime(key: RequestFieldKey, year: Int, month: Int, day: Int, hour: Int, minute: Int) {
        val slot = editable(key) ?: return
        if (slot.kind != RequestFormFieldKind.DATE_TIME) return
        val value = RequestFormPresenter.dateTime(RequestFormMoment(year, month, day, hour, minute)) ?: return
        change(key, RequestFormValue.DateTime(value))
    }

    fun clear(fieldId: Long) = clear(RequestFieldKey(fieldId))

    /** Empties a date, a date-time, a choice or a file. */
    fun clear(key: RequestFieldKey) {
        val slot = editable(key) ?: return
        val empty = when (slot.kind) {
            RequestFormFieldKind.DATE -> RequestFormValue.Date(null)
            RequestFormFieldKind.DATE_TIME -> RequestFormValue.DateTime(null)
            RequestFormFieldKind.CHOICE -> RequestFormValue.Choice(emptyList())
            RequestFormFieldKind.FILE -> return removeFile(key)
            else -> return
        }
        change(key, empty)
    }

    fun select(fieldId: Long, optionId: String) = select(RequestFieldKey(fieldId), optionId)

    /** A tap on [optionId]: picks it in a single choice, toggles it in a multiple one. */
    fun select(key: RequestFieldKey, optionId: String) {
        val slot = editable(key) ?: return
        if (slot.kind != RequestFormFieldKind.CHOICE) return
        val option = known(key, optionId) ?: return
        val chosen = (valueAt(model.value.values, key) as? RequestFormValue.Choice)?.options.orEmpty()
        val next = when {
            !slot.multiple -> listOf(option)
            chosen.any { it.id == optionId } -> chosen.filterNot { it.id == optionId }
            else -> chosen + option
        }
        change(key, RequestFormValue.Choice(next))
    }

    fun setChoices(fieldId: Long, optionIds: List<String>) = setChoices(RequestFieldKey(fieldId), optionIds)

    /** The options [optionIds] of a choice, chosen at once (a dialog's `Готово`, a search's pick). */
    fun setChoices(key: RequestFieldKey, optionIds: List<String>) {
        val slot = editable(key) ?: return
        if (slot.kind != RequestFormFieldKind.CHOICE) return
        val next = optionIds.mapNotNull { known(key, it) }
        change(key, RequestFormValue.Choice(if (slot.multiple) next else next.take(1)))
    }

    fun retryOptions(fieldId: Long) = retryOptions(RequestFieldKey(fieldId))

    /** Asks for a dictionary's options again after they failed. */
    fun retryOptions(key: RequestFieldKey) {
        val ref = ref(key)
        if (dictionaryField(ref) != null) ensureOptions(ref, force = true)
    }

    /**
     * The search field of the picker of [key], a searchable dictionary: My ITMO is asked with [query] after a pause;
     * a blank query shows the first answer again. Also call it with "" when the picker opens.
     */
    fun search(key: RequestFieldKey, query: String) {
        if (editable(key)?.kind != RequestFormFieldKind.CHOICE) return
        val current = model.value.search
        // The same query again is a retry only after it failed.
        if (current != null && current.key == key && current.query == query && current.results !is OptionsState.Failed) return
        searchJob?.cancel()
        if (query.isBlank()) {
            model.update { it.copy(search = SearchModel(key, query, null)) }
            return
        }
        model.update { it.copy(search = SearchModel(key, query, OptionsState.Loading(query))) }
        val templateId = model.value.templateId ?: return
        searchJob = viewModelScope.launch {
            delay(SEARCH_PAUSE_MS)
            val result = repository.options(templateId, ref(key), model.value.values, query.trim())
            model.update { state ->
                val open = state.search
                // An answer for a query the field no longer has is dropped.
                if (open == null || open.key != key || open.query != query) return@update state
                val results = when (result) {
                    is AppResult.Success -> OptionsState.Ready(query, result.value)
                    is AppResult.Failure -> OptionsState.Failed(query)
                }
                state.copy(search = open.copy(results = results), known = withKnown(state.known, ref(key), (result as? AppResult.Success)?.value))
            }
        }
    }

    /** The picker of a searchable dictionary closed. */
    fun endSearch() {
        searchJob?.cancel()
        model.update { it.copy(search = null) }
    }

    /**
     * A file picked for the file field or sub-field [key]: it replaces the one there and uploads at once; its stored
     * name becomes the value. Nothing is uploaded past the app's limit.
     */
    fun pickFile(key: RequestFieldKey, file: RequestPickedFile) {
        if (editable(key)?.kind != RequestFormFieldKind.FILE) return
        upload(key, file)
    }

    /** `Повторить` on a file whose upload failed. */
    fun retryUpload(key: RequestFieldKey) {
        val failed = model.value.files[key] as? FileUpload.Failed ?: return
        if (editable(key) == null) return
        upload(key, failed.file)
    }

    /** Removes the file of [key], or the failed or running upload of one. */
    fun removeFile(key: RequestFieldKey) {
        if (editable(key)?.kind != RequestFormFieldKind.FILE) return
        fileJobs.remove(key)?.cancel()
        model.update { it.copy(files = it.files - key, errors = it.errors - key) }
        change(key, RequestFormValue.File(null))
        maybeProceed()
    }

    /** `Добавить «Дисциплина»`: one more empty block, up to My ITMO's most. */
    fun addBlock(fieldId: Long) {
        val field = editable(RequestFieldKey(fieldId))?.owner ?: return
        if (field.kind != RequestFormFieldKind.BLOCKS) return
        val blocks = (model.value.values[fieldId] as? RequestFormValue.Blocks)?.blocks.orEmpty()
        if (blocks.size >= (field.maxBlocks ?: Int.MAX_VALUE)) return
        val block = RequestFormBlock(nextBlockId++, field.subFields.map { emptyValue(it.kind) })
        change(RequestFieldKey(fieldId), RequestFormValue.Blocks(blocks + block))
    }

    /** Removes the block [blockId] while more than one is left; its uploads stop and its errors go. */
    fun removeBlock(fieldId: Long, blockId: Long) {
        val field = editable(RequestFieldKey(fieldId))?.owner ?: return
        if (field.kind != RequestFormFieldKind.BLOCKS) return
        val blocks = (model.value.values[fieldId] as? RequestFormValue.Blocks)?.blocks.orEmpty()
        if (blocks.size <= 1 || blocks.none { it.id == blockId }) return
        fileJobs.keys.filter { it.fieldId == fieldId && it.blockId == blockId }.forEach { fileJobs.remove(it)?.cancel() }
        model.update { state ->
            state.copy(
                files = state.files.filterKeys { !(it.fieldId == fieldId && it.blockId == blockId) },
                errors = state.errors.filterKeys { !(it.fieldId == fieldId && it.blockId == blockId) },
            )
        }
        change(RequestFieldKey(fieldId), RequestFormValue.Blocks(blocks.filterNot { it.id == blockId }))
        maybeProceed()
    }

    /** Downloads the template's attachment [key] and opens it; one at a time. */
    fun openAttachment(key: String) {
        val state = model.value
        if (state.downloading != null) return
        val attachment = state.form?.attachments?.firstOrNull { RequestFormPresenter.attachmentKey(it) == key } ?: return
        model.update { it.copy(downloading = key, failedFiles = it.failedFiles - key) }
        viewModelScope.launch {
            val result = repository.attachment(attachment)
            model.update { it.copy(downloading = null) }
            when (result) {
                is AppResult.Success -> queue.send(RequestFormEvent.OpenFile(key, result.value.uri, result.value.mimeType))
                is AppResult.Failure ->
                    model.update { it.copy(failedFiles = it.failedFiles + (key to RequestSheetPresenter.fileError(result.error))) }
            }
        }
    }

    /** No app on the device views the downloaded attachment [key]. */
    fun onOpenFailed(key: String) {
        model.update { it.copy(failedFiles = it.failedFiles + (key to UiText.Res(RequestsStrings.requests_file_no_viewer))) }
    }

    /** `Повторить` after a visibility update failed. */
    fun retrySync() {
        val failed = model.value.syncFailed ?: return
        viewModelScope.launch { replay(failed) }
    }

    /** `Далее`: waits for the visibility updates and uploads, checks the fields and shows the confirmation. */
    fun next() {
        val state = model.value
        if (state.step != Step.FORM || state.form?.availability != RequestFormAvailability.Open || state.website) return
        when {
            state.pendingText.isNotEmpty() -> {
                model.update { it.copy(continueRequested = true) }
                state.pendingText.forEach { id ->
                    textJobs.remove(id)?.cancel()
                    viewModelScope.launch { replay(id) }
                }
            }
            state.syncing > 0 || state.uploading -> model.update { it.copy(continueRequested = true) }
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
        if (state.step != Step.CONFIRM || state.sending || state.form?.availability != RequestFormAvailability.Open || state.website) return
        model.update { it.copy(sending = true, confirmBanner = null) }
        viewModelScope.launch {
            val outcome = repository.submit(templateId, state.values.filterKeys { it in state.visible }, state.visible)
            model.update { it.copy(sending = false) }
            when (outcome) {
                RequestSubmitOutcome.OnWebsite -> model.update { it.copy(step = Step.FORM, website = true) }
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
                            values = form.fields.associate { field -> field.id to numbered(field.initial) },
                            visible = form.fields.filter { field -> field.shownInitially }.map { field -> field.id }.toSet(),
                        )
                    }
                    if (form.availability == RequestFormAvailability.Open) visibleDictionaries().forEach { ensureOptions(it) }
                }
            }
        }
    }

    /** The blocks of an initial value get this view model's ids. */
    private fun numbered(value: RequestFormValue): RequestFormValue =
        if (value is RequestFormValue.Blocks) RequestFormValue.Blocks(value.blocks.map { it.copy(id = nextBlockId++) }) else value

    /** A field or sub-field the student may change, while the form is the step: its field, sub-field and kind. */
    private fun editable(key: RequestFieldKey): Slot? {
        val state = model.value
        if (state.step != Step.FORM || state.form?.availability != RequestFormAvailability.Open || state.website) return null
        val field = state.form.fields.firstOrNull { it.id == key.fieldId && !it.readOnly && it.kind.supported } ?: return null
        if (!key.inBlock) return Slot(field, null)
        if (field.kind != RequestFormFieldKind.BLOCKS) return null
        val sub = field.subFields.getOrNull(key.sub) ?: return null
        val blocks = (state.values[field.id] as? RequestFormValue.Blocks)?.blocks.orEmpty()
        if (blocks.none { it.id == key.blockId }) return null
        return Slot(field, sub)
    }

    /** The dictionary [key] asks: the field's own, or its column in every block. */
    private fun ref(key: RequestFieldKey) = RequestDictionaryRef(key.fieldId, if (key.inBlock) key.sub else null)

    /** An option of [key]'s dictionary seen in any answer of this form, or one chosen now. */
    private fun known(key: RequestFieldKey, optionId: String): RequestFormOption? {
        val state = model.value
        return (state.options[ref(key)] as? OptionsState.Ready)?.options?.firstOrNull { it.id == optionId }
            ?: state.known[ref(key)]?.get(optionId)
            ?: (valueAt(state.values, key) as? RequestFormValue.Choice)?.options?.firstOrNull { it.id == optionId }
    }

    private fun withKnown(
        known: Map<RequestDictionaryRef, Map<String, RequestFormOption>>,
        ref: RequestDictionaryRef,
        options: List<RequestFormOption>?,
    ): Map<RequestDictionaryRef, Map<String, RequestFormOption>> {
        if (options.isNullOrEmpty()) return known
        return known + (ref to known[ref].orEmpty() + options.associateBy { it.id })
    }

    /** A new value of a picked field or sub-field: its dependents empty, then My ITMO's visibility for it. */
    private fun change(key: RequestFieldKey, value: RequestFormValue) {
        if (valueAt(model.value.values, key) == value) return
        model.update { state ->
            val values = withValue(state.values, key, value).let { next ->
                if (key.inBlock) next else emptyDependents(key.fieldId, state.form?.fields.orEmpty(), next)
            }
            state.copy(values = values, errors = state.errors - key)
        }
        visibleDictionaries().filter { dependsOn(it) != null }.forEach { ensureOptions(it) }
        textJobs.remove(key.fieldId)?.cancel()
        viewModelScope.launch { replay(key.fieldId) }
    }

    /**
     * Every dictionary that depends on [parent], and on those, emptied: its options were for another value. A
     * column of a `multiple_field` that depends on it is emptied in every block, as on the site.
     */
    private fun emptyDependents(
        parent: Long,
        fields: List<RequestFormField>,
        values: Map<Long, RequestFormValue>,
    ): Map<Long, RequestFormValue> {
        val columns = fields.filter { it.kind == RequestFormFieldKind.BLOCKS }.fold(values) { next, field ->
            val emptied = field.subFields.indices.filter { field.subFields[it].dependsOn == parent && field.subFields[it].kind == RequestFormFieldKind.CHOICE }
            val blocks = next[field.id] as? RequestFormValue.Blocks
            if (emptied.isEmpty() || blocks == null) {
                next
            } else {
                next + (
                    field.id to RequestFormValue.Blocks(
                        blocks.blocks.map { block ->
                            block.copy(values = block.values.mapIndexed { index, value -> if (index in emptied) RequestFormValue.Choice(emptyList()) else value })
                        },
                    )
                    )
            }
        }
        return fields
            .filter { it.dependsOn == parent && it.kind == RequestFormFieldKind.CHOICE }
            .fold(columns) { next, child ->
                if ((next[child.id] as? RequestFormValue.Choice)?.options.isNullOrEmpty()) {
                    next
                } else {
                    emptyDependents(child.id, fields, next + (child.id to RequestFormValue.Choice(emptyList())))
                }
            }
    }

    /** The dictionaries of the visible fields: choice fields and the choice columns of visible `multiple_field`s. */
    private fun visibleDictionaries(): List<RequestDictionaryRef> {
        val state = model.value
        return state.form?.fields.orEmpty().filter { it.id in state.visible }.flatMap { field ->
            when (field.kind) {
                RequestFormFieldKind.CHOICE -> listOf(RequestDictionaryRef(field.id))
                RequestFormFieldKind.BLOCKS -> field.subFields.indices
                    .filter { field.subFields[it].kind == RequestFormFieldKind.CHOICE }
                    .map { RequestDictionaryRef(field.id, it) }
                else -> emptyList()
            }
        }
    }

    /** The field of a dictionary [ref], with its column when it is one. */
    private fun dictionaryField(ref: RequestDictionaryRef): Pair<RequestFormField, RequestFormSubField?>? {
        val field = model.value.form?.fields?.firstOrNull { it.id == ref.fieldId } ?: return null
        val sub = ref.subField?.let { field.subFields.getOrNull(it) ?: return null }
        return field to sub
    }

    private fun dependsOn(ref: RequestDictionaryRef): Long? =
        dictionaryField(ref)?.let { (field, sub) -> if (sub != null) sub.dependsOn else field.dependsOn }

    /** Loads [ref]'s options for the current value of the field it depends on, unless they are there. */
    private fun ensureOptions(ref: RequestDictionaryRef, force: Boolean = false) {
        val templateId = model.value.templateId ?: return
        val dependsOn = dependencyKey(dependsOn(ref), model.value.values)
        val current = model.value.options[ref]
        if (!force && current != null && current.dependsOn == dependsOn && current !is OptionsState.Failed) return
        model.update { it.copy(options = it.options + (ref to OptionsState.Loading(dependsOn))) }
        viewModelScope.launch {
            val result = repository.options(templateId, ref, model.value.values)
            model.update { state ->
                // An answer for a value the parent no longer has is dropped.
                if (state.options[ref]?.dependsOn != dependsOn) return@update state
                val options = when (result) {
                    is AppResult.Success -> OptionsState.Ready(dependsOn, result.value)
                    is AppResult.Failure -> OptionsState.Failed(dependsOn)
                }
                state.copy(options = state.options + (ref to options), known = withKnown(state.known, ref, (result as? AppResult.Success)?.value))
            }
            if (result is AppResult.Success && ref.subField == null) fillTheOnlyOption(ref.fieldId, result.value)
        }
    }

    /** A required, empty dictionary with exactly one option takes it, as the reference client does. */
    private fun fillTheOnlyOption(fieldId: Long, options: List<RequestFormOption>) {
        val state = model.value
        val field = state.form?.fields?.firstOrNull { it.id == fieldId } ?: return
        if (!field.required || field.readOnly || options.size != 1 || field.id !in state.visible) return
        if (state.values[field.id]?.isEmpty == false || state.step != Step.FORM) return
        change(RequestFieldKey(field.id), RequestFormValue.Choice(options))
    }

    private fun dependencyKey(parent: Long?, values: Map<Long, RequestFormValue>): String {
        parent ?: return ""
        return when (val value = values[parent]) {
            is RequestFormValue.Choice -> value.options.joinToString(",") { it.id }
            null -> ""
            else -> RequestFormPresenter.shown(value).orEmpty()
        }
    }

    private fun upload(key: RequestFieldKey, file: RequestPickedFile) {
        fileJobs.remove(key)?.cancel()
        val upload = FileUpload.Uploading(file)
        // The new file replaces the old one at once: until it is stored the field has none.
        model.update { it.copy(files = it.files + (key to upload), errors = it.errors - key) }
        change(key, RequestFormValue.File(null))
        fileJobs[key] = viewModelScope.launch {
            val outcome = repository.upload(file)
            // Removed or replaced meanwhile: this answer is not the field's any more.
            if (model.value.files[key] !== upload) return@launch
            fileJobs.remove(key)
            when (outcome) {
                is RequestUploadOutcome.Uploaded -> {
                    model.update { it.copy(files = it.files - key) }
                    change(key, RequestFormValue.File(outcome.file))
                }
                RequestUploadOutcome.TooLarge -> model.update { it.copy(files = it.files + (key to FileUpload.TooLarge(file))) }
                is RequestUploadOutcome.Failed ->
                    model.update { it.copy(files = it.files + (key to FileUpload.Failed(file, outcome.error.toUiText()))) }
            }
            maybeProceed()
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
        maybeProceed()
    }

    /** `Далее` was asked while the form was busy: it goes on once nothing runs, unless an update failed. */
    private fun maybeProceed() {
        val state = model.value
        if (state.continueRequested && state.syncing == 0 && state.pendingText.isEmpty() && !state.uploading) {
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
        if (!model.value.website) visibleDictionaries().forEach { ensureOptions(it) }
    }

    /** The app's own check of the visible fields; the confirmation when it passes. */
    private fun proceed() {
        val state = model.value
        val form = state.form ?: return
        if (state.step != Step.FORM || form.availability != RequestFormAvailability.Open || state.website) return
        val errors = mutableMapOf<RequestFieldKey, UiText>()
        form.fields.filter { it.id in state.visible && it.kind.supported }.forEach { field ->
            val value = state.values[field.id]
            if (field.kind == RequestFormFieldKind.BLOCKS) {
                val blocks = (value as? RequestFormValue.Blocks)?.blocks.orEmpty()
                blocks.forEach { block ->
                    field.subFields.forEachIndexed { index, sub ->
                        problem(sub.kind, sub.required, block.values.getOrNull(index))
                            ?.let { errors[RequestFieldKey(field.id, block.id, index)] = UiText.Res(it) }
                    }
                }
                // A required field whose columns are all optional still needs something in it.
                if (field.required && field.subFields.none { it.required } && (value == null || value.isEmpty)) {
                    errors[RequestFieldKey(field.id)] = UiText.Res(RequestsStrings.requests_form_required)
                }
            } else {
                problem(field.kind, field.required, value)?.let { errors[RequestFieldKey(field.id)] = UiText.Res(it) }
            }
        }
        if (errors.isNotEmpty()) {
            model.update { it.copy(errors = errors) }
        } else {
            model.update { it.copy(step = Step.CONFIRM, confirmBanner = null, banner = null) }
        }
    }

    private fun problem(kind: RequestFormFieldKind, required: Boolean, value: RequestFormValue?): String? = when {
        required && (value == null || value.isEmpty) -> RequestsStrings.requests_form_required
        kind == RequestFormFieldKind.NUMBER && value is RequestFormValue.Text &&
            value.text.isNotBlank() && !NUMBER.matches(value.text.trim()) -> RequestsStrings.requests_form_number
        else -> null
    }

    /**
     * My ITMO's field errors: each under its field; a block's under its sub-field (or over its block), by My ITMO's
     * 1-based numbers; numbers that point nowhere fall back to the field's own text; errors of fields the student
     * does not see go to the banner.
     */
    private fun rejected(outcome: RequestSubmitOutcome.Invalid) {
        model.update { state ->
            val shown = state.form?.fields.orEmpty().filter { it.id in state.visible && it.kind.supported }.associateBy { it.id }
            val errors = mutableMapOf<RequestFieldKey, UiText>()
            val other = mutableListOf<String>()
            outcome.problems.forEach { problem ->
                val field = problem.fieldId?.let(shown::get)
                if (field == null) {
                    other += listOf(problem.text) + problem.blocks.map { it.text }
                    return@forEach
                }
                val blocks = (state.values[field.id] as? RequestFormValue.Blocks)?.blocks.orEmpty()
                val unresolved = mutableListOf<String>()
                problem.blocks.forEach { block ->
                    val target = block.block?.let { blocks.getOrNull(it - 1) }
                    val sub = block.subField
                    when {
                        field.kind != RequestFormFieldKind.BLOCKS || target == null -> unresolved += block.text
                        sub == null -> errors[RequestFieldKey(field.id, target.id)] = text(block.text)
                        sub - 1 in field.subFields.indices -> errors[RequestFieldKey(field.id, target.id, sub - 1)] = text(block.text)
                        else -> unresolved += block.text
                    }
                }
                val fieldText = listOf(problem.text).plus(unresolved).filter { it.isNotEmpty() }.distinct().joinToString("\n")
                if (fieldText.isNotEmpty() || problem.blocks.isEmpty()) errors[RequestFieldKey(field.id)] = text(fieldText)
            }
            val texts = other.filter { it.isNotEmpty() }
            state.copy(
                step = Step.FORM,
                errors = errors,
                banner = RequestFormBanner(
                    if (texts.isEmpty()) UiText.Res(RequestsStrings.requests_form_rejected) else UiText.Dynamic(texts.joinToString("\n")),
                ),
            )
        }
    }

    private fun text(value: String): UiText = UiText.Dynamic(value.ifEmpty { "-" })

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
                header = RequestFormPresenter.header(form, description = false),
                rows = visibleFields(form, state).flatMap { RequestFormPresenter.confirmRows(it, state.values[it.id]) },
                sending = state.sending,
                banner = state.confirmBanner,
            )
            else -> RequestFormContent.Editing(
                header = RequestFormPresenter.header(form),
                fields = visibleFields(form, state).mapNotNull { fieldRow(it, state) },
                banner = if (state.syncFailed != null) {
                    RequestFormBanner(UiText.Res(RequestsStrings.requests_form_sync_failed), retry = true)
                } else {
                    state.banner
                },
                busy = state.syncing > 0 || state.pendingText.isNotEmpty() || state.uploading,
                today = RequestFormPresenter.moment(time.today()),
                attachments = RequestFormPresenter.attachments(form.attachments, state.downloading, state.failedFiles),
                search = state.search?.let { search(it, state) },
            )
        }
    }

    private fun fieldRow(field: RequestFormField, state: Model): RequestFormFieldRow? {
        val key = RequestFieldKey(field.id)
        val blocks = if (field.kind == RequestFormFieldKind.BLOCKS) {
            RequestFormPresenter.blocks(
                field,
                state.values[field.id],
                sub = { block, index, sub ->
                    val subKey = RequestFieldKey(field.id, block.id, index)
                    RequestFormPresenter.subField(
                        field, block, index, sub,
                        state.options[RequestDictionaryRef(field.id, index)],
                        state.errors[subKey],
                        state.files[subKey]?.let(::fileState),
                    )
                },
                blockError = { block -> state.errors[RequestFieldKey(field.id, block.id)] },
            )
        } else {
            null
        }
        return RequestFormPresenter.field(
            field,
            state.values[field.id],
            state.options[RequestDictionaryRef(field.id)],
            state.errors[key],
            state.files[key]?.let(::fileState),
            blocks,
        )
    }

    private fun fileState(upload: FileUpload): FileState = when (upload) {
        is FileUpload.Uploading -> FileState.Uploading(upload.file.name, upload.file.size)
        is FileUpload.Failed -> FileState.Failed(upload.file.name, upload.file.size, upload.reason)
        is FileUpload.TooLarge -> FileState.TooLarge(upload.file.name, upload.file.size)
    }

    private fun search(search: SearchModel, state: Model): RequestFormSearch {
        val chosen = (valueAt(state.values, search.key) as? RequestFormValue.Choice)?.options.orEmpty()
        val results = when (val answer = search.results ?: state.options[ref(search.key)]) {
            null, is OptionsState.Loading -> RequestFormOptions.Loading
            is OptionsState.Failed -> RequestFormOptions.Failed
            is OptionsState.Ready -> RequestFormPresenter.optionRows(answer.options, chosen)
        }
        return RequestFormSearch(search.key, search.query, results, chosen.map { it.id })
    }

    private fun visibleFields(form: RequestForm, state: Model) = form.fields.filter { it.id in state.visible && it.kind.supported }

    /** A field, and its column when the key is in a block; [kind] is what the control sets. */
    private class Slot(val owner: RequestFormField, val sub: RequestFormSubField?) {
        val kind: RequestFormFieldKind = sub?.kind ?: owner.kind
        val multiple: Boolean = sub == null && owner.multiple
    }

    /** A picked file's upload that is not the field's value (yet); [file] is kept to try again. */
    private sealed interface FileUpload {
        val file: RequestPickedFile

        class Uploading(override val file: RequestPickedFile) : FileUpload

        data class Failed(override val file: RequestPickedFile, val reason: UiText) : FileUpload

        data class TooLarge(override val file: RequestPickedFile) : FileUpload
    }

    /** The open search of [key]: [results] null while [query] is blank (the first answer shows). */
    private data class SearchModel(val key: RequestFieldKey, val query: String, val results: OptionsState?)

    private enum class Step { FORM, CONFIRM, DONE }

    private data class Model(
        val templateId: Long? = null,
        val form: RequestForm? = null,
        val failure: AppError? = null,
        /** A field the app does not render became visible: the form is filed on the website. */
        val website: Boolean = false,
        val values: Map<Long, RequestFormValue> = emptyMap(),
        val visible: Set<Long> = emptySet(),
        val options: Map<RequestDictionaryRef, OptionsState> = emptyMap(),
        /** Every option seen per dictionary (first answers and searches), to pick one a search found. */
        val known: Map<RequestDictionaryRef, Map<String, RequestFormOption>> = emptyMap(),
        val errors: Map<RequestFieldKey, UiText> = emptyMap(),
        val banner: RequestFormBanner? = null,
        val syncing: Int = 0,
        /** Fields typed into whose `form_update` waits for a pause. */
        val pendingText: Set<Long> = emptySet(),
        /** The field whose last `form_update` failed; the form cannot go on until one succeeds. */
        val syncFailed: Long? = null,
        val continueRequested: Boolean = false,
        val files: Map<RequestFieldKey, FileUpload> = emptyMap(),
        val search: SearchModel? = null,
        val downloading: String? = null,
        val failedFiles: Map<String, UiText> = emptyMap(),
        val step: Step = Step.FORM,
        val sending: Boolean = false,
        val confirmBanner: UiText? = null,
        val result: RequestFormResult? = null,
        val checking: Boolean = false,
    ) {
        /** A file is on its way to My ITMO: `Далее` waits for it. */
        val uploading: Boolean get() = files.values.any { it is FileUpload.Uploading }

        override fun toString(): String = "Model($templateId, $step)"
    }

    private companion object {
        const val TEXT_PAUSE_MS = 600L

        /** The pause after typing in a searchable dictionary before My ITMO is asked. */
        const val SEARCH_PAUSE_MS = 400L
        val NUMBER = Regex("""-?\d+([.,]\d+)?""")

        /** The value of [key]: a field's own, or a sub-value of one of its blocks. */
        fun valueAt(values: Map<Long, RequestFormValue>, key: RequestFieldKey): RequestFormValue? {
            val value = values[key.fieldId]
            if (!key.inBlock) return value
            return (value as? RequestFormValue.Blocks)?.blocks?.firstOrNull { it.id == key.blockId }?.values?.getOrNull(key.sub)
        }

        /** [values] with [value] at [key]. */
        fun withValue(values: Map<Long, RequestFormValue>, key: RequestFieldKey, value: RequestFormValue): Map<Long, RequestFormValue> {
            if (!key.inBlock) return values + (key.fieldId to value)
            val blocks = values[key.fieldId] as? RequestFormValue.Blocks ?: return values
            return values + (
                key.fieldId to RequestFormValue.Blocks(
                    blocks.blocks.map { block ->
                        if (block.id != key.blockId) block else block.copy(values = block.values.mapIndexed { i, v -> if (i == key.sub) value else v })
                    },
                )
                )
        }

        /** The empty value of a sub-field of [kind]. */
        fun emptyValue(kind: RequestFormFieldKind): RequestFormValue = when (kind) {
            RequestFormFieldKind.DATE -> RequestFormValue.Date(null)
            RequestFormFieldKind.CHOICE -> RequestFormValue.Choice(emptyList())
            RequestFormFieldKind.FILE -> RequestFormValue.File(null)
            else -> RequestFormValue.Text("")
        }
    }
}
