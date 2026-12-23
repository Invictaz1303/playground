package th.lotto.scan.ui.check

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import th.lotto.core.CheckResult
import th.lotto.core.DrawDate
import th.lotto.core.DrawResult
import th.lotto.core.Formats
import th.lotto.core.PrizeTier
import th.lotto.core.ThaiDate
import th.lotto.scan.R
import th.lotto.scan.ui.common.CameraCapture
import th.lotto.scan.ui.common.ErrorState
import th.lotto.scan.ui.common.LoadingState
import th.lotto.scan.ui.common.NoticeCard
import th.lotto.scan.ui.common.ResponsiblePlayNote
import th.lotto.scan.ui.common.SectionCard
import th.lotto.scan.ui.common.TicketNumberText
import th.lotto.scan.ui.common.errorMessage
import th.lotto.scan.ui.theme.DigitStyles
import th.lotto.scan.ui.theme.OnWinGreen
import th.lotto.scan.ui.theme.WinGreen

/**
 * Tab 1 "ตรวจหวย": latest/past draw results and checking a typed or camera-scanned 6-digit number.
 *
 * The app shell provides the top bar and bottom navigation; this screen scrolls its own content.
 */
@Composable
fun CheckScreen(
    modifier: Modifier = Modifier,
    viewModel: CheckViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    // Refresh a stale "latest" draw (or a half-published one) whenever the app returns to the foreground.
    @Suppress("DEPRECATION")
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (state.showScanner) {
        BackHandler(onBack = viewModel::closeScanner)
        ScannerPane(
            state = state,
            onImageCaptured = viewModel::onImageCaptured,
            onError = viewModel::onScanError,
            onClose = viewModel::closeScanner,
            modifier = modifier,
        )
        return
    }

    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InputCard(
            state = state,
            onInputChange = viewModel::onInputChange,
            onClear = viewModel::clearInput,
            onCheck = viewModel::check,
            onScan = viewModel::openScanner,
        )

        val result = state.result
        if (result != null) {
            // Only a complete draw can give a final "no prize" verdict.
            val checkedDraw = state.draw
            ResultCard(
                result = result,
                drawIncomplete = checkedDraw != null && checkedDraw.date == result.drawDate && !checkedDraw.isComplete,
            )
        }

        DrawSelectorRow(
            state = state,
            onPickDraw = { showDatePicker = true },
            onRefresh = viewModel::refresh,
        )

        val draw = state.draw
        val drawError = state.drawError
        when {
            draw != null -> {
                if (state.loadingDraw) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (drawError != null) {
                    NoticeCard(text = stringResource(R.string.check_refresh_failed))
                }
                DrawCard(draw = draw, result = result)
            }

            state.loadingDraw -> LoadingState(message = stringResource(R.string.check_loading_draw))

            else -> ErrorState(
                message = errorMessage(drawError),
                onRetry = viewModel::refresh,
            )
        }

        ResponsiblePlayNote()
    }

    if (showDatePicker) {
        DrawPickerDialog(
            dates = state.dates,
            selected = state.selectedDate,
            onSelect = { date ->
                showDatePicker = false
                viewModel.selectDate(date)
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (state.scanCandidates.isNotEmpty()) {
        CandidatesDialog(
            numbers = state.scanCandidates,
            onSelect = viewModel::useScannedNumber,
            onDismiss = viewModel::dismissCandidates,
        )
    }
}

// ---- Number input -----------------------------------------------------------------------------

@Composable
private fun InputCard(
    state: CheckUiState,
    onInputChange: (String) -> Unit,
    onClear: () -> Unit,
    onCheck: () -> Unit,
    onScan: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val submit: () -> Unit = {
        focusManager.clearFocus()
        onCheck()
    }
    SectionCard(title = stringResource(R.string.check_input_title)) {
        OutlinedTextField(
            value = state.input,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = DigitStyles.Medium,
            label = { Text(text = stringResource(R.string.check_input_label)) },
            placeholder = {
                Text(
                    text = stringResource(R.string.check_input_placeholder),
                    style = DigitStyles.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                )
            },
            trailingIcon = {
                if (state.input.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.action_clear),
                        )
                    }
                }
            },
            supportingText = {
                Text(
                    text = when {
                        state.inputError -> stringResource(R.string.check_input_error)
                        state.inputFromScan -> stringResource(R.string.check_scan_verify)
                        else -> stringResource(R.string.check_input_counter, state.input.length)
                    },
                )
            },
            isError = state.inputError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = submit,
            enabled = state.draw != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.check_action_check),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (state.draw == null) {
            Text(
                text = stringResource(R.string.check_input_wait_draw),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = {
                focusManager.clearFocus()
                onScan()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_camera),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.check_action_scan))
        }
    }
}

// ---- Result -----------------------------------------------------------------------------------

@Composable
private fun ResultCard(result: CheckResult, drawIncomplete: Boolean) {
    val winner = result.isWinner
    val containerColor = if (winner) WinGreen else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (winner) OnWinGreen else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.check_result_title) + " · " + ThaiDate.formatDrawTitle(result.drawDate),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            TicketNumberText(number = result.number, color = contentColor)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    when {
                        winner -> R.string.check_result_win
                        drawIncomplete -> R.string.check_result_pending
                        else -> R.string.check_result_lose
                    },
                ),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            if (winner) {
                Spacer(modifier = Modifier.height(12.dp))
                result.hits.forEach { hit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = hit.tier.labelTh, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.check_result_matched, hit.matchedNumber),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Formats.baht(hit.amountBaht),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.End,
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = contentColor.copy(alpha = 0.5f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.check_result_total),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = Formats.baht(result.totalBaht),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.End,
                    )
                }
                if (drawIncomplete) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.check_result_may_win_more),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.check_result_official_note),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        if (drawIncomplete) R.string.check_result_pending_message else R.string.check_result_lose_message,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.check_result_reference_note),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// ---- Draw selection ---------------------------------------------------------------------------

@Composable
private fun DrawSelectorRow(
    state: CheckUiState,
    onPickDraw: () -> Unit,
    onRefresh: () -> Unit,
) {
    val draw = state.draw
    val selected = state.selectedDate
    val title = when {
        draw != null -> ThaiDate.formatDrawTitle(draw.date)
        selected != null -> ThaiDate.formatDrawTitle(selected)
        else -> stringResource(R.string.check_latest_draw)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onPickDraw,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.check_pick_draw),
            )
        }
        IconButton(onClick = onRefresh, enabled = !state.loadingDraw) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.action_refresh),
            )
        }
    }
}

@Composable
private fun DrawPickerDialog(
    dates: List<DrawDate>,
    selected: DrawDate?,
    onSelect: (DrawDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        },
        title = { Text(text = stringResource(R.string.check_pick_draw_title)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                item(key = "latest") {
                    DrawPickerRow(
                        label = stringResource(R.string.check_latest_draw),
                        isSelected = selected == null,
                        onClick = { onSelect(null) },
                    )
                }
                items(items = dates, key = { date -> date.iso }) { date ->
                    DrawPickerRow(
                        label = ThaiDate.format(date),
                        isSelected = selected == date,
                        onClick = { onSelect(date) },
                    )
                }
            }
        },
    )
}

@Composable
private fun DrawPickerRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
    )
}

// ---- Draw results -----------------------------------------------------------------------------

@Composable
private fun DrawCard(
    draw: DrawResult,
    result: CheckResult?,
) {
    // Numbers of this draw that the checked ticket matched, per tier (for highlighting).
    val matched: Map<PrizeTier, Set<String>> =
        if (result != null && result.drawDate == draw.date) {
            result.hits.groupBy({ it.tier }, { it.matchedNumber }).mapValues { it.value.toSet() }
        } else {
            emptyMap()
        }

    SectionCard(title = ThaiDate.formatDrawTitle(draw.date)) {
        if (!draw.isComplete) {
            NoticeCard(text = stringResource(R.string.check_draw_incomplete))
            Spacer(modifier = Modifier.height(12.dp))
        }

        // First prize: the hero number.
        TierHeader(tier = PrizeTier.FIRST, centered = true)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val firstMatched = draw.first in matched[PrizeTier.FIRST].orEmpty()
            NumberCell(
                number = draw.first.ifEmpty { "------" },
                style = DigitStyles.Large,
                highlighted = firstMatched,
                normalColor = MaterialTheme.colorScheme.primary,
            )
        }

        TierDivider()
        Row(modifier = Modifier.fillMaxWidth()) {
            ShortTierColumn(
                tier = PrizeTier.FRONT3,
                numbers = draw.front3,
                matched = matched[PrizeTier.FRONT3].orEmpty(),
                modifier = Modifier.weight(1f),
            )
            ShortTierColumn(
                tier = PrizeTier.BACK3,
                numbers = draw.back3,
                matched = matched[PrizeTier.BACK3].orEmpty(),
                modifier = Modifier.weight(1f),
            )
            ShortTierColumn(
                tier = PrizeTier.LAST2,
                numbers = if (draw.last2.isEmpty()) emptyList() else listOf(draw.last2),
                matched = matched[PrizeTier.LAST2].orEmpty(),
                modifier = Modifier.weight(1f),
            )
        }

        TierDivider()
        TierSection(
            tier = PrizeTier.NEAR_FIRST,
            numbers = draw.nearFirst,
            matched = matched[PrizeTier.NEAR_FIRST].orEmpty(),
            collapsible = false,
            drawKey = draw.date.iso,
            style = DigitStyles.Medium,
            minCell = 132.dp,
        )

        TierDivider()
        TierSection(
            tier = PrizeTier.SECOND,
            numbers = draw.second,
            matched = matched[PrizeTier.SECOND].orEmpty(),
            collapsible = false,
            drawKey = draw.date.iso,
        )

        listOf(
            PrizeTier.THIRD to draw.third,
            PrizeTier.FOURTH to draw.fourth,
            PrizeTier.FIFTH to draw.fifth,
        ).forEach { (tier, numbers) ->
            TierDivider()
            TierSection(
                tier = tier,
                numbers = numbers,
                matched = matched[tier].orEmpty(),
                collapsible = true,
                drawKey = draw.date.iso,
            )
        }
    }
}

@Composable
private fun TierDivider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
private fun TierHeader(
    tier: PrizeTier,
    centered: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            text = tier.labelTh,
            style = MaterialTheme.typography.titleSmall,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
        Text(
            text = if (tier.numbersDrawn > 1) {
                stringResource(R.string.check_prize_count_each, tier.numbersDrawn, Formats.baht(tier.amountBaht))
            } else {
                stringResource(R.string.check_prize_each, Formats.baht(tier.amountBaht))
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
    }
}

/** Front-3 / back-3 / last-2: a narrow column with the numbers stacked. */
@Composable
private fun ShortTierColumn(
    tier: PrizeTier,
    numbers: List<String>,
    matched: Set<String>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = tier.labelTh.removePrefix("รางวัล"),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.check_prize_each, Formats.baht(tier.amountBaht)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        if (numbers.isEmpty()) {
            NotAnnounced()
        } else {
            numbers.forEach { number ->
                NumberCell(
                    number = number,
                    style = DigitStyles.Medium,
                    highlighted = number in matched,
                )
            }
        }
    }
}

/** A 6-digit tier: header plus a grid of numbers; long tiers start collapsed. */
@Composable
private fun TierSection(
    tier: PrizeTier,
    numbers: List<String>,
    matched: Set<String>,
    collapsible: Boolean,
    drawKey: String,
    style: TextStyle = DigitStyles.Small,
    minCell: Dp = 78.dp,
) {
    var expandedByUser by rememberSaveable(drawKey, tier.name) { mutableStateOf(false) }
    // A tier holding a winning number is always shown.
    val expanded = !collapsible || expandedByUser || matched.isNotEmpty()

    if (collapsible) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = stringResource(if (expanded) R.string.check_collapse else R.string.check_expand),
                ) { expandedByUser = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TierHeader(tier = tier, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(if (expanded) R.string.check_collapse else R.string.check_expand),
            )
        }
    } else {
        TierHeader(tier = tier)
    }

    if (expanded) {
        Spacer(modifier = Modifier.height(6.dp))
        if (numbers.isEmpty()) {
            NotAnnounced()
        } else {
            NumberGrid(numbers = numbers, matched = matched, style = style, minCell = minCell)
        }
    }
}

@Composable
private fun NotAnnounced() {
    Text(
        text = stringResource(R.string.check_prize_not_announced),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Non-lazy grid (the parent scrolls); the column count adapts to the width and the font scale. */
@Composable
private fun NumberGrid(
    numbers: List<String>,
    matched: Set<String>,
    style: TextStyle,
    minCell: Dp,
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = (maxWidth / (minCell * fontScale)).toInt().coerceIn(1, 6)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            numbers.chunked(columns).forEach { rowNumbers ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowNumbers.forEach { number ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            NumberCell(number = number, style = style, highlighted = number in matched)
                        }
                    }
                    repeat(columns - rowNumbers.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberCell(
    number: String,
    style: TextStyle,
    highlighted: Boolean,
    normalColor: Color = Color.Unspecified,
) {
    val shape = RoundedCornerShape(6.dp)
    TicketNumberText(
        number = number,
        style = style,
        color = if (highlighted) OnWinGreen else normalColor,
        modifier = Modifier
            .background(color = if (highlighted) WinGreen else Color.Transparent, shape = shape)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

// ---- Single-ticket scanner --------------------------------------------------------------------

@Composable
private fun ScannerPane(
    state: CheckUiState,
    onImageCaptured: (android.graphics.Bitmap) -> Unit,
    onError: (Throwable) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.check_scan_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_close),
                )
            }
        }
        val problem = state.scanProblem
        if (problem != null) {
            Text(
                text = stringResource(
                    when (problem) {
                        ScanProblem.NOT_FOUND -> R.string.check_scan_not_found
                        ScanProblem.FAILED -> R.string.check_scan_failed
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            CameraCapture(
                onImageCaptured = onImageCaptured,
                modifier = Modifier.fillMaxSize(),
                onError = onError,
                showGalleryButton = true,
                hint = stringResource(R.string.check_scan_hint),
            )
            if (state.scanning) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingState(message = stringResource(R.string.check_scan_processing))
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidatesDialog(
    numbers: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
        title = { Text(text = stringResource(R.string.check_scan_choose_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.check_scan_choose_message),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(items = numbers, key = { number -> number }) { number ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(number) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TicketNumberText(number = number, style = DigitStyles.Medium)
                        }
                    }
                }
            }
        },
    )
}
