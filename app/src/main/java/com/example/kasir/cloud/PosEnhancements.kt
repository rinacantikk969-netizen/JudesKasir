package com.example.kasir.cloud

import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DiscountMode(val label: String) {
    NONE("Tanpa"),
    PERCENT("Persen (%)"),
    NOMINAL("Nominal (Rp)")
}

data class DiscountComputation(
    val subtotal: Long,
    val discountAmount: Long,
    val finalTotal: Long,
    val label: String?
)

object OrderDiscountHelper {
    private val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))

    fun compute(subtotal: Long, mode: DiscountMode, rawInput: String): DiscountComputation {
        val safeSubtotal = subtotal.coerceAtLeast(0L)
        val numeric = rawInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
        if (safeSubtotal == 0L || numeric <= 0L || mode == DiscountMode.NONE) {
            return DiscountComputation(safeSubtotal, 0L, safeSubtotal, null)
        }
        return when (mode) {
            DiscountMode.NONE -> DiscountComputation(safeSubtotal, 0L, safeSubtotal, null)
            DiscountMode.PERCENT -> {
                val pct = numeric.coerceIn(1L, 100L)
                val disc = (safeSubtotal * pct) / 100L
                val finalAmt = (safeSubtotal - disc).coerceAtLeast(0L)
                DiscountComputation(
                    subtotal = safeSubtotal,
                    discountAmount = disc,
                    finalTotal = finalAmt,
                    label = "$pct% (-Rp${nf.format(disc)})"
                )
            }
            DiscountMode.NOMINAL -> {
                val disc = numeric.coerceAtMost(safeSubtotal)
                val finalAmt = (safeSubtotal - disc).coerceAtLeast(0L)
                DiscountComputation(
                    subtotal = safeSubtotal,
                    discountAmount = disc,
                    finalTotal = finalAmt,
                    label = "-Rp${nf.format(disc)}"
                )
            }
        }
    }
}

object OrderMetaHelper {
    const val OPEN_BILL_TAG = "[BELUM BAYAR]"
    private val DISCOUNT_REGEX = Regex("\\[Diskon:\\s*([^\\]]+)\\]")

    fun isOpenBill(order: CloudOrder): Boolean =
        order.parsedStatus() != CloudOrderStatus.CANCELLED &&
            (order.note.contains(OPEN_BILL_TAG, ignoreCase = true) ||
                (order.totalAmount > 0L && order.paidAmount == 0L))

    fun extractDiscountLabel(rawNote: String): String? =
        DISCOUNT_REGEX.find(rawNote)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    fun stripTags(rawNote: String): String =
        rawNote
            .replace(OPEN_BILL_TAG, "", ignoreCase = true)
            .replace(DISCOUNT_REGEX, "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()

    fun buildOrderNote(
        userNote: String,
        isOpenBill: Boolean,
        discountLabel: String?
    ): String {
        val parts = mutableListOf<String>()
        if (isOpenBill) parts.add(OPEN_BILL_TAG)
        if (!discountLabel.isNullOrBlank()) parts.add("[Diskon: ${discountLabel.trim()}]")
        val cleanUser = stripTags(userNote)
        if (cleanUser.isNotEmpty()) parts.add(cleanUser)
        return parts.joinToString(" ").take(200)
    }

    fun settleNote(rawNote: String): String {
        val discount = extractDiscountLabel(rawNote)
        val cleanUser = stripTags(rawNote)
        return buildOrderNote(userNote = cleanUser, isOpenBill = false, discountLabel = discount)
    }
}

object QuickVariantCatalog {
    val SPICY_LEVELS: List<String> = listOf(
        "Tidak Pedas",
        "Lv 1",
        "Lv 2",
        "Lv 3",
        "Lv 4",
        "Lv 5"
    )

    val FAVORITE_NOTES: List<String> = listOf(
        "Pisah kuah",
        "Tanpa daun bawang",
        "Ekstra sambal",
        "Ekstra pangsit",
        "Bungkus rapi",
        "Es sedikit",
        "Tanpa es"
    )

    fun isSpicyCategory(category: String): Boolean {
        val c = category.lowercase()
        return c.contains("bakmie") || c.contains("ramen") || c.contains("paket")
    }

    fun combineNote(spicyLevel: String?, selectedChips: Set<String>, customNote: String): String {
        val parts = linkedSetOf<String>()
        spicyLevel?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        selectedChips.forEach { chip -> chip.trim().takeIf { it.isNotEmpty() }?.let { parts.add(it) } }
        customNote.trim().takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        return parts.joinToString(", ").take(100)
    }
}

enum class KitchenUrgency {
    NORMAL, WARNING, URGENT
}

object KitchenTimerHelper {
    fun elapsedMinutes(order: CloudOrder, nowMs: Long = System.currentTimeMillis()): Long {
        val createdMs = order.createdAt?.toDate()?.time
            ?: parseOrderTimestampMs(order.dateIso, order.timeLabel)
            ?: return 0L
        val diffMs = (nowMs - createdMs).coerceAtLeast(0L)
        return diffMs / 60_000L
    }

    fun urgencyFor(minutes: Long): KitchenUrgency = when {
        minutes >= 10L -> KitchenUrgency.URGENT
        minutes >= 5L -> KitchenUrgency.WARNING
        else -> KitchenUrgency.NORMAL
    }

    fun formatElapsed(minutes: Long): String = when {
        minutes <= 0L -> "< 1 mnt"
        minutes >= 60L -> "${minutes / 60L}j ${minutes % 60L}m"
        else -> "$minutes mnt"
    }

    private fun parseOrderTimestampMs(dateIso: String, timeLabel: String): Long? {
        if (dateIso.length != 10 || timeLabel.length < 4) return null
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            fmt.parse("$dateIso ${timeLabel.take(5)}")?.time
        } catch (_: Exception) {
            null
        }
    }
}

enum class ReportPeriod(val label: String) {
    TODAY("Hari Ini"),
    LAST_7_DAYS("7 Hari"),
    LAST_30_DAYS("30 Hari"),
    CUSTOM("Pilih Tanggal")
}

data class TopMenuStat(
    val name: String,
    val qty: Int,
    val revenue: Long
)

data class HourlyStat(
    val hour: Int,
    val orderCount: Int,
    val revenue: Long
) {
    val label: String get() = "${hour.toString().padStart(2, '0')}:00"
}

data class SalesAnalytics(
    val topMenus: List<TopMenuStat>,
    val busyHours: List<HourlyStat>,
    val peakHourLabel: String?
)

object SalesAnalyticsHelper {
    fun filterOrders(
        orders: List<CloudOrder>,
        startIso: String,
        endIso: String
    ): List<CloudOrder> = orders.filter {
        it.parsedStatus() != CloudOrderStatus.CANCELLED &&
            it.dateIso >= startIso &&
            it.dateIso <= endIso
    }

    fun filterPettyCash(
        entries: List<CloudPettyCash>,
        startIso: String,
        endIso: String
    ): List<CloudPettyCash> = entries.filter {
        it.dateIso >= startIso && it.dateIso <= endIso
    }

    fun buildAnalytics(orders: List<CloudOrder>): SalesAnalytics {
        val menuQty = linkedMapOf<String, Int>()
        val menuRev = linkedMapOf<String, Long>()
        val hourCount = mutableMapOf<Int, Int>()
        val hourRev = mutableMapOf<Int, Long>()

        orders.forEach { order ->
            order.parsedItems().forEach { item ->
                val key = item.name.trim()
                if (key.isNotEmpty()) {
                    menuQty[key] = (menuQty[key] ?: 0) + item.qty
                    menuRev[key] = (menuRev[key] ?: 0L) + item.subtotal
                }
            }
            val hour = order.timeLabel.substringBefore(':').trim().toIntOrNull()
            if (hour != null && hour in 0..23) {
                hourCount[hour] = (hourCount[hour] ?: 0) + 1
                hourRev[hour] = (hourRev[hour] ?: 0L) + order.totalAmount
            }
        }

        val topMenus = menuQty.entries
            .map { (name, qty) -> TopMenuStat(name, qty, menuRev[name] ?: 0L) }
            .sortedWith(compareByDescending<TopMenuStat> { it.qty }.thenByDescending { it.revenue })
            .take(5)

        val busyHours = hourCount.entries
            .map { (hour, count) -> HourlyStat(hour, count, hourRev[hour] ?: 0L) }
            .sortedBy { it.hour }

        val peak = busyHours.maxWithOrNull(compareBy<HourlyStat> { it.orderCount }.thenBy { it.revenue })

        return SalesAnalytics(
            topMenus = topMenus,
            busyHours = busyHours,
            peakHourLabel = peak?.label
        )
    }

    fun dateRangeFor(
        period: ReportPeriod,
        customStartIso: String,
        customEndIso: String,
        todayIso: String = CloudPosViewModel.todayIsoDate()
    ): Pair<String, String> = when (period) {
        ReportPeriod.TODAY -> todayIso to todayIso
        ReportPeriod.LAST_7_DAYS -> daysAgoIso(6) to todayIso
        ReportPeriod.LAST_30_DAYS -> daysAgoIso(29) to todayIso
        ReportPeriod.CUSTOM -> {
            val s = customStartIso.ifBlank { todayIso }
            val e = customEndIso.ifBlank { todayIso }
            if (s <= e) s to e else e to s
        }
    }

    fun daysAgoIso(daysBack: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysBack)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun millisToIsoDate(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))

    fun formatDisplayDate(iso: String): String {
        val parts = iso.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else iso
    }

    fun buildCsvReport(
        orders: List<CloudOrder>,
        pettyCash: List<CloudPettyCash>,
        startIso: String,
        endIso: String,
        outletName: String
    ): String {
        fun esc(raw: String): String = "\"${raw.replace("\"", "\"\"")}\""
        val sb = StringBuilder()
        sb.appendLine("Tipe,Tanggal,Jam,Kode,Meja/Pelanggan,Kasir,Shift,Jenis Order,Pembayaran,Status Bayar,Total,Keterangan,Item")
        orders.forEach { o ->
            val itemsSummary = o.parsedItems().joinToString(" | ") { "${it.qty}x ${it.name}" }
            val payStatus = if (OrderMetaHelper.isOpenBill(o)) "BELUM BAYAR" else "LUNAS"
            sb.appendLine(
                listOf(
                    "PENJUALAN",
                    o.dateIso,
                    o.timeLabel,
                    esc(o.orderCode),
                    esc(o.tableOrCustomer),
                    esc(o.cashierName),
                    esc(o.shiftLabel),
                    esc(o.parsedOrderType().label),
                    esc(o.parsedPaymentMethod().label),
                    payStatus,
                    o.totalAmount.toString(),
                    esc(OrderMetaHelper.stripTags(o.note)),
                    esc(itemsSummary)
                ).joinToString(",")
            )
        }
        pettyCash.forEach { p ->
            sb.appendLine(
                listOf(
                    "KAS_KELUAR",
                    p.dateIso,
                    p.timeLabel,
                    "",
                    "",
                    esc(p.cashierName),
                    esc(p.shiftLabel),
                    "",
                    "TUNAI",
                    "KELUAR",
                    (-p.amount).toString(),
                    esc(p.note),
                    ""
                ).joinToString(",")
            )
        }
        val totalSales = orders.sumOf { it.totalAmount }
        val totalPetty = pettyCash.sumOf { it.amount }
        sb.appendLine()
        sb.appendLine("RINGKASAN,${esc(outletName)},$startIso s/d $endIso")
        sb.appendLine("Total Penjualan,${orders.size} transaksi,$totalSales")
        sb.appendLine("Total Kas Keluar,${pettyCash.size} catatan,$totalPetty")
        sb.appendLine("Bersih,,${totalSales - totalPetty}")
        return sb.toString()
    }
}

data class LocalPosBackupPayload(
    val settings: CloudStoreSettings?,
    val menuItems: List<CloudMenuItem>,
    val orders: List<CloudOrder>,
    val pettyCash: List<CloudPettyCash>,
    val drawerReports: List<CloudDrawerReport>
) {
    val totalRecords: Int get() = menuItems.size + orders.size + pettyCash.size + drawerReports.size
}

object LocalPosBackupCodec {
    private const val APP_TAG = "JudesKasirPosBackup"
    private const val SCHEMA_VERSION = 1

    fun encode(payload: LocalPosBackupPayload): String {
        val root = JSONObject()
            .put("app", APP_TAG)
            .put("version", SCHEMA_VERSION)
            .put("exportedAtMs", System.currentTimeMillis())

        payload.settings?.let { s ->
            root.put(
                "settings",
                JSONObject()
                    .put("outletName", s.outletName)
                    .put("activeCashierName", s.activeCashierName)
                    .put("orderPrefix", s.orderPrefix)
                    .put("menuSeeded", s.menuSeeded)
            )
        }

        val menuArr = JSONArray()
        payload.menuItems.forEach { m ->
            menuArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("category", m.category)
                    .put("price", m.price)
                    .put("originalPrice", m.originalPrice)
                    .put("available", m.available)
                    .put("hidden", m.hidden)
                    .put("sortOrder", m.sortOrder)
            )
        }
        root.put("menuItems", menuArr)

        val orderArr = JSONArray()
        payload.orders.forEach { o ->
            val itemsArr = JSONArray()
            o.parsedItems().forEach { i ->
                itemsArr.put(
                    JSONObject()
                        .put("name", i.name)
                        .put("qty", i.qty)
                        .put("price", i.price)
                        .put("note", i.note)
                )
            }
            orderArr.put(
                JSONObject()
                    .put("id", o.id)
                    .put("orderCode", o.orderCode)
                    .put("dateIso", o.dateIso)
                    .put("timeLabel", o.timeLabel)
                    .put("shiftLabel", o.shiftLabel)
                    .put("cashierName", o.cashierName)
                    .put("tableOrCustomer", o.tableOrCustomer)
                    .put("orderType", o.orderType)
                    .put("paymentMethod", o.paymentMethod)
                    .put("status", o.status)
                    .put("items", itemsArr)
                    .put("totalAmount", o.totalAmount)
                    .put("paidAmount", o.paidAmount)
                    .put("changeAmount", o.changeAmount)
                    .put("note", o.note)
                    .put("printedOnce", o.printedOnce)
            )
        }
        root.put("orders", orderArr)

        val pettyArr = JSONArray()
        payload.pettyCash.forEach { p ->
            pettyArr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("dateIso", p.dateIso)
                    .put("timeLabel", p.timeLabel)
                    .put("shiftLabel", p.shiftLabel)
                    .put("cashierName", p.cashierName)
                    .put("note", p.note)
                    .put("amount", p.amount)
            )
        }
        root.put("pettyCash", pettyArr)

        val drawerArr = JSONArray()
        payload.drawerReports.forEach { d ->
            drawerArr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("dateIso", d.dateIso)
                    .put("dateTimeLabel", d.dateTimeLabel)
                    .put("shiftLabel", d.shiftLabel)
                    .put("cashierName", d.cashierName)
                    .put("totalCash", d.totalCash)
                    .put("modalAmount", d.modalAmount)
                    .put("netCash", d.netCash)
                    .put("qrisTotal", d.qrisTotal)
                    .put("transferTotal", d.transferTotal)
                    .put("hasExpectedCash", d.hasExpectedCash)
                    .put("expectedCash", d.expectedCash)
                    .put("variance", d.variance)
                    .put("summaryText", d.summaryText)
            )
        }
        root.put("drawerReports", drawerArr)

        return root.toString(2)
    }

    fun decode(rawJson: String): LocalPosBackupPayload? {
        if (rawJson.isBlank()) return null
        return try {
            val root = JSONObject(rawJson)
            if (root.optString("app") != APP_TAG) return null

            val settingsObj = root.optJSONObject("settings")
            val settings = settingsObj?.let { s ->
                CloudStoreSettings(
                    id = "store",
                    outletName = s.optString("outletName", KasirAuthManager.DEFAULT_SUGGESTED_ID),
                    activeCashierName = s.optString("activeCashierName", ""),
                    orderPrefix = s.optString("orderPrefix", "BJ"),
                    menuSeeded = s.optBoolean("menuSeeded", true)
                )
            }

            val menuArr = root.optJSONArray("menuItems") ?: JSONArray()
            val menuItems = buildList {
                for (i in 0 until menuArr.length()) {
                    val o = menuArr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    val price = o.optLong("price", 0L)
                    if (name.isEmpty() || price <= 0L) continue
                    add(
                        CloudMenuItem(
                            id = o.optString("id"),
                            name = name,
                            category = o.optString("category", "Bakmie"),
                            price = price,
                            originalPrice = o.optLong("originalPrice", price),
                            available = o.optBoolean("available", true),
                            hidden = o.optBoolean("hidden", false),
                            sortOrder = o.optLong("sortOrder", i.toLong())
                        )
                    )
                }
            }

            val ordersArr = root.optJSONArray("orders") ?: JSONArray()
            val orders = buildList {
                for (i in 0 until ordersArr.length()) {
                    val o = ordersArr.optJSONObject(i) ?: continue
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

            val pettyArr = root.optJSONArray("pettyCash") ?: JSONArray()
            val petty = buildList {
                for (i in 0 until pettyArr.length()) {
                    val o = pettyArr.optJSONObject(i) ?: continue
                    val note = o.optString("note").trim()
                    val amount = o.optLong("amount", 0L)
                    if (note.isEmpty() || amount <= 0L) continue
                    add(
                        CloudPettyCash(
                            id = o.optString("id"),
                            dateIso = o.optString("dateIso"),
                            timeLabel = o.optString("timeLabel"),
                            shiftLabel = o.optString("shiftLabel"),
                            cashierName = o.optString("cashierName"),
                            note = note,
                            amount = amount
                        )
                    )
                }
            }

            val drawerArr = root.optJSONArray("drawerReports") ?: JSONArray()
            val drawers = buildList {
                for (i in 0 until drawerArr.length()) {
                    val o = drawerArr.optJSONObject(i) ?: continue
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

            LocalPosBackupPayload(settings, menuItems, orders, petty, drawers)
        } catch (_: Exception) {
            null
        }
    }
}
