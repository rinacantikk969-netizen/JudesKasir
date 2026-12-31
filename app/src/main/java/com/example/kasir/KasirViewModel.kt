package com.example.kasir

import android.app.Application
import android.content.Context
import android.webkit.JsResult
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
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
    val selectedPrinterAddress: String? = null,
    val selectedPrinterName: String? = null,
    val usbPrinters: List<UsbPrinterInfo> = emptyList(),
    val selectedUsbDeviceName: String? = null,
    val selectedUsbDisplayName: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val isPrinting: Boolean = false,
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
    val shiftReminderDismissed: Boolean = false
)

class KasirViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefs = application.getSharedPreferences(KasirConfig.PREFS_NAME, Context.MODE_PRIVATE)
    private val pinManager = KioskPinManager(prefs)
    private val printerManager = ThermalPrinterManager(appContext)
    private val usbPrinterManager = UsbPrinterManager(appContext)
    private val networkMonitor = NetworkMonitor(appContext)
    private val batteryMonitor = BatteryMonitor(appContext)

    private val rawEscPosBuffer = ByteArrayOutputStream()
    private val rawEscPosLock = Any()
    private var rawFlushJob: Job? = null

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
            isNearShiftEnd = isCurrentlyNearShiftEnd(loadShiftSchedule())
        )
    )
    val uiState: StateFlow<KasirUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _autoReloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoReloadEvents: SharedFlow<Unit> = _autoReloadEvents.asSharedFlow()

    init {
        refreshPairedPrinters()
        refreshUsbPrinters()
        observeNetworkStatus()
        observeBatteryStatus()
        observeClockAndShift()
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
        _snackbarMessages.tryEmit(message)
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
                _snackbarMessages.tryEmit(
                    appContext.getString(R.string.drawer_modal_saved_toast, "Rp${nf.format(safeAmount)}")
                )
            } else {
                _snackbarMessages.tryEmit(appContext.getString(R.string.drawer_modal_cleared_toast))
            }
        }
    }

    fun saveDrawerHistory(
        totalCash: Long,
        modalAmount: Long,
        netCash: Long,
        summaryText: String,
        expectedCash: Long? = null,
        variance: Long? = null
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
            variance = variance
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.drawer_saved_toast))
    }

    fun deleteDrawerHistory(entryId: String) {
        _uiState.update { state ->
            val updated = state.drawerHistory.filterNot { it.id == entryId }
            prefs.edit()
                .putString(KasirConfig.KEY_DRAWER_HISTORY, DrawerHistoryCodec.encode(updated))
                .apply()
            state.copy(drawerHistory = updated)
        }
        _snackbarMessages.tryEmit(appContext.getString(R.string.drawer_history_deleted))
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.shift_saved_toast))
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
            pettyCashToday = state.pettyCashHistory.filter { it.dateIso == today }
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
            cashierName = state.activeCashierName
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.petty_saved_toast))
    }

    fun deletePettyCashEntry(entryId: String) {
        _uiState.update { state ->
            val updated = state.pettyCashHistory.filterNot { it.id == entryId }
            prefs.edit()
                .putString(KasirConfig.KEY_PETTY_CASH_HISTORY, PettyCashCodec.encode(updated))
                .apply()
            state.copy(pettyCashHistory = updated)
        }
        _snackbarMessages.tryEmit(appContext.getString(R.string.petty_deleted_toast))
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.cashier_saved_toast, clean))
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
        _snackbarMessages.tryEmit(msg)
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
                defaultModalAmount = state.defaultModalAmount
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
                showBackupDialog = false
            )
        }
        _snackbarMessages.tryEmit(appContext.getString(R.string.backup_restored_toast))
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.notes_saved_toast))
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.notes_history_deleted))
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
        _uiState.update { it.copy(showPrinterSheet = false) }
    }

    fun selectPrinterMode(mode: PrinterConnectionMode) {
        prefs.edit().putString(KasirConfig.KEY_PRINTER_MODE, mode.name).apply()
        _uiState.update { it.copy(printerMode = mode) }
        if (mode == PrinterConnectionMode.USB) {
            refreshUsbPrinters()
        } else {
            refreshPairedPrinters()
        }
    }

    fun refreshPairedPrinters() {
        val (status, printers) = printerManager.loadPairedPrinters()
        _uiState.update { it.copy(bluetoothStatus = status, pairedPrinters = printers) }
    }

    fun refreshUsbPrinters() {
        val devices = usbPrinterManager.listUsbPrinters()
        _uiState.update { it.copy(usbPrinters = devices) }
    }

    fun selectPrinter(printer: PairedPrinter) {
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

    fun handleWebBluetoothRequest(): Boolean {
        refreshPairedPrinters()
        val hasBt = !_uiState.value.selectedPrinterAddress.isNullOrBlank()
        if (hasBt) {
            selectPrinterMode(PrinterConnectionMode.BLUETOOTH)
            return true
        }
        _uiState.update {
            it.copy(
                printerMode = PrinterConnectionMode.BLUETOOTH,
                showPrinterSheet = true
            )
        }
        _snackbarMessages.tryEmit(appContext.getString(R.string.printer_pick_bt_first))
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
        _snackbarMessages.tryEmit(appContext.getString(R.string.printer_pick_usb_first))
        return false
    }

    /**
     * Buffers rapid chunked ESC/POS writes coming from the web app's Web Bluetooth /
     * WebUSB API polyfill so the entire receipt goes out in a single connection.
     */
    fun enqueueRawEscPosBytes(chunk: ByteArray) {
        synchronized(rawEscPosLock) {
            rawEscPosBuffer.write(chunk)
        }
        rawFlushJob?.cancel()
        rawFlushJob = viewModelScope.launch {
            delay(180L)
            val payload = synchronized(rawEscPosLock) {
                val out = rawEscPosBuffer.toByteArray()
                rawEscPosBuffer.reset()
                out
            }
            if (payload.isNotEmpty()) {
                sendThermalBytes(payload)
            }
        }
    }

    fun printTestReceipt() {
        if (!hasActivePrinter()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.printer_not_selected))
            return
        }
        val bytes = EscPosFormatter.buildTestReceipt(_uiState.value.paperWidth)
        sendThermalBytes(bytes)
    }

    fun printThermalBytes(bytes: ByteArray) {
        if (!hasActivePrinter()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.printer_not_selected))
            openPrinterSheet()
            return
        }
        sendThermalBytes(bytes)
    }

    fun printThermalText(rawText: String) {
        if (!hasActivePrinter()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.printer_not_selected))
            openPrinterSheet()
            return
        }
        if (rawText.isBlank()) {
            _snackbarMessages.tryEmit(appContext.getString(R.string.toast_no_page_text))
            return
        }
        val bytes = EscPosFormatter.buildTextReceipt(rawText, _uiState.value.paperWidth)
        sendThermalBytes(bytes)
    }

    private fun sendThermalBytes(bytes: ByteArray) {
        if (_uiState.value.isPrinting) return
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isPrinting = true) }
            val result = when (state.printerMode) {
                PrinterConnectionMode.USB -> {
                    val dev = state.selectedUsbDeviceName
                    if (dev.isNullOrBlank()) {
                        Result.failure(IllegalStateException("Pilih printer USB terlebih dahulu"))
                    } else {
                        usbPrinterManager.sendBytes(dev, bytes)
                    }
                }
                PrinterConnectionMode.BLUETOOTH -> {
                    val addr = state.selectedPrinterAddress
                    if (addr.isNullOrBlank()) {
                        Result.failure(IllegalStateException("Pilih printer Bluetooth terlebih dahulu"))
                    } else {
                        printerManager.sendBytes(addr, bytes)
                    }
                }
            }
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
        const val CLOCK_REFRESH_INTERVAL_MS = 20_000L
    }
}
