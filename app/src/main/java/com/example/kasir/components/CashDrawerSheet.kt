package com.example.kasir.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.CashDrawerReconciler
import com.example.kasir.DrawerHistoryEntry
import kotlin.math.abs
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RUPIAH_DENOMINATIONS = listOf(
    100_000L, 50_000L, 20_000L, 10_000L, 5_000L, 2_000L, 1_000L, 500L
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashDrawerSheet(
    shiftLabel: String,
    activeCashierName: String,
    outletName: String = "",
    pettyCashTodayTotal: Long,
    defaultModalAmount: Long,
    hasSelectedPrinter: Boolean,
    historyEntries: List<DrawerHistoryEntry>,
    onSaveDefaultModal: (Long) -> Unit,
    onCopySummary: (String) -> Unit,
    onShareWhatsApp: (String) -> Unit,
    onPrintSummary: (String) -> Unit,
    onSaveHistory: (
        totalCash: Long,
        modalAmount: Long,
        netCash: Long,
        summary: String,
        expectedCash: Long?,
        variance: Long?,
        qrisTotal: Long,
        transferTotal: Long
    ) -> Unit,
    onDeleteHistory: (entryId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    val counts = remember { mutableStateMapOf<Long, Int>() }
    var modalInput by remember {
        mutableStateOf(if (defaultModalAmount > 0L) defaultModalAmount.toString() else "")
    }
    var expectedInput by remember { mutableStateOf("") }
    var qrisInput by remember { mutableStateOf("") }
    var transferInput by remember { mutableStateOf("") }
    var showHistoryTab by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<DrawerHistoryEntry?>(null) }

    val formatter = remember {
        NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    }
    fun formatRp(amount: Long): String = "Rp${formatter.format(amount)}"

    val totalCash = RUPIAH_DENOMINATIONS.sumOf { denom ->
        denom * (counts[denom] ?: 0)
    }
    val modalAmount = modalInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val qrisTotal = qrisInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val transferTotal = transferInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val nonCashTotal = qrisTotal + transferTotal
    val expectedCash = expectedInput.filter { it.isDigit() }.takeIf { it.isNotEmpty() }?.toLongOrNull()
    val reconciliation = CashDrawerReconciler.calculate(
        totalCash = totalCash,
        modalAmount = modalAmount,
        pettyCashToday = pettyCashTodayTotal,
        expectedCash = expectedCash
    )
    val netCash = reconciliation.netCash
    val variance = reconciliation.variance

    fun buildSummaryText(): String {
        val now = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID"))
            .format(Date())
        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES - REKAP LACI")
        if (outletName.isNotBlank()) {
            sb.appendLine("Outlet: ${outletName.trim()}")
        }
        sb.appendLine("$shiftLabel | $now")
        if (activeCashierName.isNotBlank()) {
            sb.appendLine("Kasir: ${activeCashierName.trim()}")
        }
        sb.appendLine("--------------------------------")
        RUPIAH_DENOMINATIONS.forEach { denom ->
            val qty = counts[denom] ?: 0
            if (qty > 0) {
                val sub = denom * qty
                sb.appendLine("${formatRp(denom)} x $qty = ${formatRp(sub)}")
            }
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("Total Laci : ${formatRp(totalCash)}")
        if (modalAmount > 0L) {
            sb.appendLine("Kas Modal  : ${formatRp(modalAmount)}")
            sb.appendLine("Setoran    : ${formatRp(netCash)}")
        }
        if (qrisTotal > 0L) {
            sb.appendLine("Total QRIS : ${formatRp(qrisTotal)}")
        }
        if (transferTotal > 0L) {
            sb.appendLine("Transfer   : ${formatRp(transferTotal)}")
        }
        if (pettyCashTodayTotal > 0L) {
            sb.appendLine("Kas Keluar : ${formatRp(pettyCashTodayTotal)}")
            sb.appendLine("Total+Klr  : ${formatRp(reconciliation.accountableCash)}")
        }
        if (expectedCash != null && variance != null) {
            sb.appendLine("Kas Sistem : ${formatRp(expectedCash)}")
            sb.appendLine("Selisih    : ${CashDrawerReconciler.formatVarianceSummary(variance)}")
        }
        return sb.toString().trim()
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
                .padding(bottom = 26.dp)
        ) {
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
                        imageVector = Icons.Rounded.Payments,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.drawer_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.drawer_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("drawer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.dialog_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mode filter tabs: Hitung / Riwayat (7 hari)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = !showHistoryTab,
                    onClick = { showHistoryTab = false },
                    label = { Text(stringResource(R.string.drawer_tab_count)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("drawer_tab_count")
                )
                FilterChip(
                    selected = showHistoryTab,
                    onClick = { showHistoryTab = true },
                    label = {
                        Text(
                            text = stringResource(R.string.drawer_tab_history, historyEntries.size),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("drawer_tab_history")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!showHistoryTab) {
                // Live Total & Net Cash summary card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_summary_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        if (activeCashierName.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.drawer_cashier_prefix, activeCashierName),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.drawer_total_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = formatRp(totalCash),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (modalAmount > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.drawer_net_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = formatRp(netCash),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (netCash >= 0L) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        if (pettyCashTodayTotal > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.drawer_petty_today_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = formatRp(pettyCashTodayTotal),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        if (modalAmount > 0L) R.string.drawer_accountable_label
                                        else R.string.drawer_gross_label
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = formatRp(reconciliation.accountableCash),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        if (nonCashTotal > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.drawer_non_cash_total),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = formatRp(nonCashTotal),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag("drawer_non_cash_value")
                                )
                            }
                        }
                        if (variance != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val isShort = reconciliation.isShortage
                            val badgeBg = if (isShort) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            }
                            val badgeFg = if (isShort) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                            val varianceText = when {
                                variance == 0L -> stringResource(R.string.drawer_variance_exact)
                                variance > 0L -> stringResource(R.string.drawer_variance_over, formatRp(variance))
                                else -> stringResource(R.string.drawer_variance_short, formatRp(abs(variance)))
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = badgeBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drawer_variance_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.drawer_variance_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = badgeFg
                                    )
                                    Text(
                                        text = varianceText,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = badgeFg,
                                        modifier = Modifier.testTag("drawer_variance_value")
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = modalInput,
                        onValueChange = { raw ->
                            modalInput = raw.filter { it.isDigit() }.take(9)
                        },
                        label = { Text(stringResource(R.string.drawer_modal_label)) },
                        supportingText = if (modalAmount > 0L && modalAmount == defaultModalAmount) {
                            { Text(stringResource(R.string.drawer_modal_saved_badge)) }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_modal_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        if (modalAmount != defaultModalAmount) {
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSaveDefaultModal(modalAmount)
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("drawer_save_modal_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.drawer_save_modal_action))
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    counts.clear()
                                    expectedInput = ""
                                    qrisInput = ""
                                    transferInput = ""
                                    modalInput = if (defaultModalAmount > 0L) defaultModalAmount.toString() else ""
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("drawer_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.drawer_reset))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = expectedInput,
                        onValueChange = { raw ->
                            expectedInput = raw.filter { it.isDigit() }.take(10)
                        },
                        label = { Text(stringResource(R.string.drawer_expected_label)) },
                        placeholder = { Text(stringResource(R.string.drawer_expected_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_expected_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (modalAmount != defaultModalAmount) {
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                counts.clear()
                                expectedInput = ""
                                qrisInput = ""
                                transferInput = ""
                                modalInput = if (defaultModalAmount > 0L) defaultModalAmount.toString() else ""
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("drawer_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.drawer_reset))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Separate optional QRIS and Transfer inputs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = qrisInput,
                        onValueChange = { raw -> qrisInput = raw.filter { it.isDigit() }.take(10) },
                        label = { Text(stringResource(R.string.drawer_qris_label)) },
                        placeholder = { Text(stringResource(R.string.drawer_non_cash_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_qris_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = transferInput,
                        onValueChange = { raw -> transferInput = raw.filter { it.isDigit() }.take(10) },
                        label = { Text(stringResource(R.string.drawer_transfer_label)) },
                        placeholder = { Text(stringResource(R.string.drawer_non_cash_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_transfer_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Denomination stepper rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RUPIAH_DENOMINATIONS.forEach { denom ->
                        val qty = counts[denom] ?: 0
                        val subtotal = denom * qty

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (qty > 0) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = formatRp(denom),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (qty > 0) formatRp(subtotal)
                                        else stringResource(R.string.drawer_count_unit, 0),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (qty > 0) MaterialTheme.colorScheme.tertiary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (qty > 0) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            counts[denom] = qty - 1
                                        }
                                    },
                                    enabled = qty > 0,
                                    modifier = Modifier.testTag("drawer_minus_$denom")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = stringResource(R.string.drawer_qty_minus),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Text(
                                    text = qty.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )

                                IconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        counts[denom] = (qty + 1).coerceAtMost(999)
                                    },
                                    modifier = Modifier.testTag("drawer_plus_$denom")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.drawer_qty_plus),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Row 1: Save to 7-day history + Share to WhatsApp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSaveHistory(
                                totalCash,
                                modalAmount,
                                netCash,
                                buildSummaryText(),
                                expectedCash,
                                variance,
                                qrisTotal,
                                transferTotal
                            )
                        },
                        enabled = totalCash > 0L,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("drawer_save_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.drawer_save_history),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShareWhatsApp(buildSummaryText())
                        },
                        enabled = totalCash > 0L,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("drawer_whatsapp_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.drawer_whatsapp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Row 2: Copy + Print thermal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCopySummary(buildSummaryText())
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("drawer_copy_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.drawer_copy),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrintSummary(buildSummaryText())
                        },
                        enabled = hasSelectedPrinter && totalCash > 0L,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("drawer_print_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.drawer_print),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                // 7-day history list
                if (historyEntries.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.drawer_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(20.dp)
                                .testTag("drawer_history_empty")
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        historyEntries.forEach { entry ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drawer_history_card_${entry.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.dateTimeLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = entry.shiftLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = formatRp(entry.totalCash),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                    }
                                    if (entry.modalAmount > 0L) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Modal ${formatRp(entry.modalAmount)} · Setoran ${formatRp(entry.netCash)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (entry.qrisTotal > 0L || entry.transferTotal > 0L) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val parts = buildList {
                                            if (entry.qrisTotal > 0L) add("QRIS ${formatRp(entry.qrisTotal)}")
                                            if (entry.transferTotal > 0L) add("Transfer ${formatRp(entry.transferTotal)}")
                                        }
                                        Text(
                                            text = parts.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (entry.variance != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val isShort = entry.variance < 0L
                                        val statusText = when {
                                            entry.variance == 0L -> stringResource(R.string.drawer_variance_exact)
                                            entry.variance > 0L -> stringResource(
                                                R.string.drawer_variance_over,
                                                formatRp(entry.variance)
                                            )
                                            else -> stringResource(
                                                R.string.drawer_variance_short,
                                                formatRp(abs(entry.variance))
                                            )
                                        }
                                        val prefix = entry.expectedCash?.let {
                                            stringResource(R.string.drawer_history_expected, formatRp(it)) + " · "
                                        }.orEmpty()
                                        Text(
                                            text = "${prefix}Selisih: $statusText",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = if (isShort) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onCopySummary(entry.summaryText)
                                            },
                                            modifier = Modifier.testTag("drawer_history_copy_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.drawer_copy),
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onShareWhatsApp(entry.summaryText)
                                            },
                                            modifier = Modifier.testTag("drawer_history_wa_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = stringResource(R.string.drawer_whatsapp),
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPrintSummary(entry.summaryText)
                                            },
                                            enabled = hasSelectedPrinter,
                                            modifier = Modifier.testTag("drawer_history_print_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Print,
                                                contentDescription = stringResource(R.string.drawer_print),
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pendingDeleteEntry = entry
                                            },
                                            modifier = Modifier.testTag("drawer_history_delete_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.drawer_delete_entry),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteEntry?.let { entry ->
        KasirConfirmDialog(
            title = stringResource(R.string.confirm_delete_drawer_title),
            message = stringResource(
                R.string.confirm_delete_drawer_msg,
                "${entry.shiftLabel} (${entry.dateTimeLabel})"
            ),
            confirmLabel = stringResource(R.string.confirm_delete_button),
            onConfirm = {
                pendingDeleteEntry = null
                onDeleteHistory(entry.id)
            },
            onDismiss = { pendingDeleteEntry = null }
        )
    }
}
