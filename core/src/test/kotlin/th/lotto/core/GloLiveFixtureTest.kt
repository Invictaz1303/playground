package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Responses captured from the real GLO endpoints, to pin the parser to the live shape. */
class GloLiveFixtureTest {
    private fun load(name: String): String =
        checkNotNull(javaClass.classLoader.getResource(name)) { name }.readText()

    @Test
    fun latestEndpoint() {
        val draw = GloParser.parse(load("glo_live_latest_20261217.json"))
        assertEquals(DrawDate(2026, 12, 17), draw.date)
        assertEquals("605203", draw.first)
        assertEquals(setOf("605202", "605204"), draw.nearFirst.toSet())
        assertEquals(5, draw.second.size)
        assertEquals(10, draw.third.size)
        assertEquals(50, draw.fourth.size)
        assertEquals(100, draw.fifth.size)
        assertEquals("062", draw.front3.first())
        assertEquals(2, draw.front3.size)
        assertEquals("703", draw.back3.first())
        assertEquals(2, draw.back3.size)
        assertEquals("01", draw.last2)
        assertTrue(draw.isComplete)
    }

    /** The per-date endpoint nests under response.result and carries an unrelated "n3" game block. */
    @Test
    fun resultEndpointIgnoresN3Block() {
        val draw = GloParser.parse(load("glo_live_result_20261201.json"), DrawDate(2026, 12, 1))
        assertEquals(DrawDate(2026, 12, 1), draw.date)
        assertEquals("272375", draw.first)
        assertEquals(setOf("272374", "272376"), draw.nearFirst.toSet())
        assertEquals(5, draw.second.size)
        assertEquals(10, draw.third.size)
        assertEquals(50, draw.fourth.size)
        assertEquals(100, draw.fifth.size)
        assertEquals("276", draw.front3.first())
        assertEquals("417", draw.back3.first())
        assertEquals("83", draw.last2)
        assertTrue(draw.isComplete)
    }

    /** What the per-date endpoint really returns for a date with no draw. */
    @Test
    fun noDrawOnThatDate() {
        val body = """{"statusMessage":"getLotteryResult - Success","statusCode":200,"message":null,"status":true,"response":null}"""
        assertNull(GloParser.parseOrNull(body, DrawDate(2026, 12, 5)))
    }
}
