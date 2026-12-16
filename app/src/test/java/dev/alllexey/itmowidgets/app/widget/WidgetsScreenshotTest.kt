package dev.alllexey.itmowidgets.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.settings.AccentColor
import dev.alllexey.itmowidgets.core.settings.QrAnimationType
import dev.alllexey.itmowidgets.core.settings.ScheduleWidgetFormat
import dev.alllexey.itmowidgets.core.settings.ScheduleWidgetSettings
import dev.alllexey.itmowidgets.core.settings.ThemeSpec
import dev.alllexey.itmowidgets.core.settings.WidgetPalette
import dev.alllexey.itmowidgets.core.settings.WidgetPreviewSettings
import dev.alllexey.itmowidgets.core.settings.WidgetTheme
import dev.alllexey.itmowidgets.designsystem.AppScreenshotRule
import dev.alllexey.itmowidgets.designsystem.preview.PreviewAppearance
import dev.alllexey.itmowidgets.designsystem.theme.widgetPalette
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import dev.alllexey.itmowidgets.feature.qr.domain.QrAppearancePreferences
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.QrBitmapRenderer
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.QrCodeGenerator
import dev.alllexey.itmowidgets.feature.qr.ui.rendering.QrColorResolver
import dev.alllexey.itmowidgets.feature.schedule.domain.toScheduleRow
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewMoment
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewScenario
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetPreferences
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelector
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSnapshot
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.CardsWidgetRenderer
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.DayWidgetRenderer
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.NextLessonWidgetRenderer
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.ScheduleSettingsPreview
import dev.alllexey.itmowidgets.feature.sport.domain.widget.SportWidgetSampleState
import dev.alllexey.itmowidgets.feature.sport.ui.widget.SportSettingsPreview
import dev.alllexey.itmowidgets.testkit.screenshot.CaptureSize
import dev.alllexey.itmowidgets.testkit.screenshot.ShotsCompare
import dev.alllexey.itmowidgets.testkit.screenshot.ShotsRun
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every widget in `app/screenshots/Widget_*` through its real RemoteViews renderer on the sample day
 * (`SchedulePreviewScenario`, `SportWidgetSamples`), with the widgets' own colours (`off`) and in the teal preset's
 * palette (`teal`, «Виджеты в цвет темы»), light and dark. The launcher previews (`WidgetPreviewImages`) are drawn the
 * same way. No preview renders these, so `references.txt` lists them.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(application = PreviewHostApplication::class)
class WidgetsScreenshotTest(
    private val case: Case,
    private val theme: ThemeSpec?,
    private val appearance: PreviewAppearance,
) {

    enum class Case(val state: String, val widthDp: Int, val heightDp: Int) {
        NextSmall("next-small", 170, 170),
        NextMedium("next-medium", 340, 180),
        NextMorning("next-morning", 340, 180),
        NextGap("next-gap", 340, 180),
        NextEvening("next-evening", 340, 180),
        NextSignedOut("next-signed-out", 170, 170),
        Day("day", 320, 330),
        DayMorning("day-morning", 320, 330),
        DayEvening("day-evening", 320, 330),
        DayShort("day-short", 320, 330),
        DayBookings("day-bookings", 320, 330),
        List("list", 320, 250),
        Cards("cards", 320, 330),
        CardsTomorrow("cards-tomorrow", 320, 330),
        CardsMorning("cards-morning", 320, 330),
        CardsEvening("cards-evening", 320, 330),
        CardsMedium("cards-medium", 320, 250),
        CardsSmall("cards-small", 320, 170),
        CardsBookings("cards-bookings", 320, 330),
        ListEvening("list-evening", 320, 250),
        SportSmall("sport-small", 170, 170),
        SportQueue("sport-queue", 340, 170),
        SportBooked("sport-booked", 340, 170),
        SportDone("sport-done", 340, 170),
        Qr("qr", 140, 140),
    }

    @Test
    fun capture() {
        CaptureSize().configure(appearance)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = if (case == Case.Qr) {
            qrCode(context, theme?.widgetPalette(context))
        } else {
            render(context, view(context, case, theme), case.widthDp, case.heightDp)
        }
        bitmap.captureRoboImage(AppScreenshotRule.appBaselines.file(base(case, theme), appearance), ShotsCompare.options)
    }

    /** The code in the colours the widget takes with `Динамические цвета` on. */
    private fun qrCode(context: Context, palette: WidgetPalette?): Bitmap {
        val resolver = QrColorResolver(context, DynamicColorsOn) { WidgetTheme() }
        val (background, foreground) = resolver.getQrColors(context, dynamic = true, theme = WidgetTheme(palette))
        val generator = QrCodeGenerator()
        return QrBitmapRenderer(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)).render(
            qrCode = generator.toBooleans(generator.generate(QR_SAMPLE)),
            size = px(context, case.widthDp),
            backgroundColor = background,
            foregroundColor = foreground,
            relativePadding = 0.05f,
            relativeRounding = 0.06f
        )
    }

    private object DynamicColorsOn : QrAppearancePreferences {
        override suspend fun useDynamicColors() = true
        override suspend fun isSpoilerEnabled() = true
        override suspend fun spoilerAnimationType() = QrAnimationType.CIRCLE
    }

    companion object {
        private const val QR_SAMPLE = "ITMO-TEST"
        private val scenario = SchedulePreviewScenario(ScheduleWidgetSelector())

        /** [case] as the launcher would draw it; the launcher previews use it too. */
        fun view(context: Context, case: Case, theme: ThemeSpec?): View {
            val list = { moment: SchedulePreviewMoment ->
                ScheduleSettingsPreview.view(context, scenario, WidgetPreviewSettings.Schedule(ScheduleWidgetSettings(), ScheduleWidgetFormat.LIST, theme), moment)
            }
            return when (case) {
                Case.List -> list(SchedulePreviewMoment.LESSON)
                Case.ListEvening -> list(SchedulePreviewMoment.EVENING)
                else -> views(context, case, theme).apply(context, FrameLayout(context))
            }
        }

        /** The RemoteViews of [case]; the classic list is a collection, drawn by [view]. */
        private fun views(context: Context, case: Case, theme: ThemeSpec?): RemoteViews {
            val schedule = { format: ScheduleWidgetFormat, moment: SchedulePreviewMoment ->
                ScheduleSettingsPreview.views(context, scenario, WidgetPreviewSettings.Schedule(ScheduleWidgetSettings(), format, theme), moment)
            }
            val cards = { moment: SchedulePreviewMoment, page: Int ->
                CardsWidgetRenderer.layout(
                    context, scenario.snapshot(ScheduleWidgetSettings(), moment, ScheduleSettingsPreview.labels(context)),
                    WidgetTheme(theme?.widgetPalette(context)), SizeF(case.widthDp.toFloat(), case.heightDp.toFloat()), page, widgetId = null,
                )
            }
            val sport = { medium: Boolean, state: SportWidgetSampleState ->
                SportSettingsPreview.views(context, WidgetPreviewSettings.Sport(theme), medium, state)
            }
            return when (case) {
                Case.NextSmall -> NextLessonWidgetRenderer.layout(
                    context, scenario.snapshot(ScheduleWidgetSettings(), SchedulePreviewMoment.LESSON, ScheduleSettingsPreview.labels(context)),
                    WidgetTheme(theme?.widgetPalette(context)),
                    scenario.instant(SchedulePreviewMoment.LESSON),
                    widgetId = null, medium = false,
                )
                Case.NextMedium -> schedule(ScheduleWidgetFormat.COMPACT, SchedulePreviewMoment.LESSON)
                Case.NextMorning -> schedule(ScheduleWidgetFormat.COMPACT, SchedulePreviewMoment.MORNING)
                Case.NextGap -> schedule(ScheduleWidgetFormat.COMPACT, SchedulePreviewMoment.GAP)
                Case.NextEvening -> schedule(ScheduleWidgetFormat.COMPACT, SchedulePreviewMoment.EVENING)
                Case.NextSignedOut -> NextLessonWidgetRenderer.layout(
                    context, ScheduleWidgetSnapshot.signedOut(), WidgetTheme(theme?.widgetPalette(context)),
                    scenario.instant(SchedulePreviewMoment.LESSON), widgetId = null, medium = false,
                )
                Case.Day -> schedule(ScheduleWidgetFormat.FULL, SchedulePreviewMoment.LESSON)
                Case.DayMorning -> schedule(ScheduleWidgetFormat.FULL, SchedulePreviewMoment.MORNING)
                Case.DayEvening -> schedule(ScheduleWidgetFormat.FULL, SchedulePreviewMoment.EVENING)
                Case.DayShort -> DayWidgetRenderer.layout(context, shortDay(context), WidgetTheme(theme?.widgetPalette(context)), SizeF(320f, 330f), widgetId = null)
                Case.DayBookings -> DayWidgetRenderer.layout(context, bookingsDay(context), WidgetTheme(theme?.widgetPalette(context)), SizeF(320f, 330f), widgetId = null)
                Case.CardsBookings -> CardsWidgetRenderer.layout(
                    context, bookingsDay(context), WidgetTheme(theme?.widgetPalette(context)),
                    SizeF(case.widthDp.toFloat(), case.heightDp.toFloat()), 0, widgetId = null,
                )
                Case.Cards, Case.CardsMedium, Case.CardsSmall -> cards(SchedulePreviewMoment.LESSON, 0)
                Case.CardsTomorrow -> cards(SchedulePreviewMoment.LESSON, 1)
                Case.CardsMorning -> cards(SchedulePreviewMoment.MORNING, 0)
                Case.CardsEvening -> cards(SchedulePreviewMoment.EVENING, 0)
                Case.SportSmall -> sport(false, SportWidgetSampleState.QUEUE)
                Case.SportQueue -> sport(true, SportWidgetSampleState.QUEUE)
                Case.SportBooked -> sport(true, SportWidgetSampleState.BOOKED)
                Case.SportDone -> sport(true, SportWidgetSampleState.DONE)
                Case.List, Case.ListEvening -> error("The classic list is a collection")
                Case.Qr -> error("The QR widget is a bitmap")
            }
        }

        /** The sample Monday (UTC+3) with only its second and third lessons, at 12:22 inside the third: too short to fill the widget. */
        private fun shortDay(context: Context): ScheduleWidgetSnapshot {
            val (today, tomorrow) = scenario.days(ScheduleSettingsPreview.labels(context))
            val days = listOf(today.copy(lessons = today.lessons.subList(1, 3)), tomorrow)
            val instant = scenario.instant(SchedulePreviewMoment.LESSON)
            return ScheduleWidgetSelector().select(days, instant, UtcOffset(hours = 3).asTimeZone(), ScheduleWidgetPreferences(ScheduleWidgetSettings())).snapshot
        }

        /**
         * The sample Monday (UTC+3) from its second lesson on with two own room bookings at 12:22: an agreed meeting room
         * after the lab and a coworking seat that waits for approval in the evening, through the schedule's own mapping.
         */
        private fun bookingsDay(context: Context): ScheduleWidgetSnapshot {
            val (today, tomorrow) = scenario.days(ScheduleSettingsPreview.labels(context))
            val zone = UtcOffset(hours = 3).asTimeZone()
            fun booking(id: Long, start: String, end: String, status: Int, title: String, name: String, number: String) =
                OwnRoomBooking(
                    id = id,
                    roomId = id,
                    start = LocalDateTime(today.date, LocalTime.parse(start)).toInstant(zone),
                    end = LocalDateTime(today.date, LocalTime.parse(end)).toInstant(zone),
                    statusId = status,
                    title = title,
                    roomName = name,
                    roomNumber = number,
                    address = "Кронверкский пр., 49",
                ).toScheduleRow(zone)
            val rows = today.lessons.subList(1, 4) +
                booking(900001, "13:30", "15:00", OwnRoomBooking.AGREED, "Подготовка к хакатону", "Переговорная", "1410") +
                booking(900002, "17:30", "20:30", OwnRoomBooking.SENT, "Курсовая работа", "Рабочее место 05", "1302")
            val days = listOf(today.copy(lessons = rows.sortedBy { it.start }), tomorrow)
            val instant = scenario.instant(SchedulePreviewMoment.LESSON)
            return ScheduleWidgetSelector().select(days, instant, zone, ScheduleWidgetPreferences(ScheduleWidgetSettings())).snapshot
        }

        /** [view] laid out at [widthDp] x [heightDp] and drawn. */
        fun render(context: Context, view: View, widthDp: Int, heightDp: Int): Bitmap {
            val width = px(context, widthDp)
            val height = px(context, heightDp)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, width, height)
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }

        private fun px(context: Context, dp: Int): Int = (dp * context.resources.displayMetrics.density).toInt()

        private fun base(case: Case, theme: ThemeSpec?) =
            "Widget_${case.state}-${theme?.accent?.name?.lowercase() ?: "off"}"

        /** The teal palette is checked on the widgets that draw the most roles. */
        private val THEMED = setOf(Case.NextMedium, Case.Day, Case.List, Case.Cards, Case.SportQueue, Case.Qr)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}_{2}")
        fun cases(): List<Array<Any?>> = Case.entries.flatMap { case ->
            (listOf<ThemeSpec?>(null) + listOfNotNull(ThemeSpec(accent = AccentColor.TEAL).takeIf { case in THEMED })).flatMap { theme ->
                AppScreenshotRule.appBaselines.appearances(base(case, theme), ShotsRun.fullMatrix)
                    .map { arrayOf(case, theme, it) }
            }
        }
    }
}
