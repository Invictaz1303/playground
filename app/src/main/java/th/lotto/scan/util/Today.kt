package th.lotto.scan.util

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import th.lotto.core.DrawDate

/** Today's date in Thailand (Asia/Bangkok), as a Gregorian [DrawDate]. FINAL. */
fun todayInBangkok(): DrawDate {
    val calendar = GregorianCalendar(TimeZone.getTimeZone("Asia/Bangkok"), Locale.US)
    return DrawDate(
        year = calendar.get(Calendar.YEAR),
        month = calendar.get(Calendar.MONTH) + 1,
        day = calendar.get(Calendar.DAY_OF_MONTH),
    )
}
