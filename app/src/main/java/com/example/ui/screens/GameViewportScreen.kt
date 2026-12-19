package com.example.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.game.GameController
import com.example.game.HudSnapshot
import com.example.game.engine.BunkerMap
import com.example.game.model.GameSettings
import com.example.game.model.HudControlId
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GameViewportScreen(
    controller: GameController,
    hud: HudSnapshot,
    settings: GameSettings,
    onOpenSettings: () -> Unit,
    onOpenHudEditor: () -> Unit,
    onExitMatch: () -> Unit,
) {
    BackHandler { controller.togglePause() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BunkerVoid)) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()
        val density = LocalDensity.current

        // 1. Live 2.5D Raycaster Surface driven by Choreographer
        AndroidView(
            factory = { ctx -> GameCanvasView(ctx, controller) },
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Full-screen Look Drag Zone (sits behind buttons so controls never lose taps!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.lookSensitivityX, settings.lookSensitivityY) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        controller.addLookDelta(dragAmount.x, dragAmount.y)
                    }
                }
        )

        // 3. Top Diegetic Telemetry Strip (Round, Story Objective / Grief Score, Minimap)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            // Left: Round tally & Mini-radar
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Surface(
                    color = Color(0xCC120B0B),
                    border = BorderStroke(1.dp, CriticalCrimson.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("WAVE", style = MaterialTheme.typography.labelSmall, color = CriticalCrimson)
                        Text(
                            text = "${hud.round}",
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 26.sp),
                            color = CriticalCrimson,
                        )
                        Text("${hud.zombiesRemaining} LEFT", style = MaterialTheme.typography.labelSmall, color = AshText)
                    }
                }

                if (settings.showMinimap) {
                    MiniRadar(controller = controller, hud = hud)
                }
            }

            // Center: Objective / Grief scoreboard / Boss HP Bar / Floating Callout
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                if (hud.mode.name.startsWith("GRIEF")) {
                    Surface(
                        color = Color(0xBF0E1412),
                        border = BorderStroke(1.dp, BunkerLine),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("ALPHA ${hud.alphaAlive}", style = MaterialTheme.typography.labelLarge, color = TacticalCyan)
                            Text("VS", style = MaterialTheme.typography.labelSmall, color = AshText)
                            Text("BRAVO ${hud.bravoAlive}", style = MaterialTheme.typography.labelLarge, color = CriticalCrimson)
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xBF0E1412),
                        border = BorderStroke(1.dp, if (hud.powerOn) BiohazardAcid.copy(alpha = 0.5f) else EmergencyAmber.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text(
                            text = "${hud.storyStage.title} · ${hud.storyStage.objectiveText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hud.extractionOpen) BiohazardAcid else EmergencyAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // Boss health bar when Specimen-09 is active
                hud.bossName?.let { bName ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(0.7f)) {
                        Text(bName, style = MaterialTheme.typography.labelSmall, color = CriticalCrimson)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .background(Color(0xCC1C1010), RoundedCornerShape(2.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(hud.bossHpRatio)
                                    .height(8.dp)
                                    .background(CriticalCrimson, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                // Extraction beacon hold bar
                if (hud.extractionProgress > 0.01f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "EXTRACTING ${(hud.extractionProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = BiohazardAcid,
                    )
                }

                // Event Banner
                hud.bannerMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = Color(0xD91A1610),
                        border = BorderStroke(1.dp, EmergencyAmber),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = EmergencyAmber,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }

                // Floating Hit/Kill Callout
                hud.callout?.let { call ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = call.text,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(call.color),
                    )
                }
            }

            // Right: FPS readout spacer (Pause button is positioned via HUD layout!)
            Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.TopEnd) {
                if (settings.showFps) {
                    Text(
                        text = "${hud.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = BiohazardAcid,
                        modifier = Modifier
                            .padding(top = 48.dp)
                            .background(Color(0x990B0E0D), RoundedCornerShape(2.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // 4. Bottom Compact Status Strip (Health, Points, Active Perks, Ammo)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val lp = hud.localPlayer
            val hpRatio = (lp.health / lp.maxHealth).coerceIn(0f, 1f)
            Surface(
                color = Color(0xCC111615),
                border = BorderStroke(1.dp, BunkerLine),
                shape = RoundedCornerShape(4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.width(74.dp)) {
                        Text("HP ${lp.health.toInt()}", style = MaterialTheme.typography.labelSmall, color = if (hpRatio < 0.35f) CriticalCrimson else BiohazardAcid)
                        Box(modifier = Modifier.fillMaxWidth().height(5.dp).background(Color(0xFF262F2C), RoundedCornerShape(2.dp))) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(hpRatio)
                                    .height(5.dp)
                                    .background(if (hpRatio < 0.35f) CriticalCrimson else BiohazardAcid, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                    Text("${lp.points} PTS", style = MaterialTheme.typography.labelLarge, color = EmergencyAmber)
                    val wSlot = lp.activeWeapon
                    Text(
                        "${wSlot.id.shortName} ${wSlot.ammoInMag}/${wSlot.ammoReserve}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (wSlot.ammoInMag <= 4) CriticalCrimson else ParchmentText,
                    )
                    if (lp.perks.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            lp.perks.forEach { perk ->
                                Text(
                                    perk.shortTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(perk.color),
                                    modifier = Modifier
                                        .background(Color(perk.color).copy(alpha = 0.16f), RoundedCornerShape(2.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Fully Customizable Touch HUD Controls reading GameSettings.hudLayout
        val layout = settings.hudLayout
        fun placeOffset(id: HudControlId, sizePx: Float): IntOffset {
            val cfg = layout[id] ?: return IntOffset.Zero
            return IntOffset(
                (cfg.x * screenW - sizePx / 2f).roundToInt(),
                (cfg.y * screenH - sizePx / 2f).roundToInt(),
            )
        }

        // Virtual Movement Joystick
        layout[HudControlId.JOYSTICK]?.takeIf { it.visible }?.let { cfg ->
            val stickDp = (118 * cfg.scale).dp
            val stickPx = with(density) { stickDp.toPx() }
            VirtualJoystick(
                sizeDp = stickDp,
                alpha = cfg.opacity,
                modifier = Modifier.offset { placeOffset(HudControlId.JOYSTICK, stickPx) },
                onMove = { x, y ->
                    controller.moveInputX = x
                    controller.moveInputY = y
                },
            )
        }

        // Hold-to-Fire Trigger
        layout[HudControlId.FIRE]?.takeIf { it.visible }?.let { cfg ->
            val sz = (78 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            HoldControlButton(
                label = "FIRE",
                icon = Icons.Filled.GpsFixed,
                accent = CriticalCrimson,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_fire_button",
                modifier = Modifier.offset { placeOffset(HudControlId.FIRE, szPx) },
                onHoldChange = { holding -> controller.isFiring = holding },
            )
        }

        // ADS
        layout[HudControlId.ADS]?.takeIf { it.visible }?.let { cfg ->
            val sz = (54 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "ADS",
                icon = Icons.Filled.CenterFocusStrong,
                accent = if (hud.localPlayer.isAds) EmergencyAmber else ParchmentText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_ads_button",
                modifier = Modifier.offset { placeOffset(HudControlId.ADS, szPx) },
                onClick = { controller.toggleAds() },
            )
        }

        // Reload
        layout[HudControlId.RELOAD]?.takeIf { it.visible }?.let { cfg ->
            val sz = (52 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "RLD",
                icon = Icons.Filled.Refresh,
                accent = if (hud.localPlayer.reloadTimer > 0f) EmergencyAmber else ParchmentText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_reload_button",
                modifier = Modifier.offset { placeOffset(HudControlId.RELOAD, szPx) },
                onClick = { controller.triggerReload() },
            )
        }

        // Melee / Shove
        layout[HudControlId.MELEE]?.takeIf { it.visible }?.let { cfg ->
            val sz = (52 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "SHV",
                icon = Icons.Filled.FlashOn,
                accent = ParchmentText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_melee_button",
                modifier = Modifier.offset { placeOffset(HudControlId.MELEE, szPx) },
                onClick = { controller.triggerMelee() },
            )
        }

        // Weapon Swap
        layout[HudControlId.SWAP]?.takeIf { it.visible }?.let { cfg ->
            val sz = (50 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "SWP",
                icon = Icons.Filled.SwapHoriz,
                accent = AshText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_swap_button",
                modifier = Modifier.offset { placeOffset(HudControlId.SWAP, szPx) },
                onClick = { controller.swapWeapon() },
            )
        }

        // Tactical / Sabotage Button (plus quick cycle dot)
        layout[HudControlId.SABOTAGE]?.takeIf { it.visible }?.let { cfg ->
            val sz = (54 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            val sab = hud.localPlayer.selectedSabotage
            val cd = hud.localPlayer.baitCooldown
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset { placeOffset(HudControlId.SABOTAGE, szPx) },
            ) {
                TapControlButton(
                    label = if (cd > 0f) "${cd.toInt()}s" else sab.label,
                    icon = Icons.Filled.Bolt,
                    accent = if (cd > 0f) AshText else TacticalCyan,
                    sizeDp = sz,
                    alpha = cfg.opacity,
                    tag = "hud_sabotage_button",
                    onClick = { controller.triggerSabotageOrTactical() },
                )
                Text(
                    "MODE",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmergencyAmber,
                    modifier = Modifier
                        .background(Color(0xB30B0E0D), RoundedCornerShape(3.dp))
                        .clickable { controller.cycleSabotage() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        // Sprint
        layout[HudControlId.SPRINT]?.takeIf { it.visible }?.let { cfg ->
            val sz = (50 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "RUN",
                icon = Icons.Filled.DirectionsRun,
                accent = if (hud.localPlayer.isSprinting) BiohazardAcid else ParchmentText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_sprint_button",
                modifier = Modifier.offset { placeOffset(HudControlId.SPRINT, szPx) },
                onClick = { controller.toggleSprint() },
            )
        }

        // Crouch
        layout[HudControlId.CROUCH]?.takeIf { it.visible }?.let { cfg ->
            val sz = (48 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "CRH",
                icon = Icons.Filled.Tune,
                accent = if (hud.localPlayer.isCrouching) EmergencyAmber else AshText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_crouch_button",
                modifier = Modifier.offset { placeOffset(HudControlId.CROUCH, szPx) },
                onClick = { controller.toggleCrouch() },
            )
        }

        // Context-Sensitive Interact / Buy Button
        val prompt = hud.interactPrompt
        if (prompt != null) {
            val cfg = layout[HudControlId.INTERACT]
            if (cfg != null && cfg.visible) {
                Surface(
                    color = Color(0xE61F180D),
                    border = BorderStroke(1.5.dp, EmergencyAmber),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .offset {
                            val wEst = with(density) { 190.dp.toPx() }
                            val hEst = with(density) { 48.dp.toPx() }
                            IntOffset((cfg.x * screenW - wEst / 2f).roundToInt(), (cfg.y * screenH - hEst / 2f).roundToInt())
                        }
                        .height(48.dp)
                        .testTag("hud_interact_button")
                        .clickable { controller.triggerInteract() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.PanTool, contentDescription = "Interact", tint = EmergencyAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(prompt, style = MaterialTheme.typography.labelLarge, color = EmergencyAmber)
                    }
                }
            }
        }

        // Pause Button
        layout[HudControlId.PAUSE]?.takeIf { it.visible }?.let { cfg ->
            val sz = (48 * cfg.scale).dp
            val szPx = with(density) { sz.toPx() }
            TapControlButton(
                label = "",
                icon = Icons.Filled.Pause,
                accent = ParchmentText,
                sizeDp = sz,
                alpha = cfg.opacity,
                tag = "hud_pause_button",
                modifier = Modifier.offset { placeOffset(HudControlId.PAUSE, szPx) },
                onClick = { controller.togglePause() },
            )
        }

        // 6. Pause Menu Overlay
        if (hud.isPaused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xC8070A09)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = BunkerConcrete,
                    border = BorderStroke(1.5.dp, EmergencyAmber.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.width(340.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("PAUSED · WAVE ${hud.round}", style = MaterialTheme.typography.headlineMedium, color = EmergencyAmber)
                        Button(
                            onClick = { controller.togglePause() },
                            colors = ButtonDefaults.buttonColors(containerColor = BiohazardAcid, contentColor = BunkerVoid),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("resume_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("RESUME", style = MaterialTheme.typography.labelLarge)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onOpenHudEditor,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("pause_hud_editor_button"),
                            ) {
                                Text("HUD LAYOUT")
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("pause_settings_button"),
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("SETTINGS")
                            }
                        }
                        OutlinedButton(
                            onClick = onExitMatch,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quit_match_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("EXIT TO COMMAND DECK", color = CriticalCrimson)
                        }
                    }
                }
            }
        }
    }
}

private class GameCanvasView(
    context: Context,
    private val controller: GameController,
) : View(context), Choreographer.FrameCallback {
    private var running = false
    private var lastFrameNs = 0L

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        lastFrameNs = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val targetFps = controller.settings.value.targetFps.coerceIn(30, 90)
        val minIntervalNs = 1_000_000_000L / targetFps
        if (lastFrameNs == 0L || (frameTimeNanos - lastFrameNs) >= (minIntervalNs * 0.85f).toLong()) {
            invalidate()
            lastFrameNs = frameTimeNanos
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private var lastDrawNs = 0L

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastDrawNs == 0L) 0.016f else (now - lastDrawNs) / 1_000_000_000f
        lastDrawNs = now
        controller.stepAndRender(canvas, width, height, dt)
    }
}

@Composable
private fun VirtualJoystick(
    sizeDp: androidx.compose.ui.unit.Dp,
    alpha: Float,
    modifier: Modifier = Modifier,
    onMove: (Float, Float) -> Unit,
) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val sizePx = with(LocalDensity.current) { sizeDp.toPx() }
    val maxRadius = sizePx * 0.34f

    Box(
        modifier = modifier
            .size(sizeDp)
            .alpha(alpha)
            .background(Color(0x55141A18), CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activeId: Long? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = if (activeId == null) {
                            event.changes.firstOrNull { it.pressed }
                        } else {
                            event.changes.firstOrNull { it.id.value == activeId }
                        }
                        if (change != null && change.pressed) {
                            activeId = change.id.value
                            val center = Offset(sizePx / 2f, sizePx / 2f)
                            val delta = change.position - center
                            val dist = hypot(delta.x, delta.y)
                            val clamped = if (dist > maxRadius) delta * (maxRadius / dist) else delta
                            knob = clamped
                            onMove(clamped.x / maxRadius, clamped.y / maxRadius)
                            change.consume()
                        } else {
                            activeId = null
                            knob = Offset.Zero
                            onMove(0f, 0f)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        ComposeCanvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = Color(0x8834443E), radius = size.minDimension / 2f - 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawCircle(color = Color(0x66F59E0B), radius = 16f, center = Offset(size.width / 2f + knob.x, size.height / 2f + knob.y))
            drawCircle(color = Color(0xCCF59E0B), radius = 10f, center = Offset(size.width / 2f + knob.x, size.height / 2f + knob.y))
        }
    }
}

@Composable
private fun HoldControlButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    sizeDp: androidx.compose.ui.unit.Dp,
    alpha: Float,
    tag: String,
    modifier: Modifier = Modifier,
    onHoldChange: (Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Surface(
        color = if (pressed) accent.copy(alpha = 0.55f) else Color(0x99161D1B),
        border = BorderStroke(if (pressed) 2.dp else 1.5.dp, accent.copy(alpha = 0.9f)),
        shape = CircleShape,
        modifier = modifier
            .size(sizeDp.coerceAtLeast(48.dp))
            .alpha(alpha)
            .testTag(tag)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val anyDown = event.changes.any { it.pressed }
                        if (anyDown != pressed) {
                            pressed = anyDown
                            onHoldChange(anyDown)
                        }
                        if (anyDown) event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = label, tint = if (pressed) BunkerVoid else accent, modifier = Modifier.size(26.dp))
            if (label.isNotEmpty()) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (pressed) BunkerVoid else accent)
            }
        }
    }
}

@Composable
private fun TapControlButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    sizeDp: androidx.compose.ui.unit.Dp,
    alpha: Float,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = Color(0x99141A18),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.72f)),
        shape = CircleShape,
        modifier = modifier
            .size(sizeDp.coerceAtLeast(48.dp))
            .alpha(alpha)
            .testTag(tag)
            .clickable(onClick = onClick),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = label.ifEmpty { "Button" }, tint = accent, modifier = Modifier.size(20.dp))
            if (label.isNotEmpty()) {
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = accent)
            }
        }
    }
}

@Composable
private fun MiniRadar(controller: GameController, hud: HudSnapshot) {
    val grid = controller.grid
    val p = hud.localPlayer
    Surface(
        color = Color(0xBB0A0F0E),
        border = BorderStroke(1.dp, BunkerLine),
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.size(72.dp),
    ) {
        ComposeCanvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            val cellW = size.width / BunkerMap.WIDTH
            val cellH = size.height / BunkerMap.HEIGHT
            for (y in 0 until BunkerMap.HEIGHT) {
                for (x in 0 until BunkerMap.WIDTH) {
                    if (BunkerMap.isOpaque(grid[y][x])) {
                        drawRect(
                            color = Color(0xFF3A4B44),
                            topLeft = Offset(x * cellW, y * cellH),
                            size = Size(cellW + 0.5f, cellH + 0.5f),
                        )
                    }
                }
            }
            // Objective ping
            hud.objectivePos?.let { (ox, oy) ->
                drawCircle(color = BiohazardAcid, radius = 3.2f, center = Offset(ox * cellW, oy * cellH))
            }
            // Zombies
            hud.zombieDots.forEach { (zx, zy) ->
                drawCircle(color = CriticalCrimson, radius = 2.0f, center = Offset(zx * cellW, zy * cellH))
            }
            // Remote / bot players
            hud.otherPlayers.forEach { op ->
                if (!op.isDead) {
                    drawCircle(
                        color = if (op.team == Team.ALPHA) TacticalCyan else EmergencyAmber,
                        radius = 2.4f,
                        center = Offset(op.x * cellW, op.y * cellH),
                    )
                }
            }
            // Local player dot + look chevron
            val px = p.x * cellW
            val py = p.y * cellH
            drawLine(
                color = EmergencyAmber,
                start = Offset(px, py),
                end = Offset(px + cos(p.yaw) * 8f, py + sin(p.yaw) * 8f),
                strokeWidth = 2f,
            )
            drawCircle(color = ParchmentText, radius = 2.6f, center = Offset(px, py))
        }
    }
}
