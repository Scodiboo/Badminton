package com.example

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.game.data.AppStrings
import com.example.game.model.MatchMode
import com.example.game.model.NavRoutes
import com.example.game.model.NetworkRole
import com.example.game.ui.GameViewModel
import com.example.game.ui.screens.GameScreen
import com.example.game.ui.screens.HomeScreen
import com.example.game.ui.screens.LanLobbyScreen
import com.example.game.ui.screens.ModeSelectScreen
import com.example.game.ui.screens.ProfileScreen
import com.example.game.ui.screens.ResultsScreen
import com.example.game.ui.screens.SettingsScreen
import com.example.game.ui.screens.SplashScreen
import com.example.ui.theme.SmashCourtTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge()
        setContent {
            SmashCourtTheme {
                SmashCourtApp()
            }
        }
    }
}

@Composable
fun SmashCourtApp(viewModel: GameViewModel = viewModel()) {
    val navController = rememberNavController()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.careerProfile.collectAsStateWithLifecycle()
    val matchConfig by viewModel.matchConfig.collectAsStateWithLifecycle()
    val hudState by viewModel.hudState.collectAsStateWithLifecycle()
    val lanLobbyState by viewModel.lanLobbyState.collectAsStateWithLifecycle()
    val profiler by viewModel.profiler.collectAsStateWithLifecycle()
    val renderTick by viewModel.renderTick.collectAsStateWithLifecycle()

    val strings = AppStrings.forLanguage(settings.language)
    val effectiveQuality = viewModel.resolveEffectiveQuality(settings)

    LaunchedEffect(Unit) {
        viewModel.navigateToGameplay.collect {
            navController.navigate(NavRoutes.GAMEPLAY) {
                popUpTo(NavRoutes.HOME)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.lanDisconnectNotice.collect {
            navController.popBackStack(NavRoutes.HOME, inclusive = false)
        }
    }

    NavHost(
        navController = navController,
        startDestination = NavRoutes.SPLASH
    ) {
        composable(NavRoutes.SPLASH) {
            SplashScreen(
                strings = strings,
                onFinished = {
                    navController.navigate(NavRoutes.HOME) {
                        popUpTo(NavRoutes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(NavRoutes.HOME) {
            HomeScreen(
                strings = strings,
                profile = profile,
                matchConfig = matchConfig,
                onQuick1v1 = {
                    viewModel.audioManager.playUiTap()
                    viewModel.startNewOfflineMatch(MatchMode.SINGLES_1V1)
                    navController.navigate(NavRoutes.GAMEPLAY)
                },
                onQuick2v2 = {
                    viewModel.audioManager.playUiTap()
                    viewModel.startNewOfflineMatch(MatchMode.DOUBLES_2V2)
                    navController.navigate(NavRoutes.GAMEPLAY)
                },
                onOpenLanLobby = {
                    viewModel.audioManager.playUiTap()
                    viewModel.openLanLobby()
                    navController.navigate(NavRoutes.LAN_LOBBY)
                },
                onOpenModeSelect = {
                    viewModel.audioManager.playUiTap()
                    navController.navigate(NavRoutes.MODE_SELECT)
                },
                onOpenProfile = {
                    viewModel.audioManager.playUiTap()
                    navController.navigate(NavRoutes.PROFILE)
                },
                onOpenSettings = {
                    viewModel.audioManager.playUiTap()
                    navController.navigate(NavRoutes.SETTINGS)
                }
            )
        }

        composable(NavRoutes.LAN_LOBBY) {
            LanLobbyScreen(
                strings = strings,
                lobbyState = lanLobbyState,
                onHostRoom = viewModel::hostLanRoom,
                onJoinRoom = viewModel::joinLanRoom,
                onSwitchTeam = viewModel::switchLanTeam,
                onToggleReady = viewModel::toggleLanReady,
                onStartMatch = viewModel::startLanMatch,
                onLeaveRoom = {
                    viewModel.leaveLanLobby()
                    viewModel.openLanLobby()
                },
                onBackHome = {
                    viewModel.leaveLanLobby()
                    navController.popBackStack()
                }
            )
        }

        composable(NavRoutes.MODE_SELECT) {
            ModeSelectScreen(
                strings = strings,
                config = matchConfig,
                controlScheme = settings.controlScheme,
                courtTheme = settings.courtTheme,
                onUpdateConfig = viewModel::updateMatchConfig,
                onSelectControlScheme = viewModel::setControlScheme,
                onSelectCourtTheme = viewModel::setCourtTheme,
                onStartMatch = {
                    viewModel.audioManager.playUiTap()
                    viewModel.startNewOfflineMatch()
                    navController.navigate(NavRoutes.GAMEPLAY) {
                        popUpTo(NavRoutes.HOME)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(NavRoutes.GAMEPLAY) {
            GameScreen(
                engine = viewModel.engine,
                hudState = hudState,
                settings = settings,
                effectiveQuality = effectiveQuality,
                profiler = profiler,
                renderTick = renderTick,
                strings = strings,
                onAnimationFrame = viewModel::onAnimationFrame,
                onMoveX = viewModel::setMoveInput,
                onJump = viewModel::triggerJump,
                onShot = viewModel::triggerShot,
                onPauseToggle = viewModel::togglePause,
                onRestartMatch = {
                    if (matchConfig.networkRole == NetworkRole.OFFLINE) {
                        viewModel.startNewOfflineMatch()
                    } else {
                        viewModel.togglePause(false)
                    }
                },
                onMatchFinished = {
                    navController.navigate(NavRoutes.RESULTS) {
                        popUpTo(NavRoutes.GAMEPLAY) { inclusive = true }
                    }
                },
                onQuitMatch = {
                    viewModel.leaveLanLobby()
                    navController.popBackStack(NavRoutes.HOME, inclusive = false)
                }
            )
        }

        composable(NavRoutes.RESULTS) {
            ResultsScreen(
                strings = strings,
                hudState = hudState,
                onRematch = {
                    viewModel.audioManager.playUiTap()
                    if (matchConfig.networkRole == NetworkRole.OFFLINE) {
                        viewModel.startNewOfflineMatch()
                        navController.navigate(NavRoutes.GAMEPLAY) {
                            popUpTo(NavRoutes.RESULTS) { inclusive = true }
                        }
                    } else if (matchConfig.networkRole == NetworkRole.LAN_HOST) {
                        viewModel.startLanMatch()
                    } else {
                        viewModel.leaveLanLobby()
                        navController.popBackStack(NavRoutes.HOME, inclusive = false)
                    }
                },
                onBackHome = {
                    viewModel.leaveLanLobby()
                    navController.popBackStack(NavRoutes.HOME, inclusive = false)
                }
            )
        }

        composable(NavRoutes.SETTINGS) {
            SettingsScreen(
                strings = strings,
                settings = settings,
                effectiveQuality = effectiveQuality,
                onToggleSound = viewModel::setSoundEnabled,
                onToggleHaptics = viewModel::setHapticsEnabled,
                onSelectControlScheme = viewModel::setControlScheme,
                onSelectQuality = viewModel::setQualityPreset,
                onSelectFpsCap = viewModel::setFpsCap,
                onToggleBatterySaver = viewModel::setBatterySaver,
                onToggleProfiler = viewModel::setShowProfiler,
                onSelectLanguage = viewModel::setLanguage,
                onBack = { navController.popBackStack() }
            )
        }

        composable(NavRoutes.PROFILE) {
            ProfileScreen(
                strings = strings,
                profile = profile,
                onResetStats = viewModel::resetCareerStats,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
