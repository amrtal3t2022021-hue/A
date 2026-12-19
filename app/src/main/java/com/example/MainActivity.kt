package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameController
import com.example.game.model.AppScreen
import com.example.game.model.GameMode
import com.example.ui.screens.CommandDeckScreen
import com.example.ui.screens.DebriefScreen
import com.example.ui.screens.GameViewportScreen
import com.example.ui.screens.HudEditorScreen
import com.example.ui.screens.IntelArchiveScreen
import com.example.ui.screens.LanLobbyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DeadSectorTheme

class MainActivity : ComponentActivity() {

    private val controller: GameController by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Immersive sticky fullscreen bars during FPS play while preserving safeDrawing insets
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        setContent {
            DeadSectorTheme {
                DeadSectorApp(controller)
            }
        }
    }
}

@Composable
private fun DeadSectorApp(controller: GameController) {
    val screen by controller.screen.collectAsStateWithLifecycle()
    val settings by controller.settings.collectAsStateWithLifecycle()
    val stats by controller.stats.collectAsStateWithLifecycle()
    val hud by controller.hud.collectAsStateWithLifecycle()
    val lanState by controller.lanState.collectAsStateWithLifecycle()
    val debrief by controller.debrief.collectAsStateWithLifecycle()

    when (screen) {
        AppScreen.MENU -> CommandDeckScreen(
            callsign = settings.callsign,
            stats = stats,
            onStartStorySolo = { controller.startMatch(GameMode.STORY_SOLO) },
            onStartGriefBots = { controller.startMatch(GameMode.GRIEF_BOTS) },
            onOpenLanLobby = { controller.navigateTo(AppScreen.LAN_LOBBY) },
            onOpenSettings = { controller.navigateTo(AppScreen.SETTINGS) },
            onOpenIntel = { controller.navigateTo(AppScreen.INTEL) },
        )

        AppScreen.LAN_LOBBY -> LanLobbyScreen(
            callsign = settings.callsign,
            lanState = lanState,
            lanManager = controller.lanManager,
            onBack = { controller.navigateTo(AppScreen.MENU) },
        )

        AppScreen.PLAYING -> GameViewportScreen(
            controller = controller,
            hud = hud,
            settings = settings,
            onOpenSettings = { controller.navigateTo(AppScreen.SETTINGS) },
            onOpenHudEditor = { controller.navigateTo(AppScreen.HUD_EDITOR) },
            onExitMatch = { controller.navigateTo(AppScreen.MENU) },
        )

        AppScreen.SETTINGS -> SettingsScreen(
            settings = settings,
            gyroSupported = controller.isGyroSupported,
            onUpdateSettings = { controller.updateSettings(it) },
            onOpenHudEditor = { controller.navigateTo(AppScreen.HUD_EDITOR) },
            onBack = { controller.navigateBackFromSettings() },
        )

        AppScreen.HUD_EDITOR -> HudEditorScreen(
            settings = settings,
            onSaveLayout = { layout, preset ->
                controller.updateSettings { it.copy(hudLayout = layout, controlPreset = preset) }
            },
            onBack = { controller.navigateBackFromEditor() },
        )

        AppScreen.INTEL -> IntelArchiveScreen(
            unlockedIds = stats.unlockedIntelIds,
            onBack = { controller.navigateTo(AppScreen.MENU) },
        )

        AppScreen.DEBRIEF -> {
            val summary = debrief
            if (summary != null) {
                DebriefScreen(
                    summary = summary,
                    onPlayAgain = { controller.startMatch(summary.mode) },
                    onReturnToMenu = { controller.navigateTo(AppScreen.MENU) },
                )
            } else {
                controller.navigateTo(AppScreen.MENU)
            }
        }
    }
}
