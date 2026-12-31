package com.example.kasir.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.BluetoothPrinterScorer
import com.example.kasir.DiscoveredPrinter
import com.example.kasir.SignalStrength

@Composable
fun NearbyBluetoothSection(
    isScanning: Boolean,
    hasScanned: Boolean,
    discoveredPrinters: List<DiscoveredPrinter>,
    scanPermissionRequired: Boolean,
    bondingAddress: String?,
    selectedPrinterAddress: String?,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairAndSelect: (DiscoveredPrinter) -> Unit
) {
    // Only show devices not already selected as the active paired printer
    val likelyCount = remember(discoveredPrinters) {
        discoveredPrinters.count { it.isLikelyPrinter }
    }
    var showAllDevices by remember { mutableStateOf(false) }

    val displayedDevices = remember(discoveredPrinters, showAllDevices, likelyCount) {
        if (showAllDevices || likelyCount == 0) {
            discoveredPrinters
        } else {
            discoveredPrinters.filter { it.isLikelyPrinter }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Primary scan / stop trigger button
        OutlinedButton(
            onClick = {
                if (isScanning) onStopScan() else onStartScan()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(if (isScanning) "printer_stop_scan_button" else "printer_scan_nearby_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (isScanning) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.printer_stop_scan),
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (scanPermissionRequired) R.string.printer_grant_scan_permission
                        else R.string.printer_scan_nearby
                    )
                )
            }
        }

        AnimatedVisibility(visible = isScanning) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.printer_scanning_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (hasScanned || discoveredPrinters.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.printer_nearby_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (likelyCount in 1 until discoveredPrinters.size) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !showAllDevices,
                        onClick = { showAllDevices = false },
                        label = {
                            Text(
                                text = stringResource(R.string.printer_toggle_only_printers, likelyCount),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("nearby_filter_printers_only")
                    )
                    FilterChip(
                        selected = showAllDevices,
                        onClick = { showAllDevices = true },
                        label = {
                            Text(
                                text = stringResource(R.string.printer_toggle_show_all, discoveredPrinters.size),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("nearby_filter_all")
                    )
                }
            }

            if (discoveredPrinters.isEmpty() && !isScanning) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.printer_nearby_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else if (displayedDevices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.printer_nearby_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayedDevices.forEach { device ->
                        val isBonding = device.isBonding ||
                            bondingAddress?.equals(device.address, ignoreCase = true) == true
                        val isSelected = selectedPrinterAddress?.equals(device.address, ignoreCase = true) == true
                        DiscoveredPrinterRow(
                            printer = device,
                            isBonding = isBonding,
                            isSelected = isSelected,
                            onClick = { if (!isBonding) onPairAndSelect(device) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredPrinterRow(
    printer: DiscoveredPrinter,
    isBonding: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val signal = BluetoothPrinterScorer.classifySignal(printer.rssi)
    val signalText = when (signal) {
        SignalStrength.STRONG -> stringResource(R.string.printer_signal_strong)
        SignalStrength.MEDIUM -> stringResource(R.string.printer_signal_medium)
        SignalStrength.WEAK -> stringResource(R.string.printer_signal_weak)
        SignalStrength.UNKNOWN -> ""
    }
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        printer.isLikelyPrinter -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (isSelected || printer.isLikelyPrinter) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(enabled = !isBonding, onClick = onClick)
            .testTag("discovered_printer_${printer.address}"),
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            printer.isLikelyPrinter -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            printer.isLikelyPrinter -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (printer.isLikelyPrinter) Icons.Outlined.Print
                    else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (isSelected || printer.isLikelyPrinter) Color.White
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = printer.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (printer.isLikelyPrinter) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.printer_badge_likely),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = printer.address,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (signalText.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.SignalCellularAlt,
                            contentDescription = null,
                            tint = when (signal) {
                                SignalStrength.STRONG -> MaterialTheme.colorScheme.tertiary
                                SignalStrength.MEDIUM -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = signalText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            when {
                isBonding -> {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                isSelected -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.printer_selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                else -> {
                    Text(
                        text = stringResource(
                            if (printer.isBonded) R.string.printer_action_select
                            else R.string.printer_action_pair
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
