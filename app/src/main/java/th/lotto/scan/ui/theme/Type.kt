package th.lotto.scan.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Default Material 3 type scale (system font renders Thai well). */
val LottoTypography = Typography()

/** Large, evenly spaced digits for lottery numbers. */
object DigitStyles {
    /** Hero number, e.g. the first prize or the number being checked. */
    val Large = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 48.sp,
        letterSpacing = 6.sp,
    )

    /** List rows, e.g. scanned tickets. */
    val Medium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 3.sp,
    )

    /** Dense grids, e.g. the 100 fifth-prize numbers. */
    val Small = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 1.sp,
    )
}
