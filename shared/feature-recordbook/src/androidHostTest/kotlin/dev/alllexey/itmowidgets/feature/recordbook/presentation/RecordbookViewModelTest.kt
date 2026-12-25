package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.sport.SportScorePeriod
import dev.alllexey.itmowidgets.core.sport.SportScoreSummary
import dev.alllexey.itmowidgets.core.testing.FakeScheduleRefreshGateway
import dev.alllexey.itmowidgets.core.testing.FakeSportScoreRepository
import dev.alllexey.itmowidgets.core.testing.FakeSubjectLessonsGateway
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.subjectLesson
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.recordbook.FakeBarsPreference
import dev.alllexey.itmowidgets.feature.recordbook.FakeBarsRepository
import dev.alllexey.itmowidgets.feature.recordbook.FakeMarkTrackingRepository
import dev.alllexey.itmowidgets.feature.recordbook.FakeRecordbookProgramStore
import dev.alllexey.itmowidgets.feature.recordbook.FakeRecordbookRepository
import dev.alllexey.itmowidgets.feature.recordbook.FakeSheetScoresRepository
import dev.alllexey.itmowidgets.feature.recordbook.MainDispatcherRule
import dev.alllexey.itmowidgets.feature.recordbook.TEST_HALF
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookSportResolver
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.StudyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookControl
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookPeriod
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookProgram
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubject
import dev.alllexey.itmowidgets.feature.recordbook.markNews
import dev.alllexey.itmowidgets.feature.recordbook.recordbookProgram
import dev.alllexey.itmowidgets.feature.recordbook.recordbookSubject
import dev.alllexey.itmowidgets.feature.recordbook.sheetScore
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookPlurals
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookStrings
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordbookViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    private val repository = FakeRecordbookRepository()
    private val sport = FakeSportScoreRepository()
    private val marks = FakeMarkTrackingRepository()
    private val programStore = FakeRecordbookProgramStore()

    private val scheduleLessons = FakeSubjectLessonsGateway()
    private val scheduleRefresh = FakeScheduleRefreshGateway()

    private fun model(
        date: String = "2026-09-07",
        sheets: FakeSheetScoresRepository = FakeSheetScoresRepository(),
        time: FixedAcademicTime = FixedAcademicTime(LocalDate.parse(date)),
    ) = RecordbookViewModel(repository, FakeBarsRepository(), FakeBarsPreference(), RecordbookSportResolver(sport),
        time, marks, sheets, SessionLessonsLoader(scheduleLessons, scheduleRefresh, time), programStore)

    private fun loaded(vm: RecordbookViewModel = model()) = vm.apply { refresh(RefreshMode.Silent) }

    @Test fun `loads current academic period without asking sport for regular subjects`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        assertEquals(3, vm.uiState.value.selectedSemester)
        assertEquals(0, sport.periodRequests)
    }

    @Test fun `exam and coursework sharing est id retain their own labels scores keys and routes`() = runTest {
        val exam = recordbookSubject(name = "Информационные системы").copy(rate = null, score = 41.0)
        val coursework = exam.copy(controlType = "Курсовая работа", score = 28.0)
        repository.subjects = AppResult.Success(listOf(exam, coursework))
        val vm = loaded(); advanceUntilIdle()
        val rows = vm.uiState.value.rows

        assertEquals(listOf(UiText.Dynamic("Экзамен"), UiText.Dynamic("Курсовая работа")), rows.map { it.meta })
        assertEquals(listOf("41", "28"), rows.map { (it.value as RecordbookValue.Points).text })
        assertEquals(2, rows.map { it.key }.distinct().size)
        val targets = rows.map { (it.target as RecordbookTarget.Subject).args }
        assertEquals(listOf(42L, 42L), targets.map { it.entryId })
        assertEquals(listOf("Экзамен", "Курсовая работа"), targets.map { it.controlType })
        assertEquals(listOf(1L, 1L), targets.map { it.disciplineId })

        repository.subjects = AppResult.Success(listOf(coursework, exam))
        vm.refresh(RefreshMode.Pull); advanceUntilIdle()
        assertEquals(rows.map { it.key }.reversed(), vm.uiState.value.rows.map { it.key })
    }

    @Test fun `unassigned entry ids do not overwrite other curriculum disciplines`() = runTest {
        val first = recordbookSubject(id = 0, name = "Первый предмет").copy(rate = null)
        val second = first.copy(name = "Второй предмет", disciplineId = 2)
        repository.subjects = AppResult.Success(listOf(first, second))
        val vm = loaded(); advanceUntilIdle()

        assertEquals(listOf(first.name, second.name), vm.uiState.value.rows.map { it.name })
        assertEquals(2, vm.uiState.value.rows.map { it.key }.distinct().size)
    }

    @Test fun `a failed exam does not put coursework with the same est id into attention`() = runTest {
        val exam = recordbookSubject().copy(rate = "2/FX")
        val coursework = exam.copy(controlType = "Курсовая работа", rate = null, score = null)
        repository.subjects = AppResult.Success(listOf(exam, coursework))
        val vm = loaded(); advanceUntilIdle()
        val sections = vm.uiState.value.content.sections

        assertEquals(listOf(exam.key), sections[0].rows.map { it.key })
        assertEquals(listOf(coursework.key), sections[1].rows.map { it.key })
        assertEquals(UiText.Dynamic("Курсовая работа"), sections[1].rows.single().meta)
    }

    @Test fun `sources sheet selects the requested assessment when est ids repeat`() = runTest {
        val exam = recordbookSubject().copy(rate = null, score = 41.0)
        val coursework = exam.copy(controlType = "Курсовая работа", score = 28.0)
        repository.subjects = AppResult.Success(listOf(exam, coursework))
        val vm = loaded(); advanceUntilIdle()

        for (subject in listOf(coursework, exam)) {
            vm.openSources(subject.key)
            val sources = vm.uiState.value.content.sources!!
            assertEquals(subject.key, sources.id)
            assertEquals(subject.controlType, sources.target.args.controlType)
            assertEquals(subject.disciplineId, sources.target.args.disciplineId)
            assertEquals(if (subject == exam) "41" else "28", sources.rows.single { it.source == RecordbookSource.MY_ITMO }.value)
        }
    }

    @Test fun `the header says the course and year and offers every period newest first`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(UiText.Res(RecordbookStrings.recordbook_subtitle, listOf(2, "2026/2027")), state.subtitle)
        assertEquals(UiText.Res(RecordbookStrings.subject_semester, listOf(3)), state.periods!!.label)
        assertEquals(listOf(3, 2, 1), state.periods!!.options.map { it.semester })
        assertNull(state.programs)
    }

    /** The old programme first, as a server that keeps it for the half-year may list it. */
    private fun transferred(oldActual: Boolean = false, newActual: Boolean = true): List<RecordbookProgram> {
        fun program(id: Long, name: String, actual: Boolean) = RecordbookProgram(id, name, listOf(
            RecordbookPeriod("2026/2027", 3, 2, actual), RecordbookPeriod("2025/2026", 2, 1, false),
        ))
        return listOf(program(1, "Старая программа", oldActual), program(2, "Новая программа", newActual))
    }

    private val RecordbookViewModel.selectedProgram: Long
        get() = uiState.value.programs!!.options.single { it.selected }.id

    @Test fun `after a transfer the programme My ITMO marks actual opens and the row offers both`() = runTest {
        repository.programs = AppResult.Success(transferred())
        val vm = loaded(); advanceUntilIdle()

        assertEquals(2L, vm.selectedProgram)
        val programs = vm.uiState.value.programs!!
        assertEquals(UiText.Dynamic("Новая программа"), programs.name)
        assertEquals(
            listOf("Старая программа", "Новая программа").map { UiText.Dynamic(it) to "2025/2026 – 2026/2027" },
            programs.options.map { it.name to it.years },
        )
        assertEquals(listOf(3, 2), vm.uiState.value.periods!!.options.map { it.semester })
    }

    @Test fun `the chosen programme opens again on a fresh screen`() = runTest {
        repository.programs = AppResult.Success(transferred(oldActual = true, newActual = true))
        val vm = loaded(); advanceUntilIdle()
        assertEquals(1L, vm.selectedProgram)

        vm.selectProgram(2); advanceUntilIdle()
        assertEquals(2L, vm.selectedProgram)
        assertEquals(2L, programStore.programId)
        assertEquals(3, vm.uiState.value.selectedSemester)

        val fresh = loaded(); advanceUntilIdle()
        assertEquals(2L, fresh.selectedProgram)
    }

    @Test fun `a finished programme opens on its last semester and stays chosen`() = runTest {
        val bachelor = RecordbookProgram(1, "Бакалавриат", listOf(
            RecordbookPeriod("2024/2025", 7, 4, false), RecordbookPeriod("2024/2025", 8, 4, false),
        ))
        val master = RecordbookProgram(2, "Магистратура", listOf(
            RecordbookPeriod("2026/2027", 1, 1, true), RecordbookPeriod("2026/2027", 2, 1, false),
        ))
        repository.programs = AppResult.Success(listOf(bachelor, master))
        val vm = loaded(); advanceUntilIdle()
        assertEquals(2L, vm.selectedProgram)
        assertEquals(listOf(2L, 1L), vm.uiState.value.programs!!.options.map { it.id })

        vm.selectProgram(1); advanceUntilIdle()
        assertEquals(8, vm.uiState.value.selectedSemester)

        val fresh = loaded(); advanceUntilIdle()
        assertEquals(1L, fresh.selectedProgram)
        assertEquals(8, fresh.uiState.value.selectedSemester)
    }

    @Test fun `another semester of the open programme is not remembered`() = runTest {
        repository.programs = AppResult.Success(transferred())
        val vm = loaded(); advanceUntilIdle()

        vm.selectPeriod(2, 2); advanceUntilIdle()

        assertEquals(2, vm.uiState.value.selectedSemester)
        assertNull(programStore.programId)
    }

    @Test fun `an empty programme still offers the other one`() = runTest {
        repository.programs = AppResult.Success(transferred())
        repository.subjects = AppResult.Success(emptyList())
        val vm = loaded(); advanceUntilIdle()
        assertEquals(RecordbookBody.Empty, vm.uiState.value.body)
        assertEquals(2, vm.uiState.value.programs!!.options.size)
    }

    @Test fun `a chosen programme that is gone falls back to the default`() = runTest {
        programStore.programId = 9
        repository.programs = AppResult.Success(transferred())
        val vm = loaded(); advanceUntilIdle()
        assertEquals(2L, vm.selectedProgram)
    }

    @Test fun `the cached list of several programmes opens on the chosen one`() = runTest {
        programStore.programId = 1
        repository.cachedPrograms = transferred()
        repository.cachedSubjects = listOf(recordbookSubject(name = "Из кэша"))
        val gate = CompletableDeferred<AppResult<List<RecordbookProgram>>>()
        repository.programLoader = { gate.await() }

        val vm = loaded(); runCurrent()

        assertEquals("Из кэша", vm.uiState.value.rows.single().name)
        assertEquals(1L, vm.selectedProgram)
        gate.complete(AppResult.Success(transferred())); advanceUntilIdle()
        assertEquals(1L, vm.selectedProgram)
    }

    @Test fun `a connected sheet's total stands in for My ITMO while the subject is in progress`() = runTest {
        val sheets = FakeSheetScoresRepository(
            sheetScore(scope = ResourceScope(1, "Тестовый предмет", "2026-1"), value = "41,5"),
            sheetScore(scope = ResourceScope(2, "Тестовый предмет 2", "2026-1"), value = null),
        )
        repository.subjects = AppResult.Success(listOf(
            recordbookSubject().copy(rate = null, score = 35.0),
            recordbookSubject(id = 43, name = "Тестовый предмет 2").copy(disciplineId = 2, rate = null, score = 20.0),
        ))
        val vm = loaded(model(sheets = sheets)); advanceUntilIdle()

        assertEquals("41,5", vm.uiState.value.row(42).points)
        assertEquals(RecordbookStrings.recordbook_source_sheet, vm.uiState.value.row(42).sourceKey)
        assertEquals("20", vm.uiState.value.row(43).points)
        assertEquals(RecordbookStrings.recordbook_source_myitmo, vm.uiState.value.row(43).sourceKey)
    }

    @Test fun `a new sheet total reaches the open list without a request or a download`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject().copy(rate = null)))
        val sheets = FakeSheetScoresRepository()
        val vm = loaded(model(sheets = sheets)); advanceUntilIdle()
        val requests = repository.subjectRequests.size

        sheets.scores.value = listOf(sheetScore(scope = ResourceScope(1, "Тестовый предмет", "2026-1"), value = "70"))
        advanceUntilIdle()

        assertEquals("70", vm.uiState.value.row(42).points)
        assertEquals(requests, repository.subjectRequests.size)
        assertTrue(sheets.refreshes.isEmpty())
        assertTrue(sheets.inspected.isEmpty())
    }

    @Test fun `academic override selects spring even when server actual is autumn`() = runTest {
        val vm = loaded(model(date = "2026-06-01")); advanceUntilIdle()
        assertEquals(2, vm.uiState.value.selectedSemester)
    }

    @Test fun `renders real empty catalog instead of not found error`() = runTest {
        repository.programs = AppResult.Success(emptyList())
        val vm = loaded(); advanceUntilIdle()
        assertEquals(RecordbookBody.Empty, vm.uiState.value.body)
    }

    @Test fun `catalog failure is retryable and a retry shows its progress`() = runTest {
        repository.programs = AppResult.Failure(AppError.Network)
        val vm = loaded(); advanceUntilIdle()
        assertEquals(RecordbookBody.Failed(AppError.Network, retrying = false), vm.uiState.value.body)

        val gate = CompletableDeferred<AppResult<List<RecordbookProgram>>>()
        repository.programLoader = { gate.await() }
        vm.refresh(RefreshMode.Force); runCurrent()
        assertEquals(RecordbookBody.Failed(AppError.Network, retrying = true), vm.uiState.value.body)
        gate.complete(AppResult.Success(listOf(recordbookProgram()))); advanceUntilIdle()
        assertEquals(listOf(42L), vm.uiState.value.rows.map { it.id })
    }

    @Test fun `a fresh screen shows the cached period before the network answers`() = runTest {
        repository.cachedPrograms = listOf(recordbookProgram())
        repository.cachedSubjects = listOf(recordbookSubject(name = "Из кэша"))
        val gate = CompletableDeferred<AppResult<List<RecordbookProgram>>>()
        repository.programLoader = { gate.await() }
        val vm = loaded(); runCurrent()
        assertFalse(vm.uiState.value.content.refreshing)
        assertEquals("Из кэша", vm.uiState.value.rows.single().name)
        gate.complete(repository.programs); advanceUntilIdle()
        assertEquals("Тестовый предмет", vm.uiState.value.rows.single().name)
    }

    @Test fun `a cached catalog without the selected period still starts loading`() = runTest {
        repository.cachedPrograms = listOf(recordbookProgram())
        val vm = loaded()
        assertEquals(RecordbookBody.Loading, vm.uiState.value.body)
    }

    @Test fun `a pull shows its indicator and ends it even when the identical result arrives`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        val before = vm.uiState.value
        vm.refresh(RefreshMode.Pull)
        assertTrue(vm.uiState.value.content.refreshing)
        advanceUntilIdle()
        assertEquals(before, vm.uiState.value)
        assertEquals(2, repository.programRequests)
    }

    @Test fun `a failed pull keeps the rows and says so`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        repository.subjects = AppResult.Failure(AppError.Network)
        vm.refresh(RefreshMode.Pull); vm.refresh(RefreshMode.Pull); advanceUntilIdle()
        val content = vm.uiState.value.content
        assertFalse(content.refreshing)
        assertEquals(AppError.Network, content.refreshError)
        assertEquals(listOf(42L), vm.uiState.value.rows.map { it.id })
    }

    @Test fun `rapid period selection cancels old result and cannot mix periods`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        val oldRequest = CompletableDeferred<AppResult<List<RecordbookSubject>>>()
        repository.subjectLoader = { semester -> if (semester == 1) oldRequest.await() else AppResult.Success(listOf(recordbookSubject(semester.toLong()))) }
        vm.selectPeriod(1, 1); runCurrent()
        vm.selectPeriod(1, 2); advanceUntilIdle()
        oldRequest.complete(AppResult.Success(listOf(recordbookSubject(99))))
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.selectedSemester)
        assertEquals(listOf(2L), vm.uiState.value.rows.map { it.id })
    }

    @Test fun `same period does not trigger another request`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        vm.selectPeriod(1, 3); advanceUntilIdle()
        assertEquals(listOf(3), repository.subjectRequests)
    }

    // --- physical education

    private val pe = recordbookSubject(id = 7, name = "Физическая культура и спорт (элективная)").copy(controlType = "Зачёт", rate = null, score = null)

    private fun sportPeriodEndingOn(date: String) {
        sport.periods = AppResult.Success(listOf(SportScorePeriod(11, "Осень 2026/2027", Instant.parse("${date}T00:00:00+03:00"), current = true)))
        sport.score = AppResult.Success(SportScoreSummary(30, 10))
    }

    @Test fun `physical education shows the sport total in a ring and leads to the sport tab`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject(), pe))
        sportPeriodEndingOn("2026-12-28")
        val vm = loaded(); advanceUntilIdle()
        val row = vm.uiState.value.row(7)
        assertEquals(RecordbookValue.Sport("40", 0.3f, 0.1f, goalReached = false), row.value)
        assertEquals(RecordbookTarget.Sport, row.target)
        assertEquals(RecordbookStrings.recordbook_source_sport, row.sourceKey)
        assertFalse(row.hasSources)
    }

    @Test fun `physical education counts as passed at 100 credited points before the semester ends`() = runTest {
        val exam = recordbookSubject()
        val pendingExam = recordbookSubject(id = 43, name = "Математика").copy(rate = null, score = 100.0)
        repository.subjects = AppResult.Success(listOf(pe, exam, pendingExam))
        sportPeriodEndingOn("2026-12-28")
        sport.score = AppResult.Success(SportScoreSummary(59, 45))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()

        assertEquals(RecordbookValue.Sport("99", 0.59f, 0.4f, goalReached = false), vm.uiState.value.row(7).value)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_passed, listOf(1)), vm.uiState.value.content.summary?.passed)
        assertEquals(listOf(7L), vm.uiState.value.attentionIds)

        sport.score = AppResult.Success(SportScoreSummary(60, 45))
        vm.refresh(RefreshMode.Pull); advanceUntilIdle()
        val row = vm.uiState.value.row(7)
        val atGoal = row.value as RecordbookValue.Sport
        assertEquals("100", atGoal.text)
        assertTrue(atGoal.goalReached)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_sport_credit_earned), row.meta)
        assertEquals(RecordbookTone.OK, row.metaTone)
        assertEquals(RecordbookTarget.Sport, row.target)
        assertTrue(vm.uiState.value.attentionIds.isEmpty())
        val summary = vm.uiState.value.content.summary!!
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_passed, listOf(2)), summary.passed)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_of, listOf(3)), summary.of)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_average, listOf("75")), summary.average)

        sport.score = AppResult.Success(SportScoreSummary(95, 10))
        vm.refresh(RefreshMode.Pull); advanceUntilIdle()
        val aboveGoal = vm.uiState.value.row(7).value as RecordbookValue.Sport
        assertEquals("105", aboveGoal.text)
        assertTrue(aboveGoal.goalReached)
        assertEquals(summary.passed, vm.uiState.value.content.summary?.passed)
    }

    @Test fun `physical education needs attendance points to earn credit from sport`() = runTest {
        repository.subjects = AppResult.Success(listOf(pe))
        sportPeriodEndingOn("2026-12-28")
        sport.score = AppResult.Success(SportScoreSummary(59, 100))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()

        assertEquals(RecordbookValue.Sport("99", 0.59f, 0.4f, goalReached = false), vm.uiState.value.row(7).value)
        assertTrue(vm.uiState.value.attentionIds.contains(7L))
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_passed, listOf(0)), vm.uiState.value.content.summary?.passed)
    }

    @Test fun `sport points do not replace a recorded physical education result`() = runTest {
        val failure = pe.copy(rate = "Незачёт")
        val absence = pe.copy(entryId = 8, absent = true)
        val credit = pe.copy(entryId = 9, rate = "Зачёт")
        repository.subjects = AppResult.Success(listOf(failure, absence, credit))
        sportPeriodEndingOn("2026-12-28")
        sport.score = AppResult.Success(SportScoreSummary(60, 40))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()

        assertEquals(RecordbookValue.Result(UiText.Dynamic("Незачёт"), RecordbookTone.BAD), vm.uiState.value.row(7).value)
        assertEquals(RecordbookValue.Result(UiText.Res(RecordbookStrings.recordbook_absent), RecordbookTone.BAD), vm.uiState.value.row(8).value)
        assertEquals(RecordbookValue.Result(UiText.Res(RecordbookStrings.recordbook_rate_credit), RecordbookTone.OK), vm.uiState.value.row(9).value)
        assertEquals(listOf(7L, 8L), vm.uiState.value.attentionIds)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_passed, listOf(1)), vm.uiState.value.content.summary?.passed)
    }

    @Test fun `sport failure does not hide official grades or mark PE passed`() = runTest {
        repository.subjects = AppResult.Success(listOf(pe))
        sport.periods = AppResult.Failure(AppError.Network)
        val vm = loaded(); advanceUntilIdle()
        assertEquals(RecordbookValue.None, vm.uiState.value.row(7).value)
    }

    @Test fun `physical education short of points early in the semester stays in the regular list`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject(), pe))
        sportPeriodEndingOn("2026-12-28")
        val vm = loaded(); advanceUntilIdle()
        assertTrue(vm.uiState.value.attentionIds.isEmpty())
    }

    @Test fun `physical education four weeks before the end needs attention with the missing points`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject().copy(rate = null), pe))
        sportPeriodEndingOn("2026-12-28")
        val vm = loaded(model(date = "2026-12-01")); advanceUntilIdle()
        assertEquals(listOf(7L), vm.uiState.value.attentionIds)
        val row = vm.uiState.value.row(7)
        assertEquals(UiText.Plural(RecordbookPlurals.recordbook_reason_sport, 60, listOf(60)), row.meta)
        assertEquals(RecordbookTone.WARN, row.metaTone)
    }

    @Test fun `a known control under its minimum names the reason and turns the bar red`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject().copy(rate = null, score = 30.0)))
        repository.cachedControls = listOf(
            RecordbookControl(1, "Лабораторная 1", 8.0, 5.0, 10.0, true, null, null),
            RecordbookControl(2, "КР 1", 3.0, 6.0, 15.0, true, null, null),
        )
        val vm = loaded(); advanceUntilIdle()
        val row = vm.uiState.value.row(42)
        assertEquals(listOf(42L), vm.uiState.value.attentionIds)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_reason_below_minimum, listOf("КР 1")), row.meta)
        assertEquals(RecordbookValue.Points("30", 0.3f, RecordbookTone.BAD), row.value)
    }

    @Test fun `failed and absent subjects need attention, passed ones show their result`() = runTest {
        repository.subjects = AppResult.Success(listOf(
            recordbookSubject(id = 1).copy(rate = "2/FX"),
            recordbookSubject(id = 2).copy(rate = null, absent = true),
            recordbookSubject(id = 3),
        ))
        val vm = loaded(); advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(listOf(1L, 2L), state.attentionIds)
        assertEquals(RecordbookValue.Result(UiText.Dynamic("2FX"), RecordbookTone.BAD), state.row(1).value)
        assertEquals(RecordbookValue.Result(UiText.Dynamic("4C"), RecordbookTone.OK), state.row(3).value)
    }

    // --- one list and the session

    @Test fun `near the end of the semester the one list adds the session with the passed count and the average`() = runTest {
        repository.subjects = AppResult.Success(listOf(
            recordbookSubject(id = 1).copy(rate = "4/C", score = 79.0),
            recordbookSubject(id = 2).copy(rate = "5/A", score = 92.0),
            recordbookSubject(id = 3).copy(rate = null, score = 55.0),
        ))
        val vm = loaded(model(date = "2026-12-07")); advanceUntilIdle()
        val content = vm.uiState.value.content
        val summary = content.summary!!
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_passed, listOf(2)), summary.passed)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_session_average, listOf("85,5")), summary.average)
        assertEquals(listOf(RecordbookStrings.recordbook_disciplines_section), content.sections.map { (it.title as UiText.Res).key })
    }

    @Test fun `mid-semester the same list has no session even with a final result`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject().copy(rate = "4/C")))
        val vm = loaded(); advanceUntilIdle()
        val content = vm.uiState.value.content
        assertNull(content.summary)
        assertEquals(listOf(RecordbookStrings.recordbook_disciplines_section), content.sections.map { (it.title as UiText.Res).key })
    }

    // --- marks

    @Test fun `unread marks of the listed half-year mark their subjects whatever the case and ё`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject(name = "Тестовый предмет по химии")))
        marks.news.value = listOf(markNews("ТЕСТОВЫЙ ПРЕДМЁТ ПО ХИМИИ"), markNews("Другой предмет", half = StudyHalf(2025, 2)))
        val vm = loaded(); advanceUntilIdle()
        assertTrue(vm.uiState.value.row(42).unread)

        vm.selectPeriod(1L, 1); advanceUntilIdle()
        assertEquals(1, vm.uiState.value.selectedSemester)
        assertFalse(vm.uiState.value.row(42).unread)
    }

    @Test fun `a new unread mark reaches the open list without a request`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        val requests = repository.programRequests to repository.subjectRequests.size
        assertFalse(vm.uiState.value.row(42).unread)

        marks.news.value = listOf(markNews("Тестовый предмет")); advanceUntilIdle()

        assertTrue(vm.uiState.value.row(42).unread)
        assertEquals(requests, repository.programRequests to repository.subjectRequests.size)
    }

    @Test fun `only a loaded list of the current half-year advances the My ITMO snapshot`() = runTest {
        val vm = loaded(); advanceUntilIdle()
        assertEquals(listOf(FakeMarkTrackingRepository.SeenMyItmo(TEST_HALF, 1L, 3, listOf(recordbookSubject()))), marks.seenMyItmo)

        vm.selectPeriod(1L, 2); advanceUntilIdle()
        assertEquals(1, marks.seenMyItmo.size)

        val failing = FakeMarkTrackingRepository()
        repository.subjects = AppResult.Failure(AppError.Network)
        val failed = RecordbookViewModel(repository, FakeBarsRepository(), FakeBarsPreference(),
            RecordbookSportResolver(sport), FixedAcademicTime(LocalDate(2026, 9, 7)), failing, FakeSheetScoresRepository(),
            SessionLessonsLoader(scheduleLessons, scheduleRefresh, FixedAcademicTime(LocalDate(2026, 9, 7))), programStore)
        failed.refresh(RefreshMode.Silent); advanceUntilIdle()
        assertTrue(failed.uiState.value.body is RecordbookBody.Failed)
        assertTrue(failing.seenMyItmo.isEmpty())
    }

    // --- sources

    @Test fun `the sources sheet shows every source with the shown one first and opens the subject`() = runTest {
        repository.subjects = AppResult.Success(listOf(recordbookSubject().copy(rate = null, score = 35.0)))
        val sheets = FakeSheetScoresRepository(sheetScore(scope = ResourceScope(1, "Тестовый предмет", "2026-1"), value = "41,5"))
        val vm = loaded(model(sheets = sheets)); advanceUntilIdle()

        vm.openSources(vm.uiState.value.row(42).key)
        val sources = vm.uiState.value.content.sources!!
        assertEquals(listOf(RecordbookSource.SHEET, RecordbookSource.BARS, RecordbookSource.MY_ITMO), sources.rows.map { it.source })
        assertEquals(listOf("41,5", null, "35"), sources.rows.map { it.value })
        assertEquals(listOf(true, false, false), sources.rows.map { it.shown })
        assertEquals(42L, sources.target.args.entryId)

        vm.closeSources()
        assertNull(vm.uiState.value.content.sources)
    }

    // --- the next exam

    private val pending = recordbookSubject().copy(rate = null, score = 61.0)

    @Test fun `in the session the hero names the next exam with its time, room and consultation`() = runTest {
        repository.subjects = AppResult.Success(listOf(pending))
        val consultation = subjectLesson(1, "2026-12-21", subjectId = 1L, typeId = 10, start = "13:30")
        val exam = subjectLesson(2, "2026-12-22", subjectId = 1L, typeId = 5, start = "10:00")
        scheduleLessons.lessons.value = listOf(exam, consultation)
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()

        val next = vm.uiState.value.content.summary?.next!!
        val today = LocalDate(2026, 12, 9)
        assertEquals(UiText.Res(RecordbookStrings.recordbook_next_exam), next.title)
        assertEquals("Тестовый предмет", next.subject)
        assertEquals(SessionExamTexts.line(exam, today), next.line)
        assertEquals(
            UiText.Res(RecordbookStrings.recordbook_next_consultation, listOf(UiText.LowercaseFirst(SessionExamTexts.line(consultation, today)))),
            next.consultation,
        )
        assertEquals(42L, next.target.args.entryId)
        assertEquals(listOf(today to LocalDate(2027, 2, 17)), scheduleRefresh.requests)
    }

    @Test fun `before the session the hero is hidden and the schedule is not asked`() = runTest {
        repository.subjects = AppResult.Success(listOf(pending))
        scheduleLessons.lessons.value = listOf(subjectLesson(2, "2026-09-22", subjectId = 1L, typeId = 5))
        val vm = loaded(); advanceUntilIdle()
        assertNull(vm.uiState.value.content.summary)
        assertTrue(scheduleRefresh.requests.isEmpty())
    }

    @Test fun `without an exam ahead the hero shows nothing more`() = runTest {
        repository.subjects = AppResult.Success(listOf(pending))
        scheduleLessons.lessons.value = listOf(subjectLesson(1, "2026-12-10", subjectId = 1L, typeId = 10))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()
        assertTrue(vm.uiState.value.content.summary != null)
        assertNull(vm.uiState.value.content.summary?.next)
    }

    @Test fun `an exam the schedule drops leaves the hero and a failed refresh keeps the cache`() = runTest {
        repository.subjects = AppResult.Success(listOf(pending))
        scheduleRefresh.result = AppResult.Failure(AppError.Network)
        scheduleLessons.lessons.value = listOf(subjectLesson(2, "2026-12-22", subjectId = 1L, typeId = 6))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()
        assertEquals(UiText.Res(RecordbookStrings.recordbook_next_credit), vm.uiState.value.content.summary?.next?.title)

        scheduleLessons.lessons.value = emptyList(); advanceUntilIdle()
        assertNull(vm.uiState.value.content.summary?.next)
    }

    @Test fun `an earlier period's hero has no next exam`() = runTest {
        repository.subjects = AppResult.Success(listOf(pending))
        scheduleLessons.lessons.value = listOf(subjectLesson(2, "2026-12-22", subjectId = 1L, typeId = 5))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()
        assertTrue(vm.uiState.value.content.summary?.next != null)

        vm.selectPeriod(1L, 2); advanceUntilIdle()
        assertTrue(vm.uiState.value.content.summary != null)
        assertNull(vm.uiState.value.content.summary?.next)
    }

    @Test fun `a pull asks the schedule again, a return to the list does not`() = runTest {
        repository.subjects = AppResult.Success(listOf(pending))
        val vm = loaded(model(date = "2026-12-09")); advanceUntilIdle()
        vm.refresh(RefreshMode.Silent); advanceUntilIdle()
        assertEquals(1, scheduleRefresh.requests.size)
        vm.refresh(RefreshMode.Pull); advanceUntilIdle()
        assertEquals(2, scheduleRefresh.requests.size)
    }
}
