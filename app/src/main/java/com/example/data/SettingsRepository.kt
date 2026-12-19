package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.model.CareerStats
import com.example.game.model.ControlPreset
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.game.model.HudControlConfig
import com.example.game.model.HudControlId
import com.example.game.model.MatchSummary
import com.example.game.model.defaultHudLayout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.deadSectorDataStore by preferencesDataStore(name = "dead_sector_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SETTINGS_JSON = stringPreferencesKey("settings_json")
        val STATS_JSON = stringPreferencesKey("career_stats_json")
    }

    val settingsFlow: Flow<GameSettings> = context.deadSectorDataStore.data.map { prefs ->
        decodeSettings(prefs[Keys.SETTINGS_JSON])
    }

    val careerStatsFlow: Flow<CareerStats> = context.deadSectorDataStore.data.map { prefs ->
        decodeStats(prefs[Keys.STATS_JSON])
    }

    suspend fun saveSettings(settings: GameSettings) {
        val encoded = encodeSettings(settings)
        context.deadSectorDataStore.edit { prefs ->
            prefs[Keys.SETTINGS_JSON] = encoded
        }
    }

    suspend fun recordMatch(summary: MatchSummary, unlockedIntelIds: Set<String>) {
        context.deadSectorDataStore.edit { prefs ->
            val current = decodeStats(prefs[Keys.STATS_JSON])
            val updated = current.copy(
                bestRound = maxOf(current.bestRound, summary.roundsSurvived),
                totalKills = current.totalKills + summary.kills,
                totalHeadshots = current.totalHeadshots + summary.headshots,
                totalEscapes = current.totalEscapes + if (summary.victory && summary.mode.name.startsWith("STORY")) 1 else 0,
                griefWins = current.griefWins + if (summary.victory && summary.mode.name.startsWith("GRIEF")) 1 else 0,
                highScore = maxOf(current.highScore, summary.score),
                unlockedIntelIds = current.unlockedIntelIds + unlockedIntelIds,
            )
            prefs[Keys.STATS_JSON] = encodeStats(updated)
        }
    }

    suspend fun unlockIntel(intelId: String) {
        context.deadSectorDataStore.edit { prefs ->
            val current = decodeStats(prefs[Keys.STATS_JSON])
            prefs[Keys.STATS_JSON] = encodeStats(
                current.copy(unlockedIntelIds = current.unlockedIntelIds + intelId)
            )
        }
    }

    private fun encodeSettings(s: GameSettings): String {
        val root = JSONObject()
        root.put("callsign", s.callsign)
        root.put("controlPreset", s.controlPreset.name)
        root.put("lookSensitivityX", s.lookSensitivityX.toDouble())
        root.put("lookSensitivityY", s.lookSensitivityY.toDouble())
        root.put("adsSensitivityMult", s.adsSensitivityMult.toDouble())
        root.put("gyroEnabled", s.gyroEnabled)
        root.put("gyroSensitivity", s.gyroSensitivity.toDouble())
        root.put("invertY", s.invertY)
        root.put("autoFire", s.autoFire)
        root.put("aimAssist", s.aimAssist.toDouble())
        root.put("floatingJoystick", s.floatingJoystick)
        root.put("sprintToggle", s.sprintToggle)
        root.put("leftHandedLayout", s.leftHandedLayout)
        root.put("graphicsPreset", s.graphicsPreset.name)
        root.put("resolutionScale", s.resolutionScale.toDouble())
        root.put("targetFps", s.targetFps)
        root.put("dynamicLighting", s.dynamicLighting)
        root.put("flashlightEnabled", s.flashlightEnabled)
        root.put("volumetricFog", s.volumetricFog)
        root.put("filmGrain", s.filmGrain)
        root.put("goreLevel", s.goreLevel.toDouble())
        root.put("shellParticles", s.shellParticles)
        root.put("cameraBob", s.cameraBob)
        root.put("screenShake", s.screenShake.toDouble())
        root.put("showFps", s.showFps)
        root.put("showMinimap", s.showMinimap)
        root.put("masterVolume", s.masterVolume.toDouble())
        root.put("sfxVolume", s.sfxVolume.toDouble())
        root.put("zombieVolume", s.zombieVolume.toDouble())
        root.put("musicVolume", s.musicVolume.toDouble())
        root.put("hapticsEnabled", s.hapticsEnabled)
        root.put("hapticsIntensity", s.hapticsIntensity.toDouble())

        val hudObj = JSONObject()
        s.hudLayout.forEach { (id, cfg) ->
            hudObj.put(
                id.name,
                JSONObject()
                    .put("x", cfg.x.toDouble())
                    .put("y", cfg.y.toDouble())
                    .put("scale", cfg.scale.toDouble())
                    .put("opacity", cfg.opacity.toDouble())
                    .put("visible", cfg.visible)
            )
        }
        root.put("hudLayout", hudObj)
        return root.toString()
    }

    private fun decodeSettings(raw: String?): GameSettings {
        if (raw.isNullOrBlank()) return GameSettings()
        return runCatching {
            val o = JSONObject(raw)
            val preset = runCatching {
                ControlPreset.valueOf(o.optString("controlPreset", ControlPreset.TWO_FINGER.name))
            }.getOrDefault(ControlPreset.TWO_FINGER)
            val gfxPreset = runCatching {
                GraphicsPreset.valueOf(o.optString("graphicsPreset", GraphicsPreset.HIGH.name))
            }.getOrDefault(GraphicsPreset.HIGH)

            val defaultMap = defaultHudLayout(preset).toMutableMap()
            val hudObj = o.optJSONObject("hudLayout")
            if (hudObj != null) {
                HudControlId.entries.forEach { id ->
                    val entry = hudObj.optJSONObject(id.name)
                    if (entry != null) {
                        defaultMap[id] = HudControlConfig(
                            x = entry.optDouble("x", defaultMap[id]!!.x.toDouble()).toFloat().coerceIn(0.05f, 0.95f),
                            y = entry.optDouble("y", defaultMap[id]!!.y.toDouble()).toFloat().coerceIn(0.07f, 0.93f),
                            scale = entry.optDouble("scale", defaultMap[id]!!.scale.toDouble()).toFloat().coerceIn(0.6f, 1.6f),
                            opacity = entry.optDouble("opacity", defaultMap[id]!!.opacity.toDouble()).toFloat().coerceIn(0.2f, 1.0f),
                            visible = entry.optBoolean("visible", true),
                        )
                    }
                }
            }

            GameSettings(
                callsign = o.optString("callsign", "OPERATOR-1").take(14),
                controlPreset = preset,
                lookSensitivityX = o.optDouble("lookSensitivityX", 1.0).toFloat(),
                lookSensitivityY = o.optDouble("lookSensitivityY", 0.8).toFloat(),
                adsSensitivityMult = o.optDouble("adsSensitivityMult", 0.55).toFloat(),
                gyroEnabled = o.optBoolean("gyroEnabled", false),
                gyroSensitivity = o.optDouble("gyroSensitivity", 1.0).toFloat(),
                invertY = o.optBoolean("invertY", false),
                autoFire = o.optBoolean("autoFire", false),
                aimAssist = o.optDouble("aimAssist", 0.55).toFloat(),
                floatingJoystick = o.optBoolean("floatingJoystick", true),
                sprintToggle = o.optBoolean("sprintToggle", true),
                leftHandedLayout = o.optBoolean("leftHandedLayout", false),
                graphicsPreset = gfxPreset,
                resolutionScale = o.optDouble("resolutionScale", 0.62).toFloat().coerceIn(0.35f, 1.0f),
                targetFps = o.optInt("targetFps", 60),
                dynamicLighting = o.optBoolean("dynamicLighting", true),
                flashlightEnabled = o.optBoolean("flashlightEnabled", true),
                volumetricFog = o.optBoolean("volumetricFog", true),
                filmGrain = o.optBoolean("filmGrain", true),
                goreLevel = o.optDouble("goreLevel", 1.0).toFloat(),
                shellParticles = o.optBoolean("shellParticles", true),
                cameraBob = o.optBoolean("cameraBob", true),
                screenShake = o.optDouble("screenShake", 1.0).toFloat(),
                showFps = o.optBoolean("showFps", false),
                showMinimap = o.optBoolean("showMinimap", true),
                masterVolume = o.optDouble("masterVolume", 0.85).toFloat(),
                sfxVolume = o.optDouble("sfxVolume", 0.9).toFloat(),
                zombieVolume = o.optDouble("zombieVolume", 0.85).toFloat(),
                musicVolume = o.optDouble("musicVolume", 0.65).toFloat(),
                hapticsEnabled = o.optBoolean("hapticsEnabled", true),
                hapticsIntensity = o.optDouble("hapticsIntensity", 0.85).toFloat(),
                hudLayout = defaultMap,
            )
        }.getOrDefault(GameSettings())
    }

    private fun encodeStats(s: CareerStats): String {
        val arr = JSONArray()
        s.unlockedIntelIds.forEach { arr.put(it) }
        return JSONObject()
            .put("bestRound", s.bestRound)
            .put("totalKills", s.totalKills)
            .put("totalHeadshots", s.totalHeadshots)
            .put("totalEscapes", s.totalEscapes)
            .put("griefWins", s.griefWins)
            .put("highScore", s.highScore)
            .put("unlockedIntelIds", arr)
            .toString()
    }

    private fun decodeStats(raw: String?): CareerStats {
        if (raw.isNullOrBlank()) return CareerStats()
        return runCatching {
            val o = JSONObject(raw)
            val ids = mutableSetOf<String>()
            val arr = o.optJSONArray("unlockedIntelIds")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    ids.add(arr.getString(i))
                }
            }
            CareerStats(
                bestRound = o.optInt("bestRound", 0),
                totalKills = o.optInt("totalKills", 0),
                totalHeadshots = o.optInt("totalHeadshots", 0),
                totalEscapes = o.optInt("totalEscapes", 0),
                griefWins = o.optInt("griefWins", 0),
                highScore = o.optInt("highScore", 0),
                unlockedIntelIds = ids,
            )
        }.getOrDefault(CareerStats())
    }
}
