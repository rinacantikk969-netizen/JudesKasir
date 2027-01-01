package com.example.kasir.cloud

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.kasir.KasirConfig
import com.example.kasir.KasirShareHelper
import com.example.kasir.KasirViewModel
import com.example.kasir.KasirWebViewHelper
import com.example.kasir.PrinterConnectionMode
import com.example.kasir.components.CashDrawerSheet
import com.example.kasir.components.CashierProfileDialog
import com.example.kasir.components.ChangeCalculatorSheet
import com.example.kasir.components.ExitKioskPill
import com.example.kasir.components.LowBatteryAlertBanner
import com.example.kasir.components.PrinterSettingsSheet
import com.example.kasir.components.SetKioskPinDialog
import com.example.kasir.components.SettingsBackupDialog
import com.example.kasir.components.ShiftChecklistSheet
import com.example.kasir.components.ShiftEndingAlertBanner
import com.example.kasir.components.ShiftNotesSheet
import com.example.kasir.components.ShiftScheduleDialog
import com.example.kasir.components.UnlockKioskDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class UnifiedTab(val labelRes: Int, val icon: ImageVector) {
    KASIR(R.string.nav_kasir, Icons.Rounded.PointOfSale),
    DAPUR(R.string.nav_dapur, Icons.Rounded.Restaurant),
    MENU(R.string.nav_menu, Icons.Rounded.RestaurantMenu),
    LAPORAN(R.string.nav_laporan, Icons.Rounded.Assessment)
}

@Composable
fun UnifiedKasirApp() {
    val context = LocalContext.current
    val authManager = remember(context) {
        KasirAuthManager(context.applicationContext.getSharedPreferences(KasirAuthManager.PREFS_NAME, Context.MODE_PRIVATE))
    }

    var isKasirLoggedIn by remember { mutableStateOf(authManager.isLoggedIn()) }
    var currentKasirId by remember { mutableStateOf(authManager.getConfiguredKasirId()) }

    val authFlow = remember { Firebase.auth.authStateFlow() }
    val cloudUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (!isKasirLoggedIn) {
        KasirLoginScreen(
            isFirstRunSetup = !authManager.isAccountConfigured(),
            suggestedKasirId = currentKasirId,
            onSetupAccount = { id, pw -> authManager.setupAccount(id, pw) },
            onLogin = { id, pw -> authManager.verifyAndLogin(id, pw) },
            onSuccess = { savedId ->
                currentKasirId = savedId
                isKasirLoggedIn = true
            }
        )
    } else {
        val backendKey = cloudUser?.uid?.let { "cloud_$it" } ?: "local_device"
        key(backendKey) {
            UnifiedKasirWorkspace(
                kasirId = currentKasirId,
                cloudUserId = cloudUser?.uid,
                cloudUserEmail = cloudUser?.email.orEmpty(),
                authManager = authManager,
                onCredentialsUpdated = { updatedId -> currentKasirId = updatedId },
                onKasirLogout = {
                    authManager.logout()
                    isKasirLoggedIn = false
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnifiedKasirWorkspace(
    kasirId: String,
    cloudUserId: String?,
    cloudUserEmail: String,
    authManager: KasirAuthManager,
    onCredentialsUpdated: (String) -> Unit,
    onKasirLogout: () -> Unit,
    kasirViewModel: KasirViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val backend = remember(context, cloudUserId) {
        if (cloudUserId != null) {
            val db = FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
            FirestorePosBackend(CloudPosRepository(db), cloudUserId)
        } else {
            LocalPosStore(context)
        }
    }

    val vmKey = cloudUserId?.let { "cloud_$it" } ?: "local_device"
    val posViewModel: CloudPosViewModel = viewModel(
        key = vmKey,
        factory = viewModelFactory {
            initializer { CloudPosViewModel(backend) }
        }
    )

    val kasirState by kasirViewModel.uiState.collectAsStateWithLifecycle()
    val menuItems by posViewModel.menuItems.collectAsStateWithLifecycle()
    val isMenuLoading by posViewModel.isMenuLoading.collectAsStateWithLifecycle()
    val isSeeding by posViewModel.isSeeding.collectAsStateWithLifecycle()
    val orders by posViewModel.orders.collectAsStateWithLifecycle()
    val pettyCash by posViewModel.pettyCash.collectAsStateWithLifecycle()
    val drawerReports by posViewModel.drawerReports.collectAsStateWithLifecycle()
    val cart by posViewModel.cart.collectAsStateWithLifecycle()
    val cloudError by posViewModel.errorMessage.collectAsStateWithLifecycle()
    val storeSettings by posViewModel.storeSettings.collectAsStateWithLifecycle()
    val syncSnapshot by posViewModel.syncSnapshot.collectAsStateWithLifecycle()

    val syncState = remember(syncSnapshot, kasirState.isOnline) {
        CloudSyncStatusResolver.resolve(syncSnapshot, kasirState.isOnline)
    }
    val firestoreDbId = remember(context) {
        context.applicationContext.getString(R.string.firestore_database_id)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTabName by rememberSaveable { mutableStateOf(UnifiedTab.KASIR.name) }
    val activeTab = UnifiedTab.entries.firstOrNull { it.name == activeTabName } ?: UnifiedTab.KASIR
    var showUnifiedToolbox by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showChangeCredentialsDialog by remember { mutableStateOf(false) }
    var showConnectionDialog by remember { mutableStateOf(false) }

    val kitchenPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("judes_kasir_kitchen_prefs", Context.MODE_PRIVATE)
    }
    var soundAlertEnabled by remember {
        mutableStateOf(kitchenPrefs.getBoolean("sound_alert_enabled", true))
    }
    var autoPrintKitchenEnabled by remember {
        mutableStateOf(kitchenPrefs.getBoolean("auto_print_kitchen_enabled", false))
    }
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }

    val effectiveOutletName = remember(kasirState.outletName, storeSettings?.outletName, kasirId) {
        kasirState.outletName.ifBlank { storeSettings?.outletName?.takeIf { it.isNotBlank() } ?: kasirId }
    }
    val hasActivePrinter = when (kasirState.printerMode) {
        PrinterConnectionMode.BLUETOOTH -> !kasirState.selectedPrinterAddress.isNullOrBlank()
        PrinterConnectionMode.USB -> !kasirState.selectedUsbDeviceName.isNullOrBlank()
    }
    val pendingKitchenCount = remember(orders) {
        orders.count {
            it.parsedStatus() in listOf(
                CloudOrderStatus.PENDING,
                CloudOrderStatus.COOKING,
                CloudOrderStatus.READY
            )
        }
    }

    LaunchedEffect(kasirState.keepScreenOn, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        if (kasirState.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(kasirState.isKioskLocked, activity, view) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (kasirState.isKioskLocked) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(Unit) {
        kasirViewModel.snackbarEvents.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            }
        }
    }

    LaunchedEffect(posViewModel) {
        posViewModel.feedbackMessages.collect { message ->
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        kasirViewModel.refreshPairedPrinters()
    }
    val bluetoothScanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        kasirViewModel.refreshPairedPrinters()
        if (results.values.all { it }) {
            kasirViewModel.startBluetoothScan()
        }
    }

    BackHandler(enabled = activeTab != UnifiedTab.KASIR || kasirState.isKioskLocked) {
        if (activeTab != UnifiedTab.KASIR && !kasirState.isKioskLocked) {
            activeTabName = UnifiedTab.KASIR.name
        } else if (kasirState.isKioskLocked) {
            kasirViewModel.notifyKioskLockedBackPressed()
        }
    }

    val printCustomerReceipt: (CloudOrder) -> Unit = { order ->
        val text = CloudReceiptFormatter.formatCustomerReceipt(
            order = order,
            outletName = effectiveOutletName,
            paperWidth = kasirState.paperWidth
        )
        kasirViewModel.printThermalText(text, label = order.orderCode)
        posViewModel.markOrderPrinted(order.id)
    }

    val printKitchenTicket: (CloudOrder) -> Unit = { order ->
        val text = CloudReceiptFormatter.formatKitchenTicket(
            order = order,
            outletName = effectiveOutletName,
            paperWidth = kasirState.paperWidth
        )
        kasirViewModel.printThermalText(text, label = "Dapur ${order.orderCode}")
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsvContent
        pendingCsvContent = null
        if (uri != null && content != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                }
                kasirViewModel.showMessage(
                    context.getString(
                        if (ok) R.string.report_csv_saved_toast else R.string.report_csv_failed_toast
                    )
                )
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = posViewModel.exportFullBackupJson()
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                }
                kasirViewModel.showMessage(
                    context.getString(
                        if (ok) R.string.file_backup_saved_toast else R.string.file_backup_failed_toast
                    )
                )
            }
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (raw.isNullOrBlank()) {
                    kasirViewModel.showMessage(context.getString(R.string.backup_invalid_toast))
                } else {
                    kasirViewModel.runWithPinIfConfigured(
                        context.getString(R.string.pin_action_restore_file_backup)
                    ) {
                        posViewModel.importFullBackupJson(raw)
                    }
                }
            }
        }
    }

    var alertsArmed by remember { mutableStateOf(false) }
    val seenPendingOrderIds = remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(Unit) {
        delay(1200L)
        seenPendingOrderIds.value = orders
            .filter { it.parsedStatus() == CloudOrderStatus.PENDING }
            .map { it.id }
            .toSet()
        alertsArmed = true
    }

    LaunchedEffect(orders, alertsArmed, soundAlertEnabled) {
        val currentPending = orders.filter { it.parsedStatus() == CloudOrderStatus.PENDING }
        val currentIds = currentPending.map { it.id }.toSet()
        if (!alertsArmed) {
            seenPendingOrderIds.value = currentIds
            return@LaunchedEffect
        }
        val newlyArrived = currentPending.filter { it.id !in seenPendingOrderIds.value }
        seenPendingOrderIds.value = currentIds
        if (newlyArrived.isNotEmpty() && soundAlertEnabled) {
            withContext(Dispatchers.IO) {
                var tone: ToneGenerator? = null
                try {
                    tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 260)
                    delay(320L)
                } catch (_: Exception) {
                } finally {
                    try {
                        tone?.release()
                    } catch (_: Exception) {
                    }
                }
            }
            val code = newlyArrived.first().orderCode
            snackbarHostState.showSnackbar(
                message = context.getString(R.string.kitchen_new_order_alert, code),
                duration = SnackbarDuration.Short
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!kasirState.isKioskLocked) {
                UnifiedTopBar(
                    outletName = effectiveOutletName,
                    isCloudConnected = cloudUserId != null,
                    isOnline = kasirState.isOnline,
                    hasActivePrinter = hasActivePrinter,
                    shiftLabel = kasirState.shiftLabel,
                    clockText = kasirState.clockText,
                    onOpenCalculator = { kasirViewModel.openCalculatorSheet() },
                    onOpenPrinter = { kasirViewModel.openPrinterSheet() },
                    onOpenToolbox = { showUnifiedToolbox = true }
                )
                ConnectionStatusBar(
                    syncState = syncState,
                    snapshot = syncSnapshot,
                    onClick = { showConnectionDialog = true }
                )
            }

            cloudError?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { posViewModel.clearError() }) {
                            Text(stringResource(R.string.dialog_ok))
                        }
                    }
                }
            }

            LowBatteryAlertBanner(
                visible = kasirState.batteryStatus.isLow && !kasirState.lowBatteryDismissed,
                percent = kasirState.batteryStatus.percent,
                onDismiss = { kasirViewModel.dismissLowBatteryAlert() }
            )

            ShiftEndingAlertBanner(
                visible = kasirState.isNearShiftEnd && !kasirState.shiftReminderDismissed,
                shiftLabel = kasirState.shiftLabel,
                onOpenDrawer = { kasirViewModel.openCashDrawerSheet() },
                onOpenChecklist = { kasirViewModel.openChecklistSheet() },
                onDismiss = { kasirViewModel.dismissShiftReminder() }
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val useRail = maxWidth >= 600.dp

                val mainContent: @Composable (Modifier) -> Unit = { mod ->
                    Box(modifier = mod.fillMaxHeight()) {
                        when (activeTab) {
                            UnifiedTab.KASIR -> KasirPosScreen(
                                menuItems = menuItems,
                                isLoadingMenu = isMenuLoading,
                                cart = cart,
                                hasActivePrinter = hasActivePrinter,
                                onAddItem = posViewModel::addToCart,
                                onAddItemWithNote = { item, note, qty ->
                                    posViewModel.addToCartWithNote(item, note, qty)
                                },
                                onUpdateQty = posViewModel::updateCartQty,
                                onUpdateItemNote = posViewModel::updateCartItemNote,
                                onOrderTypeChange = posViewModel::setOrderType,
                                onPaymentMethodChange = posViewModel::setPaymentMethod,
                                onOpenBillChange = posViewModel::setSaveAsOpenBill,
                                onDiscountModeChange = posViewModel::setDiscountMode,
                                onDiscountInputChange = posViewModel::setDiscountInput,
                                onTableChange = posViewModel::setTableOrCustomer,
                                onOrderNoteChange = posViewModel::setOrderNote,
                                onPaidAmountChange = posViewModel::setPaidAmountInput,
                                onExactCash = posViewModel::setExactPaidAmount,
                                onClearCart = posViewModel::clearCart,
                                onSubmitOrder = { printAfter ->
                                    val shouldPrintAny = (printAfter || autoPrintKitchenEnabled) && hasActivePrinter
                                    posViewModel.submitOrder(
                                        shiftLabel = kasirState.shiftLabel,
                                        cashierName = kasirState.activeCashierName,
                                        printAfterSave = shouldPrintAny,
                                        onSavedAndMaybePrint = { saved, _ ->
                                            if (hasActivePrinter) {
                                                if (printAfter) {
                                                    if (saved.isOpenBill()) {
                                                        printKitchenTicket(saved)
                                                    } else {
                                                        printCustomerReceipt(saved)
                                                    }
                                                } else if (autoPrintKitchenEnabled) {
                                                    printKitchenTicket(saved)
                                                }
                                            }
                                        }
                                    )
                                },
                                onGoToMenuTab = { activeTabName = UnifiedTab.MENU.name }
                            )
                            UnifiedTab.DAPUR -> KitchenQueueScreen(
                                orders = orders,
                                hasActivePrinter = hasActivePrinter,
                                soundAlertEnabled = soundAlertEnabled,
                                autoPrintKitchenEnabled = autoPrintKitchenEnabled,
                                onToggleSoundAlert = {
                                    val next = !soundAlertEnabled
                                    soundAlertEnabled = next
                                    kitchenPrefs.edit().putBoolean("sound_alert_enabled", next).apply()
                                },
                                onToggleAutoPrintKitchen = {
                                    val next = !autoPrintKitchenEnabled
                                    autoPrintKitchenEnabled = next
                                    kitchenPrefs.edit().putBoolean("auto_print_kitchen_enabled", next).apply()
                                },
                                onAdvanceStatus = posViewModel::advanceOrderStatus,
                                onCancelOrder = { order ->
                                    kasirViewModel.runWithPinIfConfigured(
                                        context.getString(R.string.pin_action_cancel_order)
                                    ) {
                                        posViewModel.cancelOrder(order)
                                    }
                                },
                                onSettleOrder = { order, method, paid, printReceipt ->
                                    posViewModel.settleOpenBill(
                                        order = order,
                                        paymentMethod = method,
                                        paidInput = paid,
                                        onSettled = { updated ->
                                            if (printReceipt && hasActivePrinter) {
                                                printCustomerReceipt(updated)
                                            }
                                        }
                                    )
                                },
                                onPrintKitchenTicket = printKitchenTicket,
                                onPrintCustomerReceipt = printCustomerReceipt
                            )
                            UnifiedTab.MENU -> MenuManagerScreen(
                                menuItems = menuItems,
                                isLoading = isMenuLoading,
                                isSeeding = isSeeding,
                                hasOwnerPin = kasirState.hasKioskPin,
                                onOpenSetPin = kasirViewModel::openSetPinDialog,
                                onRequireOwnerPin = { actionLabel, onAuthorized ->
                                    kasirViewModel.runWithPinIfConfigured(actionLabel, onAuthorized)
                                },
                                onQuickUpdatePrice = posViewModel::quickUpdatePrice,
                                onToggleAvailable = posViewModel::toggleMenuAvailable,
                                onToggleHidden = posViewModel::toggleMenuHidden,
                                onSaveMenuItem = posViewModel::saveMenuItem,
                                onDeleteMenuItem = { item ->
                                    kasirViewModel.runWithPinIfConfigured(
                                        context.getString(R.string.pin_action_delete_cloud_menu)
                                    ) {
                                        posViewModel.deleteMenuItem(item)
                                    }
                                },
                                onLoadStarterCatalog = posViewModel::loadStarterCatalogManually
                            )
                            UnifiedTab.LAPORAN -> ReportsScreen(
                                orders = orders,
                                pettyCash = pettyCash,
                                drawerReports = drawerReports,
                                hasActivePrinter = hasActivePrinter,
                                onAddPettyCash = { note, amount ->
                                    posViewModel.addPettyCash(
                                        shiftLabel = kasirState.shiftLabel,
                                        cashierName = kasirState.activeCashierName,
                                        note = note,
                                        amount = amount
                                    )
                                },
                                onDeletePettyCash = { entry ->
                                    kasirViewModel.runWithPinIfConfigured(
                                        context.getString(R.string.pin_action_delete_cloud_petty)
                                    ) {
                                        posViewModel.deletePettyCash(entry)
                                    }
                                },
                                onDeleteOrder = { order ->
                                    kasirViewModel.runWithPinIfConfigured(
                                        context.getString(R.string.pin_action_delete_cloud_order)
                                    ) {
                                        posViewModel.deleteOrder(order)
                                    }
                                },
                                onSettleOrder = { order, method, paid, printReceipt ->
                                    posViewModel.settleOpenBill(
                                        order = order,
                                        paymentMethod = method,
                                        paidInput = paid,
                                        onSettled = { updated ->
                                            if (printReceipt && hasActivePrinter) {
                                                printCustomerReceipt(updated)
                                            }
                                        }
                                    )
                                },
                                onPrintOrderReceipt = printCustomerReceipt,
                                onPrintKitchenTicket = printKitchenTicket,
                                onPrintReport = { startIso, endIso ->
                                    val text = posViewModel.buildReportTextForRange(
                                        startIso = startIso,
                                        endIso = endIso,
                                        outletName = effectiveOutletName,
                                        cashierName = kasirState.activeCashierName
                                    )
                                    val label = if (startIso == endIso) {
                                        "Laporan ${SalesAnalyticsHelper.formatDisplayDate(startIso)}"
                                    } else {
                                        "Laporan $startIso s/d $endIso"
                                    }
                                    kasirViewModel.printThermalText(text, label = label)
                                },
                                onShareReportWhatsApp = { startIso, endIso ->
                                    val text = posViewModel.buildReportTextForRange(
                                        startIso = startIso,
                                        endIso = endIso,
                                        outletName = effectiveOutletName,
                                        cashierName = kasirState.activeCashierName
                                    )
                                    KasirShareHelper.shareTextToWhatsApp(context, text)
                                },
                                onExportCsv = { startIso, endIso ->
                                    val filteredOrders = SalesAnalyticsHelper.filterOrders(orders, startIso, endIso)
                                    val filteredPetty = SalesAnalyticsHelper.filterPettyCash(pettyCash, startIso, endIso)
                                    val csv = SalesAnalyticsHelper.buildCsvReport(
                                        orders = filteredOrders,
                                        pettyCash = filteredPetty,
                                        startIso = startIso,
                                        endIso = endIso,
                                        outletName = effectiveOutletName
                                    )
                                    pendingCsvContent = csv
                                    csvExportLauncher.launch("laporan-judes-${startIso}-${endIso}.csv")
                                },
                                onOpenCashDrawerSheet = { kasirViewModel.openCashDrawerSheet() }
                            )
                        }
                    }
                }

                if (useRail) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            UnifiedTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = tab == activeTab,
                                    onClick = { activeTabName = tab.name },
                                    icon = { TabIconWithBadge(tab = tab, pendingCount = pendingKitchenCount) },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        mainContent(Modifier.weight(1f).navigationBarsPadding())
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        mainContent(Modifier.weight(1f).fillMaxWidth())
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = if (kasirState.isKioskLocked) Modifier else Modifier.navigationBarsPadding()
                        ) {
                            UnifiedTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = tab == activeTab,
                                    onClick = { activeTabName = tab.name },
                                    icon = { TabIconWithBadge(tab = tab, pendingCount = pendingKitchenCount) },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (kasirState.isKioskLocked) {
            ExitKioskPill(
                onClick = { kasirViewModel.requestUnlockKiosk() },
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
        )

        if (kasirState.showCalculatorSheet) {
            ChangeCalculatorSheet(onDismiss = { kasirViewModel.dismissCalculatorSheet() })
        }

        if (kasirState.showCashDrawerSheet) {
            val todayIso = CloudPosViewModel.todayIsoDate()
            val todayPetty = remember(pettyCash, todayIso) {
                pettyCash.filter { it.dateIso == todayIso }.sumOf { it.amount }
            }
            CashDrawerSheet(
                shiftLabel = kasirState.shiftLabel,
                activeCashierName = kasirState.activeCashierName,
                outletName = effectiveOutletName,
                pettyCashTodayTotal = todayPetty,
                defaultModalAmount = kasirState.defaultModalAmount,
                hasSelectedPrinter = hasActivePrinter,
                historyEntries = kasirState.drawerHistory,
                onSaveDefaultModal = { amount -> kasirViewModel.saveDefaultModalAmount(amount) },
                onCopySummary = { summary ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Rekap Laci", summary))
                    kasirViewModel.showMessage(context.getString(R.string.drawer_copied_toast))
                },
                onShareWhatsApp = { summary -> KasirShareHelper.shareTextToWhatsApp(context, summary) },
                onPrintSummary = { summary -> kasirViewModel.printThermalText(summary, label = "Rekap Laci") },
                onSaveHistory = { total, modal, net, summary, expected, variance, qris, transfer ->
                    kasirViewModel.saveDrawerHistory(total, modal, net, summary, expected, variance, qris, transfer)
                    posViewModel.saveDrawerReport(
                        shiftLabel = kasirState.shiftLabel,
                        cashierName = kasirState.activeCashierName,
                        totalCash = total,
                        modalAmount = modal,
                        netCash = net,
                        qrisTotal = qris,
                        transferTotal = transfer,
                        expectedCash = expected,
                        variance = variance,
                        summaryText = summary
                    )
                },
                onDeleteHistory = { entryId ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_delete_drawer)) {
                        kasirViewModel.deleteDrawerHistory(entryId)
                    }
                },
                onDismiss = { kasirViewModel.dismissCashDrawerSheet() }
            )
        }

        if (kasirState.showChecklistSheet) {
            ShiftChecklistSheet(
                dateLabel = kasirState.checklistDate,
                openItems = kasirState.openItems,
                closeItems = kasirState.closeItems,
                openCompleted = kasirState.openChecksCompleted,
                closeCompleted = kasirState.closeChecksCompleted,
                onToggleItem = kasirViewModel::toggleChecklistItem,
                onAddItem = kasirViewModel::addChecklistItem,
                onDeleteItem = { isOpening, id ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_delete_checklist)) {
                        kasirViewModel.deleteChecklistItem(isOpening, id)
                    }
                },
                onRestoreDefaults = { isOpening ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_restore_checklist)) {
                        kasirViewModel.restoreDefaultChecklistItems(isOpening)
                    }
                },
                onResetTab = { isOpening ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_reset_checklist)) {
                        kasirViewModel.resetChecklistTab(isOpening)
                    }
                },
                onDismiss = { kasirViewModel.dismissChecklistSheet() }
            )
        }

        if (kasirState.showShiftNotesSheet) {
            ShiftNotesSheet(
                initialNote = kasirState.shiftNoteText,
                lastUpdatedMeta = kasirState.shiftNoteMeta,
                shiftLabel = kasirState.shiftLabel,
                activeCashierName = kasirState.activeCashierName,
                historyEntries = kasirState.shiftNotesHistory,
                onSaveNote = kasirViewModel::saveShiftNote,
                onClearNote = {
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_clear_note)) {
                        kasirViewModel.clearShiftNote()
                    }
                },
                onDeleteHistory = { entryId ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_delete_note)) {
                        kasirViewModel.deleteShiftNoteHistory(entryId)
                    }
                },
                onCopyText = { text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Catatan Shift", text))
                    kasirViewModel.showMessage(context.getString(R.string.notes_copied_toast))
                },
                onPrintThermal = { text -> kasirViewModel.printThermalText(text, label = "Catatan Shift") },
                onShareWhatsApp = { text -> KasirShareHelper.shareTextToWhatsApp(context, text) },
                onEmptyAttempt = { kasirViewModel.showMessage(context.getString(R.string.notes_empty_toast)) },
                onDismiss = { kasirViewModel.dismissShiftNotesSheet() }
            )
        }

        if (kasirState.showShiftScheduleDialog) {
            ShiftScheduleDialog(
                currentConfig = kasirState.shiftSchedule,
                onSave = kasirViewModel::saveShiftSchedule,
                onDismiss = kasirViewModel::dismissShiftScheduleDialog
            )
        }

        if (kasirState.showCashierDialog) {
            CashierProfileDialog(
                savedCashiers = kasirState.savedCashiers,
                activeCashier = kasirState.activeCashierName,
                onSelectCashier = { name ->
                    kasirViewModel.selectActiveCashier(name)
                    posViewModel.syncOutletName(effectiveOutletName, name)
                },
                onAddCashier = { name ->
                    kasirViewModel.addCashierName(name)
                    posViewModel.syncOutletName(effectiveOutletName, name)
                },
                onDeleteCashier = { name ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_delete_cashier)) {
                        kasirViewModel.deleteCashierName(name)
                    }
                },
                onDismiss = { kasirViewModel.dismissCashierDialog() }
            )
        }

        if (kasirState.showBackupDialog) {
            val exportJson = remember(
                kasirState.openItems,
                kasirState.closeItems,
                kasirState.shiftSchedule,
                kasirState.savedCashiers,
                kasirState.activeCashierName,
                kasirState.defaultModalAmount,
                kasirState.outletName
            ) {
                kasirViewModel.exportSettingsBackupJson()
            }
            SettingsBackupDialog(
                exportJson = exportJson,
                onCopyBackup = { json ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Cadangan Judes Kasir", json))
                    kasirViewModel.showMessage(context.getString(R.string.backup_copied_toast))
                },
                onRestoreBackup = { data ->
                    kasirViewModel.runWithPinIfConfigured(context.getString(R.string.pin_action_restore_backup)) {
                        kasirViewModel.restoreSettingsBackup(data)
                    }
                },
                onInvalidBackup = { kasirViewModel.showMessage(context.getString(R.string.backup_invalid_toast)) },
                onDismiss = { kasirViewModel.dismissBackupDialog() }
            )
        }

        if (kasirState.showPrinterSheet) {
            PrinterSettingsSheet(
                printerMode = kasirState.printerMode,
                bluetoothStatus = kasirState.bluetoothStatus,
                pairedPrinters = kasirState.pairedPrinters,
                isScanningBluetooth = kasirState.isScanningBluetooth,
                hasScannedBluetooth = kasirState.hasScannedBluetooth,
                discoveredPrinters = kasirState.discoveredPrinters,
                bluetoothScanPermissionRequired = kasirState.bluetoothScanPermissionRequired,
                bondingPrinterAddress = kasirState.bondingPrinterAddress,
                selectedPrinterAddress = kasirState.selectedPrinterAddress,
                usbPrinters = kasirState.usbPrinters,
                selectedUsbDeviceName = kasirState.selectedUsbDeviceName,
                paperWidth = kasirState.paperWidth,
                printDarkness = kasirState.printDarkness,
                printFeedLines = kasirState.printFeedLines,
                outletName = effectiveOutletName,
                hasLastPrintedReceipt = kasirState.hasLastPrintedReceipt,
                lastPrintedLabel = kasirState.lastPrintedLabel,
                lastPrintedTime = kasirState.lastPrintedTime,
                isPrinting = kasirState.isPrinting,
                hasKioskPin = kasirState.hasKioskPin,
                onDismiss = { kasirViewModel.dismissPrinterSheet() },
                onSelectPrinterMode = kasirViewModel::selectPrinterMode,
                onRequestBluetoothPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        kasirViewModel.refreshPairedPrinters()
                    }
                },
                onStartBluetoothScan = {
                    if (kasirViewModel.hasBluetoothScanPermissions()) {
                        kasirViewModel.startBluetoothScan()
                    } else {
                        bluetoothScanPermissionLauncher.launch(kasirViewModel.requiredBluetoothScanPermissions())
                    }
                },
                onStopBluetoothScan = kasirViewModel::stopBluetoothScan,
                onPairAndSelectPrinter = kasirViewModel::pairAndSelectPrinter,
                onOpenBluetoothSettings = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    } catch (_: Exception) {
                    }
                },
                onRefreshPrinters = kasirViewModel::refreshPairedPrinters,
                onRefreshUsbPrinters = kasirViewModel::refreshUsbPrinters,
                onSelectPrinter = kasirViewModel::selectPrinter,
                onSelectUsbPrinter = kasirViewModel::selectUsbPrinter,
                onSelectPaperWidth = kasirViewModel::selectPaperWidth,
                onSelectPrintDarkness = kasirViewModel::selectPrintDarkness,
                onSelectPrintFeedLines = kasirViewModel::selectPrintFeedLines,
                onSaveOutletName = { name ->
                    kasirViewModel.saveOutletName(name)
                    posViewModel.syncOutletName(name, kasirState.activeCashierName)
                },
                onReprintLastReceipt = kasirViewModel::reprintLastReceipt,
                onTestPrint = kasirViewModel::printTestReceipt,
                onPrintPageThermal = {
                    val text = posViewModel.buildReportText(
                        isWeekly = false,
                        outletName = effectiveOutletName,
                        cashierName = kasirState.activeCashierName
                    )
                    kasirViewModel.printThermalText(text, label = "Laporan Hari Ini")
                },
                onPrintSystemPdf = {
                    kasirViewModel.dismissPrinterSheet()
                    kasirViewModel.showMessage("Gunakan tombol Cetak Thermal untuk struk langsung")
                },
                onSetOrChangePin = kasirViewModel::openSetPinDialog,
                onClearPin = kasirViewModel::clearKioskPin,
                onStartKioskMode = kasirViewModel::requestEnterKioskMode
            )
        }

        if (kasirState.showSetPinDialog) {
            SetKioskPinDialog(
                onSavePin = kasirViewModel::saveKioskPin,
                onDismiss = kasirViewModel::dismissSetPinDialog
            )
        }

        if (kasirState.showUnlockKioskDialog) {
            UnlockKioskDialog(
                onVerifyPin = kasirViewModel::verifyAndUnlockKiosk,
                onDismiss = kasirViewModel::dismissUnlockKioskDialog
            )
        }

        kasirState.pendingProtectedActionLabel?.let { actionLabel ->
            UnlockKioskDialog(
                titleText = stringResource(R.string.pin_protect_title),
                descriptionText = stringResource(R.string.pin_protect_desc, actionLabel),
                submitLabel = stringResource(R.string.pin_protect_action_submit),
                onVerifyPin = kasirViewModel::verifyProtectedPinAction,
                onDismiss = kasirViewModel::dismissProtectedPinDialog
            )
        }

        if (showUnifiedToolbox) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showUnifiedToolbox = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.toolbox_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ID Kasir: $kasirId",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ToolboxListRow(
                        icon = Icons.Rounded.Replay,
                        title = stringResource(R.string.printer_reprint_last),
                        subtitle = if (kasirState.hasLastPrintedReceipt) {
                            "${kasirState.lastPrintedLabel} (${kasirState.lastPrintedTime})"
                        } else stringResource(R.string.toolbox_reprint_empty),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.reprintLastReceipt()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Print,
                        title = stringResource(R.string.menu_printer_settings),
                        subtitle = if (hasActivePrinter) {
                            stringResource(R.string.status_printer_ready, kasirState.paperWidth.mm)
                        } else stringResource(R.string.status_printer_none),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openPrinterSheet()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Calculate,
                        title = stringResource(R.string.calc_title),
                        subtitle = stringResource(R.string.toolbox_calculator_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openCalculatorSheet()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = stringResource(R.string.menu_cash_drawer),
                        subtitle = stringResource(R.string.drawer_subtitle),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openCashDrawerSheet()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Checklist,
                        title = stringResource(R.string.menu_shift_checklist),
                        subtitle = kasirState.checklistDate,
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openChecklistSheet()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.EditNote,
                        title = stringResource(R.string.menu_shift_notes),
                        subtitle = stringResource(R.string.toolbox_notes_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openShiftNotesSheet()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Schedule,
                        title = stringResource(R.string.toolbox_schedule_short),
                        subtitle = kasirState.shiftLabel,
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openShiftScheduleDialog()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Badge,
                        title = stringResource(R.string.toolbox_cashier_short),
                        subtitle = kasirState.activeCashierName.ifBlank {
                            stringResource(R.string.toolbox_cashier_empty)
                        },
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openCashierDialog()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Backup,
                        title = stringResource(R.string.toolbox_backup_short),
                        subtitle = stringResource(R.string.toolbox_backup_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openBackupDialog()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.toolbox_owner_pin_title),
                        subtitle = stringResource(
                            if (kasirState.hasKioskPin) R.string.toolbox_owner_pin_on
                            else R.string.toolbox_owner_pin_off
                        ),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.openSetPinDialog()
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.toolbox_file_export_title),
                        subtitle = stringResource(R.string.toolbox_file_export_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            val today = CloudPosViewModel.todayIsoDate()
                            backupExportLauncher.launch("backup-judes-kasir-$today.json")
                        }
                    )
                    ToolboxListRow(
                        icon = Icons.Rounded.UploadFile,
                        title = stringResource(R.string.toolbox_file_import_title),
                        subtitle = stringResource(R.string.toolbox_file_import_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.menu_keep_screen_on), style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = kasirState.keepScreenOn,
                            onCheckedChange = { kasirViewModel.toggleKeepScreenOn() }
                        )
                    }

                    ToolboxListRow(
                        icon = Icons.Rounded.Lock,
                        title = stringResource(R.string.menu_enter_kiosk),
                        subtitle = stringResource(R.string.toolbox_kiosk_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            kasirViewModel.requestEnterKioskMode()
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ToolboxListRow(
                        icon = Icons.Rounded.Key,
                        title = stringResource(R.string.toolbox_change_kasir_auth),
                        subtitle = stringResource(R.string.toolbox_change_kasir_auth_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            showChangeCredentialsDialog = true
                        }
                    )

                    if (cloudUserId == null) {
                        ToolboxListRow(
                            icon = Icons.Rounded.CloudOff,
                            title = stringResource(R.string.toolbox_cloud_sync_title),
                            subtitle = stringResource(R.string.toolbox_cloud_sync_off),
                            onClick = {
                                showUnifiedToolbox = false
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        val email = Firebase.auth.currentUser?.email.orEmpty()
                                        kasirViewModel.showMessage(context.getString(R.string.cloud_linked_toast, email))
                                    },
                                    onAuthError = { err -> kasirViewModel.showMessage(err) },
                                    scope = scope
                                )
                            }
                        )
                    } else {
                        ToolboxListRow(
                            icon = Icons.Rounded.CloudDone,
                            title = stringResource(R.string.toolbox_cloud_disconnect),
                            subtitle = stringResource(R.string.toolbox_cloud_sync_on, cloudUserEmail),
                            onClick = {
                                showUnifiedToolbox = false
                                signOutFromGoogle(credentialManager, scope) {
                                    kasirViewModel.showMessage(context.getString(R.string.cloud_unlinked_toast))
                                }
                            }
                        )
                    }

                    ToolboxListRow(
                        icon = Icons.Rounded.OpenInBrowser,
                        title = stringResource(R.string.toolbox_legacy_web),
                        subtitle = stringResource(R.string.toolbox_legacy_web_desc),
                        onClick = {
                            showUnifiedToolbox = false
                            KasirWebViewHelper.openExternalUrl(context, KasirConfig.KASIR_URL)
                        }
                    )

                    ToolboxListRow(
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        title = stringResource(R.string.toolbox_kasir_logout),
                        subtitle = stringResource(R.string.toolbox_kasir_logout_desc),
                        isDestructive = true,
                        onClick = {
                            showUnifiedToolbox = false
                            showLogoutConfirm = true
                        }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        if (showChangeCredentialsDialog) {
            ChangeKasirCredentialsDialog(
                currentKasirId = kasirId,
                onSave = { curPw, newId, newPw ->
                    authManager.changeCredentials(curPw, newId, newPw)
                },
                onSuccess = { updatedId ->
                    showChangeCredentialsDialog = false
                    onCredentialsUpdated(updatedId)
                    kasirViewModel.showMessage(context.getString(R.string.change_auth_saved_toast))
                },
                onDismiss = { showChangeCredentialsDialog = false }
            )
        }

        if (showLogoutConfirm) {
            AlertDialog(
                onDismissRequest = { showLogoutConfirm = false },
                title = { Text(stringResource(R.string.confirm_kasir_logout_title)) },
                text = { Text(stringResource(R.string.confirm_kasir_logout_msg)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showLogoutConfirm = false
                            onKasirLogout()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(stringResource(R.string.confirm_sign_out_btn))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogoutConfirm = false }) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                }
            )
        }

        if (showConnectionDialog) {
            ConnectionStatusDialog(
                syncState = syncState,
                snapshot = syncSnapshot,
                isOnline = kasirState.isOnline,
                cloudUserEmail = cloudUserEmail,
                databaseId = firestoreDbId,
                onVerifyServer = { posViewModel.verifyServerConnection() },
                onLinkGoogle = {
                    showConnectionDialog = false
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            val email = Firebase.auth.currentUser?.email.orEmpty()
                            kasirViewModel.showMessage(context.getString(R.string.cloud_linked_toast, email))
                        },
                        onAuthError = { err -> kasirViewModel.showMessage(err) },
                        scope = scope
                    )
                },
                onDismiss = { showConnectionDialog = false }
            )
        }
    }
}

@Composable
private fun ChangeKasirCredentialsDialog(
    currentKasirId: String,
    onSave: (currentPassword: String, newId: String, newPassword: String) -> Result<String>,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var currentPw by remember { mutableStateOf("") }
    var newId by remember(currentKasirId) { mutableStateOf(currentKasirId) }
    var newPw by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_auth_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; errorMsg = null },
                    label = { Text(stringResource(R.string.change_auth_current_pw)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newId,
                    onValueChange = { newId = it.take(48); errorMsg = null },
                    label = { Text(stringResource(R.string.change_auth_new_id)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it.take(48); errorMsg = null },
                    label = { Text(stringResource(R.string.change_auth_new_pw)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = onSave(currentPw, newId, newPw)
                    res.fold(
                        onSuccess = onSuccess,
                        onFailure = { errorMsg = it.message ?: "Gagal memperbarui akun." }
                    )
                },
                enabled = currentPw.isNotEmpty() && newId.trim().length >= 3 && newPw.length >= 4
            ) {
                Text(stringResource(R.string.kiosk_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}

@Composable
private fun UnifiedTopBar(
    outletName: String,
    isCloudConnected: Boolean,
    isOnline: Boolean,
    hasActivePrinter: Boolean,
    shiftLabel: String,
    clockText: String,
    onOpenCalculator: () -> Unit,
    onOpenPrinter: () -> Unit,
    onOpenToolbox: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_kasir_user_icon),
                contentDescription = stringResource(R.string.cd_brand_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = outletName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isCloudConnected && isOnline -> MaterialTheme.colorScheme.tertiary
                                    !isCloudConnected -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                    )
                    Text(
                        text = buildString {
                            append(
                                when {
                                    isCloudConnected && isOnline -> stringResource(R.string.status_cloud_synced)
                                    isCloudConnected -> stringResource(R.string.status_cloud_offline)
                                    else -> stringResource(R.string.status_local_saved)
                                }
                            )
                            if (shiftLabel.isNotBlank()) append(" · $shiftLabel")
                            if (clockText.isNotBlank()) append(" · $clockText")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onOpenCalculator,
                modifier = Modifier.testTag("topbar_calc_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Calculate,
                    contentDescription = stringResource(R.string.cd_calculator),
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(
                onClick = onOpenPrinter,
                modifier = Modifier.testTag("topbar_printer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Print,
                    contentDescription = stringResource(R.string.cd_open_printer),
                    tint = if (hasActivePrinter) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onOpenToolbox,
                modifier = Modifier.testTag("topbar_toolbox_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = stringResource(R.string.cd_open_toolbox),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: UnifiedTab,
    pendingCount: Int
) {
    if (tab == UnifiedTab.DAPUR && pendingCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (pendingCount > 99) "99+" else pendingCount.toString())
                }
            }
        ) {
            Icon(tab.icon, contentDescription = null)
        }
    } else {
        Icon(tab.icon, contentDescription = null)
    }
}

@Composable
private fun ToolboxListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
