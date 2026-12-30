package com.example.kasir

import android.Manifest
import android.app.Activity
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.kasir.components.ChangeCalculatorSheet
import com.example.kasir.components.ExitFullscreenPill
import com.example.kasir.components.ExitKioskPill
import com.example.kasir.components.KasirErrorOverlay
import com.example.kasir.components.KasirJsDialog
import com.example.kasir.components.KasirLoadingOverlay
import com.example.kasir.components.KasirTopBar
import com.example.kasir.components.NetworkStatusBanner
import com.example.kasir.components.PrinterSettingsSheet
import com.example.kasir.components.SetKioskPinDialog
import com.example.kasir.components.UnlockKioskDialog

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
                    hasSelectedPrinter = !uiState.selectedPrinterAddress.isNullOrBlank(),
                    paperWidth = uiState.paperWidth,
                    keepScreenOn = uiState.keepScreenOn,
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
                    onOpenPrinterSheet = { viewModel.openPrinterSheet() },
                    onPrintPdf = {
                        webViewRef?.let { KasirWebViewHelper.printWebPage(context, it) }
                    },
                    onEnterFullscreen = { viewModel.toggleFullscreen() },
                    onEnterKiosk = { viewModel.requestEnterKioskMode() },
                    onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
                    onClearCache = {
                        webViewRef?.clearCache(true)
                        Toast.makeText(
                            context,
                            context.getString(R.string.toast_cache_cleared),
                            Toast.LENGTH_SHORT
                        ).show()
                        viewModel.onRetryStarted()
                        webViewRef?.reload()
                    },
                    onOpenInBrowser = {
                        KasirWebViewHelper.openExternalUrl(context, uiState.currentUrl)
                    }
                )
            }

            // Live offline / auto-reconnected status banner
            NetworkStatusBanner(
                isOnline = uiState.isOnline,
                showReconnectedBanner = uiState.showReconnectedBanner,
                modifier = if (hideTopBar) Modifier.statusBarsPadding() else Modifier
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
                                    KasirWebViewHelper.printWebPage(ctx, wv)
                                },
                                onPrintTextRequested = { text ->
                                    viewModel.printThermalText(text)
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

        // Bluetooth Thermal Printer & Kiosk Settings Bottom Sheet
        if (uiState.showPrinterSheet) {
            PrinterSettingsSheet(
                bluetoothStatus = uiState.bluetoothStatus,
                pairedPrinters = uiState.pairedPrinters,
                selectedPrinterAddress = uiState.selectedPrinterAddress,
                paperWidth = uiState.paperWidth,
                isPrinting = uiState.isPrinting,
                hasKioskPin = uiState.hasKioskPin,
                onDismiss = { viewModel.dismissPrinterSheet() },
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
                onSelectPrinter = { printer -> viewModel.selectPrinter(printer) },
                onSelectPaperWidth = { width -> viewModel.selectPaperWidth(width) },
                onTestPrint = { viewModel.printTestReceipt() },
                onPrintPageThermal = {
                    val wv = webViewRef
                    if (wv != null) {
                        KasirWebViewHelper.extractPageText(wv) { text ->
                            viewModel.printThermalText(text)
                        }
                    }
                },
                onPrintSystemPdf = {
                    viewModel.dismissPrinterSheet()
                    webViewRef?.let { KasirWebViewHelper.printWebPage(context, it) }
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
