package com.example.kasir

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChecklistTask(
    val id: String,
    val title: String
)

data class DrawerHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val dateTimeLabel: String,
    val shiftLabel: String,
    val totalCash: Long,
    val modalAmount: Long,
    val netCash: Long,
    val summaryText: String,
    val expectedCash: Long? = null,
    val variance: Long? = null,
    val qrisTotal: Long = 0L,
    val transferTotal: Long = 0L
)

data class CashDrawerReconciliation(
    val totalCash: Long,
    val modalAmount: Long,
    val netCash: Long,
    val pettyCashToday: Long,
    val accountableCash: Long,
    val expectedCash: Long?,
    val variance: Long?
) {
    val isShortage: Boolean get() = variance != null && variance < 0L
}

object CashDrawerReconciler {
    fun calculate(
        totalCash: Long,
        modalAmount: Long,
        pettyCashToday: Long,
        expectedCash: Long?
    ): CashDrawerReconciliation {
        val safeModal = modalAmount.coerceAtLeast(0L)
        val safePetty = pettyCashToday.coerceAtLeast(0L)
        val netCash = totalCash - safeModal
        val accountableCash = netCash + safePetty
        val safeExpected = expectedCash?.coerceAtLeast(0L)
        val variance = safeExpected?.let { accountableCash - it }
        return CashDrawerReconciliation(
            totalCash = totalCash,
            modalAmount = safeModal,
            netCash = netCash,
            pettyCashToday = safePetty,
            accountableCash = accountableCash,
            expectedCash = safeExpected,
            variance = variance
        )
    }

    fun formatVarianceSummary(variance: Long): String {
        val nf = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("id-ID"))
        return when {
            variance == 0L -> "Pas (Rp0)"
            variance > 0L -> "Lebih +Rp${nf.format(variance)}"
            else -> "Kurang -Rp${nf.format(kotlin.math.abs(variance))}"
        }
    }
}

data class ShiftNoteHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val dateTimeLabel: String,
    val shiftLabel: String,
    val noteText: String,
    val cashierName: String = ""
)

data class PettyCashEntry(
    val id: String,
    val timestampMs: Long,
    val dateIso: String,
    val timeLabel: String,
    val shiftLabel: String,
    val cashierName: String,
    val note: String,
    val amount: Long
)

data class SettingsBackupData(
    val version: Int = 1,
    val openItems: List<ChecklistTask>? = null,
    val closeItems: List<ChecklistTask>? = null,
    val shiftSchedule: ShiftScheduleConfig? = null,
    val cashierNames: List<String>? = null,
    val activeCashierName: String = "",
    val textZoom: Int = 100,
    val defaultModalAmount: Long? = null,
    val outletName: String? = null,
    val menuPriceOverrides: List<MenuPriceOverride>? = null
)

data class ShiftSlot(
    val label: String,
    val startHour: Int
)

data class ShiftScheduleConfig(
    val slot1: ShiftSlot = ShiftSlot(label = "Shift Pagi", startHour = 6),
    val slot2: ShiftSlot = ShiftSlot(label = "Shift Sore", startHour = 14),
    val slot3: ShiftSlot = ShiftSlot(label = "Shift Malam", startHour = 22),
    val useThirdShift: Boolean = true
) {
    fun activeSlots(): List<ShiftSlot> {
        val raw = if (useThirdShift) listOf(slot1, slot2, slot3) else listOf(slot1, slot2)
        return raw
            .map {
                ShiftSlot(
                    label = it.label.trim().ifEmpty { "Shift" },
                    startHour = ((it.startHour % 24) + 24) % 24
                )
            }
            .distinctBy { it.startHour }
            .sortedBy { it.startHour }
            .ifEmpty { listOf(ShiftSlot("Shift Pagi", 6), ShiftSlot("Shift Malam", 18)) }
    }
}

enum class ShiftPeriod {
    MORNING,
    AFTERNOON,
    NIGHT
}

object ShiftScheduleConfigCodec {
    fun encode(config: ShiftScheduleConfig): String {
        return JSONObject()
            .put("useThirdShift", config.useThirdShift)
            .put("s1Label", config.slot1.label.trim())
            .put("s1Hour", config.slot1.startHour.coerceIn(0, 23))
            .put("s2Label", config.slot2.label.trim())
            .put("s2Hour", config.slot2.startHour.coerceIn(0, 23))
            .put("s3Label", config.slot3.label.trim())
            .put("s3Hour", config.slot3.startHour.coerceIn(0, 23))
            .toString()
    }

    fun decode(raw: String?): ShiftScheduleConfig {
        if (raw.isNullOrBlank()) return ShiftScheduleConfig()
        return try {
            val obj = JSONObject(raw)
            ShiftScheduleConfig(
                slot1 = ShiftSlot(
                    label = obj.optString("s1Label", "Shift Pagi").trim().ifEmpty { "Shift Pagi" },
                    startHour = obj.optInt("s1Hour", 6).coerceIn(0, 23)
                ),
                slot2 = ShiftSlot(
                    label = obj.optString("s2Label", "Shift Sore").trim().ifEmpty { "Shift Sore" },
                    startHour = obj.optInt("s2Hour", 14).coerceIn(0, 23)
                ),
                slot3 = ShiftSlot(
                    label = obj.optString("s3Label", "Shift Malam").trim().ifEmpty { "Shift Malam" },
                    startHour = obj.optInt("s3Hour", 22).coerceIn(0, 23)
                ),
                useThirdShift = obj.optBoolean("useThirdShift", true)
            )
        } catch (_: Exception) {
            ShiftScheduleConfig()
        }
    }
}

object ShiftScheduleHelper {
    fun resolveShift(hourOfDay: Int): ShiftPeriod = when (hourOfDay) {
        in 6..13 -> ShiftPeriod.MORNING
        in 14..21 -> ShiftPeriod.AFTERNOON
        else -> ShiftPeriod.NIGHT
    }

    fun resolveActiveShift(hourOfDay: Int, config: ShiftScheduleConfig): ShiftSlot {
        val h = ((hourOfDay % 24) + 24) % 24
        val slots = config.activeSlots()
        // Sorted ascending by startHour; pick the last slot whose startHour <= h, else wrap to last slot
        return slots.lastOrNull { it.startHour <= h } ?: slots.last()
    }

    /**
     * Returns true during the final 15 minutes before the next active shift starts.
     */
    fun isNearShiftEnd(hourOfDay: Int, minute: Int, config: ShiftScheduleConfig = ShiftScheduleConfig()): Boolean {
        if (minute < 45) return false
        val nextHour = (((hourOfDay % 24) + 24) % 24 + 1) % 24
        return config.activeSlots().any { it.startHour == nextHour }
    }

    fun formatShiftRange(slot: ShiftSlot, config: ShiftScheduleConfig): String {
        val slots = config.activeSlots()
        val idx = slots.indexOfFirst { it.startHour == slot.startHour }
        val nextStart = if (idx >= 0 && slots.size > 1) {
            slots[(idx + 1) % slots.size].startHour
        } else {
            slot.startHour
        }
        return "${slot.startHour.toString().padStart(2, '0')}:00–${nextStart.toString().padStart(2, '0')}:00"
    }
}

object ChecklistStorageCodec {
    fun encode(items: List<ChecklistTask>): String {
        val array = JSONArray()
        items.forEach { task ->
            array.put(
                JSONObject()
                    .put("id", task.id)
                    .put("title", task.title)
            )
        }
        return array.toString()
    }

    fun decode(raw: String?): List<ChecklistTask>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<ChecklistTask>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title").trim().takeIf { it.isNotEmpty() } ?: continue
                result.add(ChecklistTask(id = id, title = title))
            }
            result
        } catch (_: Exception) {
            null
        }
    }
}

object DrawerHistoryCodec {
    private const val MAX_AGE_DAYS = 7L

    fun pruneToSevenDays(
        entries: List<DrawerHistoryEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): List<DrawerHistoryEntry> {
        val cutoff = nowMs - TimeUnit.DAYS.toMillis(MAX_AGE_DAYS)
        return entries
            .filter { it.timestampMs >= cutoff }
            .sortedByDescending { it.timestampMs }
    }

    fun encode(entries: List<DrawerHistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject()
                .put("id", entry.id)
                .put("timestampMs", entry.timestampMs)
                .put("dateTimeLabel", entry.dateTimeLabel)
                .put("shiftLabel", entry.shiftLabel)
                .put("totalCash", entry.totalCash)
                .put("modalAmount", entry.modalAmount)
                .put("netCash", entry.netCash)
                .put("summaryText", entry.summaryText)
            if (entry.expectedCash != null) {
                obj.put("expectedCash", entry.expectedCash)
            }
            if (entry.variance != null) {
                obj.put("variance", entry.variance)
            }
            if (entry.qrisTotal > 0L) {
                obj.put("qrisTotal", entry.qrisTotal)
            }
            if (entry.transferTotal > 0L) {
                obj.put("transferTotal", entry.transferTotal)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(raw: String?, nowMs: Long = System.currentTimeMillis()): List<DrawerHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<DrawerHistoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val expectedCash = if (obj.has("expectedCash") && !obj.isNull("expectedCash")) {
                    obj.optLong("expectedCash")
                } else null
                val variance = if (obj.has("variance") && !obj.isNull("variance")) {
                    obj.optLong("variance")
                } else null
                list.add(
                    DrawerHistoryEntry(
                        id = id,
                        timestampMs = obj.optLong("timestampMs", 0L),
                        dateTimeLabel = obj.optString("dateTimeLabel"),
                        shiftLabel = obj.optString("shiftLabel"),
                        totalCash = obj.optLong("totalCash", 0L),
                        modalAmount = obj.optLong("modalAmount", 0L),
                        netCash = obj.optLong("netCash", 0L),
                        summaryText = obj.optString("summaryText"),
                        expectedCash = expectedCash,
                        variance = variance,
                        qrisTotal = obj.optLong("qrisTotal", 0L).coerceAtLeast(0L),
                        transferTotal = obj.optLong("transferTotal", 0L).coerceAtLeast(0L)
                    )
                )
            }
            pruneToSevenDays(list, nowMs)
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object ShiftNoteHistoryCodec {
    private const val MAX_AGE_DAYS = 7L

    fun pruneToSevenDays(
        entries: List<ShiftNoteHistoryEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): List<ShiftNoteHistoryEntry> {
        val cutoff = nowMs - TimeUnit.DAYS.toMillis(MAX_AGE_DAYS)
        return entries
            .filter { it.timestampMs >= cutoff }
            .sortedByDescending { it.timestampMs }
    }

    fun encode(entries: List<ShiftNoteHistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("timestampMs", entry.timestampMs)
                    .put("dateTimeLabel", entry.dateTimeLabel)
                    .put("shiftLabel", entry.shiftLabel)
                    .put("noteText", entry.noteText)
                    .put("cashierName", entry.cashierName)
            )
        }
        return array.toString()
    }

    fun decode(raw: String?, nowMs: Long = System.currentTimeMillis()): List<ShiftNoteHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<ShiftNoteHistoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val text = obj.optString("noteText").trim().takeIf { it.isNotEmpty() } ?: continue
                list.add(
                    ShiftNoteHistoryEntry(
                        id = id,
                        timestampMs = obj.optLong("timestampMs", 0L),
                        dateTimeLabel = obj.optString("dateTimeLabel"),
                        shiftLabel = obj.optString("shiftLabel"),
                        noteText = text,
                        cashierName = obj.optString("cashierName", "").trim()
                    )
                )
            }
            pruneToSevenDays(list, nowMs)
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object PettyCashCodec {
    private const val MAX_AGE_DAYS = 7L

    fun pruneToSevenDays(
        entries: List<PettyCashEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): List<PettyCashEntry> {
        val cutoff = nowMs - TimeUnit.DAYS.toMillis(MAX_AGE_DAYS)
        return entries
            .filter { it.timestampMs >= cutoff }
            .sortedByDescending { it.timestampMs }
    }

    fun encode(entries: List<PettyCashEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("timestampMs", entry.timestampMs)
                    .put("dateIso", entry.dateIso)
                    .put("timeLabel", entry.timeLabel)
                    .put("shiftLabel", entry.shiftLabel)
                    .put("cashierName", entry.cashierName)
                    .put("note", entry.note)
                    .put("amount", entry.amount)
            )
        }
        return array.toString()
    }

    fun decode(raw: String?, nowMs: Long = System.currentTimeMillis()): List<PettyCashEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<PettyCashEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val note = obj.optString("note").trim().takeIf { it.isNotEmpty() } ?: continue
                val amount = obj.optLong("amount", 0L)
                if (amount <= 0L) continue
                list.add(
                    PettyCashEntry(
                        id = id,
                        timestampMs = obj.optLong("timestampMs", 0L),
                        dateIso = obj.optString("dateIso"),
                        timeLabel = obj.optString("timeLabel"),
                        shiftLabel = obj.optString("shiftLabel"),
                        cashierName = obj.optString("cashierName", "").trim(),
                        note = note,
                        amount = amount
                    )
                )
            }
            pruneToSevenDays(list, nowMs)
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object CashierListCodec {
    fun encode(names: List<String>): String {
        val array = JSONArray()
        names
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .forEach { array.put(it) }
        return array.toString()
    }

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val name = array.optString(i).trim()
                if (name.isNotEmpty() && result.none { it.equals(name, ignoreCase = true) }) {
                    result.add(name)
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object SettingsBackupCodec {
    fun encode(data: SettingsBackupData): String {
        val root = JSONObject()
            .put("app", "Judes Kasir")
            .put("version", 1)
            .put("textZoom", data.textZoom.coerceIn(85, 125))
            .put("activeCashierName", data.activeCashierName.trim())
        if (data.openItems != null) {
            root.put("openItems", JSONArray(ChecklistStorageCodec.encode(data.openItems)))
        }
        if (data.closeItems != null) {
            root.put("closeItems", JSONArray(ChecklistStorageCodec.encode(data.closeItems)))
        }
        if (data.shiftSchedule != null) {
            root.put("shiftSchedule", JSONObject(ShiftScheduleConfigCodec.encode(data.shiftSchedule)))
        }
        if (data.cashierNames != null) {
            root.put("cashierNames", JSONArray(CashierListCodec.encode(data.cashierNames)))
        }
        if (data.defaultModalAmount != null) {
            root.put("defaultModalAmount", data.defaultModalAmount.coerceAtLeast(0L))
        }
        if (data.outletName != null) {
            root.put("outletName", data.outletName.trim())
        }
        if (data.menuPriceOverrides != null) {
            root.put("menuPriceOverrides", JSONArray(MenuPriceOverrideCodec.encode(data.menuPriceOverrides)))
        }
        return root.toString()
    }

    fun decode(raw: String?): SettingsBackupData? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = JSONObject(raw.trim())
            if (root.optString("app") != "Judes Kasir") return null
            val openItems = if (root.has("openItems")) {
                ChecklistStorageCodec.decode(root.optJSONArray("openItems")?.toString())
            } else null
            val closeItems = if (root.has("closeItems")) {
                ChecklistStorageCodec.decode(root.optJSONArray("closeItems")?.toString())
            } else null
            val shiftSchedule = if (root.has("shiftSchedule")) {
                val obj = root.optJSONObject("shiftSchedule")
                if (obj != null) ShiftScheduleConfigCodec.decode(obj.toString()) else null
            } else null
            val cashierNames = if (root.has("cashierNames")) {
                CashierListCodec.decode(root.optJSONArray("cashierNames")?.toString())
            } else null
            val defaultModalAmount = if (root.has("defaultModalAmount") && !root.isNull("defaultModalAmount")) {
                root.optLong("defaultModalAmount", 0L).coerceAtLeast(0L)
            } else null
            val outletName = if (root.has("outletName") && !root.isNull("outletName")) {
                root.optString("outletName", "").trim()
            } else null
            val menuPriceOverrides = if (root.has("menuPriceOverrides") && !root.isNull("menuPriceOverrides")) {
                MenuPriceOverrideCodec.decode(root.optJSONArray("menuPriceOverrides")?.toString())
            } else null
            val zoom = root.optInt("textZoom", 100).coerceIn(85, 125)
            SettingsBackupData(
                version = root.optInt("version", 1),
                openItems = openItems,
                closeItems = closeItems,
                shiftSchedule = shiftSchedule,
                cashierNames = cashierNames,
                activeCashierName = root.optString("activeCashierName", "").trim(),
                textZoom = zoom,
                defaultModalAmount = defaultModalAmount,
                outletName = outletName,
                menuPriceOverrides = menuPriceOverrides
            )
        } catch (_: Exception) {
            null
        }
    }
}

object ShiftRecapBuilder {
    fun buildCombinedReport(
        shiftLabel: String,
        dateTimeLabel: String,
        openDone: Int,
        openTotal: Int,
        closeDone: Int,
        closeTotal: Int,
        latestDrawer: DrawerHistoryEntry?,
        latestNote: String,
        latestNoteMeta: String,
        cashierName: String = "",
        pettyCashToday: List<PettyCashEntry> = emptyList(),
        outletName: String = ""
    ): String {
        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES - LAPORAN TUTUP SHIFT")
        if (outletName.isNotBlank()) {
            sb.appendLine("Outlet: ${outletName.trim()}")
        }
        sb.appendLine("$shiftLabel | $dateTimeLabel")
        if (cashierName.isNotBlank()) {
            sb.appendLine("Kasir: ${cashierName.trim()}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("CHECKLIST HARIAN")
        sb.appendLine("- Buka Toko  : $openDone/$openTotal selesai")
        sb.appendLine("- Tutup Toko : $closeDone/$closeTotal selesai")
        sb.appendLine("--------------------------------")
        sb.appendLine("HITUNG UANG LACI")
        if (latestDrawer != null) {
            sb.appendLine(latestDrawer.summaryText)
        } else {
            sb.appendLine("Belum ada rekap uang laci tersimpan.")
        }
        if (pettyCashToday.isNotEmpty()) {
            val totalOut = pettyCashToday.sumOf { it.amount }
            val nf = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("id-ID"))
            sb.appendLine("--------------------------------")
            sb.appendLine("KAS KELUAR HARI INI")
            pettyCashToday.take(10).forEach { entry ->
                sb.appendLine("- ${entry.note}: Rp${nf.format(entry.amount)}")
            }
            if (pettyCashToday.size > 10) {
                sb.appendLine("  (+${pettyCashToday.size - 10} catatan lainnya)")
            }
            sb.appendLine("Total Kas Keluar: Rp${nf.format(totalOut)}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("CATATAN SERAH-TERIMA")
        if (latestNote.isNotBlank()) {
            if (latestNoteMeta.isNotBlank()) {
                sb.appendLine("($latestNoteMeta)")
            }
            sb.appendLine(latestNote.trim())
        } else {
            sb.appendLine("Tidak ada catatan tambahan.")
        }
        return sb.toString().trim()
    }
}

data class ChangeBreakdownItem(
    val denomination: Long,
    val count: Int
)

data class ChangeBreakdownResult(
    val items: List<ChangeBreakdownItem>,
    val remainder: Long
)

object ChangeBreakdownHelper {
    private val DENOMINATIONS = listOf(
        100_000L, 50_000L, 20_000L, 10_000L, 5_000L, 2_000L, 1_000L, 500L
    )

    fun breakdown(changeAmount: Long): ChangeBreakdownResult {
        if (changeAmount <= 0L) return ChangeBreakdownResult(emptyList(), 0L)
        var remaining = changeAmount
        val items = mutableListOf<ChangeBreakdownItem>()
        for (denom in DENOMINATIONS) {
            val count = (remaining / denom).toInt()
            if (count > 0) {
                items.add(ChangeBreakdownItem(denomination = denom, count = count))
                remaining -= denom * count
            }
        }
        return ChangeBreakdownResult(items = items, remainder = remaining)
    }

    fun formatCompact(result: ChangeBreakdownResult): String {
        val nf = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("id-ID"))
        val parts = result.items.map { item -> "${item.count}× Rp${nf.format(item.denomination)}" }.toMutableList()
        if (result.remainder > 0L) {
            parts.add("sisa Rp${nf.format(result.remainder)}")
        }
        return parts.joinToString(" · ")
    }
}

data class WeeklyDaySummary(
    val dateLabel: String,
    val shiftCount: Int,
    val netCashTotal: Long,
    val pettyCashTotal: Long,
    val varianceTotal: Long?
)

data class WeeklyRecapSummary(
    val drawerEntryCount: Int,
    val totalCashSum: Long,
    val totalNetCash: Long,
    val pettyEntryCount: Int,
    val totalPettyCash: Long,
    val varianceEntryCount: Int,
    val totalVariance: Long?,
    val totalQris: Long = 0L,
    val totalTransfer: Long = 0L,
    val dailyBreakdown: List<WeeklyDaySummary>,
    val reportText: String
)

object WeeklyRecapBuilder {
    fun build(
        drawerEntries: List<DrawerHistoryEntry>,
        pettyEntries: List<PettyCashEntry>,
        generatedAtLabel: String,
        cashierName: String = "",
        outletName: String = ""
    ): WeeklyRecapSummary {
        val nf = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("id-ID"))
        fun rp(amount: Long): String = "Rp${nf.format(amount)}"

        val totalCashSum = drawerEntries.sumOf { it.totalCash }
        val totalNetCash = drawerEntries.sumOf { it.netCash }
        val totalQris = drawerEntries.sumOf { it.qrisTotal.coerceAtLeast(0L) }
        val totalTransfer = drawerEntries.sumOf { it.transferTotal.coerceAtLeast(0L) }
        val totalPettyCash = pettyEntries.sumOf { it.amount }
        val varianceEntries = drawerEntries.filter { it.variance != null }
        val totalVariance = if (varianceEntries.isNotEmpty()) {
            varianceEntries.sumOf { it.variance ?: 0L }
        } else null

        // Group drawer entries by dd/MM/yyyy extracted from dateTimeLabel prefix
        val drawerByDate = drawerEntries.groupBy { extractDdMmYyyy(it.dateTimeLabel) }
        // Convert petty cash dateIso (yyyy-MM-dd) to dd/MM/yyyy to align with drawer entries
        val pettyByDate = pettyEntries.groupBy { isoToDdMmYyyy(it.dateIso) }
        val allDates = (drawerByDate.keys + pettyByDate.keys)
            .filter { it.isNotBlank() }
            .sortedByDescending { ddMmYyyySortKey(it) }

        val dailyBreakdown = allDates.map { dateLabel ->
            val dList = drawerByDate[dateLabel].orEmpty()
            val pList = pettyByDate[dateLabel].orEmpty()
            val vList = dList.filter { it.variance != null }
            WeeklyDaySummary(
                dateLabel = dateLabel,
                shiftCount = dList.size,
                netCashTotal = dList.sumOf { it.netCash },
                pettyCashTotal = pList.sumOf { it.amount },
                varianceTotal = if (vList.isNotEmpty()) vList.sumOf { it.variance ?: 0L } else null
            )
        }

        val sb = StringBuilder()
        sb.appendLine("BAKMIE JUDES - REKAP 7 HARI")
        if (outletName.isNotBlank()) {
            sb.appendLine("Outlet: ${outletName.trim()}")
        }
        sb.appendLine("Dibuat: $generatedAtLabel")
        if (cashierName.isNotBlank()) {
            sb.appendLine("Kasir: ${cashierName.trim()}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("RINGKASAN TOTAL")
        sb.appendLine("- Shift Tercatat : ${drawerEntries.size} rekap")
        sb.appendLine("- Total Laci     : ${rp(totalCashSum)}")
        sb.appendLine("- Total Setoran  : ${rp(totalNetCash)}")
        if (totalQris > 0L) {
            sb.appendLine("- Total QRIS     : ${rp(totalQris)}")
        }
        if (totalTransfer > 0L) {
            sb.appendLine("- Total Transfer : ${rp(totalTransfer)}")
        }
        sb.appendLine("- Kas Keluar     : ${rp(totalPettyCash)} (${pettyEntries.size} catatan)")
        if (totalVariance != null) {
            sb.appendLine("- Selisih Total  : ${CashDrawerReconciler.formatVarianceSummary(totalVariance)}")
        } else {
            sb.appendLine("- Selisih Total  : Belum ada data kas sistem")
        }
        if (dailyBreakdown.isNotEmpty()) {
            sb.appendLine("--------------------------------")
            sb.appendLine("RINCIAN HARIAN")
            dailyBreakdown.forEach { day ->
                val varSuffix = day.varianceTotal?.let {
                    " | Selisih ${CashDrawerReconciler.formatVarianceSummary(it)}"
                }.orEmpty()
                sb.appendLine(
                    "${day.dateLabel} (${day.shiftCount} shift): Setoran ${rp(day.netCashTotal)}, Keluar ${rp(day.pettyCashTotal)}$varSuffix"
                )
            }
        }
        return WeeklyRecapSummary(
            drawerEntryCount = drawerEntries.size,
            totalCashSum = totalCashSum,
            totalNetCash = totalNetCash,
            pettyEntryCount = pettyEntries.size,
            totalPettyCash = totalPettyCash,
            varianceEntryCount = varianceEntries.size,
            totalVariance = totalVariance,
            totalQris = totalQris,
            totalTransfer = totalTransfer,
            dailyBreakdown = dailyBreakdown,
            reportText = sb.toString().trim()
        )
    }

    private fun extractDdMmYyyy(dateTimeLabel: String): String {
        val part = dateTimeLabel.trim().substringBefore(' ')
        return if (part.matches(Regex("""\d{2}/\d{2}/\d{4}"""))) part else ""
    }

    private fun isoToDdMmYyyy(iso: String): String {
        val parts = iso.trim().split('-')
        return if (parts.size == 3 && parts[0].length == 4) {
            "${parts[2]}/${parts[1]}/${parts[0]}"
        } else ""
    }

    private fun ddMmYyyySortKey(label: String): String {
        val parts = label.split('/')
        return if (parts.size == 3) "${parts[2]}-${parts[1]}-${parts[0]}" else label
    }
}

object KasirShareHelper {
    fun shareTextToWhatsApp(context: Context, text: String) {
        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in whatsappPackages) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next WhatsApp package or fallback to chooser
            }
        }
        val chooser = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            },
            "Bagikan Ringkasan"
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            // No share handler installed
        }
    }
}
