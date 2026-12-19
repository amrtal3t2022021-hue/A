package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.model.IntelCatalog
import com.example.game.model.MatchSummary
import com.example.ui.theme.AshText
import com.example.ui.theme.BiohazardAcid
import com.example.ui.theme.BunkerArmor
import com.example.ui.theme.BunkerConcrete
import com.example.ui.theme.BunkerLine
import com.example.ui.theme.BunkerVoid
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.EmergencyAmber
import com.example.ui.theme.ParchmentText

@Composable
fun IntelArchiveScreen(
    unlockedIds: Set<String>,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BunkerVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("intel_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ParchmentText)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text("CLASSIFIED INTEL ARCHIVE", style = MaterialTheme.typography.headlineMedium, color = ParchmentText)
                Text(
                    "${unlockedIds.size} of ${IntelCatalog.ALL_LOGS.size} Cold War dossiers recovered",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmergencyAmber,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(IntelCatalog.ALL_LOGS, key = { it.id }) { log ->
                val unlocked = unlockedIds.contains(log.id)
                Surface(
                    color = BunkerConcrete,
                    border = BorderStroke(1.dp, if (unlocked) EmergencyAmber.copy(alpha = 0.65f) else BunkerLine),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (unlocked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (unlocked) BiohazardAcid else AshText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${log.code} · ${if (unlocked) log.title else "ENCRYPTED RECORD"}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (unlocked) ParchmentText else AshText,
                                )
                            }
                            Text(log.date, style = MaterialTheme.typography.labelSmall, color = AshText)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (unlocked) {
                            Text(log.body, style = MaterialTheme.typography.bodyMedium, color = ParchmentText.copy(alpha = 0.9f))
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("— ${log.author}", style = MaterialTheme.typography.labelSmall, color = EmergencyAmber)
                        } else {
                            Text(
                                "Location hint: ${log.locationHint}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AshText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DebriefScreen(
    summary: MatchSummary,
    onPlayAgain: () -> Unit,
    onReturnToMenu: () -> Unit,
) {
    BackHandler(onBack = onReturnToMenu)
    val accent = if (summary.victory) BiohazardAcid else CriticalCrimson

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BunkerVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = BunkerConcrete,
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.8f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(0.88f),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (summary.victory) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (summary.victory) "MISSION ACCOMPLISHED" else "OVERRUN · KIA",
                        style = MaterialTheme.typography.headlineLarge,
                        color = accent,
                    )
                }
                Text(summary.subtitle, style = MaterialTheme.typography.bodyMedium, color = AshText)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    DebriefMetric("WAVES", "${summary.roundsSurvived}", EmergencyAmber)
                    DebriefMetric("ELIMS", "${summary.kills}", ParchmentText)
                    DebriefMetric("HEADSHOTS", "${summary.headshots}", CriticalCrimson)
                    DebriefMetric("SCORE", "${summary.score}", BiohazardAcid)
                    DebriefMetric("SABOTAGES", "${summary.sabotages}", ParchmentText)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = onReturnToMenu,
                        modifier = Modifier.height(48.dp).testTag("debrief_menu_button"),
                    ) {
                        Text("COMMAND DECK")
                    }
                    Button(
                        onClick = onPlayAgain,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = BunkerVoid),
                        modifier = Modifier.height(48.dp).testTag("debrief_retry_button"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("REDEPLOY", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DebriefMetric(label: String, value: String, color: Color) {
    Surface(
        color = BunkerArmor,
        border = BorderStroke(1.dp, BunkerLine),
        shape = RoundedCornerShape(4.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AshText)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        }
    }
}
