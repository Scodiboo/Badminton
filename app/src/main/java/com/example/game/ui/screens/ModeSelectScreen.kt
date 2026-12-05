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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.data.UiStrings
import com.example.game.model.BotDifficulty
import com.example.game.model.ControlScheme
import com.example.game.model.CourtTheme
import com.example.game.model.MatchConfig
import com.example.game.model.MatchMode
import com.example.ui.theme.ArenaBlack
import com.example.ui.theme.ArenaOutline
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.ArenaSurfaceHigh
import com.example.ui.theme.DeepOnLime
import com.example.ui.theme.ElectricLime
import com.example.ui.theme.LimeContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ModeSelectScreen(
    strings: UiStrings,
    config: MatchConfig,
    controlScheme: ControlScheme,
    courtTheme: CourtTheme,
    onUpdateConfig: ((MatchConfig) -> MatchConfig) -> Unit,
    onSelectControlScheme: (ControlScheme) -> Unit,
    onSelectCourtTheme: (CourtTheme) -> Unit,
    onStartMatch: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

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
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mode_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backHomeLabel,
                        tint = TextPrimary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.matchSetupTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Spacer(Modifier.height(4.dp))

                OptionGroup(title = strings.modeLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectChip(
                            label = strings.singlesLabel,
                            selected = config.mode == MatchMode.SINGLES_1V1,
                            onClick = { onUpdateConfig { it.copy(mode = MatchMode.SINGLES_1V1) } },
                            modifier = Modifier.weight(1f).testTag("opt_mode_1v1")
                        )
                        SelectChip(
                            label = strings.doublesLabel,
                            selected = config.mode == MatchMode.DOUBLES_2V2,
                            onClick = { onUpdateConfig { it.copy(mode = MatchMode.DOUBLES_2V2) } },
                            modifier = Modifier.weight(1f).testTag("opt_mode_2v2")
                        )
                    }
                }

                OptionGroup(title = strings.difficultyLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectChip(
                            label = strings.easyLabel,
                            selected = config.difficulty == BotDifficulty.EASY,
                            onClick = { onUpdateConfig { it.copy(difficulty = BotDifficulty.EASY) } },
                            modifier = Modifier.weight(1f).testTag("opt_diff_easy")
                        )
                        SelectChip(
                            label = strings.mediumLabel,
                            selected = config.difficulty == BotDifficulty.MEDIUM,
                            onClick = { onUpdateConfig { it.copy(difficulty = BotDifficulty.MEDIUM) } },
                            modifier = Modifier.weight(1f).testTag("opt_diff_medium")
                        )
                        SelectChip(
                            label = strings.hardLabel,
                            selected = config.difficulty == BotDifficulty.HARD,
                            onClick = { onUpdateConfig { it.copy(difficulty = BotDifficulty.HARD) } },
                            modifier = Modifier.weight(1f).testTag("opt_diff_hard")
                        )
                    }
                }

                OptionGroup(title = strings.formatLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectChip(
                            label = strings.bestOf3Label,
                            selected = config.bestOfThree,
                            onClick = { onUpdateConfig { it.copy(bestOfThree = true) } },
                            modifier = Modifier.weight(1f).testTag("opt_fmt_bo3")
                        )
                        SelectChip(
                            label = strings.singleSetLabel,
                            selected = !config.bestOfThree,
                            onClick = { onUpdateConfig { it.copy(bestOfThree = false) } },
                            modifier = Modifier.weight(1f).testTag("opt_fmt_single")
                        )
                    }
                }

                OptionGroup(title = strings.controlsLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectChip(
                            label = strings.standardControlsLabel,
                            selected = controlScheme == ControlScheme.STANDARD_JOYSTICK,
                            onClick = { onSelectControlScheme(ControlScheme.STANDARD_JOYSTICK) },
                            modifier = Modifier.weight(1f).testTag("opt_ctrl_standard")
                        )
                        SelectChip(
                            label = strings.oneThumbLabel,
                            selected = controlScheme == ControlScheme.ONE_THUMB,
                            onClick = { onSelectControlScheme(ControlScheme.ONE_THUMB) },
                            modifier = Modifier.weight(1f).testTag("opt_ctrl_onethumb")
                        )
                    }
                }

                OptionGroup(title = strings.courtThemeLabel) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectChip(
                            label = strings.emeraldLabel,
                            selected = courtTheme == CourtTheme.EMERALD,
                            onClick = { onSelectCourtTheme(CourtTheme.EMERALD) },
                            modifier = Modifier.weight(1f).testTag("opt_court_emerald")
                        )
                        SelectChip(
                            label = strings.clayLabel,
                            selected = courtTheme == CourtTheme.CLAY,
                            onClick = { onSelectCourtTheme(CourtTheme.CLAY) },
                            modifier = Modifier.weight(1f).testTag("opt_court_clay")
                        )
                        SelectChip(
                            label = strings.midnightLabel,
                            selected = courtTheme == CourtTheme.MIDNIGHT,
                            onClick = { onSelectCourtTheme(CourtTheme.MIDNIGHT) },
                            modifier = Modifier.weight(1f).testTag("opt_court_midnight")
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onStartMatch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("btn_start_configured_match"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricLime,
                    contentColor = DeepOnLime
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.startMatch,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OptionGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary
        )
        content()
    }
}

@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (selected) LimeContainer else ArenaSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) ElectricLime else ArenaOutline,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) ElectricLime else TextPrimary
            )
        }
    }
}
