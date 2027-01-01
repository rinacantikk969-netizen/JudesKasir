package com.example.kasir.cloud

import android.content.Context
import com.example.R
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CloudPosRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Silakan masuk dengan akun Google terlebih dahulu.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private val syncLock = Any()
    private val pendingByCollection = mutableMapOf<String, Int>()
    private val _syncSnapshot = MutableStateFlow(CloudSyncSnapshot(isCloudLinked = true))
    val syncSnapshot: StateFlow<CloudSyncSnapshot> = _syncSnapshot.asStateFlow()

    private fun recordSnapshotMeta(collectionKey: String, pendingCount: Int, isFromCache: Boolean) {
        val totalPending = synchronized(syncLock) {
            pendingByCollection[collectionKey] = pendingCount.coerceAtLeast(0)
            pendingByCollection.values.sum()
        }
        val confirmedServer = !isFromCache && totalPending == 0
        _syncSnapshot.update { prev ->
            prev.copy(
                isCloudLinked = true,
                pendingWritesCount = totalPending,
                isFromCache = isFromCache,
                hasServerAck = prev.hasServerAck || confirmedServer,
                lastSyncedAtMs = if (confirmedServer) System.currentTimeMillis() else prev.lastSyncedAtMs,
                lastError = if (confirmedServer) null else prev.lastError
            )
        }
    }

    private fun recordSyncError(message: String?) {
        _syncSnapshot.update { prev ->
            prev.copy(
                isCloudLinked = true,
                isChecking = false,
                lastError = message
            )
        }
    }

    fun observeSyncStatus(userId: String): Flow<CloudSyncSnapshot> = _syncSnapshot.asStateFlow()

    suspend fun checkServerConnection(userId: String): Result<Unit> {
        _syncSnapshot.update { it.copy(isCloudLinked = true, isChecking = true) }
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            userDoc(uid).collection("settings").document("store")
                .get(Source.SERVER)
                .await()
            val pendingTotal = synchronized(syncLock) { pendingByCollection.values.sum() }
            _syncSnapshot.update { prev ->
                prev.copy(
                    isCloudLinked = true,
                    isChecking = false,
                    isFromCache = false,
                    hasServerAck = true,
                    pendingWritesCount = pendingTotal,
                    lastSyncedAtMs = System.currentTimeMillis(),
                    lastError = null
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val friendly = friendlyFirestoreErrorMessage(e)
            recordSyncError(friendly)
            Result.failure(e)
        }
    }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null) {
                recordSyncError(friendlyFirestoreErrorMessage(toLog))
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, op, path)
                }
            }
            throw error
        }

    // --- Real-time Streams ---
    fun observeStoreSettings(userId: String): Flow<CloudStoreSettings?> = flow {
        val path = "users/$userId/settings/store"
        emitAll(
            userDoc(userId).collection("settings").document("store")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CloudStoreSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeMenuItems(userId: String): Flow<List<CloudMenuItem>> = flow {
        val path = "users/$userId/menu_items"
        emitAll(
            userDoc(userId).collection("menu_items")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudMenuItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeOrders(userId: String): Flow<List<CloudOrder>> = flow {
        val path = "users/$userId/orders"
        emitAll(
            userDoc(userId).collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(250)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val pendingCount = snap.documents.count { it.metadata.hasPendingWrites() }
                        .let { if (it == 0 && snap.metadata.hasPendingWrites()) 1 else it }
                    recordSnapshotMeta("orders", pendingCount, snap.metadata.isFromCache)
                    snap.toObjects(CloudOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observePettyCash(userId: String): Flow<List<CloudPettyCash>> = flow {
        val path = "users/$userId/petty_cash"
        emitAll(
            userDoc(userId).collection("petty_cash")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(150)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val pendingCount = snap.documents.count { it.metadata.hasPendingWrites() }
                        .let { if (it == 0 && snap.metadata.hasPendingWrites()) 1 else it }
                    recordSnapshotMeta("petty_cash", pendingCount, snap.metadata.isFromCache)
                    snap.toObjects(CloudPettyCash::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeDrawerReports(userId: String): Flow<List<CloudDrawerReport>> = flow {
        val path = "users/$userId/drawer_reports"
        emitAll(
            userDoc(userId).collection("drawer_reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val pendingCount = snap.documents.count { it.metadata.hasPendingWrites() }
                        .let { if (it == 0 && snap.metadata.hasPendingWrites()) 1 else it }
                    recordSnapshotMeta("drawer_reports", pendingCount, snap.metadata.isFromCache)
                    snap.toObjects(CloudDrawerReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    // --- One-time Initial Seed (never overwrites existing user menu!) ---
    suspend fun seedStarterMenuIfNeeded(userId: String): Result<Int> {
        var path = "users/$userId/settings/store"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            val settingsRef = userDoc(uid).collection("settings").document("store")
            val settingsSnap = settingsRef.get().await()
            val alreadySeeded = settingsSnap.getBoolean("menuSeeded") == true
            if (alreadySeeded) return Result.success(0)

            val existingMenu = userDoc(uid).collection("menu_items").limit(1).get().await()
            val batch = db.batch()
            var seededCount = 0

            if (existingMenu.isEmpty) {
                path = "users/$uid/menu_items"
                DefaultBakmieJudesCatalog.ITEMS.forEach { item ->
                    val ref = userDoc(uid).collection("menu_items").document(item.id)
                    batch.set(
                        ref,
                        mapOf(
                            "name" to item.name,
                            "category" to item.category,
                            "price" to item.price,
                            "originalPrice" to item.originalPrice,
                            "available" to item.available,
                            "hidden" to item.hidden,
                            "sortOrder" to item.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    seededCount++
                }
            }

            path = "users/$uid/settings/store"
            if (settingsSnap.exists()) {
                batch.update(
                    settingsRef,
                    mapOf(
                        "menuSeeded" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    settingsRef,
                    mapOf(
                        "outletName" to "Bakmie Judes",
                        "activeCashierName" to "",
                        "orderPrefix" to "BJ",
                        "menuSeeded" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(seededCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Store Settings ---
    suspend fun updateStoreSettings(
        userId: String,
        outletName: String,
        activeCashierName: String,
        orderPrefix: String
    ): Result<Unit> {
        val path = "users/$userId/settings/store"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            val ref = userDoc(uid).collection("settings").document("store")
            val snap = ref.get().await()
            val cleanOutlet = outletName.trim().take(80)
            val cleanCashier = activeCashierName.trim().take(60)
            val cleanPrefix = orderPrefix.trim().uppercase().ifEmpty { "BJ" }.take(16)
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "outletName" to cleanOutlet,
                        "activeCashierName" to cleanCashier,
                        "orderPrefix" to cleanPrefix,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "outletName" to cleanOutlet,
                        "activeCashierName" to cleanCashier,
                        "orderPrefix" to cleanPrefix,
                        "menuSeeded" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Permanent Menu Catalog CRUD ---
    suspend fun saveMenuItem(
        userId: String,
        existingId: String?,
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ): Result<String> {
        val cleanName = name.trim().take(100)
        val cleanCategory = category.trim().ifEmpty { "Bakmie" }.take(40)
        if (cleanName.isEmpty() || price <= 0L) {
            return Result.failure(IllegalArgumentException("Nama menu dan harga harus valid."))
        }
        val safePrice = price.coerceIn(1L, 10_000_000L)
        val safeOrigPrice = if (originalPrice > 0L) originalPrice.coerceIn(0L, 10_000_000L) else safePrice
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "menu_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/menu_items/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            val ref = userDoc(uid).collection("menu_items").document(docId)
            if (existingId.isNullOrBlank()) {
                ref.set(
                    mapOf(
                        "name" to cleanName,
                        "category" to cleanCategory,
                        "price" to safePrice,
                        "originalPrice" to safeOrigPrice,
                        "available" to available,
                        "hidden" to hidden,
                        "sortOrder" to sortOrder.coerceIn(0L, 10_000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to cleanName,
                        "category" to cleanCategory,
                        "price" to safePrice,
                        "originalPrice" to safeOrigPrice,
                        "available" to available,
                        "hidden" to hidden,
                        "sortOrder" to sortOrder.coerceIn(0L, 10_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun quickUpdateMenuPrice(userId: String, itemId: String, newPrice: Long): Result<Unit> {
        val path = "users/$userId/menu_items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(itemId.isNotBlank() && newPrice in 1L..10_000_000L)
            userDoc(uid).collection("menu_items").document(itemId).update(
                mapOf(
                    "price" to newPrice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMenuAvailability(userId: String, itemId: String, available: Boolean): Result<Unit> {
        val path = "users/$userId/menu_items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(itemId.isNotBlank())
            userDoc(uid).collection("menu_items").document(itemId).update(
                mapOf(
                    "available" to available,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMenuHidden(userId: String, itemId: String, hidden: Boolean): Result<Unit> {
        val path = "users/$userId/menu_items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(itemId.isNotBlank())
            userDoc(uid).collection("menu_items").document(itemId).update(
                mapOf(
                    "hidden" to hidden,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuItem(userId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/menu_items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(itemId.isNotBlank())
            userDoc(uid).collection("menu_items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Orders & Kitchen Queue ---
    suspend fun createOrder(
        userId: String,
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
    ): Result<CloudOrder> {
        if (items.isEmpty() || items.size > 40) {
            return Result.failure(IllegalArgumentException("Pilih minimal 1 item menu (maksimal 40)."))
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
        val path = "users/$userId/orders/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            val mappedItems = items.map { it.toMap() }
            val payload = mapOf(
                "orderCode" to orderCode.trim().take(40),
                "dateIso" to dateIso.take(10),
                "timeLabel" to timeLabel.take(10),
                "shiftLabel" to shiftLabel.trim().take(40),
                "cashierName" to cashierName.trim().take(60),
                "tableOrCustomer" to tableOrCustomer.trim().take(60),
                "orderType" to orderType.name,
                "paymentMethod" to paymentMethod.name,
                "status" to CloudOrderStatus.PENDING.name,
                "items" to mappedItems,
                "totalAmount" to safeTotal,
                "paidAmount" to safePaid,
                "changeAmount" to safeChange,
                "note" to note.trim().take(200),
                "printedOnce" to printedOnce,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDoc(uid).collection("orders").document(docId).set(payload).await()
            Result.success(
                CloudOrder(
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
                    items = mappedItems,
                    totalAmount = safeTotal,
                    paidAmount = safePaid,
                    changeAmount = safeChange,
                    note = note.trim().take(200),
                    printedOnce = printedOnce
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(userId: String, orderId: String, nextStatus: CloudOrderStatus): Result<Unit> {
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(orderId.isNotBlank())
            userDoc(uid).collection("orders").document(orderId).update(
                mapOf(
                    "status" to nextStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markOrderPrinted(userId: String, orderId: String): Result<Unit> {
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(orderId.isNotBlank())
            userDoc(uid).collection("orders").document(orderId).update(
                mapOf(
                    "printedOnce" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun settleOrderPayment(
        userId: String,
        orderId: String,
        paymentMethod: PaymentMethod,
        paidAmount: Long,
        changeAmount: Long,
        settledNote: String
    ): Result<Unit> {
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(orderId.isNotBlank())
            userDoc(uid).collection("orders").document(orderId).update(
                mapOf(
                    "paymentMethod" to paymentMethod.name,
                    "paidAmount" to paidAmount.coerceIn(0L, 100_000_000L),
                    "changeAmount" to changeAmount.coerceIn(0L, 100_000_000L),
                    "note" to settledNote.trim().take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrder(userId: String, orderId: String): Result<Unit> {
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(orderId.isNotBlank())
            userDoc(uid).collection("orders").document(orderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Petty Cash ---
    suspend fun addPettyCash(
        userId: String,
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        note: String,
        amount: Long
    ): Result<Unit> {
        val cleanNote = note.trim().take(120)
        if (cleanNote.isEmpty() || amount !in 1L..50_000_000L) {
            return Result.failure(IllegalArgumentException("Isi keterangan dan nominal valid."))
        }
        val docId = "pc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/petty_cash/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            userDoc(uid).collection("petty_cash").document(docId).set(
                mapOf(
                    "dateIso" to dateIso.take(10),
                    "timeLabel" to timeLabel.take(10),
                    "shiftLabel" to shiftLabel.trim().take(40),
                    "cashierName" to cashierName.trim().take(60),
                    "note" to cleanNote,
                    "amount" to amount,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePettyCash(userId: String, entryId: String): Result<Unit> {
        val path = "users/$userId/petty_cash/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            require(entryId.isNotBlank())
            userDoc(uid).collection("petty_cash").document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Drawer Reports ---
    suspend fun saveDrawerReport(
        userId: String,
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
    ): Result<Unit> {
        val docId = "dr_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/drawer_reports/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Akun Google berubah." }
            userDoc(uid).collection("drawer_reports").document(docId).set(
                mapOf(
                    "dateIso" to dateIso.take(10),
                    "dateTimeLabel" to dateTimeLabel.take(40),
                    "shiftLabel" to shiftLabel.trim().take(40),
                    "cashierName" to cashierName.trim().take(60),
                    "totalCash" to totalCash.coerceIn(0L, 500_000_000L),
                    "modalAmount" to modalAmount.coerceIn(0L, 500_000_000L),
                    "netCash" to netCash.coerceIn(-500_000_000L, 500_000_000L),
                    "qrisTotal" to qrisTotal.coerceIn(0L, 500_000_000L),
                    "transferTotal" to transferTotal.coerceIn(0L, 500_000_000L),
                    "hasExpectedCash" to (expectedCash != null),
                    "expectedCash" to (expectedCash ?: 0L).coerceIn(0L, 500_000_000L),
                    "variance" to (variance ?: 0L).coerceIn(-500_000_000L, 500_000_000L),
                    "summaryText" to summaryText.take(2000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
