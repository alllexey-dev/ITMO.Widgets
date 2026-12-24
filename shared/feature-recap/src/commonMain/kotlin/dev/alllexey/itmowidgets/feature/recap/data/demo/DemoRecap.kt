package dev.alllexey.itmowidgets.feature.recap.data.demo

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The year of a student who does not exist: every page of the recap has something to show. All names and numbers are
 * invented; the surnames say so themselves.
 */
internal object DemoRecap {

    /** The JSON of `RecapPage.data`. */
    val year: String by lazy {
        buildJsonObject {
            putJsonObject("student") { student() }
            putJsonObject("all") {
                put("students", 960)
                put("sportSignUps", 1400)
            }
        }.toString()
    }

    private fun JsonObjectBuilder.student() {
        put("start", 0)
        putJsonArray("subjects") { SUBJECTS.forEach { add(it) } }
        putJsonArray("teachers") { TEACHERS.forEach { add(it) } }
        putJsonArray("lessons") { lessons() }
        put("people", 812)
        putJsonObject("hours") {
            put("n", 1386)
            put("place", 214)
            put("nights", 41)
        }
        putJsonArray("grades") {
            POINTS.forEachIndexed { subject, points ->
                addJsonObject {
                    put("name", SUBJECTS[subject])
                    put("points", points)
                    put("sem", if (subject < SPRING_GRADES) 3 else 4)
                }
            }
        }
        putJsonObject("sport") {
            put("points", 312)
            putJsonArray("visits") {
                VISITS.forEach { (name, count) ->
                    addJsonArray {
                        add(name)
                        add(count)
                    }
                }
            }
            put("contests", 5)
        }
        putJsonArray("friends") {
            FRIENDS.forEach { (name, lessons) ->
                addJsonObject {
                    put("first", name.substringBefore(' '))
                    put("last", name.substringAfter(' '))
                    put("n", lessons)
                }
            }
        }
        putJsonObject("widgets") {
            put("rank", 57)
            put("joined", 276)
            put("faculty", 180)
            putJsonObject("auto") { AUTO_SIGNS.forEach { (name, count) -> put(name, count) } }
            putJsonObject("line") { QUEUES.forEach { (name, count) -> put(name, count) } }
        }
        put("bars", 1953.6)
    }

    /** `[day of the year, building, room, subject, teacher, kind]`: the two timetables week after week. */
    private fun JsonArrayBuilder.lessons() {
        for (day in SPRING_DAYS + AUTUMN_DAYS) {
            val timetable = if (day in AUTUMN_DAYS) AUTUMN else SPRING
            for (lesson in timetable) {
                if (lesson.weekday != day % 7 || missed(day, lesson.subject)) continue
                addJsonArray {
                    add(day)
                    add(lesson.building)
                    add(lesson.room)
                    add(lesson.subject)
                    add(lesson.teacher)
                    add(lesson.kind)
                }
            }
        }
    }

    /** One lesson in eleven falls out, so the weeks are not all alike. */
    private fun missed(day: Int, subject: Int): Boolean = (day * 31 + subject * 17) % 11 == 0

    /** [weekday] counts from January 1; [kind]: 0 a lecture, 1 a practice, 2 a lab. */
    private class Weekly(
        val weekday: Int,
        val building: Int,
        val room: String,
        val subject: Int,
        val teacher: Int,
        val kind: Int,
    )

    /** The spring exams' subjects come first in [SUBJECTS]. */
    private const val SPRING_GRADES = 11

    /** Between the winter exams and the summer; then from September. */
    private val SPRING_DAYS = 35..149
    private val AUTUMN_DAYS = 243..356

    private const val LOMONOSOVA = 273
    private const val KRONVERKSKY = 13
    private const val GRIVTSOVA = 279
    private const val BIRZHEVAYA = 275

    private val SUBJECTS = listOf(
        "Математический анализ", "Линейная алгебра", "Программирование", "Дискретная математика", "Английский язык",
        "Информатика", "История", "Физика", "Базы данных", "Теория вероятностей", "Архитектура компьютера",
        "Операционные системы", "Компьютерные сети", "Алгоритмы и структуры данных", "Веб-программирование",
        "Машинное обучение", "Философия", "Основы проектной деятельности", "Экономика",
        "Тестирование программного обеспечения", "Компьютерная графика", "Инженерное мышление",
    )

    /** BARS points by subject. */
    private val POINTS = listOf(
        98.4, 91.0, 100.0, 87.5, 94.0, 76.0, 83.0, 79.2, 92.0, 88.0, 95.5,
        81.0, 90.0, 97.0, 100.0, 86.0, 74.0, 93.0, 78.0, 89.0, 96.0, 85.0,
    )

    private val TEACHERS = listOf(
        "Вымышленная Анна Андреевна", "Придуманный Тимофей Игоревич", "Примерная Нина Павловна",
        "Образцов Марк Сергеевич", "Условная Алиса Андреевна", "Черновиков Кирилл Игоревич",
        "Листопадова Дарья Павловна", "Набросков Фёдор Сергеевич", "Макетова Ольга Андреевна",
        "Эскизов Егор Игоревич", "Пробная Юлия Павловна", "Заглушкин Лев Сергеевич", "Тестовая Ксения Андреевна",
        "Шаблонов Иван Игоревич", "Карандашева Вера Павловна", "Скобкин Роман Сергеевич", "Запятая Софья Андреевна",
        "Абзацев Матвей Игоревич", "Полева Анна Павловна", "Строков Тимофей Сергеевич", "Сноскина Нина Андреевна",
        "Кавычкин Марк Игоревич", "Рисункова Алиса Павловна", "Таблицын Кирилл Сергеевич",
    )

    private val SPRING = listOf(
        Weekly(0, KRONVERKSKY, "1425", 0, 0, 0), Weekly(0, KRONVERKSKY, "1328", 5, 10, 2),
        Weekly(1, LOMONOSOVA, "2428", 1, 2, 1), Weekly(1, LOMONOSOVA, "1124", 2, 5, 0),
        Weekly(1, LOMONOSOVA, "1124", 15, 22, 0),
        Weekly(2, LOMONOSOVA, "3204", 3, 6, 0), Weekly(2, LOMONOSOVA, "2319", 9, 18, 0),
        Weekly(2, BIRZHEVAYA, "349", 10, 20, 1), Weekly(2, KRONVERKSKY, "1328", 14, 23, 2),
        Weekly(4, GRIVTSOVA, "110", 4, 8, 1),
        Weekly(5, KRONVERKSKY, "2209/2", 2, 4, 2), Weekly(5, LOMONOSOVA, "1124", 6, 12, 0),
        Weekly(5, LOMONOSOVA, "3414", 17, 3, 2),
        Weekly(6, LOMONOSOVA, "1105", 0, 1, 1), Weekly(6, LOMONOSOVA, "1123", 11, 21, 2),
        Weekly(6, KRONVERKSKY, "1107", 19, 7, 1),
    )

    private val AUTUMN = listOf(
        Weekly(0, KRONVERKSKY, "1425", 0, 0, 0), Weekly(0, KRONVERKSKY, "1328", 5, 10, 2),
        Weekly(0, KRONVERKSKY, "1333", 7, 15, 2), Weekly(0, GRIVTSOVA, "114/2", 12, 17, 0),
        Weekly(1, LOMONOSOVA, "2428", 1, 2, 1), Weekly(1, LOMONOSOVA, "1124", 2, 5, 0),
        Weekly(1, KRONVERKSKY, "1229", 8, 16, 2), Weekly(1, LOMONOSOVA, "1119", 13, 19, 2),
        Weekly(2, LOMONOSOVA, "3204", 3, 6, 0), Weekly(2, LOMONOSOVA, "2424", 13, 19, 1),
        Weekly(4, GRIVTSOVA, "110", 4, 8, 1), Weekly(4, GRIVTSOVA, "451", 7, 14, 1),
        Weekly(4, GRIVTSOVA, "115", 20, 9, 2),
        Weekly(5, KRONVERKSKY, "2209/2", 2, 4, 2), Weekly(5, LOMONOSOVA, "1124", 6, 12, 0),
        Weekly(5, LOMONOSOVA, "1122", 16, 1, 0), Weekly(5, LOMONOSOVA, "3222", 18, 13, 0),
        Weekly(6, LOMONOSOVA, "1105", 0, 1, 1), Weekly(6, LOMONOSOVA, "1121", 21, 11, 0),
    )

    private val VISITS = listOf(
        "Волейбол" to 24, "Плавание" to 18, "Minecraft" to 13, "Скалолазание" to 9, "CS2" to 6,
        "Лыжная подготовка" to 4,
    )

    private val AUTO_SIGNS =
        listOf("Волейбол" to 9, "Настольный теннис" to 6, "Плавание" to 4, "Скалолазание" to 3, "Шахматы" to 1)
    private val QUEUES =
        listOf("Волейбол" to 5, "Плавание" to 7, "Настольный теннис" to 2, "Лыжная подготовка" to 2, "Шахматы" to 2)

    private val FRIENDS = listOf(
        "Анна Вымышленная" to 184, "Тимофей Придуманный" to 171, "Нина Примерная" to 150, "Марк Образцов" to 133,
        "Алиса Условная" to 121, "Кирилл Черновиков" to 118, "Дарья Листопадова" to 96, "Фёдор Набросков" to 90,
        "Ольга Макетова" to 84, "Егор Эскизов" to 77, "Юлия Пробная" to 71, "Лев Заглушкин" to 66,
        "Ксения Тестовая" to 58, "Иван Шаблонов" to 52, "Вера Карандашева" to 47, "Роман Скобкин" to 41,
        "Софья Запятая" to 36, "Матвей Абзацев" to 30, "Анна Полева" to 27, "Тимофей Строков" to 22,
        "Нина Сноскина" to 18, "Марк Кавычкин" to 14, "Алиса Рисункова" to 11, "Кирилл Таблицын" to 8,
        "Дарья Главина" to 5, "Фёдор Титулов" to 4,
    )
}
