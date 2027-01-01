package com.example.kasir.cloud

import androidx.annotation.Keep
import com.example.kasir.PaperWidth
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

enum class CloudOrderStatus(val label: String) {
    PENDING("Antre"),
    COOKING("Dimasak"),
    READY("Siap"),
    DONE("Selesai"),
    CANCELLED("Batal");

    fun nextKitchenStatus(): CloudOrderStatus? = when (this) {
        PENDING -> COOKING
        COOKING -> READY
        READY -> DONE
        DONE, CANCELLED -> null
    }

    companion object {
        fun fromName(raw: String?): CloudOrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class CloudStoreSettings(
    @DocumentId val id: String = "store",
    val outletName: String = "Bakmie Judes",
    val activeCashierName: String = "",
    val orderPrefix: String = "BJ",
    val menuSeeded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudMenuItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "Bakmie",
    val price: Long = 0L,
    val originalPrice: Long = 0L,
    val available: Boolean = true,
    val hidden: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CloudOrderLineItem(
    val name: String = "",
    val qty: Int = 1,
    val price: Long = 0L,
    val note: String = ""
) {
    val subtotal: Long get() = price * qty.coerceAtLeast(1)

    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(100),
        "qty" to qty.coerceIn(1, 999),
        "price" to price.coerceIn(0L, 10_000_000L),
        "note" to note.trim().take(100)
    )

    companion object {
        fun fromMap(raw: Map<*, *>): CloudOrderLineItem {
            val name = raw["name"]?.toString()?.trim().orEmpty()
            val qty = (raw["qty"] as? Number)?.toInt()?.coerceIn(1, 999) ?: 1
            val price = (raw["price"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            val note = raw["note"]?.toString()?.trim().orEmpty()
            return CloudOrderLineItem(name = name, qty = qty, price = price, note = note)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudOrder(
    @DocumentId val id: String = "",
    val orderCode: String = "",
    val dateIso: String = "",
    val timeLabel: String = "",
    val shiftLabel: String = "",
    val cashierName: String = "",
    val tableOrCustomer: String = "",
    val orderType: String = OrderType.DINE_IN.name,
    val paymentMethod: String = PaymentMethod.TUNAI.name,
    val status: String = CloudOrderStatus.PENDING.name,
    val items: List<Map<String, Any>> = emptyList(),
    val totalAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val changeAmount: Long = 0L,
    val note: String = "",
    val printedOnce: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedItems(): List<CloudOrderLineItem> = items.map { CloudOrderLineItem.fromMap(it) }
    fun parsedStatus(): CloudOrderStatus = CloudOrderStatus.fromName(status)
    fun parsedOrderType(): OrderType = OrderType.fromName(orderType)
    fun parsedPaymentMethod(): PaymentMethod = PaymentMethod.fromName(paymentMethod)
    fun isOpenBill(): Boolean = OrderMetaHelper.isOpenBill(this)
    fun discountLabel(): String? = OrderMetaHelper.extractDiscountLabel(note)
    fun displayNote(): String = OrderMetaHelper.stripTags(note)
}

@Keep
@IgnoreExtraProperties
data class CloudPettyCash(
    @DocumentId val id: String = "",
    val dateIso: String = "",
    val timeLabel: String = "",
    val shiftLabel: String = "",
    val cashierName: String = "",
    val note: String = "",
    val amount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudDrawerReport(
    @DocumentId val id: String = "",
    val dateIso: String = "",
    val dateTimeLabel: String = "",
    val shiftLabel: String = "",
    val cashierName: String = "",
    val totalCash: Long = 0L,
    val modalAmount: Long = 0L,
    val netCash: Long = 0L,
    val qrisTotal: Long = 0L,
    val transferTotal: Long = 0L,
    val hasExpectedCash: Boolean = false,
    val expectedCash: Long = 0L,
    val variance: Long = 0L,
    val summaryText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Default Bakmie Judes starter catalog seeded ONLY ONCE for a brand-new account.
 * Once seeded, any edit or deletion made by the user stays permanently in Firestore.
 */
object DefaultBakmieJudesCatalog {
    val CATEGORIES: List<String> = listOf(
        "Paket Hemat",
        "Bakmie",
        "Ramen",
        "Dimsum",
        "Minuman",
        "Topping"
    )

    val ITEMS: List<CloudMenuItem> = listOf(
        CloudMenuItem(id = "paket_5_gratis_1", name = "Paket Beli 5 Bakmie Gratis 1", category = "Paket Hemat", price = 60_000L, originalPrice = 60_000L, available = true, hidden = false, sortOrder = 1),
        CloudMenuItem(id = "paket_berdua", name = "Paket Berdua Hemat", category = "Paket Hemat", price = 36_000L, originalPrice = 36_000L, available = true, hidden = false, sortOrder = 2),
        CloudMenuItem(id = "paket_kenyang", name = "Paket Kenyang Sendiri", category = "Paket Hemat", price = 30_000L, originalPrice = 30_000L, available = true, hidden = false, sortOrder = 3),
        CloudMenuItem(id = "bakmie_rawit_katsu", name = "Bakmie Rawit Katsu", category = "Bakmie", price = 22_000L, originalPrice = 22_000L, available = true, hidden = false, sortOrder = 10),
        CloudMenuItem(id = "bakmie_original", name = "Bakmie Original Judes", category = "Bakmie", price = 15_000L, originalPrice = 15_000L, available = true, hidden = false, sortOrder = 11),
        CloudMenuItem(id = "bakmie_pedas_lv1", name = "Bakmie Pedes Level 1", category = "Bakmie", price = 16_000L, originalPrice = 16_000L, available = true, hidden = false, sortOrder = 12),
        CloudMenuItem(id = "bakmie_pedas_lv3", name = "Bakmie Pedes Level 3", category = "Bakmie", price = 17_000L, originalPrice = 17_000L, available = true, hidden = false, sortOrder = 13),
        CloudMenuItem(id = "pangsit_yamin", name = "Pangsit Yamin", category = "Bakmie", price = 18_000L, originalPrice = 18_000L, available = true, hidden = false, sortOrder = 14),
        CloudMenuItem(id = "ramen_katsu_keju", name = "Ramen Katsu Kuah Keju Pedas", category = "Ramen", price = 25_000L, originalPrice = 25_000L, available = true, hidden = false, sortOrder = 20),
        CloudMenuItem(id = "ramen_original", name = "Ramen Kuah Pedas Judes", category = "Ramen", price = 20_000L, originalPrice = 20_000L, available = true, hidden = false, sortOrder = 21),
        CloudMenuItem(id = "dimsum_ayam", name = "Dimsum Ayam", category = "Dimsum", price = 15_000L, originalPrice = 15_000L, available = true, hidden = false, sortOrder = 30),
        CloudMenuItem(id = "pangsit_goreng", name = "Pangsit Goreng Krispi", category = "Dimsum", price = 12_000L, originalPrice = 12_000L, available = true, hidden = false, sortOrder = 31),
        CloudMenuItem(id = "es_teh_manis", name = "Es Teh Manis", category = "Minuman", price = 5_000L, originalPrice = 5_000L, available = true, hidden = false, sortOrder = 40),
        CloudMenuItem(id = "es_jeruk", name = "Es Jeruk Segar", category = "Minuman", price = 7_000L, originalPrice = 7_000L, available = true, hidden = false, sortOrder = 41),
        CloudMenuItem(id = "air_mineral", name = "Air Mineral", category = "Minuman", price = 4_000L, originalPrice = 4_000L, available = true, hidden = false, sortOrder = 42),
        CloudMenuItem(id = "soten_ayam", name = "Soten / Extra Ayam", category = "Topping", price = 9_000L, originalPrice = 9_000L, available = true, hidden = false, sortOrder = 50),
        CloudMenuItem(id = "extra_katsu", name = "Extra Chicken Katsu", category = "Topping", price = 10_000L, originalPrice = 10_000L, available = true, hidden = false, sortOrder = 51)
    )
}

object CloudOrderCodeHelper {
    fun nextOrderCode(prefix: String, dateIso: String, existingCodesToday: List<String>): String {
        val cleanPrefix = prefix.trim().uppercase().ifEmpty { "BJ" }.take(8)
        val compactDate = dateIso.replace("-", "").takeLast(6).ifEmpty { "000000" }
        val maxSeq = existingCodesToday.mapNotNull { code ->
            code.substringAfterLast('-').toIntOrNull()
        }.maxOrNull() ?: 0
        val next = (maxSeq + 1).toString().padStart(3, '0')
        return "$cleanPrefix-$compactDate-$next"
    }
}

object CloudReceiptFormatter {
    private val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    private fun rp(amount: Long): String = "Rp${nf.format(amount)}"

    private fun padPair(left: String, right: String, width: Int): String {
        val space = (width - left.length - right.length).coerceAtLeast(1)
        return left + " ".repeat(space) + right
    }

    fun formatCustomerReceipt(
        order: CloudOrder,
        outletName: String,
        paperWidth: PaperWidth
    ): String {
        val w = paperWidth.charsPerLine
        val sep = "-".repeat(w)
        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES")
        if (outletName.isNotBlank()) sb.appendLine(outletName.trim())
        sb.appendLine("Juara Pedes")
        sb.appendLine(sep)
        sb.appendLine(padPair("No:", order.orderCode, w))
        sb.appendLine(padPair("Tgl:", "${order.dateIso} ${order.timeLabel}", w))
        if (order.cashierName.isNotBlank()) sb.appendLine(padPair("Kasir:", order.cashierName, w))
        sb.appendLine(padPair("Tipe:", order.parsedOrderType().label, w))
        if (order.tableOrCustomer.isNotBlank()) sb.appendLine(padPair("Meja/Nama:", order.tableOrCustomer, w))
        sb.appendLine(sep)
        order.parsedItems().forEach { item ->
            sb.appendLine("${item.qty}x ${item.name}")
            sb.appendLine(padPair("  @${rp(item.price)}", rp(item.subtotal), w))
            if (item.note.isNotBlank()) sb.appendLine("  * ${item.note}")
        }
        val cleanNote = order.displayNote()
        val discLabel = order.discountLabel()
        if (cleanNote.isNotBlank()) {
            sb.appendLine("Catatan: $cleanNote")
        }
        sb.appendLine(sep)
        if (!discLabel.isNullOrBlank()) {
            sb.appendLine(padPair("Diskon", discLabel, w))
        }
        sb.appendLine(padPair("TOTAL", rp(order.totalAmount), w))
        if (order.isOpenBill()) {
            sb.appendLine("*** BELUM BAYAR (OPEN BILL) ***")
        } else {
            sb.appendLine(padPair("Bayar (${order.parsedPaymentMethod().label})", rp(order.paidAmount), w))
            if (order.parsedPaymentMethod() == PaymentMethod.TUNAI) {
                sb.appendLine(padPair("Kembali", rp(order.changeAmount), w))
            }
        }
        sb.appendLine(sep)
        sb.appendLine("Terima kasih!")
        sb.appendLine("Selamat menikmati Bakmie Judes")
        return sb.toString().trimEnd()
    }

    fun formatKitchenTicket(
        order: CloudOrder,
        outletName: String,
        paperWidth: PaperWidth
    ): String {
        val w = paperWidth.charsPerLine
        val sep = "=".repeat(w)
        val sb = StringBuilder()
        sb.appendLine("*** TIKET DAPUR ***")
        if (outletName.isNotBlank()) sb.appendLine(outletName.trim())
        sb.appendLine(sep)
        sb.appendLine("${order.orderCode}  (${order.timeLabel})")
        val target = buildList {
            add(order.parsedOrderType().label)
            if (order.tableOrCustomer.isNotBlank()) add(order.tableOrCustomer)
        }.joinToString(" - ")
        sb.appendLine(target)
        sb.appendLine(sep)
        order.parsedItems().forEach { item ->
            sb.appendLine("${item.qty}x ${item.name}")
            if (item.note.isNotBlank()) sb.appendLine("   -> ${item.note}")
        }
        val cleanNote = order.displayNote()
        if (order.isOpenBill()) {
            sb.appendLine("[BELUM BAYAR / OPEN BILL]")
        }
        if (cleanNote.isNotBlank()) {
            sb.appendLine(sep)
            sb.appendLine("CATATAN: $cleanNote")
        }
        sb.appendLine(sep)
        return sb.toString().trimEnd()
    }
}
