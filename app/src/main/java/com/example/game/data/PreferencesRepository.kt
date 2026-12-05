package com.example.game.data

import android.app.ActivityManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.model.AppLanguage
import com.example.game.model.AppSettings
import com.example.game.model.CareerProfile
import com.example.game.model.ControlScheme
import com.example.game.model.CourtTheme
import com.example.game.model.QualityPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.max

private val Context.smashCourtDataStore: DataStore<Preferences> by preferencesDataStore(name = "smashcourt_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SOUND = booleanPreferencesKey("sound_enabled")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val CONTROL_SCHEME = stringPreferencesKey("control_scheme")
        val QUALITY = stringPreferencesKey("quality_preset")
        val FPS_CAP = intPreferencesKey("fps_cap")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val PROFILER = booleanPreferencesKey("show_profiler")
        val LANGUAGE = stringPreferencesKey("language")
        val COURT_THEME = stringPreferencesKey("court_theme")

        val MATCHES_PLAYED = intPreferencesKey("matches_played")
        val WINS = intPreferencesKey("wins")
        val PERFECT_HITS = intPreferencesKey("perfect_hits")
        val FASTEST_SMASH = intPreferencesKey("fastest_smash_kmh")
        val LONGEST_RALLY = intPreferencesKey("longest_rally")
    }

    val settingsFlow: Flow<AppSettings> = context.smashCourtDataStore.data.map { prefs ->
        AppSettings(
            soundEnabled = prefs[Keys.SOUND] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            controlScheme = runCatching {
                ControlScheme.valueOf(prefs[Keys.CONTROL_SCHEME] ?: ControlScheme.STANDARD_JOYSTICK.name)
            }.getOrDefault(ControlScheme.STANDARD_JOYSTICK),
            qualityPreset = runCatching {
                QualityPreset.valueOf(prefs[Keys.QUALITY] ?: QualityPreset.AUTO.name)
            }.getOrDefault(QualityPreset.AUTO),
            fpsCap = prefs[Keys.FPS_CAP] ?: 60,
            batterySaver = prefs[Keys.BATTERY_SAVER] ?: false,
            showProfiler = prefs[Keys.PROFILER] ?: false,
            language = runCatching {
                AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.EN.name)
            }.getOrDefault(AppLanguage.EN),
            courtTheme = runCatching {
                CourtTheme.valueOf(prefs[Keys.COURT_THEME] ?: CourtTheme.EMERALD.name)
            }.getOrDefault(CourtTheme.EMERALD)
        )
    }

    val profileFlow: Flow<CareerProfile> = context.smashCourtDataStore.data.map { prefs ->
        CareerProfile(
            matchesPlayed = prefs[Keys.MATCHES_PLAYED] ?: 0,
            wins = prefs[Keys.WINS] ?: 0,
            perfectHits = prefs[Keys.PERFECT_HITS] ?: 0,
            fastestSmashKmh = prefs[Keys.FASTEST_SMASH] ?: 0,
            longestRally = prefs[Keys.LONGEST_RALLY] ?: 0
        )
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.smashCourtDataStore.edit { prefs ->
            val current = AppSettings(
                soundEnabled = prefs[Keys.SOUND] ?: true,
                hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
                controlScheme = runCatching {
                    ControlScheme.valueOf(prefs[Keys.CONTROL_SCHEME] ?: ControlScheme.STANDARD_JOYSTICK.name)
                }.getOrDefault(ControlScheme.STANDARD_JOYSTICK),
                qualityPreset = runCatching {
                    QualityPreset.valueOf(prefs[Keys.QUALITY] ?: QualityPreset.AUTO.name)
                }.getOrDefault(QualityPreset.AUTO),
                fpsCap = prefs[Keys.FPS_CAP] ?: 60,
                batterySaver = prefs[Keys.BATTERY_SAVER] ?: false,
                showProfiler = prefs[Keys.PROFILER] ?: false,
                language = runCatching {
                    AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.EN.name)
                }.getOrDefault(AppLanguage.EN),
                courtTheme = runCatching {
                    CourtTheme.valueOf(prefs[Keys.COURT_THEME] ?: CourtTheme.EMERALD.name)
                }.getOrDefault(CourtTheme.EMERALD)
            )
            val updated = transform(current)
            prefs[Keys.SOUND] = updated.soundEnabled
            prefs[Keys.HAPTICS] = updated.hapticsEnabled
            prefs[Keys.CONTROL_SCHEME] = updated.controlScheme.name
            prefs[Keys.QUALITY] = updated.qualityPreset.name
            prefs[Keys.FPS_CAP] = updated.fpsCap
            prefs[Keys.BATTERY_SAVER] = updated.batterySaver
            prefs[Keys.PROFILER] = updated.showProfiler
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.COURT_THEME] = updated.courtTheme.name
        }
    }

    suspend fun recordMatchResult(
        won: Boolean,
        perfectHits: Int,
        maxSmashKmh: Int,
        longestRally: Int
    ) {
        context.smashCourtDataStore.edit { prefs ->
            prefs[Keys.MATCHES_PLAYED] = (prefs[Keys.MATCHES_PLAYED] ?: 0) + 1
            if (won) prefs[Keys.WINS] = (prefs[Keys.WINS] ?: 0) + 1
            prefs[Keys.PERFECT_HITS] = (prefs[Keys.PERFECT_HITS] ?: 0) + perfectHits
            prefs[Keys.FASTEST_SMASH] = max(prefs[Keys.FASTEST_SMASH] ?: 0, maxSmashKmh)
            prefs[Keys.LONGEST_RALLY] = max(prefs[Keys.LONGEST_RALLY] ?: 0, longestRally)
        }
    }

    suspend fun resetCareerStats() {
        context.smashCourtDataStore.edit { prefs ->
            prefs[Keys.MATCHES_PLAYED] = 0
            prefs[Keys.WINS] = 0
            prefs[Keys.PERFECT_HITS] = 0
            prefs[Keys.FASTEST_SMASH] = 0
            prefs[Keys.LONGEST_RALLY] = 0
        }
    }

    fun detectDeviceQuality(): QualityPreset {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem / (1024f * 1024f * 1024f)
            when {
                totalGb <= 2.4f -> QualityPreset.LOW
                totalGb <= 4.5f -> QualityPreset.MEDIUM
                else -> QualityPreset.HIGH
            }
        }.getOrDefault(QualityPreset.MEDIUM)
    }
}
