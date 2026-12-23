package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TicketNumberExtractorTest {
    private fun numbers(text: String): List<String> = TicketNumberExtractor.extractFromText(text).map { it.number }
    private fun one(text: String): PanelTicket {
        val found = TicketNumberExtractor.extractFromText(text)
        assertEquals("expected exactly one number in <$text>: $found", 1, found.size)
        return found[0]
    }

    private fun line(text: String, left: Int, top: Int, height: Int = 40, confidence: Float? = null): OcrBlock {
        val box = OcrBox(left, top, left + 200, top + height)
        return OcrBlock(text, listOf(OcrLine(text, box, confidence)), box)
    }

    // ---- basic shapes -------------------------------------------------------------------------

    @Test
    fun cleanSixDigits() {
        val t = one("123456")
        assertEquals("123456", t.number)
        assertTrue(t.confidence >= 0.8f)
        assertEquals(1, t.occurrences)
        assertTrue(!t.isLowConfidence && !t.edited)
    }

    @Test
    fun keepsLeadingZeros() {
        assertEquals(listOf("000007"), numbers("000007"))
        assertEquals(listOf("012345"), numbers("0 1 2 3 4 5"))
    }

    @Test
    fun spacedDigits() {
        val t = one("1 2 3 4 5 6")
        assertEquals("123456", t.number)
        assertTrue(!t.isLowConfidence)
        assertEquals(listOf("847201"), numbers("  8  4 7 2  0 1  "))
    }

    @Test
    fun thaiDigits() {
        assertEquals(listOf("123456"), numbers("๑๒๓๔๕๖"))
        assertEquals(listOf("908172"), numbers("๙ ๐ ๘ ๑ ๗ ๒"))
    }

    @Test
    fun twoFragments() {
        val halves = one("123 456")
        assertEquals("123456", halves.number)
        assertTrue(halves.confidence < one("123456").confidence)
        val uneven = one("12 3456")
        assertEquals("123456", uneven.number)
        assertTrue(uneven.confidence < halves.confidence)
        assertTrue(uneven.isLowConfidence)
        assertEquals(listOf("123456"), numbers("1 23 456"))
    }

    // ---- things that are NOT ticket numbers -----------------------------------------------------

    @Test
    fun rejectsLongDigitRuns() {
        assertTrue(numbers("1234567").isEmpty())
        assertTrue(numbers("12345678").isEmpty())
        assertTrue(numbers("1234567890123").isEmpty())
        assertTrue(numbers("8850123456789012").isEmpty())
        assertTrue(numbers("0812345678").isEmpty())
        assertTrue(numbers("1 2 3 4 5 6 7").isEmpty())
        assertTrue(numbers("1 2 3 4 5 6 7 8 9 0").isEmpty())
    }

    @Test
    fun rejectsShortNumbers() {
        assertTrue(numbers("12345").isEmpty())
        assertTrue(numbers("46").isEmpty())
        assertTrue(numbers("2568").isEmpty())
        assertTrue(numbers("1 2 3 4 5").isEmpty())
    }

    @Test
    fun rejectsAmountsDatesAndPrices() {
        assertTrue(numbers("6,000,000").isEmpty())
        assertTrue(numbers("รางวัลที่ 1 รางวัลละ 6,000,000 บาท").isEmpty())
        assertTrue(numbers("100,000").isEmpty())
        assertTrue(numbers("200,000 บาท").isEmpty())
        assertTrue(numbers("80.00").isEmpty())
        assertTrue(numbers("80 บาท").isEmpty())
        assertTrue(numbers("80บาท").isEmpty())
        assertTrue(numbers("16 ธันวาคม 2568").isEmpty())
        assertTrue(numbers("งวดวันที่ 1 มกราคม 2569").isEmpty())
        assertTrue(numbers("16/12/2568").isEmpty())
        assertTrue(numbers("16-12-2568").isEmpty())
        assertTrue(numbers("16.12.68").isEmpty())
        assertTrue(numbers("12:34:56").isEmpty())
        assertTrue(numbers("081-234-5678").isEmpty())
        assertTrue(numbers("02 123 4567").isEmpty())
    }

    @Test
    fun ignoresPeriodAndSetNumbers() {
        assertTrue(numbers("งวดที่ 46 ชุดที่ 05").isEmpty())
        assertTrue(numbers("งวดที่ 46").isEmpty())
        assertEquals(listOf("123456"), numbers("งวดที่ 46 ชุดที่ 05 123456"))
        assertEquals(listOf("123456"), numbers("46 05 123456"))
        assertEquals(listOf("123456"), numbers("05 1 2 3 4 5 6"))
        assertEquals(listOf("123456"), numbers("1 2 3 4 5 6 46"))
    }

    @Test
    fun wordsAndSerialsAreNotNumbers() {
        assertTrue(numbers("SOLD").isEmpty())
        assertTrue(numbers("BIG 123").isEmpty())
        assertTrue(numbers("A123456").isEmpty())
        assertTrue(numbers("123456X").isEmpty())
        assertTrue(numbers("AB 12 CD 3456").isEmpty())
        assertTrue(numbers("GLO LOTTERY").isEmpty())
        assertTrue(numbers("||||||").isEmpty())
        assertTrue(numbers("OOOOOO").isEmpty())
        // Latin garbage that a Latin-only OCR produces for Thai text
        assertTrue(numbers("nuuussgua 16 SuoiAu 2568").isEmpty())
        assertTrue(numbers("aannnuuusgua 80 um").isEmpty())
    }

    // ---- OCR confusions -------------------------------------------------------------------------

    @Test
    fun lookAlikeLettersInsideMostlyDigitTokens() {
        assertEquals("120456", one("12O456").number)
        assertEquals("120456", one("12o456").number)
        assertEquals("123456", one("I23456").number)
        assertEquals("123456", one("l2345G").number)
        assertEquals("100456", one("1OD456").number)
        assertEquals("123458", one("12345B").number)
        assertEquals("125256", one("12SZ56").number)
        assertEquals("123056", one("1 2 3 O 5 6").number)
        assertEquals("103456", one("1Q3456").number)
        assertEquals("113456", one("1!3456").number)
    }

    @Test
    fun substitutionLowersConfidenceAndTooManyAreRejected() {
        val clean = one("123456").confidence
        val oneSub = one("12O456").confidence
        val twoSubs = one("l2345G").confidence
        assertTrue(oneSub < clean)
        assertTrue(twoSubs < oneSub)
        assertTrue(one("l2345G").isLowConfidence)
        assertTrue(numbers("B4S2Z1").isEmpty())
        assertTrue(numbers("IOSZBG").isEmpty())
    }

    @Test
    fun punctuationAroundTheNumber() {
        assertEquals(listOf("123456"), numbers("123456."))
        assertEquals(listOf("123456"), numbers("(123456)"))
        assertEquals(listOf("123456"), numbers("No. 123456"))
        assertEquals(listOf("123456"), numbers("*123456*"))
        assertEquals(listOf("123456", "654321"), numbers("123456, 654321"))
        assertEquals(listOf("123456"), numbers("เลข123456"))
        assertEquals(listOf("123456"), numbers("หมายเลข: 123456"))
    }

    @Test
    fun boxBordersReadAsBars() {
        assertEquals(listOf("123456"), numbers("|123456|"))
        assertEquals(listOf("123456"), numbers("|123456"))
        val spaced = one("| 1 2 3 4 5 6 |")
        assertEquals("123456", spaced.number)
        assertTrue(spaced.confidence < one("1 2 3 4 5 6").confidence)
    }

    // ---- whole tickets / panels -----------------------------------------------------------------

    @Test
    fun realisticSingleTicketText() {
        val text = """
            สลากกินแบ่งรัฐบาล
            THE GOVERNMENT LOTTERY OFFICE
            8 4 7 2 0 1
            งวดวันที่ 16 ธันวาคม 2568
            งวดที่ 46 ชุดที่ 05
            80 บาท
            แปดสี่เจ็ดสองศูนย์หนึ่ง
            847201
            12 3456 7890 1234 56
            รางวัลที่ 1 รางวัลละ 6,000,000 บาท
        """.trimIndent()
        val found = TicketNumberExtractor.extractFromText(text)
        assertEquals(listOf("847201"), found.map { it.number })
        assertEquals(2, found[0].occurrences)
        assertTrue(found[0].confidence > 0.9f)
    }

    @Test
    fun latinOnlyOcrOfAThaiTicket() {
        val text = """
            aannnuuusgua
            0 3 9 5 1 4
            16 Suonau 2568
            46 05
            80 um
            039514
            2568121646050395141
        """.trimIndent()
        assertEquals(listOf("039514"), numbers(text))
    }

    @Test
    fun severalNumbersOnOneLineKeepTheirOrder() {
        assertEquals(listOf("123456", "654321", "000111"), numbers("123456 654321 000111"))
        assertEquals(listOf("123456", "654321"), numbers("123456 บาท 654321"))
    }

    @Test
    fun panelTextWithManyTickets() {
        val text = """
            112233 445566 778899
            1 0 2 0 3 0   ชุดที่ 01
            ๙๘๗๖๕๔ 80 บาท
            112233
            555 666
            8851234567890
        """.trimIndent()
        val found = TicketNumberExtractor.extractFromText(text)
        assertEquals(listOf("112233", "445566", "778899", "102030", "987654", "555666"), found.map { it.number })
        assertEquals(2, found[0].occurrences)
        assertTrue(found.drop(1).all { it.occurrences == 1 })
    }

    @Test
    fun barcodeChunksAreAtBestLowConfidence() {
        val found = TicketNumberExtractor.extractFromText("1234 567890 12")
        assertTrue(found.all { it.isLowConfidence })
        val ambiguous = TicketNumberExtractor.extractFromText("12 34 56 78")
        assertTrue(ambiguous.isEmpty())
        val window = one("16 123 456")
        assertEquals("123456", window.number)
        assertTrue(window.isLowConfidence)
        assertTrue(TicketNumberExtractor.extractFromText("2568 80").all { it.isLowConfidence })
    }

    // ---- layout ---------------------------------------------------------------------------------

    @Test
    fun ordersByRowsThenColumns() {
        val blocks = listOf(
            line("555555", left = 300, top = 310),
            line("333333", left = 600, top = 108),
            line("111111", left = 10, top = 100),
            line("444444", left = 20, top = 300),
            line("222222", left = 300, top = 92),
            line("666666", left = 600, top = 296),
        )
        assertEquals(
            listOf("111111", "222222", "333333", "444444", "555555", "666666"),
            TicketNumberExtractor.extract(blocks).map { it.number },
        )
    }

    @Test
    fun unboxedCandidatesComeAfterBoxedOnesInFirstAppearanceOrder() {
        val blocks = listOf(
            OcrBlock("999999"),
            line("222222", left = 300, top = 100),
            OcrBlock("888888\n777777"),
            line("111111", left = 10, top = 100),
        )
        assertEquals(
            listOf("111111", "222222", "999999", "888888", "777777"),
            TicketNumberExtractor.extract(blocks).map { it.number },
        )
    }

    @Test
    fun blockWithoutLinesIsSplitOnNewlinesAndKeepsTheBlockBox() {
        val box = OcrBox(0, 0, 100, 50)
        val found = TicketNumberExtractor.extract(listOf(OcrBlock("123456\n1 1 1 2 2 2\n80 บาท", box = box)))
        assertEquals(listOf("123456", "111222"), found.map { it.number })
        assertEquals(box, found[0].box)
    }

    @Test
    fun duplicatesAreMergedAndTheBigPrintWins() {
        val blocks = listOf(
            line("847201", left = 400, top = 500, height = 18),
            line("8 4 7 2 0 1", left = 350, top = 40, height = 90),
            line("120045", left = 10, top = 700, height = 20),
        )
        val found = TicketNumberExtractor.extract(blocks)
        assertEquals(listOf("847201", "120045"), found.map { it.number })
        val big = found[0]
        assertEquals(2, big.occurrences)
        assertEquals(90, big.box!!.height)
        assertTrue(big.confidence > found[1].confidence)
        assertEquals(1f, big.confidence, 0f)
    }

    @Test
    fun smallPrintScoresBelowLargePrint() {
        val blocks = listOf(
            line("111111", left = 0, top = 0, height = 100),
            line("222222", left = 0, top = 300, height = 20),
        )
        val found = TicketNumberExtractor.extract(blocks)
        assertTrue(found[0].confidence > found[1].confidence)
    }

    @Test
    fun ocrLineConfidenceIsUsed() {
        val sure = TicketNumberExtractor.extract(listOf(line("123456", 0, 0, confidence = 1f)))[0]
        val unsure = TicketNumberExtractor.extract(listOf(line("123456", 0, 0, confidence = 0.2f)))[0]
        assertTrue(unsure.confidence < sure.confidence)
        assertTrue(unsure.isLowConfidence)
        val nan = TicketNumberExtractor.extract(listOf(line("123456", 0, 0, confidence = Float.NaN)))[0]
        assertTrue(nan.confidence in 0f..1f)
    }

    @Test
    fun confidenceAlwaysWithinZeroToOne() {
        val texts = listOf(
            "123456", "123456\n123456\n123456", "l2345G", "16 123 456", "| I 2 3 4 5 G |", "12 3456",
        )
        for (text in texts) {
            for (t in TicketNumberExtractor.extractFromText(text)) {
                assertTrue(t.confidence > 0f && t.confidence <= 1f)
                assertTrue(PrizeChecker.isValidTicketNumber(t.number))
            }
        }
    }

    // ---- single ticket flow ---------------------------------------------------------------------

    @Test
    fun extractSinglePrefersTheMostCertainCandidate() {
        val blocks = listOf(
            line("123 456", left = 0, top = 0),
            line("654321", left = 0, top = 100),
        )
        assertEquals("654321", TicketNumberExtractor.extractSingle(blocks)!!.number)
    }

    @Test
    fun extractSinglePrefersRepeatedThenLargerText() {
        val repeated = listOf(
            line("111111", left = 0, top = 0, height = 40),
            line("222222", left = 0, top = 100, height = 40),
            line("222222", left = 0, top = 200, height = 40),
        )
        val best = TicketNumberExtractor.extractSingle(repeated)
        assertNotNull(best)
        assertEquals("222222", best!!.number)
        assertEquals(2, best.occurrences)

        val sized = listOf(
            line("111111", left = 0, top = 0, height = 30),
            line("222222", left = 0, top = 100, height = 90),
        )
        assertEquals("222222", TicketNumberExtractor.extractSingle(sized)!!.number)

        // complete tie: the first one seen
        val tie = listOf(OcrBlock("333333"), OcrBlock("444444"))
        assertEquals("333333", TicketNumberExtractor.extractSingle(tie)!!.number)
    }

    @Test
    fun extractSingleOnARealTicket() {
        val blocks = listOf(
            line("THE GOVERNMENT LOTTERY OFFICE", 20, 10, 20),
            line("0 3 9 5 1 4", 380, 40, 80),
            line("16 Suonau 2568", 30, 150, 22),
            line("46 05", 30, 180, 22),
            line("039514", 500, 260, 16),
            line("2568121646050395141", 30, 300, 14),
        )
        val t = TicketNumberExtractor.extractSingle(blocks)!!
        assertEquals("039514", t.number)
        assertEquals(2, t.occurrences)
    }

    @Test
    fun nothingFound() {
        assertNull(TicketNumberExtractor.extractSingle(emptyList()))
        assertNull(TicketNumberExtractor.extractSingle(listOf(OcrBlock("สลากกินแบ่งรัฐบาล"))))
        assertTrue(TicketNumberExtractor.extract(emptyList()).isEmpty())
        assertTrue(TicketNumberExtractor.extractFromText("").isEmpty())
    }

    @Test
    fun neverThrowsOnWeirdInput() {
        val weird = listOf(
            "", " ", "\n\n\n", "|||", "!!!!!!", "\u0000\u0001", "....", ",,,,", "- - - - - -",
            "๑", "1".repeat(10_000), "1 ".repeat(5_000), "O ".repeat(100), "😀 123456 😀", "\t123456\r\n",
            "1\u00A02\u00A03\u00A04\u00A05\u00A06",
        )
        for (text in weird) {
            TicketNumberExtractor.extractFromText(text)
            TicketNumberExtractor.extract(listOf(OcrBlock(text, box = OcrBox(5, 5, 1, 1))))
            TicketNumberExtractor.extractSingle(listOf(OcrBlock(text, listOf(OcrLine(text, OcrBox(0, 0, 0, 0), -3f)))))
        }
        assertEquals(listOf("123456"), numbers("😀 123456 😀"))
        assertEquals(listOf("123456"), numbers("\t123456\r\n"))
        assertEquals(listOf("123456"), numbers("1\u00A02\u00A03\u00A04\u00A05\u00A06"))
    }

    @Test
    fun mergedSpacedTicketsAreSplitIntoGroupsOfSix() {
        // Two horizontally adjacent tickets read as one line.
        val two = TicketNumberExtractor.extractFromText("1 2 3 4 5 6 6 5 4 3 2 1")
        assertEquals(listOf("123456", "654321"), two.map { it.number })
        assertTrue(two.all { it.confidence < PanelTicket.LOW_CONFIDENCE_THRESHOLD })
        val three = TicketNumberExtractor.extractFromText("1 2 3 4 5 6 6 5 4 3 2 1 0 0 7 7 0 0")
        assertEquals(listOf("123456", "654321", "007700"), three.map { it.number })
        // Stray box borders around the merged run.
        assertEquals(
            listOf("123456", "654321"),
            TicketNumberExtractor.extractFromText("| 1 2 3 4 5 6 6 5 4 3 2 1 |").map { it.number },
        )
        // A length that is not a multiple of six stays ambiguous.
        assertTrue(TicketNumberExtractor.extractFromText("1 2 3 4 5 6 6 5 4 3 2 1 9").isEmpty())
        assertTrue(TicketNumberExtractor.extractFromText("1 2 3 4 5 6 7").isEmpty())
        // Far too long to be tickets side by side.
        assertTrue(TicketNumberExtractor.extractFromText(List(30) { "7" }.joinToString(" ")).isEmpty())
    }
}
