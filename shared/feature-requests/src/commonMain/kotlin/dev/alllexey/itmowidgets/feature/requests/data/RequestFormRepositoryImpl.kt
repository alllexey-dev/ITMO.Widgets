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
import dev.alllexey.itmowidgets.feature.requests.domain.NativeRequestTemplates
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldProblem
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFiledCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormVisibility
import dev.alllexey.itmowidgets.feature.requests.domain.RequestSubmitOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * The native form over MyItmoApi's `RequestsApi`: the catalog, a template's form, its dictionaries, `form_update`
 * and the one write, `submitRequest` in [submit]. The templates of this process are kept in memory to encode values
 * through the library's builders; nothing is written to the disk, logged or sent anywhere but My ITMO. [DemoMode] is
 * checked before the client: the demo answers from [DemoRequestForms] (its native templates only: the others open
 * my.itmo.ru) and its submit fails with [AppError.DemoUnavailable] without sending anything.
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

    /** The templates loaded in this process by id: the fields the values are encoded for. */
    private val templates = MutableStateFlow<Map<Long, RequestTemplate>>(emptyMap())

    /** The request ids read right before the last submit of each template. */
    private val baselines = MutableStateFlow<Map<Long, Baseline>>(emptyMap())

    override suspend fun catalog(): AppResult<List<RequestCatalogEntry>> {
        // The demo lists only the native templates: the others open my.itmo.ru, which the demo refuses.
        if (demo.isActive()) {
            return AppResult.Success(DemoRequestForms.catalog.toEntries().filter { NativeRequestTemplates.isNative(it.id) })
        }
        return read { client.requests.getRequestCatalog().toEntries() }
    }

    override suspend fun form(templateId: Long): AppResult<RequestForm> {
        // A template outside the whitelist is not even asked for: it is filed on the website.
        if (!NativeRequestTemplates.isNative(templateId)) {
            return AppResult.Success(RequestForm(templateId, "", "", emptyList(), RequestFormAvailability.OnWebsite, emptyList()))
        }
        val template = if (demo.isActive()) {
            DemoRequestForms.template(templateId)?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.NotFound)
        } else {
            read { client.requests.getRequestTemplate(templateId) }
        }
        return when (template) {
            is AppResult.Failure -> template
            is AppResult.Success -> {
                templates.update { it + (templateId to template.value) }
                AppResult.Success(template.value.toForm(templateId))
            }
        }
    }

    override suspend fun options(
        templateId: Long,
        fieldId: Long,
        values: Map<Long, RequestFormValue>,
    ): AppResult<List<RequestFormOption>> {
        val template = templates.value[templateId] ?: return AppResult.Failure(AppError.NotFound)
        val field = template.fieldsData.firstOrNull { it.fieldId == fieldId } ?: return AppResult.Failure(AppError.NotFound)
        val dictionary = field.dictionaryId ?: return AppResult.Success(emptyList())
        val dependsOn = field.dependentFieldId?.let { parent ->
            template.fieldsData.firstOrNull { it.fieldId == parent }?.encode(values[parent])?.value?.takeIf { it.isNotEmpty() }
        }
        if (demo.isActive()) return AppResult.Success(DemoRequestForms.options(dictionary, dependsOn).map { it.toOption() })
        return read {
            client.requests.getRequestDictionary(dictionary, fieldId = fieldId, dependsOn = dependsOn)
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
        val template = templates.value[templateId] ?: return RequestSubmitOutcome.Failed(AppError.NotFound)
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
                answer.errors.map { RequestFieldProblem(it.fieldId.takeIf { id -> id > 0 }, it.errorText.trim()) },
            )
        }
    }

    private suspend fun <T> read(block: suspend () -> T): AppResult<T> =
        appResultOf({ it.toMyItmoAppError() }) { withContext(dispatchers.io) { block() } }

    /** The requests known before a submit of [templateId] named [templateName]. */
    private class Baseline(val templateId: Long, val templateName: String, val knownIds: Set<Long>) {
        /** A request of this template; my.itmo may omit `template_id`, then its name tells. */
        fun matches(request: Request): Boolean =
            request.templateId == templateId || request.templateId == null && request.name.trim() == templateName
    }
}
