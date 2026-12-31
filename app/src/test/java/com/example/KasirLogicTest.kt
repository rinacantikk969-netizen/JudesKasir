package com.example

import com.example.kasir.BatteryStatus
import com.example.kasir.CashDrawerReconciler
import com.example.kasir.ChangeBreakdownHelper
import com.example.kasir.ChecklistStorageCodec
import com.example.kasir.ChecklistTask
import com.example.kasir.DrawerHistoryCodec
import com.example.kasir.DrawerHistoryEntry
import com.example.kasir.EscPosFormatter
import com.example.kasir.EscPosRasterEncoder
import com.example.kasir.KasirConfig
import com.example.kasir.KasirPrinterBridgeScript
import com.example.kasir.KasirShortcut
import com.example.kasir.CashierListCodec
import com.example.kasir.PaperWidth
import com.example.kasir.PettyCashCodec
import com.example.kasir.PettyCashEntry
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
import com.example.kasir.WeeklyRecapBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
}
