package com.example.kasir.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.kasir.BluetoothLoadStatus
import com.example.kasir.DiscoveredPrinter
import com.example.kasir.PairedPrinter
import com.example.kasir.PaperWidth
import com.example.kasir.PrintDarkness
import com.example.kasir.PrinterConnectionMode
import com.example.kasir.UsbPrinterInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrinterSettingsSheet(
    printerMode: PrinterConnectionMode,
    bluetoothStatus: BluetoothLoadStatus,
    pairedPrinters: List<PairedPrinter>,
    isScanningBluetooth: Boolean,
    hasScannedBluetooth: Boolean,
    discoveredPrinters: List<DiscoveredPrinter>,
    bluetoothScanPermissionRequired: Boolean,
    bondingPrinterAddress: String?,
    selectedPrinterAddress: String?,
    usbPrinters: List<UsbPrinterInfo>,
    selectedUsbDeviceName: String?,
    paperWidth: PaperWidth,
    printDarkness: PrintDarkness,
    printFeedLines: Int,
    outletName: String,
    hasLastPrintedReceipt: Boolean,
    lastPrintedLabel: String,
    lastPrintedTime: String,
    isPrinting: Boolean,
    hasKioskPin: Boolean,
    onDismiss: () -> Unit,
    onSelectPrinterMode: (PrinterConnectionMode) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onStartBluetoothScan: () -> Unit,
    onStopBluetoothScan: () -> Unit,
    onPairAndSelectPrinter: (DiscoveredPrinter) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefreshPrinters: () -> Unit,
    onRefreshUsbPrinters: () -> Unit,
    onSelectPrinter: (PairedPrinter) -> Unit,
    onSelectUsbPrinter: (UsbPrinterInfo) -> Unit,
    onSelectPaperWidth: (PaperWidth) -> Unit,
    onSelectPrintDarkness: (PrintDarkness) -> Unit,
    onSelectPrintFeedLines: (Int) -> Unit,
    onSaveOutletName: (String) -> Unit,
    onReprintLastReceipt: () -> Unit,
    onTestPrint: () -> Unit,
    onPrintPageThermal: () -> Unit,
    onPrintSystemPdf: () -> Unit,
    onSetOrChangePin: () -> Unit,
    onClearPin: () -> Unit,
    onStartKioskMode: () -> Unit
) {
    val hasActivePrinter = when (printerMode) {
        PrinterConnectionMode.BLUETOOTH -> !selectedPrinterAddress.isNullOrBlank()
        PrinterConnectionMode.USB -> !selectedUsbDeviceName.isNullOrBlank()
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmClearPin by remember { mutableStateOf(false) }
    var outletInput by remember(outletName) { mutableStateOf(outletName) }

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
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.sheet_printer_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.sheet_printer_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Paper width selector
            Text(
                text = stringResource(R.string.printer_paper_width),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PaperWidth.entries.forEach { width ->
                    val selected = paperWidth == width
                    val label = if (width == PaperWidth.MM_58) {
                        stringResource(R.string.printer_width_58)
                    } else {
                        stringResource(R.string.printer_width_80)
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPaperWidth(width) },
                        label = { Text(label) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("paper_width_${width.mm}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Print darkness selector (Terang / Standar / Pekat)
            Text(
                text = stringResource(R.string.printer_darkness_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PrintDarkness.entries.forEach { level ->
                    val selected = printDarkness == level
                    val label = when (level) {
                        PrintDarkness.LIGHT -> stringResource(R.string.printer_darkness_light)
                        PrintDarkness.NORMAL -> stringResource(R.string.printer_darkness_normal)
                        PrintDarkness.BOLD -> stringResource(R.string.printer_darkness_bold)
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPrintDarkness(level) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("print_darkness_${level.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Paper end feed lines selector (2 / 4 / 6)
            Text(
                text = stringResource(R.string.printer_feed_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(2, 4, 6).forEach { lines ->
                    val selected = printFeedLines == lines
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPrintFeedLines(lines) },
                        label = {
                            Text(
                                text = stringResource(R.string.printer_feed_option, lines),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("print_feed_$lines")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Outlet / branch header shown on shift reports & test receipts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = outletInput,
                    onValueChange = { outletInput = it.take(40) },
                    label = { Text(stringResource(R.string.printer_outlet_label)) },
                    placeholder = { Text(stringResource(R.string.printer_outlet_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("printer_outlet_input")
                )
                FilledTonalButton(
                    onClick = { onSaveOutletName(outletInput) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("printer_outlet_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.printer_outlet_save))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bridge note explaining automatic sync with the web app's Bluetooth/USB buttons & receipt format
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.printer_bridge_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Connection mode selector: Bluetooth vs USB OTG
            Text(
                text = stringResource(R.string.printer_mode_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = printerMode == PrinterConnectionMode.BLUETOOTH,
                    onClick = { onSelectPrinterMode(PrinterConnectionMode.BLUETOOTH) },
                    label = { Text(stringResource(R.string.printer_mode_bluetooth)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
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
                        .testTag("printer_mode_bluetooth")
                )
                FilterChip(
                    selected = printerMode == PrinterConnectionMode.USB,
                    onClick = { onSelectPrinterMode(PrinterConnectionMode.USB) },
                    label = { Text(stringResource(R.string.printer_mode_usb)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Usb,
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
                        .testTag("printer_mode_usb")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Active printer list header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        if (printerMode == PrinterConnectionMode.USB) R.string.printer_usb_section_title
                        else R.string.printer_section_title
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row {
                    TextButton(
                        onClick = {
                            if (printerMode == PrinterConnectionMode.USB) onRefreshUsbPrinters()
                            else onRefreshPrinters()
                        },
                        modifier = Modifier.testTag("printer_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.printer_refresh_list))
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (printerMode == PrinterConnectionMode.USB) {
                if (usbPrinters.isEmpty()) {
                    StatusInfoCard(
                        icon = Icons.Rounded.Usb,
                        message = stringResource(R.string.printer_usb_empty)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        usbPrinters.forEach { usb ->
                            val isSelected = usb.deviceName == selectedUsbDeviceName
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectUsbPrinter(usb) }
                                    .testTag("usb_printer_item_${usb.vendorId}_${usb.productId}"),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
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
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceContainerHigh
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Usb,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = usb.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                if (usb.hasPermission) R.string.printer_usb_ready
                                                else R.string.printer_usb_permission_needed
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = stringResource(R.string.printer_selected),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {

            when (bluetoothStatus) {
                BluetoothLoadStatus.Unsupported -> {
                    StatusInfoCard(
                        icon = Icons.Rounded.BluetoothDisabled,
                        message = stringResource(R.string.printer_no_adapter)
                    )
                }

                BluetoothLoadStatus.PermissionRequired -> {
                    StatusInfoCard(
                        icon = Icons.Rounded.Bluetooth,
                        message = stringResource(R.string.printer_permission_needed),
                        actionLabel = stringResource(R.string.printer_grant_permission),
                        onAction = onRequestBluetoothPermission,
                        actionTag = "printer_grant_permission_button"
                    )
                }

                BluetoothLoadStatus.BluetoothDisabled -> {
                    StatusInfoCard(
                        icon = Icons.Rounded.BluetoothDisabled,
                        message = stringResource(R.string.printer_bluetooth_off),
                        actionLabel = stringResource(R.string.printer_open_settings),
                        onAction = onOpenBluetoothSettings,
                        actionTag = "printer_open_bluetooth_settings_button"
                    )
                }

                BluetoothLoadStatus.Ready -> {
                    NearbyBluetoothSection(
                        isScanning = isScanningBluetooth,
                        hasScanned = hasScannedBluetooth,
                        discoveredPrinters = discoveredPrinters,
                        scanPermissionRequired = bluetoothScanPermissionRequired,
                        bondingAddress = bondingPrinterAddress,
                        selectedPrinterAddress = selectedPrinterAddress,
                        onStartScan = onStartBluetoothScan,
                        onStopScan = onStopBluetoothScan,
                        onPairAndSelect = onPairAndSelectPrinter
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.printer_paired_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (pairedPrinters.isEmpty()) {
                        StatusInfoCard(
                            icon = Icons.Rounded.SettingsBluetooth,
                            message = stringResource(R.string.printer_empty_paired),
                            actionLabel = stringResource(R.string.printer_open_settings),
                            onAction = onOpenBluetoothSettings,
                            actionTag = "printer_open_bluetooth_settings_button"
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pairedPrinters.forEach { printer ->
                                val isSelected = printer.address == selectedPrinterAddress
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onSelectPrinter(printer) }
                                        .testTag("printer_item_${printer.address}"),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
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
                                                    if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Print,
                                                contentDescription = null,
                                                tint = if (isSelected) Color.White
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = printer.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = printer.address,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = stringResource(R.string.printer_selected),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onOpenBluetoothSettings,
                            modifier = Modifier.testTag("printer_open_bluetooth_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SettingsBluetooth,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.printer_open_settings))
                        }
                    }
                }
            }

            } // end else (Bluetooth mode)

            Spacer(modifier = Modifier.height(14.dp))

            // Print actions
            Button(
                onClick = onTestPrint,
                enabled = !isPrinting && hasActivePrinter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("printer_test_print_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isPrinting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.printer_printing))
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.printer_test_print))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // One-tap reprint last receipt
            OutlinedButton(
                onClick = onReprintLastReceipt,
                enabled = !isPrinting && hasActivePrinter && hasLastPrintedReceipt,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("printer_reprint_last_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasLastPrintedReceipt) {
                        "${stringResource(R.string.printer_reprint_last)} · $lastPrintedLabel ($lastPrintedTime)"
                    } else {
                        stringResource(R.string.printer_reprint_last)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPrintPageThermal,
                    enabled = !isPrinting && hasActivePrinter,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("printer_print_page_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Print,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.printer_print_page),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onPrintSystemPdf,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("printer_print_system_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.menu_print_pdf),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(16.dp))

            // Kiosk PIN Security Section
            Text(
                text = stringResource(R.string.kiosk_section_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (hasKioskPin) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(
                                if (hasKioskPin) R.string.kiosk_pin_configured
                                else R.string.kiosk_pin_not_set
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSetOrChangePin,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("kiosk_set_pin_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (hasKioskPin) R.string.kiosk_pin_change_action
                                    else R.string.kiosk_pin_set_action
                                )
                            )
                        }
                        if (hasKioskPin) {
                            OutlinedButton(
                                onClick = { confirmClearPin = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("kiosk_clear_pin_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.kiosk_pin_clear_action),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onStartKioskMode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("kiosk_activate_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.kiosk_start_action))
                    }
                }
            }
        }
    }

    if (confirmClearPin) {
        KasirConfirmDialog(
            title = stringResource(R.string.confirm_clear_pin_title),
            message = stringResource(R.string.confirm_clear_pin_msg),
            confirmLabel = stringResource(R.string.confirm_delete_button),
            onConfirm = {
                confirmClearPin = false
                onClearPin()
            },
            onDismiss = { confirmClearPin = false }
        )
    }
}

@Composable
private fun StatusInfoCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
