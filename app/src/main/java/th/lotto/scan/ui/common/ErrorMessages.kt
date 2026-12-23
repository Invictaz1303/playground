package th.lotto.scan.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import th.lotto.core.ThaiDate
import th.lotto.scan.R
import th.lotto.scan.data.LotteryError

/** Thai, user-facing text for a failure coming out of the repository / scanner. FINAL. */
@Composable
fun errorMessage(error: Throwable?): String = when (error) {
    is LotteryError.Network -> stringResource(R.string.error_network)
    is LotteryError.NotFound -> {
        val date = error.date
        if (date != null) {
            stringResource(R.string.error_not_found_date, ThaiDate.format(date))
        } else {
            stringResource(R.string.error_not_found)
        }
    }
    is LotteryError.Parse -> stringResource(R.string.error_parse)
    else -> stringResource(R.string.error_unknown)
}
