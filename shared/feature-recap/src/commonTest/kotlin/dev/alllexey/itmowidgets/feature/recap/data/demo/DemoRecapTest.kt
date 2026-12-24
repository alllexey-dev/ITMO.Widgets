package dev.alllexey.itmowidgets.feature.recap.data.demo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class DemoRecapTest {

    @Test
    fun theInventedYearIsWhole() {
        val year = Json.parseToJsonElement(DemoRecap.year).jsonObject
        val student = year.getValue("student").jsonObject

        assertEquals(
            setOf("start", "subjects", "teachers", "lessons", "people", "hours", "grades", "sport", "friends", "widgets", "bars"),
            student.keys,
        )
        val subjects = student.size("subjects")
        val teachers = student.size("teachers")
        for (lesson in student.getValue("lessons").jsonArray.map { it.jsonArray }) {
            assertEquals(6, lesson.size)
            assertTrue(lesson[0].jsonPrimitive.int in 0..356)
            assertTrue(lesson[3].jsonPrimitive.int in 0 until subjects)
            assertTrue(lesson[4].jsonPrimitive.int in 0 until teachers)
        }
        assertEquals(subjects, student.size("grades"))
        assertEquals(setOf("students", "sportSignUps"), year.getValue("all").jsonObject.keys)
    }

    private fun JsonObject.size(key: String): Int = getValue(key).jsonArray.size
}
