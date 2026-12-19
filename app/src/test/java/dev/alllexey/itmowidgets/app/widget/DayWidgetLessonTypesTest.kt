package dev.alllexey.itmowidgets.app.widget

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Parcel
import android.util.SizeF
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.app.shell.entries.ScheduleSamples
import dev.alllexey.itmowidgets.app.shell.entries.scheduleTestModule
import dev.alllexey.itmowidgets.core.settings.AccentColor
import dev.alllexey.itmowidgets.core.settings.ScheduleWidgetSettings
import dev.alllexey.itmowidgets.core.settings.ThemeSpec
import dev.alllexey.itmowidgets.core.settings.WidgetTheme
import dev.alllexey.itmowidgets.core.testing.MainDispatcherRule
import dev.alllexey.itmowidgets.designsystem.theme.widgetPalette
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import dev.alllexey.itmowidgets.feature.schedule.data.widget.ScheduleWidgetSnapshotJson
import dev.alllexey.itmowidgets.feature.schedule.domain.ScheduleDays
import dev.alllexey.itmowidgets.feature.schedule.domain.model.Lesson
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetPreferences
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelector
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.DayWidgetRenderer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.koinApplication
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = PreviewHostApplication::class, qualifiers = "ru-night", sdk = [29, 35])
class DayWidgetLessonTypesTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun twoPhysicsClassesKeepDistinctBarPixelsAfterParcelAndReapply() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ScheduleSamples.repository()
        val graph = koinApplication { modules(scheduleTestModule(repository)) }
        val schedule = graph.koin.get<ScheduleDays>()
        val day = repository.days.value.single()
        val lecture = ScheduleSamples.LESSON.copy(start = LocalTime(15, 30), end = LocalTime(17, 0))
        val practice = lecture.copy(
            pairId = lecture.pairId + 1,
            start = LocalTime(17, 10), end = LocalTime(18, 40),
            typeId = Lesson.TypeId(3), type = "Практика",
            teacherIsu = 300004, teacherFio = "Другой преподаватель",
        )
        val size = DayWidgetRenderer.DEFAULT_SIZE
        val time = ScheduleSamples.time
        suspend fun views(first: Lesson, theme: WidgetTheme, sizes: List<SizeF>): RemoteViews {
            repository.days.value = listOf(day.copy(lessons = listOf(first, practice)))
            val days = schedule.observe(null, day.date, day.date).first()
            val selected = ScheduleWidgetSelector().select(
                days, time.now(), time.timeZone, ScheduleWidgetPreferences(ScheduleWidgetSettings()),
            ).snapshot
            val stored = ScheduleWidgetSnapshotJson.decode(ScheduleWidgetSnapshotJson.encode(selected))
            assertEquals(listOf(first.typeId.raw, 3), stored.day.lessons.map { it.typeId })
            assertEquals(listOf(first.teacherIsu, practice.teacherIsu), stored.day.lessons.map { it.lesson?.teacherIsu })
            return DayWidgetRenderer.views(context, stored, theme, sizes, widgetId = 42).parcelled()
        }

        try {
            val blue = context.getColor(R.color.lesson_type_lecture)
            val yellow = context.getColor(R.color.lesson_type_practice)
            assertNotEquals(blue, yellow)
            val themed = WidgetTheme(ThemeSpec(accent = AccentColor.TEAL).widgetPalette(context))
            // Start with two yellow bars so a stale first row would reproduce the reported symptom.
            for (sizes in listOf(listOf(size), listOf(size, SizeF(440f, 340f)))) {
                val root = views(lecture.copy(typeId = practice.typeId, type = practice.type), WidgetTheme(), sizes)
                    .apply(context, FrameLayout(context)) as ViewGroup
                assertEquals(listOf(yellow, yellow), bars(context, root, size, lecture.subjectName))
                for (theme in listOf(WidgetTheme(), themed)) {
                    views(lecture, theme, sizes).reapply(context, root)
                    assertEquals(listOf(blue, yellow), bars(context, root, size, lecture.subjectName))
                }
            }
        } finally {
            graph.close()
        }
    }

    private fun RemoteViews.parcelled(): RemoteViews {
        val parcel = Parcel.obtain()
        try {
            writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            return RemoteViews.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    private fun bars(context: Context, root: ViewGroup, size: SizeF, subject: String): List<Int> {
        val bitmap = WidgetsScreenshotTest.render(context, root, size.width.toInt(), size.height.toInt())
        val host = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) R.id.day_canvas else R.id.day_list
        val rows = root.findViewById<ViewGroup>(host).children.filter { it.id == R.id.lesson_root }
        return rows.map { row ->
            assertEquals(subject, row.findViewById<TextView>(R.id.lesson_subject).text.toString())
            val bar = row.findViewById<ImageView>(R.id.lesson_bar)
            val bounds = Rect(0, 0, bar.width, bar.height)
            root.offsetDescendantRectToMyCoords(bar, bounds)
            bitmap.getPixel(bounds.centerX(), bounds.centerY())
        }.toList()
    }
}
