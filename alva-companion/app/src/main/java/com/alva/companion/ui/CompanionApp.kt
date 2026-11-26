package com.alva.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alva.companion.ble.BleLink
import com.alva.companion.protocol.CommandMap
import com.alva.companion.ui.theme.Accent
import com.alva.companion.ui.theme.AccentDim
import com.alva.companion.ui.theme.Background
import com.alva.companion.ui.theme.Border
import com.alva.companion.ui.theme.Danger
import com.alva.companion.ui.theme.Heading
import com.alva.companion.ui.theme.Muted
import com.alva.companion.ui.theme.Surface
import com.alva.companion.ui.theme.SurfaceHigh

@Composable
fun CompanionApp(vm: CompanionViewModel, onRequestPermissions: () -> Unit, hasPermissions: Boolean) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("LINK", "CONSOLE", "CHARGING")

    Column(Modifier.fillMaxSize().background(Background)) {
        // Connection header
        ConnectionHeader(vm)
        TabRow(
            selectedTabIndex = tab,
            containerColor = Surface,
            contentColor = Accent,
        ) {
            tabs.forEachIndexed { i, label ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    text = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                )
            }
        }
        when (tab) {
            0 -> LinkScreen(vm, onRequestPermissions, hasPermissions)
            1 -> ConsoleScreen(vm)
            2 -> ChargingScreen(vm)
        }
    }
}

@Composable
private fun ConnectionHeader(vm: CompanionViewModel) {
    val state by vm.linkState.collectAsState()
    val rssi by vm.rssi.collectAsState()
    val deviceName by vm.connectedDeviceName.collectAsState()

    val (statusText, statusColor) = when (val s = state) {
        is BleLink.LinkState.Ready -> ("LINKED" + (rssi?.let { " · ${it}dBm" } ?: "")) to Accent
        is BleLink.LinkState.Scanning -> "SCANNING" to Heading
        is BleLink.LinkState.Connecting -> "CONNECTING" to Heading
        is BleLink.LinkState.Discovering -> "DISCOVERING" to Heading
        is BleLink.LinkState.Failed -> "FAULT: ${s.message}" to Danger
        BleLink.LinkState.Idle -> "IDLE" to Muted
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("ALVA COMPANION · BLE LINK", fontSize = 10.sp, color = Muted)
            Text(
                deviceName.ifBlank { "No device paired" },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Heading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .size(8.dp)
                .background(statusColor, RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(8.dp))
        Text(statusText, fontSize = 11.sp, color = statusColor, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LinkScreen(vm: CompanionViewModel, onRequestPermissions: () -> Unit, hasPermissions: Boolean) {
    val keys by vm.keys.collectAsState()
    val scanResults by vm.scanResults.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val state by vm.linkState.collectAsState()
    val ready = state is BleLink.LinkState.Ready

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Every byte between you and the bike, on one screen.", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Heading)
        Text(
            "Secure AES-128-CBC login to your tracker, live telemetry and the full command console.",
            fontSize = 12.sp, color = Muted,
        )

        if (!hasPermissions) {
            Button(onClick = onRequestPermissions, colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text("Grant Bluetooth permissions", color = Heading)
            }
        }

        KeyFields(keys) { vm.keys.value = it }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { if (scanning) vm.stopScan() else vm.startScan() },
                enabled = hasPermissions,
            ) {
                Text(if (scanning) "Stop scan" else "Scan for tracker", color = if (hasPermissions) Heading else Muted)
            }
            Button(
                onClick = { vm.login() },
                enabled = ready,
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
            ) {
                Text(":sec_login:", color = Background)
            }
        }

        Text("NEARBY DEVICES", fontSize = 10.sp, color = Muted)
        if (scanResults.isEmpty()) {
            Text("Scan to find BLE trackers nearby.", fontSize = 12.sp, color = Muted)
        } else {
            scanResults.take(10).forEach { found ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(SurfaceHigh, RoundedCornerShape(4.dp))
                        .border(1.dp, Border, RoundedCornerShape(4.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(found.name, fontSize = 13.sp, color = Heading, fontWeight = FontWeight.SemiBold)
                        Text(found.address, fontSize = 10.sp, color = Muted)
                    }
                    Text("${found.rssi}dBm", fontSize = 11.sp, color = Accent)
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { vm.connect(found) }) { Text("Pair", color = Accent) }
                }
            }
        }

        if (state is BleLink.LinkState.Failed) {
            Text((state as BleLink.LinkState.Failed).message, fontSize = 12.sp, color = Danger)
        }
    }
}

@Composable
private fun KeyFields(keys: CompanionViewModel.Keys, onChange: (CompanionViewModel.Keys) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("PAIRED KEYS (from iot.checkIdentificationNumber)", fontSize = 10.sp, color = Muted)
        OutlinedTextField(
            value = keys.aesKey,
            onValueChange = { onChange(keys.copy(aesKey = it)) },
            label = { Text("aesKey (32 hex)", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = SurfaceHigh,
                unfocusedContainerColor = SurfaceHigh,
                focusedTextColor = Heading,
                unfocusedTextColor = Heading,
            ),
        )
        OutlinedTextField(
            value = keys.tftKey,
            onValueChange = { onChange(keys.copy(tftKey = it)) },
            label = { Text("tftKey / IV (32 hex)", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = SurfaceHigh,
                unfocusedContainerColor = SurfaceHigh,
                focusedTextColor = Heading,
                unfocusedTextColor = Heading,
            ),
        )
    }
}

@Composable
private fun ConsoleScreen(vm: CompanionViewModel) {
    val console by vm.console.collectAsState()
    val state by vm.linkState.collectAsState()
    val ready = state is BleLink.LinkState.Ready

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("COMMAND DRAWER", fontSize = 10.sp, color = Muted)
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CommandMap.all.forEach { cmd ->
                OutlinedButton(
                    onClick = { vm.send(cmd) },
                    enabled = ready,
                ) {
                    Text(cmd.label, fontSize = 11.sp, color = if (ready) Heading else Muted)
                }
            }
            OutlinedButton(onClick = { vm.disconnect() }) {
                Text("Disconnect", fontSize = 11.sp, color = Danger)
            }
        }

        Text("RAW WIRE", fontSize = 10.sp, color = Muted)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Surface, RoundedCornerShape(4.dp))
                .border(1.dp, Border, RoundedCornerShape(4.dp))
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
        ) {
            if (console.isEmpty()) {
                Text(
                    if (ready) "Connected. Run :sec_login: on the LINK tab to start the handshake."
                    else "Not linked. Pair a tracker and log in to see encrypted frames here.",
                    fontSize = 12.sp, color = Muted,
                )
            }
            console.forEach { line ->
                val color = if (line.direction == "->") Accent else Heading
                Text(
                    "${line.time} ${line.direction} ${line.text}",
                    fontSize = 11.sp,
                    color = color,
                )
            }
        }
    }
}

@Composable
private fun ChargingScreen(vm: CompanionViewModel) {
    val token by vm.bearerToken.collectAsState()
    val stations by vm.stations.collectAsState()
    val loading by vm.stationsLoading.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("CHARGING STATIONS", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Heading)
        Text("From ALVA's GraphQL gateway (rideexperience.getChargingStations) with your session token.", fontSize = 12.sp, color = Muted)

        OutlinedTextField(
            value = token,
            onValueChange = { vm.bearerToken.value = it },
            label = { Text("Bearer token", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = SurfaceHigh,
                unfocusedContainerColor = SurfaceHigh,
                focusedTextColor = Heading,
                unfocusedTextColor = Heading,
            ),
        )
        Button(
            onClick = { vm.loadStations(3.1390, 101.6869) },
            enabled = token.isNotBlank() && !loading,
            colors = ButtonDefaults.buttonColors(containerColor = Accent),
        ) {
            Text(if (loading) "Loading…" else "Fetch stations (KL)", color = Background)
        }

        val result = stations
        when {
            result == null -> {}
            !result.success -> Text(result.message, fontSize = 12.sp, color = Danger)
            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("${result.stations.size}", "STATIONS")
                    StatTile("${result.stations.sumOf { it.totalAvailableConnector }}", "FREE CONNECTORS")
                }
                result.stations.forEach { s ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(SurfaceHigh, RoundedCornerShape(4.dp))
                            .border(1.dp, Border, RoundedCornerShape(4.dp))
                            .padding(12.dp),
                    ) {
                        Text(s.locationName, fontSize = 13.sp, color = Heading, fontWeight = FontWeight.SemiBold)
                        Text(s.address, fontSize = 11.sp, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "${s.totalAvailableConnector}/${s.totalConnector} free",
                                fontSize = 11.sp,
                                color = if (s.totalAvailableConnector > 0) Accent else Danger,
                            )
                            s.providerName?.let { Text(it, fontSize = 11.sp, color = Muted) }
                            if (s.isPaid) Text("PAID", fontSize = 11.sp, color = Muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String) {
    Column(
        Modifier
            .background(AccentDim, RoundedCornerShape(4.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Heading)
        Text(label, fontSize = 10.sp, color = Heading)
    }
}
