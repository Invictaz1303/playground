package th.lotto.scan.ui.random

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import th.lotto.core.PickKind
import th.lotto.core.RandomPick
import th.lotto.scan.R
import th.lotto.scan.ui.common.NoticeCard
import th.lotto.scan.ui.common.SectionCard
import th.lotto.scan.ui.common.TicketNumberText
import th.lotto.scan.ui.theme.DigitStyles

/**
 * Tab 2 "สุ่มเลข": random 6/3/2-digit numbers with in-session history.
 *
 * The app shell provides the top bar and bottom navigation; this screen is one scrollable list.
 */
@Composable
fun RandomScreen(
    modifier: Modifier = Modifier,
    viewModel: RandomViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copy: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        // Android 13+ shows its own clipboard confirmation.
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(context, R.string.random_copied, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "controls") {
            ControlsCard(
                state = state,
                onKindSelected = viewModel::setKind,
                onCountChanged = viewModel::setCount,
                onGenerate = viewModel::generate,
            )
        }
        item(key = "result") {
            ResultCard(state = state, onCopy = copy)
        }
        item(key = "honesty") {
            NoticeCard(
                text = stringResource(R.string.random_honest_note),
                title = stringResource(R.string.honesty_title),
            )
        }
        item(key = "history_header") {
            HistoryHeader(
                count = state.history.size,
                onClear = viewModel::clearHistory,
            )
        }
        if (state.history.isEmpty()) {
            item(key = "history_empty") {
                Text(
                    text = stringResource(R.string.random_history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            items(items = state.history, key = { pick -> "pick_" + pick.index }) { pick ->
                HistoryRow(pick = pick, onCopy = copy)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlsCard(
    state: RandomUiState,
    onKindSelected: (PickKind) -> Unit,
    onCountChanged: (Int) -> Unit,
    onGenerate: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.random_kind_title)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PickKind.values().forEach { kind ->
                FilterChip(
                    selected = state.kind == kind,
                    onClick = { onKindSelected(kind) },
                    label = { Text(text = kind.labelTh) },
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.random_count_label, state.count),
            style = MaterialTheme.typography.bodyLarge,
        )
        Slider(
            value = state.count.toFloat(),
            onValueChange = { value -> onCountChanged(value.roundToInt()) },
            valueRange = RandomViewModel.MIN_COUNT.toFloat()..RandomViewModel.MAX_COUNT.toFloat(),
            steps = RandomViewModel.MAX_COUNT - RandomViewModel.MIN_COUNT - 1,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onGenerate,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(
                    if (state.current.isEmpty()) R.string.random_action_generate else R.string.random_action_again,
                ),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun ResultCard(
    state: RandomUiState,
    onCopy: (String) -> Unit,
) {
    SectionCard(title = stringResource(R.string.random_result_title)) {
        if (state.current.isEmpty()) {
            Text(
                text = stringResource(R.string.random_result_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val style = if (state.current.size <= 3) DigitStyles.Large else DigitStyles.Medium
            state.current.forEachIndexed { position, pick ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        RollingNumber(
                            number = pick.number,
                            generation = state.generation,
                            position = position,
                            style = style,
                        )
                    }
                    TextButton(onClick = { onCopy(pick.number) }) {
                        Text(text = stringResource(R.string.random_action_copy))
                    }
                }
            }
            if (state.current.size > 1) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { onCopy(state.current.joinToString(separator = "\n") { it.number }) },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(text = stringResource(R.string.random_action_copy_all))
                }
            }
        }
    }
}

/**
 * Slot-machine style reveal: every digit spins through throw-away digits and the digits settle from
 * left to right. The spinning digits are decoration only; [number] was already drawn by SecureRandom.
 */
@Composable
private fun RollingNumber(
    number: String,
    generation: Int,
    position: Int,
    style: TextStyle,
) {
    var shown by remember(number, generation) { mutableStateOf(maskOf(number)) }
    LaunchedEffect(number, generation) {
        delay(position * ROLL_STAGGER_MILLIS)
        val frames = ROLL_LEAD_FRAMES + number.length * ROLL_FRAMES_PER_DIGIT
        for (frame in 0 until frames) {
            val settled = (frame - ROLL_LEAD_FRAMES).coerceAtLeast(0) / ROLL_FRAMES_PER_DIGIT
            shown = buildString(number.length) {
                number.forEachIndexed { index, digit ->
                    append(if (index < settled) digit else ('0' + Random.nextInt(10)))
                }
            }
            delay(ROLL_FRAME_MILLIS)
        }
        shown = number
    }
    TicketNumberText(
        number = shown,
        style = style,
        color = MaterialTheme.colorScheme.primary,
    )
}

private fun maskOf(number: String): String = "-".repeat(number.length)

private const val ROLL_LEAD_FRAMES = 8
private const val ROLL_FRAMES_PER_DIGIT = 3
private const val ROLL_FRAME_MILLIS = 45L
private const val ROLL_STAGGER_MILLIS = 60L

@Composable
private fun HistoryHeader(
    count: Int,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.random_history_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = if (count > 0) {
                    stringResource(R.string.random_history_count, count) + " · " +
                        stringResource(R.string.random_history_note)
                } else {
                    stringResource(R.string.random_history_note)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (count > 0) {
            TextButton(onClick = onClear) {
                Text(text = stringResource(R.string.action_clear))
            }
        }
    }
}

@Composable
private fun HistoryRow(
    pick: RandomPick,
    onCopy: (String) -> Unit,
) {
    val copyLabel = stringResource(R.string.random_action_copy)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = copyLabel) { onCopy(pick.number) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.random_history_index, pick.index),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(48.dp),
            )
            Text(
                text = pick.kind.labelTh,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TicketNumberText(number = pick.number, style = DigitStyles.Medium)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = copyLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        HorizontalDivider()
    }
}
