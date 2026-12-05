package com.example.game.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.data.UiStrings
import com.example.game.engine.BadmintonGameEngine
import com.example.game.model.AppSettings
import com.example.game.model.MatchHudState
import com.example.game.model.NetworkRole
import com.example.game.model.ProfilerMetrics
import com.example.game.model.QualityPreset
import com.example.game.model.RallyPhase
import com.example.game.model.ShotType
import com.example.game.model.Team
import com.example.game.model.TimingQuality
import com.example.game.ui.components.CourtCanvas
import com.example.game.ui.components.GameControlsOverlay
import com.example.ui.theme.ArenaBlack
import com.example.ui.theme.ArenaOutline
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.ArenaSurfaceHigh
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CourtMint
import com.example.ui.theme.DeepOnLime
import com.example.ui.theme.ElectricLime
import com.example.ui.theme.SmashCoral
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun GameScreen(
    engine: BadmintonGameEngine,
    hudState: MatchHudState,
    settings: AppSettings,
    effectiveQuality: QualityPreset,
    profiler: ProfilerMetrics,
    renderTick: Long,
    strings: UiStrings,
    onAnimationFrame: (Float, Long) -> Unit,
    onMoveX: (Float) -> Unit,
    onJump: () -> Unit,
    onShot: (ShotType) -> Unit,
    onPauseToggle: (Boolean) -> Unit,
    onRestartMatch: () -> Unit,
    onMatchFinished: () -> Unit,
    onQuitMatch: () -> Unit
) {
    val context = LocalContext.current

    // Switch dynamically to landscape for gameplay and restore portrait on exit
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val previous = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    BackHandler {
        onPauseToggle(!hudState.isPaused)
    }

    // Main 60/30 FPS paced animation loop
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    onAnimationFrame(dt, frameNanos)
                }
                lastNanos = frameNanos
            }
        }
    }

    LaunchedEffect(hudState.phase) {
        if (hudState.phase == RallyPhase.MATCH_OVER) {
            onMatchFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaBlack)
    ) {
        // 1. 2D Side-view Badminton Court & Physics Canvas
        CourtCanvas(
            engine = engine,
            courtTheme = settings.courtTheme,
            quality = effectiveQuality,
            timingPreview = hudState.timingQualityPreview,
            renderTick = renderTick,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Scoreboard HUD & Optional Profiler
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (settings.showProfiler) {
                    Surface(
                        color = ArenaSurface.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(1.dp, ArenaOutline, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = "${profiler.fps} FPS | ${String.format(Locale.US, "%.1f", profiler.frameTimeMs)}ms | ${profiler.usedHeapMb}MB | ${profiler.effectiveQuality.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CourtMint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }

                // Center Scoreboard Pill
                ScoreboardPill(hudState = hudState, strings = strings)

                IconButton(
                    onClick = { onPauseToggle(true) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_pause_match")
                        .background(ArenaSurface.copy(alpha = 0.88f), CircleShape)
                        .border(1.dp, ArenaOutline, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = strings.pauseTitle,
                        tint = TextPrimary
                    )
                }
            }
        }

        // 3. Center-top Callouts (PERFECT SMASH!, IN!, OUT!, SERVE HINT)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 68.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (hudState.humanCanServe) {
                Surface(
                    color = ElectricLime.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "${strings.serveHint} • ${strings.tapToServe}",
                        style = MaterialTheme.typography.labelLarge,
                        color = DeepOnLime,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = hudState.calloutText.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val badgeColor = when (hudState.calloutType) {
                    TimingQuality.PERFECT -> ChampionshipGold
                    TimingQuality.GOOD -> ElectricLime
                    else -> Color.White
                }
                Surface(
                    color = ArenaBlack.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .border(1.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = hudState.calloutText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 4. Touch Controls Overlay (Joystick + 4 Shot Buttons OR One-Thumb)
        GameControlsOverlay(
            controlScheme = settings.controlScheme,
            strings = strings,
            onMoveX = onMoveX,
            onJump = onJump,
            onShot = onShot,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        )

        // 5. Pause Dialog Overlay
        if (hudState.isPaused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ArenaBlack.copy(alpha = 0.76f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = ArenaSurface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .width(320.dp)
                        .border(1.dp, ArenaOutline, RoundedCornerShape(24.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.pauseTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Button(
                            onClick = { onPauseToggle(false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_resume_match"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricLime,
                                contentColor = DeepOnLime
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.resumeLabel, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onRestartMatch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_restart_match")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.restartLabel)
                        }
                        OutlinedButton(
                            onClick = onQuitMatch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_quit_match")
                        ) {
                            Text(strings.quitMatchLabel, color = SmashCoral)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreboardPill(hudState: MatchHudState, strings: UiStrings) {
    val leftLabel = if (hudState.localTeam == Team.TEAM_A) strings.youTag else {
        if (hudState.networkRole == NetworkRole.OFFLINE) "BOT" else strings.oppTag
    }
    val rightLabel = if (hudState.localTeam == Team.TEAM_B) strings.youTag else {
        if (hudState.networkRole == NetworkRole.OFFLINE) "BOT" else strings.oppTag
    }
    val leftColor = if (hudState.localTeam == Team.TEAM_A) ElectricLime else SmashCoral
    val rightColor = if (hudState.localTeam == Team.TEAM_B) ElectricLime else SmashCoral

    Surface(
        color = ArenaSurface.copy(alpha = 0.90f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.border(1.dp, ArenaOutline, RoundedCornerShape(18.dp))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Team A (Left)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hudState.servingTeam == Team.TEAM_A) {
                        Icon(
                            imageVector = Icons.Rounded.SportsTennis,
                            contentDescription = "Server",
                            tint = leftColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = leftColor
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${hudState.teamAPoints}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                // Set Center Divider
                Surface(
                    color = ArenaSurfaceHigh,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    val netBadge = if (hudState.networkRole != NetworkRole.OFFLINE && hudState.pingMs > 0) {
                        " • ${hudState.pingMs}ms"
                    } else ""
                    Text(
                        text = "${strings.setLabel} ${hudState.currentSetIndex} (${hudState.teamASets}-${hudState.teamBSets})$netBadge",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                // Team B (Right)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${hudState.teamBPoints}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = rightLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = rightColor
                    )
                    if (hudState.servingTeam == Team.TEAM_B) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.SportsTennis,
                            contentDescription = "Server",
                            tint = rightColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (hudState.isMatchPoint || hudState.isSetPoint) {
                Text(
                    text = if (hudState.isMatchPoint) strings.matchPointLabel else strings.setPointLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampionshipGold
                )
            }
        }
    }
}
