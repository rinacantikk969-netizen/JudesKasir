package com.example.kasir.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.ChangeBreakdownHelper
import java.text.NumberFormat
import java.util.Locale

private enum class CalcField { TOTAL, CASH }

private const val MAX_AMOUNT = 99_999_999L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeCalculatorSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    var activeField by remember { mutableStateOf(CalcField.TOTAL) }
    var totalAmount by remember { mutableLongStateOf(0L) }
    var cashReceived by remember { mutableLongStateOf(0L) }

    val diff = cashReceived - totalAmount
    val formatter = remember {
        NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    }
    fun formatRp(amount: Long): String = "Rp${formatter.format(amount)}"

    fun appendDigits(digits: String) {
        val current = if (activeField == CalcField.TOTAL) totalAmount else cashReceived
        val candidateText = if (current == 0L) digits else "${current}$digits"
        val parsed = candidateText.toLongOrNull() ?: return
        val clamped = parsed.coerceAtMost(MAX_AMOUNT)
        if (activeField == CalcField.TOTAL) {
            totalAmount = clamped
        } else {
            cashReceived = clamped
        }
    }

    fun backspace() {
        val current = if (activeField == CalcField.TOTAL) totalAmount else cashReceived
        val next = current / 10L
        if (activeField == CalcField.TOTAL) {
            totalAmount = next
        } else {
            cashReceived = next
        }
    }

    fun clearActive() {
        if (activeField == CalcField.TOTAL) {
            totalAmount = 0L
        } else {
            cashReceived = 0L
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Calculate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.calc_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.calc_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("calc_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.dialog_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Input fields row: Total & Uang Diterima
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AmountFieldCard(
                    label = stringResource(R.string.calc_total_label),
                    formattedValue = formatRp(totalAmount),
                    active = activeField == CalcField.TOTAL,
                    onClick = { activeField = CalcField.TOTAL },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_field_total")
                )
                AmountFieldCard(
                    label = stringResource(R.string.calc_cash_label),
                    formattedValue = formatRp(cashReceived),
                    active = activeField == CalcField.CASH,
                    onClick = { activeField = CalcField.CASH },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calc_field_cash")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live change / shortage result card
            val (resultBg, resultFg, resultLabel, resultAmount) = when {
                totalAmount == 0L && cashReceived == 0L -> ResultBannerStyle(
                    bg = MaterialTheme.colorScheme.surfaceContainerLow,
                    fg = MaterialTheme.colorScheme.onSurfaceVariant,
                    label = stringResource(R.string.calc_change_label),
                    amount = formatRp(0L)
                )
                diff == 0L -> ResultBannerStyle(
                    bg = MaterialTheme.colorScheme.tertiaryContainer,
                    fg = MaterialTheme.colorScheme.onTertiaryContainer,
                    label = stringResource(R.string.calc_exact_label),
                    amount = formatRp(0L)
                )
                diff > 0L -> ResultBannerStyle(
                    bg = MaterialTheme.colorScheme.tertiaryContainer,
                    fg = MaterialTheme.colorScheme.onTertiaryContainer,
                    label = stringResource(R.string.calc_change_label),
                    amount = formatRp(diff)
                )
                else -> ResultBannerStyle(
                    bg = MaterialTheme.colorScheme.primaryContainer,
                    fg = MaterialTheme.colorScheme.onPrimaryContainer,
                    label = stringResource(R.string.calc_short_label),
                    amount = formatRp(-diff)
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_result_card"),
                shape = RoundedCornerShape(16.dp),
                color = resultBg
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (diff >= 0L && totalAmount > 0L) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = resultFg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = resultLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = resultFg
                            )
                        }
                        Text(
                            text = resultAmount,
                            style = MaterialTheme.typography.headlineMedium,
                            color = resultFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (diff > 0L) {
                        val breakdown = remember(diff) {
                            ChangeBreakdownHelper.formatCompact(ChangeBreakdownHelper.breakdown(diff))
                        }
                        if (breakdown.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${stringResource(R.string.calc_breakdown_label)} $breakdown",
                                style = MaterialTheme.typography.labelMedium,
                                color = resultFg.copy(alpha = 0.88f),
                                modifier = Modifier.testTag("calc_breakdown_text")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Rupiah cash buttons
            val quickNominals = listOf(10_000L, 20_000L, 50_000L, 100_000L, 150_000L, 200_000L)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickNominalChip(
                    label = stringResource(R.string.calc_exact_chip),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        cashReceived = totalAmount
                        activeField = CalcField.CASH
                    },
                    testTag = "calc_quick_exact"
                )
                quickNominals.forEach { nominal ->
                    QuickNominalChip(
                        label = "${nominal / 1_000}rb",
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            cashReceived = nominal
                            activeField = CalcField.CASH
                        },
                        testTag = "calc_quick_${nominal}"
                    )
                }
                QuickNominalChip(
                    label = stringResource(R.string.calc_reset_all),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        totalAmount = 0L
                        cashReceived = 0L
                        activeField = CalcField.TOTAL
                    },
                    isReset = true,
                    testTag = "calc_reset_all"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Numeric keypad with fast "000" key for Rupiah
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("000", "0", "DEL")
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { key ->
                            val isDel = key == "DEL"
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isDel) backspace() else appendDigits(key)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isDel) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag(if (isDel) "calc_key_del" else "calc_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isDel) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                            contentDescription = stringResource(R.string.cd_backspace),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Surface(
                    onClick = { clearActive() },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("calc_clear_active")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (activeField == CalcField.TOTAL) {
                                stringResource(R.string.calc_clear_total)
                            } else {
                                stringResource(R.string.calc_clear_cash)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private data class ResultBannerStyle(
    val bg: Color,
    val fg: Color,
    val label: String,
    val amount: String
)

@Composable
private fun AmountFieldCard(
    label: String,
    formattedValue: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (active) 2.dp else 1.dp,
                color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formattedValue,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickNominalChip(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    isReset: Boolean = false
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isReset) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.secondaryContainer
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isReset) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1
        )
    }
}
