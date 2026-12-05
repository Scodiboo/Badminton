package com.example.game.engine

import com.example.game.model.MatchConfig
import com.example.game.model.MatchHudState
import com.example.game.model.MatchMode
import com.example.game.model.PlayerEntity
import com.example.game.model.PlayerInputState
import com.example.game.model.RallyPhase
import com.example.game.model.SetScore
import com.example.game.model.ShotType
import com.example.game.model.ShuttleState
import com.example.game.model.Team
import com.example.game.model.TimingQuality
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

interface GameAudioCallback {
    fun onRacketHit(isSmash: Boolean, timing: TimingQuality)
    fun onNetHit()
    fun onPointScored(winnerIsHumanTeam: Boolean)
    fun onMatchOver(humanWon: Boolean)
}

/**
 * Authoritative deterministic fixed-timestep badminton state machine & physics simulation.
 * Runs at FIXED_DT = 1/120s and exposes pre-allocated buffers for zero-GC rendering.
 */
class BadmintonGameEngine(
    private val audioCallback: GameAudioCallback? = null
) {
    companion object {
        const val FIXED_DT = 1f / 120f
        private const val WIN_POINTS = 21
        private const val CAP_POINTS = 30
    }

    val shuttle = ShuttleState()
    val trailPool = ShuttleTrailPool(28)
    val particlePool = HitParticlePool(48)
    val players = mutableListOf<PlayerEntity>()

    private val botAi = BotAiController()
    private val humanInput = PlayerInputState()
    private val botInputScratch = PlayerInputState()

    private var config = MatchConfig()
    private var accumulator = 0f
    private var trailEmitTimer = 0f
    private var phaseTimer = 0f
    private var calloutTimer = 0f

    // Scoring & stats
    private var teamAPoints = 0
    private var teamBPoints = 0
    private var teamASets = 0
    private var teamBSets = 0
    private val completedSets = mutableListOf<SetScore>()
    private var currentSetIndex = 1
    private var servingTeam = Team.TEAM_A
    private var phase = RallyPhase.SERVE_WAIT
    private var isPaused = false
    private var calloutText = ""
    private var calloutType = TimingQuality.NONE
    private var rallyHits = 0
    private var winnerTeam: Team? = null
    private var lastShotSpeedKmh = 0
    private var maxShotSpeedKmh = 0
    private var perfectHitCount = 0
    private var smashCount = 0
    private var longestRally = 0
    private var hudDirty = true
    private var lastSnapshot = MatchHudState()

    fun startMatch(newConfig: MatchConfig) {
        config = newConfig
        teamAPoints = 0
        teamBPoints = 0
        teamASets = 0
        teamBSets = 0
        completedSets.clear()
        currentSetIndex = 1
        servingTeam = Team.TEAM_A
        winnerTeam = null
        lastShotSpeedKmh = 0
        maxShotSpeedKmh = 0
        perfectHitCount = 0
        smashCount = 0
        longestRally = 0
        isPaused = false
        accumulator = 0f
        calloutText = ""
        calloutType = TimingQuality.NONE

        players.clear()
        if (config.mode == MatchMode.SINGLES_1V1) {
            players += PlayerEntity(id = 0, team = Team.TEAM_A, isHuman = true, isFrontDoubles = true, x = -3.2f)
            players += PlayerEntity(id = 1, team = Team.TEAM_B, isHuman = false, isFrontDoubles = true, x = 3.2f)
        } else {
            players += PlayerEntity(id = 0, team = Team.TEAM_A, isHuman = true, isFrontDoubles = true, x = -2.2f)
            players += PlayerEntity(id = 1, team = Team.TEAM_A, isHuman = false, isFrontDoubles = false, x = -4.8f)
            players += PlayerEntity(id = 2, team = Team.TEAM_B, isHuman = false, isFrontDoubles = true, x = 2.2f)
            players += PlayerEntity(id = 3, team = Team.TEAM_B, isHuman = false, isFrontDoubles = false, x = 4.8f)
        }

        prepareServe(Team.TEAM_A)
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        hudDirty = true
    }

    fun setMoveInput(moveX: Float) {
        humanInput.moveX = moveX.coerceIn(-1f, 1f)
    }

    fun triggerJump() {
        humanInput.jumpPressed = true
    }

    fun triggerShot(shotType: ShotType) {
        humanInput.pendingShot = shotType
    }

    /**
     * Advances simulation with fixed-timestep accumulator and clamps huge frame deltas.
     */
    fun stepFrame(deltaSeconds: Float) {
        if (isPaused || phase == RallyPhase.MATCH_OVER) return
        val clampedDt = deltaSeconds.coerceIn(0f, 0.05f)
        accumulator += clampedDt
        var steps = 0
        while (accumulator >= FIXED_DT && steps < 8) {
            fixedStep(FIXED_DT)
            accumulator -= FIXED_DT
            steps++
        }
    }

    private fun fixedStep(dt: Float) {
        if (calloutTimer > 0f) {
            calloutTimer -= dt
            if (calloutTimer <= 0f) {
                calloutText = ""
                calloutType = TimingQuality.NONE
                hudDirty = true
            }
        }

        trailPool.update(dt)
        particlePool.update(dt)

        when (phase) {
            RallyPhase.POINT_SCORED -> {
                phaseTimer -= dt
                updatePlayers(dt, allowShot = false)
                if (phaseTimer <= 0f) {
                    prepareServe(servingTeam)
                }
                return
            }
            RallyPhase.SET_OVER -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) {
                    currentSetIndex++
                    teamAPoints = 0
                    teamBPoints = 0
                    prepareServe(servingTeam)
                }
                return
            }
            RallyPhase.MATCH_OVER -> return
            else -> Unit
        }

        updatePlayers(dt, allowShot = true)

        if (phase == RallyPhase.SERVE_WAIT) {
            // Keep shuttle positioned with server
            val server = findServer()
            val offsetX = if (server.team == Team.TEAM_A) 0.55f else -0.55f
            shuttle.x = server.x + offsetX
            shuttle.y = server.y + 1.15f
            shuttle.angleRad = if (server.team == Team.TEAM_A) 0.45f else (Math.PI.toFloat() - 0.45f)
            return
        }

        // RALLY_ACTIVE shuttle simulation
        trailEmitTimer += dt
        if (trailEmitTimer >= 0.022f) {
            trailEmitTimer = 0f
            trailPool.emit(shuttle.x, shuttle.y, isPowered = shuttle.hitPowerFactor > 1.15f)
        }

        when (BadmintonPhysics.stepShuttle(shuttle, dt)) {
            BadmintonPhysics.StepResult.NET_CORD_ROLL -> {
                audioCallback?.onNetHit()
                particlePool.spawnBurst(0f, BadmintonPhysics.NET_HEIGHT, 8, 2.2f, isGold = false)
            }
            BadmintonPhysics.StepResult.HIT_NET_FAULT -> {
                audioCallback?.onNetHit()
                particlePool.spawnBurst(0f, shuttle.y, 10, 2.5f, isGold = false)
                // Striker committed net fault -> point goes to opposite team
                val winner = if (shuttle.lastHitByTeam == Team.TEAM_A) Team.TEAM_B else Team.TEAM_A
                awardPoint(winner, "NET FAULT!")
            }
            BadmintonPhysics.StepResult.FLOOR_HIT -> {
                val outOfBounds = abs(shuttle.x) > BadmintonPhysics.HALF_COURT_X
                val landedLeft = shuttle.x < 0f
                val winner = if (outOfBounds) {
                    // Striker hit it out
                    if (shuttle.lastHitByTeam == Team.TEAM_A) Team.TEAM_B else Team.TEAM_A
                } else {
                    if (landedLeft) Team.TEAM_B else Team.TEAM_A
                }
                val label = if (outOfBounds) "OUT!" else "IN!"
                particlePool.spawnBurst(shuttle.x, 0.1f, 12, 3.0f, isGold = !outOfBounds)
                awardPoint(winner, label)
            }
            BadmintonPhysics.StepResult.FLYING -> Unit
        }
    }

    private fun updatePlayers(dt: Float, allowShot: Boolean) {
        for (i in players.indices) {
            val player = players[i]
            val input = if (player.isHuman) {
                humanInput
            } else {
                val mate = findTeammate(player)
                botAi.computeInput(
                    bot = player,
                    teammate = mate,
                    shuttle = shuttle,
                    phase = phase,
                    servingTeam = servingTeam,
                    difficulty = config.difficulty,
                    mode = config.mode,
                    dt = dt,
                    outInput = botInputScratch
                )
                botInputScratch
            }

            // Horizontal velocity and court boundaries
            val minX = if (player.team == Team.TEAM_A) -BadmintonPhysics.HALF_COURT_X + 0.4f else 0.52f
            val maxX = if (player.team == Team.TEAM_A) -0.52f else BadmintonPhysics.HALF_COURT_X - 0.4f
            player.vx = input.moveX * BadmintonPhysics.PLAYER_MOVE_SPEED
            player.x = (player.x + player.vx * dt).coerceIn(minX, maxX)

            if (abs(player.vx) > 0.4f && player.isGrounded) {
                player.stridePhase += abs(player.vx) * dt * 2.8f
            }

            // Jump physics
            if (input.jumpPressed && player.isGrounded) {
                player.vy = BadmintonPhysics.PLAYER_JUMP_VELOCITY
                player.isGrounded = false
            }
            if (!player.isGrounded) {
                player.vy -= BadmintonPhysics.PLAYER_GRAVITY * dt
                player.y += player.vy * dt
                if (player.y <= 0f) {
                    player.y = 0f
                    player.vy = 0f
                    player.isGrounded = true
                }
            }

            if (player.swingTimer > 0f) {
                player.swingTimer = (player.swingTimer - dt).coerceAtLeast(0f)
            }

            // Shot execution
            if (allowShot && input.pendingShot != null && player.swingTimer <= 0f) {
                val reqShot = input.pendingShot!!
                if (phase == RallyPhase.SERVE_WAIT && servingTeam == player.team) {
                    if (player.isHuman || player == findServer()) {
                        executeServe(player)
                    }
                } else if (phase == RallyPhase.RALLY_ACTIVE && shuttle.lastHitByTeam != player.team) {
                    tryHitShuttle(player, reqShot)
                }
            }

            if (player.isHuman) {
                humanInput.jumpPressed = false
                humanInput.pendingShot = null
            }
        }
    }

    private fun executeServe(server: PlayerEntity) {
        server.swingTimer = server.swingDuration
        server.lastShotType = ShotType.SERVE
        val (vx, vy) = BadmintonPhysics.computeShotVelocity(
            shotType = ShotType.SERVE,
            strikerTeam = server.team,
            strikerX = server.x,
            strikerY = server.y,
            timing = TimingQuality.GOOD
        )
        shuttle.vx = vx
        shuttle.vy = vy
        shuttle.lastHitByTeam = server.team
        shuttle.lastHitByPlayerId = server.id
        shuttle.inFlight = true
        shuttle.isServeShot = true
        shuttle.hitPowerFactor = 1f
        shuttle.angularVel = if (server.team == Team.TEAM_A) -8f else 8f
        rallyHits = 1
        phase = RallyPhase.RALLY_ACTIVE
        audioCallback?.onRacketHit(isSmash = false, timing = TimingQuality.GOOD)
        particlePool.spawnBurst(shuttle.x, shuttle.y, 10, 2.8f, isGold = false)
        hudDirty = true
    }

    private fun tryHitShuttle(player: PlayerEntity, shotType: ShotType) {
        player.swingTimer = player.swingDuration
        player.lastShotType = shotType

        val dx = abs(shuttle.x - player.x)
        val dy = shuttle.y - player.y
        if (dx > BadmintonPhysics.HIT_REACH_X ||
            dy < BadmintonPhysics.HIT_REACH_Y_MIN ||
            dy > BadmintonPhysics.HIT_REACH_Y_MAX
        ) {
            return
        }

        val timing = if (player.isHuman) {
            BadmintonPhysics.evaluateTiming(player.x, player.y, shuttle.x, shuttle.y, player.team)
        } else {
            if (config.difficulty == com.example.game.model.BotDifficulty.HARD) TimingQuality.PERFECT else TimingQuality.GOOD
        }

        val effectiveShot = if (shotType == ShotType.SERVE) ShotType.CLEAR else shotType
        val (vx, vy) = BadmintonPhysics.computeShotVelocity(
            shotType = effectiveShot,
            strikerTeam = player.team,
            strikerX = player.x,
            strikerY = player.y,
            timing = timing
        )

        shuttle.vx = vx
        shuttle.vy = vy
        shuttle.lastHitByTeam = player.team
        shuttle.lastHitByPlayerId = player.id
        shuttle.isServeShot = false
        shuttle.hitPowerFactor = if (timing == TimingQuality.PERFECT) 1.32f else 1.0f
        shuttle.angularVel = if (player.team == Team.TEAM_A) -14f else 14f

        rallyHits++
        if (rallyHits > longestRally) longestRally = rallyHits

        val speedKmh = (sqrt(vx * vx + vy * vy) * 11.4f).roundToInt()
        lastShotSpeedKmh = speedKmh
        if (speedKmh > maxShotSpeedKmh) maxShotSpeedKmh = speedKmh

        if (player.isHuman) {
            if (timing == TimingQuality.PERFECT) {
                perfectHitCount++
                showCallout(
                    if (effectiveShot == ShotType.SMASH) "PERFECT SMASH! ${speedKmh} km/h" else "PERFECT!",
                    TimingQuality.PERFECT
                )
            } else if (effectiveShot == ShotType.SMASH) {
                showCallout("SMASH! ${speedKmh} km/h", TimingQuality.GOOD)
            }
            if (effectiveShot == ShotType.SMASH) smashCount++
        }

        val isSmash = effectiveShot == ShotType.SMASH
        audioCallback?.onRacketHit(isSmash = isSmash, timing = timing)
        particlePool.spawnBurst(
            shuttle.x,
            shuttle.y,
            count = if (timing == TimingQuality.PERFECT || isSmash) 18 else 9,
            speed = if (isSmash) 5.2f else 3.1f,
            isGold = timing == TimingQuality.PERFECT
        )
        hudDirty = true
    }

    private fun awardPoint(winner: Team, reason: String) {
        if (winner == Team.TEAM_A) teamAPoints++ else teamBPoints++
        servingTeam = winner
        audioCallback?.onPointScored(winnerIsHumanTeam = winner == Team.TEAM_A)
        showCallout(reason, if (winner == Team.TEAM_A) TimingQuality.PERFECT else TimingQuality.NONE)

        if (isSetWon(teamAPoints, teamBPoints)) {
            completedSets += SetScore(teamAPoints, teamBPoints)
            if (teamAPoints > teamBPoints) teamASets++ else teamBSets++

            val setsNeeded = if (config.bestOfThree) 2 else 1
            if (teamASets >= setsNeeded || teamBSets >= setsNeeded) {
                winnerTeam = if (teamASets >= setsNeeded) Team.TEAM_A else Team.TEAM_B
                phase = RallyPhase.MATCH_OVER
                audioCallback?.onMatchOver(humanWon = winnerTeam == Team.TEAM_A)
            } else {
                phase = RallyPhase.SET_OVER
                phaseTimer = 1.6f
                showCallout(
                    if (teamAPoints > teamBPoints) "SET WON!" else "SET LOST",
                    if (teamAPoints > teamBPoints) TimingQuality.PERFECT else TimingQuality.NONE
                )
            }
        } else {
            phase = RallyPhase.POINT_SCORED
            phaseTimer = 1.05f
        }
        hudDirty = true
    }

    private fun isSetWon(a: Int, b: Int): Boolean {
        if (a >= CAP_POINTS || b >= CAP_POINTS) return true
        return (a >= WIN_POINTS || b >= WIN_POINTS) && abs(a - b) >= 2
    }

    private fun prepareServe(team: Team) {
        phase = RallyPhase.SERVE_WAIT
        servingTeam = team
        rallyHits = 0
        botAi.resetServeTimer()
        trailPool.clear()
        shuttle.inFlight = false
        shuttle.vx = 0f
        shuttle.vy = 0f
        shuttle.lastHitByTeam = team

        // Reset players cleanly into serve formation
        if (config.mode == MatchMode.SINGLES_1V1) {
            players[0].x = -3.0f; players[0].y = 0f; players[0].vy = 0f; players[0].isGrounded = true
            players[1].x = 3.0f; players[1].y = 0f; players[1].vy = 0f; players[1].isGrounded = true
        } else {
            players[0].x = -2.2f; players[0].y = 0f; players[0].vy = 0f; players[0].isGrounded = true
            players[1].x = -4.7f; players[1].y = 0f; players[1].vy = 0f; players[1].isGrounded = true
            players[2].x = 2.2f; players[2].y = 0f; players[2].vy = 0f; players[2].isGrounded = true
            players[3].x = 4.7f; players[3].y = 0f; players[3].vy = 0f; players[3].isGrounded = true
        }
        hudDirty = true
    }

    private fun findServer(): PlayerEntity {
        return players.firstOrNull { it.team == servingTeam && it.isHuman }
            ?: players.first { it.team == servingTeam }
    }

    private fun findTeammate(player: PlayerEntity): PlayerEntity? {
        return players.firstOrNull { it.team == player.team && it.id != player.id }
    }

    private fun showCallout(text: String, quality: TimingQuality) {
        calloutText = text
        calloutType = quality
        calloutTimer = 1.15f
        hudDirty = true
    }

    fun getHumanTimingPreview(): TimingQuality {
        if (phase != RallyPhase.RALLY_ACTIVE || shuttle.lastHitByTeam == Team.TEAM_A) {
            return TimingQuality.NONE
        }
        val human = players.firstOrNull { it.isHuman } ?: return TimingQuality.NONE
        val dx = abs(shuttle.x - human.x)
        val dy = shuttle.y - human.y
        if (dx > BadmintonPhysics.HIT_REACH_X * 1.15f ||
            dy < BadmintonPhysics.HIT_REACH_Y_MIN ||
            dy > BadmintonPhysics.HIT_REACH_Y_MAX * 1.1f
        ) {
            return TimingQuality.NONE
        }
        return BadmintonPhysics.evaluateTiming(human.x, human.y, shuttle.x, shuttle.y, Team.TEAM_A)
    }

    fun snapshotHudState(): MatchHudState {
        val timing = getHumanTimingPreview()
        val isSetPt = (teamAPoints >= WIN_POINTS - 1 && teamAPoints > teamBPoints) ||
            (teamBPoints >= WIN_POINTS - 1 && teamBPoints > teamAPoints)
        val setsNeeded = if (config.bestOfThree) 2 else 1
        val isMatchPt = isSetPt && (teamASets == setsNeeded - 1 || teamBSets == setsNeeded - 1)

        if (hudDirty || timing != lastSnapshot.timingQualityPreview) {
            hudDirty = false
            lastSnapshot = MatchHudState(
                teamAPoints = teamAPoints,
                teamBPoints = teamBPoints,
                teamASets = teamASets,
                teamBSets = teamBSets,
                currentSetIndex = currentSetIndex,
                completedSets = completedSets.toList(),
                servingTeam = servingTeam,
                phase = phase,
                isPaused = isPaused,
                calloutText = calloutText,
                calloutType = calloutType,
                rallyHits = rallyHits,
                isMatchPoint = isMatchPt,
                isSetPoint = isSetPt && !isMatchPt,
                winnerTeam = winnerTeam,
                lastShotSpeedKmh = lastShotSpeedKmh,
                maxShotSpeedKmh = maxShotSpeedKmh,
                perfectHitCount = perfectHitCount,
                smashCount = smashCount,
                longestRally = longestRally,
                humanCanServe = phase == RallyPhase.SERVE_WAIT && servingTeam == Team.TEAM_A,
                timingWindowActive = timing != TimingQuality.NONE,
                timingQualityPreview = timing
            )
        }
        return lastSnapshot
    }
}
