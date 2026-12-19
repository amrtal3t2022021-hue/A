package com.example.game

import android.app.Application
import android.graphics.Canvas
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.game.audio.CombatAudioEngine
import com.example.game.engine.BunkerMap
import com.example.game.engine.RaycasterRenderer
import com.example.game.engine.RenderFrameInput
import com.example.game.input.GyroscopeController
import com.example.game.lan.LanMultiplayerManager
import com.example.game.lan.LanSessionState
import com.example.game.lan.RemotePacket
import com.example.game.model.AppScreen
import com.example.game.model.CareerStats
import com.example.game.model.FloatingCallout
import com.example.game.model.GameMode
import com.example.game.model.GameSettings
import com.example.game.model.GriefSabotageType
import com.example.game.model.Interactable
import com.example.game.model.InteractableType
import com.example.game.model.MatchSummary
import com.example.game.model.PerkType
import com.example.game.model.PlayerState
import com.example.game.model.StoryStage
import com.example.game.model.Team
import com.example.game.model.WeaponId
import com.example.game.model.WeaponSlot
import com.example.game.model.WorldHazard
import com.example.game.model.ZombieEntity
import com.example.game.model.ZombieType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class HudSnapshot(
    val mode: GameMode = GameMode.STORY_SOLO,
    val round: Int = 1,
    val zombiesRemaining: Int = 0,
    val powerOn: Boolean = false,
    val terminalsActivated: Int = 0,
    val storyStage: StoryStage = StoryStage.BREACH_BUNKER,
    val extractionOpen: Boolean = false,
    val extractionProgress: Float = 0f,
    val localPlayer: PlayerState = PlayerState("local", "OPERATOR-1"),
    val otherPlayers: List<PlayerState> = emptyList(),
    val nearbyInteractable: Interactable? = null,
    val interactPrompt: String? = null,
    val bossName: String? = null,
    val bossHpRatio: Float = 0f,
    val callout: FloatingCallout? = null,
    val isPaused: Boolean = false,
    val fps: Int = 60,
    val timeSec: Float = 0f,
    val alphaAlive: Int = 1,
    val bravoAlive: Int = 0,
    val bannerMessage: String? = null,
    val zombieDots: List<Pair<Float, Float>> = emptyList(),
    val objectivePos: Pair<Float, Float>? = null,
)

class GameController(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    val audio = CombatAudioEngine(application)
    val lanManager = LanMultiplayerManager(application)
    private val renderer = RaycasterRenderer(application)

    private val _screen = MutableStateFlow(AppScreen.MENU)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _settings = MutableStateFlow(GameSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _stats = MutableStateFlow(CareerStats())
    val stats: StateFlow<CareerStats> = _stats.asStateFlow()

    private val _hud = MutableStateFlow(HudSnapshot())
    val hud: StateFlow<HudSnapshot> = _hud.asStateFlow()

    private val _debrief = MutableStateFlow<MatchSummary?>(null)
    val debrief: StateFlow<MatchSummary?> = _debrief.asStateFlow()

    private var returnScreenFromSettings: AppScreen = AppScreen.MENU
    private var returnScreenFromEditor: AppScreen = AppScreen.SETTINGS

    val lanState: StateFlow<LanSessionState> = lanManager.state

    // Live simulation state (mutated on render/sim loop for silky zero-jank performance)
    @Volatile var grid: Array<IntArray> = BunkerMap.buildInitialGrid()
    @Volatile var interactables: MutableList<Interactable> = BunkerMap.buildInitialInteractables().toMutableList()
    @Volatile var zombies: MutableList<ZombieEntity> = mutableListOf()
    @Volatile var hazards: MutableList<WorldHazard> = mutableListOf()
    @Volatile var localPlayer: PlayerState = PlayerState("local", "OPERATOR-1")
    @Volatile var otherPlayers: MutableList<PlayerState> = mutableListOf()

    private var currentMode = GameMode.STORY_SOLO
    private var round = 1
    private var zombiesToSpawn = 0
    private var spawnTimer = 0f
    private var interRoundTimer = 0f
    private var powerOn = false
    private var terminalsDone = 0
    private var storyStage = StoryStage.BREACH_BUNKER
    private var extractionOpen = false
    private var extractionHoldSec = 0f
    private var bossSpawned = false
    private var bossDefeated = false
    private var matchTimeSec = 0f
    private var isPaused = false
    private var matchEnded = false
    private var nextZombieId = 1
    private var nextHazardId = 1
    private var nextCalloutId = 1
    private var intelFoundThisMatch = mutableSetOf<String>()

    private var hitMarkerAlpha = 0f
    private var hitMarkerHeadshot = false
    private var screenShake = 0f
    private var activeCallout: FloatingCallout? = null
    private var bannerText: String? = null
    private var bannerTimer = 0f
    private var hudPublishAccum = 0f
    private var lanBroadcastAccum = 0f
    private var fpsAccum = 0f
    private var fpsFrames = 0
    private var lastFps = 60
    private var lastGrowlTime = 0f

    // Continuous input state written by touch controls & gyro
    @Volatile var moveInputX = 0f
    @Volatile var moveInputY = 0f
    @Volatile var isFiring = false
    @Volatile private var pendingYawDelta = 0f
    @Volatile private var pendingPitchDelta = 0f
    @Volatile private var pendingGyroYaw = 0f
    @Volatile private var pendingGyroPitch = 0f

    private val gyroController = GyroscopeController(application) { yDelta, pDelta ->
        val s = _settings.value
        if (s.gyroEnabled && _screen.value == AppScreen.PLAYING && !isPaused) {
            val sens = s.gyroSensitivity * if (localPlayer.isAds) s.adsSensitivityMult else 1f
            pendingGyroYaw += yDelta * sens * 1.15f
            pendingGyroPitch += pDelta * sens * 0.9f * (if (s.invertY) -1f else 1f)
        }
    }

    val isGyroSupported: Boolean get() = gyroController.isSupported

    init {
        audio.bindSettings { _settings.value }
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { loaded ->
                _settings.value = loaded
                gyroController.setEnabled(loaded.gyroEnabled && _screen.value == AppScreen.PLAYING)
            }
        }
        viewModelScope.launch {
            settingsRepo.careerStatsFlow.collect { loaded ->
                _stats.value = loaded
            }
        }
        lanManager.onGameStartReceived = { mode ->
            viewModelScope.launch {
                startMatch(mode)
            }
        }
        lanManager.onRemoteEventReceived = { packet ->
            handleRemotePacket(packet)
        }
    }

    fun navigateTo(target: AppScreen) {
        if (target == AppScreen.SETTINGS && _screen.value != AppScreen.HUD_EDITOR) {
            returnScreenFromSettings = _screen.value
        }
        if (target == AppScreen.HUD_EDITOR) {
            returnScreenFromEditor = _screen.value
        }
        _screen.value = target
        val playing = target == AppScreen.PLAYING
        gyroController.setEnabled(playing && _settings.value.gyroEnabled)
        if (playing) {
            audio.startAmbience()
        } else {
            audio.stopAmbience()
            isFiring = false
            moveInputX = 0f
            moveInputY = 0f
        }
    }

    fun navigateBackFromSettings() {
        navigateTo(returnScreenFromSettings)
    }

    fun navigateBackFromEditor() {
        navigateTo(returnScreenFromEditor)
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        gyroController.setEnabled(updated.gyroEnabled && _screen.value == AppScreen.PLAYING)
        viewModelScope.launch {
            settingsRepo.saveSettings(updated)
        }
    }

    fun startMatch(mode: GameMode) {
        currentMode = mode
        grid = BunkerMap.buildInitialGrid()
        interactables = BunkerMap.buildInitialInteractables().toMutableList()
        zombies.clear()
        hazards.clear()
        otherPlayers.clear()
        intelFoundThisMatch.clear()

        round = 1
        powerOn = mode == GameMode.GRIEF_BOTS || mode == GameMode.GRIEF_LAN
        terminalsDone = 0
        storyStage = StoryStage.BREACH_BUNKER
        extractionOpen = false
        extractionHoldSec = 0f
        bossSpawned = false
        bossDefeated = false
        matchTimeSec = 0f
        isPaused = false
        matchEnded = false
        hitMarkerAlpha = 0f
        screenShake = 0f
        activeCallout = null
        moveInputX = 0f
        moveInputY = 0f
        isFiring = false

        val callsign = _settings.value.callsign.ifBlank { "OPERATOR-1" }
        val localTeam = if (mode == GameMode.GRIEF_LAN) lanManager.state.value.localTeam else Team.ALPHA
        val spawn = if (localTeam == Team.BRAVO) BunkerMap.bravoSpawn else BunkerMap.alphaSpawn

        localPlayer = PlayerState(
            id = if (lanManager.state.value.isHosting) "host" else "local_${callsign.hashCode()}",
            callsign = callsign,
            team = localTeam,
            isLocal = true,
            x = spawn.first,
            y = spawn.second,
            yaw = if (localTeam == Team.BRAVO) PI.toFloat() else 0f,
            points = if (mode.name.startsWith("GRIEF")) 1000 else 500,
            weapons = listOf(
                WeaponSlot(WeaponId.M9_SIDEARM, WeaponId.M9_SIDEARM.magSize, 72),
                WeaponSlot(WeaponId.PP19_SMG, WeaponId.PP19_SMG.magSize, 96),
            ).let { if (mode.name.startsWith("GRIEF")) it else listOf(it.first()) },
        )

        // Populate rival bots for Grief Bots mode OR remote LAN peers
        if (mode == GameMode.GRIEF_BOTS) {
            // Open courtyard->barracks->atrium gates so Grief arena flows immediately
            openDoorById("door_main_gate")
            openDoorById("door_atrium")
            otherPlayers.add(
                PlayerState(
                    id = "bot_bravo_1",
                    callsign = "VIPER-BOT",
                    team = Team.BRAVO,
                    isLocal = false,
                    isBot = true,
                    x = BunkerMap.bravoSpawn.first,
                    y = BunkerMap.bravoSpawn.second,
                    yaw = PI.toFloat(),
                    health = 110f,
                    maxHealth = 110f,
                    points = 1000,
                    weapons = listOf(WeaponSlot(WeaponId.AK74_RIFLE, 30, 180)),
                )
            )
            otherPlayers.add(
                PlayerState(
                    id = "bot_alpha_2",
                    callsign = "GHOST-BOT",
                    team = Team.ALPHA,
                    isLocal = false,
                    isBot = true,
                    x = BunkerMap.alphaSpawn.first + 1.2f,
                    y = BunkerMap.alphaSpawn.second - 1.2f,
                    yaw = 0f,
                    health = 100f,
                    maxHealth = 100f,
                    points = 800,
                    weapons = listOf(WeaponSlot(WeaponId.PP19_SMG, 48, 192)),
                )
            )
        } else if (mode == GameMode.STORY_LAN || mode == GameMode.GRIEF_LAN) {
            if (mode == GameMode.GRIEF_LAN) {
                openDoorById("door_main_gate")
                openDoorById("door_atrium")
            }
            lanManager.state.value.peers.forEach { peer ->
                if (peer.callsign != callsign) {
                    val ps = if (peer.team == Team.BRAVO) BunkerMap.bravoSpawn else BunkerMap.alphaSpawn
                    otherPlayers.add(
                        PlayerState(
                            id = peer.id,
                            callsign = peer.callsign,
                            team = peer.team,
                            isLocal = false,
                            x = ps.first + 0.8f,
                            y = ps.second,
                        )
                    )
                }
            }
        }

        beginRound(1)
        showBanner(
            when (mode) {
                GameMode.STORY_SOLO, GameMode.STORY_LAN -> "BREACH THE BUNKER · RESTORE POWER"
                GameMode.GRIEF_BOTS, GameMode.GRIEF_LAN -> "GRIEF MODE · SABOTAGE RIVALS TO SURVIVE"
            },
            duration = 3.8f,
        )
        publishHudSnapshot()
        navigateTo(AppScreen.PLAYING)
    }

    private fun beginRound(newRound: Int) {
        round = newRound
        zombiesToSpawn = 5 + newRound * 3 + if (otherPlayers.isNotEmpty()) 2 else 0
        spawnTimer = 0.6f
        audio.playRoundStart()
        if (newRound > 1) {
            showBanner("WAVE $newRound INBOUND", 2.4f)
        }
    }

    fun togglePause() {
        isPaused = !isPaused
        isFiring = false
        moveInputX = 0f
        moveInputY = 0f
        publishHudSnapshot()
    }

    fun addLookDelta(dxPixels: Float, dyPixels: Float) {
        val s = _settings.value
        val adsMult = if (localPlayer.isAds) s.adsSensitivityMult else 1f
        val sensX = 0.0042f * s.lookSensitivityX * adsMult
        val sensY = 0.0028f * s.lookSensitivityY * adsMult * (if (s.invertY) -1f else 1f)
        pendingYawDelta += dxPixels * sensX
        pendingPitchDelta -= dyPixels * sensY
    }

    fun toggleAds() {
        localPlayer = localPlayer.copy(isAds = !localPlayer.isAds)
        publishHudSnapshot()
    }

    fun setAds(active: Boolean) {
        localPlayer = localPlayer.copy(isAds = active)
    }

    fun toggleSprint() {
        localPlayer = localPlayer.copy(isSprinting = !localPlayer.isSprinting)
        publishHudSnapshot()
    }

    fun setSprint(active: Boolean) {
        localPlayer = localPlayer.copy(isSprinting = active)
    }

    fun toggleCrouch() {
        localPlayer = localPlayer.copy(isCrouching = !localPlayer.isCrouching)
        publishHudSnapshot()
    }

    fun triggerReload() {
        val p = localPlayer
        if (p.isDowned || p.reloadTimer > 0f) return
        val slot = p.activeWeapon
        if (slot.ammoInMag >= slot.id.magSize || slot.ammoReserve <= 0) return
        val speedMult = if (p.perks.contains(PerkType.SPEED_RELOAD)) 0.52f else 1f
        localPlayer = p.copy(reloadTimer = slot.id.reloadSec * speedMult)
        audio.playReload()
        publishHudSnapshot()
    }

    fun swapWeapon() {
        val p = localPlayer
        if (p.weapons.size < 2) return
        localPlayer = p.copy(activeSlot = (p.activeSlot + 1) % p.weapons.size, reloadTimer = 0f, isAds = false)
        audio.playReload()
        publishHudSnapshot()
    }

    fun cycleSabotage() {
        val values = GriefSabotageType.entries
        val nextIdx = (values.indexOf(localPlayer.selectedSabotage) + 1) % values.size
        localPlayer = localPlayer.copy(selectedSabotage = values[nextIdx])
        postCallout("TACTICAL: ${values[nextIdx].label}", 0xFFF59E0B.toInt())
        publishHudSnapshot()
    }

    fun triggerSabotageOrTactical() {
        val p = localPlayer
        if (p.isDowned || p.baitCooldown > 0f) return
        val sab = p.selectedSabotage
        if (p.points < sab.cost) {
            postCallout("NEED ${sab.cost} PTS", 0xFFEF4444.toInt())
            return
        }
        when (sab) {
            GriefSabotageType.PHEROMONE_BAIT -> {
                // Throw bait 3.5 tiles ahead (or toward rival if Grief)
                val targetRival = otherPlayers.firstOrNull { it.team != p.team && !it.isDead }
                val bx = if (targetRival != null) targetRival.x else (p.x + cos(p.yaw) * 3.5f)
                val by = if (targetRival != null) targetRival.y else (p.y + sin(p.yaw) * 3.5f)
                hazards.add(WorldHazard(nextHazardId++, "BAIT", bx, by, p.team, 10f, 9f))
                postCallout("Z-BAIT DEPLOYED!", 0xFFEF4444.toInt())
            }
            GriefSabotageType.LOCKDOWN_PULSE -> {
                // Stun nearby zombies & rival players briefly
                otherPlayers.replaceAll { op ->
                    if (op.team != p.team && !op.isDead) op.copy(stunTimer = 3.2f) else op
                }
                zombies.replaceAll { z ->
                    if (hypot(z.x - p.x, z.y - p.y) < 7.5f) z.copy(staggerTimer = 2.0f) else z
                }
                audio.playPowerOn()
                postCallout("LOCKDOWN PULSE!", 0xFF38BDF8.toInt())
            }
            GriefSabotageType.SHOCK_TRAP -> {
                val tx = p.x + cos(p.yaw) * 2.2f
                val ty = p.y + sin(p.yaw) * 2.2f
                hazards.add(WorldHazard(nextHazardId++, "SHOCK", tx, ty, p.team, 11f, 3.0f))
                postCallout("SHOCK TRAP SET!", 0xFF38BDF8.toInt())
            }
        }
        localPlayer = p.copy(
            points = p.points - sab.cost,
            baitCooldown = sab.cooldownSec,
            sabotageCount = p.sabotageCount + 1,
        )
        audio.playBuy()
        if (lanManager.state.value.isConnected) {
            lanManager.sendReliableEvent(
                "SABOTAGE",
                JSONObject().put("kind", sab.name).put("team", p.team.name),
            )
        }
        publishHudSnapshot()
    }

    fun triggerMelee() {
        val p = localPlayer
        if (p.isDowned || p.meleeCooldown > 0f) return
        localPlayer = p.copy(meleeCooldown = 0.65f, meleeSwingTimer = 0.25f)
        audio.playMelee()

        val dirX = cos(p.yaw)
        val dirY = sin(p.yaw)
        var hitAny = false
        for (i in zombies.indices) {
            val z = zombies[i]
            val dx = z.x - p.x
            val dy = z.y - p.y
            val dist = hypot(dx, dy)
            if (dist < 2.2f) {
                val dot = (dx / max(0.01f, dist)) * dirX + (dy / max(0.01f, dist)) * dirY
                if (dot > 0.35f) {
                    val dmg = 115f
                    val newHp = z.hp - dmg
                    hitAny = true
                    if (newHp <= 0f) {
                        awardKill(z, false, isMelee = true)
                    } else {
                        zombies[i] = z.copy(
                            hp = newHp,
                            x = z.x + dirX * 0.45f,
                            y = z.y + dirY * 0.45f,
                            hitFlashTimer = 0.16f,
                            staggerTimer = 0.45f,
                        )
                    }
                }
            }
        }
        zombies.removeAll { it.hp <= 0f }

        // Shove rival in Grief mode!
        if (currentMode.name.startsWith("GRIEF")) {
            otherPlayers.replaceAll { op ->
                if (op.team != p.team && !op.isDead && hypot(op.x - p.x, op.y - p.y) < 2.4f) {
                    hitAny = true
                    postCallout("SHOVED ${op.callsign}!", 0xFFF59E0B.toInt())
                    op.copy(stunTimer = 1.6f, x = (op.x + dirX * 0.5f).coerceIn(1.5f, 30.5f))
                } else op
            }
        }
        if (hitAny) {
            hitMarkerAlpha = 1f
            hitMarkerHeadshot = false
            screenShake = max(screenShake, 6f)
        }
    }

    fun triggerInteract() {
        val near = findNearestInteractable() ?: return
        val p = localPlayer
        when (near.type) {
            InteractableType.DOOR -> {
                if (near.isUnlocked) return
                if (p.points < near.cost) {
                    postCallout("NEED ${near.cost} PTS", 0xFFEF4444.toInt()); return
                }
                localPlayer = p.copy(points = p.points - near.cost)
                openDoorById(near.id)
                audio.playBuy()
                postCallout("${near.label} OPENED", 0xFF84CC16.toInt())
                if (near.id == "door_main_gate" && storyStage == StoryStage.BREACH_BUNKER) {
                    storyStage = StoryStage.RESTORE_POWER
                    showBanner("POWER VAULT LOCATED · NORTH-EAST WING", 3.4f)
                }
                if (lanManager.state.value.isConnected) {
                    lanManager.sendReliableEvent("DOOR_OPEN", JSONObject().put("id", near.id))
                }
            }

            InteractableType.BARRICADE -> {
                if (near.boards >= near.maxBoards) return
                val idx = interactables.indexOfFirst { it.id == near.id }
                if (idx >= 0) {
                    interactables[idx] = near.copy(boards = near.boards + 1)
                    localPlayer = p.copy(points = p.points + 20)
                    audio.playBuy()
                    postCallout("+20 REPAIRED", 0xFFF59E0B.toInt())
                }
            }

            InteractableType.WALL_BUY -> {
                val wId = near.weaponId ?: return
                val ownedIdx = p.weapons.indexOfFirst { it.id == wId }
                val cost = if (ownedIdx >= 0) wId.wallBuyCost / 2 else wId.wallBuyCost
                if (p.points < cost) {
                    postCallout("NEED $cost PTS", 0xFFEF4444.toInt()); return
                }
                val updatedWeapons = if (ownedIdx >= 0) {
                    p.weapons.mapIndexed { i, sl -> if (i == ownedIdx) sl.copy(ammoReserve = wId.reserveMax) else sl }
                } else {
                    if (p.weapons.size < 2) p.weapons + WeaponSlot(wId, wId.magSize, wId.reserveMax)
                    else p.weapons.mapIndexed { i, sl -> if (i == p.activeSlot) WeaponSlot(wId, wId.magSize, wId.reserveMax) else sl }
                }
                localPlayer = p.copy(
                    points = p.points - cost,
                    weapons = updatedWeapons,
                    activeSlot = if (ownedIdx >= 0) ownedIdx else (updatedWeapons.size - 1).coerceAtMost(p.activeSlot.coerceAtLeast(if (p.weapons.size < 2) 1 else 0)),
                    reloadTimer = 0f,
                )
                audio.playBuy()
                postCallout("${wId.shortName} READY", 0xFF84CC16.toInt())
            }

            InteractableType.MYSTERY_BOX -> {
                if (p.points < near.cost) {
                    postCallout("NEED ${near.cost} PTS", 0xFFEF4444.toInt()); return
                }
                val pool = listOf(WeaponId.AK74_RIFLE, WeaponId.TRENCH_SHOTGUN, WeaponId.PP19_SMG, WeaponId.RPK_LMG, WeaponId.TESLA_PROTO)
                val roll = pool.random()
                val updated = if (p.weapons.size < 2) p.weapons + WeaponSlot(roll, roll.magSize, roll.reserveMax)
                else p.weapons.mapIndexed { i, sl -> if (i == p.activeSlot) WeaponSlot(roll, roll.magSize, roll.reserveMax) else sl }
                localPlayer = p.copy(points = p.points - near.cost, weapons = updated, activeSlot = if (p.weapons.size < 2) 1 else p.activeSlot, reloadTimer = 0f)
                audio.playBuy()
                postCallout("CRATE: ${roll.shortName}!", if (roll == WeaponId.TESLA_PROTO) 0xFF84CC16.toInt() else 0xFFF59E0B.toInt())
            }

            InteractableType.PERK_MACHINE -> {
                val perk = near.perkType ?: return
                if (!powerOn && perk != PerkType.QUICK_REVIVE) {
                    postCallout("RESTORE POWER FIRST", 0xFFEF4444.toInt()); return
                }
                if (p.perks.contains(perk)) {
                    postCallout("PERK ACTIVE", 0xFF84CC16.toInt()); return
                }
                if (p.points < perk.cost) {
                    postCallout("NEED ${perk.cost} PTS", 0xFFEF4444.toInt()); return
                }
                val newMaxHp = if (perk == PerkType.JUGG_ARMOR) 175f else p.maxHealth
                localPlayer = p.copy(
                    points = p.points - perk.cost,
                    perks = p.perks + perk,
                    maxHealth = newMaxHp,
                    health = newMaxHp,
                )
                audio.playBuy()
                postCallout("${perk.title.uppercase()}!", perk.color)
            }

            InteractableType.POWER_SWITCH -> {
                if (powerOn) return
                powerOn = true
                audio.playPowerOn()
                localPlayer = p.copy(points = p.points + 500)
                if (storyStage.ordinal <= StoryStage.RESTORE_POWER.ordinal) {
                    storyStage = StoryStage.ACTIVATE_TERMINALS
                }
                showBanner("MAIN POWER RESTORED · ACTIVATE 3 TERMINALS", 4.0f)
                if (lanManager.state.value.isConnected) {
                    lanManager.sendReliableEvent("POWER_ON", JSONObject())
                }
            }

            InteractableType.TERMINAL -> {
                if (!powerOn) {
                    postCallout("POWER REQUIRED", 0xFFEF4444.toInt()); return
                }
                if (near.isActive) return
                val idx = interactables.indexOfFirst { it.id == near.id }
                if (idx >= 0) {
                    interactables[idx] = near.copy(isActive = true)
                    terminalsDone++
                    localPlayer = p.copy(points = p.points + 400)
                    audio.playPowerOn()
                    // Spawn small lockdown surge
                    repeat(3) { spawnZombie(forceType = if (it == 0) ZombieType.HAZMAT else ZombieType.RUNNER) }
                    if (terminalsDone >= 3) {
                        storyStage = StoryStage.UNLOCK_EXTRACTION
                        showBanner("ALL TERMINALS ONLINE · OPEN HELIPAD GATE", 4.2f)
                    } else {
                        showBanner("TERMINAL $terminalsDone / 3 ACTIVATED", 3.0f)
                    }
                    if (lanManager.state.value.isConnected) {
                        lanManager.sendReliableEvent("TERMINAL_ON", JSONObject().put("id", near.id))
                    }
                }
            }

            InteractableType.EXTRACTION_GATE -> {
                if (terminalsDone < 3 && currentMode.name.startsWith("STORY")) {
                    postCallout("ACTIVATE 3 TERMINALS FIRST", 0xFFEF4444.toInt()); return
                }
                if (near.isUnlocked) return
                openDoorById(near.id)
                extractionOpen = true
                audio.playPowerOn()
                if (!bossSpawned) {
                    bossSpawned = true
                    storyStage = StoryStage.BOSS_FIGHT
                    spawnZombie(forceType = ZombieType.SPECIMEN_09_BOSS, at = BunkerMap.bossSpawn)
                    audio.playZombieGrowl(isBoss = true)
                    showBanner("WARNING: SPECIMEN-09 BREACHED COURTYARD", 4.5f)
                }
            }

            InteractableType.ELECTRIC_TRAP -> {
                if (!powerOn) {
                    postCallout("POWER REQUIRED", 0xFFEF4444.toInt()); return
                }
                if (p.points < near.cost) {
                    postCallout("NEED ${near.cost} PTS", 0xFFEF4444.toInt()); return
                }
                localPlayer = p.copy(points = p.points - near.cost)
                hazards.add(WorldHazard(nextHazardId++, "SHOCK", near.x, near.y, p.team, 14f, 3.2f))
                audio.playPowerOn()
                postCallout("TRAP ENGAGED", 0xFF38BDF8.toInt())
            }

            InteractableType.INTEL_LOG -> {
                val id = near.intelId ?: return
                val idx = interactables.indexOfFirst { it.id == near.id }
                if (idx >= 0) interactables[idx] = near.copy(isActive = true)
                intelFoundThisMatch.add(id)
                localPlayer = p.copy(points = p.points + 250)
                audio.playBuy()
                postCallout("INTEL ACQUIRED +250", 0xFFFDE047.toInt())
                viewModelScope.launch { settingsRepo.unlockIntel(id) }
            }

            InteractableType.REVIVE_ALLY -> Unit
        }
        publishHudSnapshot()
    }

    private fun openDoorById(id: String) {
        val idx = interactables.indexOfFirst { it.id == id }
        if (idx < 0) return
        val door = interactables[idx]
        interactables[idx] = door.copy(isUnlocked = true, isActive = true)
        door.linkedDoorTiles.forEach { (tx, ty) ->
            if (tx in 0 until BunkerMap.WIDTH && ty in 0 until BunkerMap.HEIGHT) {
                grid[ty][tx] = if (tx <= 10) BunkerMap.TILE_FLOOR_COURTYARD else BunkerMap.TILE_FLOOR_INDOOR
            }
        }
    }

    /**
     * Called directly by the GameCanvasView render loop at 30/60/90 Hz.
     * Advances simulation with fixed safe dt clamping and paints the 2.5D frame.
     */
    fun stepAndRender(canvas: Canvas, viewW: Int, viewH: Int, dtRaw: Float) {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        fpsAccum += dt
        fpsFrames++
        if (fpsAccum >= 0.5f) {
            lastFps = (fpsFrames / fpsAccum).toInt()
            fpsAccum = 0f
            fpsFrames = 0
        }

        if (!isPaused && !matchEnded) {
            stepSimulation(dt)
        }

        val shakeAmp = screenShake * _settings.value.screenShake
        val shakeX = if (shakeAmp > 0.1f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f
        val shakeY = if (shakeAmp > 0.1f) (Random.nextFloat() * 2f - 1f) * shakeAmp else 0f

        renderer.render(
            canvas,
            viewW,
            viewH,
            RenderFrameInput(
                grid = grid,
                player = localPlayer,
                remotePlayers = otherPlayers,
                zombies = zombies,
                interactables = interactables,
                hazards = hazards,
                powerOn = powerOn,
                extractionOpen = extractionOpen,
                settings = _settings.value,
                timeSec = matchTimeSec,
                hitMarkerAlpha = hitMarkerAlpha,
                hitMarkerHeadshot = hitMarkerHeadshot,
                screenShakeX = shakeX,
                screenShakeY = shakeY,
                bossEntity = zombies.firstOrNull { it.type == ZombieType.SPECIMEN_09_BOSS },
            ),
        )

        hudPublishAccum += dt
        if (hudPublishAccum >= 0.06f) {
            hudPublishAccum = 0f
            publishHudSnapshot()
        }

        if (lanManager.state.value.isConnected) {
            lanBroadcastAccum += dt
            if (lanBroadcastAccum >= 0.08f) {
                lanBroadcastAccum = 0f
                val p = localPlayer
                val snap = JSONObject()
                    .put("type", "SNAP")
                    .put("id", p.id)
                    .put("callsign", p.callsign)
                    .put("team", p.team.name)
                    .put("x", p.x.toDouble())
                    .put("y", p.y.toDouble())
                    .put("yaw", p.yaw.toDouble())
                    .put("hp", p.health.toDouble())
                    .put("downed", p.isDowned)
                    .put("dead", p.isDead)
                    .toString()
                lanManager.broadcastUdpSnapshot(snap)
            }
        }
    }

    private fun stepSimulation(dt: Float) {
        matchTimeSec += dt
        hitMarkerAlpha = (hitMarkerAlpha - dt * 3.8f).coerceAtLeast(0f)
        screenShake = (screenShake - dt * 26f).coerceAtLeast(0f)
        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) bannerText = null
        }

        // Apply look + gyro deltas
        val dyaw = pendingYawDelta + pendingGyroYaw
        val dpitch = pendingPitchDelta + pendingGyroPitch
        pendingYawDelta = 0f
        pendingPitchDelta = 0f
        pendingGyroYaw = 0f
        pendingGyroPitch = 0f

        var p = localPlayer
        val stunSlow = if (p.stunTimer > 0f) 0.35f else 1f
        val newYaw = p.yaw + dyaw
        val newPitch = (p.pitch + dpitch).coerceIn(-0.48f, 0.48f)

        // Move relative to yaw
        val moveMag = hypot(moveInputX, moveInputY).coerceAtMost(1f)
        val speedBase = when {
            p.isDowned -> 0.9f
            p.isCrouching -> 2.1f
            p.isSprinting && !p.isAds && moveInputY < -0.25f -> 4.45f
            p.isAds -> 2.25f
            else -> 3.35f
        } * stunSlow

        val forward = -moveInputY
        val strafe = moveInputX
        val vx = (cos(newYaw) * forward - sin(newYaw) * strafe) * speedBase * dt
        val vy = (sin(newYaw) * forward + cos(newYaw) * strafe) * speedBase * dt

        val (nx, ny) = resolveMovement(p.x, p.y, vx, vy, 0.28f)
        val bobAdd = if (moveMag > 0.1f && !p.isDowned) dt * (if (p.isSprinting) 13f else 9.5f) * moveMag else 0f

        // Reload completion
        var weapons = p.weapons
        var reloadTimer = (p.reloadTimer - dt).coerceAtLeast(0f)
        if (p.reloadTimer > 0f && reloadTimer == 0f) {
            val slot = p.activeWeapon
            val needed = slot.id.magSize - slot.ammoInMag
            val take = min(needed, slot.ammoReserve)
            weapons = weapons.mapIndexed { i, sl ->
                if (i == p.activeSlot) sl.copy(ammoInMag = sl.ammoInMag + take, ammoReserve = sl.ammoReserve - take) else sl
            }
        }

        // Health regeneration
        var hp = p.health
        var hitFlash = (p.hitFlashTimer - dt).coerceAtLeast(0f)
        if (!p.isDowned && hitFlash == 0f && hp < p.maxHealth) {
            hp = (hp + dt * 6.5f).coerceAtMost(p.maxHealth)
        }

        // Bleedout or auto-revive with Quick Revive perk
        var downed = p.isDowned
        var dead = p.isDead
        var bleed = p.bleedOutTimer
        var perks = p.perks
        if (downed) {
            if (perks.contains(PerkType.QUICK_REVIVE) && currentMode == GameMode.STORY_SOLO) {
                downed = false
                hp = p.maxHealth
                perks = perks - PerkType.QUICK_REVIVE
                postCallout("FIELD MED REVIVE!", 0xFF84CC16.toInt())
            } else {
                bleed -= dt
                if (bleed <= 0f) {
                    dead = true
                    endMatch(victory = false, winnerTeam = if (p.team == Team.ALPHA) Team.BRAVO else Team.ALPHA, subtitle = "Operator Down in Sector 19")
                    return
                }
            }
        }

        localPlayer = p.copy(
            x = nx,
            y = ny,
            yaw = newYaw,
            pitch = newPitch,
            bobPhase = p.bobPhase + bobAdd,
            weapons = weapons,
            reloadTimer = reloadTimer,
            fireCooldown = (p.fireCooldown - dt).coerceAtLeast(0f),
            meleeCooldown = (p.meleeCooldown - dt).coerceAtLeast(0f),
            meleeSwingTimer = (p.meleeSwingTimer - dt).coerceAtLeast(0f),
            recoilOffset = (p.recoilOffset - dt * 6.8f).coerceAtLeast(0f),
            muzzleFlashTimer = (p.muzzleFlashTimer - dt).coerceAtLeast(0f),
            hitFlashTimer = hitFlash,
            stunTimer = (p.stunTimer - dt).coerceAtLeast(0f),
            baitCooldown = (p.baitCooldown - dt).coerceAtLeast(0f),
            health = hp,
            isDowned = downed,
            isDead = dead,
            bleedOutTimer = bleed,
            perks = perks,
        )

        // Shooting (manual OR optional auto-fire when reticle crosses a zombie)
        val wantAutoFire = _settings.value.autoFire && isZombieInCrosshair()
        if ((isFiring || wantAutoFire) && !localPlayer.isDowned && localPlayer.reloadTimer <= 0f && localPlayer.fireCooldown <= 0f) {
            fireWeapon()
        }

        // Update Hazards (Bait, Shock Traps)
        for (i in hazards.indices) {
            hazards[i] = hazards[i].copy(lifeRemaining = hazards[i].lifeRemaining - dt)
        }
        hazards.removeAll { it.lifeRemaining <= 0f }

        // Spawn Zombies
        if (zombiesToSpawn > 0 && zombies.size < 16) {
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnZombie()
                zombiesToSpawn--
                spawnTimer = (2.1f - round * 0.12f).coerceAtLeast(0.65f)
            }
        } else if (zombiesToSpawn <= 0 && zombies.isEmpty() && storyStage != StoryStage.BOSS_FIGHT && storyStage != StoryStage.EXTRACT) {
            interRoundTimer += dt
            if (interRoundTimer >= 3.2f) {
                interRoundTimer = 0f
                beginRound(round + 1)
            }
        }

        // Update Zombie AI
        updateZombies(dt)

        // Update AI bots in Grief mode
        if (currentMode == GameMode.GRIEF_BOTS) {
            updateBots(dt)
            val rivalAlive = otherPlayers.any { it.team != localPlayer.team && !it.isDead }
            if (!rivalAlive) {
                endMatch(victory = true, winnerTeam = localPlayer.team, subtitle = "Bravo Squad Eliminated")
                return
            }
        }

        // Check Story extraction beacon hold
        if (bossDefeated) {
            storyStage = StoryStage.EXTRACT
            val distHelipad = hypot(localPlayer.x - BunkerMap.helipadCenter.first, localPlayer.y - BunkerMap.helipadCenter.second)
            if (distHelipad < 3.4f) {
                extractionHoldSec += dt
                if (extractionHoldSec >= 4.0f) {
                    endMatch(victory = true, winnerTeam = Team.ALPHA, subtitle = "Airlift Confirmed · Sector 19 Escaped")
                    return
                }
            } else {
                extractionHoldSec = (extractionHoldSec - dt * 0.5f).coerceAtLeast(0f)
            }
        }
    }

    private fun isZombieInCrosshair(): Boolean {
        val p = localPlayer
        val dx = cos(p.yaw)
        val dy = sin(p.yaw)
        for (z in zombies) {
            val zx = z.x - p.x
            val zy = z.y - p.y
            val dist = hypot(zx, zy)
            if (dist > 14f) continue
            val dot = (zx / dist) * dx + (zy / dist) * dy
            if (dot > 0.965f && hasLineOfSight(p.x, p.y, z.x, z.y)) return true
        }
        return false
    }

    private fun fireWeapon() {
        val p = localPlayer
        val slot = p.activeWeapon
        val wDef = slot.id
        if (slot.ammoInMag <= 0) {
            triggerReload()
            return
        }

        val doubleFire = p.perks.contains(PerkType.DOUBLE_FIRE)
        val fireRate = wDef.fireRateSec * (if (doubleFire) 0.72f else 1f)
        val updatedWeapons = p.weapons.mapIndexed { i, sl ->
            if (i == p.activeSlot) sl.copy(ammoInMag = sl.ammoInMag - 1) else sl
        }

        localPlayer = p.copy(
            weapons = updatedWeapons,
            fireCooldown = fireRate,
            muzzleFlashTimer = 0.068f,
            recoilOffset = (p.recoilOffset + wDef.recoilKick * 0.65f).coerceAtMost(1.35f),
            pitch = (p.pitch + wDef.recoilKick * 0.012f).coerceAtMost(0.48f),
        )
        screenShake = max(screenShake, wDef.recoilKick * 3.8f)
        audio.playGunshot(wDef)

        val adsTight = if (p.isAds) 0.42f else 1f
        val assistCone = _settings.value.aimAssist * 0.09f
        var hitAny = false
        var anyHeadshot = false

        repeat(wDef.pellets) {
            val spreadAngle = (Random.nextFloat() * 2f - 1f) * wDef.spread * adsTight
            val shotYaw = p.yaw + spreadAngle
            val dirX = cos(shotYaw)
            val dirY = sin(shotYaw)

            var bestIdx = -1
            var bestDist = wDef.range
            var isHeadshot = false

            for (i in zombies.indices) {
                val z = zombies[i]
                val zx = z.x - p.x
                val zy = z.y - p.y
                val dist = hypot(zx, zy)
                if (dist > bestDist || dist < 0.25f) continue
                val angleToZ = atan2(zy, zx)
                val diff = abs(normalizeAngle(angleToZ - shotYaw))
                val radiusAngle = (0.34f * z.type.scale / dist) + assistCone
                if (diff < radiusAngle && hasLineOfSight(p.x, p.y, z.x, z.y)) {
                    bestDist = dist
                    bestIdx = i
                    // Headshot when player aims near horizon or higher & center-aligned
                    isHeadshot = p.pitch > -0.04f && diff < radiusAngle * 0.58f
                }
            }

            if (bestIdx >= 0) {
                val z = zombies[bestIdx]
                val dmg = wDef.damage * (if (doubleFire) 1.35f else 1f) * (if (isHeadshot) wDef.headshotMult else 1f)
                val newHp = z.hp - dmg
                hitAny = true
                if (isHeadshot) anyHeadshot = true
                if (newHp <= 0f) {
                    awardKill(z, isHeadshot, isMelee = false)
                } else {
                    zombies[bestIdx] = z.copy(
                        hp = newHp,
                        hitFlashTimer = 0.14f,
                        staggerTimer = if (wDef == WeaponId.TRENCH_SHOTGUN) 0.28f else 0.08f,
                    )
                    localPlayer = localPlayer.copy(points = localPlayer.points + 10)
                }
            }
        }
        zombies.removeAll { it.hp <= 0f }

        if (hitAny) {
            hitMarkerAlpha = 1f
            hitMarkerHeadshot = anyHeadshot
            audio.playHit(anyHeadshot)
        }
        if (updatedWeapons[p.activeSlot].ammoInMag == 0) {
            triggerReload()
        }
    }

    private fun awardKill(z: ZombieEntity, isHeadshot: Boolean, isMelee: Boolean) {
        val bonus = when {
            isMelee -> 130
            isHeadshot -> (z.type.scoreKill * 1.5f).toInt()
            else -> z.type.scoreKill
        }
        localPlayer = localPlayer.copy(
            points = localPlayer.points + bonus,
            kills = localPlayer.kills + 1,
            headshots = localPlayer.headshots + if (isHeadshot) 1 else 0,
        )
        postCallout(
            text = when {
                z.type == ZombieType.SPECIMEN_09_BOSS -> "SPECIMEN-09 ELIMINATED +$bonus"
                isHeadshot -> "HEADSHOT +$bonus"
                isMelee -> "MELEE +$bonus"
                else -> "+$bonus"
            },
            color = if (isHeadshot || z.type == ZombieType.SPECIMEN_09_BOSS) 0xFFEF4444.toInt() else 0xFFF59E0B.toInt(),
            isHeadshot = isHeadshot,
        )
        if (z.type == ZombieType.SPECIMEN_09_BOSS) {
            bossDefeated = true
            storyStage = StoryStage.EXTRACT
            showBanner("BOSS DOWN · GET TO THE HELIPAD BEACON!", 4.5f)
            audio.playPowerOn()
        }
        // Mark dead cleanly for removeAll
        val idx = zombies.indexOfFirst { it.id == z.id }
        if (idx >= 0) zombies[idx] = z.copy(hp = 0f)
    }

    private fun spawnZombie(forceType: ZombieType? = null, at: Pair<Float, Float>? = null) {
        val spawn = at ?: BunkerMap.zombieSpawns.minByOrNull { (sx, sy) ->
            val d = hypot(sx - localPlayer.x, sy - localPlayer.y)
            if (d < 4.5f) 999f else abs(d - 11f)
        } ?: BunkerMap.zombieSpawns.random()

        val type = forceType ?: when {
            round >= 5 && Random.nextFloat() < 0.16f -> ZombieType.ARMORED
            round >= 3 && Random.nextFloat() < 0.25f -> ZombieType.HAZMAT
            round >= 2 && Random.nextFloat() < 0.30f -> ZombieType.RUNNER
            else -> ZombieType.WALKER
        }
        val hpScale = if (type == ZombieType.SPECIMEN_09_BOSS) 1f else (1f + (round - 1) * 0.24f)
        zombies.add(
            ZombieEntity(
                id = nextZombieId++,
                type = type,
                x = spawn.first,
                y = spawn.second,
                hp = type.baseHp * hpScale,
                maxHp = type.baseHp * hpScale,
                animPhase = Random.nextFloat() * 6f,
            )
        )
        if (matchTimeSec - lastGrowlTime > 4.2f) {
            lastGrowlTime = matchTimeSec
            audio.playZombieGrowl(isBoss = type == ZombieType.SPECIMEN_09_BOSS)
        }
    }

    private fun updateZombies(dt: Float) {
        val activeBait = hazards.firstOrNull { it.kind == "BAIT" }
        val shockHazards = hazards.filter { it.kind == "SHOCK" }

        for (i in zombies.indices) {
            var z = zombies[i]
            val hitFlash = (z.hitFlashTimer - dt).coerceAtLeast(0f)
            val stagger = (z.staggerTimer - dt).coerceAtLeast(0f)
            val lunge = (z.lungeTimer - dt).coerceAtLeast(0f)
            val atkCd = (z.attackCooldown - dt).coerceAtLeast(0f)

            // Electric shock trap damage
            var shocked = false
            for (sh in shockHazards) {
                if (hypot(z.x - sh.x, z.y - sh.y) < sh.radius) {
                    shocked = true
                    z = z.copy(hp = z.hp - dt * 110f)
                }
            }
            if (z.hp <= 0f) {
                zombies[i] = z
                continue
            }

            // Pick target (Bait overrides player!)
            val tx: Float
            val ty: Float
            val targetLocal: Boolean
            if (activeBait != null && hypot(z.x - activeBait.x, z.y - activeBait.y) < activeBait.radius) {
                tx = activeBait.x
                ty = activeBait.y
                targetLocal = false
            } else {
                val p = localPlayer
                val nearestBot = otherPlayers.filter { !it.isDead && !it.isDowned }
                    .minByOrNull { hypot(it.x - z.x, it.y - z.y) }
                val dLocal = hypot(p.x - z.x, p.y - z.y)
                val dBot = if (nearestBot != null) hypot(nearestBot.x - z.x, nearestBot.y - z.y) else 999f
                if (dBot < dLocal && nearestBot != null) {
                    tx = nearestBot.x; ty = nearestBot.y; targetLocal = false
                } else {
                    tx = p.x; ty = p.y; targetLocal = true
                }
            }

            val dx = tx - z.x
            val dy = ty - z.y
            val dist = hypot(dx, dy).coerceAtLeast(0.01f)
            val speed = z.type.speed * (if (shocked) 0.35f else 1f) * (if (stagger > 0f) 0.25f else 1f)
            val moveX = (dx / dist) * speed * dt
            val moveY = (dy / dist) * speed * dt

            // Subtle zombie-to-zombie separation so sprites never stack perfectly
            var sepX = 0f
            var sepY = 0f
            for (j in zombies.indices) {
                if (i == j) continue
                val o = zombies[j]
                val sdx = z.x - o.x
                val sdy = z.y - o.y
                val sd = hypot(sdx, sdy)
                if (sd in 0.01f..0.75f) {
                    sepX += (sdx / sd) * dt * 0.9f
                    sepY += (sdy / sd) * dt * 0.9f
                }
            }

            val (nx, ny) = if (dist > 0.78f) {
                resolveMovement(z.x, z.y, moveX + sepX, moveY + sepY, 0.22f)
            } else {
                Pair(z.x, z.y)
            }

            var finalAtkCd = atkCd
            var finalLunge = lunge
            if (dist < 1.15f && atkCd <= 0f) {
                finalAtkCd = if (z.type == ZombieType.SPECIMEN_09_BOSS) 1.05f else 1.25f
                finalLunge = 0.24f
                if (targetLocal && !localPlayer.isDowned) {
                    val newHp = (localPlayer.health - z.type.damage).coerceAtLeast(0f)
                    localPlayer = localPlayer.copy(
                        health = newHp,
                        hitFlashTimer = 0.35f,
                        damageDirAngle = atan2(z.y - localPlayer.y, z.x - localPlayer.x),
                        isDowned = newHp <= 0f,
                    )
                    screenShake = max(screenShake, 11f)
                    audio.playDamageHit()
                    if (newHp <= 0f && !localPlayer.perks.contains(PerkType.QUICK_REVIVE)) {
                        postCallout("DOWNED! BLEEDING OUT", 0xFFEF4444.toInt())
                    }
                }
            }

            zombies[i] = z.copy(
                x = nx,
                y = ny,
                animPhase = z.animPhase + dt * (speed * 1.4f),
                hitFlashTimer = hitFlash,
                staggerTimer = stagger,
                attackCooldown = finalAtkCd,
                lungeTimer = finalLunge,
            )
        }
        zombies.removeAll { it.hp <= 0f }
    }

    private fun updateBots(dt: Float) {
        for (i in otherPlayers.indices) {
            var bot = otherPlayers[i]
            if (!bot.isBot || bot.isDead) continue
            val stun = (bot.stunTimer - dt).coerceAtLeast(0f)
            val targetZ = zombies.minByOrNull { hypot(it.x - bot.x, it.y - bot.y) }
            var bx = bot.x
            var by = bot.y
            var hp = bot.health
            var pts = bot.points

            if (targetZ != null) {
                val dx = targetZ.x - bx
                val dy = targetZ.y - by
                val d = hypot(dx, dy).coerceAtLeast(0.01f)
                if (d < 1.1f) {
                    hp -= dt * 10f
                } else if (d > 3.5f && stun == 0f) {
                    val (nx, ny) = resolveMovement(bx, by, (dx / d) * dt * 1.8f, (dy / d) * dt * 1.8f, 0.25f)
                    bx = nx; by = ny
                }
                if (d < 7f && Random.nextFloat() < dt * 1.6f) {
                    val zIdx = zombies.indexOfFirst { it.id == targetZ.id }
                    if (zIdx >= 0) {
                        zombies[zIdx] = zombies[zIdx].copy(hp = zombies[zIdx].hp - 32f, hitFlashTimer = 0.08f)
                        if (zombies[zIdx].hp <= 0f) pts += 90
                    }
                }
            }
            // Occasional bot sabotage in Grief!
            if (bot.team != localPlayer.team && Random.nextFloat() < dt * 0.04f) {
                hazards.add(WorldHazard(nextHazardId++, "BAIT", localPlayer.x + 1.5f, localPlayer.y, bot.team, 6f, 8f))
                postCallout("${bot.callsign} THREW Z-BAIT!", 0xFFEF4444.toInt())
            }
            otherPlayers[i] = bot.copy(
                x = bx,
                y = by,
                health = hp.coerceAtLeast(0f),
                points = pts,
                stunTimer = stun,
                isDead = hp <= 0f,
            )
        }
    }

    private fun resolveMovement(x: Float, y: Float, dx: Float, dy: Float, r: Float): Pair<Float, Float> {
        var nx = x + dx
        var ny = y
        if (!canStandAt(nx, ny, r)) nx = x
        ny = y + dy
        if (!canStandAt(nx, ny, r)) ny = y
        return nx to ny
    }

    private fun canStandAt(x: Float, y: Float, r: Float): Boolean {
        val checks = arrayOf(
            (x - r).toInt() to (y - r).toInt(),
            (x + r).toInt() to (y - r).toInt(),
            (x - r).toInt() to (y + r).toInt(),
            (x + r).toInt() to (y + r).toInt(),
        )
        for ((tx, ty) in checks) {
            if (tx < 0 || tx >= BunkerMap.WIDTH || ty < 0 || ty >= BunkerMap.HEIGHT) return false
            if (!BunkerMap.isWalkable(grid[ty][tx])) return false
        }
        return true
    }

    private fun hasLineOfSight(x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
        val dist = hypot(x1 - x0, y1 - y0)
        val steps = (dist * 4f).toInt().coerceAtLeast(1)
        for (s in 1 until steps) {
            val t = s.toFloat() / steps
            val tx = (x0 + (x1 - x0) * t).toInt().coerceIn(0, BunkerMap.WIDTH - 1)
            val ty = (y0 + (y1 - y0) * t).toInt().coerceIn(0, BunkerMap.HEIGHT - 1)
            if (BunkerMap.isOpaque(grid[ty][tx])) return false
        }
        return true
    }

    private fun normalizeAngle(a: Float): Float {
        var ang = a
        while (ang > PI) ang -= (2 * PI).toFloat()
        while (ang < -PI) ang += (2 * PI).toFloat()
        return ang
    }

    private fun findNearestInteractable(): Interactable? {
        val p = localPlayer
        return interactables.filter {
            when (it.type) {
                InteractableType.DOOR -> !it.isUnlocked
                InteractableType.EXTRACTION_GATE -> !it.isUnlocked
                InteractableType.POWER_SWITCH -> !powerOn
                InteractableType.TERMINAL -> !it.isActive
                InteractableType.INTEL_LOG -> !it.isActive
                InteractableType.BARRICADE -> it.boards < it.maxBoards
                else -> true
            }
        }.filter { hypot(it.x - p.x, it.y - p.y) < 2.4f }
            .minByOrNull { hypot(it.x - p.x, it.y - p.y) }
    }

    private fun buildInteractPrompt(it: Interactable?): String? {
        if (it == null) return null
        return when (it.type) {
            InteractableType.DOOR -> "OPEN ${it.label} · ${it.cost}"
            InteractableType.BARRICADE -> "REPAIR BARRICADE (+20)"
            InteractableType.WALL_BUY -> {
                val owned = localPlayer.weapons.any { sl -> sl.id == it.weaponId }
                if (owned) "AMMO ${it.weaponId?.shortName} · ${it.cost / 2}" else "BUY ${it.weaponId?.shortName} · ${it.cost}"
            }
            InteractableType.MYSTERY_BOX -> "SUPPLY CRATE · ${it.cost}"
            InteractableType.PERK_MACHINE -> if (!powerOn && it.perkType != PerkType.QUICK_REVIVE) "POWER OFF" else "${it.label} · ${it.cost}"
            InteractableType.POWER_SWITCH -> "FLIP POWER BREAKER"
            InteractableType.TERMINAL -> if (!powerOn) "POWER REQUIRED" else "ACTIVATE ${it.label}"
            InteractableType.ELECTRIC_TRAP -> if (!powerOn) "POWER REQUIRED" else "SHOCK TRAP · ${it.cost}"
            InteractableType.EXTRACTION_GATE -> if (terminalsDone < 3 && currentMode.name.startsWith("STORY")) "LOCKED ($terminalsDone/3)" else "OPEN HELIPAD GATE"
            InteractableType.INTEL_LOG -> "COLLECT ${it.label}"
            InteractableType.REVIVE_ALLY -> "REVIVE ALLY"
        }
    }

    private fun currentObjectiveTarget(): Pair<Float, Float>? {
        if (currentMode.name.startsWith("GRIEF")) {
            return otherPlayers.firstOrNull { it.team != localPlayer.team && !it.isDead }?.let { it.x to it.y }
        }
        return when (storyStage) {
            StoryStage.BREACH_BUNKER -> interactables.firstOrNull { it.id == "door_main_gate" }?.let { it.x to it.y }
            StoryStage.RESTORE_POWER -> interactables.firstOrNull { it.id == "power_switch" }?.let { it.x to it.y }
            StoryStage.ACTIVATE_TERMINALS -> interactables.firstOrNull { it.type == InteractableType.TERMINAL && !it.isActive }?.let { it.x to it.y }
            StoryStage.UNLOCK_EXTRACTION -> BunkerMap.helipadCenter
            StoryStage.BOSS_FIGHT -> zombies.firstOrNull { it.type == ZombieType.SPECIMEN_09_BOSS }?.let { it.x to it.y } ?: BunkerMap.helipadCenter
            StoryStage.EXTRACT, StoryStage.ESCAPED -> BunkerMap.helipadCenter
        }
    }

    private fun handleRemotePacket(pkt: RemotePacket) {
        when (pkt.type) {
            "SNAP" -> {
                val id = pkt.payload.optString("id")
                if (id == localPlayer.id) return
                val updated = PlayerState(
                    id = id,
                    callsign = pkt.payload.optString("callsign", "ALLY"),
                    team = runCatching { Team.valueOf(pkt.payload.optString("team")) }.getOrDefault(Team.ALPHA),
                    isLocal = false,
                    x = pkt.payload.optDouble("x", 5.5).toFloat(),
                    y = pkt.payload.optDouble("y", 11.5).toFloat(),
                    yaw = pkt.payload.optDouble("yaw", 0.0).toFloat(),
                    health = pkt.payload.optDouble("hp", 100.0).toFloat(),
                    isDowned = pkt.payload.optBoolean("downed"),
                    isDead = pkt.payload.optBoolean("dead"),
                )
                val idx = otherPlayers.indexOfFirst { it.id == id }
                if (idx >= 0) otherPlayers[idx] = updated else otherPlayers.add(updated)
            }
            "DOOR_OPEN" -> openDoorById(pkt.payload.optString("id"))
            "POWER_ON" -> {
                powerOn = true
                storyStage = StoryStage.ACTIVATE_TERMINALS
                showBanner("ALLY RESTORED MAIN POWER!", 3.2f)
            }
            "TERMINAL_ON" -> {
                val id = pkt.payload.optString("id")
                val idx = interactables.indexOfFirst { it.id == id }
                if (idx >= 0 && !interactables[idx].isActive) {
                    interactables[idx] = interactables[idx].copy(isActive = true)
                    terminalsDone++
                    if (terminalsDone >= 3) storyStage = StoryStage.UNLOCK_EXTRACTION
                }
            }
            "SABOTAGE" -> {
                val t = pkt.payload.optString("team")
                if (t != localPlayer.team.name) {
                    val kind = pkt.payload.optString("kind")
                    if (kind == GriefSabotageType.LOCKDOWN_PULSE.name) {
                        localPlayer = localPlayer.copy(stunTimer = 2.6f)
                    } else if (kind == GriefSabotageType.PHEROMONE_BAIT.name) {
                        hazards.add(WorldHazard(nextHazardId++, "BAIT", localPlayer.x, localPlayer.y, Team.BRAVO, 8f, 9f))
                    }
                    postCallout("RIVAL SABOTAGE: $kind!", 0xFFEF4444.toInt())
                }
            }
        }
    }

    private fun postCallout(text: String, color: Int, isHeadshot: Boolean = false) {
        activeCallout = FloatingCallout(nextCalloutId++, text, color, System.currentTimeMillis(), isHeadshot)
    }

    private fun showBanner(text: String, duration: Float) {
        bannerText = text
        bannerTimer = duration
    }

    private fun endMatch(victory: Boolean, winnerTeam: Team?, subtitle: String) {
        matchEnded = true
        isFiring = false
        val summary = MatchSummary(
            mode = currentMode,
            victory = victory,
            winnerTeam = winnerTeam,
            roundsSurvived = round,
            kills = localPlayer.kills,
            headshots = localPlayer.headshots,
            score = localPlayer.points,
            revives = localPlayer.revives,
            sabotages = localPlayer.sabotageCount,
            intelFoundThisMatch = intelFoundThisMatch.size,
            durationSec = matchTimeSec.toInt(),
            subtitle = subtitle,
        )
        _debrief.value = summary
        viewModelScope.launch {
            settingsRepo.recordMatch(summary, intelFoundThisMatch)
        }
        navigateTo(AppScreen.DEBRIEF)
    }

    private fun publishHudSnapshot() {
        val near = findNearestInteractable()
        val boss = zombies.firstOrNull { it.type == ZombieType.SPECIMEN_09_BOSS }
        val activeCall = activeCallout?.takeIf { System.currentTimeMillis() - it.createdAt < 1800L }
        _hud.value = HudSnapshot(
            mode = currentMode,
            round = round,
            zombiesRemaining = zombies.size + zombiesToSpawn,
            powerOn = powerOn,
            terminalsActivated = terminalsDone,
            storyStage = storyStage,
            extractionOpen = extractionOpen,
            extractionProgress = (extractionHoldSec / 4.0f).coerceIn(0f, 1f),
            localPlayer = localPlayer,
            otherPlayers = otherPlayers.toList(),
            nearbyInteractable = near,
            interactPrompt = buildInteractPrompt(near),
            bossName = boss?.type?.displayName,
            bossHpRatio = if (boss != null) (boss.hp / boss.maxHp).coerceIn(0f, 1f) else 0f,
            callout = activeCall,
            isPaused = isPaused,
            fps = lastFps,
            timeSec = matchTimeSec,
            alphaAlive = (if (localPlayer.team == Team.ALPHA && !localPlayer.isDead) 1 else 0) + otherPlayers.count { it.team == Team.ALPHA && !it.isDead },
            bravoAlive = (if (localPlayer.team == Team.BRAVO && !localPlayer.isDead) 1 else 0) + otherPlayers.count { it.team == Team.BRAVO && !it.isDead },
            bannerMessage = bannerText,
            zombieDots = zombies.map { it.x to it.y },
            objectivePos = currentObjectiveTarget(),
        )
    }

    override fun onCleared() {
        super.onCleared()
        gyroController.release()
        audio.release()
        lanManager.release()
    }
}
