package com.example.kasir

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class PaperWidth(val mm: Int, val charsPerLine: Int) {
    MM_58(58, 32),
    MM_80(80, 48);

    companion object {
        fun fromMm(mm: Int): PaperWidth = entries.firstOrNull { it.mm == mm } ?: MM_58
    }
}

enum class PrinterConnectionMode {
    BLUETOOTH,
    USB;

    companion object {
        fun fromName(name: String?): PrinterConnectionMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BLUETOOTH
    }
}

enum class PrintDarkness(val threshold: Int, val boldText: Boolean) {
    LIGHT(threshold = 145, boldText = false),
    NORMAL(threshold = 185, boldText = false),
    BOLD(threshold = 220, boldText = true);

    companion object {
        fun fromName(name: String?): PrintDarkness =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

data class PairedPrinter(
    val name: String,
    val address: String
)

data class UsbPrinterInfo(
    val deviceName: String,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean
)

sealed interface BluetoothLoadStatus {
    data object Ready : BluetoothLoadStatus
    data object PermissionRequired : BluetoothLoadStatus
    data object BluetoothDisabled : BluetoothLoadStatus
    data object Unsupported : BluetoothLoadStatus
}

object EscPosFormatter {
    private val INIT = byteArrayOf(0x1B, 0x40)
    private val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val DOUBLE_ON = byteArrayOf(0x1D, 0x21, 0x11)
    private val DOUBLE_OFF = byteArrayOf(0x1D, 0x21, 0x00)
    private val FEED_AND_CUT = byteArrayOf(0x1B, 0x64, 0x04, 0x1D, 0x56, 0x42, 0x00)

    private fun feedAndCut(feedLines: Int): ByteArray =
        byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 8).toByte(), 0x1D, 0x56, 0x42, 0x00)

    private val asciiCharset: Charset = Charset.forName("US-ASCII")

    fun buildTestReceipt(
        paperWidth: PaperWidth,
        outletName: String = "",
        darkness: PrintDarkness = PrintDarkness.NORMAL,
        feedLines: Int = 4
    ): ByteArray {
        val cols = paperWidth.charsPerLine
        val divider = "-".repeat(cols)
        val timestamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID"))
            .format(Date())

        val out = ByteArrayOutputStream()
        out.write(INIT)
        out.write(ALIGN_CENTER)
        out.write(BOLD_ON)
        out.write(DOUBLE_ON)
        out.writeLine("BAKMIE JUDES")
        out.write(DOUBLE_OFF)
        if (outletName.isNotBlank()) {
            out.writeLine(sanitizeToPrintableAscii(outletName.trim()))
        }
        out.writeLine("JUARA PEDES")
        if (!darkness.boldText) {
            out.write(BOLD_OFF)
        }
        out.writeLine(divider)

        out.write(ALIGN_LEFT)
        out.writeLine("Tes Cetak Thermal Berhasil!")
        out.writeLine("Ukuran Kertas : ${paperWidth.mm} mm")
        out.writeLine("Lebar Karakter: $cols kolom")
        out.writeLine("Kepekatan     : ${darkness.name}")
        out.writeLine("Waktu         : $timestamp")
        out.writeLine(divider)
        out.write(ALIGN_CENTER)
        out.writeLine("Terima kasih telah menggunakan")
        out.writeLine("Judes Kasir")
        out.write(feedAndCut(feedLines))
        return out.toByteArray()
    }

    fun buildTextReceipt(
        rawText: String,
        paperWidth: PaperWidth,
        darkness: PrintDarkness = PrintDarkness.NORMAL,
        feedLines: Int = 4
    ): ByteArray {
        val cols = paperWidth.charsPerLine
        val cleaned = sanitizeToPrintableAscii(rawText)
        val out = ByteArrayOutputStream()
        out.write(INIT)
        out.write(ALIGN_LEFT)
        out.write(if (darkness.boldText) BOLD_ON else BOLD_OFF)

        cleaned.lines().forEach { line ->
            val trimmed = line.trimEnd()
            if (trimmed.isEmpty()) {
                out.writeLine("")
            } else {
                wrapLine(trimmed, cols).forEach { wrapped ->
                    out.writeLine(wrapped)
                }
            }
        }

        out.write(BOLD_OFF)
        out.write(feedAndCut(feedLines))
        return out.toByteArray()
    }

    private fun wrapLine(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxChars) {
            val breakIdx = remaining.lastIndexOf(' ', maxChars)
            if (breakIdx > 0) {
                result.add(remaining.substring(0, breakIdx))
                remaining = remaining.substring(breakIdx + 1).trimStart()
            } else {
                result.add(remaining.substring(0, maxChars))
                remaining = remaining.substring(maxChars)
            }
        }
        if (remaining.isNotEmpty()) {
            result.add(remaining)
        }
        return result
    }

    private fun sanitizeToPrintableAscii(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '\n' || ch == '\t' -> sb.append(ch)
                ch == '\r' -> Unit
                ch.code in 0x20..0x7E -> sb.append(ch)
                ch == '\u2022' || ch == '\u00B7' -> sb.append('-')
                ch == '\u2013' || ch == '\u2014' -> sb.append('-')
                ch == '\u2018' || ch == '\u2019' -> sb.append('\'')
                ch == '\u201C' || ch == '\u201D' -> sb.append('"')
                ch == '\u00A0' -> sb.append(' ')
                else -> Unit
            }
        }
        return sb.toString()
    }

    private fun ByteArrayOutputStream.writeLine(text: String) {
        write(text.toByteArray(asciiCharset))
        write(0x0A)
    }
}

object EscPosRasterEncoder {
    private val INIT = byteArrayOf(0x1B, 0x40)
    private val ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val FEED_AND_CUT = byteArrayOf(0x1B, 0x64, 0x04, 0x1D, 0x56, 0x42, 0x00)

    /**
     * Converts a 1-bit monochrome bitmap width/height + luminance array (0 = black, 255 = white)
     * into ESC/POS GS v 0 raster graphics bands so web HTML receipts print pixel-identically.
     */
    fun encodeMonochrome(
        widthPx: Int,
        heightPx: Int,
        isBlack: (x: Int, y: Int) -> Boolean,
        bandHeight: Int = 256,
        feedLines: Int = 4
    ): ByteArray {
        val safeWidth = widthPx.coerceAtLeast(8)
        val widthBytes = (safeWidth + 7) / 8
        val out = ByteArrayOutputStream()
        out.write(INIT)
        out.write(ALIGN_CENTER)

        var yStart = 0
        while (yStart < heightPx) {
            val sliceHeight = minOf(bandHeight, heightPx - yStart)
            // GS v 0 m xL xH yL yH
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (sliceHeight and 0xFF).toByte(),
                    ((sliceHeight shr 8) and 0xFF).toByte()
                )
            )
            for (y in yStart until (yStart + sliceHeight)) {
                for (bx in 0 until widthBytes) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = bx * 8 + bit
                        if (x < safeWidth && isBlack(x, y)) {
                            b = b or (1 shl (7 - bit))
                        }
                    }
                    out.write(b)
                }
            }
            yStart += sliceHeight
        }

        out.write(
            byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 8).toByte(), 0x1D, 0x56, 0x42, 0x00)
        )
        return out.toByteArray()
    }

    /**
     * Trims leading/trailing empty white rows and replaces long internal blank gaps
     * with compact ESC J (feed n dots) commands so thermal receipts print much faster
     * over Bluetooth SPP without wasting bandwidth on empty white paper.
     */
    fun encodeTrimmedMonochrome(
        widthPx: Int,
        heightPx: Int,
        isBlack: (x: Int, y: Int) -> Boolean,
        bandHeight: Int = 256,
        feedLines: Int = 4,
        blankRunSkipThreshold: Int = 24
    ): ByteArray {
        val safeWidth = widthPx.coerceAtLeast(8)
        val widthBytes = (safeWidth + 7) / 8

        var firstBlackRow = -1
        var lastBlackRow = -1
        val rowBytes = Array(heightPx) { y ->
            val buf = ByteArray(widthBytes)
            var hasInk = false
            for (bx in 0 until widthBytes) {
                var b = 0
                for (bit in 0 until 8) {
                    val x = bx * 8 + bit
                    if (x < safeWidth && isBlack(x, y)) {
                        b = b or (1 shl (7 - bit))
                    }
                }
                if (b != 0) hasInk = true
                buf[bx] = b.toByte()
            }
            if (hasInk) {
                if (firstBlackRow == -1) firstBlackRow = y
                lastBlackRow = y
            }
            buf
        }

        val out = ByteArrayOutputStream()
        out.write(INIT)
        out.write(ALIGN_CENTER)

        if (firstBlackRow == -1) {
            out.write(byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 8).toByte(), 0x1D, 0x56, 0x42, 0x00))
            return out.toByteArray()
        }

        var y = firstBlackRow
        val endY = lastBlackRow + 1
        while (y < endY) {
            // Skip long pure-white horizontal gaps with compact ESC J dot feeds
            var blankCount = 0
            while (y + blankCount < endY && rowBytes[y + blankCount].all { it == 0.toByte() }) {
                blankCount++
            }
            if (blankCount >= blankRunSkipThreshold) {
                var remaining = blankCount
                while (remaining > 0) {
                    val step = minOf(255, remaining)
                    out.write(byteArrayOf(0x1B, 0x4A, step.toByte()))
                    remaining -= step
                }
                y += blankCount
                continue
            }

            // Emit a contiguous raster slice stopping before the next long blank run or bandHeight
            val sliceStart = y
            var cursor = y
            var consecutiveBlank = 0
            while (cursor < endY && (cursor - sliceStart) < bandHeight) {
                if (rowBytes[cursor].all { it == 0.toByte() }) {
                    consecutiveBlank++
                    if (consecutiveBlank >= blankRunSkipThreshold) {
                        cursor -= (consecutiveBlank - 1)
                        break
                    }
                } else {
                    consecutiveBlank = 0
                }
                cursor++
            }
            val sliceHeight = (cursor - sliceStart).coerceAtLeast(1)
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (sliceHeight and 0xFF).toByte(),
                    ((sliceHeight shr 8) and 0xFF).toByte()
                )
            )
            for (rowIdx in sliceStart until (sliceStart + sliceHeight)) {
                out.write(rowBytes[rowIdx])
            }
            y = sliceStart + sliceHeight
        }

        out.write(
            byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 8).toByte(), 0x1D, 0x56, 0x42, 0x00)
        )
        return out.toByteArray()
    }

    /**
     * Fast direct primitive-loop bitmap encoder (no per-pixel boxed lambda overhead)
     * that trims top/bottom white margins and replaces long blank gaps with ESC J feeds.
     */
    fun encodeBitmap(
        bitmap: android.graphics.Bitmap,
        threshold: Int = 185,
        feedLines: Int = 4,
        bandHeight: Int = 256,
        blankRunSkipThreshold: Int = 16
    ): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val safeWidth = width.coerceAtLeast(8)
        val widthBytes = (safeWidth + 7) / 8
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var firstBlackRow = -1
        var lastBlackRow = -1
        val rowBytes = Array(height) { ByteArray(widthBytes) }
        val thresholdScaled = threshold * 1000

        for (y in 0 until height) {
            val rowOffset = y * width
            val buf = rowBytes[y]
            var hasInk = false
            for (bx in 0 until widthBytes) {
                var packed = 0
                val baseX = bx * 8
                for (bit in 0 until 8) {
                    val x = baseX + bit
                    if (x < width) {
                        val argb = pixels[rowOffset + x]
                        val a = (argb ushr 24) and 0xFF
                        if (a >= 128) {
                            val r = (argb ushr 16) and 0xFF
                            val g = (argb ushr 8) and 0xFF
                            val b = argb and 0xFF
                            if (r * 299 + g * 587 + b * 114 < thresholdScaled) {
                                packed = packed or (1 shl (7 - bit))
                            }
                        }
                    }
                }
                if (packed != 0) hasInk = true
                buf[bx] = packed.toByte()
            }
            if (hasInk) {
                if (firstBlackRow == -1) firstBlackRow = y
                lastBlackRow = y
            }
        }

        val out = ByteArrayOutputStream(minOf(height * widthBytes, 32 * 1024).coerceAtLeast(64))
        out.write(INIT)
        out.write(ALIGN_CENTER)

        if (firstBlackRow == -1) {
            out.write(byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 8).toByte(), 0x1D, 0x56, 0x42, 0x00))
            return out.toByteArray()
        }

        fun isRowBlank(row: ByteArray): Boolean {
            for (i in row.indices) {
                if (row[i] != 0.toByte()) return false
            }
            return true
        }

        var y = firstBlackRow
        val endY = lastBlackRow + 1
        while (y < endY) {
            var blankCount = 0
            while (y + blankCount < endY && isRowBlank(rowBytes[y + blankCount])) {
                blankCount++
            }
            if (blankCount >= blankRunSkipThreshold) {
                var remaining = blankCount
                while (remaining > 0) {
                    val step = minOf(255, remaining)
                    out.write(byteArrayOf(0x1B, 0x4A, step.toByte()))
                    remaining -= step
                }
                y += blankCount
                continue
            }

            val sliceStart = y
            var cursor = y
            var consecutiveBlank = 0
            while (cursor < endY && (cursor - sliceStart) < bandHeight) {
                if (isRowBlank(rowBytes[cursor])) {
                    consecutiveBlank++
                    if (consecutiveBlank >= blankRunSkipThreshold) {
                        cursor -= (consecutiveBlank - 1)
                        break
                    }
                } else {
                    consecutiveBlank = 0
                }
                cursor++
            }
            val sliceHeight = (cursor - sliceStart).coerceAtLeast(1)
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (sliceHeight and 0xFF).toByte(),
                    ((sliceHeight shr 8) and 0xFF).toByte()
                )
            )
            for (rowIdx in sliceStart until (sliceStart + sliceHeight)) {
                out.write(rowBytes[rowIdx])
            }
            y = sliceStart + sliceHeight
        }

        out.write(
            byteArrayOf(0x1B, 0x64, feedLines.coerceIn(1, 8).toByte(), 0x1D, 0x56, 0x42, 0x00)
        )
        return out.toByteArray()
    }
}

object EscPosCompletionDetector {
    /**
     * Detects ESC/POS paper-cut commands so buffered raw Web Bluetooth chunks
     * can flush immediately to the printer without waiting for debounce timeouts.
     */
    fun containsCutCommand(bytes: ByteArray): Boolean {
        for (i in 0 until bytes.size - 1) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = bytes[i + 1].toInt() and 0xFF
            if (b0 == 0x1D && b1 == 0x56) return true // GS V
            if (b0 == 0x1B && (b1 == 0x69 || b1 == 0x6D)) return true // ESC i / ESC m
        }
        return false
    }
}

object BluetoothErrorFormatter {
    fun toFriendlyMessage(rawMessage: String?): String {
        val lower = rawMessage.orEmpty().lowercase(Locale.ROOT)
        return when {
            lower.contains("read failed") ||
                lower.contains("socket might closed") ||
                lower.contains("read ret: -1") ||
                lower.contains("broken pipe") ||
                lower.contains("timeout") ->
                "Koneksi printer terputus atau sibuk. Pastikan printer menyala & dekat, lalu ketuk Coba Lagi."
            lower.contains("izin bluetooth") || lower.contains("permission") ->
                "Izin Bluetooth belum diberikan. Izinkan akses Bluetooth lalu coba lagi."
            lower.contains("belum aktif") || lower.contains("disabled") ->
                "Bluetooth HP sedang mati. Aktifkan Bluetooth terlebih dahulu."
            lower.isBlank() ->
                "Pastikan printer menyala, dekat, dan sudah tersanding di Bluetooth HP."
            else -> rawMessage!!.trim()
        }
    }
}

class ThermalPrinterManager(private val context: Context) {

    private enum class ConnectStrategy {
        INSECURE_SPP,
        REFLECTION_CH1,
        SECURE_SPP
    }

    private val socketLock = Any()
    private var activeSocket: android.bluetooth.BluetoothSocket? = null
    private var activeAddress: String? = null
    private val preferredStrategyByAddress = java.util.concurrent.ConcurrentHashMap<String, ConnectStrategy>()

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun loadPairedPrinters(): Pair<BluetoothLoadStatus, List<PairedPrinter>> {
        val adapter = bluetoothAdapter ?: return BluetoothLoadStatus.Unsupported to emptyList()
        if (!hasConnectPermission()) {
            return BluetoothLoadStatus.PermissionRequired to emptyList()
        }
        if (!adapter.isEnabled) {
            return BluetoothLoadStatus.BluetoothDisabled to emptyList()
        }
        val printers = try {
            adapter.bondedDevices.orEmpty()
                .map { device ->
                    PairedPrinter(
                        name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                        address = device.address
                    )
                }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
        } catch (_: SecurityException) {
            return BluetoothLoadStatus.PermissionRequired to emptyList()
        }
        return BluetoothLoadStatus.Ready to printers
    }

    fun isBluetoothAvailable(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        return try {
            hasConnectPermission() && adapter.isEnabled
        } catch (_: SecurityException) {
            false
        }
    }

    fun closeActiveSocket() {
        synchronized(socketLock) {
            closeActiveSocketLocked()
        }
    }

    private fun closeActiveSocketLocked() {
        try {
            activeSocket?.close()
        } catch (_: Exception) {
        }
        activeSocket = null
        activeAddress = null
    }

    @SuppressLint("MissingPermission")
    suspend fun testConnection(address: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val adapter = bluetoothAdapter
                ?: return@withContext Result.failure(IllegalStateException("Bluetooth tidak tersedia"))
            if (!hasConnectPermission()) {
                return@withContext Result.failure(SecurityException("Izin Bluetooth belum diberikan"))
            }
            if (!adapter.isEnabled) {
                return@withContext Result.failure(IllegalStateException("Bluetooth belum aktif"))
            }

            synchronized(socketLock) {
                try {
                    try {
                        adapter.cancelDiscovery()
                    } catch (_: SecurityException) {
                    }
                    ensureConnectedSocketLocked(adapter, address)
                    Result.success(Unit)
                } catch (e: Exception) {
                    closeActiveSocketLocked()
                    Result.failure(
                        IllegalStateException(
                            BluetoothErrorFormatter.toFriendlyMessage(e.message),
                            e
                        )
                    )
                }
            }
        }

    @SuppressLint("MissingPermission")
    suspend fun sendBytes(address: String, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            val adapter = bluetoothAdapter
                ?: return@withContext Result.failure(IllegalStateException("Bluetooth tidak tersedia"))
            if (!hasConnectPermission()) {
                return@withContext Result.failure(SecurityException("Izin Bluetooth belum diberikan"))
            }
            if (!adapter.isEnabled) {
                return@withContext Result.failure(IllegalStateException("Bluetooth belum aktif"))
            }

            synchronized(socketLock) {
                try {
                    adapter.cancelDiscovery()
                } catch (_: SecurityException) {
                }

                // Attempt #1 reuses the kept-alive socket; on stale pipe, reconnect once automatically
                var lastError: Exception? = null
                for (attempt in 0..1) {
                    try {
                        val socket = ensureConnectedSocketLocked(adapter, address)
                        val stream = socket.outputStream
                        var offset = 0
                        while (offset < bytes.size) {
                            val chunkEnd = minOf(offset + CHUNK_SIZE_BYTES, bytes.size)
                            stream.write(bytes, offset, chunkEnd - offset)
                            offset = chunkEnd
                            if (offset < bytes.size) {
                                Thread.sleep(CHUNK_DELAY_MS)
                            }
                        }
                        stream.flush()
                        // Brief tail pause without closing socket so consecutive prints start instantly
                        Thread.sleep(TAIL_DELAY_MS)
                        return@withContext Result.success(Unit)
                    } catch (e: Exception) {
                        lastError = e
                        closeActiveSocketLocked()
                        if (attempt == 0) {
                            try {
                                Thread.sleep(RECONNECT_DELAY_MS)
                            } catch (_: InterruptedException) {
                            }
                        }
                    }
                }
                Result.failure(
                    IllegalStateException(
                        BluetoothErrorFormatter.toFriendlyMessage(lastError?.message),
                        lastError
                    )
                )
            }
        }

    @SuppressLint("MissingPermission")
    private fun ensureConnectedSocketLocked(
        adapter: BluetoothAdapter,
        address: String
    ): android.bluetooth.BluetoothSocket {
        val current = activeSocket
        if (current != null && activeAddress.equals(address, ignoreCase = true) && current.isConnected) {
            return current
        }
        closeActiveSocketLocked()
        val device = adapter.getRemoteDevice(address)
        val connected = connectWithFallbacks(device, address)
        activeSocket = connected
        activeAddress = address
        return connected
    }

    @SuppressLint("MissingPermission")
    private fun connectWithFallbacks(
        device: android.bluetooth.BluetoothDevice,
        address: String
    ): android.bluetooth.BluetoothSocket {
        val key = address.uppercase(Locale.ROOT)
        // Prefer INSECURE_SPP first because most 58mm/80mm thermal printers reject/stall SECURE_SPP
        val defaultOrder = listOf(
            ConnectStrategy.INSECURE_SPP,
            ConnectStrategy.REFLECTION_CH1,
            ConnectStrategy.SECURE_SPP
        )
        val preferred = preferredStrategyByAddress[key]
        val orderedStrategies = if (preferred != null) {
            listOf(preferred) + defaultOrder.filter { it != preferred }
        } else {
            defaultOrder
        }

        var lastError: Exception? = null
        for (strategy in orderedStrategies) {
            var candidate: android.bluetooth.BluetoothSocket? = null
            try {
                candidate = when (strategy) {
                    ConnectStrategy.INSECURE_SPP ->
                        device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                    ConnectStrategy.SECURE_SPP ->
                        device.createRfcommSocketToServiceRecord(SPP_UUID)
                    ConnectStrategy.REFLECTION_CH1 -> {
                        val method = device.javaClass.getMethod(
                            "createRfcommSocket",
                            Int::class.javaPrimitiveType
                        )
                        method.invoke(device, 1) as android.bluetooth.BluetoothSocket
                    }
                }
                candidate.connect()
                preferredStrategyByAddress[key] = strategy
                return candidate
            } catch (e: Exception) {
                lastError = e
                try {
                    candidate?.close()
                } catch (_: Exception) {
                }
            }
        }
        throw lastError ?: IllegalStateException("Gagal tersambung ke printer Bluetooth")
    }

    private companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val CHUNK_SIZE_BYTES = 1024
        const val CHUNK_DELAY_MS = 1L
        const val TAIL_DELAY_MS = 15L
        const val RECONNECT_DELAY_MS = 180L
    }
}
