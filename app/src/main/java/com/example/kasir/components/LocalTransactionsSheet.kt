package com.example.kasir.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.local.LocalMenuItemEntity
import com.example.kasir.local.LocalTransactionEntity
import com.example.kasir.local.OfflineReceiptFormatter
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.example.kasir.local.TransactionItemsCodec
import com.example.kasir.local.TransactionLineItem
import com.example.kasir.local.TransactionSyncStatus
import java.text.NumberFormat
import java.util.Locale

private enum class LocalTxFilter { TODAY, PENDING, ALL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalTransactionsSheet(
    todayDateIso: String,
    isOnline: Boolean,
    outletName: String,
    hasSelectedPrinter: Boolean,
    transactions: List<LocalTransactionEntity>,
    savedMenuItems: List<LocalMenuItemEntity>,
    onSaveTransaction: (
        orderType: OrderType,
        paymentMethod: PaymentMethod,
        items: List<TransactionLineItem>,
        totalAmount: Long,
        paidAmount: Long,
        note: String,
        printAfterSave: Boolean
    ) -> Unit,
    onToggleSyncStatus: (id: Long, currentlySynced: Boolean) -> Unit,
    onMarkAllPendingSynced: () -> Unit,
    onClearSynced: () -> Unit,
    onDeleteTransaction: (id: Long) -> Unit,
    onDeleteMenuItem: (id: Long) -> Unit,
    onPrintReceipt: (LocalTransactionEntity) -> Unit,
    onCopySummary: (String) -> Unit,
    onShareSummary: (String) -> Unit,
    onInvalidAmount: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nf = remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")) }
    fun rp(amount: Long): String = "Rp${nf.format(amount)}"

    var activeTab by remember { mutableIntStateOf(0) }
    var orderType by remember { mutableStateOf(OrderType.DINE_IN) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.TUNAI) }
    val lineItems = remember { mutableStateListOf<TransactionLineItem>() }
    var itemNameInput by remember { mutableStateOf("") }
    var itemPriceInput by remember { mutableStateOf("") }
    var directTotalInput by remember { mutableStateOf("") }
    var paidInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    var historyFilter by remember { mutableStateOf(LocalTxFilter.TODAY) }

    val itemsTotal = lineItems.sumOf { it.subtotal }
    val directTotal = directTotalInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val computedTotal = if (lineItems.isNotEmpty()) itemsTotal else directTotal
    val paidAmount = paidInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val changeAmount = if (paymentMethod == PaymentMethod.TUNAI && paidAmount >= computedTotal && computedTotal > 0L) {
        paidAmount - computedTotal
    } else {
        0L
    }

    val pendingCount = remember(transactions) {
        transactions.count { it.syncStatus == TransactionSyncStatus.PENDING_SYNC.name }
    }
    val syncedCount = remember(transactions) {
        transactions.count { it.syncStatus == TransactionSyncStatus.SYNCED.name }
    }
    val filteredTransactions = remember(transactions, historyFilter, todayDateIso) {
        when (historyFilter) {
            LocalTxFilter.TODAY -> transactions.filter { it.dateIso == todayDateIso }
            LocalTxFilter.PENDING -> transactions.filter {
                it.syncStatus == TransactionSyncStatus.PENDING_SYNC.name
            }
            LocalTxFilter.ALL -> transactions
        }
    }

    fun clearForm() {
        lineItems.clear()
        itemNameInput = ""
        itemPriceInput = ""
        directTotalInput = ""
        paidInput = ""
        noteInput = ""
    }

    fun submit(printNow: Boolean) {
        if (computedTotal <= 0L) {
            onInvalidAmount()
            return
        }
        onSaveTransaction(
            orderType,
            paymentMethod,
            lineItems.toList(),
            computedTotal,
            paidAmount,
            noteInput.trim(),
            printNow
        )
        clearForm()
        activeTab = 1
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (!isOnline) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (!isOnline) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = if (!isOnline) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.local_tx_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.local_tx_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("local_tx_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text(stringResource(R.string.local_tx_tab_new)) },
                    modifier = Modifier.testTag("local_tx_tab_new")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text(stringResource(R.string.local_tx_tab_history, transactions.size)) },
                    modifier = Modifier.testTag("local_tx_tab_history")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (activeTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.local_tx_order_type_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OrderType.entries.forEach { type ->
                            FilterChip(
                                selected = orderType == type,
                                onClick = { orderType = type },
                                label = { Text(type.label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.local_tx_payment_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PaymentMethod.entries.forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = { Text(method.label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    if (savedMenuItems.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.local_tx_quick_menu_label),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            savedMenuItems.forEach { menu ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        val idx = lineItems.indexOfFirst {
                                            it.name.equals(menu.name, ignoreCase = true) &&
                                                it.unitPrice == menu.unitPrice
                                        }
                                        if (idx >= 0) {
                                            val curr = lineItems[idx]
                                            lineItems[idx] = curr.copy(qty = curr.qty + 1)
                                        } else {
                                            lineItems.add(
                                                TransactionLineItem(
                                                    name = menu.name,
                                                    qty = 1,
                                                    unitPrice = menu.unitPrice
                                                )
                                            )
                                        }
                                    },
                                    label = { Text("${menu.name} · ${rp(menu.unitPrice)}") },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { onDeleteMenuItem(menu.id) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.cd_delete_saved_menu),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    // Add custom menu line item
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = itemNameInput,
                                onValueChange = { itemNameInput = it },
                                label = { Text(stringResource(R.string.local_tx_item_name_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("local_tx_item_name_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = itemPriceInput,
                                    onValueChange = { v -> itemPriceInput = v.filter { it.isDigit() } },
                                    label = { Text(stringResource(R.string.local_tx_item_price_label)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("local_tx_item_price_input")
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val cleanName = itemNameInput.trim()
                                        val price = itemPriceInput.toLongOrNull() ?: 0L
                                        if (cleanName.isNotEmpty() && price > 0L) {
                                            val idx = lineItems.indexOfFirst {
                                                it.name.equals(cleanName, ignoreCase = true) &&
                                                    it.unitPrice == price
                                            }
                                            if (idx >= 0) {
                                                val curr = lineItems[idx]
                                                lineItems[idx] = curr.copy(qty = curr.qty + 1)
                                            } else {
                                                lineItems.add(
                                                    TransactionLineItem(
                                                        name = cleanName,
                                                        qty = 1,
                                                        unitPrice = price
                                                    )
                                                )
                                            }
                                            itemNameInput = ""
                                            itemPriceInput = ""
                                        }
                                    },
                                    enabled = itemNameInput.isNotBlank() && (itemPriceInput.toLongOrNull() ?: 0L) > 0L,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("local_tx_add_item_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.local_tx_add_item_btn))
                                }
                            }
                        }
                    }

                    if (lineItems.isEmpty()) {
                        Text(
                            text = stringResource(R.string.local_tx_empty_items),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = directTotalInput,
                            onValueChange = { v -> directTotalInput = v.filter { it.isDigit() } },
                            label = { Text(stringResource(R.string.local_tx_direct_total_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("local_tx_direct_total_input")
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            lineItems.forEachIndexed { idx, item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${rp(item.unitPrice)} · Subtotal ${rp(item.subtotal)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (item.qty > 1) {
                                                    lineItems[idx] = item.copy(qty = item.qty - 1)
                                                } else {
                                                    lineItems.removeAt(idx)
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Remove,
                                                contentDescription = stringResource(R.string.cd_decrease_qty),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = item.qty.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        IconButton(
                                            onClick = { lineItems[idx] = item.copy(qty = item.qty + 1) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = stringResource(R.string.cd_increase_qty),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(onClick = { lineItems.removeAt(idx) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_remove_item),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (paymentMethod == PaymentMethod.TUNAI && computedTotal > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = paidInput,
                                onValueChange = { v -> paidInput = v.filter { it.isDigit() } },
                                label = { Text(stringResource(R.string.local_tx_paid_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { paidInput = computedTotal.toString() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.local_tx_exact_cash_btn))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text(stringResource(R.string.local_tx_note_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.local_tx_total_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = rp(computedTotal),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (paymentMethod == PaymentMethod.TUNAI && changeAmount > 0L) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = stringResource(R.string.local_tx_change_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = rp(changeAmount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { submit(printNow = false) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("local_tx_save_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.local_tx_save_btn))
                        }
                        Button(
                            onClick = { submit(printNow = true) },
                            enabled = hasSelectedPrinter,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("local_tx_save_print_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Print,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.local_tx_save_print_btn))
                        }
                    }
                }
            } else {
                // History & Sync Queue Tab
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = historyFilter == LocalTxFilter.TODAY,
                            onClick = { historyFilter = LocalTxFilter.TODAY },
                            label = { Text(stringResource(R.string.local_tx_filter_today)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = historyFilter == LocalTxFilter.PENDING,
                            onClick = { historyFilter = LocalTxFilter.PENDING },
                            label = { Text(stringResource(R.string.local_tx_filter_pending, pendingCount)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = historyFilter == LocalTxFilter.ALL,
                            onClick = { historyFilter = LocalTxFilter.ALL },
                            label = { Text(stringResource(R.string.local_tx_filter_all)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }

                    // Summary bar
                    val filteredTotal = filteredTransactions.sumOf { it.totalAmount }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.local_tx_summary_count, filteredTransactions.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = rp(filteredTotal),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        val report = OfflineReceiptFormatter.formatBatchSummary(
                                            transactions = filteredTransactions,
                                            outletName = outletName
                                        )
                                        onCopySummary(report)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.local_tx_copy_rekap)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val report = OfflineReceiptFormatter.formatBatchSummary(
                                            transactions = filteredTransactions,
                                            outletName = outletName
                                        )
                                        onShareSummary(report)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = stringResource(R.string.local_tx_share_rekap)
                                    )
                                }
                            }
                        }
                    }

                    if (pendingCount > 0 || syncedCount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (pendingCount > 0) {
                                FilledTonalButton(
                                    onClick = onMarkAllPendingSynced,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.local_tx_mark_all_synced, pendingCount),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (syncedCount > 0) {
                                OutlinedButton(
                                    onClick = onClearSynced,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.local_tx_clear_synced))
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (filteredTransactions.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.local_tx_empty_history),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            filteredTransactions.forEach { tx ->
                                val isSynced = tx.syncStatus == TransactionSyncStatus.SYNCED.name
                                val items = remember(tx.itemsJson) { TransactionItemsCodec.decode(tx.itemsJson) }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("local_tx_card_${tx.orderCode}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${tx.orderCode} · ${tx.timeLabel}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "${OrderType.fromName(tx.orderType).label} · ${PaymentMethod.fromName(tx.paymentMethod).label}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSynced) {
                                                    MaterialTheme.colorScheme.tertiaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.errorContainer
                                                }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isSynced) {
                                                            Icons.Rounded.CheckCircle
                                                        } else {
                                                            Icons.Rounded.CloudQueue
                                                        },
                                                        contentDescription = null,
                                                        tint = if (isSynced) {
                                                            MaterialTheme.colorScheme.tertiary
                                                        } else {
                                                            MaterialTheme.colorScheme.error
                                                        },
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = if (isSynced) {
                                                            stringResource(R.string.local_tx_badge_synced)
                                                        } else {
                                                            stringResource(R.string.local_tx_badge_offline)
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isSynced) {
                                                            MaterialTheme.colorScheme.onTertiaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onErrorContainer
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (items.isNotEmpty()) {
                                            Text(
                                                text = items.joinToString(", ") { "${it.qty}× ${it.name}" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (tx.note.isNotBlank()) {
                                            Text(
                                                text = tx.note,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = rp(tx.totalAmount),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )

                                        HorizontalDivider()

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(
                                                onClick = { onToggleSyncStatus(tx.id, isSynced) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(
                                                    if (isSynced) {
                                                        stringResource(R.string.local_tx_mark_pending)
                                                    } else {
                                                        stringResource(R.string.local_tx_mark_synced)
                                                    }
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(
                                                    onClick = { onPrintReceipt(tx) },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Print,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(stringResource(R.string.local_tx_print_receipt))
                                                }
                                                IconButton(onClick = { onDeleteTransaction(tx.id) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = stringResource(R.string.cd_remove_item),
                                                        tint = MaterialTheme.colorScheme.error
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
        }
    }
}
