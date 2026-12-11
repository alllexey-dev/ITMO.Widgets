package dev.alllexey.itmowidgets.feature.social.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PersonServiceTest {

    @Test
    fun eachServiceAddressesThePersonByTheIsu() {
        assertEquals("https://my.itmo.ru/persons/100001", PersonService.MY_ITMO.url(100_001))
        assertEquals("https://isu.ifmo.ru/person/100001", PersonService.ISU.url(100_001))
        assertEquals("https://my.itmo.ru/persons/${Int.MAX_VALUE}", PersonService.MY_ITMO.url(Int.MAX_VALUE))
    }

    @Test
    fun anIsuThatIsNotPositiveHasNoPage() {
        for (service in PersonService.entries) {
            assertNull(service.url(0), service.name)
            assertNull(service.url(-1), service.name)
        }
    }

    @Test
    fun theIdsNameTheButtons() {
        assertEquals(listOf("my_itmo", "isu"), PersonService.entries.map { it.id })
    }
}
