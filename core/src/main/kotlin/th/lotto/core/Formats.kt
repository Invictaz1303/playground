package th.lotto.core

/** Locale-independent number formatting helpers (always ASCII digits). FINAL - implemented. */
object Formats {
    /** 6000000 -> "6,000,000". */
    fun thousands(value: Long): String {
        val digits = kotlin.math.abs(value).toString()
        val sb = StringBuilder()
        for ((i, c) in digits.withIndex()) {
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
            sb.append(c)
        }
        return if (value < 0) "-$sb" else sb.toString()
    }

    /** 6000000 -> "6,000,000 บาท". */
    fun baht(value: Long): String = thousands(value) + " บาท"

    /** 0.014121 with decimals=2 -> "1.41%". Rounds half up. */
    fun percent(probability: Double, decimals: Int = 2): String =
        fixed(probability * 100.0, decimals) + "%"

    /** Probability 0.000001 -> "1 ใน 1,000,000"; rounds the denominator to the nearest integer. */
    fun oneIn(probability: Double): String {
        if (probability <= 0.0) return "-"
        return "1 ใน " + thousands(Math.round(1.0 / probability))
    }

    /** Fixed-point decimal with ASCII digits regardless of the default locale. */
    fun fixed(value: Double, decimals: Int): String =
        java.math.BigDecimal(value).setScale(decimals.coerceAtLeast(0), java.math.RoundingMode.HALF_UP).toPlainString()
}
