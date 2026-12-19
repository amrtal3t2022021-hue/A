package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.lan.LanMultiplayerManager
import com.example.game.lan.LanSessionState
import com.example.game.model.GameMode
import com.example.game.model.Team
import com.example.ui.theme.AshText
import com.example.ui.theme.BiohazardAcid
import com.example.ui.theme.BunkerArmor
import com.example.ui.theme.BunkerConcrete
import com.example.ui.theme.BunkerLine
import com.example.ui.theme.BunkerVoid
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.EmergencyAmber
import com.example.ui.theme.ParchmentText
import com.example.ui.theme.TacticalCyan

@Composable
fun LanLobbyScreen(
    callsign: String,
    lanState: LanSessionState,
    lanManager: LanMultiplayerManager,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var manualIp by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        lanManager.startDiscovery()
        onDispose { lanManager.stopDiscovery() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BunkerVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        lanManager.leaveSession()
                        onBack()
                    },
                    modifier = Modifier.testTag("lan_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ParchmentText)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text("LOCAL Wi-Fi / HOTSPOT LAN", style = MaterialTheme.typography.headlineMedium, color = ParchmentText)
                    Text(lanState.statusMessage, style = MaterialTheme.typography.bodyMedium, color = AshText)
                }
            }
            Surface(
                color = BunkerArmor,
                border = BorderStroke(1.dp, BiohazardAcid.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Router, contentDescription = null, tint = BiohazardAcid, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("IP ${lanState.localIp}:${lanState.port}", style = MaterialTheme.typography.labelMedium, color = BiohazardAcid)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: Host / Mode Setup / Room Roster
            Surface(
                color = BunkerConcrete,
                border = BorderStroke(1.dp, BunkerLine),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ROOM CONFIGURATION", style = MaterialTheme.typography.labelLarge, color = EmergencyAmber)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModeTogglePill(
                                label = "STORY CO-OP",
                                selected = lanState.selectedMode == GameMode.STORY_LAN,
                                accent = BiohazardAcid,
                                modifier = Modifier.weight(1f),
                                onClick = { lanManager.setSelectedMode(GameMode.STORY_LAN) },
                            )
                            ModeTogglePill(
                                label = "GRIEF PvPvE",
                                selected = lanState.selectedMode == GameMode.GRIEF_LAN,
                                accent = CriticalCrimson,
                                modifier = Modifier.weight(1f),
                                onClick = { lanManager.setSelectedMode(GameMode.GRIEF_LAN) },
                            )
                        }

                        if (!lanState.isConnected) {
                            Button(
                                onClick = { lanManager.hostRoom(callsign, lanState.selectedMode) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmergencyAmber, contentColor = BunkerVoid),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("host_lan_button"),
                            ) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("HOST NEW BUNKER ROOM", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            // Live Peer Roster
                            Text("OPERATORS (${lanState.peers.size})", style = MaterialTheme.typography.labelMedium, color = AshText)
                            LazyColumn(
                                modifier = Modifier.height(104.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(lanState.peers, key = { it.id }) { peer ->
                                    val tc = if (peer.team == Team.ALPHA) TacticalCyan else CriticalCrimson
                                    Surface(
                                        color = BunkerArmor,
                                        border = BorderStroke(1.dp, tc.copy(alpha = 0.55f)),
                                        shape = RoundedCornerShape(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "${peer.callsign}${if (peer.isHost) " (HOST)" else ""}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = ParchmentText,
                                            )
                                            Text(peer.team.label, style = MaterialTheme.typography.labelSmall, color = tc)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (lanState.isConnected) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (lanState.selectedMode == GameMode.GRIEF_LAN) {
                                OutlinedButton(
                                    onClick = { lanManager.toggleLocalTeam(callsign) },
                                    modifier = Modifier.height(48.dp).testTag("swap_team_button"),
                                ) {
                                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(lanState.localTeam.label)
                                }
                            }
                            if (lanState.isHosting) {
                                Button(
                                    onClick = { lanManager.startLanMatch() },
                                    colors = ButtonDefaults.buttonColors(containerColor = BiohazardAcid, contentColor = BunkerVoid),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("deploy_lan_button"),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("DEPLOY SQUAD", style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { lanManager.leaveSession() },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Text("LEAVE ROOM")
                                }
                            }
                        }
                    }
                }
            }

            // Right: Discovered Rooms + Manual Hotspot IP Join
            Surface(
                color = BunkerConcrete,
                border = BorderStroke(1.dp, BunkerLine),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("NEARBY ROOMS", style = MaterialTheme.typography.labelLarge, color = BiohazardAcid)
                        IconButton(
                            onClick = {
                                lanManager.stopDiscovery()
                                lanManager.startDiscovery()
                            },
                            modifier = Modifier.testTag("refresh_lan_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Rescan", tint = EmergencyAmber)
                        }
                    }

                    // Manual IP Join bar for mobile hotspots
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = manualIp,
                            onValueChange = { manualIp = it },
                            placeholder = { Text("Host IP (e.g. 192.168.43.1)", style = MaterialTheme.typography.bodyMedium) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("manual_ip_input"),
                        )
                        Button(
                            onClick = { lanManager.joinRoom(manualIp, LanMultiplayerManager.TCP_PORT, callsign) },
                            colors = ButtonDefaults.buttonColors(containerColor = TacticalCyan, contentColor = BunkerVoid),
                            modifier = Modifier.height(52.dp).testTag("join_ip_button"),
                        ) {
                            Text("JOIN", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    lanState.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = CriticalCrimson)
                    }

                    if (lanState.discoveredHosts.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Groups, contentDescription = null, tint = AshText, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "No bunker signals detected on this Wi-Fi.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AshText,
                                )
                                Text(
                                    "Host a room or enter your friend's IP address.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AshText.copy(alpha = 0.7f),
                                )
                            }
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(lanState.discoveredHosts, key = { it.id }) { host ->
                                Surface(
                                    color = BunkerArmor,
                                    border = BorderStroke(1.dp, BiohazardAcid.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { lanManager.joinRoom(host.hostIp, host.port, callsign) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(host.roomName, style = MaterialTheme.typography.titleMedium, color = ParchmentText)
                                            Text("${host.hostIp}:${host.port}", style = MaterialTheme.typography.bodyMedium, color = AshText)
                                        }
                                        Text("CONNECT", style = MaterialTheme.typography.labelLarge, color = BiohazardAcid)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.2f) else BunkerArmor,
        border = BorderStroke(1.dp, if (selected) accent else BunkerLine),
        shape = RoundedCornerShape(4.dp),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) accent else AshText)
        }
    }
}
