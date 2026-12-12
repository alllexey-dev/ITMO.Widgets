package dev.alllexey.itmowidgets.core.text

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.YearMonth
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.alternativeParsing
import kotlinx.datetime.format.char
import kotlinx.datetime.format.optional
import kotlinx.datetime.parse
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Academic dates in the app language, with fixed formats for storage and diagnostics. */
object DateTexts {

    /** Month and weekday names as java.time (CLDR, Locale "ru") renders them. */
    object Names {
        /** `MMMM`: the format (genitive) form, "3 октября". */
        val MONTHS_GENITIVE = MonthNames(
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря",
        )

        /** `LLLL` and `TextStyle.FULL_STANDALONE`: the stand-alone (nominative) form, "октябрь 2026". */
        val MONTHS_NOMINATIVE = MonthNames(
            "январь", "февраль", "март", "апрель", "май", "июнь",
            "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь",
        )

        /** `MMM`: the abbreviated format form, with dots except May, "сент.", "мая". */
        val MONTHS_SHORT_GENITIVE = MonthNames(
            "янв.", "февр.", "мар.", "апр.", "мая", "июн.",
            "июл.", "авг.", "сент.", "окт.", "нояб.", "дек.",
        )

        /** `EEEE` and `TextStyle.FULL`, Monday first. */
        val DAYS_FULL = DayOfWeekNames(
            "понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье",
        )

        /** `E`, `EE`, `EEE` and `TextStyle.SHORT`, Monday first. */
        val DAYS_SHORT = DayOfWeekNames("пн", "вт", "ср", "чт", "пт", "сб", "вс")
    }

    /** The same names in the orthography before 1918 (ADR 0043): ъ after a final consonant, і before a vowel, ѣ. */
    private object PreReformNames {
        val MONTHS_GENITIVE = MonthNames(
            "января", "февраля", "марта", "апрѣля", "мая", "іюня",
            "іюля", "августа", "сентября", "октября", "ноября", "декабря",
        )
        val MONTHS_NOMINATIVE = MonthNames(
            "январь", "февраль", "мартъ", "апрѣль", "май", "іюнь",
            "іюль", "августъ", "сентябрь", "октябрь", "ноябрь", "декабрь",
        )
        val MONTHS_SHORT_GENITIVE = MonthNames(
            "янв.", "февр.", "мар.", "апр.", "мая", "іюн.",
            "іюл.", "авг.", "сент.", "окт.", "нояб.", "дек.",
        )
        val DAYS_FULL = DayOfWeekNames(
            "понедѣльникъ", "вторникъ", "среда", "четвергъ", "пятница", "суббота", "воскресенье",
        )
    }

    /** `HH:mm`, "09:30". */
    val TIME: DateTimeFormat<LocalTime> = LocalTime.Format { hour(); char(':'); minute() }

    /** `d`, "1". */
    val DAY: DateTimeFormat<LocalDate> = LocalDate.Format { day(Padding.NONE) }

    val MONTH_SHORT get() = calendar.monthShort
    val WEEKDAY get() = calendar.weekday
    val DAY_MONTH get() = calendar.dayMonth
    val DAY_SHORT_MONTH get() = calendar.dayShortMonth
    val DAY_MONTH_YEAR get() = calendar.dayMonthYear
    val WEEKDAY_DAY_MONTH get() = calendar.weekdayDayMonth
    val WEEKDAY_DAY_MONTH_YEAR get() = calendar.weekdayDayMonthYear
    val SHORT_WEEKDAY_DAY_MONTH get() = calendar.shortWeekdayDayMonth
    val SHORT_WEEKDAY_DAY_SHORT_MONTH get() = calendar.shortWeekdayDayShortMonth
    val SHORT_WEEKDAY_DAY_MONTH_TIME get() = calendar.shortWeekdayDayMonthTime
    val DAY_SHORT_MONTH_TIME get() = calendar.dayShortMonthTime
    val MONTH_YEAR get() = calendar.monthYear

    /** `yyyy-MM-dd HH:mm:ss`, "2026-09-01 09:30:00"; see [diagnostics]. */
    val DIAGNOSTICS: DateTimeFormat<LocalDateTime> = LocalDateTime.Format {
        year(); char('-'); monthNumber(); char('-'); day()
        char(' '); hour(); char(':'); minute(); char(':'); second()
    }

    /** `yyyyMMdd'T'HHmmss'Z'` in UTC, "20260901T063000Z"; see [icsUtc]. */
    val ICS_UTC: DateTimeFormat<DateTimeComponents> = DateTimeComponents.Format {
        year(); monthNumber(); day(); char('T'); hour(); minute(); second(); char('Z')
    }

    val LOCALIZED_FULL_DATE get() = calendar.fullDate
    val LOCALIZED_LONG_DATE get() = calendar.longDate
    val LOCALIZED_MEDIUM_DATE_TIME get() = calendar.mediumDateTime

    /**
     * An ISO offset date-time whose seconds may be missing: `OffsetDateTime.toString()` drops `:00` seconds
     * ("2026-09-01T09:30+03:00"), which `Instant.parse` rejects.
     */
    val ISO_OFFSET_LENIENT_SECONDS: DateTimeFormat<DateTimeComponents> = DateTimeComponents.Format {
        date(LocalDate.Formats.ISO)
        alternativeParsing({ char('t') }) { char('T') }
        hour(); char(':'); minute()
        optional { char(':'); second(); optional { char('.'); secondFraction(1, 9) } }
        offset(UtcOffset.Formats.ISO)
    }

    fun weekday(day: DayOfWeek): String = calendar.weekdays.names[day.ordinal]

    fun shortWeekday(day: DayOfWeek): String = calendar.shortWeekdays.names[day.ordinal]

    fun standaloneMonth(month: Month): String = calendar.standaloneMonths.names[month.ordinal]

    /** [instant] in [zone] as `ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone)` writes it. */
    fun diagnostics(instant: Instant, zone: TimeZone): String = instant.toLocalDateTime(zone).format(DIAGNOSTICS)

    /** [instant] as `ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(UTC)` writes it. */
    fun icsUtc(instant: Instant): String = instant.format(ICS_UTC, UtcOffset.ZERO)

    /** `OffsetDateTime.parse(text).toInstant()`, also for text without seconds; see [ISO_OFFSET_LENIENT_SECONDS]. */
    fun parseOffsetInstant(text: String): Instant = Instant.parse(text, ISO_OFFSET_LENIENT_SECONDS)

    private val russian = CalendarFormats(
        Names.MONTHS_GENITIVE,
        Names.MONTHS_SHORT_GENITIVE,
        Names.MONTHS_NOMINATIVE,
        Names.DAYS_FULL,
        Names.DAYS_SHORT,
        yearSuffix = " г.",
    )

    private val english = CalendarFormats(
        MonthNames.ENGLISH_FULL,
        MonthNames.ENGLISH_ABBREVIATED,
        MonthNames.ENGLISH_FULL,
        DayOfWeekNames.ENGLISH_FULL,
        DayOfWeekNames.ENGLISH_ABBREVIATED,
        yearSuffix = "",
    )

    private val preReform = CalendarFormats(
        PreReformNames.MONTHS_GENITIVE,
        PreReformNames.MONTHS_SHORT_GENITIVE,
        PreReformNames.MONTHS_NOMINATIVE,
        PreReformNames.DAYS_FULL,
        Names.DAYS_SHORT,
        yearSuffix = " г.",
    )

    private val calendar get() = when (AppLanguage.current) {
        AppLanguage.RUSSIAN -> russian
        AppLanguage.ENGLISH -> english
        AppLanguage.PRE_REFORM_RUSSIAN -> preReform
    }

    private class CalendarFormats(
        months: MonthNames,
        shortMonths: MonthNames,
        val standaloneMonths: MonthNames,
        val weekdays: DayOfWeekNames,
        val shortWeekdays: DayOfWeekNames,
        yearSuffix: String,
    ) {
        val monthShort = LocalDate.Format { monthName(shortMonths) }
        val weekday = LocalDate.Format { dayOfWeek(weekdays) }
        val dayMonth = LocalDate.Format { date(DAY); char(' '); monthName(months) }
        val dayShortMonth = LocalDate.Format { date(DAY); char(' '); date(monthShort) }
        val dayMonthYear = LocalDate.Format { date(dayMonth); char(' '); year() }
        val weekdayDayMonth = LocalDate.Format { date(weekday); chars(", "); date(dayMonth) }
        val weekdayDayMonthYear = LocalDate.Format { date(weekday); chars(", "); date(dayMonthYear) }
        val shortWeekdayDayMonth = LocalDate.Format {
            dayOfWeek(shortWeekdays); chars(", "); date(dayMonth)
        }
        val shortWeekdayDayShortMonth = LocalDate.Format {
            dayOfWeek(shortWeekdays); chars(", "); date(dayShortMonth)
        }
        val shortWeekdayDayMonthTime = LocalDateTime.Format { date(shortWeekdayDayMonth); chars(", "); time(TIME) }
        val dayShortMonthTime = LocalDateTime.Format { date(dayShortMonth); chars(", "); time(TIME) }
        val monthYear = YearMonth.Format { monthName(standaloneMonths); char(' '); year() }
        val fullDate = LocalDate.Format { date(weekdayDayMonthYear); if (yearSuffix.isNotEmpty()) chars(yearSuffix) }
        val longDate = LocalDate.Format { date(dayMonthYear); if (yearSuffix.isNotEmpty()) chars(yearSuffix) }
        val mediumDateTime = LocalDateTime.Format {
            date(dayShortMonth); char(' '); year(); chars("$yearSuffix, "); time(TIME); char(':'); second()
        }
    }
}
