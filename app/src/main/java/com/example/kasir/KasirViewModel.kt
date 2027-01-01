package com.example.kasir

import android.app.Application
import android.content.Context
import android.webkit.JsResult
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.kasir.local.JudesKasirDatabase
import com.example.kasir.local.LocalMenuItemEntity
import com.example.kasir.local.LocalTransactionEntity
import com.example.kasir.local.LocalTransactionRepository
import com.example.kasir.local.OfflineReceiptFormatter
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.example.kasir.local.TransactionLineItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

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

data class SnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

data class ProtectedPinAction(
    val label: String,
    val onVerified: () -> Unit
)

sealed interface WebBluetoothCallbackEvent {
    data class Resolve(val requestId: String, val printerJson: String) : WebBluetoothCallbackEvent
    data class Reject(val requestId: String, val reason: String) : WebBluetoothCallbackEvent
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
    // Bluetooth & USB thermal printer state
    val printerMode: PrinterConnectionMode = PrinterConnectionMode.BLUETOOTH,
    val bluetoothStatus: BluetoothLoadStatus = BluetoothLoadStatus.Ready,
    val pairedPrinters: List<PairedPrinter> = emptyList(),
    val isScanningBluetooth: Boolean = false,
    val hasScannedBluetooth: Boolean = false,
    val discoveredPrinters: List<DiscoveredPrinter> = emptyList(),
    val bluetoothScanPermissionRequired: Boolean = false,
    val bondingPrinterAddress: String? = null,
    val selectedPrinterAddress: String? = null,
    val selectedPrinterName: String? = null,
    val usbPrinters: List<UsbPrinterInfo> = emptyList(),
    val selectedUsbDeviceName: String? = null,
    val selectedUsbDisplayName: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val printDarkness: PrintDarkness = PrintDarkness.NORMAL,
    val printFeedLines: Int = 4,
    val outletName: String = "",
    val hasLastPrintedReceipt: Boolean = false,
    val lastPrintedLabel: String = "",
    val lastPrintedTime: String = "",
    val isPrinting: Boolean = false,
    val pendingProtectedActionLabel: String? = null,
    // Store counter utility state
    val batteryStatus: BatteryStatus = BatteryStatus(),
    val showCalculatorSheet: Boolean = false,
    val showInstallGuideSheet: Boolean = false,
    val completedGuideSteps: Set<Int> = emptySet(),
    // Daily operations & readability state
    val textZoom: Int = 100,
    val showTextZoomDialog: Boolean = false,
    val showChecklistSheet: Boolean = false,
    val showCashDrawerSheet: Boolean = false,
    val showShiftNotesSheet: Boolean = false,
    val showToolboxSheet: Boolean = false,
    val showShiftScheduleDialog: Boolean = false,
    val showShiftRecapSheet: Boolean = false,
    val showWeeklyRecapSheet: Boolean = false,
    val showClearCacheConfirm: Boolean = false,
    val showPettyCashSheet: Boolean = false,
    val showCashierDialog: Boolean = false,
    val showBackupDialog: Boolean = false,
    val checklistDate: String = "",
    val openItems: List<ChecklistTask> = emptyList(),
    val closeItems: List<ChecklistTask> = emptyList(),
    val openChecksCompleted: Set<String> = emptySet(),
    val closeChecksCompleted: Set<String> = emptySet(),
    val drawerHistory: List<DrawerHistoryEntry> = emptyList(),
    val defaultModalAmount: Long = 0L,
    val pettyCashHistory: List<PettyCashEntry> = emptyList(),
    val savedCashiers: List<String> = emptyList(),
    val activeCashierName: String = "",
    val shiftNotesHistory: List<ShiftNoteHistoryEntry> = emptyList(),
    val shiftSchedule: ShiftScheduleConfig = ShiftScheduleConfig(),
    val shiftNoteText: String = "",
    val shiftNoteMeta: String = "",
    val shiftLabel: String = "",
    val clockText: String = "",
    val isNearShiftEnd: Boolean = false,
    val lowBatteryDismissed: Boolean = false,
    val shiftReminderDismissed: Boolean = false,
    // Dedicated Bluetooth picker for web "Pengaturan Printer Kasir"
    val showWebBtPickerDialog: Boolean = false,
    val webBtConnectingAddress: String? = null,
    val webBtConnectionError: String? = null,
    // Offline-first Room local transaction storage
    val showLocalTxSheet: Boolean = false,
    val localTransactions: List<LocalTransactionEntity> = emptyList(),
    val savedMenuItems: List<LocalMenuItemEntity> = emptyList(),
    // Permanent menu price & name overrides (never reset daily)
    val showMenuPriceSheet: Boolean = false,
    val menuPriceOverrides: List<MenuPriceOverride> = emptyList(),
    val scrapedWebMenuItems: List<ScrapedWebMenuItem> = emptyList()
)

class KasirViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = application.getSharedPreferences(KasirConfig.PREFS_NAME, Context.MODE_PRIVATE)
    private val pinManager = KioskPinManager(prefs)
    private val printerManager = ThermalPrinterManager(appContext)
    private val bluetoothScanner = BluetoothPrinterScanner(appContext)
    private val usbPrinterManager = UsbPrinterManager(appContext)
    private val networkMonitor = NetworkMonitor(appContext)
    private val batteryMonitor = BatteryMonitor(appContext)
    private val localTxRepo = LocalTransactionRepository(
        JudesKasirDatabase.getInstance(appContext).localTransactionDao()
    )

    private val rawEscPosBuffer = ByteArrayOutputStream()
    private val rawEscPosLock = Any()
    private val printQueueLock = Any()
    private val pendingPrintQueue = ArrayDeque<Pair<ByteArray, String>>()
    private var printWorkerJob: Job? = null
    private var rawFlushJob: Job? = null
    private var rawBufferFirstChunkAtMs: Long = 0L
    private var scanTimeoutJob: Job? = null
    private var lastPrintedBytes: ByteArray? = null
    private var lastPrintErrorMsg: String = ""
    private var lastPrintErrorAtMs: Long = 0L
    private var pendingProtectedAction: ProtectedPinAction? = null
    private var pendingWebBtRequestId: String? = null

    private var pendingEnterKioskAfterPinSetup = false
    private var sawOfflineState = false

    private val _uiState = MutableStateFlow(
        KasirUiState(
            isFullscreen = prefs.getBoolean(KasirConfig.KEY_FULLSCREEN, false),
            isKioskLocked = prefs.getBoolean(KasirConfig.KEY_KIOSK_LOCKED, false) && pinManager.hasPin(),
            hasKioskPin = pinManager.hasPin(),
            keepScreenOn = prefs.getBoolean(KasirConfig.KEY_KEEP_SCREEN_ON, true),
            isOnline = networkMonitor.isCurrentlyOnline(),
            printerMode = PrinterConnectionMode.fromName(
                prefs.getString(KasirConfig.KEY_PRINTER_MODE, null)
            ),
            selectedPrinterAddress = prefs.getString(KasirConfig.KEY_PRINTER_ADDRESS, null),
            selectedPrinterName = prefs.getString(KasirConfig.KEY_PRINTER_NAME, null),
            selectedUsbDeviceName = prefs.getString(KasirConfig.KEY_USB_DEVICE_NAME, null),
            selectedUsbDisplayName = prefs.getString(KasirConfig.KEY_USB_DISPLAY_NAME, null),
            paperWidth = PaperWidth.fromMm(prefs.getInt(KasirConfig.KEY_PAPER_WIDTH, 58)),
            printDarkness = PrintDarkness.fromName(prefs.getString(KasirConfig.KEY_PRINT_DARKNESS, null)),
            printFeedLines = prefs.getInt(KasirConfig.KEY_PRINT_FEED_LINES, 4).coerceIn(1, 8),
            outletName = prefs.getString(KasirConfig.KEY_OUTLET_NAME, "").orEmpty().trim(),
            batteryStatus = batteryMonitor.currentStatus(),
            completedGuideSteps = prefs.getStringSet(KasirConfig.KEY_INSTALL_GUIDE_DONE, emptySet())
                .orEmpty()
                .mapNotNull { it.toIntOrNull() }
                .toSet(),
            textZoom = prefs.getInt(KasirConfig.KEY_TEXT_ZOOM, 100).coerceIn(85, 125),
            checklistDate = todayIsoDate(),
            openItems = loadChecklistItems(isOpening = true),
            closeItems = loadChecklistItems(isOpening = false),
            openChecksCompleted = loadDailyChecks(KasirConfig.KEY_OPEN_CHECKS),
            closeChecksCompleted = loadDailyChecks(KasirConfig.KEY_CLOSE_CHECKS),
            drawerHistory = loadDrawerHistory(),
            defaultModalAmount = prefs.getLong(KasirConfig.KEY_DEFAULT_MODAL_AMOUNT, 0L).coerceAtLeast(0L),
            pettyCashHistory = loadPettyCashHistory(),
            savedCashiers = CashierListCodec.decode(prefs.getString(KasirConfig.KEY_CASHIER_LIST, null)),
            activeCashierName = prefs.getString(KasirConfig.KEY_CASHIER_NAME, "").orEmpty().trim(),
            shiftNotesHistory = loadShiftNotesHistory(),
            shiftSchedule = loadShiftSchedule(),
            shiftNoteText = prefs.getString(KasirConfig.KEY_SHIFT_NOTE, "").orEmpty(),
            shiftNoteMeta = prefs.getString(KasirConfig.KEY_SHIFT_NOTE_META, "").orEmpty(),
            shiftLabel = currentShiftLabel(loadShiftSchedule()),
            clockText = currentClockText(),
            isNearShiftEnd = isCurrentlyNearShiftEnd(loadShiftSchedule()),
            menuPriceOverrides = MenuPriceOverrideCodec.decode(
                prefs.getString(KasirConfig.KEY_MENU_PRICE_OVERRIDES, null)
            )
        )
    )
    val uiState: StateFlow<KasirUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    private fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(SnackbarEvent(message = message))
    }

    private val _autoReloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoReloadEvents: SharedFlow<Unit> = _autoReloadEvents.asSharedFlow()

    private val _webBtCallbackEvents = MutableSharedFlow<WebBluetoothCallbackEvent>(extraBufferCapacity = 4)
    val webBtCallbackEvents: SharedFlow<WebBluetoothCallbackEvent> = _webBtCallbackEvents.asSharedFlow()

    private val _menuOverridesPushEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val menuOverridesPushEvents: SharedFlow<String> = _menuOverridesPushEvents.asSharedFlow()

    init {
        refreshPairedPrinters()
        refreshUsbPrinters()
        observeNetworkStatus()
        observeBatteryStatus()
        observeClockAndShift()
        observeLocalTransactions()
    }

    private fun observeLocalTransactions() {
        viewModelScope.launch {
            localTxRepo.allTransactions.collect { list ->
                _uiState.update { it.copy(localTransactions = list) }
            }
        }
        viewModelScope.launch {
            localTxRepo.savedMenuItems.collect { items ->
                _uiState.update { it.copy(savedMenuItems = items) }
            }
        }
    }

    private fun observeClockAndShift() {
        viewModelScope.launch {
            while (true) {
                val today = todayIsoDate()
                _uiState.update { state ->
                    val nearEnd = isCurrentlyNearShiftEnd(state.shiftSchedule)
                    val dateChanged = state.checklistDate != today
                    if (dateChanged) {
                        prefs.edit()
                            .putString(KasirConfig.KEY_SHIFT_DATE, today)
                            .remove(KasirConfig.KEY_OPEN_CHECKS)
                            .remove(KasirConfig.KEY_CLOSE_CHECKS)
                            .apply()
                    }
                    state.copy(
                        shiftLabel = currentShiftLabel(state.shiftSchedule),
                        clockText = currentClockText(),
                        isNearShiftEnd = nearEnd,
                        shiftReminderDismissed = if (!nearEnd) false else state.shiftReminderDismissed,
                        checklistDate = today,
                        openChecksCompleted = if (dateChanged) emptySet() else state.openChecksCompleted,
                        closeChecksCompleted = if (dateChanged) emptySet() else state.closeChecksCompleted
                    )
                }
                delay(CLOCK_REFRESH_INTERVAL_MS)
            }
        }
    }

    private fun todayIsoDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun currentClockText(): String =
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

    private fun currentDateTimeLabel(): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

    private fun loadShiftSchedule(): ShiftScheduleConfig =
        ShiftScheduleConfigCodec.decode(prefs.getString(KasirConfig.KEY_SHIFT_SCHEDULE, null))

    private fun isCurrentlyNearShiftEnd(schedule: ShiftScheduleConfig = _uiState.value.shiftSchedule): Boolean {
        val cal = Calendar.getInstance()
        return ShiftScheduleHelper.isNearShiftEnd(
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            config = schedule
        )
    }

    private fun currentShiftLabel(schedule: ShiftScheduleConfig = _uiState.value.shiftSchedule): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return ShiftScheduleHelper.resolveActiveShift(hour, schedule).label
    }

    private fun defaultChecklistItems(isOpening: Boolean): List<ChecklistTask> {
        return if (isOpening) {
            listOf(
                ChecklistTask("open_1", appContext.getString(R.string.open_item_1)),
                ChecklistTask("open_2", appContext.getString(R.string.open_item_2)),
                ChecklistTask("open_3", appContext.getString(R.string.open_item_3)),
                ChecklistTask("open_4", appContext.getString(R.string.open_item_4)),
                ChecklistTask("open_5", appContext.getString(R.string.open_item_5))
            )
        } else {
            listOf(
                ChecklistTask("close_1", appContext.getString(R.string.close_item_1)),
                ChecklistTask("close_2", appContext.getString(R.string.close_item_2)),
                ChecklistTask("close_3", appContext.getString(R.string.close_item_3)),
                ChecklistTask("close_4", appContext.getString(R.string.close_item_4)),
                ChecklistTask("close_5", appContext.getString(R.string.close_item_5))
            )
        }
    }

    private fun loadChecklistItems(isOpening: Boolean): List<ChecklistTask> {
        val key = if (isOpening) KasirConfig.KEY_OPEN_ITEMS else KasirConfig.KEY_CLOSE_ITEMS
        val decoded = ChecklistStorageCodec.decode(prefs.getString(key, null))
        return decoded ?: defaultChecklistItems(isOpening)
    }

    private fun loadDailyChecks(key: String): Set<String> {
        val today = todayIsoDate()
        val storedDate = prefs.getString(KasirConfig.KEY_SHIFT_DATE, null)
        if (storedDate != today) {
            prefs.edit()
                .putString(KasirConfig.KEY_SHIFT_DATE, today)
                .remove(KasirConfig.KEY_OPEN_CHECKS)
                .remove(KasirConfig.KEY_CLOSE_CHECKS)
                .apply()
            return emptySet()
        }
        return prefs.getStringSet(key, emptySet())
            .orEmpty()
            .map { raw ->
                // Migrate legacy numeric IDs ("1".."5") gracefully to string IDs
                if (raw.all { it.isDigit() }) {
                    val prefix = if (key == KasirConfig.KEY_OPEN_CHECKS) "open_" else "close_"
                    "$prefix$raw"
                } else {
                    raw
                }
            }
            .toSet()
    }

    private fun loadDrawerHistory(): List<DrawerHistoryEntry> {
        val raw = prefs.getString(KasirConfig.KEY_DRAWER_HISTORY, null)
        val pruned = DrawerHistoryCodec.decode(raw)
        if (!raw.isNullOrBlank()) {
            prefs.edit()
                .putString(KasirConfig.KEY_DRAWER_HISTORY, DrawerHistoryCodec.encode(pruned))
                .apply()
        }
        return pruned
    }

    private fun loadShiftNotesHistory(): List<ShiftNoteHistoryEntry> {
        val raw = prefs.getString(KasirConfig.KEY_SHIFT_NOTES_HISTORY, null)
        val pruned = ShiftNoteHistoryCodec.decode(raw)
        if (!raw.isNullOrBlank()) {
            prefs.edit()
                .putString(KasirConfig.KEY_SHIFT_NOTES_HISTORY, ShiftNoteHistoryCodec.encode(pruned))
                .apply()
        }
        return pruned
    }

    private fun loadPettyCashHistory(): List<PettyCashEntry> {
        val raw = prefs.getString(KasirConfig.KEY_PETTY_CASH_HISTORY, null)
        val pruned = PettyCashCodec.decode(raw)
        if (!raw.isNullOrBlank()) {
            prefs.edit()
                .putString(KasirConfig.KEY_PETTY_CASH_HISTORY, PettyCashCodec.encode(pruned))
                .apply()
        }
        return pruned
    }

    private fun observeBatteryStatus() {
        viewModelScope.launch {
            batteryMonitor.batteryStatus.collect { status ->
                _uiState.update { state ->
                    state.copy(
                        batteryStatus = status,
                        lowBatteryDismissed = if (!status.isLow) false else state.lowBatteryDismissed
                    )
                }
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

    fun openInstallGuideSheet() {
        _uiState.update { it.copy(showInstallGuideSheet = true) }
    }

    fun dismissInstallGuideSheet() {
        _uiState.update { it.copy(showInstallGuideSheet = false) }
    }

    fun toggleInstallGuideStep(stepNumber: Int) {
        _uiState.update { state ->
            val updated = state.completedGuideSteps.toMutableSet().apply {
                if (!add(stepNumber)) remove(stepNumber)
            }.toSet()
            prefs.edit()
                .putStringSet(
                    KasirConfig.KEY_INSTALL_GUIDE_DONE,
                    updated.map { it.toString() }.toSet()
                )
                .apply()
            state.copy(completedGuideSteps = updated)
        }
    }

    fun resetInstallGuide() {
        prefs.edit().remove(KasirConfig.KEY_INSTALL_GUIDE_DONE).apply()
        _uiState.update { it.copy(completedGuideSteps = emptySet()) }
    }

    fun showMessage(message: String) {
        emitMessage(message)
    }

    // Text zoom (85% - 125%)
    fun openTextZoomDialog() {
        _uiState.update { it.copy(showTextZoomDialog = true) }
    }

    fun dismissTextZoomDialog() {
        _uiState.update { it.copy(showTextZoomDialog = false) }
    }

    fun applyTextZoom(zoom: Int) {
        val clamped = zoom.coerceIn(85, 125)
        prefs.edit().putInt(KasirConfig.KEY_TEXT_ZOOM, clamped).apply()
        _uiState.update { it.copy(textZoom = clamped, showTextZoomDialog = false) }
    }

    // Daily Opening / Closing Shift Checklist (customizable SOP items)
    fun openChecklistSheet() {
        _uiState.update { it.copy(showChecklistSheet = true) }
    }

    fun dismissChecklistSheet() {
        _uiState.update { it.copy(showChecklistSheet = false) }
    }

    fun toggleChecklistItem(isOpening: Boolean, itemId: String) {
        val key = if (isOpening) KasirConfig.KEY_OPEN_CHECKS else KasirConfig.KEY_CLOSE_CHECKS
        val today = todayIsoDate()
        _uiState.update { state ->
            val source = if (isOpening) state.openChecksCompleted else state.closeChecksCompleted
            val updated = source.toMutableSet().apply {
                if (!add(itemId)) remove(itemId)
            }.toSet()
            prefs.edit()
                .putString(KasirConfig.KEY_SHIFT_DATE, today)
                .putStringSet(key, updated)
                .apply()
            if (isOpening) {
                state.copy(checklistDate = today, openChecksCompleted = updated)
            } else {
                state.copy(checklistDate = today, closeChecksCompleted = updated)
            }
        }
    }

    fun addChecklistItem(isOpening: Boolean, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val itemsKey = if (isOpening) KasirConfig.KEY_OPEN_ITEMS else KasirConfig.KEY_CLOSE_ITEMS
        val prefix = if (isOpening) "open_custom_" else "close_custom_"
        val newTask = ChecklistTask(
            id = "$prefix${UUID.randomUUID().toString().take(8)}",
            title = clean
        )
        _uiState.update { state ->
            val updated = (if (isOpening) state.openItems else state.closeItems) + newTask
            prefs.edit()
                .putString(itemsKey, ChecklistStorageCodec.encode(updated))
                .apply()
            if (isOpening) state.copy(openItems = updated) else state.copy(closeItems = updated)
        }
    }

    fun deleteChecklistItem(isOpening: Boolean, itemId: String) {
        val itemsKey = if (isOpening) KasirConfig.KEY_OPEN_ITEMS else KasirConfig.KEY_CLOSE_ITEMS
        val checksKey = if (isOpening) KasirConfig.KEY_OPEN_CHECKS else KasirConfig.KEY_CLOSE_CHECKS
        _uiState.update { state ->
            val updatedItems = (if (isOpening) state.openItems else state.closeItems)
                .filterNot { it.id == itemId }
            val updatedChecks = (if (isOpening) state.openChecksCompleted else state.closeChecksCompleted)
                .filterNot { it == itemId }
                .toSet()
            prefs.edit()
                .putString(itemsKey, ChecklistStorageCodec.encode(updatedItems))
                .putStringSet(checksKey, updatedChecks)
                .apply()
            if (isOpening) {
                state.copy(openItems = updatedItems, openChecksCompleted = updatedChecks)
            } else {
                state.copy(closeItems = updatedItems, closeChecksCompleted = updatedChecks)
            }
        }
    }

    fun restoreDefaultChecklistItems(isOpening: Boolean) {
        val itemsKey = if (isOpening) KasirConfig.KEY_OPEN_ITEMS else KasirConfig.KEY_CLOSE_ITEMS
        val checksKey = if (isOpening) KasirConfig.KEY_OPEN_CHECKS else KasirConfig.KEY_CLOSE_CHECKS
        val defaults = defaultChecklistItems(isOpening)
        prefs.edit()
            .remove(itemsKey)
            .remove(checksKey)
            .apply()
        _uiState.update { state ->
            if (isOpening) {
                state.copy(openItems = defaults, openChecksCompleted = emptySet())
            } else {
                state.copy(closeItems = defaults, closeChecksCompleted = emptySet())
            }
        }
    }

    fun resetChecklistTab(isOpening: Boolean) {
        val key = if (isOpening) KasirConfig.KEY_OPEN_CHECKS else KasirConfig.KEY_CLOSE_CHECKS
        prefs.edit().remove(key).apply()
        _uiState.update { state ->
            if (isOpening) state.copy(openChecksCompleted = emptySet())
            else state.copy(closeChecksCompleted = emptySet())
        }
    }

    // End-of-shift Cash Drawer Counter & 7-day local history
    fun openCashDrawerSheet() {
        _uiState.update { it.copy(showCashDrawerSheet = true) }
    }

    fun dismissCashDrawerSheet() {
        _uiState.update { it.copy(showCashDrawerSheet = false) }
    }

    fun saveDefaultModalAmount(amount: Long, showToast: Boolean = true) {
        val safeAmount = amount.coerceAtLeast(0L)
        prefs.edit().putLong(KasirConfig.KEY_DEFAULT_MODAL_AMOUNT, safeAmount).apply()
        _uiState.update { it.copy(defaultModalAmount = safeAmount) }
        if (showToast) {
            if (safeAmount > 0L) {
                val nf = java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
                emitMessage(
                    appContext.getString(R.string.drawer_modal_saved_toast, "Rp${nf.format(safeAmount)}")
                )
            } else {
                emitMessage(appContext.getString(R.string.drawer_modal_cleared_toast))
            }
        }
    }

    fun saveDrawerHistory(
        totalCash: Long,
        modalAmount: Long,
        netCash: Long,
        summaryText: String,
        expectedCash: Long? = null,
        variance: Long? = null,
        qrisTotal: Long = 0L,
        transferTotal: Long = 0L
    ) {
        val nowMs = System.currentTimeMillis()
        val safeModal = modalAmount.coerceAtLeast(0L)
        val entry = DrawerHistoryEntry(
            id = UUID.randomUUID().toString().take(8),
            timestampMs = nowMs,
            dateTimeLabel = currentDateTimeLabel(),
            shiftLabel = currentShiftLabel(),
            totalCash = totalCash,
            modalAmount = safeModal,
            netCash = netCash,
            summaryText = summaryText,
            expectedCash = expectedCash,
            variance = variance,
            qrisTotal = qrisTotal.coerceAtLeast(0L),
            transferTotal = transferTotal.coerceAtLeast(0L)
        )
        _uiState.update { state ->
            val updated = DrawerHistoryCodec.pruneToSevenDays(listOf(entry) + state.drawerHistory, nowMs)
            val nextDefaultModal = if (safeModal > 0L) safeModal else state.defaultModalAmount
            val editor = prefs.edit()
                .putString(KasirConfig.KEY_DRAWER_HISTORY, DrawerHistoryCodec.encode(updated))
            if (safeModal > 0L && safeModal != state.defaultModalAmount) {
                editor.putLong(KasirConfig.KEY_DEFAULT_MODAL_AMOUNT, nextDefaultModal)
            }
            editor.apply()
            state.copy(drawerHistory = updated, defaultModalAmount = nextDefaultModal)
        }
        emitMessage(appContext.getString(R.string.drawer_saved_toast))
    }

    fun deleteDrawerHistory(entryId: String) {
        _uiState.update { state ->
            val updated = state.drawerHistory.filterNot { it.id == entryId }
            prefs.edit()
                .putString(KasirConfig.KEY_DRAWER_HISTORY, DrawerHistoryCodec.encode(updated))
                .apply()
            state.copy(drawerHistory = updated)
        }
        emitMessage(appContext.getString(R.string.drawer_history_deleted))
    }

    // Toolbox Hub
    fun openToolboxSheet() {
        _uiState.update { it.copy(showToolboxSheet = true) }
    }

    fun dismissToolboxSheet() {
        _uiState.update { it.copy(showToolboxSheet = false) }
    }

    // Shift schedule customization
    fun openShiftScheduleDialog() {
        _uiState.update { it.copy(showShiftScheduleDialog = true) }
    }

    fun dismissShiftScheduleDialog() {
        _uiState.update { it.copy(showShiftScheduleDialog = false) }
    }

    fun saveShiftSchedule(config: ShiftScheduleConfig) {
        prefs.edit()
            .putString(KasirConfig.KEY_SHIFT_SCHEDULE, ShiftScheduleConfigCodec.encode(config))
            .apply()
        _uiState.update {
            it.copy(
                shiftSchedule = config,
                shiftLabel = currentShiftLabel(config),
                isNearShiftEnd = isCurrentlyNearShiftEnd(config),
                shiftReminderDismissed = false,
                showShiftScheduleDialog = false
            )
        }
        emitMessage(appContext.getString(R.string.shift_saved_toast))
    }

    // Combined end-of-shift recap report
    fun openShiftRecapSheet() {
        _uiState.update { it.copy(showShiftRecapSheet = true) }
    }

    fun dismissShiftRecapSheet() {
        _uiState.update { it.copy(showShiftRecapSheet = false) }
    }

    fun buildCombinedShiftRecap(): String {
        val state = _uiState.value
        val openIds = state.openItems.map { it.id }.toSet()
        val closeIds = state.closeItems.map { it.id }.toSet()
        val today = todayIsoDate()
        return ShiftRecapBuilder.buildCombinedReport(
            shiftLabel = state.shiftLabel,
            dateTimeLabel = currentDateTimeLabel(),
            openDone = state.openChecksCompleted.count { it in openIds },
            openTotal = state.openItems.size,
            closeDone = state.closeChecksCompleted.count { it in closeIds },
            closeTotal = state.closeItems.size,
            latestDrawer = state.drawerHistory.firstOrNull(),
            latestNote = state.shiftNoteText,
            latestNoteMeta = state.shiftNoteMeta,
            cashierName = state.activeCashierName,
            pettyCashToday = state.pettyCashHistory.filter { it.dateIso == today },
            outletName = state.outletName
        )
    }

    // 7-day weekly recap report
    fun openWeeklyRecapSheet() {
        _uiState.update { it.copy(showWeeklyRecapSheet = true) }
    }

    fun dismissWeeklyRecapSheet() {
        _uiState.update { it.copy(showWeeklyRecapSheet = false) }
    }

    fun buildWeeklyRecapSummary(): WeeklyRecapSummary {
        val state = _uiState.value
        return WeeklyRecapBuilder.build(
            drawerEntries = state.drawerHistory,
            pettyEntries = state.pettyCashHistory,
            generatedAtLabel = currentDateTimeLabel(),
            cashierName = state.activeCashierName,
            outletName = state.outletName
        )
    }

    // Petty Cash (kas keluar kecil dari laci)
    fun openPettyCashSheet() {
        _uiState.update { it.copy(showPettyCashSheet = true) }
    }

    fun dismissPettyCashSheet() {
        _uiState.update { it.copy(showPettyCashSheet = false) }
    }

    fun addPettyCashEntry(note: String, amount: Long) {
        val clean = note.trim()
        if (clean.isEmpty() || amount <= 0L) return
        val nowMs = System.currentTimeMillis()
        val entry = PettyCashEntry(
            id = UUID.randomUUID().toString().take(8),
            timestampMs = nowMs,
            dateIso = todayIsoDate(),
            timeLabel = currentClockText(),
            shiftLabel = currentShiftLabel(),
            cashierName = _uiState.value.activeCashierName,
            note = clean,
            amount = amount
        )
        _uiState.update { state ->
            val updated = PettyCashCodec.pruneToSevenDays(listOf(entry) + state.pettyCashHistory, nowMs)
            prefs.edit()
                .putString(KasirConfig.KEY_PETTY_CASH_HISTORY, PettyCashCodec.encode(updated))
                .apply()
            state.copy(pettyCashHistory = updated)
        }
        emitMessage(appContext.getString(R.string.petty_saved_toast))
    }

    fun deletePettyCashEntry(entryId: String) {
        _uiState.update { state ->
            val updated = state.pettyCashHistory.filterNot { it.id == entryId }
            prefs.edit()
                .putString(KasirConfig.KEY_PETTY_CASH_HISTORY, PettyCashCodec.encode(updated))
                .apply()
            state.copy(pettyCashHistory = updated)
        }
        emitMessage(appContext.getString(R.string.petty_deleted_toast))
    }

    // Active cashier profile & roster
    fun openCashierDialog() {
        _uiState.update { it.copy(showCashierDialog = true) }
    }

    fun dismissCashierDialog() {
        _uiState.update { it.copy(showCashierDialog = false) }
    }

    fun addCashierName(rawName: String) {
        val clean = rawName.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            val updated = if (state.savedCashiers.any { it.equals(clean, ignoreCase = true) }) {
                state.savedCashiers
            } else {
                state.savedCashiers + clean
            }
            prefs.edit()
                .putString(KasirConfig.KEY_CASHIER_LIST, CashierListCodec.encode(updated))
                .putString(KasirConfig.KEY_CASHIER_NAME, clean)
                .apply()
            state.copy(savedCashiers = updated, activeCashierName = clean)
        }
        emitMessage(appContext.getString(R.string.cashier_saved_toast, clean))
    }

    fun selectActiveCashier(name: String) {
        val clean = name.trim()
        prefs.edit().putString(KasirConfig.KEY_CASHIER_NAME, clean).apply()
        _uiState.update { it.copy(activeCashierName = clean) }
        val msg = if (clean.isEmpty()) {
            appContext.getString(R.string.cashier_cleared_toast)
        } else {
            appContext.getString(R.string.cashier_saved_toast, clean)
        }
        emitMessage(msg)
    }

    fun deleteCashierName(name: String) {
        _uiState.update { state ->
            val updated = state.savedCashiers.filterNot { it.equals(name, ignoreCase = true) }
            val nextActive = if (state.activeCashierName.equals(name, ignoreCase = true)) {
                ""
            } else {
                state.activeCashierName
            }
            prefs.edit()
                .putString(KasirConfig.KEY_CASHIER_LIST, CashierListCodec.encode(updated))
                .putString(KasirConfig.KEY_CASHIER_NAME, nextActive)
                .apply()
            state.copy(savedCashiers = updated, activeCashierName = nextActive)
        }
    }

    // Copy/paste local settings backup & restore
    fun openBackupDialog() {
        _uiState.update { it.copy(showBackupDialog = true) }
    }

    fun dismissBackupDialog() {
        _uiState.update { it.copy(showBackupDialog = false) }
    }

    fun exportSettingsBackupJson(): String {
        val state = _uiState.value
        return SettingsBackupCodec.encode(
            SettingsBackupData(
                openItems = state.openItems,
                closeItems = state.closeItems,
                shiftSchedule = state.shiftSchedule,
                cashierNames = state.savedCashiers,
                activeCashierName = state.activeCashierName,
                textZoom = state.textZoom,
                defaultModalAmount = state.defaultModalAmount,
                outletName = state.outletName,
                menuPriceOverrides = state.menuPriceOverrides
            )
        )
    }

    fun restoreSettingsBackup(data: SettingsBackupData) {
        val editor = prefs.edit()
        val state = _uiState.value
        val nextOpen = data.openItems ?: state.openItems
        val nextClose = data.closeItems ?: state.closeItems
        val nextSchedule = data.shiftSchedule ?: state.shiftSchedule
        val nextCashiers = data.cashierNames ?: state.savedCashiers
        val nextActiveCashier = data.activeCashierName.trim()
        val nextZoom = data.textZoom.coerceIn(85, 125)
        val nextDefaultModal = data.defaultModalAmount?.coerceAtLeast(0L) ?: state.defaultModalAmount
        val nextOutletName = data.outletName?.trim() ?: state.outletName
        val nextMenuOverrides = data.menuPriceOverrides ?: state.menuPriceOverrides

        if (data.openItems != null) {
            editor.putString(KasirConfig.KEY_OPEN_ITEMS, ChecklistStorageCodec.encode(nextOpen))
        }
        if (data.closeItems != null) {
            editor.putString(KasirConfig.KEY_CLOSE_ITEMS, ChecklistStorageCodec.encode(nextClose))
        }
        if (data.shiftSchedule != null) {
            editor.putString(KasirConfig.KEY_SHIFT_SCHEDULE, ShiftScheduleConfigCodec.encode(nextSchedule))
        }
        if (data.cashierNames != null) {
            editor.putString(KasirConfig.KEY_CASHIER_LIST, CashierListCodec.encode(nextCashiers))
        }
        if (data.defaultModalAmount != null) {
            editor.putLong(KasirConfig.KEY_DEFAULT_MODAL_AMOUNT, nextDefaultModal)
        }
        if (data.outletName != null) {
            editor.putString(KasirConfig.KEY_OUTLET_NAME, nextOutletName)
        }
        if (data.menuPriceOverrides != null) {
            val encodedOverrides = MenuPriceOverrideCodec.encode(nextMenuOverrides)
            editor.putString(KasirConfig.KEY_MENU_PRICE_OVERRIDES, encodedOverrides)
            _menuOverridesPushEvents.tryEmit(encodedOverrides)
            viewModelScope.launch {
                nextMenuOverrides.forEach { item ->
                    localTxRepo.saveMenuItem(item.effectiveName, item.customPrice)
                }
            }
        }
        editor.putString(KasirConfig.KEY_CASHIER_NAME, nextActiveCashier)
        editor.putInt(KasirConfig.KEY_TEXT_ZOOM, nextZoom)
        editor.apply()

        _uiState.update {
            it.copy(
                openItems = nextOpen,
                closeItems = nextClose,
                shiftSchedule = nextSchedule,
                shiftLabel = currentShiftLabel(nextSchedule),
                isNearShiftEnd = isCurrentlyNearShiftEnd(nextSchedule),
                savedCashiers = nextCashiers,
                activeCashierName = nextActiveCashier,
                textZoom = nextZoom,
                defaultModalAmount = nextDefaultModal,
                outletName = nextOutletName,
                menuPriceOverrides = nextMenuOverrides,
                showBackupDialog = false
            )
        }
        emitMessage(appContext.getString(R.string.backup_restored_toast))
    }

    // Clear cache confirmation dialog
    fun requestClearCacheConfirm() {
        _uiState.update { it.copy(showClearCacheConfirm = true) }
    }

    fun dismissClearCacheConfirm() {
        _uiState.update { it.copy(showClearCacheConfirm = false) }
    }

    // Shift handover notes + 7-day history
    fun openShiftNotesSheet() {
        _uiState.update { it.copy(showShiftNotesSheet = true) }
    }

    fun dismissShiftNotesSheet() {
        _uiState.update { it.copy(showShiftNotesSheet = false) }
    }

    fun saveShiftNote(noteText: String) {
        val clean = noteText.trim()
        if (clean.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val shift = currentShiftLabel()
        val dtLabel = currentDateTimeLabel()
        val cashier = _uiState.value.activeCashierName
        val meta = if (cashier.isNotBlank()) "$shift · $cashier · $dtLabel" else "$shift · $dtLabel"
        val entry = ShiftNoteHistoryEntry(
            id = UUID.randomUUID().toString().take(8),
            timestampMs = nowMs,
            dateTimeLabel = dtLabel,
            shiftLabel = shift,
            noteText = clean,
            cashierName = cashier
        )
        _uiState.update { state ->
            val updatedHistory = ShiftNoteHistoryCodec.pruneToSevenDays(
                listOf(entry) + state.shiftNotesHistory,
                nowMs
            )
            prefs.edit()
                .putString(KasirConfig.KEY_SHIFT_NOTE, clean)
                .putString(KasirConfig.KEY_SHIFT_NOTE_META, meta)
                .putString(
                    KasirConfig.KEY_SHIFT_NOTES_HISTORY,
                    ShiftNoteHistoryCodec.encode(updatedHistory)
                )
                .apply()
            state.copy(
                shiftNoteText = clean,
                shiftNoteMeta = meta,
                shiftNotesHistory = updatedHistory
            )
        }
        emitMessage(appContext.getString(R.string.notes_saved_toast))
    }

    fun clearShiftNote() {
        prefs.edit()
            .remove(KasirConfig.KEY_SHIFT_NOTE)
            .remove(KasirConfig.KEY_SHIFT_NOTE_META)
            .apply()
        _uiState.update { it.copy(shiftNoteText = "", shiftNoteMeta = "") }
    }

    fun deleteShiftNoteHistory(entryId: String) {
        _uiState.update { state ->
            val updated = state.shiftNotesHistory.filterNot { it.id == entryId }
            prefs.edit()
                .putString(
                    KasirConfig.KEY_SHIFT_NOTES_HISTORY,
                    ShiftNoteHistoryCodec.encode(updated)
                )
                .apply()
            state.copy(shiftNotesHistory = updated)
        }
        emitMessage(appContext.getString(R.string.notes_history_deleted))
    }

    // Dismissible operational alerts
    fun dismissLowBatteryAlert() {
        _uiState.update { it.copy(lowBatteryDismissed = true) }
    }

    fun dismissShiftReminder() {
        _uiState.update { it.copy(shiftReminderDismissed = true) }
    }

    // Printer settings & thermal printing (Bluetooth SPP + USB OTG + Web Bridge)
    fun hasActivePrinter(): Boolean {
        val s = _uiState.value
        return when (s.printerMode) {
            PrinterConnectionMode.BLUETOOTH -> !s.selectedPrinterAddress.isNullOrBlank()
            PrinterConnectionMode.USB -> !s.selectedUsbDeviceName.isNullOrBlank()
        }
    }

    fun openPrinterSheet() {
        refreshPairedPrinters()
        refreshUsbPrinters()
        _uiState.update { it.copy(showPrinterSheet = true) }
    }

    fun dismissPrinterSheet() {
        releaseBluetoothScanner()
        _uiState.update { it.copy(showPrinterSheet = false) }
    }

    fun selectPrinterMode(mode: PrinterConnectionMode) {
        prefs.edit().putString(KasirConfig.KEY_PRINTER_MODE, mode.name).apply()
        _uiState.update { it.copy(printerMode = mode) }
        if (mode == PrinterConnectionMode.USB) {
            releaseBluetoothScanner()
            refreshUsbPrinters()
        } else {
            refreshPairedPrinters()
        }
    }

    fun refreshPairedPrinters() {
        val (status, printers) = printerManager.loadPairedPrinters()
        val needsScanPerm = !bluetoothScanner.hasScanPermissions()
        _uiState.update {
            it.copy(
                bluetoothStatus = status,
                pairedPrinters = printers,
                bluetoothScanPermissionRequired = needsScanPerm
            )
        }
    }

    fun requiredBluetoothScanPermissions(): Array<String> =
        bluetoothScanner.requiredScanPermissions()

    fun hasBluetoothScanPermissions(): Boolean =
        bluetoothScanner.hasScanPermissions()

    fun startBluetoothScan() {
        when (val status = bluetoothScanner.isAdapterReady()) {
            BluetoothLoadStatus.Unsupported,
            BluetoothLoadStatus.BluetoothDisabled -> {
                _uiState.update {
                    it.copy(
                        bluetoothStatus = status,
                        isScanningBluetooth = false
                    )
                }
            }
            BluetoothLoadStatus.PermissionRequired -> {
                _uiState.update {
                    it.copy(
                        bluetoothScanPermissionRequired = true,
                        isScanningBluetooth = false
                    )
                }
            }
            BluetoothLoadStatus.Ready -> {
                refreshPairedPrinters()
                val activeBonding = _uiState.value.bondingPrinterAddress
                _uiState.update { state ->
                    val kept = if (activeBonding != null) {
                        state.discoveredPrinters.filter { it.address.equals(activeBonding, ignoreCase = true) }
                    } else {
                        emptyList()
                    }
                    state.copy(
                        bluetoothScanPermissionRequired = false,
                        isScanningBluetooth = true,
                        hasScannedBluetooth = true,
                        discoveredPrinters = kept
                    )
                }
                val started = bluetoothScanner.startDiscovery(::handleBluetoothScanEvent)
                if (!started) {
                    _uiState.update { it.copy(isScanningBluetooth = false) }
                    emitMessage(appContext.getString(R.string.printer_scan_failed))
                    return
                }
                scanTimeoutJob?.cancel()
                scanTimeoutJob = viewModelScope.launch {
                    delay(BLUETOOTH_SCAN_TIMEOUT_MS)
                    stopBluetoothScan()
                }
            }
        }
    }

    fun stopBluetoothScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        bluetoothScanner.cancelDiscoveryOnly()
        _uiState.update { it.copy(isScanningBluetooth = false) }
    }

    private fun releaseBluetoothScanner() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        bluetoothScanner.stopAndRelease()
        _uiState.update { it.copy(isScanningBluetooth = false, bondingPrinterAddress = null) }
    }

    fun pairAndSelectPrinter(printer: DiscoveredPrinter) {
        stopBluetoothScan()
        if (printer.isBonded) {
            selectPrinter(PairedPrinter(printer.name, printer.address))
            emitMessage(appContext.getString(R.string.printer_pair_success, printer.name))
            return
        }
        when (bluetoothScanner.pairDevice(printer.address, ::handleBluetoothScanEvent)) {
            BondResult.ALREADY_BONDED -> {
                refreshPairedPrinters()
                selectPrinter(PairedPrinter(printer.name, printer.address))
                emitMessage(appContext.getString(R.string.printer_pair_success, printer.name))
            }
            BondResult.BONDING_STARTED -> {
                _uiState.update { state ->
                    val updated = state.discoveredPrinters.map { item ->
                        if (item.address.equals(printer.address, ignoreCase = true)) {
                            item.copy(isBonding = true)
                        } else {
                            item
                        }
                    }
                    state.copy(
                        bondingPrinterAddress = printer.address.uppercase(Locale.ROOT),
                        discoveredPrinters = updated
                    )
                }
                emitMessage(appContext.getString(R.string.printer_pair_started, printer.name))
            }
            BondResult.FAILED -> {
                _uiState.update { state ->
                    val updated = state.discoveredPrinters.map { item ->
                        if (item.address.equals(printer.address, ignoreCase = true)) {
                            item.copy(isBonding = false)
                        } else {
                            item
                        }
                    }
                    state.copy(bondingPrinterAddress = null, discoveredPrinters = updated)
                }
                emitMessage(appContext.getString(R.string.printer_pair_failed, printer.name))
            }
        }
    }

    private fun handleBluetoothScanEvent(event: BluetoothScanEvent) {
        when (event) {
            BluetoothScanEvent.Started -> {
                _uiState.update { it.copy(isScanningBluetooth = true) }
            }
            BluetoothScanEvent.Finished -> {
                scanTimeoutJob?.cancel()
                scanTimeoutJob = null
                _uiState.update { it.copy(isScanningBluetooth = false) }
            }
            is BluetoothScanEvent.DeviceFound -> {
                _uiState.update { state ->
                    val pairedAddresses = state.pairedPrinters.map { it.address.uppercase(Locale.ROOT) }.toSet()
                    val enriched = event.device.copy(
                        isBonded = event.device.isBonded || pairedAddresses.contains(event.device.address.uppercase(Locale.ROOT))
                    )
                    state.copy(
                        discoveredPrinters = BluetoothPrinterScorer.mergeAndSort(
                            state.discoveredPrinters,
                            enriched
                        )
                    )
                }
            }
            is BluetoothScanEvent.BondChanged -> {
                val targetAddr = event.address.uppercase(Locale.ROOT)
                val wasBondingTarget = _uiState.value.bondingPrinterAddress
                    ?.equals(targetAddr, ignoreCase = true) == true
                _uiState.update { state ->
                    val updated = state.discoveredPrinters.map { item ->
                        if (item.address.equals(targetAddr, ignoreCase = true)) {
                            item.copy(
                                name = if (event.name.isNotBlank() && !event.name.equals(targetAddr, ignoreCase = true)) event.name else item.name,
                                isBonded = event.bonded,
                                isBonding = event.bonding
                            )
                        } else {
                            item
                        }
                    }
                    val nextBonding = if (event.bonding) targetAddr
                    else if (state.bondingPrinterAddress?.equals(targetAddr, ignoreCase = true) == true) null
                    else state.bondingPrinterAddress
                    state.copy(
                        discoveredPrinters = BluetoothPrinterScorer.sortDevices(updated),
                        bondingPrinterAddress = nextBonding
                    )
                }
                if (event.bonded) {
                    refreshPairedPrinters()
                    val bondedPrinter = PairedPrinter(event.name, targetAddr)
                    if (_uiState.value.showWebBtPickerDialog) {
                        connectWebBluetoothPrinter(bondedPrinter)
                    } else {
                        selectPrinter(bondedPrinter)
                    }
                    emitMessage(appContext.getString(R.string.printer_pair_success, event.name))
                } else if (wasBondingTarget && !event.bonding) {
                    emitMessage(appContext.getString(R.string.printer_pair_failed, event.name))
                }
            }
        }
    }

    fun refreshUsbPrinters() {
        val devices = usbPrinterManager.listUsbPrinters()
        _uiState.update { it.copy(usbPrinters = devices) }
    }

    fun selectPrinter(printer: PairedPrinter) {
        val previous = _uiState.value.selectedPrinterAddress
        if (!previous.isNullOrBlank() && !previous.equals(printer.address, ignoreCase = true)) {
            printerManager.closeActiveSocket()
        }
        prefs.edit()
            .putString(KasirConfig.KEY_PRINTER_MODE, PrinterConnectionMode.BLUETOOTH.name)
            .putString(KasirConfig.KEY_PRINTER_ADDRESS, printer.address)
            .putString(KasirConfig.KEY_PRINTER_NAME, printer.name)
            .apply()
        _uiState.update {
            it.copy(
                printerMode = PrinterConnectionMode.BLUETOOTH,
                selectedPrinterAddress = printer.address,
                selectedPrinterName = printer.name
            )
        }
    }

    fun selectUsbPrinter(printer: UsbPrinterInfo) {
        if (!printer.hasPermission) {
            usbPrinterManager.requestPermission(printer.deviceName)
        }
        prefs.edit()
            .putString(KasirConfig.KEY_PRINTER_MODE, PrinterConnectionMode.USB.name)
            .putString(KasirConfig.KEY_USB_DEVICE_NAME, printer.deviceName)
            .putString(KasirConfig.KEY_USB_DISPLAY_NAME, printer.displayName)
            .apply()
        _uiState.update {
            it.copy(
                printerMode = PrinterConnectionMode.USB,
                selectedUsbDeviceName = printer.deviceName,
                selectedUsbDisplayName = printer.displayName
            )
        }
    }

    fun selectPaperWidth(width: PaperWidth) {
        prefs.edit().putInt(KasirConfig.KEY_PAPER_WIDTH, width.mm).apply()
        _uiState.update { it.copy(paperWidth = width) }
    }

    fun getSelectedPrinterBridgeJson(): String {
        val s = _uiState.value
        val activeBt = s.printerMode == PrinterConnectionMode.BLUETOOTH && !s.selectedPrinterAddress.isNullOrBlank()
        val activeUsb = s.printerMode == PrinterConnectionMode.USB && !s.selectedUsbDeviceName.isNullOrBlank()
        val usbMeta = s.usbPrinters.firstOrNull { it.deviceName == s.selectedUsbDeviceName }
        return JSONObject()
            .put("connected", activeBt || activeUsb)
            .put("mode", s.printerMode.name)
            .put(
                "name",
                when {
                    activeUsb -> s.selectedUsbDisplayName ?: "Printer USB"
                    activeBt -> s.selectedPrinterName ?: "Printer Bluetooth"
                    else -> ""
                }
            )
            .put(
                "address",
                when {
                    activeUsb -> s.selectedUsbDeviceName.orEmpty()
                    activeBt -> s.selectedPrinterAddress.orEmpty()
                    else -> ""
                }
            )
            .put("vendorId", usbMeta?.vendorId ?: 0x0416)
            .put("productId", usbMeta?.productId ?: 0x5011)
            .put("paperWidth", s.paperWidth.mm)
            .toString()
    }

    fun isBluetoothAvailable(): Boolean = printerManager.isBluetoothAvailable()

    /**
     * Triggered exclusively by the web app's "Pengaturan Printer Kasir" -> "Printer Bluetooth".
     * Always opens the dedicated compact Bluetooth picker dialog instead of "Printer Thermal Kios".
     */
    fun handleWebBluetoothRequestAsync(requestId: String) {
        pendingWebBtRequestId = requestId
        refreshPairedPrinters()
        _uiState.update {
            it.copy(
                showWebBtPickerDialog = true,
                webBtConnectingAddress = null,
                webBtConnectionError = null
            )
        }
    }

    fun connectWebBluetoothPrinter(printer: PairedPrinter) {
        _uiState.update {
            it.copy(
                webBtConnectingAddress = printer.address,
                webBtConnectionError = null
            )
        }
        stopBluetoothScan()
        viewModelScope.launch {
            val testResult = printerManager.testConnection(printer.address)
            testResult.fold(
                onSuccess = {
                    finishWebBluetoothSelection(printer)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            webBtConnectingAddress = printer.address,
                            webBtConnectionError = err.message ?: "Gagal tersambung ke ${printer.name}"
                        )
                    }
                }
            )
        }
    }

    fun useWebBluetoothPrinterWithoutTest(printer: PairedPrinter) {
        stopBluetoothScan()
        finishWebBluetoothSelection(printer)
    }

    private fun finishWebBluetoothSelection(printer: PairedPrinter) {
        selectPrinter(printer)
        val reqId = pendingWebBtRequestId
        pendingWebBtRequestId = null
        _uiState.update {
            it.copy(
                showWebBtPickerDialog = false,
                webBtConnectingAddress = null,
                webBtConnectionError = null
            )
        }
        if (reqId != null) {
            _webBtCallbackEvents.tryEmit(
                WebBluetoothCallbackEvent.Resolve(reqId, getSelectedPrinterBridgeJson())
            )
        }
        emitMessage("Terhubung ke ${printer.name}")
    }

    fun dismissWebBluetoothPicker() {
        stopBluetoothScan()
        val reqId = pendingWebBtRequestId
        pendingWebBtRequestId = null
        _uiState.update {
            it.copy(
                showWebBtPickerDialog = false,
                webBtConnectingAddress = null,
                webBtConnectionError = null
            )
        }
        if (reqId != null) {
            _webBtCallbackEvents.tryEmit(
                WebBluetoothCallbackEvent.Reject(reqId, "Batal memilih printer Bluetooth.")
            )
        }
    }

    fun handleWebBluetoothRequest(): Boolean {
        refreshPairedPrinters()
        val hasBt = !_uiState.value.selectedPrinterAddress.isNullOrBlank()
        if (hasBt) {
            selectPrinterMode(PrinterConnectionMode.BLUETOOTH)
            return true
        }
        _uiState.update {
            it.copy(
                showWebBtPickerDialog = true,
                webBtConnectingAddress = null,
                webBtConnectionError = null
            )
        }
        emitMessage(appContext.getString(R.string.printer_pick_bt_first))
        return false
    }

    fun handleWebUsbRequest(): Boolean {
        refreshUsbPrinters()
        val hasUsb = !_uiState.value.selectedUsbDeviceName.isNullOrBlank()
        if (hasUsb) {
            selectPrinterMode(PrinterConnectionMode.USB)
            return true
        }
        _uiState.update {
            it.copy(
                printerMode = PrinterConnectionMode.USB,
                showPrinterSheet = true
            )
        }
        emitMessage(appContext.getString(R.string.printer_pick_usb_first))
        return false
    }

    /**
     * Buffers rapid chunked ESC/POS writes coming from the web app's Web Bluetooth /
     * WebUSB API polyfill so the entire receipt goes out in a single connection.
     */
    fun selectPrintDarkness(darkness: PrintDarkness) {
        prefs.edit().putString(KasirConfig.KEY_PRINT_DARKNESS, darkness.name).apply()
        _uiState.update { it.copy(printDarkness = darkness) }
    }

    fun selectPrintFeedLines(lines: Int) {
        val safe = lines.coerceIn(1, 8)
        prefs.edit().putInt(KasirConfig.KEY_PRINT_FEED_LINES, safe).apply()
        _uiState.update { it.copy(printFeedLines = safe) }
    }

    fun saveOutletName(rawName: String) {
        val clean = rawName.trim().take(40)
        prefs.edit().putString(KasirConfig.KEY_OUTLET_NAME, clean).apply()
        _uiState.update { it.copy(outletName = clean) }
        val msg = if (clean.isNotEmpty()) {
            appContext.getString(R.string.printer_outlet_saved_toast, clean)
        } else {
            appContext.getString(R.string.printer_outlet_cleared_toast)
        }
        emitMessage(msg)
    }

    private fun flushRawEscPosBufferNow() {
        rawFlushJob?.cancel()
        rawFlushJob = null
        val payload = synchronized(rawEscPosLock) {
            rawBufferFirstChunkAtMs = 0L
            val out = rawEscPosBuffer.toByteArray()
            rawEscPosBuffer.reset()
            out
        }
        if (payload.isNotEmpty()) {
            sendThermalBytes(
                bytes = payload,
                jobLabel = appContext.getString(R.string.printer_label_raw)
            )
        }
    }

    fun enqueueRawEscPosBytes(chunk: ByteArray) {
        val now = System.currentTimeMillis()
        val shouldFlushImmediately: Boolean
        synchronized(rawEscPosLock) {
            if (rawEscPosBuffer.size() == 0) {
                rawBufferFirstChunkAtMs = now
            }
            rawEscPosBuffer.write(chunk)
            val elapsedMs = now - rawBufferFirstChunkAtMs
            shouldFlushImmediately =
                EscPosCompletionDetector.containsCutCommand(chunk) ||
                    rawEscPosBuffer.size() >= RAW_IMMEDIATE_FLUSH_BYTES ||
                    elapsedMs >= RAW_MAX_BUFFER_WAIT_MS
        }
        if (shouldFlushImmediately) {
            flushRawEscPosBufferNow()
            return
        }
        rawFlushJob?.cancel()
        rawFlushJob = viewModelScope.launch {
            delay(RAW_IDLE_DEBOUNCE_MS)
            flushRawEscPosBufferNow()
        }
    }

    fun printTestReceipt() {
        if (!hasActivePrinter()) {
            emitMessage(appContext.getString(R.string.printer_not_selected))
            return
        }
        val state = _uiState.value
        val bytes = EscPosFormatter.buildTestReceipt(
            paperWidth = state.paperWidth,
            outletName = state.outletName,
            darkness = state.printDarkness,
            feedLines = state.printFeedLines
        )
        sendThermalBytes(
            bytes = bytes,
            jobLabel = appContext.getString(R.string.printer_label_test)
        )
    }

    fun printThermalBytes(bytes: ByteArray, label: String? = null) {
        if (!hasActivePrinter()) {
            emitMessage(appContext.getString(R.string.printer_not_selected))
            openPrinterSheet()
            return
        }
        sendThermalBytes(
            bytes = bytes,
            jobLabel = label ?: appContext.getString(R.string.printer_label_web_receipt)
        )
    }

    fun printThermalText(rawText: String, label: String? = null) {
        if (!hasActivePrinter()) {
            emitMessage(appContext.getString(R.string.printer_not_selected))
            openPrinterSheet()
            return
        }
        if (rawText.isBlank()) {
            emitMessage(appContext.getString(R.string.toast_no_page_text))
            return
        }
        val state = _uiState.value
        val bytes = EscPosFormatter.buildTextReceipt(
            rawText = rawText,
            paperWidth = state.paperWidth,
            darkness = state.printDarkness,
            feedLines = state.printFeedLines
        )
        sendThermalBytes(
            bytes = bytes,
            jobLabel = label ?: appContext.getString(R.string.printer_label_text)
        )
    }

    fun reprintLastReceipt() {
        val bytes = lastPrintedBytes
        if (bytes == null || bytes.isEmpty()) {
            emitMessage(appContext.getString(R.string.printer_reprint_empty))
            return
        }
        if (!hasActivePrinter()) {
            emitMessage(appContext.getString(R.string.printer_not_selected))
            openPrinterSheet()
            return
        }
        val label = _uiState.value.lastPrintedLabel.ifBlank {
            appContext.getString(R.string.printer_label_web_receipt)
        }
        sendThermalBytes(bytes = bytes, jobLabel = label)
    }

    private fun rememberLastReceipt(bytes: ByteArray, jobLabel: String) {
        if (bytes.size <= MAX_CACHED_RECEIPT_BYTES) {
            lastPrintedBytes = bytes.copyOf()
            val timeText = currentClockText()
            _uiState.update {
                it.copy(
                    hasLastPrintedReceipt = true,
                    lastPrintedLabel = jobLabel,
                    lastPrintedTime = timeText
                )
            }
        }
    }

    private fun sendThermalBytes(bytes: ByteArray, jobLabel: String) {
        rememberLastReceipt(bytes, jobLabel)
        synchronized(printQueueLock) {
            pendingPrintQueue.addLast(bytes to jobLabel)
            if (printWorkerJob?.isActive == true) {
                return
            }
            printWorkerJob = viewModelScope.launch {
                _uiState.update { it.copy(isPrinting = true) }
                while (true) {
                    val nextJob = synchronized(printQueueLock) {
                        if (pendingPrintQueue.isEmpty()) null else pendingPrintQueue.removeFirst()
                    } ?: break
                    val (payload, label) = nextJob
                    val state = _uiState.value
                    val result = when (state.printerMode) {
                        PrinterConnectionMode.USB -> {
                            val dev = state.selectedUsbDeviceName
                            if (dev.isNullOrBlank()) {
                                Result.failure(IllegalStateException("Pilih printer USB terlebih dahulu"))
                            } else {
                                usbPrinterManager.sendBytes(dev, payload)
                            }
                        }
                        PrinterConnectionMode.BLUETOOTH -> {
                            val addr = state.selectedPrinterAddress
                            if (addr.isNullOrBlank()) {
                                Result.failure(IllegalStateException("Pilih printer Bluetooth terlebih dahulu"))
                            } else {
                                printerManager.sendBytes(addr, payload)
                            }
                        }
                    }
                    result.fold(
                        onSuccess = {
                            lastPrintErrorMsg = ""
                            lastPrintErrorAtMs = 0L
                            emitMessage(appContext.getString(R.string.printer_print_success))
                        },
                        onFailure = { err ->
                            val msg = BluetoothErrorFormatter.toFriendlyMessage(err.message)
                            val now = System.currentTimeMillis()
                            val isDuplicate = msg == lastPrintErrorMsg && (now - lastPrintErrorAtMs) < PRINT_ERROR_COOLDOWN_MS
                            if (!isDuplicate) {
                                lastPrintErrorMsg = msg
                                lastPrintErrorAtMs = now
                                _snackbarEvents.tryEmit(
                                    SnackbarEvent(
                                        message = appContext.getString(R.string.printer_print_failed, msg),
                                        actionLabel = appContext.getString(R.string.printer_retry_action),
                                        onAction = { sendThermalBytes(payload, label) }
                                    )
                                )
                            }
                        }
                    )
                }
                _uiState.update { it.copy(isPrinting = false) }
            }
        }
    }

    // Local offline transactions (Room SQLite)
    fun openLocalTransactionsSheet() {
        _uiState.update { it.copy(showLocalTxSheet = true) }
    }

    fun dismissLocalTransactionsSheet() {
        _uiState.update { it.copy(showLocalTxSheet = false) }
    }

    fun saveLocalTransaction(
        orderType: OrderType,
        paymentMethod: PaymentMethod,
        items: List<TransactionLineItem>,
        totalAmount: Long,
        paidAmount: Long,
        note: String,
        printAfterSave: Boolean
    ) {
        val state = _uiState.value
        val today = todayIsoDate()
        val nowTime = currentClockText()
        viewModelScope.launch {
            val saved = localTxRepo.recordTransaction(
                dateIso = today,
                timeLabel = nowTime,
                shiftLabel = state.shiftLabel,
                cashierName = state.activeCashierName,
                outletName = state.outletName,
                orderType = orderType,
                paymentMethod = paymentMethod,
                items = items,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                note = note,
                createdOffline = !state.isOnline
            )
            emitMessage(appContext.getString(R.string.local_tx_saved_toast, saved.orderCode))
            if (printAfterSave && hasActivePrinter()) {
                printLocalTransactionReceipt(saved)
            }
        }
    }

    fun printLocalTransactionReceipt(tx: LocalTransactionEntity) {
        if (!hasActivePrinter()) {
            emitMessage(appContext.getString(R.string.printer_not_selected))
            return
        }
        val state = _uiState.value
        val text = OfflineReceiptFormatter.formatReceiptText(tx)
        val bytes = EscPosFormatter.buildTextReceipt(
            rawText = text,
            paperWidth = state.paperWidth,
            darkness = state.printDarkness,
            feedLines = state.printFeedLines
        )
        sendThermalBytes(bytes, tx.orderCode)
    }

    fun toggleLocalTransactionSync(id: Long, currentlySynced: Boolean) {
        viewModelScope.launch {
            localTxRepo.toggleSyncStatus(id, currentlySynced)
        }
    }

    fun markAllLocalTransactionsSynced() {
        viewModelScope.launch {
            val count = localTxRepo.markAllPendingSynced()
            if (count > 0) {
                emitMessage(appContext.getString(R.string.local_tx_all_synced_toast, count))
            }
        }
    }

    fun clearSyncedLocalTransactions() {
        viewModelScope.launch {
            val count = localTxRepo.clearSyncedTransactions()
            if (count > 0) {
                emitMessage(appContext.getString(R.string.local_tx_cleared_synced_toast, count))
            }
        }
    }

    fun deleteLocalTransaction(id: Long) {
        viewModelScope.launch {
            localTxRepo.deleteTransaction(id)
            emitMessage(appContext.getString(R.string.local_tx_deleted_toast))
        }
    }

    fun deleteLocalMenuItem(id: Long) {
        viewModelScope.launch {
            localTxRepo.deleteMenuItem(id)
        }
    }

    // Permanent menu price & name overrides (syncs to WebView & offline Room quick-pick menu)
    fun openMenuPriceSheet() {
        _uiState.update { it.copy(showMenuPriceSheet = true) }
    }

    fun dismissMenuPriceSheet() {
        _uiState.update { it.copy(showMenuPriceSheet = false) }
    }

    fun setScrapedWebMenuItems(items: List<ScrapedWebMenuItem>) {
        _uiState.update { it.copy(scrapedWebMenuItems = items) }
        if (items.isEmpty()) {
            emitMessage(appContext.getString(R.string.menu_price_pull_empty_toast))
        } else {
            emitMessage(appContext.getString(R.string.menu_price_pull_found_toast, items.size))
        }
    }

    fun getMenuOverridesJson(): String {
        return MenuPriceOverrideCodec.encode(_uiState.value.menuPriceOverrides)
    }

    fun saveMenuPriceOverride(
        originalName: String,
        displayName: String = originalName,
        customPrice: Long,
        originalPrice: Long = 0L,
        category: String = "",
        fromWebBridge: Boolean = false
    ) {
        val cleanOrig = originalName.trim()
        if (cleanOrig.isEmpty() || customPrice <= 0L) return
        val updated = MenuPriceOverrideCodec.upsert(
            existing = _uiState.value.menuPriceOverrides,
            originalName = cleanOrig,
            displayName = displayName,
            customPrice = customPrice,
            originalPrice = originalPrice,
            category = category
        )
        val encoded = MenuPriceOverrideCodec.encode(updated)
        prefs.edit().putString(KasirConfig.KEY_MENU_PRICE_OVERRIDES, encoded).apply()
        _uiState.update { it.copy(menuPriceOverrides = updated) }

        val effectiveName = displayName.trim().ifEmpty { cleanOrig }
        viewModelScope.launch {
            localTxRepo.saveMenuItem(effectiveName, customPrice)
        }
        if (!fromWebBridge) {
            _menuOverridesPushEvents.tryEmit(encoded)
            val nf = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("id-ID"))
            emitMessage(
                appContext.getString(
                    R.string.menu_price_saved_toast,
                    effectiveName,
                    "Rp${nf.format(customPrice)}"
                )
            )
        }
    }

    fun deleteMenuPriceOverride(item: MenuPriceOverride) {
        val updated = MenuPriceOverrideCodec.removeById(_uiState.value.menuPriceOverrides, item.id)
        val encoded = MenuPriceOverrideCodec.encode(updated)
        prefs.edit().putString(KasirConfig.KEY_MENU_PRICE_OVERRIDES, encoded).apply()
        _uiState.update { it.copy(menuPriceOverrides = updated) }
        _menuOverridesPushEvents.tryEmit(encoded)
        emitMessage(appContext.getString(R.string.menu_price_deleted_toast, item.effectiveName))
    }

    fun clearAllMenuPriceOverrides() {
        prefs.edit().remove(KasirConfig.KEY_MENU_PRICE_OVERRIDES).apply()
        _uiState.update { it.copy(menuPriceOverrides = emptyList()) }
        _menuOverridesPushEvents.tryEmit("[]")
        emitMessage(appContext.getString(R.string.menu_price_cleared_toast))
    }

    fun getWebMenuStorageSnapshotJson(): String {
        val map = WebMenuStorageSnapshotCodec.decode(
            prefs.getString(KasirConfig.KEY_WEB_MENU_STORAGE_SNAPSHOT, null)
        )
        return WebMenuStorageSnapshotCodec.encode(map)
    }

    fun saveWebMenuStorageSnapshot(key: String, value: String) {
        val existing = prefs.getString(KasirConfig.KEY_WEB_MENU_STORAGE_SNAPSHOT, null)
        val updated = WebMenuStorageSnapshotCodec.upsertEntry(existing, key, value) ?: return
        if (updated != existing) {
            prefs.edit().putString(KasirConfig.KEY_WEB_MENU_STORAGE_SNAPSHOT, updated).apply()
        }
    }

    // Kiosk mode & PIN management
    fun requestEnterKioskMode() {
        _uiState.update { it.copy(showPrinterSheet = false) }
        if (pinManager.hasPin()) {
            prefs.edit().putBoolean(KasirConfig.KEY_KIOSK_LOCKED, true).apply()
            _uiState.update { it.copy(isKioskLocked = true) }
            emitMessage(appContext.getString(R.string.kiosk_locked_toast))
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
        emitMessage(
            appContext.getString(
                if (lockNow) R.string.kiosk_locked_toast else R.string.kiosk_pin_saved
            )
        )
    }

    fun clearKioskPin() {
        pinManager.clearPin()
        _uiState.update { it.copy(hasKioskPin = false, isKioskLocked = false) }
        emitMessage(appContext.getString(R.string.kiosk_pin_cleared))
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
            emitMessage(appContext.getString(R.string.kiosk_unlocked_toast))
        }
        return ok
    }

    fun runWithPinIfConfigured(actionLabel: String, action: () -> Unit) {
        if (pinManager.hasPin()) {
            pendingProtectedAction = ProtectedPinAction(label = actionLabel, onVerified = action)
            _uiState.update { it.copy(pendingProtectedActionLabel = actionLabel) }
        } else {
            action()
        }
    }

    fun dismissProtectedPinDialog() {
        pendingProtectedAction = null
        _uiState.update { it.copy(pendingProtectedActionLabel = null) }
    }

    fun verifyProtectedPinAction(pin: String): Boolean {
        val ok = pinManager.verifyPin(pin)
        if (ok) {
            val action = pendingProtectedAction?.onVerified
            pendingProtectedAction = null
            _uiState.update { it.copy(pendingProtectedActionLabel = null) }
            action?.invoke()
        }
        return ok
    }

    fun notifyKioskLockedBackPressed() {
        emitMessage(appContext.getString(R.string.kiosk_locked_toast))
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

    override fun onCleared() {
        releaseBluetoothScanner()
        printerManager.closeActiveSocket()
        super.onCleared()
    }

    private companion object {
        const val MAX_AUTO_RECOVERIES = 2
        const val RECONNECTED_BANNER_DURATION_MS = 3_000L
        const val CLOCK_REFRESH_INTERVAL_MS = 20_000L
        const val BLUETOOTH_SCAN_TIMEOUT_MS = 14_000L
        const val MAX_CACHED_RECEIPT_BYTES = 512 * 1024
        const val PRINT_ERROR_COOLDOWN_MS = 4_000L
        const val RAW_IDLE_DEBOUNCE_MS = 40L
        const val RAW_MAX_BUFFER_WAIT_MS = 250L
        const val RAW_IMMEDIATE_FLUSH_BYTES = 2048
    }
}
