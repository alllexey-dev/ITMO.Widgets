package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.requests.RequestSubmitResult
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplate
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.feature.requests.data.demo.DemoRequestForms
import dev.alllexey.itmowidgets.feature.requests.domain.OpenedRequestFile
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestBlockProblem
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDictionaryRef
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldProblem
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFiledCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileLimits
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileSource
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormVisibility
import dev.alllexey.itmowidgets.feature.requests.domain.RequestPickedFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestSubmitOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestTemplateAttachment
import dev.alllexey.itmowidgets.feature.requests.domain.RequestUploadOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * The native form over MyItmoApi's `RequestsApi`: the catalog (v1 with the v2 forms merged in), a template's form, its
 * dictionaries, `form_update`, file uploads (`uploadRequestFile`, repeatable: an upload files nothing) and the one
 * write, `submitRequest` in [submit]. The templates of this process are kept in memory to encode values through the
 * library's builders; nothing is written to the disk, logged or sent anywhere but My ITMO, and a picked file's bytes
 * live only for its upload. [DemoMode] is checked before the client: the demo answers from [DemoRequestForms] (no v2
 * forms: they open my.itmo.ru, which the demo refuses), "uploads" a file without a request, and its submit fails with
 * [AppError.DemoUnavailable] without sending anything.
 *
 * A submit is one write, then a read: the own requests are read right before it (nothing is sent when that fails),
 * the request is sent once and never again by itself, and the own requests are read after it. When the answer was
 * lost, a request of the template that was not in the first read means it was filed.
 */
class RequestFormRepositoryImpl internal constructor(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val requests: RequestsRepository,
    private val dispatchers: AppDispatchers,
) : RequestFormRepository {

    /** A restored route has only the template id. The category is in the v1 catalog, not in the detailed form. */
    private val catalogEntries = MutableStateFlow<Map<Long, RequestCatalogEntry>>(emptyMap())

    /** Only open, native templates are allowed to supply field definitions for a write. */
    private val templates = MutableStateFlow<Map<Long, RequestTemplate>>(emptyMap())

    /** The request ids read right before the last submit of each template. */
    private val baselines = MutableStateFlow<Map<Long, Baseline>>(emptyMap())

    override suspend fun catalog(): AppResult<List<RequestCatalogEntry>> {
        // The demo has no v2 forms: they open my.itmo.ru, which the demo refuses.
        if (demo.isActive()) return AppResult.Success(DemoRequestForms.catalog.toEntries())
        val v1 = liveCatalog()
        if (v1 is AppResult.Failure) return v1
        // The v2 list is extra: when it fails, the v1 catalog stands alone.
        val v2 = read { client.requests.getRequestFormsV2() }
        val entries = (v1 as AppResult.Success).value
        return AppResult.Success(if (v2 is AppResult.Success) mergeV2(entries, v2.value) else entries)
    }

    private suspend fun liveCatalog(): AppResult<List<RequestCatalogEntry>> = read {
        client.requests.getRequestCatalog().toEntries().also { entries ->
            val index = entries.associateBy { it.id }
            catalogEntries.value = index
            templates.update { cached -> cached.filterKeys { index[it]?.websiteOnly == false } }
        }
    }

    override suspend fun form(templateId: Long): AppResult<RequestForm> {
        val template = if (demo.isActive()) {
            DemoRequestForms.template(templateId)?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.NotFound)
        } else {
            if (templateId !in catalogEntries.value) {
                val catalog = liveCatalog()
                if (catalog is AppResult.Failure) return catalog
            }
            val entry = catalogEntries.value[templateId] ?: return AppResult.Failure(AppError.NotFound)
            if (entry.websiteOnly) return AppResult.Success(websiteForm(templateId, entry.name))
            read { client.requests.getRequestTemplate(templateId) }
        }
        return when (template) {
            is AppResult.Failure -> template
            is AppResult.Success -> {
                val form = template.value.toForm(templateId)
                templates.update {
                    if (form.availability == RequestFormAvailability.Open) it + (templateId to template.value)
                    else it - templateId
                }
                AppResult.Success(form)
            }
        }
    }

    override suspend fun options(
        templateId: Long,
        ref: RequestDictionaryRef,
        values: Map<Long, RequestFormValue>,
        query: String?,
    ): AppResult<List<RequestFormOption>> {
        val template = templates.value[templateId] ?: return AppResult.Failure(AppError.NotFound)
        val field = template.fieldsData.firstOrNull { it.fieldId == ref.fieldId } ?: return AppResult.Failure(AppError.NotFound)
        // A sub-field asks its own dictionary with the multiple_field's id, as the site does.
        val sub = ref.subField?.let { field.multipleFieldData.getOrNull(it) ?: return AppResult.Failure(AppError.NotFound) }
        val dictionary = (if (sub != null) sub.dictionary else field.dictionaryId) ?: return AppResult.Success(emptyList())
        val dependsOn = (if (sub != null) sub.dependsId else field.dependentFieldId)?.let { parent ->
            template.fieldsData.firstOrNull { it.fieldId == parent }?.encode(values[parent])?.value?.takeIf { it.isNotEmpty() }
        }
        val search = query?.trim()?.takeIf { it.isNotEmpty() }
        if (demo.isActive()) return AppResult.Success(DemoRequestForms.options(dictionary, dependsOn, search).map { it.toOption() })
        return read {
            client.requests.getRequestDictionary(dictionary, fieldId = ref.fieldId, query = search, dependsOn = dependsOn)
                .filter { it.id.isNotEmpty() }
                .map { it.toOption() }
        }
    }

    override suspend fun visibility(
        templateId: Long,
        changed: Long,
        values: Map<Long, RequestFormValue>,
    ): AppResult<RequestFormVisibility> {
        val template = templates.value[templateId] ?: return AppResult.Failure(AppError.NotFound)
        // Every field of the template, visible or not, as the site sends it.
        val current = template.fieldsData.map { it.encode(values[it.fieldId]) }
        if (demo.isActive()) return AppResult.Success(DemoRequestForms.visibility(templateId, current))
        return read {
            val update = client.requests.updateRequestForm(changed, current)
            RequestFormVisibility(update.show.toSet(), update.hide.toSet())
        }
    }

    override suspend fun upload(file: RequestPickedFile): RequestUploadOutcome {
        val known = file.size
        if (known != null && known > RequestFileLimits.MAX_BYTES) return RequestUploadOutcome.TooLarge
        // Read off the main thread, at most one byte past the limit; the bytes live only for this call.
        val bytes = try {
            withContext(dispatchers.io) { file.read(RequestFileLimits.MAX_BYTES) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return RequestUploadOutcome.Failed(AppError.Unknown(e))
        } ?: return RequestUploadOutcome.TooLarge
        val name = file.name.trim().ifEmpty { FALLBACK_NAME }
        if (demo.isActive()) {
            return RequestUploadOutcome.Uploaded(RequestFormFile(DemoRequestForms.uploadedName(bytes.size), name, bytes.size.toLong()))
        }
        return when (val stored = read { client.requests.uploadRequestFile(bytes, uploadName(name), file.mimeType.ifBlank { OCTET_STREAM }) }) {
            is AppResult.Success -> RequestUploadOutcome.Uploaded(RequestFormFile(stored.value.name, name, bytes.size.toLong()))
            is AppResult.Failure -> RequestUploadOutcome.Failed(stored.error)
        }
    }

    override suspend fun attachment(attachment: RequestTemplateAttachment): AppResult<OpenedRequestFile> =
        requests.open(RequestFileSource.Template(attachment.fileId, attachment.name))

    override suspend fun submit(
        templateId: Long,
        values: Map<Long, RequestFormValue>,
        visible: Set<Long>,
    ): RequestSubmitOutcome = withContext(NonCancellable) { send(templateId, values, visible) }

    override suspend fun check(templateId: Long): RequestFiledCheck {
        val baseline = baselines.value[templateId] ?: return RequestFiledCheck.Unknown(AppError.NotFound)
        return when (val after = requests.refresh()) {
            is AppResult.Failure -> RequestFiledCheck.Unknown(after.error)
            is AppResult.Success -> after.value.requests
                .filter { it.id !in baseline.knownIds && baseline.matches(it) }
                .maxByOrNull { it.id }
                ?.let { RequestFiledCheck.Appeared(it.id) }
                ?: RequestFiledCheck.NotAppeared
        }
    }

    private suspend fun send(templateId: Long, values: Map<Long, RequestFormValue>, visible: Set<Long>): RequestSubmitOutcome {
        if (demo.isActive()) return RequestSubmitOutcome.Failed(AppError.DemoUnavailable)
        if (templateId !in templates.value) return RequestSubmitOutcome.Failed(AppError.NotFound)
        // A category can change while the confirmation is open. Never submit an unverified template.
        val catalog = liveCatalog()
        if (catalog is AppResult.Failure) return RequestSubmitOutcome.Failed(catalog.error)
        val template = templates.value[templateId] ?: return RequestSubmitOutcome.OnWebsite
        val before = requests.refresh()
        if (before is AppResult.Failure) return RequestSubmitOutcome.Failed(before.error)
        val known = (before as AppResult.Success).value.requests.map { it.id }.toSet()
        baselines.update { it + (templateId to Baseline(templateId, template.templateName.trim(), known)) }
        // Only the visible fields: My ITMO must not get the values of hidden ones.
        val payload = template.fieldsData.filter { it.fieldId in visible }.map { it.encode(values[it.fieldId]) }
        val answer = try {
            withContext(dispatchers.io) { client.requests.submitRequest(templateId, payload) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return when (val failure = classifyWriteFailure(e)) {
                null -> RequestSubmitOutcome.Unconfirmed(check(templateId))
                is WriteFailure.Refused -> RequestSubmitOutcome.Refused(failure.text)
                is WriteFailure.Failed -> RequestSubmitOutcome.Failed(failure.error)
            }
        }
        return when (answer) {
            is RequestSubmitResult.Submitted -> {
                requests.refresh()
                RequestSubmitOutcome.Filed(answer.requestId)
            }
            is RequestSubmitResult.Invalid -> RequestSubmitOutcome.Invalid(
                answer.errors.map { error ->
                    RequestFieldProblem(
                        error.fieldId.takeIf { id -> id > 0 },
                        error.errorText.trim(),
                        error.blockErrors.map { RequestBlockProblem(it.partNumber, it.fieldNumber, it.errorText.trim()) },
                    )
                },
            )
        }
    }

    private suspend fun <T> read(block: suspend () -> T): AppResult<T> =
        appResultOf({ it.toMyItmoAppError() }) { withContext(dispatchers.io) { block() } }

    private companion object {
        const val OCTET_STREAM = "application/octet-stream"
        const val FALLBACK_NAME = "file"

        /** The name sent with the bytes: one line, as the library requires. */
        fun uploadName(name: String): String = name.replace(LINE_BREAK, " ")

        val LINE_BREAK = Regex("[\r\n]")
    }

    /** The requests known before a submit of [templateId] named [templateName]. */
    private class Baseline(val templateId: Long, val templateName: String, val knownIds: Set<Long>) {
        /** A request of this template; my.itmo may omit `template_id`, then its name tells. */
        fun matches(request: Request): Boolean =
            request.templateId == templateId || request.templateId == null && request.name.trim() == templateName
    }
}
