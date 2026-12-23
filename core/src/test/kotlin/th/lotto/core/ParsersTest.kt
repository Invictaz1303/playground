package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {
    private val date = DrawDate(2025, 12, 16)
    private val other = DrawDate(2024, 6, 1)

    private fun assertFixtureDraw(draw: DrawResult) {
        assertEquals(date, draw.date)
        assertEquals("012345", draw.first)
        assertEquals(listOf("012344", "012346"), draw.nearFirst)
        assertEquals(TestData.six(200000, 5), draw.second)
        assertEquals(TestData.six(300000, 10), draw.third)
        assertEquals(TestData.six(400000, 50), draw.fourth)
        assertEquals(TestData.six(500000, 100), draw.fifth)
        assertEquals(listOf("068", "837"), draw.front3)
        assertEquals(listOf("009", "345"), draw.back3)
        assertEquals("07", draw.last2)
        assertTrue(draw.isComplete)
    }

    // ---- endpoints ------------------------------------------------------------------------------

    @Test
    fun endpoints() {
        assertEquals("""{"date":"16","month":"12","year":"2025"}""", LotteryEndpoints.gloResultBody(date))
        assertEquals("""{"date":"01","month":"03","year":"2026"}""", LotteryEndpoints.gloResultBody(DrawDate(2026, 3, 1)))
        assertEquals("https://lotto.api.rayriffy.com/lotto/16122568", LotteryEndpoints.rayriffyDrawUrl(date))
        assertEquals("https://lotto.api.rayriffy.com/lotto/01032569", LotteryEndpoints.rayriffyDrawUrl(DrawDate(2026, 3, 1)))
        assertEquals("{}", LotteryEndpoints.GLO_LATEST_BODY)
    }

    // ---- GLO ------------------------------------------------------------------------------------

    @Test
    fun gloLatestFixture() {
        val draw = GloParser.parse(TestData.resource("glo_latest.json"))
        assertFixtureDraw(draw)
        assertEquals("glo", draw.source)
        // the payload date wins over the fallback
        assertEquals(date, GloParser.parse(TestData.resource("glo_latest.json"), other).date)
    }

    @Test
    fun gloNestedResultFixtureWithMixedValueShapes() {
        val draw = GloParser.parse(TestData.resource("glo_result_nested.json"))
        assertFixtureDraw(draw)
        assertEquals("glo", draw.source)
    }

    @Test
    fun gloSurvivesCacheRoundTrip() {
        val draw = GloParser.parse(TestData.resource("glo_latest.json"))
        assertEquals(draw, DrawCodec.decode(DrawCodec.encode(draw)))
    }

    @Test
    fun gloPrizeObjectLocations() {
        val prizes = """{"first":{"number":[{"value":"123456"}]},"last2":{"number":[{"value":"56"}]}}"""
        val shapes = listOf(
            """{"response":{"date":"2025-12-16","data":$prizes}}""",
            """{"response":{"result":{"date":"2025-12-16","data":$prizes}}}""",
            """{"response":{"date":"2025-12-16","result":$prizes}}""",
            """{"result":{"data":$prizes},"date":"2025-12-16"}""",
            """{"data":$prizes,"date":"2025-12-16T00:00:00.000Z"}""",
            """{"date":"2025-12-16","first":{"number":[{"value":"123456"}]},"last2":{"number":[{"value":"56"}]}}""",
            """{"response":{"result":[{"date":"2025-12-16","data":$prizes}]}}""",
            """{"status":true,"response":{"x":{"y":{"z":{"date":"2025-12-16","lottery":$prizes}}}}}""",
        )
        for (json in shapes) {
            val draw = GloParser.parse(json)
            assertEquals(json, date, draw.date)
            assertEquals(json, "123456", draw.first)
            assertEquals(json, "56", draw.last2)
            assertEquals(json, listOf("123455", "123457"), draw.nearFirst)
            assertTrue(draw.second.isEmpty() && draw.front3.isEmpty())
            assertTrue(!draw.isComplete)
        }
    }

    @Test
    fun gloDateFormats() {
        fun parse(dateJson: String): DrawDate =
            GloParser.parse("""{"response":{$dateJson,"data":{"first":"123456","last2":"56"}}}""").date
        assertEquals(date, parse(""""date":"2025-12-16""""))
        assertEquals(date, parse(""""date":"2568-12-16""""))
        assertEquals(date, parse(""""date":"16/12/2025""""))
        assertEquals(date, parse(""""date":"16/12/2568""""))
        assertEquals(date, parse(""""displayDate":"16 ธันวาคม 2568""""))
        assertEquals(date, parse(""""drawDate":"งวดวันที่ ๑๖ ธันวาคม ๒๕๖๘""""))
        assertEquals(date, parse(""""period":"2025-12-16 00:00:00""""))
        assertEquals(date, parse(""""displayDate":{"date":"16","month":"12","year":"2568"}"""))
        assertEquals(date, parse(""""date":{"date":16,"month":12,"year":2025}"""))
        assertEquals(date, parse(""""date":"16","month":"12","year":"2025""""))
        assertEquals(date, parse(""""date":null,"displayDate":"","drawDate":"16.12.2568""""))
        assertEquals(DrawDate(2026, 1, 2), parse(""""date":"2026-01-02""""))
    }

    @Test
    fun gloFallbackDate() {
        val json = """{"response":{"data":{"first":"123456","last2":"56"}}}"""
        assertEquals(other, GloParser.parse(json, other).date)
        assertEquals(other, GloParser.parse("""{"response":{"date":"soon","data":{"first":"123456","last2":"56"}}}""", other).date)
        assertEquals(other, GloParser.parse("""{"response":{"date":"2025-13-45","data":{"first":"123456","last2":"56"}}}""", other).date)
        assertThrows(LotteryParseException::class.java) { GloParser.parse(json) }
        assertNull(GloParser.parseOrNull(json))
        assertNotNull(GloParser.parseOrNull(json, other))
    }

    @Test
    fun gloNumbersAreRepadded() {
        val json = """{"date":"2025-12-16","data":{"first":7,"near1":[6,8],"second":[12,"000345"],
            "last3f":[5,"68"],"last3b":["009",45.0],"last2":"๗"}}"""
        val draw = GloParser.parse(json)
        assertEquals("000007", draw.first)
        assertEquals(listOf("000006", "000008"), draw.nearFirst)
        assertEquals(listOf("000012", "000345"), draw.second)
        assertEquals(listOf("005", "068"), draw.front3)
        assertEquals(listOf("009", "045"), draw.back3)
        assertEquals("07", draw.last2)
    }

    @Test
    fun gloDerivesNeighboursWithWrapAroundWhenMissing() {
        fun near(first: String) =
            GloParser.parse("""{"date":"2025-12-16","data":{"first":"$first","last2":"00","near1":{"number":[]}}}""").nearFirst
        assertEquals(listOf("999999", "000001"), near("000000"))
        assertEquals(listOf("999998", "000000"), near("999999"))
        assertEquals(listOf("499999", "500001"), near("500000"))
        // published neighbours are kept verbatim, whatever they are
        val published = GloParser.parse(
            """{"date":"2025-12-16","data":{"first":"000000","last2":"00","near1":["000001","999999"]}}""",
        )
        assertEquals(listOf("000001", "999999"), published.nearFirst)
    }

    @Test
    fun gloIgnoresNullAndBlankEntries() {
        val json = """{"date":"2025-12-16","data":{"first":{"number":[{"value":"123456"}]},
            "second":{"number":[{"value":""},{"value":null},{"value":"222222"},null]},"third":null,
            "fourth":{"price":"40000.00"},"last2":{"number":[{"round":1,"value":" 56 "}]}}}"""
        val draw = GloParser.parse(json)
        assertEquals(listOf("222222"), draw.second)
        assertTrue(draw.third.isEmpty() && draw.fourth.isEmpty())
        assertEquals("56", draw.last2)
    }

    @Test
    fun gloMalformedInput() {
        val bad = listOf(
            "",
            "   ",
            "not json",
            "<html><body>503 Service Unavailable</body></html>",
            "[]",
            "{}",
            "null",
            "123",
            "\"text\"",
            """{"response":null}""",
            """{"status":false,"statusMessage":"no data","response":{"result":null}}""",
            """{"response":{"date":"2025-12-16","data":{}}}""",
            """{"response":{"date":"2025-12-16","data":[]}}""",
            """{"response":{"date":"2025-12-16","data":{"first":null,"last2":"56"}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":{"number":[]},"last2":"56"}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"123456"}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"xxxxxx","last2":"56"}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"1234567","last2":"56"}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"123456","last2":"567"}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"123456","last2":"56","third":["12345x"]}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"123456","last2":"56","last3f":[12.5]}}}""",
            """{"response":{"date":"2025-12-16","data":{"first":"123456","last2":"56"}""",
        )
        for (json in bad) {
            assertThrows(json, LotteryParseException::class.java) { GloParser.parse(json, date) }
            assertNull(json, GloParser.parseOrNull(json, date))
        }
    }

    // ---- rayriffy -------------------------------------------------------------------------------

    @Test
    fun rayriffyFixture() {
        val draw = RayriffyParser.parse(TestData.resource("rayriffy_latest.json"))
        assertFixtureDraw(draw)
        assertEquals("rayriffy", draw.source)
        assertEquals(date, RayriffyParser.parse(TestData.resource("rayriffy_latest.json"), other).date)
    }

    @Test
    fun bothSourcesAgreeOnTheSameDraw() {
        val glo = GloParser.parse(TestData.resource("glo_latest.json"))
        val ray = RayriffyParser.parse(TestData.resource("rayriffy_latest.json"))
        assertEquals(glo.copy(source = ""), ray.copy(source = ""))
        assertEquals(
            PrizeChecker.check("012345", glo).totalBaht,
            PrizeChecker.check("012345", ray).totalBaht,
        )
    }

    @Test
    fun rayriffyDrawInProgressIsRejected() {
        val json = TestData.resource("rayriffy_in_progress.json")
        assertThrows(LotteryParseException::class.java) { RayriffyParser.parse(json) }
        assertNull(RayriffyParser.parseOrNull(json))
    }

    private fun ray(
        status: String = "\"success\"",
        dateJson: String = "\"date\":\"16 ธันวาคม 2568\",",
        prizes: String = """{"id":"prizeFirst","number":["123456"]}""",
        running: String = """{"id":"runningNumberBackTwo","number":["56"]}""",
    ) = """{"status":$status,"response":{$dateJson"prizes":[$prizes],"runningNumbers":[$running]}}"""

    @Test
    fun rayriffyMinimalAndDerivedNeighbours() {
        val draw = RayriffyParser.parse(ray())
        assertEquals(date, draw.date)
        assertEquals("123456", draw.first)
        assertEquals("56", draw.last2)
        assertEquals(listOf("123455", "123457"), draw.nearFirst)
        assertTrue(!draw.isComplete)
        val wrap = RayriffyParser.parse(ray(prizes = """{"id":"prizeFirst","number":["000000"]}"""))
        assertEquals(listOf("999999", "000001"), wrap.nearFirst)
    }

    @Test
    fun rayriffyAcceptsBothSpellingsOfFourth() {
        val forth = RayriffyParser.parse(
            ray(prizes = """{"id":"prizeFirst","number":["123456"]},{"id":"prizeForth","number":["444444"]}"""),
        )
        val fourth = RayriffyParser.parse(
            ray(prizes = """{"id":"prizeFirst","number":["123456"]},{"id":"prizeFourth","number":["444444"]}"""),
        )
        assertEquals(listOf("444444"), forth.fourth)
        assertEquals(listOf("444444"), fourth.fourth)
    }

    @Test
    fun rayriffyDates() {
        assertEquals(DrawDate(2026, 1, 2), RayriffyParser.parse(ray(dateJson = "\"date\":\"2 มกราคม 2569\",")).date)
        assertEquals(date, RayriffyParser.parse(ray(dateJson = "\"date\":\"๑๖ ธันวาคม ๒๕๖๘\",")).date)
        assertEquals(date, RayriffyParser.parse(ray(dateJson = "\"date\":\"2025-12-16\",")).date)
        assertEquals(other, RayriffyParser.parse(ray(dateJson = ""), other).date)
        assertEquals(other, RayriffyParser.parse(ray(dateJson = "\"date\":\"??\","), other).date)
        assertThrows(LotteryParseException::class.java) { RayriffyParser.parse(ray(dateJson = "")) }
    }

    @Test
    fun rayriffyToleratesExtraAndOddEntries() {
        val json = ray(
            status = "\"SUCCESS\"",
            prizes = """null, 5, {"name":"no id"}, {"id":"prizeUnknown","number":["1"]},
                {"id":"prizeFirst","name":"รางวัลที่ 1","reward":"6000000","amount":1,"number":["123456"]},
                {"id":"prizeSecond","number":[222222, "33333"]}""",
            running = """{"id":"runningNumberFrontThree","number":["12","345"]},
                {"id":"runningNumberBackThree","number":"678"},
                {"id":"runningNumberBackTwo","number":["5"]}""",
        )
        val draw = RayriffyParser.parse(json)
        assertEquals("123456", draw.first)
        assertEquals(listOf("222222", "033333"), draw.second)
        assertEquals(listOf("012", "345"), draw.front3)
        assertEquals(listOf("678"), draw.back3)
        assertEquals("05", draw.last2)
    }

    @Test
    fun rayriffyMalformedInput() {
        val bad = listOf(
            "",
            "not json",
            "[]",
            "{}",
            "<html>",
            """{"status":"success"}""",
            """{"status":"success","response":null}""",
            """{"status":"success","response":[]}""",
            """{"status":"success","response":{"date":"16 ธันวาคม 2568"}}""",
            """{"response":{"date":"16 ธันวาคม 2568","prizes":[{"id":"prizeFirst","number":["123456"]}],"runningNumbers":[{"id":"runningNumberBackTwo","number":["56"]}]}}""",
            ray(status = "\"fail\""),
            ray(status = "null"),
            ray(status = "false"),
            ray(prizes = """{"id":"prizeFirst","number":["xxxxxx"]}"""),
            ray(prizes = """{"id":"prizeFirst","number":[]}"""),
            ray(prizes = """{"id":"prizeFirst","number":["1234567"]}"""),
            ray(prizes = """{"id":"prizeSecond","number":["222222"]}"""),
            ray(running = """{"id":"runningNumberBackTwo","number":["xx"]}"""),
            ray(running = """{"id":"runningNumberBackThree","number":["123"]}"""),
            ray(prizes = """{"id":"prizeFirst","number":["123456"]},{"id":"prizeFifth","number":["12345x"]}"""),
            ray().dropLast(2),
        )
        for (json in bad) {
            assertThrows(json, LotteryParseException::class.java) { RayriffyParser.parse(json, date) }
            assertNull(json, RayriffyParser.parseOrNull(json, date))
        }
    }
}
