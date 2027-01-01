package com.example.kasir.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.local.PaymentMethod

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickVariantDialog(
    item: CloudMenuItem,
    onAdd: (note: String, qty: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val showSpicy = remember(item.category) { QuickVariantCatalog.isSpicyCategory(item.category) }
    var selectedSpicy by remember(item.id) { mutableStateOf<String?>(null) }
    var selectedChips by remember(item.id) { mutableStateOf(setOf<String>()) }
    var customNote by remember(item.id) { mutableStateOf("") }
    var qty by remember(item.id) { mutableIntStateOf(1) }

    val combinedNote = remember(selectedSpicy, selectedChips, customNote) {
        QuickVariantCatalog.combineNote(selectedSpicy, selectedChips, customNote)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = CloudPosViewModel.formatRupiah(item.price),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.variant_qty_label), style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (qty > 1) qty-- }) {
                            Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_decrease_qty))
                        }
                        Text(
                            text = qty.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { if (qty < 99) qty++ }) {
                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_increase_qty))
                        }
                    }
                }

                if (showSpicy) {
                    Text(stringResource(R.string.variant_spicy_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickVariantCatalog.SPICY_LEVELS.forEach { level ->
                            FilterChip(
                                selected = selectedSpicy == level,
                                onClick = { selectedSpicy = if (selectedSpicy == level) null else level },
                                label = { Text(level) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Text(stringResource(R.string.variant_fav_notes_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickVariantCatalog.FAVORITE_NOTES.forEach { chip ->
                        val active = chip in selectedChips
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedChips = if (active) selectedChips - chip else selectedChips + chip
                            },
                            label = { Text(chip) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it.take(80) },
                    label = { Text(stringResource(R.string.pos_item_note_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(combinedNote, qty) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("variant_add_button")
            ) {
                Text(stringResource(R.string.variant_add_btn, qty))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettleBillDialog(
    order: CloudOrder,
    hasActivePrinter: Boolean,
    onConfirm: (paymentMethod: PaymentMethod, paidAmount: Long, printReceipt: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var method by remember(order.id) { mutableStateOf(PaymentMethod.TUNAI) }
    var paidInput by remember(order.id) { mutableStateOf("") }
    val paidNumeric = paidInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val diff = paidNumeric - order.totalAmount
    val canPay = method != PaymentMethod.TUNAI || paidNumeric == 0L || paidNumeric >= order.totalAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.settle_bill_title, order.orderCode),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = CloudPosViewModel.formatRupiah(order.totalAmount),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = {
                                method = m
                                if (m != PaymentMethod.TUNAI) paidInput = ""
                            },
                            label = { Text(m.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                if (method == PaymentMethod.TUNAI) {
                    OutlinedTextField(
                        value = paidInput,
                        onValueChange = { raw -> paidInput = raw.filter { it.isDigit() }.take(10) },
                        label = { Text(stringResource(R.string.pos_paid_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { paidInput = order.totalAmount.toString() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.pos_exact_cash))
                        }
                        listOf(20_000L to "20rb", 50_000L to "50rb", 100_000L to "100rb").forEach { (amt, lbl) ->
                            OutlinedButton(
                                onClick = { paidInput = amt.toString() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(lbl)
                            }
                        }
                    }
                    if (paidNumeric > 0L) {
                        Text(
                            text = if (diff >= 0L) {
                                "${stringResource(R.string.pos_change_label)}: ${CloudPosViewModel.formatRupiah(diff)}"
                            } else {
                                "${stringResource(R.string.pos_short_label)}: ${CloudPosViewModel.formatRupiah(-diff)}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (diff >= 0L) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasActivePrinter) {
                    OutlinedButton(
                        onClick = {
                            val paid = if (method == PaymentMethod.TUNAI) {
                                if (paidNumeric > 0L) paidNumeric else order.totalAmount
                            } else order.totalAmount
                            onConfirm(method, paid, true)
                        },
                        enabled = canPay,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.settle_pay_print))
                    }
                }
                Button(
                    onClick = {
                        val paid = if (method == PaymentMethod.TUNAI) {
                            if (paidNumeric > 0L) paidNumeric else order.totalAmount
                        } else order.totalAmount
                        onConfirm(method, paid, false)
                    },
                    enabled = canPay,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settle_confirm_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.settle_pay_btn))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
