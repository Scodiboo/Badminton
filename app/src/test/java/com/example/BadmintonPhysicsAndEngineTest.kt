package com.example

import com.example.game.engine.BadmintonGameEngine
import com.example.game.engine.BadmintonPhysics
import com.example.game.model.BotDifficulty
import com.example.game.model.MatchConfig
import com.example.game.model.MatchMode
import com.example.game.model.NetworkRole
import com.example.game.model.RallyPhase
import com.example.game.model.ShotType
import com.example.game.model.ShuttleState
import com.example.game.model.Team
import com.example.game.model.TimingQuality
import com.example.game.net.NetworkProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BadmintonPhysicsAndEngineTest {

    @Test
    fun shuttleDragDeceleratesHorizontalSpeed() {
        val shuttle = ShuttleState(x = -2f, y = 2.5f, vx = 24f, vy = 2f, inFlight = true)
        val initialSpeed = shuttle.vx
        repeat(30) {
            BadmintonPhysics.stepShuttle(shuttle, BadmintonGameEngine.FIXED_DT)
        }
        assertTrue("Shuttlecock horizontal speed should decay due to aerodynamic drag", shuttle.vx < initialSpeed)
        assertTrue("Shuttlecock should cross toward the net", shuttle.x > -2f)
    }

    @Test
    fun perfectTimingGivesStrongerSmashThanLateTiming() {
        val (perfectVx, _) = BadmintonPhysics.computeShotVelocity(
            shotType = ShotType.SMASH,
            strikerTeam = Team.TEAM_A,
            strikerX = -1.5f,
            strikerY = 1.1f,
            timing = TimingQuality.PERFECT
        )
        val (lateVx, _) = BadmintonPhysics.computeShotVelocity(
            shotType = ShotType.SMASH,
            strikerTeam = Team.TEAM_A,
            strikerX = -1.5f,
            strikerY = 1.1f,
            timing = TimingQuality.LATE
        )
        assertTrue("Perfect timing should produce higher horizontal smash velocity", perfectVx > lateVx)
    }

    @Test
    fun doublesMatchSpawnsFourPlayersAndStartsRallyOnServe() {
        val engine = BadmintonGameEngine()
        engine.startMatch(
            MatchConfig(
                mode = MatchMode.DOUBLES_2V2,
                difficulty = BotDifficulty.MEDIUM,
                bestOfThree = true
            )
        )
        assertEquals(4, engine.players.size)
        assertEquals(RallyPhase.SERVE_WAIT, engine.snapshotHudState().phase)

        engine.triggerShot(ShotType.SERVE)
        engine.stepFrame(1f / 60f)

        assertEquals(RallyPhase.RALLY_ACTIVE, engine.snapshotHudState().phase)
        assertTrue("Shuttle should be in flight after serve", engine.shuttle.inFlight)
    }

    @Test
    fun networkProtocolRoundTripsBeaconInputAndState() {
        val beaconBytes = NetworkProtocol.encodeBeacon(
            roomCode = "K7P2QX",
            hostName = "HostAce",
            mode = MatchMode.DOUBLES_2V2,
            playerCount = 2,
            maxPlayers = 4,
            hostIp = "192.168.43.1"
        )
        val decodedBeacon = NetworkProtocol.decodeBeacon(
            String(beaconBytes, Charsets.UTF_8),
            "192.168.43.1",
            1000L
        )
        assertNotNull(decodedBeacon)
        assertEquals("K7P2QX", decodedBeacon?.roomCode)
        assertEquals(MatchMode.DOUBLES_2V2, decodedBeacon?.mode)

        val inputBytes = NetworkProtocol.encodeInput("c123", 42, -0.75f, jump = true, shot = ShotType.SMASH)
        val decodedInput = NetworkProtocol.decodeInput(String(inputBytes, Charsets.UTF_8).split("|"))
        assertNotNull(decodedInput)
        assertEquals("c123", decodedInput?.clientId)
        assertEquals(ShotType.SMASH, decodedInput?.shot)
        assertTrue(decodedInput?.jumpPressed == true)

        val hostEngine = BadmintonGameEngine()
        hostEngine.startMatch(
            MatchConfig(
                mode = MatchMode.SINGLES_1V1,
                networkRole = NetworkRole.LAN_HOST,
                localTeam = Team.TEAM_A,
                localPlayerId = 0
            ),
            remotePlayerIds = setOf(1)
        )
        hostEngine.triggerShot(ShotType.SERVE)
        hostEngine.stepFrame(1f / 60f)
        val snapBytes = NetworkProtocol.encodeState(hostEngine.exportNetworkSnapshot())
        val decodedSnap = NetworkProtocol.decodeState(String(snapBytes, Charsets.UTF_8).split("|"))
        assertNotNull(decodedSnap)
        assertEquals(RallyPhase.RALLY_ACTIVE, decodedSnap?.phase)
        assertEquals(2, decodedSnap?.players?.size)
    }

    @Test
    fun remotePlayerDisconnectConvertsToBotTakeover() {
        val engine = BadmintonGameEngine()
        engine.startMatch(
            MatchConfig(
                mode = MatchMode.SINGLES_1V1,
                networkRole = NetworkRole.LAN_HOST,
                localTeam = Team.TEAM_A,
                localPlayerId = 0
            ),
            remotePlayerIds = setOf(1)
        )
        assertTrue(engine.players[1].isRemoteHuman)
        engine.convertRemoteToBot(1, "Guest")
        assertFalse(engine.players[1].isRemoteHuman)
        assertTrue(engine.snapshotHudState().calloutText.contains("BOT"))
    }
}
