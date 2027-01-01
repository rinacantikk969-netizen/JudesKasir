package com.example.kasir.cloud

import android.content.Context
import androidx.core.util.AtomicFile
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Unified backend interface implemented by both LocalPosStore (no Google account needed)
 * and FirestoreCloudBackend (real-time multi-device sync after optional Google Sign-In).
 */
interface PosDataBackend {
    val isCloudConnected: Boolean
    fun observeStoreSettings(): Flow<CloudStoreSettings?>
    fun observeMenuItems(): Flow<List<CloudMenuItem>>
    fun observeOrders(): Flow<List<CloudOrder>>
    fun observePettyCash(): Flow<List<CloudPettyCash>>
    fun observeDrawerReports(): Flow<List<CloudDrawerReport>>
    fun observeSyncStatus(): Flow<CloudSyncSnapshot>
    suspend fun verifyServerConnection(): Result<Unit>

    suspend fun seedStarterMenuIfNeeded(): Result<Int>
    suspend fun updateStoreSettings(outletName: String, activeCashierName: String, orderPrefix: String): Result<Unit>
    suspend fun saveMenuItem(
        existingId: String?,
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ): Result<String>
    suspend fun quickUpdateMenuPrice(itemId: String, newPrice: Long): Result<Unit>
    suspend fun toggleMenuAvailability(itemId: String, available: Boolean): Result<Unit>
    suspend fun toggleMenuHidden(itemId: String, hidden: Boolean): Result<Unit>
    suspend fun deleteMenuItem(itemId: String): Result<Unit>

    suspend fun createOrder(
        orderCode: String,
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        tableOrCustomer: String,
        orderType: OrderType,
        paymentMethod: PaymentMethod,
        items: List<CloudOrderLineItem>,
        totalAmount: Long,
        paidAmount: Long,
        note: String,
        printedOnce: Boolean
    ): Result<CloudOrder>
    suspend fun updateOrderStatus(orderId: String, nextStatus: CloudOrderStatus): Result<Unit>
    suspend fun markOrderPrinted(orderId: String): Result<Unit>
    suspend fun settleOrderPayment(
        orderId: String,
        paymentMethod: PaymentMethod,
        paidAmount: Long,
        changeAmount: Long,
        settledNote: String
    ): Result<Unit>
    suspend fun deleteOrder(orderId: String): Result<Unit>

    suspend fun addPettyCash(
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        note: String,
        amount: Long
    ): Result<Unit>
    suspend fun deletePettyCash(entryId: String): Result<Unit>

    suspend fun saveDrawerReport(
        dateIso: String,
        dateTimeLabel: String,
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
    ): Result<Unit>

    suspend fun exportFullBackupJson(): String
    suspend fun importFullBackupJson(rawJson: String): Result<Int>
}

class FirestorePosBackend(
    private val repository: CloudPosRepository,
    private val userId: String
) : PosDataBackend {
    override val isCloudConnected: Boolean = true
    override fun observeStoreSettings(): Flow<CloudStoreSettings?> = repository.observeStoreSettings(userId)
    override fun observeMenuItems(): Flow<List<CloudMenuItem>> = repository.observeMenuItems(userId)
    override fun observeOrders(): Flow<List<CloudOrder>> = repository.observeOrders(userId)
    override fun observePettyCash(): Flow<List<CloudPettyCash>> = repository.observePettyCash(userId)
    override fun observeDrawerReports(): Flow<List<CloudDrawerReport>> = repository.observeDrawerReports(userId)
    override fun observeSyncStatus(): Flow<CloudSyncSnapshot> = repository.observeSyncStatus(userId)
    override suspend fun verifyServerConnection(): Result<Unit> = repository.checkServerConnection(userId)

    override suspend fun seedStarterMenuIfNeeded(): Result<Int> = repository.seedStarterMenuIfNeeded(userId)
    override suspend fun updateStoreSettings(outletName: String, activeCashierName: String, orderPrefix: String): Result<Unit> =
        repository.updateStoreSettings(userId, outletName, activeCashierName, orderPrefix)

    override suspend fun saveMenuItem(
        existingId: String?,
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ): Result<String> = repository.saveMenuItem(userId, existingId, name, category, price, originalPrice, available, hidden, sortOrder)

    override suspend fun quickUpdateMenuPrice(itemId: String, newPrice: Long): Result<Unit> =
        repository.quickUpdateMenuPrice(userId, itemId, newPrice)

    override suspend fun toggleMenuAvailability(itemId: String, available: Boolean): Result<Unit> =
        repository.toggleMenuAvailability(userId, itemId, available)

    override suspend fun toggleMenuHidden(itemId: String, hidden: Boolean): Result<Unit> =
        repository.toggleMenuHidden(userId, itemId, hidden)

    override suspend fun deleteMenuItem(itemId: String): Result<Unit> =
        repository.deleteMenuItem(userId, itemId)

    override suspend fun createOrder(
        orderCode: String,
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        tableOrCustomer: String,
        orderType: OrderType,
        paymentMethod: PaymentMethod,
        items: List<CloudOrderLineItem>,
        totalAmount: Long,
        paidAmount: Long,
        note: String,
        printedOnce: Boolean
    ): Result<CloudOrder> = repository.createOrder(
        userId, orderCode, dateIso, timeLabel, shiftLabel, cashierName,
        tableOrCustomer, orderType, paymentMethod, items, totalAmount, paidAmount, note, printedOnce
    )

    override suspend fun updateOrderStatus(orderId: String, nextStatus: CloudOrderStatus): Result<Unit> =
        repository.updateOrderStatus(userId, orderId, nextStatus)

    override suspend fun markOrderPrinted(orderId: String): Result<Unit> =
        repository.markOrderPrinted(userId, orderId)

    override suspend fun settleOrderPayment(
        orderId: String,
        paymentMethod: PaymentMethod,
        paidAmount: Long,
        changeAmount: Long,
        settledNote: String
    ): Result<Unit> = repository.settleOrderPayment(userId, orderId, paymentMethod, paidAmount, changeAmount, settledNote)

    override suspend fun deleteOrder(orderId: String): Result<Unit> =
        repository.deleteOrder(userId, orderId)

    override suspend fun addPettyCash(
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        note: String,
        amount: Long
    ): Result<Unit> = repository.addPettyCash(userId, dateIso, timeLabel, shiftLabel, cashierName, note, amount)

    override suspend fun deletePettyCash(entryId: String): Result<Unit> =
        repository.deletePettyCash(userId, entryId)

    override suspend fun saveDrawerReport(
        dateIso: String,
        dateTimeLabel: String,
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
    ): Result<Unit> = repository.saveDrawerReport(
        userId, dateIso, dateTimeLabel, shiftLabel, cashierName,
        totalCash, modalAmount, netCash, qrisTotal, transferTotal, expectedCash, variance, summaryText
    )

    override suspend fun exportFullBackupJson(): String = ""

    override suspend fun importFullBackupJson(rawJson: String): Result<Int> =
        Result.failure(UnsupportedOperationException("Pemulihan file JSON hanya tersedia untuk mode penyimpanan lokal."))
}

/**
 * Permanent local on-device store backed by AtomicFile JSON inside app-private filesDir.
 * Enables full standalone Judes Kasir operation (no Google login required, never resets daily).
 */
class LocalPosStore(context: Context) : PosDataBackend {
    override val isCloudConnected: Boolean = false

    private val dir = File(context.applicationContext.filesDir, "judes_pos_local").apply { mkdirs() }
    private val settingsFile = AtomicFile(File(dir, "store_settings.json"))
    private val menuFile = AtomicFile(File(dir, "menu_items.json"))
    private val ordersFile = AtomicFile(File(dir, "orders.json"))
    private val pettyFile = AtomicFile(File(dir, "petty_cash.json"))
    private val drawerFile = AtomicFile(File(dir, "drawer_reports.json"))

    private val lock = Any()

    private val settingsFlow = MutableStateFlow(loadSettings())
    private val menuFlow = MutableStateFlow(loadMenuItems())
    private val ordersFlow = MutableStateFlow(loadOrders())
    private val pettyFlow = MutableStateFlow(loadPettyCash())
    private val drawerFlow = MutableStateFlow(loadDrawerReports())

    override fun observeStoreSettings(): Flow<CloudStoreSettings?> = settingsFlow.asStateFlow()
    override fun observeMenuItems(): Flow<List<CloudMenuItem>> = menuFlow.asStateFlow()
    override fun observeOrders(): Flow<List<CloudOrder>> = ordersFlow.asStateFlow()
    override fun observePettyCash(): Flow<List<CloudPettyCash>> = pettyFlow.asStateFlow()
    override fun observeDrawerReports(): Flow<List<CloudDrawerReport>> = drawerFlow.asStateFlow()
    private val localSyncFlow = MutableStateFlow(CloudSyncSnapshot(isCloudLinked = false))
    override fun observeSyncStatus(): Flow<CloudSyncSnapshot> = localSyncFlow.asStateFlow()
    override suspend fun verifyServerConnection(): Result<Unit> = Result.success(Unit)

    override suspend fun seedStarterMenuIfNeeded(): Result<Int> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val currentSettings = settingsFlow.value
            if (currentSettings?.menuSeeded == true) return@withContext Result.success(0)

            var seededCount = 0
            if (menuFlow.value.isEmpty()) {
                val now = Timestamp.now()
                val items = DefaultBakmieJudesCatalog.ITEMS.map { it.copy(createdAt = now, updatedAt = now) }
                saveMenuItemsLocked(items)
                menuFlow.value = items
                seededCount = items.size
            }
            val updatedSettings = (currentSettings ?: CloudStoreSettings(outletName = KasirAuthManager.DEFAULT_SUGGESTED_ID))
                .copy(menuSeeded = true, updatedAt = Timestamp.now())
            saveSettingsLocked(updatedSettings)
            settingsFlow.value = updatedSettings
            Result.success(seededCount)
        }
    }

    override suspend fun updateStoreSettings(outletName: String, activeCashierName: String, orderPrefix: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val cur = settingsFlow.value ?: CloudStoreSettings()
                val next = cur.copy(
                    outletName = outletName.trim().take(80).ifEmpty { KasirAuthManager.DEFAULT_SUGGESTED_ID },
                    activeCashierName = activeCashierName.trim().take(60),
                    orderPrefix = orderPrefix.trim().uppercase().ifEmpty { "BJ" }.take(16),
                    menuSeeded = true,
                    updatedAt = Timestamp.now()
                )
                saveSettingsLocked(next)
                settingsFlow.value = next
                Result.success(Unit)
            }
        }

    override suspend fun saveMenuItem(
        existingId: String?,
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().take(100)
        val cleanCategory = category.trim().ifEmpty { "Bakmie" }.take(40)
        if (cleanName.isEmpty() || price <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Nama menu dan harga harus valid."))
        }
        val safePrice = price.coerceIn(1L, 10_000_000L)
        val safeOrigPrice = if (originalPrice > 0L) originalPrice.coerceIn(0L, 10_000_000L) else safePrice
        val docId = existingId?.takeIf { it.isNotBlank() }
            ?: "menu_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        synchronized(lock) {
            val now = Timestamp.now()
            val cur = menuFlow.value
            val updated = if (existingId.isNullOrBlank()) {
                (cur + CloudMenuItem(
                    id = docId,
                    name = cleanName,
                    category = cleanCategory,
                    price = safePrice,
                    originalPrice = safeOrigPrice,
                    available = available,
                    hidden = hidden,
                    sortOrder = sortOrder.coerceIn(0L, 10_000L),
                    createdAt = now,
                    updatedAt = now
                )).sortedBy { it.sortOrder }
            } else {
                cur.map {
                    if (it.id == docId) it.copy(
                        name = cleanName,
                        category = cleanCategory,
                        price = safePrice,
                        originalPrice = safeOrigPrice,
                        available = available,
                        hidden = hidden,
                        sortOrder = sortOrder.coerceIn(0L, 10_000L),
                        updatedAt = now
                    ) else it
                }.sortedBy { it.sortOrder }
            }
            saveMenuItemsLocked(updated)
            menuFlow.value = updated
            Result.success(docId)
        }
    }

    override suspend fun quickUpdateMenuPrice(itemId: String, newPrice: Long): Result<Unit> = withContext(Dispatchers.IO) {
        if (itemId.isBlank() || newPrice !in 1L..10_000_000L) {
            return@withContext Result.failure(IllegalArgumentException("Harga tidak valid."))
        }
        synchronized(lock) {
            val updated = menuFlow.value.map {
                if (it.id == itemId) it.copy(price = newPrice, updatedAt = Timestamp.now()) else it
            }
            saveMenuItemsLocked(updated)
            menuFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun toggleMenuAvailability(itemId: String, available: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = menuFlow.value.map {
                if (it.id == itemId) it.copy(available = available, updatedAt = Timestamp.now()) else it
            }
            saveMenuItemsLocked(updated)
            menuFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun toggleMenuHidden(itemId: String, hidden: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = menuFlow.value.map {
                if (it.id == itemId) it.copy(hidden = hidden, updatedAt = Timestamp.now()) else it
            }
            saveMenuItemsLocked(updated)
            menuFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun deleteMenuItem(itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = menuFlow.value.filterNot { it.id == itemId }
            saveMenuItemsLocked(updated)
            menuFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun createOrder(
        orderCode: String,
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        tableOrCustomer: String,
        orderType: OrderType,
        paymentMethod: PaymentMethod,
        items: List<CloudOrderLineItem>,
        totalAmount: Long,
        paidAmount: Long,
        note: String,
        printedOnce: Boolean
    ): Result<CloudOrder> = withContext(Dispatchers.IO) {
        if (items.isEmpty() || items.size > 40) {
            return@withContext Result.failure(IllegalArgumentException("Pilih minimal 1 item menu (maksimal 40)."))
        }
        val isOpenBill = note.contains(OrderMetaHelper.OPEN_BILL_TAG, ignoreCase = true)
        val safeTotal = totalAmount.coerceIn(0L, 100_000_000L)
        val safePaid = when {
            isOpenBill -> 0L
            paymentMethod == PaymentMethod.TUNAI -> (if (paidAmount > 0L) paidAmount else safeTotal).coerceIn(0L, 100_000_000L)
            else -> safeTotal
        }
        val safeChange = if (!isOpenBill && paymentMethod == PaymentMethod.TUNAI) {
            (safePaid - safeTotal).coerceAtLeast(0L)
        } else 0L
        val docId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val now = Timestamp.now()
        val order = CloudOrder(
            id = docId,
            orderCode = orderCode.trim().take(40),
            dateIso = dateIso.take(10),
            timeLabel = timeLabel.take(10),
            shiftLabel = shiftLabel.trim().take(40),
            cashierName = cashierName.trim().take(60),
            tableOrCustomer = tableOrCustomer.trim().take(60),
            orderType = orderType.name,
            paymentMethod = paymentMethod.name,
            status = CloudOrderStatus.PENDING.name,
            items = items.map { it.toMap() },
            totalAmount = safeTotal,
            paidAmount = safePaid,
            changeAmount = safeChange,
            note = note.trim().take(200),
            printedOnce = printedOnce,
            createdAt = now,
            updatedAt = now
        )
        synchronized(lock) {
            val updated = (listOf(order) + ordersFlow.value).take(250)
            saveOrdersLocked(updated)
            ordersFlow.value = updated
        }
        Result.success(order)
    }

    override suspend fun updateOrderStatus(orderId: String, nextStatus: CloudOrderStatus): Result<Unit> =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val updated = ordersFlow.value.map {
                    if (it.id == orderId && it.parsedStatus() != CloudOrderStatus.CANCELLED) {
                        it.copy(status = nextStatus.name, updatedAt = Timestamp.now())
                    } else it
                }
                saveOrdersLocked(updated)
                ordersFlow.value = updated
                Result.success(Unit)
            }
        }

    override suspend fun markOrderPrinted(orderId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = ordersFlow.value.map {
                if (it.id == orderId) it.copy(printedOnce = true, updatedAt = Timestamp.now()) else it
            }
            saveOrdersLocked(updated)
            ordersFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun settleOrderPayment(
        orderId: String,
        paymentMethod: PaymentMethod,
        paidAmount: Long,
        changeAmount: Long,
        settledNote: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = ordersFlow.value.map {
                if (it.id == orderId && it.parsedStatus() != CloudOrderStatus.CANCELLED) {
                    it.copy(
                        paymentMethod = paymentMethod.name,
                        paidAmount = paidAmount.coerceIn(0L, 100_000_000L),
                        changeAmount = changeAmount.coerceIn(0L, 100_000_000L),
                        note = settledNote.trim().take(200),
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
            saveOrdersLocked(updated)
            ordersFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun deleteOrder(orderId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = ordersFlow.value.filterNot { it.id == orderId }
            saveOrdersLocked(updated)
            ordersFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun addPettyCash(
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        note: String,
        amount: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanNote = note.trim().take(120)
        if (cleanNote.isEmpty() || amount !in 1L..50_000_000L) {
            return@withContext Result.failure(IllegalArgumentException("Isi keterangan dan nominal valid."))
        }
        val now = Timestamp.now()
        val entry = CloudPettyCash(
            id = "pc_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            dateIso = dateIso.take(10),
            timeLabel = timeLabel.take(10),
            shiftLabel = shiftLabel.trim().take(40),
            cashierName = cashierName.trim().take(60),
            note = cleanNote,
            amount = amount,
            createdAt = now,
            updatedAt = now
        )
        synchronized(lock) {
            val updated = (listOf(entry) + pettyFlow.value).take(150)
            savePettyLocked(updated)
            pettyFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun deletePettyCash(entryId: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = pettyFlow.value.filterNot { it.id == entryId }
            savePettyLocked(updated)
            pettyFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun saveDrawerReport(
        dateIso: String,
        dateTimeLabel: String,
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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val now = Timestamp.now()
        val report = CloudDrawerReport(
            id = "dr_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            dateIso = dateIso.take(10),
            dateTimeLabel = dateTimeLabel.take(40),
            shiftLabel = shiftLabel.trim().take(40),
            cashierName = cashierName.trim().take(60),
            totalCash = totalCash.coerceIn(0L, 500_000_000L),
            modalAmount = modalAmount.coerceIn(0L, 500_000_000L),
            netCash = netCash.coerceIn(-500_000_000L, 500_000_000L),
            qrisTotal = qrisTotal.coerceIn(0L, 500_000_000L),
            transferTotal = transferTotal.coerceIn(0L, 500_000_000L),
            hasExpectedCash = expectedCash != null,
            expectedCash = (expectedCash ?: 0L).coerceIn(0L, 500_000_000L),
            variance = (variance ?: 0L).coerceIn(-500_000_000L, 500_000_000L),
            summaryText = summaryText.take(2000),
            createdAt = now,
            updatedAt = now
        )
        synchronized(lock) {
            val updated = (listOf(report) + drawerFlow.value).take(60)
            saveDrawerLocked(updated)
            drawerFlow.value = updated
            Result.success(Unit)
        }
    }

    override suspend fun exportFullBackupJson(): String = withContext(Dispatchers.IO) {
        synchronized(lock) {
            LocalPosBackupCodec.encode(
                LocalPosBackupPayload(
                    settings = settingsFlow.value,
                    menuItems = menuFlow.value,
                    orders = ordersFlow.value,
                    pettyCash = pettyFlow.value,
                    drawerReports = drawerFlow.value
                )
            )
        }
    }

    override suspend fun importFullBackupJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        val payload = LocalPosBackupCodec.decode(rawJson)
            ?: return@withContext Result.failure(IllegalArgumentException("File cadangan Judes Kasir tidak valid."))
        synchronized(lock) {
            payload.settings?.let {
                saveSettingsLocked(it)
                settingsFlow.value = it
            }
            if (payload.menuItems.isNotEmpty()) {
                val sorted = payload.menuItems.sortedBy { it.sortOrder }
                saveMenuItemsLocked(sorted)
                menuFlow.value = sorted
            }
            saveOrdersLocked(payload.orders)
            ordersFlow.value = payload.orders
            savePettyLocked(payload.pettyCash)
            pettyFlow.value = payload.pettyCash
            saveDrawerLocked(payload.drawerReports)
            drawerFlow.value = payload.drawerReports
            Result.success(payload.totalRecords)
        }
    }

    // --- AtomicFile JSON Persistence Helpers ---
    private fun readText(file: AtomicFile): String? = try {
        if (!file.baseFile.exists()) null else String(file.readFully(), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    private fun writeText(file: AtomicFile, content: String) {
        val stream = try {
            file.startWrite()
        } catch (_: Exception) {
            return
        }
        try {
            stream.write(content.toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (_: Exception) {
            file.failWrite(stream)
        }
    }

    private fun loadSettings(): CloudStoreSettings? {
        val raw = readText(settingsFile) ?: return null
        return try {
            val obj = JSONObject(raw)
            CloudStoreSettings(
                id = "store",
                outletName = obj.optString("outletName", KasirAuthManager.DEFAULT_SUGGESTED_ID),
                activeCashierName = obj.optString("activeCashierName", ""),
                orderPrefix = obj.optString("orderPrefix", "BJ"),
                menuSeeded = obj.optBoolean("menuSeeded", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun saveSettingsLocked(settings: CloudStoreSettings) {
        val obj = JSONObject()
            .put("outletName", settings.outletName)
            .put("activeCashierName", settings.activeCashierName)
            .put("orderPrefix", settings.orderPrefix)
            .put("menuSeeded", settings.menuSeeded)
        writeText(settingsFile, obj.toString())
    }

    private fun loadMenuItems(): List<CloudMenuItem> {
        val raw = readText(menuFile) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CloudMenuItem(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            category = o.optString("category", "Bakmie"),
                            price = o.optLong("price", 0L),
                            originalPrice = o.optLong("originalPrice", 0L),
                            available = o.optBoolean("available", true),
                            hidden = o.optBoolean("hidden", false),
                            sortOrder = o.optLong("sortOrder", 0L)
                        )
                    )
                }
            }.sortedBy { it.sortOrder }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveMenuItemsLocked(items: List<CloudMenuItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("category", item.category)
                    .put("price", item.price)
                    .put("originalPrice", item.originalPrice)
                    .put("available", item.available)
                    .put("hidden", item.hidden)
                    .put("sortOrder", item.sortOrder)
            )
        }
        writeText(menuFile, arr.toString())
    }

    private fun loadOrders(): List<CloudOrder> {
        val raw = readText(ordersFile) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val itemsArr = o.optJSONArray("items") ?: JSONArray()
                    val mappedItems = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val io = itemsArr.optJSONObject(j) ?: continue
                            add(
                                mapOf<String, Any>(
                                    "name" to io.optString("name"),
                                    "qty" to io.optInt("qty", 1),
                                    "price" to io.optLong("price", 0L),
                                    "note" to io.optString("note", "")
                                )
                            )
                        }
                    }
                    add(
                        CloudOrder(
                            id = o.optString("id"),
                            orderCode = o.optString("orderCode"),
                            dateIso = o.optString("dateIso"),
                            timeLabel = o.optString("timeLabel"),
                            shiftLabel = o.optString("shiftLabel"),
                            cashierName = o.optString("cashierName"),
                            tableOrCustomer = o.optString("tableOrCustomer"),
                            orderType = o.optString("orderType", OrderType.DINE_IN.name),
                            paymentMethod = o.optString("paymentMethod", PaymentMethod.TUNAI.name),
                            status = o.optString("status", CloudOrderStatus.PENDING.name),
                            items = mappedItems,
                            totalAmount = o.optLong("totalAmount", 0L),
                            paidAmount = o.optLong("paidAmount", 0L),
                            changeAmount = o.optLong("changeAmount", 0L),
                            note = o.optString("note", ""),
                            printedOnce = o.optBoolean("printedOnce", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveOrdersLocked(orders: List<CloudOrder>) {
        val arr = JSONArray()
        orders.forEach { order ->
            val itemsArr = JSONArray()
            order.parsedItems().forEach { item ->
                itemsArr.put(
                    JSONObject()
                        .put("name", item.name)
                        .put("qty", item.qty)
                        .put("price", item.price)
                        .put("note", item.note)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", order.id)
                    .put("orderCode", order.orderCode)
                    .put("dateIso", order.dateIso)
                    .put("timeLabel", order.timeLabel)
                    .put("shiftLabel", order.shiftLabel)
                    .put("cashierName", order.cashierName)
                    .put("tableOrCustomer", order.tableOrCustomer)
                    .put("orderType", order.orderType)
                    .put("paymentMethod", order.paymentMethod)
                    .put("status", order.status)
                    .put("items", itemsArr)
                    .put("totalAmount", order.totalAmount)
                    .put("paidAmount", order.paidAmount)
                    .put("changeAmount", order.changeAmount)
                    .put("note", order.note)
                    .put("printedOnce", order.printedOnce)
            )
        }
        writeText(ordersFile, arr.toString())
    }

    private fun loadPettyCash(): List<CloudPettyCash> {
        val raw = readText(pettyFile) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CloudPettyCash(
                            id = o.optString("id"),
                            dateIso = o.optString("dateIso"),
                            timeLabel = o.optString("timeLabel"),
                            shiftLabel = o.optString("shiftLabel"),
                            cashierName = o.optString("cashierName"),
                            note = o.optString("note"),
                            amount = o.optLong("amount", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePettyLocked(list: List<CloudPettyCash>) {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("dateIso", entry.dateIso)
                    .put("timeLabel", entry.timeLabel)
                    .put("shiftLabel", entry.shiftLabel)
                    .put("cashierName", entry.cashierName)
                    .put("note", entry.note)
                    .put("amount", entry.amount)
            )
        }
        writeText(pettyFile, arr.toString())
    }

    private fun loadDrawerReports(): List<CloudDrawerReport> {
        val raw = readText(drawerFile) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CloudDrawerReport(
                            id = o.optString("id"),
                            dateIso = o.optString("dateIso"),
                            dateTimeLabel = o.optString("dateTimeLabel"),
                            shiftLabel = o.optString("shiftLabel"),
                            cashierName = o.optString("cashierName"),
                            totalCash = o.optLong("totalCash", 0L),
                            modalAmount = o.optLong("modalAmount", 0L),
                            netCash = o.optLong("netCash", 0L),
                            qrisTotal = o.optLong("qrisTotal", 0L),
                            transferTotal = o.optLong("transferTotal", 0L),
                            hasExpectedCash = o.optBoolean("hasExpectedCash", false),
                            expectedCash = o.optLong("expectedCash", 0L),
                            variance = o.optLong("variance", 0L),
                            summaryText = o.optString("summaryText", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveDrawerLocked(list: List<CloudDrawerReport>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("dateIso", r.dateIso)
                    .put("dateTimeLabel", r.dateTimeLabel)
                    .put("shiftLabel", r.shiftLabel)
                    .put("cashierName", r.cashierName)
                    .put("totalCash", r.totalCash)
                    .put("modalAmount", r.modalAmount)
                    .put("netCash", r.netCash)
                    .put("qrisTotal", r.qrisTotal)
                    .put("transferTotal", r.transferTotal)
                    .put("hasExpectedCash", r.hasExpectedCash)
                    .put("expectedCash", r.expectedCash)
                    .put("variance", r.variance)
                    .put("summaryText", r.summaryText)
            )
        }
        writeText(drawerFile, arr.toString())
    }
}
