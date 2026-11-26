package com.alva.companion.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alva.companion.ble.BleLink
import com.alva.companion.data.ChargingStationsRepository
import com.alva.companion.data.StationsResult
import com.alva.companion.protocol.AlvaCodec
import com.alva.companion.protocol.CommandMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CompanionViewModel(app: Application) : AndroidViewModel(app) {

    data class Keys(val aesKey: String, val tftKey: String)

    data class ConsoleLine(val time: String, val direction: String, val text: String)

    private val link = BleLink(app, viewModelScope)

    val linkState: StateFlow<BleLink.LinkState> = link.state
    val rssi: StateFlow<Int?> = link.rssi

    val keys = MutableStateFlow(Keys("", ""))
    val connectedDeviceName = MutableStateFlow("")

    val console = MutableStateFlow<List<ConsoleLine>>(emptyList())
    val lastResponse = MutableStateFlow<String?>(null)

    val scanning = MutableStateFlow(false)
    val scanResults = MutableStateFlow<List<BleLink.Discovered>>(emptyList())

    val stations = MutableStateFlow<StationsResult?>(null)
    val stationsLoading = MutableStateFlow(false)
    val bearerToken = MutableStateFlow("")

    val hasBlePermissions: Boolean
        get() {
            val ctx = getApplication<Application>()
            return ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        }

    val isReady: StateFlow<Boolean> = link.state.map { it is BleLink.LinkState.Ready }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch {
            link.notifications.collect { raw ->
                raw ?: return@collect
                val k = keys.value
                if (k.aesKey.isBlank() || k.tftKey.isBlank()) return@collect
                val plain = AlvaCodec.decode(raw, k.aesKey, k.tftKey) ?: "<undecryptable frame>"
                appendConsole("<-", plain)
                lastResponse.value = plain
            }
        }
    }

    private fun timestamp(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    private fun appendConsole(direction: String, text: String) {
        console.value = console.value + ConsoleLine(timestamp(), direction, text)
    }

    fun startScan() {
        if (!hasBlePermissions) return
        scanResults.value = emptyList()
        scanning.value = true
        viewModelScope.launch {
            link.scan().collect { found ->
                val existing = scanResults.value
                if (existing.none { it.address == found.address }) {
                    scanResults.value = existing + found
                } else {
                    scanResults.value = existing.map {
                        if (it.address == found.address) found else it
                    }
                }
            }
        }
    }

    fun stopScan() {
        scanning.value = false
    }

    fun connect(device: BleLink.Discovered) {
        connectedDeviceName.value = device.name
        link.connect(device.device)
    }

    fun login() {
        val k = keys.value
        if (k.aesKey.isBlank() || k.tftKey.isBlank()) return
        val frame = AlvaCodec.loginFrame(k.aesKey, k.tftKey)
        appendConsole("->", ":sec_login:")
        link.write(frame.toByteArray(Charsets.US_ASCII))
    }

    fun disconnect() {
        val k = keys.value
        if (k.aesKey.isNotBlank() && k.tftKey.isNotBlank()) {
            val frame = AlvaCodec.disconnectFrame(k.aesKey, k.tftKey)
            appendConsole("->", ":sec_disconnect:")
            link.write(frame.toByteArray(Charsets.US_ASCII))
        }
        link.disconnect()
    }

    fun send(command: CommandMap.Command) {
        val k = keys.value
        if (k.aesKey.isBlank() || k.tftKey.isBlank()) return
        val frame = AlvaCodec.commandFrame(command.wire, k.aesKey, k.tftKey)
        appendConsole("->", "@sms_run:${command.wire}")
        link.write(frame.toByteArray(Charsets.US_ASCII))
    }

    fun loadStations(lat: Double, lon: Double) {
        val token = bearerToken.value
        if (token.isBlank()) return
        stationsLoading.value = true
        viewModelScope.launch {
            try {
                stations.value = ChargingStationsRepository.fetch(token, lat, lon)
            } catch (e: Exception) {
                stations.value = StationsResult(false, e.message ?: "Request failed", emptyList())
            } finally {
                stationsLoading.value = false
            }
        }
    }
}
