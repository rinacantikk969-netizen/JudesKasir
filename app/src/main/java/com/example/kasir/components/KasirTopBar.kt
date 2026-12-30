package com.example.kasir.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.PrintDisabled
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.BatteryStatus
import com.example.kasir.KasirShortcut
import com.example.kasir.PaperWidth
import com.example.kasir.WebLoadState

@Composable
fun KasirTopBar(
    canGoBack: Boolean,
    isLoading: Boolean,
    progress: Int,
    loadState: WebLoadState,
    isOnline: Boolean,
    activeShortcut: KasirShortcut?,
    batteryStatus: BatteryStatus,
    hasSelectedPrinter: Boolean,
    paperWidth: PaperWidth,
    keepScreenOn: Boolean,
    onBack: () -> Unit,
    onSelectShortcut: (KasirShortcut) -> Unit,
    onReload: () -> Unit,
    onOpenCalculator: () -> Unit,
    onOpenPrinterSheet: () -> Unit,
    onPrintPdf: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onEnterKiosk: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onClearCache: () -> Unit,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val statusColor = when {
        !isOnline || loadState is WebLoadState.Error -> MaterialTheme.colorScheme.error
        isLoading -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.tertiary
    }
    val statusText = when {
        !isOnline || loadState is WebLoadState.Error -> stringResource(R.string.status_offline)
        isLoading -> stringResource(R.string.status_loading)
        else -> stringResource(R.string.status_online)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            val isWideScreen = maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canGoBack) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("kasir_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    // Brand badge
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = stringResource(R.string.cd_brand_logo),
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Title + online status
                    Column(
                        modifier = if (isWideScreen) Modifier else Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.brand_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Wide screen inline shortcuts + live battery & printer pills
                    if (isWideScreen) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KasirShortcut.entries.forEach { shortcut ->
                                ShortcutPill(
                                    shortcut = shortcut,
                                    selected = activeShortcut == shortcut,
                                    onClick = { onSelectShortcut(shortcut) }
                                )
                            }
                        }
                        BatteryStatusPill(batteryStatus = batteryStatus)
                        Spacer(modifier = Modifier.width(6.dp))
                        PrinterStatusPill(
                            hasSelectedPrinter = hasSelectedPrinter,
                            paperWidth = paperWidth,
                            onClick = onOpenPrinterSheet
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }

                    // Quick Change Calculator button
                    IconButton(
                        onClick = onOpenCalculator,
                        modifier = Modifier.testTag("kasir_calculator_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Calculate,
                            contentDescription = stringResource(R.string.cd_calculator),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onReload,
                        modifier = Modifier.testTag("kasir_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cd_reload),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Printer button with paired status dot
                    Box(contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = onOpenPrinterSheet,
                            modifier = Modifier.testTag("kasir_print_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Print,
                                contentDescription = stringResource(R.string.cd_print),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (hasSelectedPrinter) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary)
                            )
                        }
                    }

                    if (isWideScreen) {
                        IconButton(
                            onClick = onEnterFullscreen,
                            modifier = Modifier.testTag("kasir_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(R.string.cd_fullscreen),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("kasir_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_calculator)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Calculate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenCalculator()
                                },
                                modifier = Modifier.testTag("menu_calculator")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_printer_settings)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.SettingsBluetooth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenPrinterSheet()
                                },
                                modifier = Modifier.testTag("menu_printer_settings")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_enter_kiosk)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEnterKiosk()
                                },
                                modifier = Modifier.testTag("menu_enter_kiosk")
                            )
                            if (!isWideScreen) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cd_fullscreen)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Fullscreen,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onEnterFullscreen()
                                    },
                                    modifier = Modifier.testTag("menu_fullscreen")
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_keep_screen_on)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.LightMode,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = if (keepScreenOn) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    menuExpanded = false
                                    onToggleKeepScreenOn()
                                },
                                modifier = Modifier.testTag("menu_keep_screen_on")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_print_pdf)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureAsPdf,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onPrintPdf()
                                },
                                modifier = Modifier.testTag("menu_print_pdf")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_open_external)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInBrowser,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenInBrowser()
                                },
                                modifier = Modifier.testTag("menu_open_external")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_clear_cache)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onClearCache()
                                },
                                modifier = Modifier.testTag("menu_clear_cache")
                            )
                        }
                    }
                }

                // Compact shortcuts + battery & printer status strip on phones
                if (!isWideScreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        KasirShortcut.entries.forEach { shortcut ->
                            ShortcutPill(
                                shortcut = shortcut,
                                selected = activeShortcut == shortcut,
                                onClick = { onSelectShortcut(shortcut) }
                            )
                        }
                        BatteryStatusPill(batteryStatus = batteryStatus)
                        PrinterStatusPill(
                            hasSelectedPrinter = hasSelectedPrinter,
                            paperWidth = paperWidth,
                            onClick = onOpenPrinterSheet
                        )
                    }
                }

                // Bottom progress indicator slot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isLoading && progress in 1..99,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryStatusPill(
    batteryStatus: BatteryStatus
) {
    val (bg, fg, icon) = when {
        batteryStatus.isLow -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.BatteryAlert
        )
        batteryStatus.isCharging -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.BatteryChargingFull
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceContainerLow,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.BatteryFull
        )
    }
    val cd = stringResource(R.string.status_battery_cd, batteryStatus.percent)

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .semantics { contentDescription = cd }
            .testTag("status_battery_pill"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "${batteryStatus.percent}%",
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PrinterStatusPill(
    hasSelectedPrinter: Boolean,
    paperWidth: PaperWidth,
    onClick: () -> Unit
) {
    val bg = if (hasSelectedPrinter) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fg = if (hasSelectedPrinter) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = if (hasSelectedPrinter) Icons.Outlined.Print else Icons.Rounded.PrintDisabled
    val label = if (hasSelectedPrinter) {
        stringResource(R.string.status_printer_ready, paperWidth.mm)
    } else {
        stringResource(R.string.status_printer_none)
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("status_printer_pill"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ShortcutPill(
    shortcut: KasirShortcut,
    selected: Boolean,
    onClick: () -> Unit
) {
    val icon = when (shortcut) {
        KasirShortcut.KASIR -> Icons.Rounded.PointOfSale
        KasirShortcut.DAPUR -> Icons.Rounded.Restaurant
        KasirShortcut.MENU -> Icons.Rounded.RestaurantMenu
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(shortcut.testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(shortcut.labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
