package dev.alllexey.itmowidgets.feature.finances.data.check

import dev.alllexey.itmowidgets.core.bell.BellItem
import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.EntryRoute
import dev.alllexey.itmowidgets.core.notification.AppNotification
import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.payments.Money
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheck
import dev.alllexey.itmowidgets.core.payments.check.PaymentsNoticeLog
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.storage.PaymentsCheckPreferences
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.RecordingPaymentsNotifier
import dev.alllexey.itmowidgets.core.text.PaymentTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.feature.finances.FinancesHarness
import dev.alllexey.itmowidgets.feature.finances.data.bell.ScholarshipBellSource
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

/**
 * The check `Общежитие и оплата` with the scholarship's part over the real MyItmoApi on a `MockEngine` and a fixed
 * clock (12:00 Moscow on 8 November): the baseline, one bell event and one notification per new payment date, the
 * switch, the cadence and the demo.
 */
class ScholarshipCheckTest {

    private val dispatcher = StandardTestDispatcher()
    private var harness = FinancesHarness(dispatcher)
    private val notifier = RecordingPaymentsNotifier()
    private val preferences = PaymentsCheckPreferences(InMemoryPreferencesDataStore())
    private lateinit var check: PaymentsCheck

    init {
        build()
    }

    @Test
    fun theFirstAnswerIsABaselineThatRecordsNoOldPayout() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")

        assertEquals(CheckOutcome.DONE, check.run())

        assertEquals(emptyList(), ScholarshipBellSource(harness.scholarshipBell).observe().first())
        assertEquals(emptyList(), notifier.shown)
    }

    @Test
    fun eachNewPaymentDateIsOneBellEventAndOneNotificationThatHidesTheAmountOnTheLockScreen() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        check.run()
        harness.clock.advanceBy(24.hours)
        harness.scholarship("scholarship-payouts-new.json")
        check.run()
        harness.clock.advanceBy(24.hours)
        check.run()

        val at = harness.clock.now() - 24.hours
        assertEquals(
            listOf(item("2026-11-06", "6 ноября", 300_000, at), item("2026-11-05", "5 ноября", 500_025, at)),
            ScholarshipBellSource(harness.scholarshipBell).observe().first(),
        )
        assertEquals(
            listOf(notification("6 ноября", 300_000), notification("5 ноября", 500_025)),
            notifier.shown.map { it.copy(id = 0) },
        )
        assertEquals(2, notifier.shown.map { it.id }.distinct().size)
    }

    @Test
    fun aPayoutFoundByTheScreenIsInTheBellAndNotifiedOnTheNextRun() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        check.run()
        harness.scholarship("scholarship-payouts-new.json")
        harness.scholarshipRepository().refresh()

        harness.clock.advanceBy(24.hours)
        harness.scholarship("scholarship-payouts-new.json")
        check.run()

        assertEquals(2, ScholarshipBellSource(harness.scholarshipBell).observe().first().size)
        assertEquals(2, notifier.shown.size)
    }

    @Test
    fun withTheSwitchOffTheBellStillRecordsAndNothingIsPostedLater() = runTest(dispatcher) {
        preferences.setNotificationsEnabled(false)
        harness.scholarship("scholarship-payouts.json")
        check.run()
        harness.clock.advanceBy(24.hours)
        harness.scholarship("scholarship-payouts-new.json")
        check.run()

        preferences.setNotificationsEnabled(true)
        harness.clock.advanceBy(24.hours)
        check.run()

        assertEquals(2, ScholarshipBellSource(harness.scholarshipBell).observe().first().size)
        assertEquals(emptyList(), notifier.shown)
    }

    @Test
    fun theScholarshipIsAskedAboutOnceADay() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        assertEquals(CheckOutcome.DONE, check.run())
        val first = harness.requests.size

        harness.clock.advanceBy(21.hours)
        assertEquals(CheckOutcome.SKIPPED, check.run())
        harness.clock.advanceBy(3.hours)
        assertEquals(CheckOutcome.DONE, check.run())

        assertEquals(2 * first, harness.requests.size)
    }

    @Test
    fun theNotificationAndTheNoticeLogCarryNoAccount() = runTest(dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        check.run()
        harness.clock.advanceBy(24.hours)
        harness.scholarship("scholarship-payouts-new.json")
        check.run()

        val files = listOf("/no-backup/payments_notices.json", "/no-backup/scholarship_bell.json")
            .map { path -> harness.files.read(path.toPath()) { readUtf8() } }
        for (text in files + notifier.shown.toString()) {
            assertFalse("40817" in text, text)
            assertFalse("***" in text, text)
            assertFalse("комментарий" in text, text)
        }
    }

    @Test
    fun theDemoSendsNothingAndPostsNothing() = runTest(dispatcher) {
        harness = FinancesHarness(dispatcher, demo = true)
        build()

        assertEquals(CheckOutcome.SKIPPED, check.run())

        assertEquals(emptyList(), harness.requests)
        assertEquals(emptyList(), notifier.shown)
        assertEquals(emptyList(), ScholarshipBellSource(harness.scholarshipBell).observe().first())
    }

    private fun build() {
        check = PaymentsCheck(
            parts = listOf(ScholarshipCheckPart(harness.scholarshipRepository(), harness.scholarshipBell)),
            preferences = preferences,
            log = PaymentsNoticeLog.over(AtomicTextFile("/no-backup/payments_notices.json".toPath(), harness.files), harness.clock, harness.dispatchers),
            notifier = notifier,
            sessionTokens = FakeSessionTokenStore(),
            demo = harness.demoMode,
            clock = harness.clock,
            time = harness.time,
        )
    }

    private fun line(date: String, kopecks: Long) = UiText.Joined(listOf(UiText.Dynamic(date), PaymentTexts.money(Money(kopecks))), " · ")

    private fun item(id: String, date: String, kopecks: Long, at: kotlin.time.Instant) = BellItem(
        id = "scholarship:payout:$id",
        kind = BellKind.PAYMENT,
        at = at,
        title = UiText.Res(FinancesStrings.scholarship_bell_title),
        text = line(date, kopecks),
        target = EntryRoute(AppTab.HOME, overlay = AppRoutes.Scholarship),
    )

    private fun notification(date: String, kopecks: Long) = AppNotification(
        channel = AppNotificationChannels.DORMITORY_PAYMENTS,
        id = 0,
        title = UiText.Res(FinancesStrings.scholarship_bell_title),
        text = line(date, kopecks),
        destination = NotificationDestination.Scholarship,
        publicTitle = UiText.Res(FinancesStrings.scholarship_bell_title),
    )
}
