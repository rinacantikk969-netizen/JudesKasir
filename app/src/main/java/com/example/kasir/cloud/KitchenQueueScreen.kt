package com.example.kasir.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.local.PaymentMethod
import kotlinx.coroutines.delay

private enum class KitchenFilter {
    ACTIVE, UNPAID, PENDING, COOKING, READY, DONE, CANCELLED
}

@Composable
fun KitchenQueueScreen(
    orders: List<CloudOrder>,
    hasActivePrinter: Boolean,
    soundAlertEnabled: Boolean,
    autoPrintKitchenEnabled: Boolean,
    onToggleSoundAlert: () -> Unit,
    onToggleAutoPrintKitchen: () -> Unit,
    onAdvanceStatus: (CloudOrder) -> Unit,
    onCancelOrder: (CloudOrder) -> Unit,
    onSettleOrder: (order: CloudOrder, method: PaymentMethod, paid: Long, printReceipt: Boolean) -> Unit,
    onPrintKitchenTicket: (CloudOrder) -> Unit,
    onPrintCustomerReceipt: (CloudOrder) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(KitchenFilter.ACTIVE) }
    var orderToCancel by remember { mutableStateOf<CloudOrder?>(null) }
    var orderToSettle by remember { mutableStateOf<CloudOrder?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val activeCount = remember(orders) {
        orders.count {
            it.parsedStatus() in listOf(
                CloudOrderStatus.PENDING,
                CloudOrderStatus.COOKING,
                CloudOrderStatus.READY
            )
        }
    }
    val unpaidCount = remember(orders) {
        orders.count { it.isOpenBill() }
    }

    val filteredOrders = remember(orders, selectedFilter) {
        when (selectedFilter) {
            KitchenFilter.ACTIVE -> orders.filter {
                it.parsedStatus() in listOf(
                    CloudOrderStatus.PENDING,
                    CloudOrderStatus.COOKING,
                    CloudOrderStatus.READY
                )
            }
            KitchenFilter.UNPAID -> orders.filter { it.isOpenBill() }
            KitchenFilter.PENDING -> orders.filter { it.parsedStatus() == CloudOrderStatus.PENDING }
            KitchenFilter.COOKING -> orders.filter { it.parsedStatus() == CloudOrderStatus.COOKING }
            KitchenFilter.READY -> orders.filter { it.parsedStatus() == CloudOrderStatus.READY }
            KitchenFilter.DONE -> orders.filter { it.parsedStatus() == CloudOrderStatus.DONE }
            KitchenFilter.CANCELLED -> orders.filter { it.parsedStatus() == CloudOrderStatus.CANCELLED }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item("sound_toggle") {
                FilterChip(
                    selected = soundAlertEnabled,
                    onClick = onToggleSoundAlert,
                    leadingIcon = {
                        Icon(
                            imageVector = if (soundAlertEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.kitchen_sound_toggle)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("kitchen_sound_chip")
                )
            }
            item("autoprint_toggle") {
                FilterChip(
                    selected = autoPrintKitchenEnabled,
                    onClick = onToggleAutoPrintKitchen,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Print,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.kitchen_autoprint_toggle)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("kitchen_autoprint_chip")
                )
            }
            item("unpaid_chip") {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.UNPAID,
                    onClick = { selectedFilter = KitchenFilter.UNPAID },
                    label = { Text(stringResource(R.string.kitchen_filter_unpaid, unpaidCount)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("kitchen_filter_unpaid")
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.ACTIVE,
                    onClick = { selectedFilter = KitchenFilter.ACTIVE },
                    label = { Text(stringResource(R.string.kitchen_filter_active, activeCount)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.PENDING,
                    onClick = { selectedFilter = KitchenFilter.PENDING },
                    label = { Text(stringResource(R.string.kitchen_filter_pending)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.COOKING,
                    onClick = { selectedFilter = KitchenFilter.COOKING },
                    label = { Text(stringResource(R.string.kitchen_filter_cooking)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.READY,
                    onClick = { selectedFilter = KitchenFilter.READY },
                    label = { Text(stringResource(R.string.kitchen_filter_ready)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.DONE,
                    onClick = { selectedFilter = KitchenFilter.DONE },
                    label = { Text(stringResource(R.string.kitchen_filter_done)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == KitchenFilter.CANCELLED,
                    onClick = { selectedFilter = KitchenFilter.CANCELLED },
                    label = { Text(stringResource(R.string.kitchen_filter_cancelled)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        if (filteredOrders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Restaurant,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.kitchen_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredOrders, key = { it.id }) { order ->
                    KitchenOrderCard(
                        order = order,
                        nowMs = nowMs,
                        onAdvance = { onAdvanceStatus(order) },
                        onSettle = { orderToSettle = order },
                        onCancel = { orderToCancel = order },
                        onPrintTicket = { onPrintKitchenTicket(order) },
                        onPrintReceipt = { onPrintCustomerReceipt(order) }
                    )
                }
            }
        }
    }

    orderToCancel?.let { target ->
        AlertDialog(
            onDismissRequest = { orderToCancel = null },
            title = { Text(stringResource(R.string.kitchen_cancel_title)) },
            text = { Text(stringResource(R.string.kitchen_cancel_msg, target.orderCode)) },
            confirmButton = {
                Button(
                    onClick = {
                        orderToCancel = null
                        onCancelOrder(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.kitchen_action_cancel))
                }
            },
            dismissButton = {
                TextButton(onClick = { orderToCancel = null }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
    orderToSettle?.let { target ->
        SettleBillDialog(
            order = target,
            hasActivePrinter = hasActivePrinter,
            onConfirm = { method, paid, print ->
                orderToSettle = null
                onSettleOrder(target, method, paid, print)
            },
            onDismiss = { orderToSettle = null }
        )
    }
}

@Composable
private fun KitchenOrderCard(
    order: CloudOrder,
    nowMs: Long,
    onAdvance: () -> Unit,
    onSettle: () -> Unit,
    onCancel: () -> Unit,
    onPrintTicket: () -> Unit,
    onPrintReceipt: () -> Unit
) {
    val status = order.parsedStatus()
    val (badgeBg, badgeFg) = when (status) {
        CloudOrderStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        CloudOrderStatus.COOKING -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        CloudOrderStatus.READY -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        CloudOrderStatus.DONE -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
        CloudOrderStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    val nextActionLabel = when (status) {
        CloudOrderStatus.PENDING -> stringResource(R.string.kitchen_action_cook)
        CloudOrderStatus.COOKING -> stringResource(R.string.kitchen_action_ready)
        CloudOrderStatus.READY -> stringResource(R.string.kitchen_action_done)
        CloudOrderStatus.DONE, CloudOrderStatus.CANCELLED -> null
    }

    val isUnpaid = order.isOpenBill()
    val cleanNote = order.displayNote()
    val discountLabel = order.discountLabel()
    val showTimer = status in listOf(CloudOrderStatus.PENDING, CloudOrderStatus.COOKING, CloudOrderStatus.READY)
    val waitMinutes = if (showTimer) KitchenTimerHelper.elapsedMinutes(order, nowMs) else 0L
    val urgency = KitchenTimerHelper.urgencyFor(waitMinutes)
    val (timerBg, timerFg) = when (urgency) {
        KitchenUrgency.NORMAL -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        KitchenUrgency.WARNING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        KitchenUrgency.URGENT -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (showTimer && urgency == KitchenUrgency.URGENT) 1.5.dp else 1.dp,
            color = if (showTimer && urgency == KitchenUrgency.URGENT) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.orderCode,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val meta = buildList {
                        add(order.timeLabel)
                        add(order.parsedOrderType().label)
                        if (order.tableOrCustomer.isNotBlank()) add(order.tableOrCustomer)
                    }.joinToString(" · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (showTimer) {
                        Surface(shape = RoundedCornerShape(10.dp), color = timerBg) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = timerFg,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = KitchenTimerHelper.formatElapsed(waitMinutes),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = timerFg
                                )
                            }
                        }
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = badgeBg) {
                        Text(
                            text = status.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                order.parsedItems().forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.qty}× ${item.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (item.note.isNotBlank()) {
                                Text(
                                    text = "Catatan: ${item.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                if (cleanNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Catatan: $cleanNote",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isUnpaid) {
                            CloudPosViewModel.formatRupiah(order.totalAmount)
                        } else {
                            "${order.parsedPaymentMethod().label} · ${CloudPosViewModel.formatRupiah(order.totalAmount)}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isUnpaid) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = stringResource(R.string.pos_badge_open_bill),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (!discountLabel.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Diskon $discountLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPrintTicket,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.kitchen_action_ticket), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPrintReceipt,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.kitchen_action_receipt), maxLines = 1)
                }
                Spacer(modifier = Modifier.weight(1f))
                if (nextActionLabel != null) {
                    Button(
                        onClick = onAdvance,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("kitchen_advance_${order.id}")
                    ) {
                        Icon(
                            imageVector = when (status) {
                                CloudOrderStatus.PENDING -> Icons.Rounded.LocalFireDepartment
                                else -> Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(nextActionLabel, maxLines = 1)
                    }
                }
            }

            if (isUnpaid || (status != CloudOrderStatus.DONE && status != CloudOrderStatus.CANCELLED)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isUnpaid) {
                        Button(
                            onClick = onSettle,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("kitchen_settle_${order.id}")
                        ) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settle_pay_btn))
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    if (status != CloudOrderStatus.DONE && status != CloudOrderStatus.CANCELLED) {
                        TextButton(
                            onClick = onCancel,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.kitchen_action_cancel))
                        }
                    }
                }
            }
        }
    }
}
