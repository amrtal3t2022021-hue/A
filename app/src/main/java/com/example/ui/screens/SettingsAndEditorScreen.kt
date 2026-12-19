package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.ControlPreset
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.game.model.HudControlId
import com.example.game.model.defaultHudLayout
import com.example.ui.theme.AshText
import com.example.ui.theme.BiohazardAcid
import com.example.ui.theme.BunkerArmor
import com.example.ui.theme.BunkerConcrete
import com.example.ui.theme.BunkerLine
import com.example.ui.theme.BunkerVoid
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.EmergencyAmber
import com.example.ui.theme.ParchmentText
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: GameSettings,
    gyroSupported: Boolean,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onOpenHudEditor: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableIntStateOf(0) } // 0=Controls, 1=Graphics, 2=Audio

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BunkerVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        // Header + Tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ParchmentText)
                }
                Text("SETTINGS", style = MaterialTheme.typography.headlineMedium, color = ParchmentText)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsTabPill("CONTROLS", tab == 0, "tab_controls") { tab = 0 }
                SettingsTabPill("GRAPHICS", tab == 1, "tab_graphics") { tab = 1 }
                SettingsTabPill("AUDIO & HAPTICS", tab == 2, "tab_audio") { tab = 2 }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tab) {
                0 -> {
                    item {
                        SettingsSectionCard("BUTTON LAYOUT & PROFILE") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = settings.callsign,
                                    onValueChange = { v -> onUpdateSettings { it.copy(callsign = v.take(14).uppercase()) } },
                                    label = { Text("Operator Callsign") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("callsign_input"),
                                )
                                Button(
                                    onClick = onOpenHudEditor,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyAmber, contentColor = BunkerVoid),
                                    modifier = Modifier.height(52.dp).testTag("open_hud_editor_button"),
                                ) {
                                    Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("CUSTOMIZE HUD BUTTONS", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(
                                    ControlPreset.TWO_FINGER,
                                    ControlPreset.CLAW_3,
                                    ControlPreset.CLAW_4,
                                    ControlPreset.LEFT_HANDED,
                                ).forEach { preset ->
                                    PresetChip(
                                        label = preset.label,
                                        selected = settings.controlPreset == preset,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(
                                                    controlPreset = preset,
                                                    leftHandedLayout = preset == ControlPreset.LEFT_HANDED,
                                                    hudLayout = defaultHudLayout(preset),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsSectionCard("SENSITIVITY & AIMING") {
                            SliderSetting("Look Sensitivity X", settings.lookSensitivityX, 0.3f..2.6f, "${"%.2f".format(settings.lookSensitivityX)}x") { v ->
                                onUpdateSettings { it.copy(lookSensitivityX = v) }
                            }
                            SliderSetting("Look Sensitivity Y", settings.lookSensitivityY, 0.3f..2.2f, "${"%.2f".format(settings.lookSensitivityY)}x") { v ->
                                onUpdateSettings { it.copy(lookSensitivityY = v) }
                            }
                            SliderSetting("ADS Scope Sensitivity", settings.adsSensitivityMult, 0.2f..1.2f, "${"%.2f".format(settings.adsSensitivityMult)}x") { v ->
                                onUpdateSettings { it.copy(adsSensitivityMult = v) }
                            }
                            SliderSetting("Aim Assist Magnet", settings.aimAssist, 0f..1f, "${(settings.aimAssist * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(aimAssist = v) }
                            }
                            ToggleSetting(
                                title = "Gyroscope Motion Aim",
                                subtitle = if (gyroSupported) "Tilt device for micro-precision aim" else "Sensor unavailable on this device",
                                checked = settings.gyroEnabled,
                                onToggle = { v -> onUpdateSettings { it.copy(gyroEnabled = v) } },
                            )
                            if (settings.gyroEnabled) {
                                SliderSetting("Gyro Sensitivity", settings.gyroSensitivity, 0.3f..2.5f, "${"%.2f".format(settings.gyroSensitivity)}x") { v ->
                                    onUpdateSettings { it.copy(gyroSensitivity = v) }
                                }
                            }
                            ToggleSetting("Auto-Fire on Target", "Automatically fire when reticle aligns", settings.autoFire) { v ->
                                onUpdateSettings { it.copy(autoFire = v) }
                            }
                            ToggleSetting("Invert Vertical Look", "Reverse pitch drag direction", settings.invertY) { v ->
                                onUpdateSettings { it.copy(invertY = v) }
                            }
                            ToggleSetting("Floating Joystick", "Move stick responds across lower-left", settings.floatingJoystick) { v ->
                                onUpdateSettings { it.copy(floatingJoystick = v) }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        SettingsSectionCard("GRAPHICS PRESET") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                GraphicsPreset.entries.forEach { preset ->
                                    PresetChip(
                                        label = preset.label,
                                        selected = settings.graphicsPreset == preset,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onUpdateSettings { applyGraphicsPreset(it, preset) }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsSectionCard("RENDERING & REALISM") {
                            SliderSetting(
                                "Render Resolution Scale",
                                settings.resolutionScale,
                                0.35f..1.0f,
                                "${(settings.resolutionScale * 100).toInt()}%",
                            ) { v -> onUpdateSettings { it.copy(resolutionScale = v) } }

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Target Frame Rate Cap", style = MaterialTheme.typography.bodyMedium, color = ParchmentText)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(30, 60, 90).forEach { fps ->
                                        PresetChip("$fps FPS", settings.targetFps == fps) {
                                            onUpdateSettings { it.copy(targetFps = fps) }
                                        }
                                    }
                                }
                            }

                            ToggleSetting("Dynamic Bunker Lighting", "Flickering bulbs & emergency beacons", settings.dynamicLighting) { v ->
                                onUpdateSettings { it.copy(dynamicLighting = v) }
                            }
                            ToggleSetting("Tactical Flashlight Cone", "Illuminates dark walls and zombies ahead", settings.flashlightEnabled) { v ->
                                onUpdateSettings { it.copy(flashlightEnabled = v) }
                            }
                            ToggleSetting("Volumetric Distance Fog", "Dense atmospheric Cold War mist", settings.volumetricFog) { v ->
                                onUpdateSettings { it.copy(volumetricFog = v) }
                            }
                            ToggleSetting("Cinematic Vignette & Grain", "Moody survival horror frame grade", settings.filmGrain) { v ->
                                onUpdateSettings { it.copy(filmGrain = v) }
                            }
                            ToggleSetting("Weapon Head Bob", "Realistic stride sway & rifle bounce", settings.cameraBob) { v ->
                                onUpdateSettings { it.copy(cameraBob = v) }
                            }
                            SliderSetting("Gore / Blood Feedback", settings.goreLevel, 0f..1.4f, "${(settings.goreLevel * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(goreLevel = v) }
                            }
                            SliderSetting("Screen Shake Intensity", settings.screenShake, 0f..1.5f, "${(settings.screenShake * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(screenShake = v) }
                            }
                            ToggleSetting("Show Tactical Mini-Radar", "Display top-left bunker radar", settings.showMinimap) { v ->
                                onUpdateSettings { it.copy(showMinimap = v) }
                            }
                            ToggleSetting("Show FPS Counter", "Display live frame rate telemetry", settings.showFps) { v ->
                                onUpdateSettings { it.copy(showFps = v) }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        SettingsSectionCard("COMBAT AUDIO & HAPTICS") {
                            SliderSetting("Master Volume", settings.masterVolume, 0f..1f, "${(settings.masterVolume * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(masterVolume = v) }
                            }
                            SliderSetting("Weapons & SFX", settings.sfxVolume, 0f..1f, "${(settings.sfxVolume * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(sfxVolume = v) }
                            }
                            SliderSetting("Zombie Snarls & Waves", settings.zombieVolume, 0f..1f, "${(settings.zombieVolume * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(zombieVolume = v) }
                            }
                            SliderSetting("Bunker Ambience Drone", settings.musicVolume, 0f..1f, "${(settings.musicVolume * 100).toInt()}%") { v ->
                                onUpdateSettings { it.copy(musicVolume = v) }
                            }
                            ToggleSetting("Vibration / Haptics", "Recoil, hit & damage tactile pulses", settings.hapticsEnabled) { v ->
                                onUpdateSettings { it.copy(hapticsEnabled = v) }
                            }
                            if (settings.hapticsEnabled) {
                                SliderSetting("Haptic Strength", settings.hapticsIntensity, 0.2f..1f, "${(settings.hapticsIntensity * 100).toInt()}%") { v ->
                                    onUpdateSettings { it.copy(hapticsIntensity = v) }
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
fun HudEditorScreen(
    settings: GameSettings,
    onSaveLayout: (Map<HudControlId, com.example.game.model.HudControlConfig>, ControlPreset) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var draftLayout by remember { mutableStateOf(settings.hudLayout) }
    var draftPreset by remember { mutableStateOf(settings.controlPreset) }
    var selectedId by remember { mutableStateOf(HudControlId.FIRE) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BunkerVoid)) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current

        // Atmospheric preview background
        Image(
            painter = painterResource(id = R.drawable.img_bunker_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.35f),
        )

        // Subtle alignment crosshair grid
        Box(modifier = Modifier.fillMaxSize().background(Color(0x550B0E0D)))

        // Draggable button nodes
        HudControlId.entries.forEach { id ->
            val cfg = draftLayout[id] ?: return@forEach
            val isSelected = selectedId == id
            val baseDp = if (id == HudControlId.JOYSTICK) 96.dp else if (id == HudControlId.INTERACT) 82.dp else 54.dp
            val szDp = (baseDp.value * cfg.scale).dp.coerceAtLeast(48.dp)
            val szPx = with(density) { szDp.toPx() }
            val accent = if (isSelected) EmergencyAmber else if (cfg.visible) BiohazardAcid else CriticalCrimson

            Surface(
                color = if (isSelected) EmergencyAmber.copy(alpha = 0.26f) else BunkerArmor.copy(alpha = 0.8f),
                border = BorderStroke(if (isSelected) 2.dp else 1.dp, accent),
                shape = if (id == HudControlId.INTERACT) RoundedCornerShape(6.dp) else CircleShape,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (cfg.x * wPx - szPx / 2f).roundToInt(),
                            (cfg.y * hPx - szPx / 2f).roundToInt(),
                        )
                    }
                    .size(szDp)
                    .alpha(if (cfg.visible) cfg.opacity else 0.35f)
                    .testTag("editor_node_${id.name.lowercase()}")
                    .pointerInput(id, wPx, hPx) {
                        detectDragGestures(
                            onDragStart = { selectedId = id },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val current = draftLayout[id] ?: return@detectDragGestures
                                val nx = (current.x + dragAmount.x / wPx).coerceIn(0.06f, 0.94f)
                                val ny = (current.y + dragAmount.y / hPx).coerceIn(0.09f, 0.91f)
                                draftLayout = draftLayout + (id to current.copy(x = nx, y = ny))
                                draftPreset = ControlPreset.CUSTOM
                            },
                        )
                    }
                    .clickable { selectedId = id },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        id.label.take(6).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) EmergencyAmber else ParchmentText,
                    )
                }
            }
        }

        // Compact floating inspector panel at top-center
        val selCfg = draftLayout[selectedId]!!
        Surface(
            color = Color(0xEC141A18),
            border = BorderStroke(1.dp, EmergencyAmber.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                .fillMaxWidth(0.92f),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("DRAG BUTTONS · ${selectedId.label.uppercase()}", style = MaterialTheme.typography.labelLarge, color = EmergencyAmber)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                draftLayout = defaultHudLayout(ControlPreset.TWO_FINGER)
                                draftPreset = ControlPreset.TWO_FINGER
                            },
                            modifier = Modifier.height(48.dp).testTag("editor_reset_button"),
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("RESET")
                        }
                        Button(
                            onClick = {
                                onSaveLayout(draftLayout, draftPreset)
                                onBack()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BiohazardAcid, contentColor = BunkerVoid),
                            modifier = Modifier.height(48.dp).testTag("editor_save_button"),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SAVE", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SIZE ${(selCfg.scale * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = AshText)
                        Slider(
                            value = selCfg.scale,
                            onValueChange = { v -> draftLayout = draftLayout + (selectedId to selCfg.copy(scale = v)) },
                            valueRange = 0.6f..1.55f,
                            colors = SliderDefaults.colors(thumbColor = EmergencyAmber, activeTrackColor = EmergencyAmber),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OPACITY ${(selCfg.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = AshText)
                        Slider(
                            value = selCfg.opacity,
                            onValueChange = { v -> draftLayout = draftLayout + (selectedId to selCfg.copy(opacity = v)) },
                            valueRange = 0.25f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = BiohazardAcid, activeTrackColor = BiohazardAcid),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("SHOW", style = MaterialTheme.typography.labelSmall, color = AshText)
                        Switch(
                            checked = selCfg.visible,
                            onCheckedChange = { v -> draftLayout = draftLayout + (selectedId to selCfg.copy(visible = v)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = BiohazardAcid),
                        )
                    }
                }
            }
        }
    }
}

private fun applyGraphicsPreset(current: GameSettings, preset: GraphicsPreset): GameSettings = when (preset) {
    GraphicsPreset.LOW -> current.copy(
        graphicsPreset = preset,
        resolutionScale = 0.42f,
        targetFps = 60,
        dynamicLighting = false,
        flashlightEnabled = true,
        volumetricFog = false,
        filmGrain = false,
        goreLevel = 0.6f,
    )
    GraphicsPreset.BALANCED -> current.copy(
        graphicsPreset = preset,
        resolutionScale = 0.54f,
        targetFps = 60,
        dynamicLighting = true,
        flashlightEnabled = true,
        volumetricFog = true,
        filmGrain = false,
        goreLevel = 0.9f,
    )
    GraphicsPreset.HIGH -> current.copy(
        graphicsPreset = preset,
        resolutionScale = 0.62f,
        targetFps = 60,
        dynamicLighting = true,
        flashlightEnabled = true,
        volumetricFog = true,
        filmGrain = true,
        goreLevel = 1.0f,
    )
    GraphicsPreset.ULTRA -> current.copy(
        graphicsPreset = preset,
        resolutionScale = 0.72f,
        targetFps = 90,
        dynamicLighting = true,
        flashlightEnabled = true,
        volumetricFog = true,
        filmGrain = true,
        goreLevel = 1.25f,
    )
}

@Composable
private fun SettingsTabPill(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Surface(
        color = if (selected) EmergencyAmber.copy(alpha = 0.22f) else BunkerArmor,
        border = BorderStroke(1.dp, if (selected) EmergencyAmber else BunkerLine),
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.height(48.dp).testTag(tag).clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) EmergencyAmber else AshText)
        }
    }
}

@Composable
private fun SettingsSectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = BunkerConcrete,
        border = BorderStroke(1.dp, BunkerLine),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = EmergencyAmber)
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        color = if (selected) BiohazardAcid.copy(alpha = 0.2f) else BunkerArmor,
        border = BorderStroke(1.dp, if (selected) BiohazardAcid else BunkerLine),
        shape = RoundedCornerShape(4.dp),
        modifier = modifier.height(48.dp).clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) BiohazardAcid else ParchmentText)
        }
    }
}

@Composable
private fun SliderSetting(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = ParchmentText)
            Text(display, style = MaterialTheme.typography.labelMedium, color = EmergencyAmber)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = EmergencyAmber, activeTrackColor = EmergencyAmber, inactiveTrackColor = BunkerLine),
        )
    }
}

@Composable
private fun ToggleSetting(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = ParchmentText)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AshText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = BiohazardAcid, checkedThumbColor = BunkerVoid),
        )
    }
}
