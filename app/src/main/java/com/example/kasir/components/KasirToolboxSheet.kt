package com.example.kasir.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.PaperWidth

private data class ToolboxTileData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconTint: Color,
    val badgeBg: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasirToolboxSheet(
    shiftLabel: String,
    activeCashierName: String,
    textZoom: Int,
    hasSelectedPrinter: Boolean,
    paperWidth: PaperWidth,
    keepScreenOn: Boolean,
    drawerHistoryCount: Int,
    pettyCashTodayCount: Int,
    openDone: Int,
    openTotal: Int,
    closeDone: Int,
    closeTotal: Int,
    hasLastPrintedReceipt: Boolean,
    lastPrintedLabel: String,
    lastPrintedTime: String,
    localTxTodayCount: Int,
    localTxPendingCount: Int,
    menuPriceOverrideCount: Int,
    onOpenLocalTransactions: () -> Unit,
    onOpenMenuPrices: () -> Unit,
    onReprintLastReceipt: () -> Unit,
    onOpenCalculator: () -> Unit,
    onOpenCashDrawer: () -> Unit,
    onOpenPettyCash: () -> Unit,
    onOpenCashierProfile: () -> Unit,
    onOpenChecklist: () -> Unit,
    onOpenShiftNotes: () -> Unit,
    onOpenShiftRecap: () -> Unit,
    onOpenWeeklyRecap: () -> Unit,
    onOpenShiftSchedule: () -> Unit,
    onOpenTextZoom: () -> Unit,
    onOpenPrinterSheet: () -> Unit,
    onEnterKiosk: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onPrintPdf: () -> Unit,
    onOpenInstallGuide: () -> Unit,
    onOpenBackupDialog: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onRequestClearCache: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current

    val primary = MaterialTheme.colorScheme.primary
    val primaryBg = MaterialTheme.colorScheme.primaryContainer
    val secondary = MaterialTheme.colorScheme.onSecondaryContainer
    val secondaryBg = MaterialTheme.colorScheme.secondaryContainer
    val tertiary = MaterialTheme.colorScheme.onTertiaryContainer
    val tertiaryBg = MaterialTheme.colorScheme.tertiaryContainer
    val error = MaterialTheme.colorScheme.error
    val errorBg = MaterialTheme.colorScheme.errorContainer

    val opsTiles = listOf(
        ToolboxTileData(
            title = stringResource(R.string.toolbox_local_tx_short),
            subtitle = if (localTxPendingCount > 0) {
                stringResource(R.string.toolbox_local_tx_desc, localTxTodayCount, localTxPendingCount)
            } else {
                stringResource(R.string.toolbox_local_tx_desc_clean, localTxTodayCount)
            },
            icon = Icons.Rounded.PointOfSale,
            iconTint = if (localTxPendingCount > 0) error else primary,
            badgeBg = if (localTxPendingCount > 0) errorBg else primaryBg,
            testTag = "toolbox_local_tx",
            onClick = { onDismiss(); onOpenLocalTransactions() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_menu_price_short),
            subtitle = if (menuPriceOverrideCount > 0) {
                stringResource(R.string.toolbox_menu_price_desc, menuPriceOverrideCount)
            } else {
                stringResource(R.string.toolbox_menu_price_desc_empty)
            },
            icon = Icons.Rounded.Sell,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_menu_prices",
            onClick = { onDismiss(); onOpenMenuPrices() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_reprint_short),
            subtitle = if (hasLastPrintedReceipt) {
                "$lastPrintedLabel · $lastPrintedTime"
            } else {
                stringResource(R.string.toolbox_reprint_empty)
            },
            icon = Icons.Rounded.Replay,
            iconTint = primary,
            badgeBg = primaryBg,
            testTag = "toolbox_reprint_last",
            onClick = { onDismiss(); onReprintLastReceipt() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_calculator_short),
            subtitle = stringResource(R.string.toolbox_calculator_desc),
            icon = Icons.Rounded.Calculate,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_calculator",
            onClick = { onDismiss(); onOpenCalculator() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_drawer_short),
            subtitle = stringResource(R.string.toolbox_drawer_desc, drawerHistoryCount),
            icon = Icons.Rounded.Payments,
            iconTint = primary,
            badgeBg = primaryBg,
            testTag = "toolbox_cash_drawer",
            onClick = { onDismiss(); onOpenCashDrawer() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_checklist_short),
            subtitle = stringResource(
                R.string.toolbox_checklist_desc,
                openDone,
                closeDone
            ) + " / ${openTotal + closeTotal}",
            icon = Icons.Rounded.Checklist,
            iconTint = tertiary,
            badgeBg = tertiaryBg,
            testTag = "toolbox_checklist",
            onClick = { onDismiss(); onOpenChecklist() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_notes_short),
            subtitle = stringResource(R.string.toolbox_notes_desc),
            icon = Icons.Rounded.EditNote,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_shift_notes",
            onClick = { onDismiss(); onOpenShiftNotes() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_recap_short),
            subtitle = stringResource(R.string.toolbox_recap_desc),
            icon = Icons.Rounded.Summarize,
            iconTint = primary,
            badgeBg = primaryBg,
            testTag = "toolbox_shift_recap",
            onClick = { onDismiss(); onOpenShiftRecap() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_weekly_short),
            subtitle = stringResource(R.string.toolbox_weekly_desc),
            icon = Icons.Rounded.CalendarMonth,
            iconTint = tertiary,
            badgeBg = tertiaryBg,
            testTag = "toolbox_weekly_recap",
            onClick = { onDismiss(); onOpenWeeklyRecap() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_schedule_short),
            subtitle = shiftLabel,
            icon = Icons.Rounded.Schedule,
            iconTint = tertiary,
            badgeBg = tertiaryBg,
            testTag = "toolbox_shift_schedule",
            onClick = { onDismiss(); onOpenShiftSchedule() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_petty_cash_short),
            subtitle = stringResource(R.string.petty_tab_today, pettyCashTodayCount),
            icon = Icons.Rounded.MoneyOff,
            iconTint = error,
            badgeBg = errorBg,
            testTag = "toolbox_petty_cash",
            onClick = { onDismiss(); onOpenPettyCash() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_cashier_short),
            subtitle = activeCashierName.ifBlank { stringResource(R.string.toolbox_cashier_empty) },
            icon = Icons.Rounded.Person,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_cashier_profile",
            onClick = { onDismiss(); onOpenCashierProfile() }
        )
    )

    val displayTiles = listOf(
        ToolboxTileData(
            title = stringResource(R.string.toolbox_printer_short),
            subtitle = if (hasSelectedPrinter) {
                stringResource(R.string.status_printer_ready, paperWidth.mm)
            } else {
                stringResource(R.string.status_printer_none)
            },
            icon = Icons.Rounded.SettingsBluetooth,
            iconTint = primary,
            badgeBg = primaryBg,
            testTag = "toolbox_printer_settings",
            onClick = { onDismiss(); onOpenPrinterSheet() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_kiosk_short),
            subtitle = stringResource(R.string.toolbox_kiosk_desc),
            icon = Icons.Rounded.Lock,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_enter_kiosk",
            onClick = { onDismiss(); onEnterKiosk() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_zoom_short),
            subtitle = "$textZoom%",
            icon = Icons.Rounded.FormatSize,
            iconTint = tertiary,
            badgeBg = tertiaryBg,
            testTag = "toolbox_text_zoom",
            onClick = { onDismiss(); onOpenTextZoom() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_fullscreen_short),
            subtitle = stringResource(R.string.toolbox_fullscreen_desc),
            icon = Icons.Rounded.Fullscreen,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_fullscreen",
            onClick = { onDismiss(); onEnterFullscreen() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_awake_short),
            subtitle = stringResource(
                if (keepScreenOn) R.string.toolbox_awake_on else R.string.toolbox_awake_off
            ),
            icon = Icons.Rounded.LightMode,
            iconTint = if (keepScreenOn) tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            badgeBg = if (keepScreenOn) tertiaryBg else MaterialTheme.colorScheme.surfaceContainerHigh,
            testTag = "toolbox_keep_screen_on",
            onClick = { onToggleKeepScreenOn() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_pdf_short),
            subtitle = stringResource(R.string.toolbox_pdf_desc),
            icon = Icons.Rounded.PictureAsPdf,
            iconTint = primary,
            badgeBg = primaryBg,
            testTag = "toolbox_print_pdf",
            onClick = { onDismiss(); onPrintPdf() }
        )
    )

    val systemTiles = listOf(
        ToolboxTileData(
            title = stringResource(R.string.toolbox_guide_short),
            subtitle = stringResource(R.string.toolbox_guide_desc),
            icon = Icons.Rounded.InstallMobile,
            iconTint = tertiary,
            badgeBg = tertiaryBg,
            testTag = "toolbox_install_guide",
            onClick = { onDismiss(); onOpenInstallGuide() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_backup_short),
            subtitle = stringResource(R.string.toolbox_backup_desc),
            icon = Icons.Rounded.Save,
            iconTint = primary,
            badgeBg = primaryBg,
            testTag = "toolbox_backup_settings",
            onClick = { onDismiss(); onOpenBackupDialog() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_browser_short),
            subtitle = stringResource(R.string.toolbox_browser_desc),
            icon = Icons.Rounded.OpenInBrowser,
            iconTint = secondary,
            badgeBg = secondaryBg,
            testTag = "toolbox_open_browser",
            onClick = { onDismiss(); onOpenInBrowser() }
        ),
        ToolboxTileData(
            title = stringResource(R.string.toolbox_cache_short),
            subtitle = stringResource(R.string.toolbox_cache_desc),
            icon = Icons.Rounded.DeleteOutline,
            iconTint = error,
            badgeBg = errorBg,
            testTag = "toolbox_clear_cache",
            onClick = { onDismiss(); onRequestClearCache() }
        )
    )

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
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.toolbox_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.toolbox_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("toolbox_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.dialog_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            ToolboxSection(
                title = stringResource(R.string.toolbox_section_ops),
                tiles = opsTiles,
                onTapHaptic = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            ToolboxSection(
                title = stringResource(R.string.toolbox_section_display),
                tiles = displayTiles,
                onTapHaptic = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            ToolboxSection(
                title = stringResource(R.string.toolbox_section_system),
                tiles = systemTiles,
                onTapHaptic = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )
        }
    }
}

@Composable
private fun ToolboxSection(
    title: String,
    tiles: List<ToolboxTileData>,
    onTapHaptic: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        tiles.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { tile ->
                    ToolboxTileCard(
                        data = tile,
                        onClick = {
                            onTapHaptic()
                            tile.onClick()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToolboxTileCard(
    data: ToolboxTileData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(data.testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(data.badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = data.icon,
                    contentDescription = null,
                    tint = data.iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = data.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
