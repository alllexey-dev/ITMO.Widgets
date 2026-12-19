package dev.alllexey.itmowidgets.app.widget

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.settings.ScheduleWidgetSettings
import dev.alllexey.itmowidgets.core.settings.WidgetTheme
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewMoment
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewScenario
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelector
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.DayWidgetRenderer
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.ScheduleSettingsPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = PreviewHostApplication::class, qualifiers = "ru-night", sdk = [35])
class DayWidgetLessonTypesTest {
    @Test
    fun repeatedSubjectKeepsBothLessonTypesAfterARefresh() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val labels = ScheduleSettingsPreview.labels(context)
        val snapshot = SchedulePreviewScenario(ScheduleWidgetSelector()).snapshot(
            ScheduleWidgetSettings(), SchedulePreviewMoment.MORNING, labels,
        )
        val lessons = snapshot.day.lessons.take(2).map { it.copy(subject = labels.physics) }
        fun views(firstType: Int) = DayWidgetRenderer.views(
            context,
            snapshot.copy(day = snapshot.day.copy(lessons = listOf(lessons.first().copy(typeId = firstType), lessons.last()))),
            WidgetTheme(),
            listOf(DayWidgetRenderer.DEFAULT_SIZE),
        )

        val root = views(3).apply(context, FrameLayout(context))
        views(1).reapply(context, root)
        val rows = root.findViewById<ViewGroup>(R.id.day_canvas).children.filter { it.id == R.id.lesson_root }.toList()
        val filters = rows.map { it.findViewById<ImageView>(R.id.lesson_bar).colorFilter }
        val colors = listOf(R.color.lesson_type_lecture, R.color.lesson_type_practice)
        assertEquals(colors.map { PorterDuffColorFilter(context.getColor(it), PorterDuff.Mode.SRC_ATOP) }, filters)
        val titles = rows.map { it.findViewById<TextView>(R.id.lesson_subject).text.toString() }
        assertTrue(titles[0].contains(context.getString(R.string.schedule_lesson_type_lecture)))
        assertTrue(titles[1].contains(context.getString(R.string.schedule_lesson_type_practice)))
    }
}
