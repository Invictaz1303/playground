package th.lotto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThaiDateTest {
    private val d = DrawDate(2025, 12, 16)

    @Test
    fun format() {
        assertEquals("16 ธันวาคม 2568", ThaiDate.format(d))
        assertEquals("1 มกราคม 2569", ThaiDate.format(DrawDate(2026, 1, 1)))
        assertEquals("2 พฤษภาคม 2568", ThaiDate.format(DrawDate(2025, 5, 2)))
        assertEquals("16 ธ.ค. 68", ThaiDate.formatShort(d))
        assertEquals("1 ม.ค. 69", ThaiDate.formatShort(DrawDate(2026, 1, 1)))
        assertEquals("1 มี.ค. 00", ThaiDate.formatShort(DrawDate(2057, 3, 1)))
        assertEquals("งวดวันที่ 16 ธันวาคม 2568", ThaiDate.formatDrawTitle(d))
        assertEquals(12, ThaiDate.MONTHS_FULL.size)
        assertEquals(12, ThaiDate.MONTHS_SHORT.size)
    }

    @Test
    fun parseFullAndShort() {
        assertEquals(d, ThaiDate.parse("16 ธันวาคม 2568"))
        assertEquals(d, ThaiDate.parse("16 ธ.ค. 2568"))
        assertEquals(d, ThaiDate.parse("16 ธ.ค. 68"))
        assertEquals(d, ThaiDate.parse("16 ธค 2568"))
        assertEquals(d, ThaiDate.parse("16ธันวาคม2568"))
        assertEquals(DrawDate(2026, 1, 1), ThaiDate.parse("1 มกราคม 2569"))
        assertEquals(DrawDate(2025, 3, 1), ThaiDate.parse("01 มีนาคม 2568"))
        assertEquals(DrawDate(2025, 3, 1), ThaiDate.parse("1 มี.ค. 2568"))
        assertEquals(DrawDate(2025, 1, 17), ThaiDate.parse("17 ม.ค. 2568"))
    }

    @Test
    fun parseTolerance() {
        assertEquals(d, ThaiDate.parse("๑๖ ธันวาคม ๒๕๖๘"))
        assertEquals(d, ThaiDate.parse("  งวดวันที่   16   ธันวาคม   2568  "))
        assertEquals(d, ThaiDate.parse("งวดประจำวันที่ 16 ธันวาคม พ.ศ. 2568"))
        assertEquals(d, ThaiDate.parse("รางวัลที่ 1 งวด 16 ธันวาคม 2568"))
        assertEquals(d, ThaiDate.parse("ตรวจหวย 16 ธันวาคม 2568 ผลสลากกินแบ่งรัฐบาล"))
        // CE year
        assertEquals(d, ThaiDate.parse("16 ธันวาคม 2025"))
    }

    @Test
    fun parseRejects() {
        assertNull(ThaiDate.parse(""))
        assertNull(ThaiDate.parse("ธันวาคม"))
        assertNull(ThaiDate.parse("16 December 2025"))
        assertNull(ThaiDate.parse("2025-12-16"))
        assertNull(ThaiDate.parse("31 กุมภาพันธ์ 2568"))
        assertNull(ThaiDate.parse("0 ธันวาคม 2568"))
        assertNull(ThaiDate.parse("32 ธันวาคม 2568"))
        assertNull(ThaiDate.parse("16 ธันวา 2568"))
        assertNull(ThaiDate.parse("123456"))
    }

    @Test
    fun leapDay() {
        assertEquals(DrawDate(2024, 2, 29), ThaiDate.parse("29 กุมภาพันธ์ 2567"))
        assertNull(ThaiDate.parse("29 กุมภาพันธ์ 2568"))
    }

    @Test
    fun roundTripsEveryMonth() {
        for (month in 1..12) {
            for (day in listOf(1, 16, 28)) {
                val date = DrawDate(2025, month, day)
                assertEquals(date, ThaiDate.parse(ThaiDate.format(date)))
                assertEquals(date, ThaiDate.parse(ThaiDate.formatShort(date)))
                assertEquals(date, ThaiDate.parse(ThaiDate.formatDrawTitle(date)))
            }
        }
    }
}
