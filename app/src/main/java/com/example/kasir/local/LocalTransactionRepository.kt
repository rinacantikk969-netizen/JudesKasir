package com.example.kasir.local

import kotlinx.coroutines.flow.Flow

class LocalTransactionRepository(
    private val dao: LocalTransactionDao
) {
    val allTransactions: Flow<List<LocalTransactionEntity>> = dao.observeAll()
    val savedMenuItems: Flow<List<LocalMenuItemEntity>> = dao.observeMenuItems()

    suspend fun recordTransaction(
        dateIso: String,
        timeLabel: String,
        shiftLabel: String,
        cashierName: String,
        outletName: String,
        orderType: OrderType,
        paymentMethod: PaymentMethod,
        items: List<TransactionLineItem>,
        totalAmount: Long,
        paidAmount: Long,
        note: String,
        createdOffline: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): LocalTransactionEntity {
        val existingCodes = dao.getOrderCodesByDate(dateIso)
        val nextSeq = OfflineOrderCodeGenerator.nextSequenceFromCodes(existingCodes)
        val orderCode = OfflineOrderCodeGenerator.nextCode(dateIso, nextSeq)
        val safeTotal = totalAmount.coerceAtLeast(0L)
        val safePaid = when (paymentMethod) {
            PaymentMethod.TUNAI -> if (paidAmount > 0L) paidAmount else safeTotal
            PaymentMethod.QRIS, PaymentMethod.TRANSFER -> safeTotal
        }
        val changeAmount = if (paymentMethod == PaymentMethod.TUNAI) {
            (safePaid - safeTotal).coerceAtLeast(0L)
        } else {
            0L
        }
        val entity = LocalTransactionEntity(
            orderCode = orderCode,
            createdAtMs = nowMs,
            dateIso = dateIso,
            timeLabel = timeLabel,
            shiftLabel = shiftLabel,
            cashierName = cashierName.trim(),
            outletName = outletName.trim(),
            orderType = orderType.name,
            paymentMethod = paymentMethod.name,
            itemsJson = TransactionItemsCodec.encode(items),
            totalAmount = safeTotal,
            paidAmount = safePaid,
            changeAmount = changeAmount,
            note = note.trim(),
            syncStatus = TransactionSyncStatus.PENDING_SYNC.name,
            syncedAtMs = null,
            createdOffline = createdOffline
        )
        val insertedId = dao.insert(entity)

        // Remember newly used item names & prices as cashier quick-picks
        items.forEach { item ->
            val cleanName = item.name.trim()
            if (cleanName.isNotEmpty() && item.unitPrice > 0L) {
                dao.upsertMenuItem(
                    LocalMenuItemEntity(
                        name = cleanName,
                        unitPrice = item.unitPrice,
                        updatedAtMs = nowMs
                    )
                )
            }
        }
        return entity.copy(id = insertedId)
    }

    suspend fun toggleSyncStatus(id: Long, currentlySynced: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val newStatus = if (currentlySynced) {
            TransactionSyncStatus.PENDING_SYNC.name
        } else {
            TransactionSyncStatus.SYNCED.name
        }
        val syncedAt = if (currentlySynced) null else nowMs
        dao.updateSyncStatus(id = id, status = newStatus, syncedAtMs = syncedAt)
    }

    suspend fun markAllPendingSynced(nowMs: Long = System.currentTimeMillis()): Int {
        return dao.markAllPendingSynced(syncedAtMs = nowMs)
    }

    suspend fun deleteTransaction(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearSyncedTransactions(): Int {
        return dao.deleteAllSynced()
    }

    suspend fun saveMenuItem(name: String, unitPrice: Long, nowMs: Long = System.currentTimeMillis()) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || unitPrice <= 0L) return
        dao.upsertMenuItem(
            LocalMenuItemEntity(
                name = cleanName,
                unitPrice = unitPrice,
                updatedAtMs = nowMs
            )
        )
    }

    suspend fun deleteMenuItem(id: Long) {
        dao.deleteMenuItemById(id)
    }
}
