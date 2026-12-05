package com.example.game.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.data.UiStrings
import com.example.game.model.MatchHudState
import com.example.game.model.NetworkRole
import com.example.game.model.Team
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

@Composable
fun ResultsScreen(
    strings: UiStrings,
    hudState: MatchHudState,
    onRematch: () -> Unit,
    onBackHome: () -> Unit
) {
    BackHandler(onBack = onBackHome)

    val won = hudState.winnerTeam == hudState.localTeam
    val bannerColor = if (won) ElectricLime else SmashCoral
    val leftLabel = if (hudState.localTeam == Team.TEAM_A) strings.youTag else {
        if (hudState.networkRole == NetworkRole.OFFLINE) "BOT" else strings.oppTag
    }
    val rightLabel = if (hudState.localTeam == Team.TEAM_B) strings.youTag else {
        if (hudState.networkRole == NetworkRole.OFFLINE) "BOT" else strings.oppTag
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = if (won) ChampionshipGold else TextSecondary,
                modifier = Modifier.size(64.dp)
            )

            Text(
                text = if (won) strings.victoryTitle else strings.defeatTitle,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = bannerColor
            )

            // Set Scoreboard Breakdown
            Surface(
                color = ArenaSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ArenaOutline, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            leftLabel,
                            style = MaterialTheme.typography.titleLarge,
                            color = if (hudState.localTeam == Team.TEAM_A) ElectricLime else SmashCoral
                        )
                        Text(
                            text = "${hudState.teamASets}  -  ${hudState.teamBSets}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary
                        )
                        Text(
                            rightLabel,
                            style = MaterialTheme.typography.titleLarge,
                            color = if (hudState.localTeam == Team.TEAM_B) ElectricLime else SmashCoral
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        hudState.completedSets.forEachIndexed { idx, setScore ->
                            Surface(
                                color = ArenaSurfaceHigh,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "${strings.setLabel} ${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = "${setScore.teamA} - ${setScore.teamB}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Match Performance Metrics
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ResultMetricCard(
                    label = strings.perfectHitsLabel,
                    value = "${hudState.perfectHitCount}",
                    accent = ChampionshipGold,
                    modifier = Modifier.weight(1f)
                )
                ResultMetricCard(
                    label = strings.fastestSmashLabel,
                    value = "${hudState.maxShotSpeedKmh} km/h",
                    accent = ElectricLime,
                    modifier = Modifier.weight(1f)
                )
                ResultMetricCard(
                    label = strings.longestRallyLabel,
                    value = "${hudState.longestRally}",
                    accent = CourtMint,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = onRematch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("btn_rematch"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricLime,
                    contentColor = DeepOnLime
                )
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.rematchLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onBackHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("btn_results_home"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.backHomeLabel)
            }
        }
    }
}

@Composable
private fun ResultMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ArenaSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(1.dp, ArenaOutline, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
