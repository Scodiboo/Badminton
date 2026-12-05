package com.example

import com.example.game.engine.BadmintonGameEngine
import com.example.game.engine.BadmintonPhysics
import com.example.game.model.BotDifficulty
import com.example.game.model.MatchConfig
import com.example.game.model.MatchMode
import com.example.game.model.RallyPhase
import com.example.game.model.ShotType
import com.example.game.model.ShuttleState
import com.example.game.model.Team
import com.example.game.model.TimingQuality
import org.junit.Assert.assertEquals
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
}
