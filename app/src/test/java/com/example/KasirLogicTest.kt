package com.example

import android.bluetooth.BluetoothClass
import android.content.Context
import com.example.kasir.BatteryStatus
import com.example.kasir.BluetoothErrorFormatter
import com.example.kasir.BluetoothPrinterScorer
import com.example.kasir.CashDrawerReconciler
import com.example.kasir.ChangeBreakdownHelper
import com.example.kasir.ChecklistStorageCodec
import com.example.kasir.ChecklistTask
import com.example.kasir.DiscoveredPrinter
import com.example.kasir.DrawerHistoryCodec
import com.example.kasir.DrawerHistoryEntry
import com.example.kasir.EscPosCompletionDetector
import com.example.kasir.EscPosFormatter
import com.example.kasir.EscPosRasterEncoder
import com.example.kasir.KasirConfig
import com.example.kasir.KasirMenuPriceBridgeScript
import com.example.kasir.KasirPrinterBridgeScript
import com.example.kasir.KasirShortcut
import com.example.kasir.CashierListCodec
import com.example.kasir.MenuPriceOverride
import com.example.kasir.MenuPriceOverrideCodec
import com.example.kasir.PaperWidth
import com.example.kasir.PettyCashCodec
import com.example.kasir.PettyCashEntry
import com.example.kasir.PrintDarkness
import com.example.kasir.PrinterConnectionMode
import com.example.kasir.SettingsBackupCodec
import com.example.kasir.SettingsBackupData
import com.example.kasir.ShiftNoteHistoryCodec
import com.example.kasir.ShiftNoteHistoryEntry
import com.example.kasir.ShiftPeriod
import com.example.kasir.ShiftRecapBuilder
import com.example.kasir.ShiftScheduleConfig
import com.example.kasir.ShiftScheduleConfigCodec
import com.example.kasir.ShiftScheduleHelper
import com.example.kasir.ShiftSlot
import com.example.kasir.SignalStrength
import com.example.kasir.WebMenuStorageSnapshotCodec
import com.example.kasir.WeeklyRecapBuilder
import com.example.kasir.cloud.CloudDrawerReport
import com.example.kasir.cloud.CloudMenuItem
import com.example.kasir.cloud.CloudOrder
import com.example.kasir.cloud.CloudOrderCodeHelper
import com.example.kasir.cloud.CloudOrderLineItem
import com.example.kasir.cloud.CloudOrderStatus
import com.example.kasir.cloud.CloudPettyCash
import com.example.kasir.cloud.CloudReceiptFormatter
import com.example.kasir.cloud.CloudStoreSettings
import com.example.kasir.cloud.CloudSyncSnapshot
import com.example.kasir.cloud.CloudSyncState
import com.example.kasir.cloud.CloudSyncStatusResolver
import com.example.kasir.cloud.DiscountMode
import com.example.kasir.cloud.KasirAuthManager
import com.example.kasir.cloud.KitchenTimerHelper
import com.example.kasir.cloud.KitchenUrgency
import com.example.kasir.cloud.LocalPosBackupCodec
import com.example.kasir.cloud.LocalPosBackupPayload
import com.example.kasir.cloud.OrderDiscountHelper
import com.example.kasir.cloud.OrderMetaHelper
import com.example.kasir.cloud.QuickVariantCatalog
import com.example.kasir.cloud.ReportPeriod
import com.example.kasir.cloud.SalesAnalyticsHelper
import com.example.kasir.local.LocalTransactionEntity
import com.example.kasir.local.OfflineOrderCodeGenerator
import com.example.kasir.local.OfflineReceiptFormatter
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod
import com.example.kasir.local.TransactionItemsCodec
import com.example.kasir.local.TransactionLineItem
import com.example.kasir.local.TransactionSyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KasirLogicTest {

    @Test
    fun `paper width resolves known sizes and falls back to 58mm`() {
        assertEquals(PaperWidth.MM_58, PaperWidth.fromMm(58))
        assertEquals(PaperWidth.MM_80, PaperWidth.fromMm(80))
        assertEquals(PaperWidth.MM_58, PaperWidth.fromMm(72))
        assertEquals(32, PaperWidth.MM_58.charsPerLine)
        assertEquals(48, PaperWidth.MM_80.charsPerLine)
    }

    @Test
    fun `shortcut from url detects kasir dapur menu case insensitively`() {
        assertEquals(KasirShortcut.KASIR, KasirShortcut.fromUrl(KasirConfig.KASIR_URL))
        assertEquals(
            KasirShortcut.DAPUR,
            KasirShortcut.fromUrl("${KasirConfig.BASE_URL}/DAPUR?tab=live")
        )
        assertEquals(
            KasirShortcut.MENU,
            KasirShortcut.fromUrl("${KasirConfig.BASE_URL}/menu")
        )
        assertNull(KasirShortcut.fromUrl("https://example.com/home"))
    }

    @Test
    fun `battery low flag triggers only at or below 20 percent when unplugged`() {
        assertTrue(BatteryStatus(percent = 20, isCharging = false).isLow)
        assertTrue(BatteryStatus(percent = 5, isCharging = false).isLow)
        assertFalse(BatteryStatus(percent = 21, isCharging = false).isLow)
        assertFalse(BatteryStatus(percent = 12, isCharging = true).isLow)
    }

    @Test
    fun `shift schedule resolves periods and detects final 15 minutes`() {
        assertEquals(ShiftPeriod.MORNING, ShiftScheduleHelper.resolveShift(6))
        assertEquals(ShiftPeriod.MORNING, ShiftScheduleHelper.resolveShift(13))
        assertEquals(ShiftPeriod.AFTERNOON, ShiftScheduleHelper.resolveShift(14))
        assertEquals(ShiftPeriod.AFTERNOON, ShiftScheduleHelper.resolveShift(21))
        assertEquals(ShiftPeriod.NIGHT, ShiftScheduleHelper.resolveShift(22))
        assertEquals(ShiftPeriod.NIGHT, ShiftScheduleHelper.resolveShift(0))
        assertEquals(ShiftPeriod.NIGHT, ShiftScheduleHelper.resolveShift(5))

        assertFalse(ShiftScheduleHelper.isNearShiftEnd(13, 44))
        assertTrue(ShiftScheduleHelper.isNearShiftEnd(13, 45))
        assertTrue(ShiftScheduleHelper.isNearShiftEnd(13, 59))
        assertTrue(ShiftScheduleHelper.isNearShiftEnd(21, 45))
        assertTrue(ShiftScheduleHelper.isNearShiftEnd(5, 50))
        assertFalse(ShiftScheduleHelper.isNearShiftEnd(10, 55))
    }

    @Test
    fun `escpos test receipt includes width header and dividers`() {
        val ascii = Charset.forName("US-ASCII")
        val receipt58 = EscPosFormatter.buildTestReceipt(PaperWidth.MM_58).toString(ascii)
        assertTrue(receipt58.contains("BAKMIE JUDES"))
        assertTrue(receipt58.contains("58 mm"))
        assertTrue(receipt58.contains("32 kolom"))
        assertTrue(receipt58.contains("-".repeat(32)))

        val receipt80 = EscPosFormatter.buildTestReceipt(PaperWidth.MM_80).toString(ascii)
        assertTrue(receipt80.contains("80 mm"))
        assertTrue(receipt80.contains("48 kolom"))
        assertTrue(receipt80.contains("-".repeat(48)))
    }

    @Test
    fun `escpos text receipt wraps long lines and sanitizes unicode punctuation`() {
        val raw = "Bakmie \u201CJuara\u201D \u2022 Pedes \u2013 ekstra sambal rawit level lima\u00A0ya"
        val bytes = EscPosFormatter.buildTextReceipt(raw, PaperWidth.MM_58)
        val text = bytes.toString(Charset.forName("US-ASCII"))

        assertTrue(text.contains("\"Juara\""))
        assertTrue(text.contains("-"))
        assertFalse(text.contains('\u201C'))
        assertFalse(text.contains('\u2022'))

        // Extract printable text lines (skip ESC/POS binary sequences)
        val contentLines = text.lines()
            .filter { it.startsWith("Bakmie") || it.contains("sambal") || it.contains("lima") }
        assertTrue("Expected wrapped line <= 32 chars", contentLines.all { it.length <= 32 })
    }

    @Test
    fun `checklist codec round trips custom items and handles empty or invalid raw`() {
        val tasks = listOf(
            ChecklistTask("open_1", "Cek stok mie"),
            ChecklistTask("open_custom_a1", "Siapkan es teh manis")
        )
        val encoded = ChecklistStorageCodec.encode(tasks)
        assertEquals(tasks, ChecklistStorageCodec.decode(encoded))

        val emptyEncoded = ChecklistStorageCodec.encode(emptyList())
        assertEquals(emptyList<ChecklistTask>(), ChecklistStorageCodec.decode(emptyEncoded))

        assertNull(ChecklistStorageCodec.decode(null))
        assertNull(ChecklistStorageCodec.decode("   "))
        assertNull(ChecklistStorageCodec.decode("{bukan-json"))

        val dirty = """[{"id":"a","title":"  Lap meja  "},{"id":"","title":"Skip"},{"id":"b","title":"   "}]"""
        assertEquals(
            listOf(ChecklistTask("a", "Lap meja")),
            ChecklistStorageCodec.decode(dirty)
        )
    }

    @Test
    fun `drawer history codec prunes entries older than 7 days and sorts newest first`() {
        val now = TimeUnit.DAYS.toMillis(30)
        val oldEntry = DrawerHistoryEntry(
            id = "old",
            timestampMs = now - TimeUnit.DAYS.toMillis(8),
            dateTimeLabel = "01/12/2026 21:00",
            shiftLabel = "Shift Sore",
            totalCash = 100_000L,
            modalAmount = 50_000L,
            netCash = 50_000L,
            summaryText = "Old"
        )
        val midEntry = DrawerHistoryEntry(
            id = "mid",
            timestampMs = now - TimeUnit.DAYS.toMillis(2),
            dateTimeLabel = "07/12/2026 14:00",
            shiftLabel = "Shift Pagi",
            totalCash = 350_000L,
            modalAmount = 100_000L,
            netCash = 250_000L,
            summaryText = "Mid"
        )
        val newEntry = DrawerHistoryEntry(
            id = "new",
            timestampMs = now - TimeUnit.HOURS.toMillis(3),
            dateTimeLabel = "09/12/2026 18:00",
            shiftLabel = "Shift Sore",
            totalCash = 520_000L,
            modalAmount = 100_000L,
            netCash = 420_000L,
            summaryText = "New"
        )

        val encoded = DrawerHistoryCodec.encode(listOf(oldEntry, midEntry, newEntry))
        val decoded = DrawerHistoryCodec.decode(encoded, nowMs = now)

        assertEquals(listOf("new", "mid"), decoded.map { it.id })
        assertEquals(520_000L, decoded.first().totalCash)
        assertEquals(420_000L, decoded.first().netCash)
        assertEquals(emptyList<DrawerHistoryEntry>(), DrawerHistoryCodec.decode("invalid", nowMs = now))
    }

    @Test
    fun `custom shift schedule codec and resolver handle 2-shift and midnight wrap`() {
        val twoShift = ShiftScheduleConfig(
            slot1 = ShiftSlot("Shift Buka", 10),
            slot2 = ShiftSlot("Shift Tutup", 17),
            slot3 = ShiftSlot("Malam", 23),
            useThirdShift = false
        )
        val encoded = ShiftScheduleConfigCodec.encode(twoShift)
        val decoded = ShiftScheduleConfigCodec.decode(encoded)
        assertEquals(twoShift, decoded)
        assertEquals(ShiftScheduleConfig(), ShiftScheduleConfigCodec.decode("{rusak"))

        assertEquals("Shift Buka", ShiftScheduleHelper.resolveActiveShift(10, decoded).label)
        assertEquals("Shift Buka", ShiftScheduleHelper.resolveActiveShift(16, decoded).label)
        assertEquals("Shift Tutup", ShiftScheduleHelper.resolveActiveShift(17, decoded).label)
        assertEquals("Shift Tutup", ShiftScheduleHelper.resolveActiveShift(2, decoded).label)

        assertFalse(ShiftScheduleHelper.isNearShiftEnd(16, 44, decoded))
        assertTrue(ShiftScheduleHelper.isNearShiftEnd(16, 45, decoded))
        assertTrue(ShiftScheduleHelper.isNearShiftEnd(9, 55, decoded))
        assertFalse(ShiftScheduleHelper.isNearShiftEnd(13, 50, decoded))
        assertEquals("10:00–17:00", ShiftScheduleHelper.formatShiftRange(decoded.slot1, decoded))
    }

    @Test
    fun `shift note history codec prunes old notes and skips blanks`() {
        val now = TimeUnit.DAYS.toMillis(30)
        val oldNote = ShiftNoteHistoryEntry(
            id = "old",
            timestampMs = now - TimeUnit.DAYS.toMillis(9),
            dateTimeLabel = "01/12/2026 21:00",
            shiftLabel = "Shift Sore",
            noteText = "Catatan lama"
        )
        val newNote = ShiftNoteHistoryEntry(
            id = "new",
            timestampMs = now - TimeUnit.HOURS.toMillis(1),
            dateTimeLabel = "09/12/2026 20:00",
            shiftLabel = "Shift Sore",
            noteText = "Sambal tinggal 1 toples"
        )
        val blankNote = ShiftNoteHistoryEntry(
            id = "blank",
            timestampMs = now,
            dateTimeLabel = "09/12/2026 21:00",
            shiftLabel = "Shift Sore",
            noteText = "   "
        )

        val raw = ShiftNoteHistoryCodec.encode(listOf(oldNote, newNote, blankNote))
        val decoded = ShiftNoteHistoryCodec.decode(raw, nowMs = now)
        assertEquals(listOf("new"), decoded.map { it.id })
        assertEquals(emptyList<ShiftNoteHistoryEntry>(), ShiftNoteHistoryCodec.decode("bad-json", nowMs = now))
    }

    @Test
    fun `shift recap builder formats complete and empty reports`() {
        val drawer = DrawerHistoryEntry(
            id = "d1",
            timestampMs = 1L,
            dateTimeLabel = "30/12/2026 21:50",
            shiftLabel = "Shift Sore",
            totalCash = 450_000L,
            modalAmount = 100_000L,
            netCash = 350_000L,
            summaryText = "Total Laci : Rp450.000"
        )
        val fullReport = ShiftRecapBuilder.buildCombinedReport(
            shiftLabel = "Shift Sore",
            dateTimeLabel = "30/12/2026 21:55",
            openDone = 5,
            openTotal = 5,
            closeDone = 4,
            closeTotal = 5,
            latestDrawer = drawer,
            latestNote = "Stok mie aman",
            latestNoteMeta = "Shift Sore · 30/12/2026 21:40"
        )
        assertTrue(fullReport.contains("LAPORAN TUTUP SHIFT"))
        assertTrue(fullReport.contains("Buka Toko  : 5/5 selesai"))
        assertTrue(fullReport.contains("Total Laci : Rp450.000"))
        assertTrue(fullReport.contains("Stok mie aman"))

        val emptyReport = ShiftRecapBuilder.buildCombinedReport(
            shiftLabel = "Shift Pagi",
            dateTimeLabel = "30/12/2026 13:50",
            openDone = 0,
            openTotal = 5,
            closeDone = 0,
            closeTotal = 5,
            latestDrawer = null,
            latestNote = "",
            latestNoteMeta = ""
        )
        assertTrue(emptyReport.contains("Belum ada rekap uang laci tersimpan."))
        assertTrue(emptyReport.contains("Tidak ada catatan tambahan."))
    }

    @Test
    fun `petty cash codec prunes old entries sorts newest and skips invalid items`() {
        val now = TimeUnit.DAYS.toMillis(30)
        val old = PettyCashEntry(
            id = "old",
            timestampMs = now - TimeUnit.DAYS.toMillis(8),
            dateIso = "2026-12-22",
            timeLabel = "10:00",
            shiftLabel = "Shift Pagi",
            cashierName = "Budi",
            note = "Es batu lama",
            amount = 10_000L
        )
        val mid = PettyCashEntry(
            id = "mid",
            timestampMs = now - TimeUnit.DAYS.toMillis(1),
            dateIso = "2026-12-29",
            timeLabel = "12:15",
            shiftLabel = "Shift Pagi",
            cashierName = "Budi",
            note = "Galon",
            amount = 20_000L
        )
        val newest = PettyCashEntry(
            id = "new",
            timestampMs = now - TimeUnit.HOURS.toMillis(2),
            dateIso = "2026-12-30",
            timeLabel = "16:30",
            shiftLabel = "Shift Sore",
            cashierName = "Sari",
            note = "Gas elpiji",
            amount = 22_000L
        )
        val blankNote = newest.copy(id = "blank", note = "   ")
        val zeroAmount = newest.copy(id = "zero", amount = 0L)
        val negativeAmount = newest.copy(id = "neg", amount = -5_000L)

        val encoded = PettyCashCodec.encode(listOf(old, mid, newest, blankNote, zeroAmount, negativeAmount))
        val decoded = PettyCashCodec.decode(encoded, nowMs = now)

        assertEquals(listOf("new", "mid"), decoded.map { it.id })
        assertEquals("Sari", decoded.first().cashierName)
        assertEquals(22_000L, decoded.first().amount)
        assertEquals(emptyList<PettyCashEntry>(), PettyCashCodec.decode("{rusak", nowMs = now))
    }

    @Test
    fun `cashier list codec trims deduplicates case insensitively and handles invalid raw`() {
        val encoded = CashierListCodec.encode(listOf("  Budi ", "budi", "Sari", "", "  ", "SARI"))
        val decoded = CashierListCodec.decode(encoded)
        assertEquals(listOf("Budi", "Sari"), decoded)

        assertEquals(emptyList<String>(), CashierListCodec.decode("bukan-json"))
        assertEquals(emptyList<String>(), CashierListCodec.decode("   "))
    }

    @Test
    fun `settings backup codec round trips full config clamps zoom and rejects invalid payloads`() {
        val original = SettingsBackupData(
            openItems = listOf(ChecklistTask("o1", "Nyalakan kompor")),
            closeItems = listOf(ChecklistTask("c1", "Kunci pintu")),
            shiftSchedule = ShiftScheduleConfig(
                slot1 = ShiftSlot("Pagi", 7),
                slot2 = ShiftSlot("Sore", 15),
                slot3 = ShiftSlot("Malam", 23),
                useThirdShift = false
            ),
            cashierNames = listOf("Budi", "Sari"),
            activeCashierName = "  Sari  ",
            textZoom = 140
        )

        val json = SettingsBackupCodec.encode(original)
        val restored = SettingsBackupCodec.decode(json)

        assertEquals(original.openItems, restored?.openItems)
        assertEquals(original.closeItems, restored?.closeItems)
        assertEquals(original.shiftSchedule, restored?.shiftSchedule)
        assertEquals(original.cashierNames, restored?.cashierNames)
        assertEquals("Sari", restored?.activeCashierName)
        assertEquals(125, restored?.textZoom)

        val tooLowJson = SettingsBackupCodec.encode(original.copy(textZoom = 50))
        assertEquals(85, SettingsBackupCodec.decode(tooLowJson)?.textZoom)

        assertNull(SettingsBackupCodec.decode("""{"app":"Aplikasi Lain","version":1}"""))
        assertNull(SettingsBackupCodec.decode("{corrupt"))
        assertNull(SettingsBackupCodec.decode("   "))
    }

    @Test
    fun `shift note history codec preserves cashier name`() {
        val now = TimeUnit.DAYS.toMillis(30)
        val entry = ShiftNoteHistoryEntry(
            id = "n1",
            timestampMs = now - TimeUnit.MINUTES.toMillis(30),
            dateTimeLabel = "30/12/2026 15:00",
            shiftLabel = "Shift Sore",
            noteText = "Topping ayam cukup untuk malam",
            cashierName = "Sari"
        )
        val raw = ShiftNoteHistoryCodec.encode(listOf(entry))
        val decoded = ShiftNoteHistoryCodec.decode(raw, nowMs = now)
        assertEquals(1, decoded.size)
        assertEquals("Sari", decoded.first().cashierName)
    }

    @Test
    fun `shift recap builder includes cashier name and petty cash totals when provided`() {
        val petty = listOf(
            PettyCashEntry(
                id = "p1",
                timestampMs = 1L,
                dateIso = "2026-12-30",
                timeLabel = "11:00",
                shiftLabel = "Shift Pagi",
                cashierName = "Budi",
                note = "Es batu",
                amount = 15_000L
            ),
            PettyCashEntry(
                id = "p2",
                timestampMs = 2L,
                dateIso = "2026-12-30",
                timeLabel = "15:00",
                shiftLabel = "Shift Sore",
                cashierName = "Sari",
                note = "Tisu",
                amount = 12_500L
            )
        )
        val report = ShiftRecapBuilder.buildCombinedReport(
            shiftLabel = "Shift Sore",
            dateTimeLabel = "30/12/2026 21:55",
            openDone = 5,
            openTotal = 5,
            closeDone = 5,
            closeTotal = 5,
            latestDrawer = null,
            latestNote = "",
            latestNoteMeta = "",
            cashierName = "Sari",
            pettyCashToday = petty
        )
        assertTrue(report.contains("Kasir: Sari"))
        assertTrue(report.contains("KAS KELUAR HARI INI"))
        assertTrue(report.contains("- Es batu: Rp15.000"))
        assertTrue(report.contains("- Tisu: Rp12.500"))
        assertTrue(report.contains("Total Kas Keluar: Rp27.500"))
    }

    @Test
    fun `cash drawer reconciler computes exact over and short variance with petty cash`() {
        val exact = CashDrawerReconciler.calculate(
            totalCash = 480_000L,
            modalAmount = 100_000L,
            pettyCashToday = 20_000L,
            expectedCash = 400_000L
        )
        assertEquals(380_000L, exact.netCash)
        assertEquals(400_000L, exact.accountableCash)
        assertEquals(0L, exact.variance)
        assertFalse(exact.isShortage)
        assertEquals("Pas (Rp0)", CashDrawerReconciler.formatVarianceSummary(0L))

        val over = CashDrawerReconciler.calculate(
            totalCash = 525_000L,
            modalAmount = 100_000L,
            pettyCashToday = 0L,
            expectedCash = 400_000L
        )
        assertEquals(25_000L, over.variance)
        assertFalse(over.isShortage)
        assertEquals("Lebih +Rp25.000", CashDrawerReconciler.formatVarianceSummary(25_000L))

        val shortage = CashDrawerReconciler.calculate(
            totalCash = 465_000L,
            modalAmount = 100_000L,
            pettyCashToday = 20_000L,
            expectedCash = 400_000L
        )
        assertEquals(-15_000L, shortage.variance)
        assertTrue(shortage.isShortage)
        assertEquals("Kurang -Rp15.000", CashDrawerReconciler.formatVarianceSummary(-15_000L))

        val noSystem = CashDrawerReconciler.calculate(
            totalCash = 300_000L,
            modalAmount = 100_000L,
            pettyCashToday = 0L,
            expectedCash = null
        )
        assertNull(noSystem.variance)
        assertFalse(noSystem.isShortage)
    }

    @Test
    fun `drawer history codec preserves variance fields and stays backward compatible`() {
        val now = TimeUnit.DAYS.toMillis(30)
        val withVariance = DrawerHistoryEntry(
            id = "v1",
            timestampMs = now - TimeUnit.HOURS.toMillis(1),
            dateTimeLabel = "31/12/2026 14:00",
            shiftLabel = "Shift Pagi",
            totalCash = 500_000L,
            modalAmount = 100_000L,
            netCash = 400_000L,
            summaryText = "With variance",
            expectedCash = 410_000L,
            variance = -10_000L
        )
        val withoutVariance = DrawerHistoryEntry(
            id = "v2",
            timestampMs = now - TimeUnit.HOURS.toMillis(2),
            dateTimeLabel = "31/12/2026 10:00",
            shiftLabel = "Shift Pagi",
            totalCash = 300_000L,
            modalAmount = 100_000L,
            netCash = 200_000L,
            summaryText = "No variance"
        )
        val encoded = DrawerHistoryCodec.encode(listOf(withVariance, withoutVariance))
        val decoded = DrawerHistoryCodec.decode(encoded, nowMs = now)

        assertEquals(2, decoded.size)
        assertEquals(410_000L, decoded[0].expectedCash)
        assertEquals(-10_000L, decoded[0].variance)
        assertNull(decoded[1].expectedCash)
        assertNull(decoded[1].variance)
    }

    @Test
    fun `settings backup codec round trips default modal amount and ignores missing field`() {
        val withModal = SettingsBackupData(
            activeCashierName = "Rina",
            textZoom = 100,
            defaultModalAmount = 150_000L
        )
        val restored = SettingsBackupCodec.decode(SettingsBackupCodec.encode(withModal))
        assertEquals(150_000L, restored?.defaultModalAmount)

        val negativeModal = SettingsBackupCodec.decode(
            SettingsBackupCodec.encode(withModal.copy(defaultModalAmount = -5_000L))
        )
        assertEquals(0L, negativeModal?.defaultModalAmount)

        val legacy = SettingsBackupCodec.decode("""{"app":"Judes Kasir","version":1,"textZoom":100}""")
        assertNull(legacy?.defaultModalAmount)
    }

    @Test
    fun `change breakdown helper computes optimal rupiah notes and remainder`() {
        val result = ChangeBreakdownHelper.breakdown(78_700L)
        assertEquals(listOf(50_000L, 20_000L, 5_000L, 2_000L, 1_000L, 500L), result.items.map { it.denomination })
        assertEquals(listOf(1, 1, 1, 1, 1, 1), result.items.map { it.count })
        assertEquals(200L, result.remainder)
        val formatted = ChangeBreakdownHelper.formatCompact(result)
        assertTrue(formatted.contains("1× Rp50.000"))
        assertTrue(formatted.contains("1× Rp20.000"))
        assertTrue(formatted.contains("sisa Rp200"))

        val zero = ChangeBreakdownHelper.breakdown(0L)
        assertTrue(zero.items.isEmpty())
        assertEquals(0L, zero.remainder)
    }

    @Test
    fun `weekly recap builder aggregates totals groups by day and formats report`() {
        val drawers = listOf(
            DrawerHistoryEntry(
                id = "d1",
                timestampMs = 3L,
                dateTimeLabel = "31/12/2026 14:00",
                shiftLabel = "Shift Pagi",
                totalCash = 400_000L,
                modalAmount = 100_000L,
                netCash = 300_000L,
                summaryText = "Pagi",
                expectedCash = 300_000L,
                variance = 0L
            ),
            DrawerHistoryEntry(
                id = "d2",
                timestampMs = 2L,
                dateTimeLabel = "30/12/2026 21:00",
                shiftLabel = "Shift Sore",
                totalCash = 520_000L,
                modalAmount = 100_000L,
                netCash = 420_000L,
                summaryText = "Sore",
                expectedCash = 435_000L,
                variance = -15_000L
            )
        )
        val petty = listOf(
            PettyCashEntry(
                id = "p1",
                timestampMs = 3L,
                dateIso = "2026-12-31",
                timeLabel = "10:00",
                shiftLabel = "Shift Pagi",
                cashierName = "Sari",
                note = "Es batu",
                amount = 15_000L
            ),
            PettyCashEntry(
                id = "p2",
                timestampMs = 1L,
                dateIso = "2026-12-29",
                timeLabel = "11:00",
                shiftLabel = "Shift Pagi",
                cashierName = "Budi",
                note = "Gas",
                amount = 22_000L
            )
        )

        val summary = WeeklyRecapBuilder.build(
            drawerEntries = drawers,
            pettyEntries = petty,
            generatedAtLabel = "31/12/2026 22:00",
            cashierName = "Sari"
        )
        assertEquals(2, summary.drawerEntryCount)
        assertEquals(720_000L, summary.totalNetCash)
        assertEquals(37_000L, summary.totalPettyCash)
        assertEquals(-15_000L, summary.totalVariance)
        assertEquals(listOf("31/12/2026", "30/12/2026", "29/12/2026"), summary.dailyBreakdown.map { it.dateLabel })
        assertTrue(summary.reportText.contains("REKAP 7 HARI"))
        assertTrue(summary.reportText.contains("Kasir: Sari"))
        assertTrue(summary.reportText.contains("Rp720.000"))
        assertTrue(summary.reportText.contains("Rp37.000"))
        assertTrue(summary.reportText.contains("Kurang -Rp15.000"))

        val empty = WeeklyRecapBuilder.build(emptyList(), emptyList(), "31/12/2026 22:00")
        assertNull(empty.totalVariance)
        assertTrue(empty.reportText.contains("Belum ada data kas sistem"))
    }

    @Test
    fun `printer connection mode resolves case insensitively and defaults to bluetooth`() {
        assertEquals(PrinterConnectionMode.USB, PrinterConnectionMode.fromName("USB"))
        assertEquals(PrinterConnectionMode.USB, PrinterConnectionMode.fromName("usb"))
        assertEquals(PrinterConnectionMode.BLUETOOTH, PrinterConnectionMode.fromName("bluetooth"))
        assertEquals(PrinterConnectionMode.BLUETOOTH, PrinterConnectionMode.fromName("BLUETOOTH"))
        assertEquals(PrinterConnectionMode.BLUETOOTH, PrinterConnectionMode.fromName("wifi"))
        assertEquals(PrinterConnectionMode.BLUETOOTH, PrinterConnectionMode.fromName(null))
    }

    @Test
    fun `escpos raster encoder outputs valid GS v 0 bands and packed bits`() {
        val bytes = EscPosRasterEncoder.encodeMonochrome(
            widthPx = 8,
            heightPx = 3,
            isBlack = { x, y ->
                when (y) {
                    0 -> x == 0 || x == 7 // 10000001 = 0x81
                    1 -> x in 0..3        // 11110000 = 0xF0
                    else -> false         // 00000000 = 0x00
                }
            },
            bandHeight = 2
        )
        // Prefix: ESC @ (1B 40), ESC a 1 (1B 61 01)
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])
        assertEquals(0x1B.toByte(), bytes[2])
        assertEquals(0x61.toByte(), bytes[3])
        assertEquals(0x01.toByte(), bytes[4])

        // Band 1: GS v 0 00 xL=1 xH=0 yL=2 yH=0 + 2 rows (0x81, 0xF0)
        assertEquals(0x1D.toByte(), bytes[5])
        assertEquals(0x76.toByte(), bytes[6])
        assertEquals(0x30.toByte(), bytes[7])
        assertEquals(0x00.toByte(), bytes[8])
        assertEquals(1.toByte(), bytes[9])
        assertEquals(0.toByte(), bytes[10])
        assertEquals(2.toByte(), bytes[11])
        assertEquals(0.toByte(), bytes[12])
        assertEquals(0x81.toByte(), bytes[13])
        assertEquals(0xF0.toByte(), bytes[14])

        // Band 2: GS v 0 00 xL=1 xH=0 yL=1 yH=0 + 1 row (0x00)
        assertEquals(0x1D.toByte(), bytes[15])
        assertEquals(0x76.toByte(), bytes[16])
        assertEquals(0x30.toByte(), bytes[17])
        assertEquals(0x00.toByte(), bytes[18])
        assertEquals(1.toByte(), bytes[19])
        assertEquals(0.toByte(), bytes[20])
        assertEquals(1.toByte(), bytes[21])
        assertEquals(0.toByte(), bytes[22])
        assertEquals(0x00.toByte(), bytes[23])

        // Footer: ESC d 4 GS V B 0 (7 bytes)
        assertEquals(31, bytes.size)
        assertEquals(0x1B.toByte(), bytes[24])
        assertEquals(0x64.toByte(), bytes[25])
    }

    @Test
    fun `printer bridge script wraps receipt html with thermal paper width styling`() {
        val fullDoc = "<html><head><title>Struk</title></head><body><p>Bakmie Judes</p></body></html>"
        val wrapped58 = KasirPrinterBridgeScript.wrapReceiptHtml(fullDoc, 58)
        assertTrue(wrapped58.contains("size: 58mm auto"))
        assertTrue(wrapped58.contains("width: 54mm"))
        assertTrue(wrapped58.contains("<title>Struk</title>"))
        assertTrue(wrapped58.contains("judes-thermal-override"))

        val fragment = "<div class='struk'>Total Rp31.000</div>"
        val wrapped80 = KasirPrinterBridgeScript.wrapReceiptHtml(fragment, 80)
        assertTrue(wrapped80.startsWith("<!DOCTYPE html>"))
        assertTrue(wrapped80.contains("size: 80mm auto"))
        assertTrue(wrapped80.contains("width: 76mm"))
        assertTrue(wrapped80.contains("Total Rp31.000"))

        val noHeadDoc = "<html><body><div>Struk Sederhana</div></body></html>"
        val wrappedNoHead = KasirPrinterBridgeScript.wrapReceiptHtml(noHeadDoc, 58)
        assertTrue(wrappedNoHead.contains("<head><style id=\"judes-thermal-override\">"))
        assertTrue(wrappedNoHead.contains("Struk Sederhana"))
    }

    @Test
    fun `bluetooth printer scorer detects thermal models and imaging class`() {
        assertTrue(BluetoothPrinterScorer.isLikelyThermalPrinter("RPP02N", null))
        assertTrue(BluetoothPrinterScorer.isLikelyThermalPrinter("Xprinter XP-58IIH", null))
        assertTrue(BluetoothPrinterScorer.isLikelyThermalPrinter("EPPOS-80", null))
        assertTrue(BluetoothPrinterScorer.isLikelyThermalPrinter("Generic Device", BluetoothClass.Device.Major.IMAGING))
        assertFalse(BluetoothPrinterScorer.isLikelyThermalPrinter("Galaxy Buds2", BluetoothClass.Device.Major.AUDIO_VIDEO))
        assertFalse(BluetoothPrinterScorer.isLikelyThermalPrinter("  ", null))
    }

    @Test
    fun `bluetooth printer scorer classifies signal strength thresholds`() {
        assertEquals(SignalStrength.STRONG, BluetoothPrinterScorer.classifySignal(-55))
        assertEquals(SignalStrength.STRONG, BluetoothPrinterScorer.classifySignal(-65))
        assertEquals(SignalStrength.MEDIUM, BluetoothPrinterScorer.classifySignal(-70))
        assertEquals(SignalStrength.MEDIUM, BluetoothPrinterScorer.classifySignal(-80))
        assertEquals(SignalStrength.WEAK, BluetoothPrinterScorer.classifySignal(-81))
        assertEquals(SignalStrength.UNKNOWN, BluetoothPrinterScorer.classifySignal(null))
    }

    @Test
    fun `bluetooth printer scorer deduplicates keeps best metadata and floats printers to top`() {
        val speaker = DiscoveredPrinter(
            name = "JBL Flip",
            address = "AA:BB:CC:00:00:01",
            rssi = -45,
            isLikelyPrinter = false
        )
        val initialPrinter = DiscoveredPrinter(
            name = "AA:BB:CC:00:00:02",
            address = "aa:bb:cc:00:00:02",
            rssi = -78,
            isLikelyPrinter = false
        )
        val updatedPrinter = DiscoveredPrinter(
            name = "MTP-II Thermal",
            address = "AA:BB:CC:00:00:02",
            rssi = -62,
            isLikelyPrinter = true
        )

        var list = BluetoothPrinterScorer.mergeAndSort(emptyList(), speaker)
        list = BluetoothPrinterScorer.mergeAndSort(list, initialPrinter)
        list = BluetoothPrinterScorer.mergeAndSort(list, updatedPrinter)

        assertEquals(2, list.size)
        assertEquals("AA:BB:CC:00:00:02", list[0].address)
        assertEquals("MTP-II Thermal", list[0].name)
        assertEquals(-62, list[0].rssi)
        assertTrue(list[0].isLikelyPrinter)
        assertEquals("AA:BB:CC:00:00:01", list[1].address)
    }

    @Test
    fun `print darkness resolves safely and escpos outputs outlet header bold and feed lines`() {
        assertEquals(PrintDarkness.LIGHT, PrintDarkness.fromName("LIGHT"))
        assertEquals(PrintDarkness.NORMAL, PrintDarkness.fromName("normal"))
        assertEquals(PrintDarkness.BOLD, PrintDarkness.fromName("BOLD"))
        assertEquals(PrintDarkness.NORMAL, PrintDarkness.fromName("unknown"))
        assertEquals(145, PrintDarkness.LIGHT.threshold)
        assertEquals(185, PrintDarkness.NORMAL.threshold)
        assertEquals(220, PrintDarkness.BOLD.threshold)
        assertFalse(PrintDarkness.LIGHT.boldText)
        assertFalse(PrintDarkness.NORMAL.boldText)
        assertTrue(PrintDarkness.BOLD.boldText)

        val bytes = EscPosFormatter.buildTestReceipt(
            paperWidth = PaperWidth.MM_58,
            outletName = "Cabang Cihaurbeuti",
            darkness = PrintDarkness.BOLD,
            feedLines = 6
        )
        val ascii = bytes.toString(Charset.forName("US-ASCII"))
        assertTrue(ascii.contains("Cabang Cihaurbeuti"))
        assertTrue(ascii.contains("BOLD"))

        // Verify footer ends with ESC d 6 GS V B 0 (no drawer kick ESC p)
        val tail = bytes.copyOfRange(bytes.size - 7, bytes.size)
        assertEquals(0x1B.toByte(), tail[0])
        assertEquals(0x64.toByte(), tail[1])
        assertEquals(6.toByte(), tail[2])
        assertEquals(0x1D.toByte(), tail[3])
        assertEquals(0x56.toByte(), tail[4])

        // Confirm no ESC E 0 bold-off appears in body for BOLD mode
        val hasBoldOff = (0 until bytes.size - 2).any {
            bytes[it] == 0x1B.toByte() && bytes[it + 1] == 0x45.toByte() && bytes[it + 2] == 0x00.toByte()
        }
        assertFalse("BOLD mode should keep bold active across test receipt", hasBoldOff)

        // Confirm no RJ11 cash drawer pulse ESC p (1B 70)
        val hasDrawerKick = (0 until bytes.size - 1).any {
            bytes[it] == 0x1B.toByte() && bytes[it + 1] == 0x70.toByte()
        }
        assertFalse("Thermal receipt must never emit automatic drawer kick pulse", hasDrawerKick)

        val textReceipt = EscPosFormatter.buildTextReceipt(
            rawText = "Ringkasan Shift",
            paperWidth = PaperWidth.MM_58,
            darkness = PrintDarkness.LIGHT,
            feedLines = 2
        )
        val textTail = textReceipt.copyOfRange(textReceipt.size - 7, textReceipt.size)
        assertEquals(0x1B.toByte(), textTail[0])
        assertEquals(0x64.toByte(), textTail[1])
        assertEquals(2.toByte(), textTail[2])
    }

    @Test
    fun `drawer history codec round trips qris and transfer totals with backward compatibility`() {
        val now = TimeUnit.DAYS.toMillis(30)
        val withNonCash = DrawerHistoryEntry(
            id = "nc1",
            timestampMs = now - TimeUnit.HOURS.toMillis(1),
            dateTimeLabel = "31/12/2026 16:00",
            shiftLabel = "Shift Sore",
            totalCash = 400_000L,
            modalAmount = 100_000L,
            netCash = 300_000L,
            summaryText = "Non-cash",
            qrisTotal = 185_000L,
            transferTotal = 75_000L
        )
        val encoded = DrawerHistoryCodec.encode(listOf(withNonCash))
        val decoded = DrawerHistoryCodec.decode(encoded, nowMs = now)
        assertEquals(1, decoded.size)
        assertEquals(185_000L, decoded[0].qrisTotal)
        assertEquals(75_000L, decoded[0].transferTotal)

        val legacyJson = """[{"id":"old1","timestampMs":${now - 1000L},"dateTimeLabel":"31/12/2026 10:00","shiftLabel":"Shift Pagi","totalCash":200000,"modalAmount":50000,"netCash":150000,"summaryText":"Legacy"}]"""
        val legacyDecoded = DrawerHistoryCodec.decode(legacyJson, nowMs = now)
        assertEquals(1, legacyDecoded.size)
        assertEquals(0L, legacyDecoded[0].qrisTotal)
        assertEquals(0L, legacyDecoded[0].transferTotal)
    }

    @Test
    fun `settings backup codec round trips outlet name and handles missing legacy field`() {
        val data = SettingsBackupData(
            activeCashierName = "Dina",
            textZoom = 105,
            outletName = "  Cabang Dago  "
        )
        val restored = SettingsBackupCodec.decode(SettingsBackupCodec.encode(data))
        assertEquals("Cabang Dago", restored?.outletName)

        val legacy = SettingsBackupCodec.decode("""{"app":"Judes Kasir","version":1,"textZoom":100}""")
        assertNull(legacy?.outletName)
    }

    @Test
    fun `shift and weekly recap builders include outlet header and non cash totals`() {
        val shiftReport = ShiftRecapBuilder.buildCombinedReport(
            shiftLabel = "Shift Sore",
            dateTimeLabel = "31/12/2026 21:55",
            openDone = 4,
            openTotal = 4,
            closeDone = 3,
            closeTotal = 4,
            latestDrawer = null,
            latestNote = "",
            latestNoteMeta = "",
            cashierName = "Sari",
            outletName = "Cabang Cihaurbeuti"
        )
        assertTrue(shiftReport.contains("Outlet: Cabang Cihaurbeuti"))

        val drawers = listOf(
            DrawerHistoryEntry(
                id = "w1",
                timestampMs = 2L,
                dateTimeLabel = "31/12/2026 14:00",
                shiftLabel = "Shift Pagi",
                totalCash = 350_000L,
                modalAmount = 100_000L,
                netCash = 250_000L,
                summaryText = "Pagi",
                qrisTotal = 120_000L,
                transferTotal = 40_000L
            ),
            DrawerHistoryEntry(
                id = "w2",
                timestampMs = 1L,
                dateTimeLabel = "30/12/2026 21:00",
                shiftLabel = "Shift Sore",
                totalCash = 400_000L,
                modalAmount = 100_000L,
                netCash = 300_000L,
                summaryText = "Sore",
                qrisTotal = 80_000L,
                transferTotal = 10_000L
            )
        )
        val weekly = WeeklyRecapBuilder.build(
            drawerEntries = drawers,
            pettyEntries = emptyList(),
            generatedAtLabel = "31/12/2026 22:00",
            cashierName = "Sari",
            outletName = "Cabang Cihaurbeuti"
        )
        assertEquals(200_000L, weekly.totalQris)
        assertEquals(50_000L, weekly.totalTransfer)
        assertTrue(weekly.reportText.contains("Outlet: Cabang Cihaurbeuti"))
        assertTrue(weekly.reportText.contains("Total QRIS     : Rp200.000"))
        assertTrue(weekly.reportText.contains("Total Transfer : Rp50.000"))
    }

    @Test
    fun `offline order code generator formats codes and avoids collisions after deletions`() {
        assertEquals("LKL-261231-001", OfflineOrderCodeGenerator.nextCode("2026-12-31", 1))
        assertEquals("LKL-261231-012", OfflineOrderCodeGenerator.nextCode("2026-12-31", 12))
        assertEquals(1, OfflineOrderCodeGenerator.nextSequenceFromCodes(emptyList()))
        assertEquals(
            4,
            OfflineOrderCodeGenerator.nextSequenceFromCodes(
                listOf("LKL-261231-001", "LKL-261231-003")
            )
        )
    }

    @Test
    fun `transaction items codec round trips items and ignores invalid rows`() {
        val items = listOf(
            TransactionLineItem("Bakmie Judes Level 2", 2, 18_000L),
            TransactionLineItem("Es Teh Manis", 1, 5_000L)
        )
        val encoded = TransactionItemsCodec.encode(items)
        val decoded = TransactionItemsCodec.decode(encoded)
        assertEquals(items, decoded)
        assertEquals(36_000L, decoded[0].subtotal)
        assertEquals(emptyList<TransactionLineItem>(), TransactionItemsCodec.decode("{broken"))
        assertEquals(emptyList<TransactionLineItem>(), TransactionItemsCodec.decode("   "))
    }

    @Test
    fun `offline receipt formatter formats single receipt and batch payment totals`() {
        val tx1 = LocalTransactionEntity(
            id = 1L,
            orderCode = "LKL-261231-001",
            createdAtMs = 1_000L,
            dateIso = "2026-12-31",
            timeLabel = "14:20",
            shiftLabel = "Shift Sore",
            cashierName = "Sari",
            outletName = "Cabang Cihaurbeuti",
            orderType = OrderType.TAKE_AWAY.name,
            paymentMethod = PaymentMethod.TUNAI.name,
            itemsJson = TransactionItemsCodec.encode(
                listOf(TransactionLineItem("Bakmie Original", 2, 15_000L))
            ),
            totalAmount = 30_000L,
            paidAmount = 50_000L,
            changeAmount = 20_000L,
            note = "Pedas sedang",
            syncStatus = TransactionSyncStatus.PENDING_SYNC.name,
            createdOffline = true
        )
        val tx2 = tx1.copy(
            id = 2L,
            orderCode = "LKL-261231-002",
            paymentMethod = PaymentMethod.QRIS.name,
            totalAmount = 25_000L,
            paidAmount = 25_000L,
            changeAmount = 0L,
            syncStatus = TransactionSyncStatus.SYNCED.name
        )

        val receipt = OfflineReceiptFormatter.formatReceiptText(tx1)
        assertTrue(receipt.contains("Cabang Cihaurbeuti"))
        assertTrue(receipt.contains("LKL-261231-001"))
        assertTrue(receipt.contains("Bungkus"))
        assertTrue(receipt.contains("Bakmie Original"))
        assertTrue(receipt.contains("Rp30.000"))
        assertTrue(receipt.contains("Rp20.000"))
        assertTrue(receipt.contains("Tersimpan lokal"))

        val batch = OfflineReceiptFormatter.formatBatchSummary(
            transactions = listOf(tx1, tx2),
            outletName = "Cabang Cihaurbeuti",
            generatedAtLabel = "31/12/2026 15:00"
        )
        assertTrue(batch.contains("Jumlah Transaksi : 2"))
        assertTrue(batch.contains("Belum Sinkron    : 1"))
        assertTrue(batch.contains("Total Omzet      : Rp55.000"))
        assertTrue(batch.contains("- Tunai          : Rp30.000"))
        assertTrue(batch.contains("- QRIS           : Rp25.000"))
    }

    @Test
    fun `printer bridge script exposes async bluetooth picker callbacks and availability check`() {
        val script = KasirPrinterBridgeScript.SCRIPT
        assertTrue(script.contains("requestBluetoothPrinterAsync"))
        assertTrue(script.contains("__judesResolveBtRequest"))
        assertTrue(script.contains("__judesRejectBtRequest"))
        assertTrue(script.contains("isBluetoothAvailable"))
        assertTrue(script.contains("normalizeUuid"))
    }

    @Test
    fun `bluetooth error formatter converts socket read timeout into clear Indonesian message`() {
        val friendly = BluetoothErrorFormatter.toFriendlyMessage(
            "read failed, socket might closed or timeout, read ret: -1"
        )
        assertFalse(friendly.contains("read ret"))
        assertTrue(friendly.contains("Koneksi printer terputus"))

        val btOff = BluetoothErrorFormatter.toFriendlyMessage("Bluetooth belum aktif")
        assertTrue(btOff.contains("Bluetooth HP sedang mati"))

        val perm = BluetoothErrorFormatter.toFriendlyMessage("Izin Bluetooth belum diberikan")
        assertTrue(perm.contains("Izin Bluetooth"))
    }

    @Test
    fun `trimmed raster encoder strips empty edges and skips blank gaps with ESC J`() {
        val raw = EscPosRasterEncoder.encodeMonochrome(
            widthPx = 384,
            heightPx = 120,
            isBlack = { x, y -> (y == 30 || y == 90) && x in 0..7 }
        )
        val trimmed = EscPosRasterEncoder.encodeTrimmedMonochrome(
            widthPx = 384,
            heightPx = 120,
            isBlack = { x, y -> (y == 30 || y == 90) && x in 0..7 },
            blankRunSkipThreshold = 24
        )
        assertTrue(
            "Expected trimmed receipt (${trimmed.size}) to be much smaller than untrimmed (${raw.size})",
            trimmed.size < raw.size / 4
        )
        val hasEscJ = (0 until trimmed.size - 2).any {
            trimmed[it] == 0x1B.toByte() && trimmed[it + 1] == 0x4A.toByte() && trimmed[it + 2] == 59.toByte()
        }
        assertTrue("Expected ESC J 59 dot-feed skip between row 30 and row 90", hasEscJ)
    }

    @Test
    fun `escpos completion detector identifies GS V, ESC i, and ESC m cut commands`() {
        val gsV = byteArrayOf(0x1B, 0x64, 0x03, 0x1D, 0x56, 0x42, 0x00)
        val escI = byteArrayOf(0x41, 0x1B, 0x69)
        val escM = byteArrayOf(0x1B, 0x6D, 0x00)
        val plainText = "Bakmie Judes Rp31.000".toByteArray(Charsets.US_ASCII)

        assertTrue(EscPosCompletionDetector.containsCutCommand(gsV))
        assertTrue(EscPosCompletionDetector.containsCutCommand(escI))
        assertTrue(EscPosCompletionDetector.containsCutCommand(escM))
        assertFalse(EscPosCompletionDetector.containsCutCommand(plainText))
        assertFalse(EscPosCompletionDetector.containsCutCommand(byteArrayOf()))
        assertFalse(EscPosCompletionDetector.containsCutCommand(byteArrayOf(0x1D)))
    }

    @Test
    fun `menu price override codec round trips deduplicates upserts and removes items`() {
        var list = MenuPriceOverrideCodec.upsert(
            existing = emptyList(),
            originalName = "Paket Beli 5 Bakmie Gratis 1",
            displayName = "Paket 5+1 Bakmie",
            customPrice = 65_000L,
            originalPrice = 60_000L,
            category = "Paket Hemat",
            nowMs = 1000L
        )
        list = MenuPriceOverrideCodec.upsert(
            existing = list,
            originalName = "  paket beli 5 bakmie gratis 1  ",
            displayName = "Paket 5+1 Hemat",
            customPrice = 68_000L,
            originalPrice = 60_000L,
            category = "Paket Hemat",
            nowMs = 2000L
        )
        assertEquals(1, list.size)
        assertEquals("Paket 5+1 Hemat", list[0].effectiveName)
        assertEquals(68_000L, list[0].customPrice)
        assertEquals(60_000L, list[0].originalPrice)

        val encoded = MenuPriceOverrideCodec.encode(list)
        val decoded = MenuPriceOverrideCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(68_000L, decoded[0].customPrice)

        val dirty = """[{"originalName":"","customPrice":10000},{"originalName":"Es Teh","customPrice":0},{"originalName":"Es Teh","customPrice":6000,"updatedAtMs":10},{"originalName":"es teh","customPrice":7000,"updatedAtMs":20}]"""
        val cleaned = MenuPriceOverrideCodec.decode(dirty)
        assertEquals(1, cleaned.size)
        assertEquals(7_000L, cleaned[0].customPrice)

        assertTrue(MenuPriceOverrideCodec.removeById(list, list[0].id).isEmpty())

        val scraped = MenuPriceOverrideCodec.decodeScrapedItems(
            """[{"originalName":"Bakmie Rawit","currentPrice":22000,"originalPrice":20000,"category":"Bakmie"},{"originalName":"bakmie rawit","currentPrice":22000}]"""
        )
        assertEquals(1, scraped.size)
        assertEquals(22_000L, scraped[0].currentPrice)
    }

    @Test
    fun `web menu storage snapshot filters safely and ignores empty reset overwrites`() {
        assertTrue(WebMenuStorageSnapshotCodec.isMenuOverrideKey("judes_menu_overrides"))
        assertTrue(WebMenuStorageSnapshotCodec.isMenuOverrideKey("customHargaBawaan"))
        assertFalse(WebMenuStorageSnapshotCodec.isMenuOverrideKey("auth_token_menu"))
        assertFalse(WebMenuStorageSnapshotCodec.isMenuOverrideKey("active_order_items"))
        assertFalse(WebMenuStorageSnapshotCodec.isMenuOverrideKey("printer_settings"))

        val snap1 = WebMenuStorageSnapshotCodec.upsertEntry(
            existingRaw = null,
            key = "menu_price_overrides",
            value = """{"paket5":65000}"""
        )
        assertEquals(mapOf("menu_price_overrides" to """{"paket5":65000}"""), WebMenuStorageSnapshotCodec.decode(snap1))

        // Empty resets must NEVER overwrite a valid saved snapshot
        assertNull(WebMenuStorageSnapshotCodec.upsertEntry(snap1, "menu_price_overrides", "{}"))
        assertNull(WebMenuStorageSnapshotCodec.upsertEntry(snap1, "menu_price_overrides", "[]"))
        assertNull(WebMenuStorageSnapshotCodec.upsertEntry(snap1, "menu_price_overrides", ""))
        assertNull(WebMenuStorageSnapshotCodec.upsertEntry(snap1, "auth_session_token", "abc"))
    }

    @Test
    fun `settings backup codec round trips menu price overrides and keeps legacy compatibility`() {
        val override = MenuPriceOverride(
            id = "m1",
            originalName = "Dimsum Ayam",
            displayName = "Dimsum Ayam Isi 4",
            customPrice = 18_000L,
            originalPrice = 15_000L,
            category = "Dimsum",
            updatedAtMs = 5000L
        )
        val encoded = SettingsBackupCodec.encode(
            SettingsBackupData(
                textZoom = 100,
                menuPriceOverrides = listOf(override)
            )
        )
        val decoded = SettingsBackupCodec.decode(encoded)
        assertEquals(1, decoded?.menuPriceOverrides?.size)
        assertEquals("Dimsum Ayam Isi 4", decoded?.menuPriceOverrides?.first()?.effectiveName)
        assertEquals(18_000L, decoded?.menuPriceOverrides?.first()?.customPrice)

        val legacy = SettingsBackupCodec.decode("""{"app":"Judes Kasir","version":1,"textZoom":100}""")
        assertNull(legacy?.menuPriceOverrides)

        assertTrue(KasirMenuPriceBridgeScript.SCRIPT.contains("window.AndroidMenu"))
        assertTrue(KasirMenuPriceBridgeScript.SCRIPT.contains("__judesUpdateMenuOverrides"))
        assertTrue(KasirMenuPriceBridgeScript.SCRIPT.contains("__judesScrapeMenuItems"))
    }

    @Test
    fun `cloud order code helper and status transitions behave safely`() {
        assertEquals(
            "BJ-270101-001",
            CloudOrderCodeHelper.nextOrderCode("BJ", "2027-01-01", emptyList())
        )
        assertEquals(
            "BJ-270101-005",
            CloudOrderCodeHelper.nextOrderCode(
                prefix = "bj",
                dateIso = "2027-01-01",
                existingCodesToday = listOf("BJ-270101-001", "BJ-270101-004")
            )
        )
        assertEquals(CloudOrderStatus.COOKING, CloudOrderStatus.PENDING.nextKitchenStatus())
        assertEquals(CloudOrderStatus.READY, CloudOrderStatus.COOKING.nextKitchenStatus())
        assertEquals(CloudOrderStatus.DONE, CloudOrderStatus.READY.nextKitchenStatus())
        assertNull(CloudOrderStatus.DONE.nextKitchenStatus())
        assertNull(CloudOrderStatus.CANCELLED.nextKitchenStatus())
        assertEquals(CloudOrderStatus.PENDING, CloudOrderStatus.fromName("INVALID"))
    }

    @Test
    fun `cloud receipt formatter outputs customer receipt and kitchen ticket cleanly`() {
        val order = CloudOrder(
            id = "ord_1",
            orderCode = "BJ-270101-007",
            dateIso = "2027-01-01",
            timeLabel = "12:30",
            shiftLabel = "Shift Pagi",
            cashierName = "Sari",
            tableOrCustomer = "Meja 3",
            orderType = OrderType.DINE_IN.name,
            paymentMethod = PaymentMethod.TUNAI.name,
            status = CloudOrderStatus.PENDING.name,
            items = listOf(
                CloudOrderLineItem("Bakmie Rawit Katsu", 2, 22_000L, "Tidak pakai daun bawang").toMap(),
                CloudOrderLineItem("Es Teh Manis", 1, 5_000L).toMap()
            ),
            totalAmount = 49_000L,
            paidAmount = 50_000L,
            changeAmount = 1_000L,
            note = "Cepat ya",
            printedOnce = false
        )

        val receipt = CloudReceiptFormatter.formatCustomerReceipt(order, "Cabang Dago", PaperWidth.MM_58)
        assertTrue(receipt.contains("BAKMIE JUDES"))
        assertTrue(receipt.contains("Cabang Dago"))
        assertTrue(receipt.contains("BJ-270101-007"))
        assertTrue(receipt.contains("2x Bakmie Rawit Katsu"))
        assertTrue(receipt.contains("Rp49.000"))
        assertTrue(receipt.contains("Rp1.000"))
        assertTrue(receipt.contains("Cepat ya"))

        val ticket = CloudReceiptFormatter.formatKitchenTicket(order, "Cabang Dago", PaperWidth.MM_58)
        assertTrue(ticket.contains("TIKET DAPUR"))
        assertTrue(ticket.contains("Meja 3"))
        assertTrue(ticket.contains("2x Bakmie Rawit Katsu"))
        assertTrue(ticket.contains("Tidak pakai daun bawang"))
        assertTrue(ticket.contains("CATATAN: Cepat ya"))
    }

    @Test
    fun `kasir auth manager handles setup login case-insensitive id lockout change and logout`() {
        val prefs = RuntimeEnvironment.getApplication()
            .getSharedPreferences("test_kasir_auth_${System.nanoTime()}", Context.MODE_PRIVATE)
        var nowMs = 10_000L
        val auth = KasirAuthManager(prefs) { nowMs }

        assertFalse(auth.isAccountConfigured())
        assertFalse(auth.isLoggedIn())
        assertEquals("BAKMIE JUDES CHB", auth.getConfiguredKasirId())

        // Validation rejects short ID or password
        assertTrue(auth.setupAccount("ab", "pass12").isFailure)
        assertTrue(auth.setupAccount("BAKMIE JUDES CHB", "12").isFailure)

        // First-run setup hashes password and logs in immediately
        val setupResult = auth.setupAccount("  BAKMIE   JUDES CHB  ", "kasir99")
        assertTrue(setupResult.isSuccess)
        assertEquals("BAKMIE JUDES CHB", setupResult.getOrNull())
        assertTrue(auth.isAccountConfigured())
        assertTrue(auth.isLoggedIn())
        assertFalse(
            "Plaintext password must never be stored in SharedPreferences",
            prefs.all.values.any { it.toString().contains("kasir99") }
        )

        // Logout clears session but keeps account configured
        auth.logout()
        assertTrue(auth.isAccountConfigured())
        assertFalse(auth.isLoggedIn())

        // Case-insensitive ID login succeeds
        assertTrue(auth.verifyAndLogin("bakmie judes chb", "kasir99").isSuccess)
        assertTrue(auth.isLoggedIn())

        // 5 failed attempts trigger 30s lockout
        auth.logout()
        repeat(4) {
            assertTrue(auth.verifyAndLogin("BAKMIE JUDES CHB", "salah").isFailure)
            assertEquals(0L, auth.remainingLockoutSeconds())
        }
        assertTrue(auth.verifyAndLogin("BAKMIE JUDES CHB", "salah").isFailure)
        assertTrue(auth.remainingLockoutSeconds() in 29L..30L)
        assertTrue(auth.verifyAndLogin("BAKMIE JUDES CHB", "kasir99").isFailure)

        // After 30s cooldown, valid login succeeds again
        nowMs += 30_001L
        assertEquals(0L, auth.remainingLockoutSeconds())
        assertTrue(auth.verifyAndLogin("BAKMIE JUDES CHB", "kasir99").isSuccess)

        // Changing credentials requires matching current password
        assertTrue(auth.changeCredentials("wrong", "OUTLET BARU", "baru88").isFailure)
        assertTrue(auth.changeCredentials("kasir99", "OUTLET BARU", "baru88").isSuccess)
        auth.logout()
        assertTrue(auth.verifyAndLogin("BAKMIE JUDES CHB", "kasir99").isFailure)
        assertTrue(auth.verifyAndLogin("outlet baru", "baru88").isSuccess)
    }

    @Test
    fun `order discount helper computes percent and nominal safely`() {
        val none = OrderDiscountHelper.compute(50_000L, DiscountMode.NONE, "20")
        assertEquals(0L, none.discountAmount)
        assertEquals(50_000L, none.finalTotal)
        assertNull(none.label)

        val pct = OrderDiscountHelper.compute(50_000L, DiscountMode.PERCENT, "10")
        assertEquals(5_000L, pct.discountAmount)
        assertEquals(45_000L, pct.finalTotal)
        assertTrue(pct.label?.contains("10%") == true)

        val pctClamped = OrderDiscountHelper.compute(40_000L, DiscountMode.PERCENT, "150")
        assertEquals(40_000L, pctClamped.discountAmount)
        assertEquals(0L, pctClamped.finalTotal)

        val nominalCapped = OrderDiscountHelper.compute(25_000L, DiscountMode.NOMINAL, "99000")
        assertEquals(25_000L, nominalCapped.discountAmount)
        assertEquals(0L, nominalCapped.finalTotal)
    }

    @Test
    fun `order meta helper encodes open bill and discount tags and settles cleanly`() {
        val note = OrderMetaHelper.buildOrderNote(
            userNote = "Meja dekat jendela",
            isOpenBill = true,
            discountLabel = "10% (-Rp5.000)"
        )
        assertTrue(note.contains(OrderMetaHelper.OPEN_BILL_TAG))
        assertEquals("10% (-Rp5.000)", OrderMetaHelper.extractDiscountLabel(note))
        assertEquals("Meja dekat jendela", OrderMetaHelper.stripTags(note))

        val openOrder = CloudOrder(
            id = "ob1",
            status = CloudOrderStatus.PENDING.name,
            totalAmount = 50_000L,
            paidAmount = 0L,
            note = note
        )
        assertTrue(OrderMetaHelper.isOpenBill(openOrder))
        assertFalse(OrderMetaHelper.isOpenBill(openOrder.copy(status = CloudOrderStatus.CANCELLED.name)))

        val settledNote = OrderMetaHelper.settleNote(note)
        assertFalse(settledNote.contains(OrderMetaHelper.OPEN_BILL_TAG))
        assertEquals("10% (-Rp5.000)", OrderMetaHelper.extractDiscountLabel(settledNote))
        assertEquals("Meja dekat jendela", OrderMetaHelper.stripTags(settledNote))

        val receipt = CloudReceiptFormatter.formatCustomerReceipt(openOrder, "Cabang Dago", PaperWidth.MM_58)
        assertTrue(receipt.contains("BELUM BAYAR"))
        assertTrue(receipt.contains("10% (-Rp5.000)"))
    }

    @Test
    fun `quick variant catalog detects spicy categories and combines unique notes`() {
        assertTrue(QuickVariantCatalog.isSpicyCategory("Bakmie"))
        assertTrue(QuickVariantCatalog.isSpicyCategory("Ramen Spesial"))
        assertFalse(QuickVariantCatalog.isSpicyCategory("Minuman"))

        val combined = QuickVariantCatalog.combineNote(
            spicyLevel = "Lv 3",
            selectedChips = linkedSetOf("Pisah kuah", "Ekstra sambal"),
            customNote = "Pisah kuah"
        )
        assertEquals("Lv 3, Pisah kuah, Ekstra sambal", combined)
    }

    @Test
    fun `kitchen timer helper classifies urgency and formats elapsed minutes`() {
        assertEquals(KitchenUrgency.NORMAL, KitchenTimerHelper.urgencyFor(0L))
        assertEquals(KitchenUrgency.NORMAL, KitchenTimerHelper.urgencyFor(4L))
        assertEquals(KitchenUrgency.WARNING, KitchenTimerHelper.urgencyFor(5L))
        assertEquals(KitchenUrgency.WARNING, KitchenTimerHelper.urgencyFor(9L))
        assertEquals(KitchenUrgency.URGENT, KitchenTimerHelper.urgencyFor(10L))

        assertEquals("< 1 mnt", KitchenTimerHelper.formatElapsed(0L))
        assertEquals("7 mnt", KitchenTimerHelper.formatElapsed(7L))
        assertEquals("1j 15m", KitchenTimerHelper.formatElapsed(75L))
    }

    @Test
    fun `sales analytics helper filters ranks top menus peak hour and exports csv`() {
        val orders = listOf(
            CloudOrder(
                id = "o1",
                orderCode = "BJ-270101-001",
                dateIso = "2027-01-01",
                timeLabel = "12:15",
                totalAmount = 45_000L,
                paidAmount = 45_000L,
                status = CloudOrderStatus.DONE.name,
                items = listOf(
                    CloudOrderLineItem("Bakmie Rawit", 2, 20_000L).toMap(),
                    CloudOrderLineItem("Es Teh", 1, 5_000L).toMap()
                ),
                note = "Tanpa \"daun\" bawang"
            ),
            CloudOrder(
                id = "o2",
                orderCode = "BJ-270101-002",
                dateIso = "2027-01-01",
                timeLabel = "12:40",
                totalAmount = 20_000L,
                paidAmount = 0L,
                status = CloudOrderStatus.PENDING.name,
                items = listOf(CloudOrderLineItem("Bakmie Rawit", 1, 20_000L).toMap()),
                note = "[BELUM BAYAR]"
            ),
            CloudOrder(
                id = "o3",
                orderCode = "BJ-270101-003",
                dateIso = "2027-01-01",
                timeLabel = "19:10",
                totalAmount = 30_000L,
                paidAmount = 30_000L,
                status = CloudOrderStatus.CANCELLED.name,
                items = listOf(CloudOrderLineItem("Menu Batal", 3, 10_000L).toMap())
            )
        )
        val filtered = SalesAnalyticsHelper.filterOrders(orders, "2027-01-01", "2027-01-01")
        assertEquals(2, filtered.size)

        val analytics = SalesAnalyticsHelper.buildAnalytics(filtered)
        assertEquals("Bakmie Rawit", analytics.topMenus.first().name)
        assertEquals(3, analytics.topMenus.first().qty)
        assertEquals(60_000L, analytics.topMenus.first().revenue)
        assertEquals("12:00", analytics.peakHourLabel)

        val swapped = SalesAnalyticsHelper.dateRangeFor(ReportPeriod.CUSTOM, "2027-01-10", "2027-01-02", "2027-01-10")
        assertEquals("2027-01-02" to "2027-01-10", swapped)

        val petty = listOf(
            CloudPettyCash(id = "p1", dateIso = "2027-01-01", timeLabel = "10:00", note = "Es batu", amount = 10_000L)
        )
        val csv = SalesAnalyticsHelper.buildCsvReport(filtered, petty, "2027-01-01", "2027-01-01", "Cabang Dago")
        assertTrue(csv.contains("PENJUALAN"))
        assertTrue(csv.contains("BELUM BAYAR"))
        assertTrue(csv.contains("KAS_KELUAR"))
        assertTrue(csv.contains("\"\"daun\"\""))
        assertTrue(csv.contains("Bersih,,55000"))
    }

    @Test
    fun `local pos backup codec round trips full store payload and rejects invalid json`() {
        val payload = LocalPosBackupPayload(
            settings = CloudStoreSettings(
                id = "store",
                outletName = "Cabang Dago",
                activeCashierName = "Sari",
                orderPrefix = "BJ",
                menuSeeded = true
            ),
            menuItems = listOf(
                CloudMenuItem(id = "m1", name = "Bakmie Katsu", category = "Bakmie", price = 22_000L, originalPrice = 20_000L)
            ),
            orders = listOf(
                CloudOrder(
                    id = "o1",
                    orderCode = "BJ-270101-001",
                    dateIso = "2027-01-01",
                    timeLabel = "13:00",
                    totalAmount = 22_000L,
                    paidAmount = 25_000L,
                    changeAmount = 3_000L,
                    items = listOf(CloudOrderLineItem("Bakmie Katsu", 1, 22_000L, "Lv 2").toMap())
                )
            ),
            pettyCash = listOf(
                CloudPettyCash(id = "p1", dateIso = "2027-01-01", timeLabel = "09:00", note = "Galon", amount = 18_000L)
            ),
            drawerReports = listOf(
                CloudDrawerReport(id = "d1", dateIso = "2027-01-01", totalCash = 500_000L, modalAmount = 100_000L, netCash = 400_000L)
            )
        )

        val json = LocalPosBackupCodec.encode(payload)
        val decoded = LocalPosBackupCodec.decode(json)
        assertEquals(4, decoded?.totalRecords)
        assertEquals("Cabang Dago", decoded?.settings?.outletName)
        assertEquals(22_000L, decoded?.menuItems?.first()?.price)
        assertEquals("Lv 2", decoded?.orders?.first()?.parsedItems()?.first()?.note)
        assertEquals("Galon", decoded?.pettyCash?.first()?.note)
        assertEquals(400_000L, decoded?.drawerReports?.first()?.netCash)

        assertNull(LocalPosBackupCodec.decode("""{"app":"OtherApp"}"""))
        assertNull(LocalPosBackupCodec.decode("{invalid"))
        assertNull(LocalPosBackupCodec.decode(""))
    }

    @Test
    fun `cloud sync status resolver distinguishes local offline syncing error and synced`() {
        val local = CloudSyncSnapshot(isCloudLinked = false)
        assertEquals(CloudSyncState.LOCAL_ONLY, CloudSyncStatusResolver.resolve(local, isOnline = true))
        assertEquals(CloudSyncState.LOCAL_ONLY, CloudSyncStatusResolver.resolve(local, isOnline = false))

        val offline = CloudSyncSnapshot(isCloudLinked = true, hasServerAck = true, isFromCache = false)
        assertEquals(CloudSyncState.OFFLINE, CloudSyncStatusResolver.resolve(offline, isOnline = false))

        val pending = CloudSyncSnapshot(isCloudLinked = true, pendingWritesCount = 2, hasServerAck = true, isFromCache = false)
        assertEquals(CloudSyncState.SYNCING, CloudSyncStatusResolver.resolve(pending, isOnline = true))

        val checking = CloudSyncSnapshot(isCloudLinked = true, isChecking = true, hasServerAck = true, isFromCache = false)
        assertEquals(CloudSyncState.SYNCING, CloudSyncStatusResolver.resolve(checking, isOnline = true))

        val cacheOnly = CloudSyncSnapshot(isCloudLinked = true, isFromCache = true, hasServerAck = false)
        assertEquals(CloudSyncState.SYNCING, CloudSyncStatusResolver.resolve(cacheOnly, isOnline = true))

        val error = CloudSyncSnapshot(isCloudLinked = true, lastError = "Timeout", hasServerAck = true, isFromCache = false)
        assertEquals(CloudSyncState.ERROR, CloudSyncStatusResolver.resolve(error, isOnline = true))

        val synced = CloudSyncSnapshot(isCloudLinked = true, pendingWritesCount = 0, isFromCache = false, hasServerAck = true)
        assertEquals(CloudSyncState.SYNCED, CloudSyncStatusResolver.resolve(synced, isOnline = true))

        assertEquals("Belum ada", CloudSyncStatusResolver.formatLastSyncedLabel(null, nowMs = 100_000L))
        assertEquals("Baru saja", CloudSyncStatusResolver.formatLastSyncedLabel(90_000L, nowMs = 100_000L))
        assertEquals("3 mnt lalu", CloudSyncStatusResolver.formatLastSyncedLabel(100_000L, nowMs = 280_000L))
    }
}


