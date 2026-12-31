package com.example.kasir

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.kasir.components.CashDrawerSheet
import com.example.kasir.components.CashierProfileDialog
import com.example.kasir.components.ChangeCalculatorSheet
import com.example.kasir.components.ExitFullscreenPill
import com.example.kasir.components.ExitKioskPill
import com.example.kasir.components.FullscreenCalculatorFab
import com.example.kasir.components.InstallGuideSheet
import com.example.kasir.components.KasirConfirmDialog
import com.example.kasir.components.KasirErrorOverlay
import com.example.kasir.components.KasirJsDialog
import com.example.kasir.components.KasirLoadingOverlay
import com.example.kasir.components.KasirToolboxSheet
import com.example.kasir.components.KasirTopBar
import com.example.kasir.components.LowBatteryAlertBanner
import com.example.kasir.components.NetworkStatusBanner
import com.example.kasir.components.PettyCashSheet
import com.example.kasir.components.PrinterSettingsSheet
import com.example.kasir.components.SetKioskPinDialog
import com.example.kasir.components.SettingsBackupDialog
import com.example.kasir.components.ShiftChecklistSheet
import com.example.kasir.components.ShiftEndingAlertBanner
import com.example.kasir.components.ShiftNotesSheet
import com.example.kasir.components.ShiftRecapSheet
import com.example.kasir.components.ShiftScheduleDialog
import com.example.kasir.components.TextZoomDialog
import com.example.kasir.components.UnlockKioskDialog
import com.example.kasir.components.WeeklyRecapSheet

@Composable
fun KasirScreen(
    viewModel: KasirViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val snackbarHostState = remember { SnackbarHostState() }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val hideTopBar = uiState.isFullscreen || uiState.isKioskLocked
    val activeShortcut = remember(uiState.currentUrl) { KasirShortcut.fromUrl(uiState.currentUrl) }
    val hasActivePrinter = when (uiState.printerMode) {
        PrinterConnectionMode.BLUETOOTH -> !uiState.selectedPrinterAddress.isNullOrBlank()
        PrinterConnectionMode.USB -> !uiState.selectedUsbDeviceName.isNullOrBlank()
    }

    // Apply persisted WebView text zoom live whenever changed
    LaunchedEffect(uiState.textZoom, webViewRef) {
        webViewRef?.settings?.textZoom = uiState.textZoom.coerceIn(85, 125)
    }

    // Keep screen awake during busy cashier shifts when enabled
    LaunchedEffect(uiState.keepScreenOn, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        if (uiState.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Hide system bars cleanly in PIN-locked Kiosk Mode
    LaunchedEffect(uiState.isKioskLocked, activity, view) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (uiState.isKioskLocked) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Snackbar feedback stream
    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Auto-reload when internet reconnects after being offline
    LaunchedEffect(Unit) {
        viewModel.autoReloadEvents.collect {
            val wv = webViewRef
            if (wv != null) {
                viewModel.onRetryStarted()
                if (uiState.loadState is WebLoadState.Error) {
                    wv.loadUrl(KasirConfig.KASIR_URL)
                } else {
                    wv.reload()
                }
            }
        }
    }

    // Bluetooth runtime permission launcher (Android 12+)
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPairedPrinters()
    }

    // File chooser launcher for uploading menu photos / QRIS assets in the web app
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback != null) {
            val uris = if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                when {
                    data?.clipData != null -> {
                        val clip = data.clipData!!
                        Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
                    }
                    data?.data != null -> arrayOf(data.data!!)
                    else -> null
                }
            } else {
                null
            }
            callback.onReceiveValue(uris)
        }
    }

    // Back navigation: walks WebView history first; blocks app exit while Kiosk Mode is locked
    BackHandler(enabled = uiState.canGoBack || uiState.isKioskLocked) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
            viewModel.onHistoryChanged(wv.canGoBack())
        } else if (uiState.isKioskLocked) {
            viewModel.notifyKioskLockedBackPressed()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !hideTopBar,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                KasirTopBar(
                    canGoBack = uiState.canGoBack,
                    isLoading = uiState.isLoading,
                    progress = uiState.progress,
                    loadState = uiState.loadState,
                    isOnline = uiState.isOnline,
                    activeShortcut = activeShortcut,
                    batteryStatus = uiState.batteryStatus,
                    shiftLabel = uiState.shiftLabel,
                    clockText = uiState.clockText,
                    hasSelectedPrinter = hasActivePrinter,
                    paperWidth = uiState.paperWidth,
                    onBack = {
                        webViewRef?.let { webView ->
                            if (webView.canGoBack()) {
                                webView.goBack()
                                viewModel.onHistoryChanged(webView.canGoBack())
                            }
                        }
                    },
                    onSelectShortcut = { shortcut ->
                        viewModel.onRetryStarted()
                        webViewRef?.loadUrl(shortcut.url)
                    },
                    onReload = {
                        viewModel.onRetryStarted()
                        webViewRef?.reload()
                    },
                    onOpenCalculator = { viewModel.openCalculatorSheet() },
                    onOpenShiftSchedule = { viewModel.openShiftScheduleDialog() },
                    onOpenPrinterSheet = { viewModel.openPrinterSheet() },
                    onEnterFullscreen = { viewModel.toggleFullscreen() },
                    onOpenToolbox = { viewModel.openToolboxSheet() }
                )
            }

            // Live offline / auto-reconnected status banner
            NetworkStatusBanner(
                isOnline = uiState.isOnline,
                showReconnectedBanner = uiState.showReconnectedBanner,
                modifier = if (hideTopBar) Modifier.statusBarsPadding() else Modifier
            )

            // Soft low-battery warning banner (<= 20% and unplugged)
            LowBatteryAlertBanner(
                visible = uiState.batteryStatus.isLow && !uiState.lowBatteryDismissed,
                percent = uiState.batteryStatus.percent,
                onDismiss = { viewModel.dismissLowBatteryAlert() }
            )

            // End-of-shift reminder banner during last 15 minutes before handover
            ShiftEndingAlertBanner(
                visible = uiState.isNearShiftEnd && !uiState.shiftReminderDismissed,
                shiftLabel = uiState.shiftLabel,
                onOpenDrawer = { viewModel.openCashDrawerSheet() },
                onOpenChecklist = { viewModel.openChecklistSheet() },
                onDismiss = { viewModel.dismissShiftReminder() }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        when {
                            uiState.isKioskLocked -> Modifier
                            uiState.isFullscreen -> Modifier
                                .statusBarsPadding()
                                .navigationBarsPadding()
                            else -> Modifier.navigationBarsPadding()
                        }
                    )
            ) {
                key(uiState.webViewGeneration) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("kasir_webview"),
                        factory = { ctx ->
                            KasirWebViewHelper.createConfiguredWebView(
                                context = ctx,
                                initialUrl = uiState.currentUrl,
                                useSoftwareLayer = uiState.useSoftwareLayer,
                                textZoom = uiState.textZoom,
                                onPageStarted = viewModel::onPageStarted,
                                onProgressChanged = viewModel::onProgressChanged,
                                onPageFinished = viewModel::onPageFinished,
                                onHistoryChanged = viewModel::onHistoryChanged,
                                onPageError = viewModel::onPageError,
                                onRenderProcessGone = { didCrash ->
                                    webViewRef = null
                                    viewModel.onRenderProcessGone(didCrash)
                                },
                                onJsAlert = viewModel::showJsAlert,
                                onJsConfirm = viewModel::showJsConfirm,
                                onFileChooser = { callback, intent ->
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = callback
                                    val launchIntent = intent ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "*/*"
                                    }
                                    try {
                                        fileChooserLauncher.launch(launchIntent)
                                        true
                                    } catch (_: Exception) {
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = null
                                        false
                                    }
                                },
                                onPrintRequested = { wv ->
                                    val activePaperWidth = viewModel.uiState.value.paperWidth
                                    if (viewModel.hasActivePrinter()) {
                                        KasirWebViewHelper.extractPrintableHtml(wv) { html ->
                                            if (html.isNotBlank()) {
                                                KasirWebViewHelper.renderReceiptHtmlToEscPos(
                                                    context = ctx,
                                                    rawHtml = html,
                                                    paperWidth = activePaperWidth
                                                ) { res ->
                                                    res.fold(
                                                        onSuccess = { bytes -> viewModel.printThermalBytes(bytes) },
                                                        onFailure = {
                                                            KasirWebViewHelper.printWebPage(ctx, wv, activePaperWidth)
                                                        }
                                                    )
                                                }
                                            } else {
                                                KasirWebViewHelper.printWebPage(ctx, wv, activePaperWidth)
                                            }
                                        }
                                    } else {
                                        KasirWebViewHelper.printWebPage(ctx, wv, activePaperWidth)
                                    }
                                },
                                onPrintHtmlRequested = { html ->
                                    val activePaperWidth = viewModel.uiState.value.paperWidth
                                    if (viewModel.hasActivePrinter()) {
                                        KasirWebViewHelper.renderReceiptHtmlToEscPos(
                                            context = ctx,
                                            rawHtml = html,
                                            paperWidth = activePaperWidth
                                        ) { res ->
                                            res.fold(
                                                onSuccess = { bytes -> viewModel.printThermalBytes(bytes) },
                                                onFailure = {
                                                    KasirWebViewHelper.printHtmlToSystemDialog(ctx, html, activePaperWidth)
                                                }
                                            )
                                        }
                                    } else {
                                        KasirWebViewHelper.printHtmlToSystemDialog(ctx, html, activePaperWidth)
                                    }
                                },
                                onPrintTextRequested = { text ->
                                    viewModel.printThermalText(text)
                                },
                                onWriteEscPosBytes = { bytes ->
                                    viewModel.enqueueRawEscPosBytes(bytes)
                                },
                                onRequestBluetoothPrinter = {
                                    viewModel.handleWebBluetoothRequest()
                                },
                                onRequestUsbPrinter = {
                                    viewModel.handleWebUsbRequest()
                                },
                                onGetSelectedPrinterJson = {
                                    viewModel.getSelectedPrinterBridgeJson()
                                }
                            ).also { webViewRef = it }
                        },
                        update = { webView ->
                            webViewRef = webView
                        },
                        onRelease = { webView ->
                            if (webViewRef === webView) {
                                webViewRef = null
                            }
                            KasirWebViewHelper.destroyWebViewSafely(webView)
                        }
                    )
                }
            }
        }

        // Branded initial loading screen while the cashier app warms up
        AnimatedVisibility(
            visible = !uiState.hasFinishedInitialLoad && uiState.loadState !is WebLoadState.Error,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            KasirLoadingOverlay(progress = uiState.progress)
        }

        // Friendly retry view on network / load errors
        AnimatedVisibility(
            visible = uiState.loadState is WebLoadState.Error,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val detail = (uiState.loadState as? WebLoadState.Error)?.description
            KasirErrorOverlay(
                detail = detail,
                onRetry = {
                    val target = webViewRef
                    if (target != null && uiState.rendererCrashCount == 0) {
                        viewModel.onRetryStarted()
                        target.loadUrl(KasirConfig.KASIR_URL)
                    } else {
                        viewModel.onRetryWithFreshWebView()
                    }
                },
                onOpenBrowser = {
                    KasirWebViewHelper.openExternalUrl(context, KasirConfig.KASIR_URL)
                }
            )
        }

        // Corner exit control for Fullscreen Mode (unlocked)
        AnimatedVisibility(
            visible = uiState.isFullscreen && !uiState.isKioskLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            ExitFullscreenPill(
                onClick = { viewModel.toggleFullscreen() }
            )
        }

        // Corner lock pill for PIN-protected Kiosk Mode
        AnimatedVisibility(
            visible = uiState.isKioskLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            ExitKioskPill(
                onClick = { viewModel.requestUnlockKiosk() }
            )
        }

        // Quick calculator shortcut FAB visible in fullscreen & kiosk modes
        AnimatedVisibility(
            visible = hideTopBar,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .then(
                    if (uiState.isKioskLocked) Modifier else Modifier.navigationBarsPadding()
                )
                .padding(end = 16.dp, bottom = 18.dp)
        ) {
            FullscreenCalculatorFab(
                onClick = { viewModel.openCalculatorSheet() }
            )
        }

        // Snackbar host for printing and kiosk feedback
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
        )

        // Quick Rupiah Change Calculator bottom sheet
        if (uiState.showCalculatorSheet) {
            ChangeCalculatorSheet(
                onDismiss = { viewModel.dismissCalculatorSheet() }
            )
        }

        // End-of-shift Cash Drawer Counter bottom sheet (with 7-day history & WhatsApp share)
        if (uiState.showCashDrawerSheet) {
            val pettyTodayTotal = remember(uiState.pettyCashHistory, uiState.checklistDate) {
                uiState.pettyCashHistory
                    .filter { it.dateIso == uiState.checklistDate }
                    .sumOf { it.amount }
            }
            CashDrawerSheet(
                shiftLabel = uiState.shiftLabel,
                activeCashierName = uiState.activeCashierName,
                pettyCashTodayTotal = pettyTodayTotal,
                defaultModalAmount = uiState.defaultModalAmount,
                hasSelectedPrinter = hasActivePrinter,
                historyEntries = uiState.drawerHistory,
                onSaveDefaultModal = { amount ->
                    viewModel.saveDefaultModalAmount(amount)
                },
                onCopySummary = { summary ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Rekap Laci", summary))
                    viewModel.showMessage(context.getString(R.string.drawer_copied_toast))
                },
                onShareWhatsApp = { summary ->
                    KasirShareHelper.shareTextToWhatsApp(context, summary)
                },
                onPrintSummary = { summary ->
                    viewModel.printThermalText(summary)
                },
                onSaveHistory = { total, modal, net, summary, expected, variance ->
                    viewModel.saveDrawerHistory(total, modal, net, summary, expected, variance)
                },
                onDeleteHistory = { entryId ->
                    viewModel.deleteDrawerHistory(entryId)
                },
                onDismiss = { viewModel.dismissCashDrawerSheet() }
            )
        }

        // Daily Opening & Closing Store Checklist bottom sheet (customizable SOP items)
        if (uiState.showChecklistSheet) {
            ShiftChecklistSheet(
                dateLabel = uiState.checklistDate,
                openItems = uiState.openItems,
                closeItems = uiState.closeItems,
                openCompleted = uiState.openChecksCompleted,
                closeCompleted = uiState.closeChecksCompleted,
                onToggleItem = { isOpening, id -> viewModel.toggleChecklistItem(isOpening, id) },
                onAddItem = { isOpening, title -> viewModel.addChecklistItem(isOpening, title) },
                onDeleteItem = { isOpening, id -> viewModel.deleteChecklistItem(isOpening, id) },
                onRestoreDefaults = { isOpening -> viewModel.restoreDefaultChecklistItems(isOpening) },
                onResetTab = { isOpening -> viewModel.resetChecklistTab(isOpening) },
                onDismiss = { viewModel.dismissChecklistSheet() }
            )
        }

        // Grouped Toolbox Hub bottom sheet
        if (uiState.showToolboxSheet) {
            val openIds = uiState.openItems.map { it.id }.toSet()
            val closeIds = uiState.closeItems.map { it.id }.toSet()
            val pettyTodayCount = remember(uiState.pettyCashHistory, uiState.checklistDate) {
                uiState.pettyCashHistory.count { it.dateIso == uiState.checklistDate }
            }
            KasirToolboxSheet(
                shiftLabel = uiState.shiftLabel,
                activeCashierName = uiState.activeCashierName,
                textZoom = uiState.textZoom,
                hasSelectedPrinter = hasActivePrinter,
                paperWidth = uiState.paperWidth,
                keepScreenOn = uiState.keepScreenOn,
                drawerHistoryCount = uiState.drawerHistory.size,
                pettyCashTodayCount = pettyTodayCount,
                openDone = uiState.openChecksCompleted.count { it in openIds },
                openTotal = uiState.openItems.size,
                closeDone = uiState.closeChecksCompleted.count { it in closeIds },
                closeTotal = uiState.closeItems.size,
                onOpenCalculator = { viewModel.openCalculatorSheet() },
                onOpenCashDrawer = { viewModel.openCashDrawerSheet() },
                onOpenPettyCash = { viewModel.openPettyCashSheet() },
                onOpenCashierProfile = { viewModel.openCashierDialog() },
                onOpenChecklist = { viewModel.openChecklistSheet() },
                onOpenShiftNotes = { viewModel.openShiftNotesSheet() },
                onOpenShiftRecap = { viewModel.openShiftRecapSheet() },
                onOpenWeeklyRecap = { viewModel.openWeeklyRecapSheet() },
                onOpenShiftSchedule = { viewModel.openShiftScheduleDialog() },
                onOpenTextZoom = { viewModel.openTextZoomDialog() },
                onOpenPrinterSheet = { viewModel.openPrinterSheet() },
                onEnterKiosk = { viewModel.requestEnterKioskMode() },
                onEnterFullscreen = { viewModel.toggleFullscreen() },
                onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
                onPrintPdf = {
                    webViewRef?.let { KasirWebViewHelper.printWebPage(context, it, uiState.paperWidth) }
                },
                onOpenInstallGuide = { viewModel.openInstallGuideSheet() },
                onOpenBackupDialog = { viewModel.openBackupDialog() },
                onOpenInBrowser = {
                    KasirWebViewHelper.openExternalUrl(context, uiState.currentUrl)
                },
                onRequestClearCache = { viewModel.requestClearCacheConfirm() },
                onDismiss = { viewModel.dismissToolboxSheet() }
            )
        }

        // Daily petty cash tracker bottom sheet
        if (uiState.showPettyCashSheet) {
            PettyCashSheet(
                todayDateIso = uiState.checklistDate,
                entries = uiState.pettyCashHistory,
                onAddEntry = { note, amount -> viewModel.addPettyCashEntry(note, amount) },
                onDeleteEntry = { id -> viewModel.deletePettyCashEntry(id) },
                onDismiss = { viewModel.dismissPettyCashSheet() }
            )
        }

        // Active cashier selector & roster dialog
        if (uiState.showCashierDialog) {
            CashierProfileDialog(
                savedCashiers = uiState.savedCashiers,
                activeCashier = uiState.activeCashierName,
                onSelectCashier = { name -> viewModel.selectActiveCashier(name) },
                onAddCashier = { name -> viewModel.addCashierName(name) },
                onDeleteCashier = { name -> viewModel.deleteCashierName(name) },
                onDismiss = { viewModel.dismissCashierDialog() }
            )
        }

        // Copy/paste local settings backup & restore dialog
        if (uiState.showBackupDialog) {
            val exportJson = remember(
                uiState.openItems,
                uiState.closeItems,
                uiState.shiftSchedule,
                uiState.savedCashiers,
                uiState.activeCashierName,
                uiState.textZoom,
                uiState.defaultModalAmount
            ) {
                viewModel.exportSettingsBackupJson()
            }
            SettingsBackupDialog(
                exportJson = exportJson,
                onCopyBackup = { json ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Cadangan Judes Kasir", json))
                    viewModel.showMessage(context.getString(R.string.backup_copied_toast))
                },
                onRestoreBackup = { data -> viewModel.restoreSettingsBackup(data) },
                onInvalidBackup = {
                    viewModel.showMessage(context.getString(R.string.backup_invalid_toast))
                },
                onDismiss = { viewModel.dismissBackupDialog() }
            )
        }

        // Shift handover notes bottom sheet (with 7-day history & direct thermal print)
        if (uiState.showShiftNotesSheet) {
            ShiftNotesSheet(
                initialNote = uiState.shiftNoteText,
                lastUpdatedMeta = uiState.shiftNoteMeta,
                shiftLabel = uiState.shiftLabel,
                activeCashierName = uiState.activeCashierName,
                historyEntries = uiState.shiftNotesHistory,
                onSaveNote = { text -> viewModel.saveShiftNote(text) },
                onClearNote = { viewModel.clearShiftNote() },
                onDeleteHistory = { entryId -> viewModel.deleteShiftNoteHistory(entryId) },
                onCopyText = { text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Catatan Shift", text))
                    viewModel.showMessage(context.getString(R.string.notes_copied_toast))
                },
                onPrintThermal = { text ->
                    viewModel.printThermalText(text)
                },
                onShareWhatsApp = { text ->
                    KasirShareHelper.shareTextToWhatsApp(context, text)
                },
                onEmptyAttempt = {
                    viewModel.showMessage(context.getString(R.string.notes_empty_toast))
                },
                onDismiss = { viewModel.dismissShiftNotesSheet() }
            )
        }

        // Combined end-of-shift recap report bottom sheet
        if (uiState.showShiftRecapSheet) {
            val reportText = remember(
                uiState.shiftLabel,
                uiState.activeCashierName,
                uiState.openItems,
                uiState.closeItems,
                uiState.openChecksCompleted,
                uiState.closeChecksCompleted,
                uiState.drawerHistory,
                uiState.pettyCashHistory,
                uiState.shiftNoteText,
                uiState.shiftNoteMeta
            ) {
                viewModel.buildCombinedShiftRecap()
            }
            ShiftRecapSheet(
                reportText = reportText,
                hasSelectedPrinter = hasActivePrinter,
                onCopy = { text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Laporan Shift", text))
                    viewModel.showMessage(context.getString(R.string.recap_copied_toast))
                },
                onPrintThermal = { text ->
                    viewModel.printThermalText(text)
                },
                onShareWhatsApp = { text ->
                    KasirShareHelper.shareTextToWhatsApp(context, text)
                },
                onDismiss = { viewModel.dismissShiftRecapSheet() }
            )
        }

        // 7-day weekly recap report bottom sheet
        if (uiState.showWeeklyRecapSheet) {
            val weeklySummary = remember(
                uiState.drawerHistory,
                uiState.pettyCashHistory,
                uiState.activeCashierName
            ) {
                viewModel.buildWeeklyRecapSummary()
            }
            WeeklyRecapSheet(
                summary = weeklySummary,
                hasSelectedPrinter = hasActivePrinter,
                onCopy = { text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Rekap 7 Hari", text))
                    viewModel.showMessage(context.getString(R.string.weekly_copied_toast))
                },
                onPrintThermal = { text ->
                    viewModel.printThermalText(text)
                },
                onShareWhatsApp = { text ->
                    KasirShareHelper.shareTextToWhatsApp(context, text)
                },
                onDismiss = { viewModel.dismissWeeklyRecapSheet() }
            )
        }

        // Custom shift schedule dialog
        if (uiState.showShiftScheduleDialog) {
            ShiftScheduleDialog(
                currentConfig = uiState.shiftSchedule,
                onSave = { config -> viewModel.saveShiftSchedule(config) },
                onDismiss = { viewModel.dismissShiftScheduleDialog() }
            )
        }

        // Confirmation dialog before clearing WebView cache
        if (uiState.showClearCacheConfirm) {
            KasirConfirmDialog(
                title = stringResource(R.string.confirm_clear_cache_title),
                message = stringResource(R.string.confirm_clear_cache_msg),
                confirmLabel = stringResource(R.string.confirm_action_button),
                onConfirm = {
                    viewModel.dismissClearCacheConfirm()
                    webViewRef?.clearCache(true)
                    Toast.makeText(
                        context,
                        context.getString(R.string.toast_cache_cleared),
                        Toast.LENGTH_SHORT
                    ).show()
                    viewModel.onRetryStarted()
                    webViewRef?.reload()
                },
                onDismiss = { viewModel.dismissClearCacheConfirm() }
            )
        }

        // WebView text zoom dialog (85%-125%)
        if (uiState.showTextZoomDialog) {
            TextZoomDialog(
                currentZoom = uiState.textZoom,
                onApplyZoom = { zoom -> viewModel.applyTextZoom(zoom) },
                onDismiss = { viewModel.dismissTextZoomDialog() }
            )
        }

        // Interactive APK Installation Guide bottom sheet
        if (uiState.showInstallGuideSheet) {
            InstallGuideSheet(
                completedSteps = uiState.completedGuideSteps,
                onToggleStepDone = { step -> viewModel.toggleInstallGuideStep(step) },
                onResetGuide = { viewModel.resetInstallGuide() },
                onOpenDownloads = {
                    try {
                        context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                    } catch (_: Exception) {
                        viewModel.showMessage(context.getString(R.string.guide_settings_unavailable))
                    }
                },
                onOpenInstallSettings = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                    } else {
                        Intent(Settings.ACTION_SECURITY_SETTINGS)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        try {
                            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                        } catch (_: Exception) {
                            viewModel.showMessage(
                                context.getString(R.string.guide_settings_unavailable)
                            )
                        }
                    }
                },
                onOpenPrinterSettings = {
                    viewModel.dismissInstallGuideSheet()
                    viewModel.openPrinterSheet()
                },
                onDismiss = { viewModel.dismissInstallGuideSheet() }
            )
        }

        // Bluetooth & USB Thermal Printer & Kiosk Settings Bottom Sheet
        if (uiState.showPrinterSheet) {
            PrinterSettingsSheet(
                printerMode = uiState.printerMode,
                bluetoothStatus = uiState.bluetoothStatus,
                pairedPrinters = uiState.pairedPrinters,
                selectedPrinterAddress = uiState.selectedPrinterAddress,
                usbPrinters = uiState.usbPrinters,
                selectedUsbDeviceName = uiState.selectedUsbDeviceName,
                paperWidth = uiState.paperWidth,
                isPrinting = uiState.isPrinting,
                hasKioskPin = uiState.hasKioskPin,
                onDismiss = { viewModel.dismissPrinterSheet() },
                onSelectPrinterMode = { mode -> viewModel.selectPrinterMode(mode) },
                onRequestBluetoothPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        viewModel.refreshPairedPrinters()
                    }
                },
                onOpenBluetoothSettings = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    } catch (_: Exception) {
                    }
                },
                onRefreshPrinters = { viewModel.refreshPairedPrinters() },
                onRefreshUsbPrinters = { viewModel.refreshUsbPrinters() },
                onSelectPrinter = { printer -> viewModel.selectPrinter(printer) },
                onSelectUsbPrinter = { usb -> viewModel.selectUsbPrinter(usb) },
                onSelectPaperWidth = { width -> viewModel.selectPaperWidth(width) },
                onTestPrint = { viewModel.printTestReceipt() },
                onPrintPageThermal = {
                    val wv = webViewRef
                    if (wv != null) {
                        KasirWebViewHelper.extractPrintableHtml(wv) { html ->
                            if (html.isNotBlank()) {
                                KasirWebViewHelper.renderReceiptHtmlToEscPos(
                                    context = context,
                                    rawHtml = html,
                                    paperWidth = uiState.paperWidth
                                ) { res ->
                                    res.fold(
                                        onSuccess = { bytes -> viewModel.printThermalBytes(bytes) },
                                        onFailure = {
                                            KasirWebViewHelper.extractPageText(wv) { text ->
                                                viewModel.printThermalText(text)
                                            }
                                        }
                                    )
                                }
                            } else {
                                KasirWebViewHelper.extractPageText(wv) { text ->
                                    viewModel.printThermalText(text)
                                }
                            }
                        }
                    }
                },
                onPrintSystemPdf = {
                    viewModel.dismissPrinterSheet()
                    webViewRef?.let { KasirWebViewHelper.printWebPage(context, it, uiState.paperWidth) }
                },
                onSetOrChangePin = { viewModel.openSetPinDialog() },
                onClearPin = { viewModel.clearKioskPin() },
                onStartKioskMode = { viewModel.requestEnterKioskMode() }
            )
        }

        // Set / Change Kiosk PIN dialog
        if (uiState.showSetPinDialog) {
            SetKioskPinDialog(
                onSavePin = { pin -> viewModel.saveKioskPin(pin) },
                onDismiss = { viewModel.dismissSetPinDialog() }
            )
        }

        // Unlock Kiosk Mode dialog
        if (uiState.showUnlockKioskDialog) {
            UnlockKioskDialog(
                onVerifyPin = { pin -> viewModel.verifyAndUnlockKiosk(pin) },
                onDismiss = { viewModel.dismissUnlockKioskDialog() }
            )
        }

        // Material 3 dialogs replacing legacy browser alert/confirm popups
        uiState.jsDialog?.let { dialogState ->
            KasirJsDialog(
                state = dialogState,
                onDismiss = { confirmed -> viewModel.dismissJsDialog(confirmed) }
            )
        }
    }
}
