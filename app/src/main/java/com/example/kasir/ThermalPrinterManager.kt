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

    private val asciiCharset: Charset = Charset.forName("US-ASCII")

    fun buildTestReceipt(paperWidth: PaperWidth): ByteArray {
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
        out.writeLine("JUARA PEDES")
        out.write(BOLD_OFF)
        out.writeLine(divider)

        out.write(ALIGN_LEFT)
        out.writeLine("Tes Cetak Thermal Berhasil!")
        out.writeLine("Ukuran Kertas : ${paperWidth.mm} mm")
        out.writeLine("Lebar Karakter: $cols kolom")
        out.writeLine("Waktu         : $timestamp")
        out.writeLine(divider)
        out.write(ALIGN_CENTER)
        out.writeLine("Terima kasih telah menggunakan")
        out.writeLine("Judes Kasir")
        out.write(FEED_AND_CUT)
        return out.toByteArray()
    }

    fun buildTextReceipt(rawText: String, paperWidth: PaperWidth): ByteArray {
        val cols = paperWidth.charsPerLine
        val cleaned = sanitizeToPrintableAscii(rawText)
        val out = ByteArrayOutputStream()
        out.write(INIT)
        out.write(ALIGN_LEFT)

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

        out.write(FEED_AND_CUT)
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
        bandHeight: Int = 256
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

        out.write(FEED_AND_CUT)
        return out.toByteArray()
    }

    fun encodeBitmap(bitmap: android.graphics.Bitmap, threshold: Int = 185): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return encodeMonochrome(width, height, isBlack = { x, y ->
            val argb = pixels[y * width + x]
            val a = (argb ushr 24) and 0xFF
            if (a < 128) {
                false
            } else {
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                val luminance = (r * 299 + g * 587 + b * 114) / 1000
                luminance < threshold
            }
        })
    }
}

class ThermalPrinterManager(private val context: Context) {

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

            var socket: android.bluetooth.BluetoothSocket? = null
            try {
                try {
                    adapter.cancelDiscovery()
                } catch (_: SecurityException) {
                }
                val device = adapter.getRemoteDevice(address)
                socket = connectWithFallbacks(device)
                socket.outputStream.use { stream ->
                    var offset = 0
                    while (offset < bytes.size) {
                        val chunkEnd = minOf(offset + CHUNK_SIZE_BYTES, bytes.size)
                        stream.write(bytes, offset, chunkEnd - offset)
                        stream.flush()
                        offset = chunkEnd
                        if (offset < bytes.size) {
                            Thread.sleep(CHUNK_DELAY_MS)
                        }
                    }
                    // Brief pause so slower thermal buffers finish draining before socket close
                    Thread.sleep(TAIL_DELAY_MS)
                }
                Result.success(Unit)
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() }
                    ?: "Pastikan printer menyala, dekat, dan sudah di-pair di Bluetooth HP"
                Result.failure(IllegalStateException(msg, e))
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }

    @SuppressLint("MissingPermission")
    private fun connectWithFallbacks(device: android.bluetooth.BluetoothDevice): android.bluetooth.BluetoothSocket {
        val attempts: List<() -> android.bluetooth.BluetoothSocket> = listOf(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            {
                val method = device.javaClass.getMethod(
                    "createRfcommSocket",
                    Int::class.javaPrimitiveType
                )
                method.invoke(device, 1) as android.bluetooth.BluetoothSocket
            }
        )
        var lastError: Exception? = null
        for (factory in attempts) {
            var candidate: android.bluetooth.BluetoothSocket? = null
            try {
                candidate = factory()
                candidate.connect()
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
        const val CHUNK_DELAY_MS = 12L
        const val TAIL_DELAY_MS = 280L
    }
}
