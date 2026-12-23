package th.lotto.scan.ui.panel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt
import th.lotto.core.CoverageBreakdown
import th.lotto.core.Formats
import th.lotto.core.OddsSummary
import th.lotto.core.PanelTicket
import th.lotto.core.TicketHistory
import th.lotto.scan.R
import th.lotto.scan.ui.common.CameraCapture
import th.lotto.scan.ui.common.HonestyNote
import th.lotto.scan.ui.common.LoadingState
import th.lotto.scan.ui.common.NoticeCard
import th.lotto.scan.ui.common.ResponsiblePlayNote
import th.lotto.scan.ui.common.SectionCard
import th.lotto.scan.ui.common.StatsDisclaimer
import th.lotto.scan.ui.common.TicketNumberText
import th.lotto.scan.ui.common.errorMessage
import th.lotto.scan.ui.theme.DigitStyles

/**
 * Tab 3 "สแกนแผง": photograph a vendor panel, OCR the ticket numbers, edit them, honest analysis.
 *
 * This signature is FINAL (LottoNavHost calls `PanelScreen(modifier = Modifier.fillMaxSize())`).
 * The app shell provides the top bar and bottom navigation; the content here scrolls on its own.
 */
@Composable
fun PanelScreen(
    modifier: Modifier = Modifier,
    viewModel: PanelViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    BackHandler(enabled = state.step != PanelStep.REVIEW) {
        viewModel.backToReview()
    }

    when (state.step) {
        PanelStep.CAPTURE -> CaptureStep(
            hasTickets = state.tickets.isNotEmpty(),
            viewModel = viewModel,
            modifier = modifier,
        )

        PanelStep.SCANNING -> Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LoadingState(message = PanelStrings.SCANNING)
            TextButton(onClick = { viewModel.backToReview() }) {
                Text(text = stringResource(R.string.action_cancel))
            }
        }

        PanelStep.REVIEW -> ReviewStep(
            state = state,
            viewModel = viewModel,
            modifier = modifier,
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Capture
// -------------------------------------------------------------------------------------------------

@Composable
private fun CaptureStep(
    hasTickets: Boolean,
    viewModel: PanelViewModel,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(12.dp)) {
        CameraCapture(
            onImageCaptured = { bitmap -> viewModel.onImageCaptured(bitmap) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            onError = { error -> viewModel.onCaptureError(error) },
            hint = PanelStrings.CAMERA_HINT,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = { viewModel.backToReview() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (hasTickets) {
                    PanelStrings.ACTION_BACK_TO_LIST
                } else {
                    stringResource(R.string.action_cancel)
                },
            )
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Review: list + analysis
// -------------------------------------------------------------------------------------------------

private sealed class NumberDialogTarget {
    data object Add : NumberDialogTarget()
    data class Edit(val number: String) : NumberDialogTarget()
}

@Composable
private fun ReviewStep(
    state: PanelUiState,
    viewModel: PanelViewModel,
    modifier: Modifier = Modifier,
) {
    var dialog by remember { mutableStateOf<NumberDialogTarget?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val tickets = state.tickets

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tickets.isEmpty()) {
            item(key = "intro") {
                SectionCard(title = PanelStrings.INTRO_TITLE) {
                    Text(text = PanelStrings.INTRO_BODY, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = PanelStrings.INTRO_TIPS,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { viewModel.openCamera() },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_camera),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (tickets.isEmpty()) PanelStrings.ACTION_SCAN else PanelStrings.ACTION_SCAN_MORE,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { dialog = NumberDialogTarget.Add },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = PanelStrings.ACTION_TYPE, maxLines = 1)
                }
            }
        }

        val notice = state.scanNotice
        if (notice != null) {
            item(key = "notice") {
                when (notice) {
                    is ScanNotice.Found -> NoticeCard(text = PanelStrings.found(notice.added, notice.duplicates))
                    ScanNotice.NothingFound -> WarningCard(text = PanelStrings.NOTHING_FOUND)
                    ScanNotice.Failed -> WarningCard(text = PanelStrings.SCAN_FAILED)
                }
            }
        }

        if (tickets.isEmpty()) {
            item(key = "odds") { OddsCard(odds = state.odds) }
            item(key = "honesty") { HonestyNote() }
            item(key = "responsible") { ResponsiblePlayNote() }
        } else {
            item(key = "list-header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = PanelStrings.listTitle(tickets.size),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { confirmClear = true }) {
                        Text(text = PanelStrings.ACTION_CLEAR_ALL)
                    }
                }
            }

            val lowConfidence = state.lowConfidenceCount
            if (lowConfidence > 0) {
                item(key = "low-confidence") {
                    WarningCard(text = PanelStrings.lowConfidence(lowConfidence))
                }
            }

            item(key = "history-status") {
                HistoryStatusCard(state = state, onRetry = { viewModel.loadHistory(force = true) })
            }

            items(items = tickets, key = { ticket -> "ticket-" + ticket.number }) { ticket ->
                TicketRow(
                    ticket = ticket,
                    history = state.histories[ticket.number],
                    onEdit = { dialog = NumberDialogTarget.Edit(ticket.number) },
                    onDelete = { viewModel.deleteNumber(ticket.number) },
                )
            }

            item(key = "odds") { OddsCard(odds = state.odds) }
            item(key = "honesty") { HonestyNote() }
            item(key = "set") {
                SetCard(state = state, onKChange = { k -> viewModel.setK(k) })
            }
            item(key = "responsible") { ResponsiblePlayNote() }
        }
    }

    when (val target = dialog) {
        null -> Unit
        NumberDialogTarget.Add -> NumberDialog(
            title = PanelStrings.DIALOG_ADD_TITLE,
            initial = "",
            confirmLabel = PanelStrings.ACTION_ADD,
            onSubmit = { input -> viewModel.addNumber(input) },
            onDismiss = { dialog = null },
        )

        is NumberDialogTarget.Edit -> NumberDialog(
            title = PanelStrings.DIALOG_EDIT_TITLE,
            initial = target.number,
            confirmLabel = stringResource(R.string.action_save),
            onSubmit = { input -> viewModel.editNumber(target.number, input) },
            onDismiss = { dialog = null },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(text = PanelStrings.CLEAR_CONFIRM_TITLE) },
            text = { Text(text = PanelStrings.CLEAR_CONFIRM_BODY) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        viewModel.clearAll()
                    },
                ) {
                    Text(text = stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun WarningCard(text: String, modifier: Modifier = Modifier) {
    NoticeCard(
        text = text,
        modifier = modifier,
        icon = Icons.Filled.Warning,
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    )
}

@Composable
private fun TicketRow(
    ticket: PanelTicket,
    history: TicketHistory?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val needsReview = ticket.isLowConfidence && !ticket.edited
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (needsReview) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (needsReview) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TicketNumberText(number = ticket.number, style = DigitStyles.Medium)
                    if (needsReview || ticket.edited) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Badge(
                            text = if (needsReview) PanelStrings.BADGE_REVIEW else PanelStrings.BADGE_EDITED,
                            warning = needsReview,
                        )
                    }
                }
                if (history != null && history.drawCount > 0) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = PanelStrings.historyCaption(history.drawCount),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        text = PanelStrings.historyCounts(
                            number = ticket.number,
                            last2 = history.last2Count,
                            back3 = history.back3Count,
                            front3 = history.front3Count,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.action_edit),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                )
            }
        }
    }
}

@Composable
private fun Badge(text: String, warning: Boolean) {
    val background = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
    val foreground = if (warning) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondary
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = foreground,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun HistoryStatusCard(
    state: PanelUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier, title = PanelStrings.HISTORY_TITLE) {
        val error = state.historyError
        when {
            state.historyLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = PanelStrings.historyLoading(state.historyLoaded, state.historyTotal),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            state.historyDrawCount > 0 -> Text(
                text = PanelStrings.historyReady(state.historyDrawCount),
                style = MaterialTheme.typography.bodyMedium,
            )

            error != null -> {
                Text(text = PanelStrings.HISTORY_UNAVAILABLE, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = errorMessage(error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onRetry) {
                    Text(text = stringResource(R.string.action_retry))
                }
            }

            else -> Text(
                text = PanelStrings.historyLoading(0, 0),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        StatsDisclaimer()
    }
}

@Composable
private fun OddsCard(odds: OddsSummary?, modifier: Modifier = Modifier) {
    SectionCard(modifier = modifier, title = PanelStrings.ODDS_TITLE) {
        if (odds == null) {
            Text(text = PanelStrings.ODDS_UNAVAILABLE, style = MaterialTheme.typography.bodyMedium)
            return@SectionCard
        }
        Text(text = PanelStrings.ODDS_SAME_FOR_ALL, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(10.dp))
        LabeledValue(label = PanelStrings.ODDS_ANY, value = PanelStrings.anyPrize(odds.anyPrizeProbability))
        Spacer(modifier = Modifier.height(6.dp))
        LabeledValue(
            label = PanelStrings.ODDS_EXPECTED,
            value = PanelStrings.expected(odds.expectedValueBaht, odds.ticketPriceBaht, odds.returnRatio),
        )
        Text(
            text = PanelStrings.ODDS_EXPECTED_NOTE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = PanelStrings.ODDS_PER_TIER, style = MaterialTheme.typography.titleSmall)
        for (tier in odds.tiers) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = tier.tier.labelTh, style = MaterialTheme.typography.bodyMedium)
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = Formats.oneIn(tier.probability),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = Formats.baht(tier.tier.amountBaht),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SetCard(
    state: PanelUiState,
    onKChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier, title = PanelStrings.SET_TITLE) {
        if (state.tickets.size < 2) {
            Text(text = PanelStrings.SET_NEED_TWO, style = MaterialTheme.typography.bodyMedium)
            return@SectionCard
        }
        val analysis = state.currentAnalysis
        if (analysis == null) {
            if (state.analysisRunning) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Text(text = PanelStrings.SET_UNAVAILABLE, style = MaterialTheme.typography.bodyMedium)
            }
            return@SectionCard
        }
        val rec = analysis.recommendation
        val maxK = state.maxK

        Text(text = stringResource(R.string.honesty_set_explainer), style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = PanelStrings.setCount(state.k, rec.costBaht),
            style = MaterialTheme.typography.titleSmall,
        )
        if (maxK >= 2) {
            Slider(
                value = state.k.toFloat(),
                onValueChange = { value -> onKChange(value.roundToInt()) },
                valueRange = 1f..maxK.toFloat(),
                steps = (maxK - 2).coerceAtLeast(0),
            )
        }

        if (state.k <= 1 || rec.best.size <= 1) {
            // HONESTY: with a single ticket there is nothing to optimise, so no ticket is singled out.
            Text(text = PanelStrings.SET_ONE_TICKET, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            LabeledValue(label = PanelStrings.SET_P_ANY, value = Formats.percent(rec.bestProbability, 3))
        } else {
            SetBlock(
                title = PanelStrings.setBest(rec.exhaustive),
                numbers = rec.best,
                probability = rec.bestProbability,
                breakdown = analysis.bestBreakdown,
                chipColor = MaterialTheme.colorScheme.secondaryContainer,
                chipContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(modifier = Modifier.height(12.dp))
            SetBlock(
                title = PanelStrings.setWorst(rec.exhaustive),
                numbers = rec.worst,
                probability = rec.worstProbability,
                breakdown = analysis.worstBreakdown,
                chipColor = MaterialTheme.colorScheme.surfaceVariant,
                chipContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = PanelStrings.difference(rec.bestProbability, rec.worstProbability, rec.exhaustive),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (!rec.exhaustive) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = PanelStrings.SET_HEURISTIC_NOTE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        LabeledValue(
            label = PanelStrings.SET_EXPECTED,
            value = PanelStrings.setExpected(rec.expectedValueBaht, rec.costBaht),
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = PanelStrings.SET_WHY_TITLE, style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = PanelStrings.SET_WHY, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = PanelStrings.SET_EV_SAME, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SetBlock(
    title: String,
    numbers: List<String>,
    probability: Double,
    breakdown: CoverageBreakdown?,
    chipColor: Color,
    chipContentColor: Color,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(6.dp))
        for (rowNumbers in numbers.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (number in rowNumbers) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(chipColor)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        TicketNumberText(number = number, style = DigitStyles.Small, color = chipContentColor)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
        LabeledValue(label = PanelStrings.SET_P_ANY, value = Formats.percent(probability, 3))
        if (breakdown != null) {
            Text(
                text = PanelStrings.coverage(
                    last2 = breakdown.distinctLast2,
                    back3 = breakdown.distinctBack3,
                    front3 = breakdown.distinctFront3,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NumberDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onSubmit: (String) -> NumberProblem?,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var problem by remember { mutableStateOf<NumberProblem?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    text = toAsciiDigits(input).take(6)
                    problem = null
                },
                label = { Text(text = PanelStrings.DIALOG_LABEL) },
                singleLine = true,
                textStyle = DigitStyles.Medium,
                isError = problem != null,
                supportingText = {
                    val message = when (problem) {
                        NumberProblem.NOT_SIX_DIGITS -> PanelStrings.DIALOG_ERROR_LENGTH
                        NumberProblem.DUPLICATE -> PanelStrings.DIALOG_ERROR_DUPLICATE
                        null -> text.length.toString() + "/6"
                    }
                    Text(text = message)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val result = onSubmit(text)
                    if (result == null) {
                        onDismiss()
                    } else {
                        problem = result
                    }
                },
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
