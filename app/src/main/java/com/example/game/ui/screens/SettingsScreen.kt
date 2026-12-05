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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.data.UiStrings
import com.example.game.model.AppLanguage
import com.example.game.model.AppSettings
import com.example.game.model.ControlScheme
import com.example.game.model.QualityPreset
import com.example.ui.theme.ArenaBlack
import com.example.ui.theme.ArenaOutline
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.DeepOnLime
import com.example.ui.theme.ElectricLime
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    strings: UiStrings,
    settings: AppSettings,
    effectiveQuality: QualityPreset,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onSelectControlScheme: (ControlScheme) -> Unit,
    onSelectQuality: (QualityPreset) -> Unit,
    onSelectFpsCap: (Int) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    onToggleProfiler: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.backHomeLabel,
                        tint = TextPrimary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(Modifier.height(4.dp))

                SettingSwitchRow(
                    title = strings.soundFxLabel,
                    checked = settings.soundEnabled,
                    onCheckedChange = onToggleSound,
                    testTag = "switch_sound"
                )
                SettingSwitchRow(
                    title = strings.hapticsLabel,
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onToggleHaptics,
                    testTag = "switch_haptics"
                )
                SettingSwitchRow(
                    title = strings.batterySaverLabel,
                    checked = settings.batterySaver,
                    onCheckedChange = onToggleBatterySaver,
                    testTag = "switch_battery_saver"
                )
                SettingSwitchRow(
                    title = strings.profilerLabel,
                    checked = settings.showProfiler,
                    onCheckedChange = onToggleProfiler,
                    testTag = "switch_profiler"
                )

                Text(strings.controlsLabel, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectChip(
                        label = strings.standardControlsLabel,
                        selected = settings.controlScheme == ControlScheme.STANDARD_JOYSTICK,
                        onClick = { onSelectControlScheme(ControlScheme.STANDARD_JOYSTICK) },
                        modifier = Modifier.weight(1f).testTag("settings_ctrl_standard")
                    )
                    SelectChip(
                        label = strings.oneThumbLabel,
                        selected = settings.controlScheme == ControlScheme.ONE_THUMB,
                        onClick = { onSelectControlScheme(ControlScheme.ONE_THUMB) },
                        modifier = Modifier.weight(1f).testTag("settings_ctrl_onethumb")
                    )
                }

                Text(
                    "${strings.qualityLabel} (${effectiveQuality.name})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityPreset.entries.forEach { preset ->
                        SelectChip(
                            label = preset.name,
                            selected = settings.qualityPreset == preset,
                            onClick = { onSelectQuality(preset) },
                            modifier = Modifier.weight(1f).testTag("settings_quality_${preset.name.lowercase()}")
                        )
                    }
                }

                Text(strings.fpsCapLabel, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectChip(
                        label = "30 FPS",
                        selected = settings.fpsCap == 30,
                        onClick = { onSelectFpsCap(30) },
                        modifier = Modifier.weight(1f).testTag("settings_fps_30")
                    )
                    SelectChip(
                        label = "60 FPS",
                        selected = settings.fpsCap == 60,
                        onClick = { onSelectFpsCap(60) },
                        modifier = Modifier.weight(1f).testTag("settings_fps_60")
                    )
                }

                Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        SelectChip(
                            label = lang.label,
                            selected = settings.language == lang,
                            onClick = { onSelectLanguage(lang) },
                            modifier = Modifier.weight(1f).testTag("settings_lang_${lang.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Surface(
        color = ArenaSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ArenaOutline, RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = DeepOnLime,
                    checkedTrackColor = ElectricLime
                )
            )
        }
    }
}
