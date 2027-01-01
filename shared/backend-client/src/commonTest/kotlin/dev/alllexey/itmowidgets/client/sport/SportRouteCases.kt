package dev.alllexey.itmowidgets.client.sport

import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcome
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.client.sport.model.SportAutoSignRequest
import dev.alllexey.itmowidgets.client.sport.model.SportFreeSignRequest
import dev.alllexey.itmowidgets.client.sport.model.SportSectionOccurrenceRequest
import dev.alllexey.itmowidgets.client.sport.model.SportSectionRequest
import dev.alllexey.itmowidgets.client.support.RouteCase
import dev.alllexey.itmowidgets.client.users.SyntheticUsers
import kotlin.time.Instant

/** One [RouteCase] per public function of [SportApi], with synthetic arguments; names are the fixture IDs. */
object SportRouteCases {
    const val ENTRY_ID = 11L

    /** Above `Int.MAX_VALUE`, so a path written through an `Int` would show. */
    const val LESSON_ID = 2_147_483_648L

    val lessonIds = listOf(9001L, 9002L)
    val freeRequest = SportFreeSignRequest(lessonId = 9001, forceSign = true)
    val autoRequest = SportAutoSignRequest(prototypeLessonId = 9101)
    const val SECTION_ID = 31L
    val sectionRequest = SportSectionRequest(lessonId = 9001)
    val occurrenceRequest = SportSectionOccurrenceRequest(start = Instant.parse("2026-11-04T07:00:00Z"), skipped = true)

    /** Backend's `requests/SportAttemptReportRequest.json`. */
    val attemptReport = SportAttemptReportRequest(
        attempt = "sport-free:11:3",
        lessonId = 9001,
        outcome = SportAttemptOutcome.FAILED,
        reason = "timeout",
        receivedAt = Instant.parse("2026-10-07T06:00:01Z"),
        startedAt = Instant.parse("2026-10-07T06:04:30Z"),
        finishedAt = Instant.parse("2026-10-07T06:04:45Z"),
    )

    /** Backend's `requests/SportAttemptReportRequestAndroid.json`: a skip with the FCM priorities. */
    val androidAttemptReport = SportAttemptReportRequest(
        attempt = "sport-auto:21:1",
        lessonId = 9001,
        outcome = SportAttemptOutcome.SKIPPED,
        reason = "lesson_ended",
        receivedAt = Instant.parse("2026-10-07T07:31:00Z"),
        finishedAt = Instant.parse("2026-10-07T07:31:02Z"),
        priority = PushPriority.NORMAL,
        originalPriority = PushPriority.HIGH,
    )

    val syncSportLessons = RouteCase("syncSportLessons") { sport.syncSportLessons(lessonIds) }
    val reportSportAttempt = RouteCase("reportSportAttempt") { sport.reportSportAttempt(attemptReport) }
    val friendsSportBookings = RouteCase("friendsSportBookings") { sport.friendsSportBookings() }
    val userSportBookings = RouteCase("userSportBookings") { sport.userSportBookings(SyntheticUsers.OTHER_ISU) }

    val mySportFreeSignEntries = RouteCase("mySportFreeSignEntries") { sport.mySportFreeSignEntries() }
    val createSportFreeSignEntry = RouteCase("createSportFreeSignEntry") {
        sport.createSportFreeSignEntry(freeRequest)
    }
    val cancelSportFreeSignEntry = RouteCase("cancelSportFreeSignEntry") { sport.cancelSportFreeSignEntry(ENTRY_ID) }
    val cancelSportFreeSignEntryByLesson = RouteCase("cancelSportFreeSignEntryByLesson") {
        sport.cancelSportFreeSignEntryByLesson(LESSON_ID)
    }
    val currentSportFreeSignQueues = RouteCase("currentSportFreeSignQueues") { sport.currentSportFreeSignQueues() }
    val markSportFreeSignEntrySatisfiedByLesson = RouteCase("markSportFreeSignEntrySatisfiedByLesson") {
        sport.markSportFreeSignEntrySatisfiedByLesson(LESSON_ID)
    }

    val sportAutoSignLimits = RouteCase("sportAutoSignLimits") { sport.sportAutoSignLimits() }
    val mySportAutoSignEntries = RouteCase("mySportAutoSignEntries") { sport.mySportAutoSignEntries() }
    val createSportAutoSignEntry = RouteCase("createSportAutoSignEntry") {
        sport.createSportAutoSignEntry(autoRequest)
    }
    val cancelSportAutoSignEntry = RouteCase("cancelSportAutoSignEntry") { sport.cancelSportAutoSignEntry(ENTRY_ID) }
    val cancelSportAutoSignEntryByLesson = RouteCase("cancelSportAutoSignEntryByLesson") {
        sport.cancelSportAutoSignEntryByLesson(LESSON_ID)
    }
    val sportForecast = RouteCase("sportForecast") { sport.sportForecast() }
    val currentSportAutoSignQueues = RouteCase("currentSportAutoSignQueues") { sport.currentSportAutoSignQueues() }
    val markSportAutoSignEntrySatisfiedByLesson = RouteCase("markSportAutoSignEntrySatisfiedByLesson") {
        sport.markSportAutoSignEntrySatisfiedByLesson(LESSON_ID)
    }

    val mySportSections = RouteCase("mySportSections") { sport.mySportSections() }
    val sportSectionSlots = RouteCase("sportSectionSlots") { sport.sportSectionSlots(lessonIds) }
    val createSportSection = RouteCase("createSportSection") { sport.createSportSection(sectionRequest) }
    val updateSportSectionOccurrence = RouteCase("updateSportSectionOccurrence") {
        sport.updateSportSectionOccurrence(SECTION_ID, occurrenceRequest)
    }
    val stopSportSection = RouteCase("stopSportSection") { sport.stopSportSection(SECTION_ID) }

    val all: List<RouteCase> = listOf(
        syncSportLessons,
        reportSportAttempt,
        friendsSportBookings,
        userSportBookings,
        mySportFreeSignEntries,
        createSportFreeSignEntry,
        cancelSportFreeSignEntry,
        cancelSportFreeSignEntryByLesson,
        currentSportFreeSignQueues,
        markSportFreeSignEntrySatisfiedByLesson,
        sportAutoSignLimits,
        mySportAutoSignEntries,
        createSportAutoSignEntry,
        cancelSportAutoSignEntry,
        cancelSportAutoSignEntryByLesson,
        sportForecast,
        currentSportAutoSignQueues,
        markSportAutoSignEntrySatisfiedByLesson,
        mySportSections,
        sportSectionSlots,
        createSportSection,
        updateSportSectionOccurrence,
        stopSportSection,
    )
}
