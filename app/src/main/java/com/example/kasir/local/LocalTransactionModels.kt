package com.example.kasir.local

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OrderType(val label: String) {
    DINE_IN("Makan di Tempat"),
    TAKE_AWAY("Bungkus"),
    OJOL("Online / Ojol");

    companion object {
        fun fromName(name: String?): OrderType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DINE_IN
    }
}

enum class PaymentMethod(val label: String) {
    TUNAI("Tunai"),
    QRIS("QRIS"),
    TRANSFER("Transfer");

    companion object {
        fun fromName(name: String?): PaymentMethod =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: TUNAI
    }
}

enum class TransactionSyncStatus(val label: String) {
    PENDING_SYNC("Belum Sinkron"),
    SYNCED("Sudah Terinput");

    companion object {
        fun fromName(name: String?): TransactionSyncStatus =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: PENDING_SYNC
    }
}

data class TransactionLineItem(
    val name: String,
    val qty: Int,
    val unitPrice: Long
) {
    val subtotal: Long get() = qty.coerceAtLeast(0).toLong() * unitPrice.coerceAtLeast(0L)
}

object TransactionItemsCodec {
    fun encode(items: List<TransactionLineItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val cleanName = item.name.trim()
            if (cleanName.isNotEmpty() && item.qty > 0 && item.unitPrice >= 0L) {
                array.put(
                    JSONObject()
                        .put("name", cleanName)
                        .put("qty", item.qty)
                        .put("unitPrice", item.unitPrice)
                )
            }
        }
        return array.toString()
    }

    fun decode(raw: String?): List<TransactionLineItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<TransactionLineItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val qty = obj.optInt("qty", 0)
                val price = obj.optLong("unitPrice", 0L)
                if (name.isNotEmpty() && qty > 0 && price >= 0L) {
                    result.add(TransactionLineItem(name = name, qty = qty, unitPrice = price))
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object OfflineOrderCodeGenerator {
    fun nextCode(dateIso: String, sequenceNumber: Int): String {
        val compactDate = dateIso.replace("-", "").let {
            if (it.length == 8) it.substring(2) else it
        }
        val seq = sequenceNumber.coerceAtLeast(1).toString().padStart(3, '0')
        return "LKL-$compactDate-$seq"
    }

    fun nextSequenceFromCodes(existingCodes: List<String>): Int {
        val maxSeq = existingCodes.mapNotNull { code ->
            code.substringAfterLast('-', missingDelimiterValue = "").toIntOrNull()
        }.maxOrNull() ?: 0
        return maxSeq + 1
    }
}

object OfflineReceiptFormatter {
    private fun rp(amount: Long): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
        return "Rp${nf.format(amount)}"
    }

    fun formatReceiptText(
        tx: LocalTransactionEntity,
        items: List<TransactionLineItem> = TransactionItemsCodec.decode(tx.itemsJson)
    ): String {
        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES")
        if (tx.outletName.isNotBlank()) {
            sb.appendLine(tx.outletName.trim())
        }
        sb.appendLine("STRUK TRANSAKSI LOKAL")
        sb.appendLine("--------------------------------")
        sb.appendLine("Kode   : ${tx.orderCode}")
        sb.appendLine("Waktu  : ${tx.dateIso} ${tx.timeLabel}")
        sb.appendLine("Shift  : ${tx.shiftLabel}")
        if (tx.cashierName.isNotBlank()) {
            sb.appendLine("Kasir  : ${tx.cashierName}")
        }
        sb.appendLine("Tipe   : ${OrderType.fromName(tx.orderType).label}")
        sb.appendLine("Bayar  : ${PaymentMethod.fromName(tx.paymentMethod).label}")
        sb.appendLine("--------------------------------")
        if (items.isNotEmpty()) {
            items.forEach { item ->
                sb.appendLine(item.name)
                sb.appendLine("  ${item.qty} x ${rp(item.unitPrice)} = ${rp(item.subtotal)}")
            }
        } else {
            sb.appendLine("Total Transaksi: ${rp(tx.totalAmount)}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("TOTAL   : ${rp(tx.totalAmount)}")
        if (PaymentMethod.fromName(tx.paymentMethod) == PaymentMethod.TUNAI && tx.paidAmount > 0L) {
            sb.appendLine("BAYAR   : ${rp(tx.paidAmount)}")
            sb.appendLine("KEMBALI : ${rp(tx.changeAmount)}")
        }
        if (tx.note.isNotBlank()) {
            sb.appendLine("Catatan : ${tx.note.trim()}")
        }
        sb.appendLine("--------------------------------")
        val statusText = if (tx.syncStatus == TransactionSyncStatus.SYNCED.name) {
            "Status: Sudah terinput ke web"
        } else {
            "Status: Tersimpan lokal (antre)"
        }
        sb.appendLine(statusText)
        sb.appendLine("Terima kasih!")
        return sb.toString().trim()
    }

    fun formatBatchSummary(
        transactions: List<LocalTransactionEntity>,
        title: String = "REKAP TRANSAKSI LOKAL",
        outletName: String = "",
        generatedAtLabel: String = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ): String {
        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES - $title")
        if (outletName.isNotBlank()) {
            sb.appendLine("Outlet: ${outletName.trim()}")
        }
        sb.appendLine("Dibuat: $generatedAtLabel")
        sb.appendLine("--------------------------------")
        if (transactions.isEmpty()) {
            sb.appendLine("Belum ada transaksi lokal.")
            return sb.toString().trim()
        }
        val totalAll = transactions.sumOf { it.totalAmount }
        val tunai = transactions.filter { it.paymentMethod == PaymentMethod.TUNAI.name }.sumOf { it.totalAmount }
        val qris = transactions.filter { it.paymentMethod == PaymentMethod.QRIS.name }.sumOf { it.totalAmount }
        val transfer = transactions.filter { it.paymentMethod == PaymentMethod.TRANSFER.name }.sumOf { it.totalAmount }
        val pendingCount = transactions.count { it.syncStatus == TransactionSyncStatus.PENDING_SYNC.name }

        sb.appendLine("Jumlah Transaksi : ${transactions.size}")
        sb.appendLine("Belum Sinkron    : $pendingCount")
        sb.appendLine("Total Omzet      : ${rp(totalAll)}")
        sb.appendLine("- Tunai          : ${rp(tunai)}")
        sb.appendLine("- QRIS           : ${rp(qris)}")
        sb.appendLine("- Transfer       : ${rp(transfer)}")
        sb.appendLine("--------------------------------")
        transactions.forEach { tx ->
            val syncMark = if (tx.syncStatus == TransactionSyncStatus.SYNCED.name) "[OK]" else "[ANTRE]"
            val payment = PaymentMethod.fromName(tx.paymentMethod).label
            sb.appendLine("$syncMark ${tx.orderCode} (${tx.timeLabel}) · $payment · ${rp(tx.totalAmount)}")
            if (tx.note.isNotBlank()) {
                sb.appendLine("  Catatan: ${tx.note.trim()}")
            }
        }
        return sb.toString().trim()
    }
}
