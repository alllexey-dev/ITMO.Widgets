package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.navigation.RecordbookSubjectArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.schedule.SubjectLesson
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookBarsMerge
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookSessionWindow
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookSportState
import dev.alllexey.itmowidgets.feature.recordbook.domain.SessionExams
import dev.alllexey.itmowidgets.feature.recordbook.domain.earnsCreditFor
import dev.alllexey.itmowidgets.feature.recordbook.domain.formatRecordbookNumber
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.StudyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.studyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookAssessmentKind
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookProgram
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookRate
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubject
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubjectStatus
import dev.alllexey.itmowidgets.feature.recordbook.domain.subjectNameKey
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookPlurals
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** BARS as the list knows it. */
internal sealed interface RecordbookBarsData {
    /** Not connected in the recordbook. */
    data object Off : RecordbookBarsData

    /** Connected; the answer for this period has not come yet. */
    data object Pending : RecordbookBarsData

    /** The journals of this period, answered [at]. */
    data class Applied(val journals: List<RecordbookSubject>, val at: Instant) : RecordbookBarsData

    /** The session ended; [journals] of an earlier answer at [at] stay, dimmed. */
    data class Expired(val journals: List<RecordbookSubject>?, val at: Instant?) : RecordbookBarsData

    data class Failed(val error: AppError) : RecordbookBarsData
}

/** What the list has loaded; [RecordbookPresenter] puts it into words. */
internal data class RecordbookInput(
    val selection: RecordbookSelection,
    val official: List<RecordbookSubject>,
    val bars: RecordbookBarsData,
    val sport: RecordbookSportState?,
    val attention: Map<String, RecordbookAttentionReason>,
    val unread: Set<String>,
    val sheets: Map<Long, RecordbookSheetTotal>,
    val offerHidden: Boolean,
    val sourcesKey: String?,
    val today: LocalDate,
    val timeZone: TimeZone,
    /** The session's own lessons ahead (exams, credits, consultations) and the wall time to judge them by. */
    val sessionLessons: List<SubjectLesson> = emptyList(),
    val now: LocalDateTime = LocalDateTime(today, LocalTime(0, 0)),
)

/** The recordbook list in words: pure, so the rules are tested without a ViewModel. */
internal object RecordbookPresenter {

    /** `2 курс, 2025/2026`. */
    fun subtitle(selection: RecordbookSelection): UiText =
        UiText.Res(RecordbookStrings.recordbook_subtitle, listOf(selection.period.course, selection.period.studyYear))

    /** The header's action and its menu. */
    fun periods(selection: RecordbookSelection): RecordbookPeriods =
        RecordbookPeriods(
            label = semester(selection.period.semester),
            options = selection.program.periods.sortedByDescending { it.semester }.map { period ->
                RecordbookPeriodOption(
                    programId = selection.program.id,
                    semester = period.semester,
                    title = semester(period.semester),
                    detail = UiText.Res(RecordbookStrings.recordbook_subtitle, listOf(period.course, period.studyYear)),
                    selected = period.semester == selection.period.semester,
                )
            },
        )

    /** The programmes with periods, the newest first; null when there is nothing to pick. */
    fun programs(programs: List<RecordbookProgram>, selection: RecordbookSelection): RecordbookPrograms? {
        val listed = programs.filter { it.periods.isNotEmpty() }
        if (listed.size < 2) return null
        return RecordbookPrograms(
            name = programName(selection.program),
            options = listed.sortedByDescending { program -> program.periods.maxOf { it.studyYear } }.map { program ->
                val first = program.periods.minOf { it.studyYear }
                val last = program.periods.maxOf { it.studyYear }
                RecordbookProgramOption(
                    id = program.id,
                    name = programName(program),
                    years = if (first == last) first else "$first – $last",
                    selected = program.id == selection.program.id,
                )
            },
        )
    }

    private fun programName(program: RecordbookProgram): UiText =
        if (program.name.isBlank()) UiText.Res(RecordbookStrings.recordbook_program_label) else UiText.Dynamic(program.name)

    /** One list: what needs action first, then the rest; the session's hero only while [RecordbookSessionWindow] is open. */
    fun content(input: RecordbookInput): RecordbookBody.Content {
        val journals = when (val bars = input.bars) {
            is RecordbookBarsData.Applied -> bars.journals
            is RecordbookBarsData.Expired -> bars.journals
            else -> null
        }
        val shown = journals?.let { RecordbookBarsMerge.apply(input.official, it) } ?: input.official
        val entries = input.official.zip(shown) { official, merged ->
            Entry(
                official = official,
                shown = merged,
                points = RecordbookPointsRule.pick(official, merged, input.sheets[official.disciplineId]),
                sportCreditEarned = input.sport.earnsCreditFor(merged),
            )
        }
        val sections = listOfNotNull(
            section(RecordbookStrings.recordbook_attention_section, entries.filter { it.official.key in input.attention }, input),
            section(RecordbookStrings.recordbook_disciplines_section, entries.filter { it.official.key !in input.attention }, input),
        )
        val session = RecordbookSessionWindow.isOpen(input.selection.period, input.official, input.today, input.timeZone)
        return RecordbookBody.Content(
            summary = if (session) summary(entries, nextExam(entries, input)) else null,
            barsNotice = when (val bars = input.bars) {
                is RecordbookBarsData.Expired -> RecordbookBarsNotice.Expired
                is RecordbookBarsData.Failed -> RecordbookBarsNotice.Failed(bars.error)
                else -> null
            },
            sections = sections,
            barsOffer = input.bars == RecordbookBarsData.Off && !input.offerHidden,
            sources = input.sourcesKey?.let { key -> entries.firstOrNull { it.official.key == key } }
                ?.takeUnless { it.official.isPhysicalEducation }
                ?.let { sources(it, input) },
        )
    }

    /** A subject as My ITMO lists it, as the list shows it (BARS laid over when it has a journal) and its [points]. */
    private data class Entry(
        val official: RecordbookSubject,
        val shown: RecordbookSubject,
        val points: RecordbookPoints,
        val sportCreditEarned: Boolean,
    ) {
        val fromBars: Boolean get() = shown.barsJournal != null
    }

    private fun section(title: String, entries: List<Entry>, input: RecordbookInput): RecordbookSection? =
        entries.takeIf { it.isNotEmpty() }
            ?.let { RecordbookSection(UiText.Res(title), it.map { entry -> row(entry, input) }) }

    private fun row(entry: Entry, input: RecordbookInput): RecordbookRow {
        val subject = entry.shown
        val reason = input.attention[entry.official.key]
        val metaTone = when {
            entry.sportCreditEarned -> RecordbookTone.OK
            reason == null -> RecordbookTone.NEUTRAL
            reason is RecordbookAttentionReason.SportShort -> RecordbookTone.WARN
            else -> RecordbookTone.BAD
        }
        val metaText = when {
            entry.sportCreditEarned -> UiText.Res(RecordbookStrings.recordbook_sport_credit_earned)
            reason != null -> reasonText(reason)
            else -> meta(subject, input)
        }
        val stale = source(entry) == RecordbookSource.BARS && input.bars is RecordbookBarsData.Expired
        val source = source(entry)
        return RecordbookRow(
            id = subject.entryId,
            key = entry.official.key,
            name = subject.name,
            meta = metaText,
            metaTone = metaTone,
            value = value(entry, input, if (reason == null) RecordbookTone.PRIMARY else metaTone),
            source = sourceLabel(source, if (stale) (input.bars as RecordbookBarsData.Expired).at else null, input),
            stale = stale,
            unread = subjectNameKey(subject.name) in input.unread,
            target = if (subject.isPhysicalEducation) RecordbookTarget.Sport else RecordbookTarget.Subject(args(input.selection, subject)),
            hasSources = !subject.isPhysicalEducation,
            pending = input.bars == RecordbookBarsData.Pending && !subject.isPhysicalEducation,
        )
    }

    /** Sport for physical education, else the source [RecordbookPointsRule] picked. */
    private fun source(entry: Entry): RecordbookSource =
        if (entry.official.isPhysicalEducation) RecordbookSource.SPORT else entry.points.source

    private fun value(entry: Entry, input: RecordbookInput, tone: RecordbookTone): RecordbookValue {
        val subject = entry.shown
        if (subject.absent) return RecordbookValue.Result(UiText.Res(RecordbookStrings.recordbook_absent), RecordbookTone.BAD)
        result(subject)?.let { return it }
        if (subject.isPhysicalEducation) {
            val score = (input.sport as? RecordbookSportState.Content)?.score ?: return RecordbookValue.None
            val scale = maxOf(SPORT_SCALE, score.total).toFloat()
            return RecordbookValue.Sport(
                text = score.total.toString(),
                visits = score.attendances / scale,
                bonus = score.creditedBonus / scale,
                goalReached = score.goalReached,
            )
        }
        val text = entry.points.text ?: return RecordbookValue.None
        return RecordbookValue.Points(text, share(entry.points.points), tone)
    }

    /** A final result as a pill: passed in green, failed in red. */
    private fun result(subject: RecordbookSubject): RecordbookValue.Result? = when (val rate = subject.normalizedRate) {
        RecordbookRate.InProgress -> null
        RecordbookRate.Credit -> RecordbookValue.Result(UiText.Res(RecordbookStrings.recordbook_rate_credit), RecordbookTone.OK)
        is RecordbookRate.Grade -> RecordbookValue.Result(
            UiText.Dynamic(rate.code),
            if (subject.status == RecordbookSubjectStatus.PASSED) RecordbookTone.OK else RecordbookTone.BAD,
        )
    }

    private fun share(points: Double?): Float = ((points ?: 0.0) / MAX_POINTS).coerceIn(0.0, 1.0).toFloat()

    /** The kind, with the exam date while it is ahead; physical education adds that its points come from sport. */
    private fun meta(subject: RecordbookSubject, input: RecordbookInput): UiText {
        val kind = UiText.Dynamic(subject.controlType.trim())
        if (subject.isPhysicalEducation) return UiText.Res(RecordbookStrings.recordbook_sport_meta, listOf(kind))
        val date = subject.examDate?.toLocalDateTime(input.timeZone)?.date
        if (date != null && date >= input.today && subject.status != RecordbookSubjectStatus.PASSED) {
            return UiText.Joined(listOf(kind, UiText.Dynamic(date.format(DateTexts.DAY_MONTH))), " ")
        }
        return kind
    }

    private fun reasonText(reason: RecordbookAttentionReason): UiText = when (reason) {
        RecordbookAttentionReason.Failed -> UiText.Res(RecordbookStrings.recordbook_reason_failed)
        RecordbookAttentionReason.Absent -> UiText.Res(RecordbookStrings.recordbook_absent)
        is RecordbookAttentionReason.BelowMinimum ->
            UiText.Res(RecordbookStrings.recordbook_reason_below_minimum, listOf(reason.controlName))
        is RecordbookAttentionReason.SportShort ->
            UiText.Plural(RecordbookPlurals.recordbook_reason_sport, reason.remaining, listOf(reason.remaining))
    }

    /** `БАРС`; an old BARS answer adds its time or date: `БАРС, 4 сент.`. */
    private fun sourceLabel(source: RecordbookSource, staleAt: Instant?, input: RecordbookInput): UiText {
        val label = UiText.Res(
            when (source) {
                RecordbookSource.BARS -> RecordbookStrings.recordbook_source_bars
                RecordbookSource.MY_ITMO -> RecordbookStrings.recordbook_source_myitmo
                RecordbookSource.SHEET -> RecordbookStrings.recordbook_source_sheet
                RecordbookSource.SPORT -> RecordbookStrings.recordbook_source_sport
            },
        )
        val at = staleAt?.toLocalDateTime(input.timeZone) ?: return label
        return UiText.Res(RecordbookStrings.recordbook_source_since, listOf(label, moment(at, input.today)))
    }

    /** `11:05` today, `4 сент.` before. */
    private fun moment(at: LocalDateTime, today: LocalDate): String =
        if (at.date == today) at.time.format(DateTexts.TIME)
        else "${at.date.format(DateTexts.DAY)} ${at.date.format(DateTexts.MONTH_SHORT)}"

    /**
     * The hero's next exam: only in the current half-year, whose subjects the lessons ahead can be; matched to a
     * subject still to pass ([SessionExams.nextOf]).
     */
    private fun nextExam(entries: List<Entry>, input: RecordbookInput): RecordbookNextExam? {
        if (input.sessionLessons.isEmpty() || input.selection.period.studyHalf() != StudyHalf.of(input.today)) return null
        val next = SessionExams.nextOf(entries.map { it.shown }, input.sessionLessons, input.now) ?: return null
        val subject = next.subject ?: return null
        return RecordbookNextExam(
            title = SessionExamTexts.nextTitle(next.work),
            subject = subject.name,
            line = SessionExamTexts.line(next.lesson, input.today),
            consultation = next.consultation?.let { consultation ->
                UiText.Res(
                    RecordbookStrings.recordbook_next_consultation,
                    listOf(UiText.LowercaseFirst(SessionExamTexts.line(consultation, input.today))),
                )
            },
            target = RecordbookTarget.Subject(args(input.selection, subject)),
        )
    }

    private fun summary(entries: List<Entry>, next: RecordbookNextExam?): RecordbookSummary {
        val passed = entries.filter { it.sportCreditEarned || it.shown.status == RecordbookSubjectStatus.PASSED }
        val graded = passed.filter { !it.official.isPhysicalEducation && it.shown.assessmentKind != RecordbookAssessmentKind.CREDIT }
            .mapNotNull { it.points.points }
        return RecordbookSummary(
            passed = UiText.Res(RecordbookStrings.recordbook_session_passed, listOf(passed.size)),
            of = UiText.Res(RecordbookStrings.recordbook_session_of, listOf(entries.size)),
            share = if (entries.isEmpty()) 0f else passed.size.toFloat() / entries.size,
            average = graded.takeIf { it.isNotEmpty() }?.let {
                UiText.Res(RecordbookStrings.recordbook_session_average, listOf(formatRecordbookNumber(it.average())))
            },
            next = next,
        )
    }

    private fun sources(entry: Entry, input: RecordbookInput): RecordbookSources {
        val shown = source(entry)
        val sheet = input.sheets[entry.official.disciplineId]
        val official = entry.official.score?.takeIf { it.isFinite() }?.let(::formatRecordbookNumber)
        val barsValue = entry.shown.takeIf { entry.fromBars }?.score?.takeIf { it.isFinite() }?.let(::formatRecordbookNumber)
        val bars = RecordbookSourceRow(
            source = RecordbookSource.BARS,
            title = UiText.Res(RecordbookStrings.recordbook_sources_bars),
            note = UiText.Res(
                when {
                    input.bars == RecordbookBarsData.Off -> RecordbookStrings.recordbook_sources_bars_off
                    input.bars is RecordbookBarsData.Expired -> RecordbookStrings.recordbook_sources_bars_expired
                    entry.fromBars -> RecordbookStrings.recordbook_sources_bars_note
                    else -> RecordbookStrings.recordbook_sources_bars_missing
                },
            ),
            value = barsValue,
            shown = shown == RecordbookSource.BARS,
        )
        val myItmo = RecordbookSourceRow(
            source = RecordbookSource.MY_ITMO,
            title = UiText.Res(RecordbookStrings.recordbook_sources_myitmo),
            note = UiText.Res(RecordbookStrings.recordbook_sources_myitmo_note),
            value = official,
            shown = shown == RecordbookSource.MY_ITMO,
        )
        val table = RecordbookSourceRow(
            source = RecordbookSource.SHEET,
            title = UiText.Res(RecordbookStrings.recordbook_sources_sheet),
            note = when {
                sheet == null -> UiText.Res(RecordbookStrings.recordbook_sources_sheet_off)
                !sheet.fresh -> UiText.Res(RecordbookStrings.recordbook_sources_sheet_stale)
                sheet.updatedAt == null -> UiText.Res(RecordbookStrings.recordbook_sources_sheet_note)
                else -> UiText.Res(
                    RecordbookStrings.recordbook_sources_sheet_updated,
                    listOf(moment(sheet.updatedAt.toLocalDateTime(input.timeZone), input.today)),
                )
            },
            value = sheet?.value,
            shown = shown == RecordbookSource.SHEET,
        )
        return RecordbookSources(
            id = entry.official.key,
            caption = UiText.Joined(
                listOf(UiText.Dynamic(entry.official.name), UiText.LowercaseFirst(UiText.Dynamic(entry.official.controlType.trim()))),
                ", ",
            ),
            rows = listOf(bars, myItmo, table).sortedByDescending { it.shown },
            note = UiText.Res(
                when {
                    entry.points.text == null -> RecordbookStrings.recordbook_sources_why_none
                    shown == RecordbookSource.BARS -> RecordbookStrings.recordbook_sources_why_bars
                    shown == RecordbookSource.SHEET -> RecordbookStrings.recordbook_sources_why_sheet
                    else -> RecordbookStrings.recordbook_sources_why_myitmo
                },
            ),
            target = RecordbookTarget.Subject(args(input.selection, entry.shown)),
        )
    }

    private fun args(selection: RecordbookSelection, subject: RecordbookSubject) = RecordbookSubjectArgs(
        entryId = subject.entryId,
        programId = selection.program.id,
        semester = selection.period.semester,
        studyYear = selection.period.studyYear,
        barsPlan = subject.barsJournal?.planId,
        barsType = subject.barsJournal?.type,
        barsIdentifier = subject.barsJournal?.identifier,
        disciplineId = subject.disciplineId,
        controlType = subject.controlType.trim(),
    )

    private fun semester(number: Int): UiText = UiText.Res(RecordbookStrings.subject_semester, listOf(number))

    private const val MAX_POINTS = 100.0
    private const val SPORT_SCALE = 100
}
