package com.example.kasir.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "local_transactions",
    indices = [
        Index(value = ["dateIso"]),
        Index(value = ["syncStatus"]),
        Index(value = ["createdAtMs"])
    ]
)
data class LocalTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val orderCode: String,
    val createdAtMs: Long,
    val dateIso: String,
    val timeLabel: String,
    val shiftLabel: String,
    val cashierName: String,
    val outletName: String,
    val orderType: String,
    val paymentMethod: String,
    val itemsJson: String,
    val totalAmount: Long,
    val paidAmount: Long,
    val changeAmount: Long,
    val note: String = "",
    val syncStatus: String = TransactionSyncStatus.PENDING_SYNC.name,
    val syncedAtMs: Long? = null,
    val createdOffline: Boolean = true
)

@Entity(
    tableName = "local_menu_items",
    indices = [Index(value = ["name"], unique = true)]
)
data class LocalMenuItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val unitPrice: Long,
    val updatedAtMs: Long
)
