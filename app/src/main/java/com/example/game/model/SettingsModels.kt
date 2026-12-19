package com.example.game.model

enum class HudControlId(val label: String) {
    JOYSTICK("Move Stick"),
    FIRE("Fire"),
    ADS("Aim / ADS"),
    RELOAD("Reload"),
    MELEE("Melee"),
    INTERACT("Interact"),
    SWAP("Swap Gun"),
    SABOTAGE("Tactical"),
    SPRINT("Sprint"),
    CROUCH("Crouch"),
    PAUSE("Pause"),
}

enum class ControlPreset(val label: String) {
    TWO_FINGER("2-Finger"),
    CLAW_3("3-Finger Claw"),
    CLAW_4("4-Finger Claw"),
    LEFT_HANDED("Left-Handed"),
    CUSTOM("Custom"),
}

enum class GraphicsPreset(val label: String) {
    LOW("Performance"),
    BALANCED("Balanced"),
    HIGH("High"),
    ULTRA("Ultra Realism"),
}

data class HudControlConfig(
    val x: Float, // normalized 0.05..0.95 of screen width
    val y: Float, // normalized 0.08..0.92 of screen height
    val scale: Float = 1.0f, // 0.6..1.6
    val opacity: Float = 0.85f, // 0.2..1.0
    val visible: Boolean = true,
)

data class GameSettings(
    // Identity
    val callsign: String = "OPERATOR-1",

    // Controls & Aim
    val controlPreset: ControlPreset = ControlPreset.TWO_FINGER,
    val lookSensitivityX: Float = 1.0f,
    val lookSensitivityY: Float = 0.8f,
    val adsSensitivityMult: Float = 0.55f,
    val gyroEnabled: Boolean = false,
    val gyroSensitivity: Float = 1.0f,
    val invertY: Boolean = false,
    val autoFire: Boolean = false,
    val aimAssist: Float = 0.55f,
    val floatingJoystick: Boolean = true,
    val sprintToggle: Boolean = true,
    val leftHandedLayout: Boolean = false,

    // Graphics & Realism
    val graphicsPreset: GraphicsPreset = GraphicsPreset.HIGH,
    val resolutionScale: Float = 0.62f, // 0.35..1.0 raycast buffer scale
    val targetFps: Int = 60, // 30, 60, 90
    val dynamicLighting: Boolean = true,
    val flashlightEnabled: Boolean = true,
    val volumetricFog: Boolean = true,
    val filmGrain: Boolean = true,
    val goreLevel: Float = 1.0f, // 0..1.5
    val shellParticles: Boolean = true,
    val cameraBob: Boolean = true,
    val screenShake: Float = 1.0f,
    val showFps: Boolean = false,
    val showMinimap: Boolean = true,

    // Audio & Haptics
    val masterVolume: Float = 0.85f,
    val sfxVolume: Float = 0.9f,
    val zombieVolume: Float = 0.85f,
    val musicVolume: Float = 0.65f,
    val hapticsEnabled: Boolean = true,
    val hapticsIntensity: Float = 0.85f,

    // HUD Button Layout
    val hudLayout: Map<HudControlId, HudControlConfig> = defaultHudLayout(ControlPreset.TWO_FINGER),
)

data class CareerStats(
    val bestRound: Int = 0,
    val totalKills: Int = 0,
    val totalHeadshots: Int = 0,
    val totalEscapes: Int = 0,
    val griefWins: Int = 0,
    val highScore: Int = 0,
    val unlockedIntelIds: Set<String> = emptySet(),
)

fun defaultHudLayout(preset: ControlPreset): Map<HudControlId, HudControlConfig> = when (preset) {
    ControlPreset.TWO_FINGER, ControlPreset.CUSTOM -> mapOf(
        HudControlId.JOYSTICK to HudControlConfig(0.14f, 0.72f, 1.05f, 0.75f, true),
        HudControlId.FIRE to HudControlConfig(0.86f, 0.68f, 1.15f, 0.88f, true),
        HudControlId.ADS to HudControlConfig(0.75f, 0.78f, 0.92f, 0.80f, true),
        HudControlId.RELOAD to HudControlConfig(0.90f, 0.45f, 0.88f, 0.80f, true),
        HudControlId.MELEE to HudControlConfig(0.76f, 0.56f, 0.85f, 0.80f, true),
        HudControlId.INTERACT to HudControlConfig(0.50f, 0.74f, 1.00f, 0.92f, true),
        HudControlId.SWAP to HudControlConfig(0.64f, 0.84f, 0.84f, 0.80f, true),
        HudControlId.SABOTAGE to HudControlConfig(0.81f, 0.34f, 0.85f, 0.85f, true),
        HudControlId.SPRINT to HudControlConfig(0.13f, 0.43f, 0.86f, 0.78f, true),
        HudControlId.CROUCH to HudControlConfig(0.24f, 0.84f, 0.80f, 0.75f, true),
        HudControlId.PAUSE to HudControlConfig(0.95f, 0.10f, 0.82f, 0.85f, true),
    )

    ControlPreset.CLAW_3 -> mapOf(
        HudControlId.JOYSTICK to HudControlConfig(0.14f, 0.74f, 1.05f, 0.72f, true),
        HudControlId.FIRE to HudControlConfig(0.15f, 0.28f, 1.10f, 0.88f, true),
        HudControlId.ADS to HudControlConfig(0.86f, 0.65f, 1.05f, 0.85f, true),
        HudControlId.RELOAD to HudControlConfig(0.76f, 0.52f, 0.90f, 0.82f, true),
        HudControlId.MELEE to HudControlConfig(0.88f, 0.43f, 0.88f, 0.82f, true),
        HudControlId.INTERACT to HudControlConfig(0.50f, 0.73f, 1.00f, 0.92f, true),
        HudControlId.SWAP to HudControlConfig(0.73f, 0.83f, 0.86f, 0.82f, true),
        HudControlId.SABOTAGE to HudControlConfig(0.87f, 0.25f, 0.88f, 0.85f, true),
        HudControlId.SPRINT to HudControlConfig(0.25f, 0.56f, 0.84f, 0.78f, true),
        HudControlId.CROUCH to HudControlConfig(0.86f, 0.84f, 0.84f, 0.78f, true),
        HudControlId.PAUSE to HudControlConfig(0.95f, 0.10f, 0.82f, 0.85f, true),
    )

    ControlPreset.CLAW_4 -> mapOf(
        HudControlId.JOYSTICK to HudControlConfig(0.14f, 0.74f, 1.0f, 0.70f, true),
        HudControlId.FIRE to HudControlConfig(0.13f, 0.26f, 1.12f, 0.90f, true),
        HudControlId.ADS to HudControlConfig(0.87f, 0.26f, 1.05f, 0.88f, true),
        HudControlId.RELOAD to HudControlConfig(0.77f, 0.42f, 0.86f, 0.82f, true),
        HudControlId.MELEE to HudControlConfig(0.89f, 0.52f, 0.88f, 0.82f, true),
        HudControlId.INTERACT to HudControlConfig(0.50f, 0.75f, 0.96f, 0.92f, true),
        HudControlId.SWAP to HudControlConfig(0.75f, 0.83f, 0.84f, 0.82f, true),
        HudControlId.SABOTAGE to HudControlConfig(0.25f, 0.26f, 0.86f, 0.86f, true),
        HudControlId.SPRINT to HudControlConfig(0.12f, 0.49f, 0.82f, 0.76f, true),
        HudControlId.CROUCH to HudControlConfig(0.87f, 0.76f, 0.86f, 0.80f, true),
        HudControlId.PAUSE to HudControlConfig(0.95f, 0.09f, 0.80f, 0.85f, true),
    )

    ControlPreset.LEFT_HANDED -> mapOf(
        HudControlId.JOYSTICK to HudControlConfig(0.86f, 0.72f, 1.05f, 0.75f, true),
        HudControlId.FIRE to HudControlConfig(0.14f, 0.68f, 1.15f, 0.88f, true),
        HudControlId.ADS to HudControlConfig(0.25f, 0.78f, 0.92f, 0.80f, true),
        HudControlId.RELOAD to HudControlConfig(0.10f, 0.45f, 0.88f, 0.80f, true),
        HudControlId.MELEE to HudControlConfig(0.24f, 0.56f, 0.85f, 0.80f, true),
        HudControlId.INTERACT to HudControlConfig(0.50f, 0.74f, 1.00f, 0.92f, true),
        HudControlId.SWAP to HudControlConfig(0.36f, 0.84f, 0.84f, 0.80f, true),
        HudControlId.SABOTAGE to HudControlConfig(0.19f, 0.34f, 0.85f, 0.85f, true),
        HudControlId.SPRINT to HudControlConfig(0.87f, 0.43f, 0.86f, 0.78f, true),
        HudControlId.CROUCH to HudControlConfig(0.76f, 0.84f, 0.80f, 0.75f, true),
        HudControlId.PAUSE to HudControlConfig(0.05f, 0.10f, 0.82f, 0.85f, true),
    )
}
