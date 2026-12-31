package com.example.kasir

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UsbPrinterManager(private val context: Context) {

    private val usbManager: UsbManager? by lazy {
        context.getSystemService(Context.USB_SERVICE) as? UsbManager
    }

    fun listUsbPrinters(): List<UsbPrinterInfo> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values
            .filter { hasBulkOutEndpoint(it) }
            .map { device ->
                val isPrinterClass = (0 until device.interfaceCount).any {
                    device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_PRINTER
                }
                val label = device.productName?.takeIf { it.isNotBlank() }
                    ?: if (isPrinterClass) "Printer Thermal USB" else "Perangkat USB ${device.vendorId}:${device.productId}"
                UsbPrinterInfo(
                    deviceName = device.deviceName,
                    displayName = label,
                    vendorId = device.vendorId,
                    productId = device.productId,
                    hasPermission = manager.hasPermission(device)
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }

    fun requestPermission(deviceName: String): Boolean {
        val manager = usbManager ?: return false
        val device = manager.deviceList[deviceName] ?: return false
        if (manager.hasPermission(device)) return true
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = PendingIntent.getBroadcast(
            context,
            device.deviceId,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        manager.requestPermission(device, intent)
        return false
    }

    suspend fun sendBytes(deviceName: String, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            val manager = usbManager
                ?: return@withContext Result.failure(IllegalStateException("USB host tidak tersedia di perangkat ini"))
            val device = manager.deviceList[deviceName]
                ?: return@withContext Result.failure(IllegalStateException("Printer USB tidak terhubung. Cek kabel OTG."))
            if (!manager.hasPermission(device)) {
                requestPermission(deviceName)
                return@withContext Result.failure(IllegalStateException("Setujui izin akses printer USB lalu coba lagi"))
            }

            val target = findBulkOutTarget(device)
                ?: return@withContext Result.failure(IllegalStateException("Endpoint cetak USB tidak ditemukan"))

            val connection = manager.openDevice(device)
                ?: return@withContext Result.failure(IllegalStateException("Gagal membuka koneksi printer USB"))

            try {
                if (!connection.claimInterface(target.first, true)) {
                    return@withContext Result.failure(IllegalStateException("Gagal mengambil akses interface USB"))
                }
                var offset = 0
                while (offset < bytes.size) {
                    val chunkSize = minOf(MAX_USB_CHUNK, bytes.size - offset)
                    val chunk = bytes.copyOfRange(offset, offset + chunkSize)
                    val transferred = connection.bulkTransfer(target.second, chunk, chunk.size, TRANSFER_TIMEOUT_MS)
                    if (transferred < 0) {
                        return@withContext Result.failure(IllegalStateException("Pengiriman data ke printer USB gagal"))
                    }
                    offset += chunkSize
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.message ?: "Gagal mencetak via USB", e))
            } finally {
                try {
                    connection.releaseInterface(target.first)
                } catch (_: Exception) {
                }
                try {
                    connection.close()
                } catch (_: Exception) {
                }
            }
        }

    private fun hasBulkOutEndpoint(device: UsbDevice): Boolean = findBulkOutTarget(device) != null

    private fun findBulkOutTarget(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        var fallback: Pair<UsbInterface, UsbEndpoint>? = null
        for (i in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(i)
            for (j in 0 until usbInterface.endpointCount) {
                val ep = usbInterface.getEndpoint(j)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT
                ) {
                    if (usbInterface.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                        return usbInterface to ep
                    }
                    if (fallback == null) {
                        fallback = usbInterface to ep
                    }
                }
            }
        }
        return fallback
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.example.kasir.USB_PERMISSION"
        private const val MAX_USB_CHUNK = 16_384
        private const val TRANSFER_TIMEOUT_MS = 5_000
    }
}
