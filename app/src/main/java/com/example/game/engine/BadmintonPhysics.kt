package com.example.game.engine

import com.example.game.model.ShotType
import com.example.game.model.ShuttleState
import com.example.game.model.Team
import com.example.game.model.TimingQuality
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic 2D side-view badminton physics engine using BWF-proportioned court meters.
 * Court spans x in [-6.7, +6.7] (13.4m total), net at x = 0.0, net height = 1.55m.
 */
object BadmintonPhysics {
    const val HALF_COURT_X = 6.7f
    const val DOUBLES_SERVICE_BACK_X = 5.94f
    const val SHORT_SERVICE_X = 1.98f
    const val NET_HEIGHT = 1.55f
    const val NET_THICKNESS = 0.14f
    const val CEILING_Y = 8.4f

    const val GRAVITY = 12.6f
    const val DRAG_COEFF = 0.235f

    const val PLAYER_HALF_WIDTH = 0.34f
    const val PLAYER_MOVE_SPEED = 5.6f
    const val PLAYER_JUMP_VELOCITY = 6.85f
    const val PLAYER_GRAVITY = 18.8f

    const val HIT_REACH_X = 1.18f
    const val HIT_REACH_Y_MIN = -0.35f
    const val HIT_REACH_Y_MAX = 2.05f
    const val PERFECT_RADIUS = 0.56f
    const val GOOD_RADIUS = 0.92f

    enum class StepResult {
        FLYING,
        NET_CORD_ROLL,
        HIT_NET_FAULT,
        FLOOR_HIT
    }

    /**
     * Advances shuttlecock physics by fixed dt with quadratic aerodynamic drag, gravity,
     * net collision, and cork-first orientation flip.
     */
    fun stepShuttle(shuttle: ShuttleState, dt: Float): StepResult {
        if (!shuttle.inFlight) return StepResult.FLYING

        val prevX = shuttle.x
        val speed = sqrt(shuttle.vx * shuttle.vx + shuttle.vy * shuttle.vy)
        // Quadratic air resistance models realistic feather-shuttlecock deceleration
        val dragScale = DRAG_COEFF * speed
        val ax = -dragScale * shuttle.vx
        val ay = -GRAVITY - dragScale * shuttle.vy

        shuttle.vx += ax * dt
        shuttle.vy += ay * dt
        shuttle.x += shuttle.vx * dt
        shuttle.y += shuttle.vy * dt

        // Ceiling bounce clamp
        if (shuttle.y > CEILING_Y) {
            shuttle.y = CEILING_Y
            if (shuttle.vy > 0f) shuttle.vy = -shuttle.vy * 0.35f
        }

        // Smooth cork-first alignment toward velocity vector with damped flip wobble
        val newSpeed = sqrt(shuttle.vx * shuttle.vx + shuttle.vy * shuttle.vy)
        if (newSpeed > 0.35f) {
            val targetAngle = atan2(shuttle.vy, shuttle.vx)
            val diff = normalizeAngle(targetAngle - shuttle.angleRad)
            shuttle.angularVel = (shuttle.angularVel + diff * 42f * dt) * (1f - 9.5f * dt).coerceAtLeast(0f)
            shuttle.angleRad = normalizeAngle(shuttle.angleRad + shuttle.angularVel * dt)
        }

        // Net collision check (crossing x = 0 plane)
        val crossedNet = (prevX < 0f && shuttle.x >= -NET_THICKNESS * 0.5f) ||
            (prevX > 0f && shuttle.x <= NET_THICKNESS * 0.5f) ||
            abs(shuttle.x) <= NET_THICKNESS * 0.5f

        if (crossedNet && shuttle.y <= NET_HEIGHT + 0.05f) {
            if (shuttle.y >= NET_HEIGHT - 0.11f && abs(shuttle.vx) > 2.2f) {
                // Net-cord clip! Shuttle loses horizontal momentum and tumbles over
                shuttle.vx *= 0.42f
                shuttle.vy = 1.65f
                shuttle.y = NET_HEIGHT + 0.08f
                shuttle.x = if (shuttle.vx >= 0f) NET_THICKNESS else -NET_THICKNESS
                shuttle.angularVel += 12f
                return StepResult.NET_CORD_ROLL
            } else {
                // Net fault: deflect back gently and drop straight down
                shuttle.vx = -shuttle.vx * 0.2f
                shuttle.vy = -1.2f
                shuttle.x = if (prevX < 0f) -NET_THICKNESS else NET_THICKNESS
                return StepResult.HIT_NET_FAULT
            }
        }

        if (shuttle.y <= 0.06f) {
            shuttle.y = 0.06f
            shuttle.inFlight = false
            return StepResult.FLOOR_HIT
        }

        return StepResult.FLYING
    }

    /**
     * Evaluates player shot timing based on distance from racket sweet spot.
     */
    fun evaluateTiming(playerX: Float, playerY: Float, shuttleX: Float, shuttleY: Float, team: Team): TimingQuality {
        val sweetX = playerX + if (team == Team.TEAM_A) 0.52f else -0.52f
        val sweetY = playerY + 1.25f
        val dx = shuttleX - sweetX
        val dy = shuttleY - sweetY
        val dist = sqrt(dx * dx + dy * dy)
        return when {
            dist <= PERFECT_RADIUS -> TimingQuality.PERFECT
            dist <= GOOD_RADIUS -> TimingQuality.GOOD
            (team == Team.TEAM_A && dx > 0f) || (team == Team.TEAM_B && dx < 0f) -> TimingQuality.EARLY
            else -> TimingQuality.LATE
        }
    }

    /**
     * Computes launch velocity (vx, vy) in m/s for a given shot type and timing quality.
     */
    fun computeShotVelocity(
        shotType: ShotType,
        strikerTeam: Team,
        strikerX: Float,
        strikerY: Float,
        timing: TimingQuality,
        powerScale: Float = 1f
    ): Pair<Float, Float> {
        val dir = if (strikerTeam == Team.TEAM_A) 1f else -1f
        val timingMult = when (timing) {
            TimingQuality.PERFECT -> 1.24f
            TimingQuality.GOOD -> 1.04f
            TimingQuality.EARLY -> 0.90f
            TimingQuality.LATE -> 0.86f
            TimingQuality.NONE -> 1.0f
        } * powerScale

        val distToNet = abs(strikerX).coerceIn(0.6f, 6.4f)

        return when (shotType) {
            ShotType.SERVE -> {
                val speed = 15.2f * powerScale
                val angleDeg = 46f
                val rad = angleDeg * (PI.toFloat() / 180f)
                (dir * cos(rad) * speed) to (sin(rad) * speed)
            }

            ShotType.SMASH -> {
                // High contact allows steeper downward smash; lower contact drives fast flat smash over net
                val contactHeight = strikerY + 1.25f
                val baseSpeed = 24.5f * timingMult
                val angleDeg = when {
                    contactHeight >= 2.25f -> -15f - (distToNet * 0.8f)
                    contactHeight >= 1.65f -> -4f
                    else -> 8f
                }
                val rad = angleDeg * (PI.toFloat() / 180f)
                (dir * cos(rad) * baseSpeed) to (sin(rad) * baseSpeed)
            }

            ShotType.DROP -> {
                // Soft steep net-skimming shot landing just past the net
                val speed = (8.8f + distToNet * 0.95f) * timingMult.coerceAtMost(1.12f)
                val angleDeg = if (strikerY > 1.7f) 16f else 33f
                val rad = angleDeg * (PI.toFloat() / 180f)
                (dir * cos(rad) * speed) to (sin(rad) * speed)
            }

            ShotType.CLEAR -> {
                // High deep defensive/offensive lob to opponent's back boundary
                val speed = (16.5f + distToNet * 0.48f) * timingMult.coerceIn(0.9f, 1.15f)
                val angleDeg = 53f
                val rad = angleDeg * (PI.toFloat() / 180f)
                (dir * cos(rad) * speed) to (sin(rad) * speed)
            }
        }
    }

    /**
     * Zero-allocation trajectory prediction used by Medium/Hard AI bots to estimate
     * where the shuttle will cross playable reach height.
     */
    fun predictShuttleInterceptX(
        shuttle: ShuttleState,
        targetY: Float = 1.2f,
        maxSteps: Int = 90
    ): Float {
        var sx = shuttle.x
        var sy = shuttle.y
        var svx = shuttle.vx
        var svy = shuttle.vy
        val simDt = 1f / 45f

        for (i in 0 until maxSteps) {
            val spd = sqrt(svx * svx + svy * svy)
            val drag = DRAG_COEFF * spd
            svx += (-drag * svx) * simDt
            svy += (-GRAVITY - drag * svy) * simDt
            sx += svx * simDt
            sy += svy * simDt
            if (sy <= targetY && svy <= 0f) {
                return sx.coerceIn(-HALF_COURT_X, HALF_COURT_X)
            }
            if (sy <= 0.06f) break
        }
        return sx.coerceIn(-HALF_COURT_X, HALF_COURT_X)
    }

    fun normalizeAngle(angle: Float): Float {
        var a = angle
        while (a > PI.toFloat()) a -= (2f * PI.toFloat())
        while (a < -PI.toFloat()) a += (2f * PI.toFloat())
        return a
    }
}
