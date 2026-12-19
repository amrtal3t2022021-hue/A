package com.example.game.model

enum class AppScreen {
    MENU,
    LAN_LOBBY,
    PLAYING,
    SETTINGS,
    HUD_EDITOR,
    INTEL,
    DEBRIEF,
}

enum class GameMode(val title: String, val shortLabel: String) {
    STORY_SOLO("Story Escape", "SOLO"),
    STORY_LAN("Story Co-op LAN", "CO-OP LAN"),
    GRIEF_BOTS("Grief Skirmish", "GRIEF BOTS"),
    GRIEF_LAN("Grief LAN", "GRIEF LAN"),
}

enum class Team(val label: String) {
    ALPHA("ALPHA"),
    BRAVO("BRAVO"),
}

enum class StoryStage(val title: String, val objectiveText: String) {
    BREACH_BUNKER("SECTOR 01 · BREACH", "Open the Main Gate into the Bunker"),
    RESTORE_POWER("SECTOR 02 · POWER", "Flip the Breaker in the Power Vault"),
    ACTIVATE_TERMINALS("SECTOR 03 · OVERRIDE", "Activate 3 Security Terminals"),
    UNLOCK_EXTRACTION("SECTOR 04 · HELIPAD", "Open the Extraction Gate in Courtyard"),
    BOSS_FIGHT("SECTOR 05 · CONTAINMENT", "Eliminate Specimen-09"),
    EXTRACT("EXTRACTION READY", "Hold Position inside the Helipad Beacon"),
    ESCAPED("EXTRACTION COMPLETE", "Facility Escaped"),
}

enum class WeaponId(
    val displayName: String,
    val shortName: String,
    val damage: Float,
    val headshotMult: Float,
    val fireRateSec: Float,
    val magSize: Int,
    val reserveMax: Int,
    val reloadSec: Float,
    val spread: Float,
    val pellets: Int,
    val range: Float,
    val wallBuyCost: Int,
    val automatic: Boolean,
    val tintColor: Int,
    val recoilKick: Float,
    val barrelLength: Float,
) {
    M9_SIDEARM("PM-9 Sidearm", "PM-9", 36f, 2.2f, 0.24f, 12, 96, 1.35f, 0.022f, 1, 14f, 0, false, 0xFFB0BEC5.toInt(), 0.7f, 0.65f),
    AK74_RIFLE("AK-74M Tactical", "AK-74M", 54f, 2.4f, 0.11f, 30, 210, 1.95f, 0.028f, 1, 20f, 1200, true, 0xFFE6E0D4.toInt(), 0.9f, 1.0f),
    TRENCH_SHOTGUN("M870 Breach", "M870", 34f, 1.6f, 0.72f, 6, 48, 2.35f, 0.095f, 7, 9f, 1500, false, 0xFF90A4AE.toInt(), 1.8f, 0.92f),
    PP19_SMG("PP-19 Bizon", "PP-19", 34f, 2.0f, 0.072f, 48, 288, 1.75f, 0.044f, 1, 14f, 1000, true, 0xFFCBD5E1.toInt(), 0.55f, 0.85f),
    RPK_LMG("RPK-79 Heavy", "RPK-79", 72f, 2.5f, 0.095f, 65, 325, 2.9f, 0.036f, 1, 22f, 2500, true, 0xFFDCBA8A.toInt(), 1.15f, 1.12f),
    TESLA_PROTO("X-19 Pulse", "X-19", 145f, 3.0f, 0.34f, 16, 80, 2.1f, 0.014f, 1, 24f, 0, false, 0xFF84CC16.toInt(), 1.25f, 1.05f),
}

enum class PerkType(val title: String, val cost: Int, val color: Int, val shortTag: String) {
    JUGG_ARMOR("Titan Serum", 2500, 0xFFDC2626.toInt(), "ARM"),
    SPEED_RELOAD("Reflex Cola", 3000, 0xFF38BDF8.toInt(), "SPD"),
    DOUBLE_FIRE("Volt Brew", 2000, 0xFFF59E0B.toInt(), "DMG"),
    QUICK_REVIVE("Field Med", 1500, 0xFF84CC16.toInt(), "REV"),
}

enum class ZombieType(
    val displayName: String,
    val baseHp: Float,
    val speed: Float,
    val damage: Float,
    val scale: Float,
    val scoreKill: Int,
    val isBruteSprite: Boolean,
    val tintArgb: Int,
) {
    WALKER("Infected Guard", 110f, 1.35f, 20f, 1.0f, 90, false, 0xFFFFFFFF.toInt()),
    RUNNER("Feral Stalker", 85f, 2.65f, 18f, 0.94f, 110, false, 0xFFFFD8C8.toInt()),
    HAZMAT("Lab Hazmat", 170f, 1.65f, 24f, 1.03f, 130, false, 0xFFE8FF9C.toInt()),
    ARMORED("Reactor Trooper", 320f, 1.25f, 32f, 1.12f, 180, true, 0xFFDCE4EC.toInt()),
    SPECIMEN_09_BOSS("SPECIMEN-09", 2400f, 1.75f, 44f, 1.48f, 1500, true, 0xFFFFE0A0.toInt()),
}

enum class GriefSabotageType(val label: String, val cost: Int, val cooldownSec: Float) {
    PHEROMONE_BAIT("Z-BAIT", 300, 12f),
    LOCKDOWN_PULSE("LOCK", 500, 20f),
    SHOCK_TRAP("SHOCK", 450, 16f),
}

enum class InteractableType {
    DOOR,
    BARRICADE,
    WALL_BUY,
    MYSTERY_BOX,
    PERK_MACHINE,
    POWER_SWITCH,
    TERMINAL,
    ELECTRIC_TRAP,
    EXTRACTION_GATE,
    INTEL_LOG,
    REVIVE_ALLY,
}

data class Interactable(
    val id: String,
    val type: InteractableType,
    val x: Float,
    val y: Float,
    val tileX: Int,
    val tileY: Int,
    val cost: Int = 0,
    val label: String = "",
    val weaponId: WeaponId? = null,
    val perkType: PerkType? = null,
    val intelId: String? = null,
    val isActive: Boolean = false,
    val isUnlocked: Boolean = false,
    val linkedDoorTiles: List<Pair<Int, Int>> = emptyList(),
    val progress: Float = 0f,
    val maxBoards: Int = 4,
    val boards: Int = 4,
)

data class PlayerState(
    val id: String,
    val callsign: String,
    val team: Team = Team.ALPHA,
    val isLocal: Boolean = true,
    val isBot: Boolean = false,
    val x: Float = 4.5f,
    val y: Float = 4.5f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val health: Float = 100f,
    val maxHealth: Float = 100f,
    val points: Int = 500,
    val kills: Int = 0,
    val headshots: Int = 0,
    val revives: Int = 0,
    val sabotageCount: Int = 0,
    val weapons: List<WeaponSlot> = listOf(WeaponSlot(WeaponId.M9_SIDEARM, 12, 60)),
    val activeSlot: Int = 0,
    val perks: Set<PerkType> = emptySet(),
    val isDowned: Boolean = false,
    val isDead: Boolean = false,
    val bleedOutTimer: Float = 30f,
    val isSprinting: Boolean = false,
    val isCrouching: Boolean = false,
    val isAds: Boolean = false,
    val reloadTimer: Float = 0f,
    val fireCooldown: Float = 0f,
    val meleeCooldown: Float = 0f,
    val meleeSwingTimer: Float = 0f,
    val recoilOffset: Float = 0f,
    val muzzleFlashTimer: Float = 0f,
    val bobPhase: Float = 0f,
    val hitFlashTimer: Float = 0f,
    val stunTimer: Float = 0f,
    val damageDirAngle: Float = 0f,
    val baitCooldown: Float = 0f,
    val selectedSabotage: GriefSabotageType = GriefSabotageType.PHEROMONE_BAIT,
) {
    val activeWeapon: WeaponSlot get() = weapons.getOrElse(activeSlot) { weapons.first() }
}

data class WeaponSlot(
    val id: WeaponId,
    val ammoInMag: Int,
    val ammoReserve: Int,
)

data class ZombieEntity(
    val id: Int,
    val type: ZombieType,
    val x: Float,
    val y: Float,
    val hp: Float,
    val maxHp: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val animPhase: Float = 0f,
    val attackCooldown: Float = 0f,
    val hitFlashTimer: Float = 0f,
    val staggerTimer: Float = 0f,
    val lungeTimer: Float = 0f,
    val targetPlayerId: String? = null,
    val isAlertedToBait: Boolean = false,
)

data class WorldHazard(
    val id: Int,
    val kind: String, // "BAIT", "SHOCK", "TRAP_ACTIVE"
    val x: Float,
    val y: Float,
    val ownerTeam: Team,
    val lifeRemaining: Float,
    val radius: Float,
)

data class BloodDecal(
    val x: Float,
    val y: Float,
    val zOffset: Float,
    val life: Float,
    val maxLife: Float,
    val size: Float,
    val color: Int,
)

data class FloatingCallout(
    val id: Int,
    val text: String,
    val color: Int,
    val createdAt: Long,
    val isHeadshot: Boolean = false,
)

data class IntelLog(
    val id: String,
    val code: String,
    val title: String,
    val author: String,
    val date: String,
    val body: String,
    val locationHint: String,
)

data class MatchSummary(
    val mode: GameMode,
    val victory: Boolean,
    val winnerTeam: Team?,
    val roundsSurvived: Int,
    val kills: Int,
    val headshots: Int,
    val score: Int,
    val revives: Int,
    val sabotages: Int,
    val intelFoundThisMatch: Int,
    val durationSec: Int,
    val subtitle: String,
)

object IntelCatalog {
    val ALL_LOGS = listOf(
        IntelLog(
            id = "intel_01",
            code = "LOG-1979-A",
            title = "Courtyard Perimeter Breach",
            author = "Sgt. K. Morozov",
            date = "NOV 14, 1979",
            body = "Outer floodlights died at 02:14. Patrol Three came back through the wire without helmets and refused orders. Their pupils burned amber in the torch beam. Lock the steel gate and keep the truck keys hidden.",
            locationHint = "Outer Courtyard crates",
        ),
        IntelLog(
            id = "intel_02",
            code = "LOG-1979-B",
            title = "Subject 09 Containment Memo",
            author = "Dr. E. Volkova",
            date = "NOV 16, 1979",
            body = "The heavy exo-suit failed to contain Subject 09. It fused the copper coolant lines directly into its chest plate. Whatever runs through those green tubes keeps it standing after rifle fire. Aim strictly above the visor seam.",
            locationHint = "Cryo-Lab walkway",
        ),
        IntelLog(
            id = "intel_03",
            code = "LOG-1979-C",
            title = "Generator Overload Protocol",
            author = "Eng. D. Novak",
            date = "NOV 17, 1979",
            body = "We dropped the main breaker to trap the lab wing in darkness. If you want the security terminals and perk dispensers back online, throw the Power Vault switch—just expect every door sensor to scream.",
            locationHint = "Power Vault turbine",
        ),
        IntelLog(
            id = "intel_04",
            code = "LOG-1979-D",
            title = "Extraction Directive",
            author = "Cmdr. A. Sokolov",
            date = "NOV 18, 1979",
            body = "Three override terminals unlock the Courtyard Helipad gate. Once the beacon turns green, Subject 09 will surface from Sector 05. Eliminate the specimen before boarding—airlift refuses to descend while it breathes.",
            locationHint = "Command Bunker desk",
        ),
    )
}
