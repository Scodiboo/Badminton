package com.example.game.engine

import com.example.game.model.BotDifficulty
import com.example.game.model.MatchMode
import com.example.game.model.PlayerEntity
import com.example.game.model.PlayerInputState
import com.example.game.model.RallyPhase
import com.example.game.model.ShotType
import com.example.game.model.ShuttleState
import com.example.game.model.Team
import kotlin.math.abs
import kotlin.random.Random

/**
 * Autonomous Bot AI controller supporting Easy / Medium / Hard difficulty and 2v2 doubles rotation.
 */
class BotAiController {

    private var serveTimer = 0f

    fun resetServeTimer() {
        serveTimer = 0f
    }

    fun computeInput(
        bot: PlayerEntity,
        teammate: PlayerEntity?,
        shuttle: ShuttleState,
        phase: RallyPhase,
        servingTeam: Team,
        difficulty: BotDifficulty,
        mode: MatchMode,
        dt: Float,
        outInput: PlayerInputState
    ) {
        outInput.moveX = 0f
        outInput.jumpPressed = false
        outInput.pendingShot = null

        val minX = if (bot.team == Team.TEAM_A) -BadmintonPhysics.HALF_COURT_X + 0.45f else 0.55f
        val maxX = if (bot.team == Team.TEAM_A) -0.55f else BadmintonPhysics.HALF_COURT_X - 0.45f
        val baseHomeX = if (mode == MatchMode.SINGLES_1V1) {
            if (bot.team == Team.TEAM_A) -3.4f else 3.4f
        } else {
            if (bot.isFrontDoubles) {
                if (bot.team == Team.TEAM_A) -2.1f else 2.1f
            } else {
                if (bot.team == Team.TEAM_A) -4.7f else 4.7f
            }
        }

        // Serve handling for bot
        if (phase == RallyPhase.SERVE_WAIT) {
            if (servingTeam == bot.team && shouldBotServe(bot, teammate, mode)) {
                val serveSpotX = if (bot.team == Team.TEAM_A) -2.6f else 2.6f
                val dx = serveSpotX - bot.x
                if (abs(dx) > 0.15f) {
                    outInput.moveX = if (dx > 0f) 0.8f else -0.8f
                } else {
                    serveTimer += dt
                    if (serveTimer >= 0.65f) {
                        serveTimer = 0f
                        outInput.pendingShot = ShotType.SERVE
                    }
                }
            } else {
                moveToward(bot, baseHomeX, 0.7f, outInput)
            }
            return
        }

        if (phase != RallyPhase.RALLY_ACTIVE) return

        // Reaction delay throttle
        bot.reactionCooldown -= dt
        val shuttleOnMySide = (bot.team == Team.TEAM_A && shuttle.x <= 0.25f) ||
            (bot.team == Team.TEAM_B && shuttle.x >= -0.25f)
        val comingToMySide = (bot.team == Team.TEAM_A && shuttle.vx < 0f) ||
            (bot.team == Team.TEAM_B && shuttle.vx > 0f)

        if (bot.reactionCooldown <= 0f) {
            bot.reactionCooldown = difficulty.reactionDelaySec

            val predictedX = if (shuttleOnMySide || comingToMySide) {
                val rawPred = if (difficulty == BotDifficulty.EASY) {
                    shuttle.x
                } else {
                    BadmintonPhysics.predictShuttleInterceptX(shuttle, targetY = 1.25f)
                }
                val noise = (Random.nextFloat() * 2f - 1f) * difficulty.errorMargin
                (rawPred + noise).coerceIn(minX, maxX)
            } else {
                baseHomeX
            }

            // In 2v2 doubles, delegate front vs back responsibility so teammates cover the court cleanly
            val shouldChase = if (teammate == null) {
                shuttleOnMySide || comingToMySide
            } else {
                val myDist = abs(predictedX - bot.x)
                val mateDist = abs(predictedX - teammate.x)
                val onMyZone = if (bot.team == Team.TEAM_A) {
                    if (bot.isFrontDoubles) predictedX > -3.35f else predictedX <= -3.35f
                } else {
                    if (bot.isFrontDoubles) predictedX < 3.35f else predictedX >= 3.35f
                }
                (shuttleOnMySide || comingToMySide) && (onMyZone || myDist + 0.35f < mateDist)
            }

            bot.targetX = if (shouldChase) predictedX else baseHomeX
            bot.wantsJump = shouldChase &&
                difficulty != BotDifficulty.EASY &&
                shuttle.y in 1.95f..3.35f &&
                abs(shuttle.x - bot.x) < 1.25f &&
                Random.nextFloat() < (if (difficulty == BotDifficulty.HARD) 0.72f else 0.32f)
        }

        moveToward(bot, bot.targetX.coerceIn(minX, maxX), difficulty.speedMultiplier, outInput)

        if (bot.wantsJump && bot.isGrounded && shuttleOnMySide && abs(shuttle.x - bot.x) < 1.1f) {
            outInput.jumpPressed = true
            bot.wantsJump = false
        }

        // Check hit range when shuttle wasn't just hit by bot's own team
        if (shuttle.lastHitByTeam != bot.team && bot.swingTimer <= 0f && shuttleOnMySide) {
            val dx = abs(shuttle.x - bot.x)
            val dy = shuttle.y - bot.y
            val idealTriggerX = when (difficulty) {
                BotDifficulty.HARD -> 0.88f
                BotDifficulty.MEDIUM -> 0.98f
                BotDifficulty.EASY -> 1.05f
            }
            if (dx <= idealTriggerX && dy in BadmintonPhysics.HIT_REACH_Y_MIN..BadmintonPhysics.HIT_REACH_Y_MAX) {
                outInput.pendingShot = chooseShot(bot, shuttle, difficulty)
            }
        }
    }

    private fun shouldBotServe(bot: PlayerEntity, teammate: PlayerEntity?, mode: MatchMode): Boolean {
        if (mode == MatchMode.SINGLES_1V1) return !bot.isHuman
        // In 2v2, human serves for Team A if present; for Team B front bot serves
        if (teammate != null && teammate.isHuman) return false
        return bot.isFrontDoubles || teammate == null
    }

    private fun moveToward(
        bot: PlayerEntity,
        targetX: Float,
        speedMult: Float,
        outInput: PlayerInputState
    ) {
        val diff = targetX - bot.x
        outInput.moveX = when {
            diff > 0.12f -> speedMult.coerceAtMost(1.05f)
            diff < -0.12f -> -speedMult.coerceAtMost(1.05f)
            else -> 0f
        }
    }

    private fun chooseShot(
        bot: PlayerEntity,
        shuttle: ShuttleState,
        difficulty: BotDifficulty
    ): ShotType {
        val nearNet = abs(shuttle.x) < 2.3f
        val highShuttle = shuttle.y > 1.85f
        val roll = Random.nextFloat()

        return when (difficulty) {
            BotDifficulty.EASY -> when {
                roll < 0.65f -> ShotType.CLEAR
                roll < 0.90f -> ShotType.DROP
                else -> ShotType.SMASH
            }
            BotDifficulty.MEDIUM -> when {
                highShuttle && roll < 0.55f -> ShotType.SMASH
                nearNet && roll < 0.45f -> ShotType.DROP
                else -> ShotType.CLEAR
            }
            BotDifficulty.HARD -> when {
                highShuttle && abs(shuttle.x) < 4.5f -> if (roll < 0.80f) ShotType.SMASH else ShotType.DROP
                nearNet -> if (roll < 0.58f) ShotType.DROP else ShotType.CLEAR
                else -> if (roll < 0.25f) ShotType.DROP else ShotType.CLEAR
            }
        }
    }
}
