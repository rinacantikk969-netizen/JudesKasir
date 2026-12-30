package com.example.kasir

import android.app.Application
import android.content.Context
import android.webkit.JsResult
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface WebLoadState {
    data object Loading : WebLoadState
    data object Ready : WebLoadState
    data class Error(val description: String?) : WebLoadState
}

sealed interface JsDialogState {
    data class Alert(
        val message: String,
        val result: JsResult
    ) : JsDialogState

    data class Confirm(
        val message: String,
        val result: JsResult
    ) : JsDialogState
}

data class KasirUiState(
    val currentUrl: String = KasirConfig.KASIR_URL,
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = true,
    val hasFinishedInitialLoad: Boolean = false,
    val canGoBack: Boolean = false,
    val isFullscreen: Boolean = false,
    val isKioskLocked: Boolean = false,
    val hasKioskPin: Boolean = false,
    val keepScreenOn: Boolean = true,
    val isOnline: Boolean = true,
    val showReconnectedBanner: Boolean = false,
    val webViewGeneration: Int = 0,
    val useSoftwareLayer: Boolean = false,
    val rendererCrashCount: Int = 0,
    val loadState: WebLoadState = WebLoadState.Loading,
    val jsDialog: JsDialogState? = null,
    // Dialog & sheet visibility
    val showPrinterSheet: Boolean = false,
    val showSetPinDialog: Boolean = false,
    val showUnlockKioskDialog: Boolean = false,
    // Bluetooth thermal printer state
    val bluetoothStatus: BluetoothLoadStatus = BluetoothLoadStatus.Ready,
    val pairedPrinters: List<PairedPrinter> = emptyList(),
    val selectedPrinterAddress: String? = null,
    val selectedPrinterName: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val isPrinting: Boolean = false,
    // Store counter utility state
    val batteryStatus: BatteryStatus = BatteryStatus(),
    val showCalculatorSheet: Boolean = false
)

class KasirViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = application.getSharedPreferences(KasirConfig.PREFS_NAME, Context.MODE_PRIVATE)
    private val pinManager = KioskPinManager(prefs)
    private val printerManager = ThermalPrinterManager(appContext)
    private val networkMonitor = NetworkMonitor(appContext)
    private val batteryMonitor = BatteryMonitor(appContext)

    private var pendingEnterKioskAfterPinSetup = false
    private var sawOfflineState = false

    private val _uiState = MutableStateFlow(
        KasirUiState(
            isFullscreen = prefs.getBoolean(KasirConfig.KEY_FULLSCREEN, false),
            isKioskLocked = prefs.getBoolean(KasirConfig.KEY_KIOSK_LOCKED, false) && pinManager.hasPin(),
            hasKioskPin = pinManager.hasPin(),
            keepScreenOn = prefs.getBoolean(KasirConfig.KEY_KEEP_SCREEN_ON, true),
            isOnline = networkMonitor.isCurrentlyOnline(),
            selectedPrinterAddress = prefs.getString(KasirConfig.KEY_PRINTER_ADDRESS, null),
            selectedPrinterName = prefs.getString(KasirConfig.KEY_PRINTER_NAME, null),
            paperWidth = PaperWidth.fromMm(prefs.getInt(KasirConfig.KEY_PAPER_WIDTH, 58)),
            batteryStatus = batteryMonitor.currentStatus()
        )
    )
    val uiState: StateFlow<KasirUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _autoReloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoReloadEvents: SharedFlow<Unit> = _autoReloadEvents.asSharedFlow()

    init {
        refreshPairedPrinters()
        observeNetworkStatus()
        observeBatteryStatus()
    }

    private fun observeBatteryStatus() {
        viewModelScope.launch {
            batteryMonitor.batteryStatus.collect { status ->
                _uiState.update { it.copy(batteryStatus = status) }
            }
        }
    }

    private fun observeNetworkStatus() {
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                val wasOffline = sawOfflineState
                if (!online) {
                    sawOfflineState = true
                    _uiState.update { it.copy(isOnline = false, showReconnectedBanner = false) }
                } else {
                    _uiState.update { it.copy(isOnline = true) }
                    if (wasOffline) {
                        sawOfflineState = false
                        _uiState.update { it.copy(showReconnectedBanner = true) }
                        _autoReloadEvents.tryEmit(Unit)
                        viewModelScope.launch {
                            delay(RECONNECTED_BANNER_DURATION_MS)
                            _uiState.update { it.copy(showReconnectedBanner = false) }
                        }
                    }
                }
            }
        }
    }

    fun onPageStarted(url: String?) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                isLoading = true,
                loadState = if (state.loadState is WebLoadState.Error) {
                    WebLoadState.Loading
                } else {
                    state.loadState
                }
            )
        }
    }

    fun onProgressChanged(progress: Int) {
        _uiState.update { state ->
            val finished = progress >= 100
            state.copy(
                progress = progress.coerceIn(0, 100),
                isLoading = !finished,
                hasFinishedInitialLoad = state.hasFinishedInitialLoad || progress >= 85
            )
        }
    }

    fun onPageFinished(url: String?, title: String?, canGoBack: Boolean) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                pageTitle = title.orEmpty(),
                canGoBack = canGoBack,
                progress = 100,
                isLoading = false,
                hasFinishedInitialLoad = true,
                loadState = if (state.loadState is WebLoadState.Error) {
                    state.loadState
                } else {
                    WebLoadState.Ready
                }
            )
        }
    }

    fun onHistoryChanged(canGoBack: Boolean) {
        _uiState.update { it.copy(canGoBack = canGoBack) }
    }

    fun onPageError(description: String?) {
        _uiState.update {
            it.copy(
                isLoading = false,
                progress = 100,
                hasFinishedInitialLoad = true,
                loadState = WebLoadState.Error(description)
            )
        }
    }

    fun onRenderProcessGone(didCrash: Boolean) {
        _uiState.update { state ->
            val nextCrashCount = state.rendererCrashCount + 1
            if (nextCrashCount <= MAX_AUTO_RECOVERIES) {
                state.copy(
                    rendererCrashCount = nextCrashCount,
                    webViewGeneration = state.webViewGeneration + 1,
                    useSoftwareLayer = true,
                    canGoBack = false,
                    progress = 10,
                    isLoading = true,
                    hasFinishedInitialLoad = false,
                    loadState = WebLoadState.Loading,
                    jsDialog = null
                )
            } else {
                val detail = if (didCrash) {
                    "Renderer berhenti mendadak. Ketuk Coba Lagi untuk memuat ulang."
                } else {
                    "Sesi halaman dihentikan sistem. Ketuk Coba Lagi untuk memuat ulang."
                }
                state.copy(
                    rendererCrashCount = nextCrashCount,
                    canGoBack = false,
                    progress = 100,
                    isLoading = false,
                    hasFinishedInitialLoad = true,
                    loadState = WebLoadState.Error(detail),
                    jsDialog = null
                )
            }
        }
    }

    fun onRetryStarted() {
        _uiState.update {
            it.copy(
                isLoading = true,
                progress = 10,
                loadState = WebLoadState.Loading
            )
        }
    }

    fun onRetryWithFreshWebView() {
        _uiState.update {
            it.copy(
                rendererCrashCount = 0,
                webViewGeneration = it.webViewGeneration + 1,
                useSoftwareLayer = true,
                canGoBack = false,
                progress = 10,
                isLoading = true,
                hasFinishedInitialLoad = false,
                loadState = WebLoadState.Loading,
                jsDialog = null
            )
        }
    }

    fun toggleFullscreen() {
        val next = !_uiState.value.isFullscreen
        prefs.edit().putBoolean(KasirConfig.KEY_FULLSCREEN, next).apply()
        _uiState.update { it.copy(isFullscreen = next) }
    }

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.keepScreenOn
        prefs.edit().putBoolean(KasirConfig.KEY_KEEP_SCREEN_ON, next).apply()
        _uiState.update { it.copy(keepScreenOn = next) }
    }

    fun openCalculatorSheet() {
        _uiState.update { it.copy(showCalculatorSheet = true) }
    }

    fun dismissCalculatorSheet() {
        _uiState.update { it.copy(showCalculatorSheet = false) }
    }

    // Printer settings & thermal printing
    fun openPrinterSheet() {
        refreshPairedPrinters()
        _uiState.update { it.copy(showPrinterSheet = true) }
    }

    fun dismissPrinterSheet() {
        _uiState.update { it.copy(showPrinterSheet = false) }
    }

    fun refreshPairedPrinters() {
        val (status, printers) = printerManager.loadPairedPrinters()
        _uiState.update { it.copy(bluetoothStatus = status, pairedPrinters = printers) }
    }

    fun selectPrinter(printer: PairedPrinter) {
        prefs.edit()
            .putString(KasirConfig.KEY_PRINTER_ADDRESS, printer.address)
            .putString(KasirConfig.KEY_PRINTER_NAME, printer.name)
            .apply()
        _uiState.update {
            it.copy(
                selectedPrinterAddress = printer.address,
                selectedPrinterName = printer.name
            )
        }
    }

    fun selectPaperWidth(width: PaperWidth) {
        prefs.edit().putInt(KasirConfig.KEY_PAPER_WIDTH, width.mm).apply()
        _uiState.update { it.copy(paperWidth = width) }
    }

    fun printTestReceipt() {
        val address = _uiState.value.selectedPrinterAddress
        if (address.isNullOrBlank()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.printer_not_selected))
            return
        }
        val bytes = EscPosFormatter.buildTestReceipt(_uiState.value.paperWidth)
        sendThermalBytes(address, bytes)
    }

    fun printThermalText(rawText: String) {
        val address = _uiState.value.selectedPrinterAddress
        if (address.isNullOrBlank()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.printer_not_selected))
            openPrinterSheet()
            return
        }
        if (rawText.isBlank()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.toast_no_page_text))
            return
        }
        val bytes = EscPosFormatter.buildTextReceipt(rawText, _uiState.value.paperWidth)
        sendThermalBytes(address, bytes)
    }

    private fun sendThermalBytes(address: String, bytes: ByteArray) {
        if (_uiState.value.isPrinting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPrinting = true) }
            val result = printerManager.sendBytes(address, bytes)
            _uiState.update { it.copy(isPrinting = false) }
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit(appContext.getString(R.string.printer_print_success))
                },
                onFailure = { err ->
                    val msg = err.message ?: "Koneksi terputus"
                    _snackbarMessages.tryEmit(
                        appContext.getString(R.string.printer_print_failed, msg)
                    )
                }
            )
        }
    }

    // Kiosk mode & PIN management
    fun requestEnterKioskMode() {
        _uiState.update { it.copy(showPrinterSheet = false) }
        if (pinManager.hasPin()) {
            prefs.edit().putBoolean(KasirConfig.KEY_KIOSK_LOCKED, true).apply()
            _uiState.update { it.copy(isKioskLocked = true) }
            _snackbarMessages.tryEmit(appContext.getString(R.string.kiosk_locked_toast))
        } else {
            pendingEnterKioskAfterPinSetup = true
            _uiState.update { it.copy(showSetPinDialog = true) }
        }
    }

    fun openSetPinDialog() {
        pendingEnterKioskAfterPinSetup = false
        _uiState.update { it.copy(showPrinterSheet = false, showSetPinDialog = true) }
    }

    fun dismissSetPinDialog() {
        pendingEnterKioskAfterPinSetup = false
        _uiState.update { it.copy(showSetPinDialog = false) }
    }

    fun saveKioskPin(pin: String) {
        pinManager.setPin(pin)
        val lockNow = pendingEnterKioskAfterPinSetup
        pendingEnterKioskAfterPinSetup = false
        if (lockNow) {
            prefs.edit().putBoolean(KasirConfig.KEY_KIOSK_LOCKED, true).apply()
        }
        _uiState.update {
            it.copy(
                hasKioskPin = true,
                showSetPinDialog = false,
                isKioskLocked = if (lockNow) true else it.isKioskLocked
            )
        }
        _snackbarMessages.tryEmit(
            appContext.getString(
                if (lockNow) R.string.kiosk_locked_toast else R.string.kiosk_pin_saved
            )
        )
    }

    fun clearKioskPin() {
        pinManager.clearPin()
        _uiState.update { it.copy(hasKioskPin = false, isKioskLocked = false) }
        _snackbarMessages.tryEmit(appContext.getString(R.string.kiosk_pin_cleared))
    }

    fun requestUnlockKiosk() {
        _uiState.update { it.copy(showUnlockKioskDialog = true) }
    }

    fun dismissUnlockKioskDialog() {
        _uiState.update { it.copy(showUnlockKioskDialog = false) }
    }

    fun verifyAndUnlockKiosk(pin: String): Boolean {
        val ok = pinManager.verifyPin(pin)
        if (ok) {
            prefs.edit().putBoolean(KasirConfig.KEY_KIOSK_LOCKED, false).apply()
            _uiState.update { it.copy(isKioskLocked = false, showUnlockKioskDialog = false) }
            _snackbarMessages.tryEmit(appContext.getString(R.string.kiosk_unlocked_toast))
        }
        return ok
    }

    fun notifyKioskLockedBackPressed() {
        _snackbarMessages.tryEmit(appContext.getString(R.string.kiosk_locked_toast))
    }

    // JS Dialogs
    fun showJsAlert(message: String, result: JsResult) {
        _uiState.update { it.copy(jsDialog = JsDialogState.Alert(message, result)) }
    }

    fun showJsConfirm(message: String, result: JsResult) {
        _uiState.update { it.copy(jsDialog = JsDialogState.Confirm(message, result)) }
    }

    fun dismissJsDialog(confirmed: Boolean) {
        val dialog = _uiState.value.jsDialog
        _uiState.update { it.copy(jsDialog = null) }
        when (dialog) {
            is JsDialogState.Alert -> dialog.result.confirm()
            is JsDialogState.Confirm -> if (confirmed) dialog.result.confirm() else dialog.result.cancel()
            null -> Unit
        }
    }

    private companion object {
        const val MAX_AUTO_RECOVERIES = 2
        const val RECONNECTED_BANNER_DURATION_MS = 3_000L
    }
}
