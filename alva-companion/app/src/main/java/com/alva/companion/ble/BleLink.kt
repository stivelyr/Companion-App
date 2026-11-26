package com.alva.companion.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Minimal BLE link to the tracker, modelled on the com.bleplx usage in the
 * original app: connect to a device, subscribe to the first notifiable
 * characteristic and write encrypted base64 frames to the first
 * write-without-response characteristic.
 */
class BleLink(private val context: Context, private val scope: CoroutineScope) {

    data class Discovered(val device: BluetoothDevice, val rssi: Int) {
        val name: String get() = device.name ?: "(unnamed)"
        val address: String get() = device.address
    }

    sealed interface LinkState {
        data object Idle : LinkState
        data object Scanning : LinkState
        data class Connecting(val address: String) : LinkState
        data class Discovering(val address: String) : LinkState
        data class Ready(val address: String, val writeChar: UUID, val notifyChar: UUID) : LinkState
        data class Failed(val message: String) : LinkState
    }

    private val bluetoothManager get() = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    val state: StateFlow<LinkState> = _state

    private val _notifications = MutableStateFlow<ByteArray?>(null)
    val notifications: StateFlow<ByteArray?> = _notifications

    private val _rssi = MutableStateFlow<Int?>(null)
    val rssi: StateFlow<Int?> = _rssi

    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null
    private val writeQueue = ConcurrentLinkedQueue<ByteArray>()
    private var writePending = false

    fun scan(): Flow<Discovered> = callbackFlow {
        val leScanner = adapter?.bluetoothLeScanner
        if (leScanner == null) {
            _state.value = LinkState.Failed("Bluetooth is off or unavailable")
            close()
            return@callbackFlow
        }
        _state.value = LinkState.Scanning
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                trySend(Discovered(result.device, result.rssi))
            }

            override fun onScanFailed(errorCode: Int) {
                _state.value = LinkState.Failed("Scan failed: $errorCode")
                close()
            }
        }
        val filters = listOf<ScanFilter>() // tracker advertises under varying names; show all and filter in UI
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
            .build()
        leScanner.startScan(filters, settings, callback)
        awaitClose {
            try {
                leScanner.stopScan(callback)
            } catch (_: Exception) {
            }
            if (_state.value == LinkState.Scanning) _state.value = LinkState.Idle
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        _state.value = LinkState.Connecting(device.address)
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _state.value = LinkState.Discovering(g.device.address)
                    g.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (_state.value !is LinkState.Ready) {
                        _state.value = LinkState.Failed("Disconnected (status $status)")
                    }
                    g.close()
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.value = LinkState.Failed("Service discovery failed ($status)")
                return
            }
            var write: BluetoothGattCharacteristic? = null
            var notify: BluetoothGattCharacteristic? = null
            outer@ for (service in g.services) {
                for (c in service.characteristics) {
                    if (write == null && (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                        write = c
                    }
                    if (notify == null && (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                        notify = c
                    }
                    if (write != null && notify != null) break@outer
                }
            }
            if (write == null || notify == null) {
                _state.value = LinkState.Failed("Tracker GATT service not found")
                return
            }
            writeCharacteristic = write
            notifyCharacteristic = notify
            enableNotifications(g, notify)
        }

        @Deprecated("Pre-API 33 callback")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            _notifications.value = value
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            writePending = false
            drainWriteQueue(g)
        }
    }

    private fun enableNotifications(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        val cccd = characteristic.descriptors.firstOrNull()
        if (characteristic.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) {
            g.writeDescriptor(cccd)
        }
        _state.value = LinkState.Ready(g.device.address, characteristic.uuid, notifyCharacteristic?.uuid ?: characteristic.uuid)
    }

    /** Write an encrypted wire payload (already base64 text). */
    @SuppressLint("MissingPermission")
    fun write(payload: ByteArray) {
        val g = gatt ?: return
        val c = writeCharacteristic ?: return
        writeQueue.add(payload)
        if (!writePending) drainWriteQueue(g)
    }

    private fun drainWriteQueue(g: BluetoothGatt) {
        val c = writeCharacteristic ?: return
        val next = writeQueue.poll() ?: return
        // Split into ATT-safe chunks (20 bytes MTU default; tracker accepts base64 text so chunk on it)
        writePending = true
        scope.launch(Dispatchers.IO) {
            var ok = true
            for (chunk in next.toList().chunked(20)) {
                val bytes = chunk.toByteArray()
                if (!c.setValue(bytes) || g.writeCharacteristic(c) == false) {
                    ok = false
                    break
                }
            }
            if (!ok) {
                _state.value = LinkState.Failed("Write failed")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun readRssi() {
        gatt?.readRemoteRssi()
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        try {
            gatt?.disconnect()
        } catch (_: Exception) {
        }
        gatt?.close()
        gatt = null
        writeCharacteristic = null
        notifyCharacteristic = null
        _state.value = LinkState.Idle
    }
}
