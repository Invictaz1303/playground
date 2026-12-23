package th.lotto.scan.ui.panel

import th.lotto.core.Formats

/**
 * Thai user-facing texts of the "สแกนแผง" tab.
 * Kept next to the screen (instead of res/values/strings_panel.xml); shared texts such as the honesty notes
 * still come from string resources.
 *
 * HONESTY: no text here may say or imply that some ticket or number is more likely to win.
 */
internal object PanelStrings {
    // ---- intro / actions ----
    const val INTRO_TITLE: String = "สแกนแผงสลากทั้งแผง"
    const val INTRO_BODY: String =
        "ถ่ายรูปแผงสลากของผู้ขาย แอปจะอ่านเลข 6 หลักของสลากทุกใบในรูปให้ แล้วแสดงข้อมูลตามความเป็นจริง: " +
            "โอกาสถูกรางวัล (เท่ากันทุกใบ) สถิติย้อนหลังเพื่อความบันเทิง " +
            "และวิธีเลือกหลายใบให้ครอบคลุมผลรางวัลได้มากขึ้น"
    const val INTRO_TIPS: String =
        "เคล็ดลับ: ถ่ายให้ตรง แสงสว่างพอ เห็นตัวเลขชัด ถ้าแผงใหญ่ให้ถ่ายทีละส่วนแล้วกด “สแกนเพิ่ม”"
    const val ACTION_SCAN: String = "ถ่ายรูปแผง"
    const val ACTION_SCAN_MORE: String = "สแกนเพิ่ม"
    const val ACTION_TYPE: String = "พิมพ์เลขเอง"
    const val ACTION_CLEAR_ALL: String = "ล้างทั้งหมด"
    const val ACTION_BACK_TO_LIST: String = "กลับไปที่รายการ"
    const val CAMERA_HINT: String = "ถ่ายให้เห็นเลข 6 หลักของสลากทุกใบชัดเจน"
    const val SCANNING: String = "กำลังอ่านเลขสลากจากรูป…"

    // ---- scan result ----
    fun found(added: Int, duplicates: Int): String {
        val sb = StringBuilder()
        if (added > 0) sb.append("อ่านเลขสลากได้เพิ่ม ").append(added).append(" ใบ") else sb.append("ไม่มีเลขใหม่")
        if (duplicates > 0) sb.append(" (ซ้ำกับที่มีอยู่แล้ว ").append(duplicates).append(" ใบ)")
        sb.append(" กรุณาตรวจทานกับสลากจริงทุกครั้ง")
        return sb.toString()
    }

    const val NOTHING_FOUND: String =
        "ไม่พบเลขสลาก 6 หลักในรูปนี้ ลองถ่ายใหม่ให้ใกล้และชัดขึ้น หรือพิมพ์เลขเอง"
    const val SCAN_FAILED: String = "อ่านรูปไม่สำเร็จ กรุณาลองใหม่อีกครั้ง"

    // ---- list ----
    fun listTitle(count: Int): String = "เลขสลากบนแผง $count ใบ"

    fun lowConfidence(count: Int): String =
        "มี $count ใบที่อ่านได้ไม่ชัด (มีป้าย “ควรตรวจทาน”) กรุณาเทียบกับสลากจริงแล้วแตะแก้ไขให้ถูกต้อง"

    const val BADGE_REVIEW: String = "ควรตรวจทาน"
    const val BADGE_EDITED: String = "ยืนยันแล้ว"
    const val CLEAR_CONFIRM_TITLE: String = "ล้างรายการทั้งหมด?"
    const val CLEAR_CONFIRM_BODY: String = "เลขสลากที่สแกนและพิมพ์ไว้ทั้งหมดจะถูกลบออกจากรายการ"

    // ---- number dialog ----
    const val DIALOG_ADD_TITLE: String = "เพิ่มเลขสลาก"
    const val DIALOG_EDIT_TITLE: String = "แก้ไขเลขสลาก"
    const val DIALOG_LABEL: String = "เลขสลาก 6 หลัก"
    const val DIALOG_ERROR_LENGTH: String = "กรุณาใส่ตัวเลขให้ครบ 6 หลัก"
    const val DIALOG_ERROR_DUPLICATE: String = "เลขนี้มีอยู่ในรายการแล้ว"
    const val ACTION_ADD: String = "เพิ่ม"

    // ---- historical counts (entertainment only) ----
    const val HISTORY_TITLE: String = "สถิติย้อนหลังของเลขท้าย/เลขหน้า"

    fun historyLoading(loaded: Int, total: Int): String =
        if (total > 0) "กำลังโหลดผลรางวัลย้อนหลัง… ($loaded/$total งวด)" else "กำลังโหลดผลรางวัลย้อนหลัง…"

    fun historyReady(draws: Int): String =
        "ใต้เลขแต่ละใบแสดงจำนวนครั้งที่เลขท้าย 2 ตัว เลขท้าย 3 ตัว และเลขหน้า 3 ตัวของใบนั้น" +
            "เคยออกรางวัลใน $draws งวดล่าสุด ผลที่ออกไปแล้วไม่มีผลต่องวดถัดไป"

    const val HISTORY_UNAVAILABLE: String = "ยังโหลดสถิติย้อนหลังไม่ได้ (ไม่กระทบการคำนวณโอกาสด้านล่าง)"

    /** Caption above a ticket's past-draw counts; repeats the mandatory entertainment label. */
    fun historyCaption(draws: Int): String =
        "สถิติย้อนหลัง $draws งวด เพื่อความบันเทิง ไม่ได้เพิ่มโอกาสถูก"

    fun historyCounts(number: String, last2: Int, back3: Int, front3: Int): String =
        "ท้าย 2 ตัว “${number.takeLast(2)}” ออก $last2 ครั้ง · " +
            "ท้าย 3 ตัว “${number.takeLast(3)}” ออก $back3 ครั้ง · " +
            "หน้า 3 ตัว “${number.take(3)}” ออก $front3 ครั้ง"

    // ---- single-ticket odds ----
    const val ODDS_TITLE: String = "โอกาสถูกรางวัลของสลาก 1 ใบ"
    const val ODDS_SAME_FOR_ALL: String =
        "ตัวเลขด้านล่างเป็นค่าเดียวกันสำหรับสลากทุกใบบนแผงนี้ และทุกใบในประเทศ ไม่ขึ้นกับว่าเป็นเลขอะไร"
    const val ODDS_ANY: String = "ถูกอย่างน้อย 1 รางวัล"
    const val ODDS_EXPECTED: String = "เงินรางวัลคาดหวังต่อใบ"
    const val ODDS_PER_TIER: String = "แยกตามรางวัล (โอกาส · เงินรางวัล)"
    const val ODDS_UNAVAILABLE: String = "คำนวณโอกาสไม่ได้ในขณะนี้"

    fun anyPrize(probability: Double): String =
        Formats.percent(probability, 2) + " (ประมาณ " + Formats.oneIn(probability) + ")"

    fun expected(expectedBaht: Double, priceBaht: Int, returnRatio: Double): String =
        Formats.fixed(expectedBaht, 2) + " บาท จากราคา " + priceBaht + " บาท (" +
            Formats.percent(returnRatio, 0) + ")"

    const val ODDS_EXPECTED_NOTE: String =
        "หมายความว่าโดยเฉลี่ยในระยะยาว ผู้ซื้อได้เงินรางวัลกลับมาน้อยกว่าเงินที่จ่ายไป"

    // ---- set of k tickets ----
    const val SET_TITLE: String = "ถ้าจะซื้อหลายใบจากแผงนี้"
    const val SET_NEED_TWO: String =
        "เมื่อมีสลากในรายการตั้งแต่ 2 ใบขึ้นไป แอปจะคำนวณว่าการเลือกหลายใบแบบใดครอบคลุมผลรางวัลได้มากกว่ากัน"
    const val SET_UNAVAILABLE: String = "คำนวณชุดสลากไม่ได้ในขณะนี้"

    fun setCount(k: Int, costBaht: Int): String =
        "จำนวนที่จะซื้อ: $k ใบ (" + Formats.baht(costBaht.toLong()) + ")"

    const val SET_ONE_TICKET: String =
        "ซื้อ 1 ใบ: ทุกใบบนแผงให้โอกาสเท่ากันทุกประการ เลือกใบไหนก็ได้ตามใจชอบ"

    /**
     * [exhaustive] = every combination was checked, so "the most" / "the least" is a proven statement.
     * Otherwise the sets come from a heuristic search and the wording must not claim an optimum.
     */
    fun setBest(exhaustive: Boolean): String =
        if (exhaustive) "ชุดที่ครอบคลุมผลรางวัลได้มากที่สุด" else "ชุดที่ครอบคลุมได้มากที่สุดเท่าที่คำนวณพบ"

    fun setWorst(exhaustive: Boolean): String =
        if (exhaustive) {
            "ชุดที่ครอบคลุมน้อยที่สุดจากแผงนี้ (ไว้เปรียบเทียบ)"
        } else {
            "ชุดที่เลขซ้ำกันมาก ครอบคลุมได้น้อย (ไว้เปรียบเทียบ)"
        }

    const val SET_HEURISTIC_NOTE: String =
        "แผงนี้มีวิธีเลือกจำนวนมากเกินกว่าจะตรวจได้ครบทุกแบบ สองชุดนี้จึงเป็นชุดที่ดีที่สุดและแย่ที่สุดเท่าที่คำนวณพบ " +
            "อาจมีชุดอื่นที่ต่างจากนี้เล็กน้อย"
    const val SET_P_ANY: String = "โอกาสถูกอย่างน้อย 1 รางวัล"

    fun coverage(last2: Int, back3: Int, front3: Int): String =
        "ครอบคลุมเลขท้าย 2 ตัว $last2 แบบ · เลขท้าย 3 ตัว $back3 แบบ · เลขหน้า 3 ตัว $front3 แบบ"

    fun difference(best: Double, worst: Double, exhaustive: Boolean): String {
        val points = (best - worst) * 100.0
        return if (points < 0.0005) {
            // Only a full search can say that no choice on this panel covers more than another.
            if (exhaustive) {
                "สำหรับแผงนี้ เลือกแบบไหนก็ครอบคลุมผลรางวัลได้เท่ากัน"
            } else {
                "การคำนวณไม่พบชุดที่ครอบคลุมผลรางวัลต่างกันอย่างมีนัยสำคัญสำหรับแผงนี้"
            }
        } else {
            "ต่างกัน " + Formats.fixed(points, 3) + " จุดเปอร์เซ็นต์"
        }
    }

    const val SET_EXPECTED: String = "เงินรางวัลคาดหวังรวม (เท่ากันทั้งสองชุด)"

    fun setExpected(expectedBaht: Double, costBaht: Int): String =
        Formats.fixed(expectedBaht, 2) + " บาท จากเงินที่จ่าย " + Formats.baht(costBaht.toLong())

    const val SET_WHY_TITLE: String = "ทำไมเลขไม่ซ้ำกันจึงครอบคลุมมากกว่า"
    const val SET_WHY: String =
        "รางวัลเลขท้าย 2 ตัวออกเพียง 1 เลขจาก 100 แบบ ถ้าถือ 2 ใบที่เลขท้าย 2 ตัวเหมือนกัน " +
            "ก็ครอบคลุมได้แค่ 1 แบบ (ถ้าถูกก็ถูกพร้อมกันทั้งสองใบ ถ้าไม่ถูกก็พลาดทั้งคู่) " +
            "แต่ถ้าเลขท้ายต่างกันจะครอบคลุมได้ 2 แบบ โอกาส “ถูกอย่างน้อย 1 รางวัล” จึงสูงกว่าเล็กน้อย " +
            "เลขท้าย 3 ตัวและเลขหน้า 3 ตัวก็เป็นหลักการเดียวกัน"
    const val SET_EV_SAME: String =
        "เงินรางวัลคาดหวังไม่เปลี่ยน: ชุดที่เลขซ้ำกันถูกรางวัลยากกว่า แต่เมื่อถูกจะได้เงินหลายใบพร้อมกัน " +
            "เมื่อเฉลี่ยแล้วจึงเท่ากันพอดี การเลือกชุดนี้เป็นเพียงการกระจายโอกาส ไม่ได้ทำให้ได้เงินมากขึ้น " +
            "และสลากแต่ละใบในชุดก็ยังมีโอกาสถูกเท่ากับใบอื่นทุกใบ"
}
