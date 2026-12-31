package com.example.kasir

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Locale

enum class SignalStrength {
    STRONG,
    MEDIUM,
    WEAK,
    UNKNOWN
}

data class DiscoveredPrinter(
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isLikelyPrinter: Boolean = false,
    val isBonded: Boolean = false,
    val isBonding: Boolean = false
)

enum class BondResult {
    ALREADY_BONDED,
    BONDING_STARTED,
    FAILED
}

sealed interface BluetoothScanEvent {
    data object Started : BluetoothScanEvent
    data object Finished : BluetoothScanEvent
    data class DeviceFound(val device: DiscoveredPrinter) : BluetoothScanEvent
    data class BondChanged(
        val address: String,
        val name: String,
        val bonded: Boolean,
        val bonding: Boolean
    ) : BluetoothScanEvent
}

/**
 * Pure helper for classifying, deduplicating, and sorting nearby Bluetooth devices
 * so thermal printers float cleanly to the top of the cashier picker.
 */
object BluetoothPrinterScorer {
    private val PRINTER_KEYWORDS = listOf(
        "printer", "thermal", "struk", "receipt", "pos", "rpp", "mpt", "mtp",
        "eppos", "panda", "xprinter", "xp-", "xp_", "iware", "vsc", "zywell",
        "hprt", "goojprt", "gprinter", "rongta", "bixolon", "epson", "star",
        "sunmi", "kassen", "zjiang", "zj-", "cashino", "caysn", "sprt",
        "innerprinter", "bluebamboo", "niimbot", "phomemo", "peripage",
        "pt-", "bt-58", "bt-80", "58mm", "80mm", "escpos", "mini-pr"
    )

    fun isLikelyThermalPrinter(name: String?, majorDeviceClass: Int?): Boolean {
        if (majorDeviceClass == BluetoothClass.Device.Major.IMAGING) return true
        val lower = name?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return false
        return PRINTER_KEYWORDS.any { lower.contains(it) }
    }

    fun classifySignal(rssi: Int?): SignalStrength = when {
        rssi == null -> SignalStrength.UNKNOWN
        rssi >= -65 -> SignalStrength.STRONG
        rssi >= -80 -> SignalStrength.MEDIUM
        else -> SignalStrength.WEAK
    }

    fun mergeAndSort(
        existing: List<DiscoveredPrinter>,
        incoming: DiscoveredPrinter
    ): List<DiscoveredPrinter> {
        val key = incoming.address.uppercase(Locale.ROOT)
        val byAddress = LinkedHashMap<String, DiscoveredPrinter>()
        existing.forEach { byAddress[it.address.uppercase(Locale.ROOT)] = it }

        val prev = byAddress[key]
        val merged = if (prev == null) {
            incoming.copy(address = key)
        } else {
            val betterName = when {
                incoming.name.isNotBlank() && !incoming.name.equals(key, ignoreCase = true) -> incoming.name
                prev.name.isNotBlank() -> prev.name
                else -> key
            }
            DiscoveredPrinter(
                name = betterName,
                address = key,
                rssi = incoming.rssi ?: prev.rssi,
                isLikelyPrinter = incoming.isLikelyPrinter || prev.isLikelyPrinter,
                isBonded = incoming.isBonded || prev.isBonded,
                isBonding = incoming.isBonding
            )
        }
        byAddress[key] = merged
        return sortDevices(byAddress.values.toList())
    }

    fun sortDevices(devices: List<DiscoveredPrinter>): List<DiscoveredPrinter> {
        return devices.sortedWith(
            compareByDescending<DiscoveredPrinter> { it.isLikelyPrinter }
                .thenByDescending { it.isBonded }
                .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }
}

class BluetoothPrinterScanner(private val context: Context) {

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter
    }

    private var activeReceiver: BroadcastReceiver? = null
    private var isRegistered = false

    fun requiredScanPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasScanPermissions(): Boolean {
        return requiredScanPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isAdapterReady(): BluetoothLoadStatus {
        val adapter = bluetoothAdapter ?: return BluetoothLoadStatus.Unsupported
        if (!hasScanPermissions()) return BluetoothLoadStatus.PermissionRequired
        if (!adapter.isEnabled) return BluetoothLoadStatus.BluetoothDisabled
        return BluetoothLoadStatus.Ready
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(onEvent: (BluetoothScanEvent) -> Unit): Boolean {
        val adapter = bluetoothAdapter ?: return false
        if (!hasScanPermissions() || !adapter.isEnabled) return false

        registerReceiverIfNeeded(onEvent)
        return try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            val started = adapter.startDiscovery()
            if (started) {
                onEvent(BluetoothScanEvent.Started)
            }
            started
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun cancelDiscoveryOnly() {
        val adapter = bluetoothAdapter ?: return
        if (!hasScanPermissions()) return
        try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    fun stopAndRelease() {
        cancelDiscoveryOnly()
        unregisterReceiverSafely()
    }

    @SuppressLint("MissingPermission")
    fun pairDevice(address: String, onEvent: (BluetoothScanEvent) -> Unit): BondResult {
        val adapter = bluetoothAdapter ?: return BondResult.FAILED
        if (!hasScanPermissions() || !adapter.isEnabled) return BondResult.FAILED

        return try {
            cancelDiscoveryOnly()
            registerReceiverIfNeeded(onEvent)
            val device = adapter.getRemoteDevice(address.uppercase(Locale.ROOT))
            when (device.bondState) {
                BluetoothDevice.BOND_BONDED -> BondResult.ALREADY_BONDED
                BluetoothDevice.BOND_BONDING -> BondResult.BONDING_STARTED
                else -> {
                    val initiated = device.createBond()
                    if (initiated) BondResult.BONDING_STARTED else BondResult.FAILED
                }
            }
        } catch (_: Exception) {
            BondResult.FAILED
        }
    }

    private fun registerReceiverIfNeeded(onEvent: (BluetoothScanEvent) -> Unit) {
        if (isRegistered) return
        val receiver = object : BroadcastReceiver() {
            @SuppressLint("MissingPermission")
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                when (action) {
                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                        onEvent(BluetoothScanEvent.Started)
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        onEvent(BluetoothScanEvent.Finished)
                    }
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = intent.extractBluetoothDevice() ?: return
                        val rssiRaw = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        val rssi = rssiRaw.takeIf { it != Short.MIN_VALUE }?.toInt()
                        val address = try {
                            device.address
                        } catch (_: SecurityException) {
                            return
                        } ?: return
                        val rawName = try {
                            device.name
                        } catch (_: SecurityException) {
                            null
                        }
                        val majorClass = try {
                            device.bluetoothClass?.majorDeviceClass
                        } catch (_: SecurityException) {
                            null
                        }
                        val bondState = try {
                            device.bondState
                        } catch (_: SecurityException) {
                            BluetoothDevice.BOND_NONE
                        }
                        val displayName = rawName?.takeIf { it.isNotBlank() } ?: address
                        onEvent(
                            BluetoothScanEvent.DeviceFound(
                                DiscoveredPrinter(
                                    name = displayName,
                                    address = address.uppercase(Locale.ROOT),
                                    rssi = rssi,
                                    isLikelyPrinter = BluetoothPrinterScorer.isLikelyThermalPrinter(
                                        name = rawName,
                                        majorDeviceClass = majorClass
                                    ),
                                    isBonded = bondState == BluetoothDevice.BOND_BONDED,
                                    isBonding = bondState == BluetoothDevice.BOND_BONDING
                                )
                            )
                        )
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val device = intent.extractBluetoothDevice() ?: return
                        val newState = intent.getIntExtra(
                            BluetoothDevice.EXTRA_BOND_STATE,
                            BluetoothDevice.BOND_NONE
                        )
                        val address = try {
                            device.address
                        } catch (_: SecurityException) {
                            return
                        } ?: return
                        val name = try {
                            device.name?.takeIf { it.isNotBlank() } ?: address
                        } catch (_: SecurityException) {
                            address
                        }
                        onEvent(
                            BluetoothScanEvent.BondChanged(
                                address = address.uppercase(Locale.ROOT),
                                name = name,
                                bonded = newState == BluetoothDevice.BOND_BONDED,
                                bonding = newState == BluetoothDevice.BOND_BONDING
                            )
                        )
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        activeReceiver = receiver
        isRegistered = true
    }

    private fun unregisterReceiverSafely() {
        val receiver = activeReceiver ?: return
        try {
            context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
        }
        activeReceiver = null
        isRegistered = false
    }

    @Suppress("DEPRECATION")
    private fun Intent.extractBluetoothDevice(): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }
}
