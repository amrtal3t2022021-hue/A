package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.CareerStats
import com.example.game.model.GameMode
import com.example.ui.theme.AshText
import com.example.ui.theme.BiohazardAcid
import com.example.ui.theme.BunkerArmor
import com.example.ui.theme.BunkerLine
import com.example.ui.theme.BunkerVoid
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.EmergencyAmber
import com.example.ui.theme.ParchmentText

@Composable
fun CommandDeckScreen(
    callsign: String,
    stats: CareerStats,
    onStartStorySolo: () -> Unit,
    onStartGriefBots: () -> Unit,
    onOpenLanLobby: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIntel: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "bunker_strobe")
    val strobeAlpha by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse),
        label = "amber_pulse",
    )

    Box(modifier = Modifier.fillMaxSize().background(BunkerVoid)) {
        // Full-bleed photorealistic Cold War bunker hero art
        Image(
            painter = painterResource(id = R.drawable.img_bunker_hero),
            contentDescription = "Abandoned Cold War research bunker corridor",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Cinematic dark gradient vignette + amber emergency atmospheric sweep
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xF00B0E0D),
                        0.50f to Color(0xBC0B0E0D),
                        0.82f to Color(0x550B0E0D),
                        1.0f to Color(0x880B0E0D),
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(EmergencyAmber.copy(alpha = strobeAlpha), Color.Transparent),
                        radius = 780f,
                    )
                )
        )

        // Main landscape-balanced Command Deck layout
        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Hero Title + Primary Deployment Stack
            Column(
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(EmergencyAmber, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SECTOR 19 · NOV 1979 · $callsign",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmergencyAmber,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "DEAD SECTOR 19",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 36.sp,
                            letterSpacing = 3.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = ParchmentText,
                        maxLines = 1,
                    )
                    Text(
                        text = "COLD WAR BUNKER CONTAINMENT BREACH",
                        style = MaterialTheme.typography.labelMedium,
                        color = AshText,
                    )
                }

                // Launch mode cards
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DeployCard(
                        title = "STORY ESCAPE",
                        subtitle = "Power Vault · 3 Terminals · Specimen-09 Boss",
                        badge = GameMode.STORY_SOLO.shortLabel,
                        accent = EmergencyAmber,
                        icon = Icons.Filled.PlayArrow,
                        tag = "start_story_button",
                        emphasized = true,
                        onClick = onStartStorySolo,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DeployCard(
                            title = "GRIEF MODE",
                            subtitle = "Sabotage rival bots",
                            badge = "PvPvE",
                            accent = CriticalCrimson,
                            icon = Icons.Filled.Groups,
                            tag = "start_grief_button",
                            modifier = Modifier.weight(1f),
                            onClick = onStartGriefBots,
                        )
                        DeployCard(
                            title = "LAN LOBBY",
                            subtitle = "Wi-Fi Co-op / Grief",
                            badge = "LOCAL",
                            accent = BiohazardAcid,
                            icon = Icons.Filled.Wifi,
                            tag = "open_lan_button",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenLanLobby,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(24.dp))

            // Right Side Tactical Readout + Utility Actions
            Column(
                modifier = Modifier
                    .weight(0.68f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                // Top quick utility buttons (min 48.dp targets)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    UtilityChip(
                        label = "INTEL (${stats.unlockedIntelIds.size}/4)",
                        icon = Icons.Filled.FolderOpen,
                        tag = "open_intel_button",
                        onClick = onOpenIntel,
                    )
                    UtilityChip(
                        label = "SETTINGS",
                        icon = Icons.Filled.Settings,
                        tag = "open_settings_button",
                        onClick = onOpenSettings,
                    )
                }

                // Bottom Service Record plaque
                Surface(
                    color = BunkerArmor.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, BunkerLine),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = EmergencyAmber,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "SERVICE RECORD",
                                style = MaterialTheme.typography.labelLarge,
                                color = ParchmentText,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatCell("BEST WAVE", "${stats.bestRound.coerceAtLeast(0)}", EmergencyAmber)
                            StatCell("ELIMS", "${stats.totalKills}", ParchmentText)
                            StatCell("ESCAPES", "${stats.totalEscapes}", BiohazardAcid)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeployCard(
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    icon: ImageVector,
    tag: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        color = if (emphasized) Color(0xD91A1610) else Color(0xCC141A18),
        border = BorderStroke(if (emphasized) 1.5.dp else 1.dp, accent.copy(alpha = if (emphasized) 0.9f else 0.55f)),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = if (emphasized) 14.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(if (emphasized) 42.dp else 36.dp)
                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(if (emphasized) 24.dp else 20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        color = ParchmentText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier
                            .background(accent.copy(alpha = 0.14f), RoundedCornerShape(2.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AshText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (emphasized) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp).alpha(0.9f),
                )
            }
        }
    }
}

@Composable
private fun UtilityChip(
    label: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = Color(0xCC141A18),
        border = BorderStroke(1.dp, BunkerLine),
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier
            .height(48.dp)
            .testTag(tag)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = EmergencyAmber,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = ParchmentText,
            )
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, valueColor: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = AshText)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleLarge, color = valueColor)
    }
}
