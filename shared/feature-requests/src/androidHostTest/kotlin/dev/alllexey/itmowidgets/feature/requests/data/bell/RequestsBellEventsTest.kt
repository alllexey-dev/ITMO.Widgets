package dev.alllexey.itmowidgets.feature.requests.data.bell

import dev.alllexey.itmowidgets.core.bell.BellEvent
import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

/** The diff of two stored answers: a new `status_name` of the same request id is the only event. */
class RequestsBellEventsTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = RequestsHarness(dispatcher)
    private val events = RequestsBellEvents(AtomicTextFile("/no-backup/requests_bell.json".toPath(), harness.files), harness.clock, harness.dispatchers)

    @Test
    fun theFirstAnswerIsABaseline() = runTest(dispatcher) {
        events.record(null, answer(request(1, "В работе")))

        assertEquals(emptyList(), events.observe().first())
    }

    @Test
    fun aNewStatusLabelOfTheSameRequestIsAnEventWithBothLabels() = runTest(dispatcher) {
        events.record(answer(request(1, "На рассмотрении")), answer(request(1, " Готова к выдаче "), at = LATER))

        assertEquals(
            listOf(
                BellEvent(
                    id = "requests:status:1:${LATER.toEpochMilliseconds()}",
                    type = RequestsBellEvents.STATUS_CHANGED,
                    at = LATER.toEpochMilliseconds(),
                    values = listOf("1", "Справка об обучении", "На рассмотрении", "Готова к выдаче"),
                ),
            ),
            events.observe().first(),
        )
    }

    @Test
    fun aStatusNumberUnderTheSameLabelIsNoEvent() = runTest(dispatcher) {
        events.record(answer(request(1, "Обработана", status = 1)), answer(request(1, "Обработана", status = 2), at = LATER))

        assertEquals(emptyList(), events.observe().first())
    }

    @Test
    fun aNewOrAGoneRequestAndAChangeOfAnythingElseAreNoEvent() = runTest(dispatcher) {
        events.record(
            answer(request(1, "Обработана"), request(2, "В работе")),
            answer(request(1, "Обработана", notice = "Новый комментарий", updatedAt = LATER), request(3, "В работе"), at = LATER),
        )

        assertEquals(emptyList(), events.observe().first())
    }

    @Test
    fun aStatusThatLostItsLabelIsNoEvent() = runTest(dispatcher) {
        events.record(answer(request(1, "В работе")), answer(request(1, " "), at = LATER))

        assertEquals(emptyList(), events.observe().first())
    }

    @Test
    fun theBellRowNamesTheRequestAndOpensItsSheet() = runTest(dispatcher) {
        events.record(answer(request(7, "")), answer(request(7, "Готова к выдаче"), at = LATER))

        assertEquals(
            listOf(
                BellItem(
                    id = "requests:status:7:${LATER.toEpochMilliseconds()}",
                    kind = BellKind.REQUEST,
                    at = LATER,
                    title = UiText.Dynamic("Справка об обучении"),
                    was = UiText.Res(RequestsStrings.requests_status_unknown),
                    now = UiText.Dynamic("Готова к выдаче"),
                    target = EntryRoute(AppTab.HOME, overlay = AppRoutes.RequestDetails(7)),
                ),
            ),
            RequestsBellSource(events).observe().first(),
        )
    }

    private fun answer(vararg requests: Request, at: Instant = EARLIER) = RequestsAnswer(requests.toList(), at)

    private fun request(id: Long, statusName: String, status: Int = 4, notice: String = "", updatedAt: Instant = EARLIER) = Request(
        id = id,
        name = "Справка об обучении",
        notice = notice,
        status = status,
        statusName = statusName,
        templateId = 9101,
        createdAt = EARLIER,
        updatedAt = updatedAt,
    )

    private companion object {
        val EARLIER = Instant.parse("2026-12-15T09:00:00Z")
        val LATER = EARLIER + 3.hours
    }
}
