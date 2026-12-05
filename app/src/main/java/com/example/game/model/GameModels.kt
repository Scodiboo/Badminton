package com.example.game.model

import androidx.compose.runtime.Immutable

enum class MatchMode {
    SINGLES_1V1,
    DOUBLES_2V2
}

enum class BotDifficulty(val reactionDelaySec: Float, val speedMultiplier: Float, val errorMargin: Float) {
    EASY(reactionDelaySec = 0.28f, speedMultiplier = 0.68f, errorMargin = 0.42f),
    MEDIUM(reactionDelaySec = 0.14f, speedMultiplier = 0.88f, errorMargin = 0.18f),
    HARD(reactionDelaySec = 0.05f, speedMultiplier = 1.04f, errorMargin = 0.05f)
}

enum class ControlScheme {
    STANDARD_JOYSTICK,
    ONE_THUMB
}

enum class ShotType {
    SERVE,
    SMASH,
    DROP,
    CLEAR
}

enum class TimingQuality {
    NONE,
    EARLY,
    GOOD,
    PERFECT,
    LATE
}

enum class Team {
    TEAM_A, // Left side
    TEAM_B  // Right side
}

enum class CourtTheme {
    EMERALD,
    CLAY,
    MIDNIGHT
}

enum class QualityPreset {
    AUTO,
    LOW,
    MEDIUM,
    HIGH
}

enum class AppLanguage(val label: String) {
    EN("English"),
    ES("Español"),
    ID("Bahasa")
}

enum class RallyPhase {
    SERVE_WAIT,
    RALLY_ACTIVE,
    POINT_SCORED,
    SET_OVER,
    MATCH_OVER
}

enum class NetworkRole {
    OFFLINE,
    LAN_HOST,
    LAN_CLIENT
}

enum class LanLobbyPhase {
    BROWSE,
    IN_ROOM
}

object NavRoutes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val MODE_SELECT = "mode_select"
    const val LAN_LOBBY = "lan_lobby"
    const val GAMEPLAY = "gameplay"
    const val RESULTS = "results"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"
}

@Immutable
data class MatchConfig(
    val mode: MatchMode = MatchMode.SINGLES_1V1,
    val difficulty: BotDifficulty = BotDifficulty.MEDIUM,
    val bestOfThree: Boolean = true,
    val courtTheme: CourtTheme = CourtTheme.EMERALD,
    val networkRole: NetworkRole = NetworkRole.OFFLINE,
    val localTeam: Team = Team.TEAM_A,
    val localPlayerId: Int = 0
)

@Immutable
data class AppSettings(
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val controlScheme: ControlScheme = ControlScheme.STANDARD_JOYSTICK,
    val qualityPreset: QualityPreset = QualityPreset.AUTO,
    val fpsCap: Int = 60,
    val batterySaver: Boolean = false,
    val showProfiler: Boolean = false,
    val language: AppLanguage = AppLanguage.EN,
    val courtTheme: CourtTheme = CourtTheme.EMERALD
)

@Immutable
data class CareerProfile(
    val playerName: String = "Ace Striker",
    val matchesPlayed: Int = 0,
    val wins: Int = 0,
    val perfectHits: Int = 0,
    val fastestSmashKmh: Int = 0,
    val longestRally: Int = 0
)

@Immutable
data class SetScore(
    val teamA: Int,
    val teamB: Int
)

@Immutable
data class DiscoveredLanRoom(
    val roomCode: String,
    val hostName: String,
    val hostIp: String,
    val gamePort: Int,
    val mode: MatchMode,
    val playerCount: Int,
    val maxPlayers: Int,
    val lastSeenMs: Long
)

@Immutable
data class LobbyPlayerSlot(
    val playerId: Int,
    val clientId: String,
    val name: String,
    val team: Team,
    val isHost: Boolean,
    val isReady: Boolean,
    val isBot: Boolean = false,
    val connected: Boolean = true
)

@Immutable
data class LanLobbyUiState(
    val phase: LanLobbyPhase = LanLobbyPhase.BROWSE,
    val isHost: Boolean = false,
    val roomCode: String = "",
    val localIp: String = "0.0.0.0",
    val selectedMode: MatchMode = MatchMode.SINGLES_1V1,
    val botDifficulty: BotDifficulty = BotDifficulty.MEDIUM,
    val discoveredRooms: List<DiscoveredLanRoom> = emptyList(),
    val slots: List<LobbyPlayerSlot> = emptyList(),
    val myClientId: String = "",
    val statusMessage: String = "",
    val errorMessage: String = "",
    val pingMs: Int = 0,
    val isConnecting: Boolean = false
)

@Immutable
data class MatchHudState(
    val teamAPoints: Int = 0,
    val teamBPoints: Int = 0,
    val teamASets: Int = 0,
    val teamBSets: Int = 0,
    val currentSetIndex: Int = 1,
    val completedSets: List<SetScore> = emptyList(),
    val servingTeam: Team = Team.TEAM_A,
    val phase: RallyPhase = RallyPhase.SERVE_WAIT,
    val isPaused: Boolean = false,
    val calloutText: String = "",
    val calloutType: TimingQuality = TimingQuality.NONE,
    val rallyHits: Int = 0,
    val isMatchPoint: Boolean = false,
    val isSetPoint: Boolean = false,
    val winnerTeam: Team? = null,
    val lastShotSpeedKmh: Int = 0,
    val maxShotSpeedKmh: Int = 0,
    val perfectHitCount: Int = 0,
    val smashCount: Int = 0,
    val longestRally: Int = 0,
    val humanCanServe: Boolean = true,
    val timingWindowActive: Boolean = false,
    val timingQualityPreview: TimingQuality = TimingQuality.NONE,
    val localTeam: Team = Team.TEAM_A,
    val networkRole: NetworkRole = NetworkRole.OFFLINE,
    val pingMs: Int = 0
)

@Immutable
data class ProfilerMetrics(
    val fps: Int = 60,
    val frameTimeMs: Float = 16.6f,
    val physicsTimeMs: Float = 0.4f,
    val usedHeapMb: Int = 0,
    val effectiveQuality: QualityPreset = QualityPreset.HIGH
)

class PlayerEntity(
    val id: Int,
    val team: Team,
    var isHuman: Boolean,
    var isRemoteHuman: Boolean = false,
    val isFrontDoubles: Boolean,
    var x: Float,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var isGrounded: Boolean = true,
    var swingTimer: Float = 0f,
    var swingDuration: Float = 0.24f,
    var lastShotType: ShotType = ShotType.CLEAR,
    var reactionCooldown: Float = 0f,
    var targetX: Float = x,
    var wantsJump: Boolean = false,
    var stridePhase: Float = 0f
)

class ShuttleState(
    var x: Float = -3.2f,
    var y: Float = 1.35f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var angleRad: Float = 0f,
    var angularVel: Float = 0f,
    var lastHitByTeam: Team = Team.TEAM_A,
    var lastHitByPlayerId: Int = 0,
    var inFlight: Boolean = false,
    var isServeShot: Boolean = false,
    var hitPowerFactor: Float = 1f
)

data class PlayerInputState(
    var moveX: Float = 0f,
    var jumpPressed: Boolean = false,
    var pendingShot: ShotType? = null
)
