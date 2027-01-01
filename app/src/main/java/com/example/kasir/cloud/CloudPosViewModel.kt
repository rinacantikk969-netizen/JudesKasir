package com.example.kasir.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CartEntry(
    val menuItemId: String,
    val name: String,
    val price: Long,
    val qty: Int = 1,
    val note: String = "",
    val entryKey: String = "${menuItemId}|${note.trim().lowercase()}"
) {
    val subtotal: Long get() = price * qty.coerceAtLeast(1)
}

data class CloudCartState(
    val entries: List<CartEntry> = emptyList(),
    val orderType: OrderType = OrderType.DINE_IN,
    val paymentMethod: PaymentMethod = PaymentMethod.TUNAI,
    val tableOrCustomer: String = "",
    val orderNote: String = "",
    val paidAmountInput: String = "",
    val discountMode: DiscountMode = DiscountMode.NONE,
    val discountInput: String = "",
    val saveAsOpenBill: Boolean = false,
    val isSubmitting: Boolean = false
) {
    val totalQty: Int get() = entries.sumOf { it.qty }
    val subtotalAmount: Long get() = entries.sumOf { it.subtotal }
    val discountComputation: DiscountComputation
        get() = OrderDiscountHelper.compute(subtotalAmount, discountMode, discountInput)
    val discountAmount: Long get() = discountComputation.discountAmount
    val discountLabel: String? get() = discountComputation.label
    val totalAmount: Long get() = discountComputation.finalTotal
    val paidAmountNumeric: Long
        get() = paidAmountInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val changeAmount: Long
        get() = if (!saveAsOpenBill && paymentMethod == PaymentMethod.TUNAI && paidAmountNumeric > totalAmount) {
            paidAmountNumeric - totalAmount
        } else 0L
}

class CloudPosViewModel(
    private val backend: PosDataBackend
) : ViewModel() {

    val isCloudConnected: Boolean get() = backend.isCloudConnected

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _feedbackMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val feedbackMessages: SharedFlow<String> = _feedbackMessages.asSharedFlow()

    private val _cart = MutableStateFlow(CloudCartState())
    val cart: StateFlow<CloudCartState> = _cart.asStateFlow()

    private val _isMenuLoading = MutableStateFlow(true)
    val isMenuLoading: StateFlow<Boolean> = _isMenuLoading.asStateFlow()

    private val _isSeeding = MutableStateFlow(false)
    val isSeeding: StateFlow<Boolean> = _isSeeding.asStateFlow()

    private fun <T> kotlinx.coroutines.flow.Flow<T>.safeCatch(defaultValue: T): kotlinx.coroutines.flow.Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError != null) {
                _errorMessage.value = friendlyFirestoreErrorMessage(fsError)
                emit(defaultValue)
                return@catch
            }
            if (error is CancellationException) throw error
            _errorMessage.value = friendlyFirestoreErrorMessage(error)
            emit(defaultValue)
        }

    val storeSettings: StateFlow<CloudStoreSettings?> = backend.observeStoreSettings()
        .safeCatch(null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val menuItems: StateFlow<List<CloudMenuItem>> = backend.observeMenuItems()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            _isMenuLoading.value = false
            if (fsError != null) {
                _errorMessage.value = friendlyFirestoreErrorMessage(fsError)
                emit(emptyList())
                return@catch
            }
            if (error is CancellationException) throw error
            _errorMessage.value = friendlyFirestoreErrorMessage(error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val orders: StateFlow<List<CloudOrder>> = backend.observeOrders()
        .safeCatch(emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pettyCash: StateFlow<List<CloudPettyCash>> = backend.observePettyCash()
        .safeCatch(emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val drawerReports: StateFlow<List<CloudDrawerReport>> = backend.observeDrawerReports()
        .safeCatch(emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val syncSnapshot: StateFlow<CloudSyncSnapshot> = backend.observeSyncStatus()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            CloudSyncSnapshot(isCloudLinked = backend.isCloudConnected)
        )

    fun verifyServerConnection() {
        if (!backend.isCloudConnected) return
        viewModelScope.launch {
            backend.verifyServerConnection().fold(
                onSuccess = { emitFeedback("Koneksi ke server Firebase owner berhasil!") },
                onFailure = { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
            )
        }
    }

    init {
        ensureStarterCatalogSeeded()
        viewModelScope.launch {
            menuItems.collect { list ->
                if (list.isNotEmpty()) {
                    _isMenuLoading.value = false
                }
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    private fun emitFeedback(message: String) {
        _feedbackMessages.tryEmit(message)
    }

    fun ensureStarterCatalogSeeded() {
        if (_isSeeding.value) return
        viewModelScope.launch {
            _isSeeding.value = true
            val result = backend.seedStarterMenuIfNeeded()
            result.fold(
                onSuccess = { count ->
                    _isMenuLoading.value = false
                    if (count > 0) {
                        emitFeedback("$count menu standar Bakmie Judes siap digunakan")
                    }
                },
                onFailure = { err ->
                    _isMenuLoading.value = false
                    _errorMessage.value = friendlyFirestoreErrorMessage(err)
                }
            )
            _isSeeding.value = false
        }
    }

    fun loadStarterCatalogManually() {
        viewModelScope.launch {
            _isSeeding.value = true
            val existingNames = menuItems.value.map { it.name.trim().lowercase() }.toSet()
            var added = 0
            DefaultBakmieJudesCatalog.ITEMS.forEach { item ->
                if (item.name.trim().lowercase() !in existingNames) {
                    val createRes = backend.saveMenuItem(
                        existingId = null,
                        name = item.name,
                        category = item.category,
                        price = item.price,
                        originalPrice = item.originalPrice,
                        available = item.available,
                        hidden = item.hidden,
                        sortOrder = item.sortOrder
                    )
                    if (createRes.isSuccess) added++
                }
            }
            _isSeeding.value = false
            if (added > 0) {
                emitFeedback("$added menu standar berhasil dimuat")
            } else {
                emitFeedback("Semua menu standar sudah ada di daftar")
            }
        }
    }

    // --- Cart Actions ---
    fun addToCart(item: CloudMenuItem) {
        addToCartWithNote(item, note = "", qtyToAdd = 1)
    }

    fun addToCartWithNote(item: CloudMenuItem, note: String, qtyToAdd: Int = 1) {
        if (!item.available || item.hidden || qtyToAdd <= 0) return
        val cleanNote = note.trim().take(100)
        val key = "${item.id}|${cleanNote.lowercase()}"
        _cart.update { state ->
            val existingIndex = state.entries.indexOfFirst { it.entryKey == key }
            val nextEntries = if (existingIndex >= 0) {
                state.entries.mapIndexed { idx, entry ->
                    if (idx == existingIndex) {
                        entry.copy(qty = (entry.qty + qtyToAdd).coerceAtMost(999))
                    } else entry
                }
            } else {
                state.entries + CartEntry(
                    menuItemId = item.id,
                    name = item.name,
                    price = item.price,
                    qty = qtyToAdd.coerceAtMost(999),
                    note = cleanNote,
                    entryKey = key
                )
            }
            state.copy(entries = nextEntries)
        }
    }

    fun updateCartQty(entryKey: String, delta: Int) {
        _cart.update { state ->
            val nextEntries = state.entries.mapNotNull { entry ->
                if (entry.entryKey == entryKey || entry.menuItemId == entryKey) {
                    val nextQty = entry.qty + delta
                    if (nextQty <= 0) null else entry.copy(qty = nextQty.coerceAtMost(999))
                } else entry
            }
            state.copy(entries = nextEntries)
        }
    }

    fun updateCartItemNote(entryKey: String, note: String) {
        _cart.update { state ->
            val clean = note.take(100)
            state.copy(
                entries = state.entries.map { entry ->
                    if (entry.entryKey == entryKey || entry.menuItemId == entryKey) {
                        entry.copy(note = clean)
                    } else entry
                }
            )
        }
    }

    fun setOrderType(type: OrderType) {
        _cart.update { it.copy(orderType = type) }
    }

    fun setPaymentMethod(method: PaymentMethod) {
        _cart.update { state ->
            state.copy(
                paymentMethod = method,
                saveAsOpenBill = false,
                paidAmountInput = if (method == PaymentMethod.TUNAI) state.paidAmountInput else ""
            )
        }
    }

    fun setSaveAsOpenBill(enabled: Boolean) {
        _cart.update { state ->
            state.copy(
                saveAsOpenBill = enabled,
                paidAmountInput = if (enabled) "" else state.paidAmountInput
            )
        }
    }

    fun setDiscountMode(mode: DiscountMode) {
        _cart.update { state ->
            state.copy(
                discountMode = mode,
                discountInput = if (mode == DiscountMode.NONE) "" else state.discountInput
            )
        }
    }

    fun setDiscountInput(raw: String) {
        _cart.update { state ->
            val maxLen = if (state.discountMode == DiscountMode.PERCENT) 3 else 8
            state.copy(discountInput = raw.filter { it.isDigit() }.take(maxLen))
        }
    }

    fun setTableOrCustomer(value: String) {
        _cart.update { it.copy(tableOrCustomer = value.take(60)) }
    }

    fun setOrderNote(value: String) {
        _cart.update { it.copy(orderNote = value.take(160)) }
    }

    fun setPaidAmountInput(value: String) {
        _cart.update { it.copy(paidAmountInput = value.filter { ch -> ch.isDigit() }.take(10)) }
    }

    fun setExactPaidAmount() {
        _cart.update { it.copy(paidAmountInput = it.totalAmount.toString()) }
    }

    fun clearCart() {
        _cart.value = CloudCartState()
    }

    // --- Checkout & Order Submission ---
    fun submitOrder(
        shiftLabel: String,
        cashierName: String,
        printAfterSave: Boolean,
        onSavedAndMaybePrint: (CloudOrder, Boolean) -> Unit
    ) {
        val currentCart = _cart.value
        if (currentCart.entries.isEmpty() || currentCart.isSubmitting) return
        val total = currentCart.totalAmount
        val isOpenBill = currentCart.saveAsOpenBill
        val paid = when {
            isOpenBill -> 0L
            currentCart.paymentMethod == PaymentMethod.TUNAI ->
                if (currentCart.paidAmountNumeric > 0L) currentCart.paidAmountNumeric else total
            else -> total
        }
        if (!isOpenBill && currentCart.paymentMethod == PaymentMethod.TUNAI && currentCart.paidAmountNumeric in 1L until total) {
            emitFeedback("Uang diterima kurang dari total tagihan.")
            return
        }

        val today = todayIsoDate()
        val timeLabel = currentClockText()
        val prefix = storeSettings.value?.orderPrefix?.ifBlank { "BJ" } ?: "BJ"
        val existingCodesToday = orders.value.filter { it.dateIso == today }.map { it.orderCode }
        val orderCode = CloudOrderCodeHelper.nextOrderCode(prefix, today, existingCodesToday)

        val lineItems = currentCart.entries.map { entry ->
            CloudOrderLineItem(
                name = entry.name,
                qty = entry.qty,
                price = entry.price,
                note = entry.note
            )
        }
        val composedNote = OrderMetaHelper.buildOrderNote(
            userNote = currentCart.orderNote,
            isOpenBill = isOpenBill,
            discountLabel = currentCart.discountLabel
        )

        _cart.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            val result = backend.createOrder(
                orderCode = orderCode,
                dateIso = today,
                timeLabel = timeLabel,
                shiftLabel = shiftLabel,
                cashierName = cashierName.ifBlank { storeSettings.value?.activeCashierName.orEmpty() },
                tableOrCustomer = currentCart.tableOrCustomer,
                orderType = currentCart.orderType,
                paymentMethod = currentCart.paymentMethod,
                items = lineItems,
                totalAmount = total,
                paidAmount = paid,
                note = composedNote,
                printedOnce = printAfterSave
            )
            result.fold(
                onSuccess = { savedOrder ->
                    _cart.value = CloudCartState()
                    val msg = if (isOpenBill) {
                        "Open bill ${savedOrder.orderCode} disimpan (belum bayar)"
                    } else {
                        "Pesanan ${savedOrder.orderCode} berhasil disimpan"
                    }
                    emitFeedback(msg)
                    onSavedAndMaybePrint(savedOrder, printAfterSave)
                },
                onFailure = { err ->
                    _cart.update { it.copy(isSubmitting = false) }
                    val msg = friendlyFirestoreErrorMessage(err)
                    _errorMessage.value = msg
                    emitFeedback(msg)
                }
            )
        }
    }

    fun settleOpenBill(
        order: CloudOrder,
        paymentMethod: PaymentMethod,
        paidInput: Long,
        onSettled: (CloudOrder) -> Unit = {}
    ) {
        val total = order.totalAmount
        val paid = when (paymentMethod) {
            PaymentMethod.TUNAI -> if (paidInput > 0L) paidInput else total
            PaymentMethod.QRIS, PaymentMethod.TRANSFER -> total
        }
        if (paymentMethod == PaymentMethod.TUNAI && paid < total) {
            emitFeedback("Uang diterima kurang dari total tagihan.")
            return
        }
        val change = if (paymentMethod == PaymentMethod.TUNAI) (paid - total).coerceAtLeast(0L) else 0L
        val settledNote = OrderMetaHelper.settleNote(order.note)
        viewModelScope.launch {
            backend.settleOrderPayment(
                orderId = order.id,
                paymentMethod = paymentMethod,
                paidAmount = paid,
                changeAmount = change,
                settledNote = settledNote
            ).fold(
                onSuccess = {
                    val updated = order.copy(
                        paymentMethod = paymentMethod.name,
                        paidAmount = paid,
                        changeAmount = change,
                        note = settledNote
                    )
                    emitFeedback("Tagihan ${order.orderCode} dilunasi (${paymentMethod.label})")
                    onSettled(updated)
                },
                onFailure = { err ->
                    emitFeedback(friendlyFirestoreErrorMessage(err))
                }
            )
        }
    }

    suspend fun exportFullBackupJson(): String = backend.exportFullBackupJson()

    fun importFullBackupJson(rawJson: String) {
        viewModelScope.launch {
            backend.importFullBackupJson(rawJson).fold(
                onSuccess = { count ->
                    emitFeedback("Berhasil memulihkan $count data cadangan lokal")
                },
                onFailure = { err ->
                    emitFeedback(err.message ?: "Gagal memulihkan file cadangan.")
                }
            )
        }
    }

    // --- Kitchen Actions ---
    fun advanceOrderStatus(order: CloudOrder) {
        val next = order.parsedStatus().nextKitchenStatus() ?: return
        viewModelScope.launch {
            backend.updateOrderStatus(order.id, next).onFailure { err ->
                emitFeedback(friendlyFirestoreErrorMessage(err))
            }
        }
    }

    fun cancelOrder(order: CloudOrder) {
        if (order.parsedStatus() == CloudOrderStatus.CANCELLED) return
        viewModelScope.launch {
            backend.updateOrderStatus(order.id, CloudOrderStatus.CANCELLED)
                .onSuccess { emitFeedback("Pesanan ${order.orderCode} dibatalkan") }
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    fun deleteOrder(order: CloudOrder) {
        viewModelScope.launch {
            backend.deleteOrder(order.id)
                .onSuccess { emitFeedback("Pesanan ${order.orderCode} dihapus") }
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    fun markOrderPrinted(orderId: String) {
        viewModelScope.launch {
            backend.markOrderPrinted(orderId)
        }
    }

    // --- Permanent Menu Catalog CRUD ---
    fun saveMenuItem(
        existingId: String?,
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ) {
        viewModelScope.launch {
            val result = backend.saveMenuItem(
                existingId = existingId,
                name = name,
                category = category,
                price = price,
                originalPrice = originalPrice,
                available = available,
                hidden = hidden,
                sortOrder = sortOrder
            )
            result.fold(
                onSuccess = {
                    val where = if (backend.isCloudConnected) "permanen di cloud" else "permanen di perangkat"
                    emitFeedback("Menu \"$name\" disimpan $where")
                },
                onFailure = { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
            )
        }
    }

    fun quickUpdatePrice(item: CloudMenuItem, newPrice: Long) {
        if (newPrice !in 1L..10_000_000L) {
            emitFeedback("Harga harus lebih dari Rp0")
            return
        }
        viewModelScope.launch {
            backend.quickUpdateMenuPrice(item.id, newPrice)
                .onSuccess {
                    val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
                    emitFeedback("Harga ${item.name} diperbarui ke Rp${nf.format(newPrice)}")
                }
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    fun toggleMenuAvailable(item: CloudMenuItem) {
        viewModelScope.launch {
            backend.toggleMenuAvailability(item.id, !item.available)
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    fun toggleMenuHidden(item: CloudMenuItem) {
        viewModelScope.launch {
            backend.toggleMenuHidden(item.id, !item.hidden)
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    fun deleteMenuItem(item: CloudMenuItem) {
        viewModelScope.launch {
            backend.deleteMenuItem(item.id)
                .onSuccess { emitFeedback("Menu \"${item.name}\" dihapus") }
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    // --- Petty Cash & Drawer Reports ---
    fun addPettyCash(
        shiftLabel: String,
        cashierName: String,
        note: String,
        amount: Long
    ) {
        viewModelScope.launch {
            backend.addPettyCash(
                dateIso = todayIsoDate(),
                timeLabel = currentClockText(),
                shiftLabel = shiftLabel,
                cashierName = cashierName,
                note = note,
                amount = amount
            ).onSuccess {
                emitFeedback("Kas keluar berhasil dicatat")
            }.onFailure { err ->
                emitFeedback(friendlyFirestoreErrorMessage(err))
            }
        }
    }

    fun deletePettyCash(entry: CloudPettyCash) {
        viewModelScope.launch {
            backend.deletePettyCash(entry.id)
                .onSuccess { emitFeedback("Catatan kas keluar dihapus") }
                .onFailure { err -> emitFeedback(friendlyFirestoreErrorMessage(err)) }
        }
    }

    fun saveDrawerReport(
        shiftLabel: String,
        cashierName: String,
        totalCash: Long,
        modalAmount: Long,
        netCash: Long,
        qrisTotal: Long,
        transferTotal: Long,
        expectedCash: Long?,
        variance: Long?,
        summaryText: String
    ) {
        viewModelScope.launch {
            backend.saveDrawerReport(
                dateIso = todayIsoDate(),
                dateTimeLabel = currentDateTimeLabel(),
                shiftLabel = shiftLabel,
                cashierName = cashierName,
                totalCash = totalCash,
                modalAmount = modalAmount,
                netCash = netCash,
                qrisTotal = qrisTotal,
                transferTotal = transferTotal,
                expectedCash = expectedCash,
                variance = variance,
                summaryText = summaryText
            )
        }
    }

    fun syncOutletName(outletName: String, cashierName: String) {
        viewModelScope.launch {
            backend.updateStoreSettings(
                outletName = outletName.ifBlank { KasirAuthManager.DEFAULT_SUGGESTED_ID },
                activeCashierName = cashierName,
                orderPrefix = storeSettings.value?.orderPrefix ?: "BJ"
            )
        }
    }

    // --- Report Formatting ---
    fun buildReportText(
        isWeekly: Boolean,
        outletName: String,
        cashierName: String
    ): String {
        val start = if (isWeekly) sevenDaysAgoIsoDate() else todayIsoDate()
        val end = todayIsoDate()
        return buildReportTextForRange(start, end, outletName, cashierName)
    }

    fun buildReportTextForRange(
        startIso: String,
        endIso: String,
        outletName: String,
        cashierName: String
    ): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
        fun rp(v: Long): String = "Rp${nf.format(v)}"

        val periodOrders = SalesAnalyticsHelper.filterOrders(orders.value, startIso, endIso)
        val periodPetty = SalesAnalyticsHelper.filterPettyCash(pettyCash.value, startIso, endIso)
        val analytics = SalesAnalyticsHelper.buildAnalytics(periodOrders)

        val totalSales = periodOrders.sumOf { it.totalAmount }
        val cashTotal = periodOrders.filter { !it.isOpenBill() && it.parsedPaymentMethod() == PaymentMethod.TUNAI }.sumOf { it.totalAmount }
        val qrisTotal = periodOrders.filter { !it.isOpenBill() && it.parsedPaymentMethod() == PaymentMethod.QRIS }.sumOf { it.totalAmount }
        val transferTotal = periodOrders.filter { !it.isOpenBill() && it.parsedPaymentMethod() == PaymentMethod.TRANSFER }.sumOf { it.totalAmount }
        val unpaidTotal = periodOrders.filter { it.isOpenBill() }.sumOf { it.totalAmount }
        val pettyTotal = periodPetty.sumOf { it.amount }
        val netTotal = totalSales - pettyTotal

        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES")
        if (outletName.isNotBlank()) sb.appendLine(outletName.trim())
        val rangeLabel = if (startIso == endIso) {
            SalesAnalyticsHelper.formatDisplayDate(startIso)
        } else {
            "${SalesAnalyticsHelper.formatDisplayDate(startIso)} - ${SalesAnalyticsHelper.formatDisplayDate(endIso)}"
        }
        sb.appendLine("LAPORAN PENJUALAN ($rangeLabel)")
        sb.appendLine("Dicetak: ${currentDateTimeLabel()}")
        if (cashierName.isNotBlank()) sb.appendLine("Kasir: $cashierName")
        sb.appendLine("--------------------------------")
        sb.appendLine("Jumlah Transaksi : ${periodOrders.size}")
        sb.appendLine("Total Omzet      : ${rp(totalSales)}")
        sb.appendLine("  - Tunai        : ${rp(cashTotal)}")
        sb.appendLine("  - QRIS         : ${rp(qrisTotal)}")
        sb.appendLine("  - Transfer     : ${rp(transferTotal)}")
        if (unpaidTotal > 0L) {
            sb.appendLine("  - Belum Bayar  : ${rp(unpaidTotal)}")
        }
        sb.appendLine("Kas Keluar       : ${rp(pettyTotal)}")
        sb.appendLine("Bersih           : ${rp(netTotal)}")
        if (analytics.topMenus.isNotEmpty()) {
            sb.appendLine("--------------------------------")
            sb.appendLine("Menu Terlaris:")
            analytics.topMenus.forEachIndexed { idx, m ->
                sb.appendLine("${idx + 1}. ${m.name} (${m.qty}x) ${rp(m.revenue)}")
            }
        }
        if (analytics.peakHourLabel != null) {
            sb.appendLine("Jam Ramai: ${analytics.peakHourLabel}")
        }
        if (periodPetty.isNotEmpty()) {
            sb.appendLine("--------------------------------")
            sb.appendLine("Rincian Kas Keluar:")
            periodPetty.take(20).forEach { p ->
                sb.appendLine("- ${p.note}: ${rp(p.amount)}")
            }
        }
        return sb.toString().trimEnd()
    }

    companion object {
        fun todayIsoDate(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun sevenDaysAgoIsoDate(): String {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -6)
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }

        fun currentClockText(): String =
            SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

        fun currentDateTimeLabel(): String =
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

        fun formatRupiah(amount: Long): String {
            val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
            return "Rp${nf.format(amount)}"
        }
    }
}
