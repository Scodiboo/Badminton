package com.example.game.net

import com.example.game.model.BotDifficulty
import com.example.game.model.CourtTheme
import com.example.game.model.DiscoveredLanRoom
import com.example.game.model.LobbyPlayerSlot
import com.example.game.model.MatchMode
import com.example.game.model.RallyPhase
import com.example.game.model.ShotType
import com.example.game.model.Team
import com.example.game.model.TimingQuality

data class NetPlayerSnap(
    val id: Int,
    val team: Team,
    val isRemoteOrHuman: Boolean,
    val isFrontDoubles: Boolean,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val swingTimer: Float,
    val stridePhase: Float
)

data class NetGameStateSnap(
    val seq: Int,
    val phase: RallyPhase,
    val teamAPoints: Int,
    val teamBPoints: Int,
    val teamASets: Int,
    val teamBSets: Int,
    val currentSetIndex: Int,
    val servingTeam: Team,
    val rallyHits: Int,
    val shuttleX: Float,
    val shuttleY: Float,
    val shuttleVx: Float,
    val shuttleVy: Float,
    val shuttleAngle: Float,
    val shuttleInFlight: Boolean,
    val shuttlePower: Float,
    val lastHitTeam: Team,
    val winnerTeam: Team?,
    val calloutType: TimingQuality,
    val calloutText: String,
    val players: List<NetPlayerSnap>
)

data class NetInputMsg(
    val clientId: String,
    val seq: Int,
    val moveX: Float,
    val jumpPressed: Boolean,
    val shot: ShotType?
)

/**
 * Compact UTF-8 pipe-delimited UDP packet encoder/decoder (< 300 bytes per state packet).
 */
object NetworkProtocol {
    const val DISCOVERY_PORT = 45821
    const val GAME_PORT = 45822

    private fun clean(s: String): String = s.replace("|", " ").replace(";", " ").replace(",", " ").trim()

    fun encodeBeacon(
        roomCode: String,
        hostName: String,
        mode: MatchMode,
        playerCount: Int,
        maxPlayers: Int,
        hostIp: String,
        gamePort: Int = GAME_PORT
    ): ByteArray {
        val raw = "BEACON|$roomCode|${clean(hostName)}|${mode.name}|$playerCount|$maxPlayers|$hostIp|$gamePort"
        return raw.toByteArray(Charsets.UTF_8)
    }

    fun decodeBeacon(raw: String, senderIp: String, nowMs: Long): DiscoveredLanRoom? {
        val parts = raw.split("|")
        if (parts.size < 8 || parts[0] != "BEACON") return null
        val mode = runCatching { MatchMode.valueOf(parts[3]) }.getOrNull() ?: return null
        val ip = if (parts[6].isNotBlank() && parts[6] != "0.0.0.0") parts[6] else senderIp
        return DiscoveredLanRoom(
            roomCode = parts[1],
            hostName = parts[2],
            hostIp = ip,
            gamePort = parts[7].toIntOrNull() ?: GAME_PORT,
            mode = mode,
            playerCount = parts[4].toIntOrNull() ?: 1,
            maxPlayers = parts[5].toIntOrNull() ?: 2,
            lastSeenMs = nowMs
        )
    }

    fun encodeJoin(clientId: String, name: String): ByteArray =
        "JOIN|$clientId|${clean(name)}".toByteArray(Charsets.UTF_8)

    fun encodeWelcome(
        assignedPlayerId: Int,
        roomCode: String,
        mode: MatchMode,
        difficulty: BotDifficulty,
        bestOfThree: Boolean
    ): ByteArray =
        "WELCOME|$assignedPlayerId|$roomCode|${mode.name}|${difficulty.name}|${if (bestOfThree) 1 else 0}"
            .toByteArray(Charsets.UTF_8)

    fun encodeTeamChange(clientId: String, team: Team): ByteArray =
        "TEAM|$clientId|${team.name}".toByteArray(Charsets.UTF_8)

    fun encodeReady(clientId: String, ready: Boolean): ByteArray =
        "READY|$clientId|${if (ready) 1 else 0}".toByteArray(Charsets.UTF_8)

    fun encodeLeave(clientId: String): ByteArray =
        "LEAVE|$clientId".toByteArray(Charsets.UTF_8)

    fun encodeLobby(
        roomCode: String,
        mode: MatchMode,
        difficulty: BotDifficulty,
        slots: List<LobbyPlayerSlot>
    ): ByteArray {
        val slotsStr = slots.joinToString(";") { s ->
            "${s.playerId},${clean(s.clientId)},${clean(s.name)},${s.team.name},${if (s.isHost) 1 else 0},${if (s.isReady) 1 else 0},${if (s.isBot) 1 else 0},${if (s.connected) 1 else 0}"
        }
        return "LOBBY|$roomCode|${mode.name}|${difficulty.name}|$slotsStr".toByteArray(Charsets.UTF_8)
    }

    fun decodeLobby(parts: List<String>): Triple<MatchMode, BotDifficulty, List<LobbyPlayerSlot>>? {
        if (parts.size < 5 || parts[0] != "LOBBY") return null
        val mode = runCatching { MatchMode.valueOf(parts[2]) }.getOrDefault(MatchMode.SINGLES_1V1)
        val diff = runCatching { BotDifficulty.valueOf(parts[3]) }.getOrDefault(BotDifficulty.MEDIUM)
        val slotsRaw = parts[4]
        val list = if (slotsRaw.isBlank()) emptyList() else slotsRaw.split(";").mapNotNull { entry ->
            val f = entry.split(",")
            if (f.size < 8) return@mapNotNull null
            LobbyPlayerSlot(
                playerId = f[0].toIntOrNull() ?: 0,
                clientId = f[1],
                name = f[2],
                team = runCatching { Team.valueOf(f[3]) }.getOrDefault(Team.TEAM_A),
                isHost = f[4] == "1",
                isReady = f[5] == "1",
                isBot = f[6] == "1",
                connected = f[7] == "1"
            )
        }
        return Triple(mode, diff, list)
    }

    fun encodeStart(bestOfThree: Boolean, courtTheme: CourtTheme): ByteArray =
        "START|${if (bestOfThree) 1 else 0}|${courtTheme.name}".toByteArray(Charsets.UTF_8)

    fun encodePing(clientId: String, tsMs: Long): ByteArray =
        "PING|$clientId|$tsMs".toByteArray(Charsets.UTF_8)

    fun encodePong(tsMs: Long): ByteArray =
        "PONG|$tsMs".toByteArray(Charsets.UTF_8)

    fun encodeInput(clientId: String, seq: Int, moveX: Float, jump: Boolean, shot: ShotType?): ByteArray {
        val shotStr = shot?.name ?: "NONE"
        val mx = String.format(java.util.Locale.US, "%.2f", moveX)
        return "INPUT|$clientId|$seq|$mx|${if (jump) 1 else 0}|$shotStr".toByteArray(Charsets.UTF_8)
    }

    fun decodeInput(parts: List<String>): NetInputMsg? {
        if (parts.size < 6 || parts[0] != "INPUT") return null
        val shot = if (parts[5] == "NONE") null else runCatching { ShotType.valueOf(parts[5]) }.getOrNull()
        return NetInputMsg(
            clientId = parts[1],
            seq = parts[2].toIntOrNull() ?: 0,
            moveX = parts[3].toFloatOrNull() ?: 0f,
            jumpPressed = parts[4] == "1",
            shot = shot
        )
    }

    fun encodeState(snap: NetGameStateSnap): ByteArray {
        fun f(v: Float) = String.format(java.util.Locale.US, "%.3f", v)
        val playersStr = snap.players.joinToString(";") { p ->
            "${p.id},${p.team.name},${if (p.isRemoteOrHuman) 1 else 0},${if (p.isFrontDoubles) 1 else 0},${f(p.x)},${f(p.y)},${f(p.vx)},${f(p.vy)},${f(p.swingTimer)},${f(p.stridePhase)}"
        }
        val winStr = snap.winnerTeam?.name ?: "NONE"
        val raw = "STATE|${snap.seq}|${snap.phase.name}|${snap.teamAPoints}|${snap.teamBPoints}|" +
            "${snap.teamASets}|${snap.teamBSets}|${snap.currentSetIndex}|${snap.servingTeam.name}|" +
            "${snap.rallyHits}|${f(snap.shuttleX)}|${f(snap.shuttleY)}|${f(snap.shuttleVx)}|${f(snap.shuttleVy)}|" +
            "${f(snap.shuttleAngle)}|${if (snap.shuttleInFlight) 1 else 0}|${f(snap.shuttlePower)}|" +
            "${snap.lastHitTeam.name}|$winStr|${snap.calloutType.name}|${clean(snap.calloutText)}|$playersStr"
        return raw.toByteArray(Charsets.UTF_8)
    }

    fun decodeState(parts: List<String>): NetGameStateSnap? {
        if (parts.size < 22 || parts[0] != "STATE") return null
        val players = if (parts[21].isBlank()) emptyList() else parts[21].split(";").mapNotNull { entry ->
            val f = entry.split(",")
            if (f.size < 10) return@mapNotNull null
            NetPlayerSnap(
                id = f[0].toIntOrNull() ?: 0,
                team = runCatching { Team.valueOf(f[1]) }.getOrDefault(Team.TEAM_A),
                isRemoteOrHuman = f[2] == "1",
                isFrontDoubles = f[3] == "1",
                x = f[4].toFloatOrNull() ?: 0f,
                y = f[5].toFloatOrNull() ?: 0f,
                vx = f[6].toFloatOrNull() ?: 0f,
                vy = f[7].toFloatOrNull() ?: 0f,
                swingTimer = f[8].toFloatOrNull() ?: 0f,
                stridePhase = f[9].toFloatOrNull() ?: 0f
            )
        }
        return NetGameStateSnap(
            seq = parts[1].toIntOrNull() ?: 0,
            phase = runCatching { RallyPhase.valueOf(parts[2]) }.getOrDefault(RallyPhase.SERVE_WAIT),
            teamAPoints = parts[3].toIntOrNull() ?: 0,
            teamBPoints = parts[4].toIntOrNull() ?: 0,
            teamASets = parts[5].toIntOrNull() ?: 0,
            teamBSets = parts[6].toIntOrNull() ?: 0,
            currentSetIndex = parts[7].toIntOrNull() ?: 1,
            servingTeam = runCatching { Team.valueOf(parts[8]) }.getOrDefault(Team.TEAM_A),
            rallyHits = parts[9].toIntOrNull() ?: 0,
            shuttleX = parts[10].toFloatOrNull() ?: 0f,
            shuttleY = parts[11].toFloatOrNull() ?: 1.2f,
            shuttleVx = parts[12].toFloatOrNull() ?: 0f,
            shuttleVy = parts[13].toFloatOrNull() ?: 0f,
            shuttleAngle = parts[14].toFloatOrNull() ?: 0f,
            shuttleInFlight = parts[15] == "1",
            shuttlePower = parts[16].toFloatOrNull() ?: 1f,
            lastHitTeam = runCatching { Team.valueOf(parts[17]) }.getOrDefault(Team.TEAM_A),
            winnerTeam = if (parts[18] == "NONE") null else runCatching { Team.valueOf(parts[18]) }.getOrNull(),
            calloutType = runCatching { TimingQuality.valueOf(parts[19]) }.getOrDefault(TimingQuality.NONE),
            calloutText = parts[20],
            players = players
        )
    }
}
