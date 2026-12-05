package com.example.game.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.game.engine.BadmintonGameEngine
import com.example.game.engine.BadmintonPhysics
import com.example.game.model.CourtTheme
import com.example.game.model.PlayerEntity
import com.example.game.model.QualityPreset
import com.example.game.model.Team
import com.example.game.model.TimingQuality
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ClayCourtApron
import com.example.ui.theme.ClayCourtFloor
import com.example.ui.theme.CourtMint
import com.example.ui.theme.ElectricLime
import com.example.ui.theme.EmeraldCourtApron
import com.example.ui.theme.EmeraldCourtFloor
import com.example.ui.theme.MidnightCourtApron
import com.example.ui.theme.MidnightCourtFloor
import com.example.ui.theme.SmashCoral
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation 2D side-view badminton court, articulated players, net, shuttlecock,
 * timing ring, and pooled trail/particle renderer.
 */
@Composable
fun CourtCanvas(
    engine: BadmintonGameEngine,
    courtTheme: CourtTheme,
    quality: QualityPreset,
    timingPreview: TimingQuality,
    renderTick: Long,
    modifier: Modifier = Modifier
) {
    // Pre-allocated Path for shuttlecock feathers to avoid per-frame allocations
    val featherPath = remember { Path() }
    val floodlightPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Touch renderTick so Compose invalidates draw pass cleanly at paced FPS
        @Suppress("UNUSED_EXPRESSION")
        renderTick

        val w = size.width
        val h = size.height

        // World mapping: 15.6m visible width, floor at 84% height
        val worldWidthMeters = 15.6f
        val pxPerMeter = w / worldWidthMeters
        val originX = w * 0.5f
        val floorY = h * 0.85f

        fun toScreenX(worldX: Float): Float = originX + worldX * pxPerMeter
        fun toScreenY(worldY: Float): Float = floorY - worldY * pxPerMeter

        val floorColor: Color
        val apronColor: Color
        val accentColor: Color
        when (courtTheme) {
            CourtTheme.EMERALD -> {
                floorColor = EmeraldCourtFloor
                apronColor = EmeraldCourtApron
                accentColor = ElectricLime
            }
            CourtTheme.CLAY -> {
                floorColor = ClayCourtFloor
                apronColor = ClayCourtApron
                accentColor = ChampionshipGold
            }
            CourtTheme.MIDNIGHT -> {
                floorColor = MidnightCourtFloor
                apronColor = MidnightCourtApron
                accentColor = CourtMint
            }
        }

        // 1. Stadium Backdrop & Floodlights
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF040D0A), apronColor.copy(alpha = 0.85f), apronColor),
                startY = 0f,
                endY = floorY
            ),
            size = Size(w, floorY)
        )

        if (quality != QualityPreset.LOW) {
            // Subtle stadium tiers
            drawRect(
                color = Color(0x22FFFFFF),
                topLeft = Offset(0f, floorY - 2.6f * pxPerMeter),
                size = Size(w, 2f)
            )
            drawRect(
                color = Color(0x16FFFFFF),
                topLeft = Offset(0f, floorY - 4.0f * pxPerMeter),
                size = Size(w, 2f)
            )
        }

        if (quality == QualityPreset.HIGH) {
            // Overhead stadium floodlight cones
            drawFloodlightBeam(floodlightPath, w * 0.22f, 0f, w * 0.34f, floorY, accentColor.copy(alpha = 0.06f))
            drawFloodlightBeam(floodlightPath, w * 0.78f, 0f, w * 0.66f, floorY, accentColor.copy(alpha = 0.06f))
        }

        // 2. Court Apron & Playing Floor
        drawRect(
            color = apronColor,
            topLeft = Offset(0f, floorY),
            size = Size(w, h - floorY)
        )

        val courtLeft = toScreenX(-BadmintonPhysics.HALF_COURT_X)
        val courtRight = toScreenX(BadmintonPhysics.HALF_COURT_X)
        drawRect(
            color = floorColor,
            topLeft = Offset(courtLeft, floorY),
            size = Size(courtRight - courtLeft, (h - floorY) * 0.65f)
        )

        // Crisp BWF court boundary & service line ticks
        val lineStroke = (pxPerMeter * 0.045f).coerceAtLeast(2.5f)
        drawLine(Color.White, Offset(courtLeft, floorY), Offset(courtRight, floorY), strokeWidth = lineStroke)
        val markerPositions = floatArrayOf(
            -BadmintonPhysics.HALF_COURT_X,
            -BadmintonPhysics.DOUBLES_SERVICE_BACK_X,
            -BadmintonPhysics.SHORT_SERVICE_X,
            BadmintonPhysics.SHORT_SERVICE_X,
            BadmintonPhysics.DOUBLES_SERVICE_BACK_X,
            BadmintonPhysics.HALF_COURT_X
        )
        for (i in markerPositions.indices) {
            val mx = toScreenX(markerPositions[i])
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(mx, floorY),
                end = Offset(mx, floorY + 12f),
                strokeWidth = lineStroke
            )
        }

        // 3. Center Net & Posts
        val netX = toScreenX(0f)
        val netTopY = toScreenY(BadmintonPhysics.NET_HEIGHT)
        // Net post
        drawLine(
            color = Color(0xFFDDE7E2),
            start = Offset(netX, floorY),
            end = Offset(netX, netTopY - 6f),
            strokeWidth = (pxPerMeter * 0.07f).coerceAtLeast(4f),
            cap = StrokeCap.Round
        )
        // Net mesh band (from 0.76m to 1.55m)
        val netBottomMeshY = toScreenY(0.76f)
        val netHalfW = (pxPerMeter * 0.09f).coerceAtLeast(4f)
        drawRect(
            color = Color(0x55FFFFFF),
            topLeft = Offset(netX - netHalfW, netTopY),
            size = Size(netHalfW * 2f, netBottomMeshY - netTopY)
        )
        // White top tape on net
        drawLine(
            color = Color.White,
            start = Offset(netX - netHalfW * 1.4f, netTopY),
            end = Offset(netX + netHalfW * 1.4f, netTopY),
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )

        // 4. Pooled Shuttle Trail
        if (quality != QualityPreset.LOW) {
            val nodes = engine.trailPool.nodes
            for (i in nodes.indices) {
                val n = nodes[i]
                if (!n.active) continue
                val tx = toScreenX(n.x)
                val ty = toScreenY(n.y)
                val r = (pxPerMeter * (if (n.isPowered) 0.13f else 0.08f)) * n.alpha
                val col = if (n.isPowered) ChampionshipGold else accentColor
                drawCircle(
                    color = col.copy(alpha = (n.alpha * 0.55f).coerceIn(0f, 1f)),
                    radius = r.coerceAtLeast(1.5f),
                    center = Offset(tx, ty)
                )
            }
        }

        // 5. Timing Sweet-Spot Ring around Shuttle when human can hit
        val shuttle = engine.shuttle
        val sx = toScreenX(shuttle.x)
        val sy = toScreenY(shuttle.y)
        if (timingPreview != TimingQuality.NONE && shuttle.inFlight) {
            val ringColor = when (timingPreview) {
                TimingQuality.PERFECT -> ChampionshipGold
                TimingQuality.GOOD -> ElectricLime
                else -> Color.White.copy(alpha = 0.65f)
            }
            val ringRadius = pxPerMeter * if (timingPreview == TimingQuality.PERFECT) 0.44f else 0.36f
            drawCircle(
                color = ringColor.copy(alpha = 0.88f),
                radius = ringRadius,
                center = Offset(sx, sy),
                style = Stroke(width = if (timingPreview == TimingQuality.PERFECT) 5f else 3f)
            )
        }

        // 6. Players (Articulated Athletes + Racket)
        val playerList = engine.players
        for (i in playerList.indices) {
            drawPlayer(
                player = playerList[i],
                pxPerMeter = pxPerMeter,
                toScreenX = ::toScreenX,
                toScreenY = ::toScreenY,
                floorY = floorY,
                accentColor = accentColor
            )
        }

        // 7. Shuttlecock (Cork + Feathers rotating with flight vector)
        drawShuttlecock(
            featherPath = featherPath,
            cx = sx,
            cy = sy,
            angleRad = shuttle.angleRad,
            pxPerMeter = pxPerMeter,
            isPowered = shuttle.hitPowerFactor > 1.15f
        )

        // 8. Pooled Impact Particles
        val particles = engine.particlePool.particles
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            val color = if (p.isGold) ChampionshipGold else Color.White
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = (pxPerMeter * 0.065f * p.size * alpha).coerceAtLeast(1.5f),
                center = Offset(toScreenX(p.x), toScreenY(p.y))
            )
        }
    }
}

private fun DrawScope.drawFloodlightBeam(
    path: Path,
    topX: Float,
    topY: Float,
    bottomCenterX: Float,
    bottomY: Float,
    color: Color
) {
    path.reset()
    path.moveTo(topX - 24f, topY)
    path.lineTo(topX + 24f, topY)
    path.lineTo(bottomCenterX + 160f, bottomY)
    path.lineTo(bottomCenterX - 160f, bottomY)
    path.close()
    drawPath(path, color = color)
}

private inline fun DrawScope.drawPlayer(
    player: PlayerEntity,
    pxPerMeter: Float,
    toScreenX: (Float) -> Float,
    toScreenY: (Float) -> Float,
    floorY: Float,
    accentColor: Color
) {
    val px = toScreenX(player.x)
    val py = toScreenY(player.y)
    val facing = if (player.team == Team.TEAM_A) 1f else -1f

    // Ground shadow scales down with jump height
    val shadowScale = (1f - (player.y / 2.2f)).coerceIn(0.35f, 1f)
    drawOval(
        color = Color(0x55000000),
        topLeft = Offset(px - pxPerMeter * 0.34f * shadowScale, floorY - 4f),
        size = Size(pxPerMeter * 0.68f * shadowScale, 10f)
    )

    val jerseyColor = when {
        player.isHuman -> accentColor
        player.team == Team.TEAM_A -> CourtMint
        else -> SmashCoral
    }
    val shortsColor = Color(0xFF142420)
    val skinColor = Color(0xFFF0BE96)

    // Animated legs stride
    val stride = sin(player.stridePhase) * pxPerMeter * 0.16f
    val hipY = py - pxPerMeter * 0.56f
    val shoulderY = py - pxPerMeter * 1.18f
    val headY = py - pxPerMeter * 1.44f

    // Back leg
    drawLine(
        color = skinColor.copy(alpha = 0.85f),
        start = Offset(px - facing * pxPerMeter * 0.08f, hipY),
        end = Offset(px - facing * pxPerMeter * 0.16f - stride, py - 2f),
        strokeWidth = (pxPerMeter * 0.11f).coerceAtLeast(4f),
        cap = StrokeCap.Round
    )
    // Front leg
    drawLine(
        color = skinColor,
        start = Offset(px + facing * pxPerMeter * 0.08f, hipY),
        end = Offset(px + facing * pxPerMeter * 0.18f + stride, py - 2f),
        strokeWidth = (pxPerMeter * 0.11f).coerceAtLeast(4f),
        cap = StrokeCap.Round
    )

    // Shorts
    drawRoundRect(
        color = shortsColor,
        topLeft = Offset(px - pxPerMeter * 0.22f, hipY - pxPerMeter * 0.14f),
        size = Size(pxPerMeter * 0.44f, pxPerMeter * 0.24f),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Torso Jersey
    drawRoundRect(
        color = jerseyColor,
        topLeft = Offset(px - pxPerMeter * 0.24f, shoulderY),
        size = Size(pxPerMeter * 0.48f, pxPerMeter * 0.52f),
        cornerRadius = CornerRadius(10f, 10f)
    )

    // Head + Headband
    val headRadius = pxPerMeter * 0.19f
    drawCircle(
        color = skinColor,
        radius = headRadius,
        center = Offset(px + facing * pxPerMeter * 0.04f, headY)
    )
    drawLine(
        color = jerseyColor,
        start = Offset(px + facing * pxPerMeter * 0.04f - headRadius * 0.9f, headY - headRadius * 0.3f),
        end = Offset(px + facing * pxPerMeter * 0.04f + headRadius * 0.9f, headY - headRadius * 0.3f),
        strokeWidth = (pxPerMeter * 0.07f).coerceAtLeast(3f),
        cap = StrokeCap.Round
    )

    if (player.isHuman) {
        // Subtle overhead marker above local player
        val markerY = headY - headRadius - pxPerMeter * 0.20f
        drawCircle(
            color = accentColor,
            radius = (pxPerMeter * 0.065f).coerceAtLeast(3.5f),
            center = Offset(px, markerY)
        )
    }

    // Racket Arm & Racket (animated swing arc!)
    val swingProgress = if (player.swingTimer > 0f) {
        1f - (player.swingTimer / player.swingDuration)
    } else 0f

    val armAngle = if (player.swingTimer > 0f) {
        // Dynamic follow-through swing angle
        val startDeg = if (facing > 0f) -135f else -45f
        val sweepDeg = if (facing > 0f) 145f else -145f
        startDeg + sweepDeg * swingProgress
    } else {
        if (facing > 0f) -35f else -145f
    }

    val shoulderOffset = Offset(px + facing * pxPerMeter * 0.15f, shoulderY + pxPerMeter * 0.12f)
    val rad = armAngle * (PI.toFloat() / 180f)
    val handX = shoulderOffset.x + cos(rad) * pxPerMeter * 0.40f
    val handY = shoulderOffset.y + sin(rad) * pxPerMeter * 0.40f

    // Arm
    drawLine(
        color = skinColor,
        start = shoulderOffset,
        end = Offset(handX, handY),
        strokeWidth = (pxPerMeter * 0.09f).coerceAtLeast(3.5f),
        cap = StrokeCap.Round
    )

    // Racket shaft + oval head
    val shaftTipX = handX + cos(rad) * pxPerMeter * 0.45f
    val shaftTipY = handY + sin(rad) * pxPerMeter * 0.45f
    drawLine(
        color = Color(0xFFE6F0EC),
        start = Offset(handX, handY),
        end = Offset(shaftTipX, shaftTipY),
        strokeWidth = (pxPerMeter * 0.045f).coerceAtLeast(2f),
        cap = StrokeCap.Round
    )

    val headCenterX = shaftTipX + cos(rad) * pxPerMeter * 0.18f
    val headCenterY = shaftTipY + sin(rad) * pxPerMeter * 0.18f
    rotate(degrees = armAngle + 90f, pivot = Offset(headCenterX, headCenterY)) {
        drawOval(
            color = if (player.isHuman) accentColor else Color.White,
            topLeft = Offset(headCenterX - pxPerMeter * 0.14f, headCenterY - pxPerMeter * 0.21f),
            size = Size(pxPerMeter * 0.28f, pxPerMeter * 0.42f),
            style = Stroke(width = (pxPerMeter * 0.045f).coerceAtLeast(2.2f))
        )
    }
}

private fun DrawScope.drawShuttlecock(
    featherPath: Path,
    cx: Float,
    cy: Float,
    angleRad: Float,
    pxPerMeter: Float,
    isPowered: Boolean
) {
    val deg = (-angleRad * (180f / PI.toFloat()))
    val r = (pxPerMeter * 0.11f).coerceAtLeast(5.5f)
    rotate(degrees = deg, pivot = Offset(cx, cy)) {
        // Feathers skirt trailing behind the cork
        featherPath.reset()
        featherPath.moveTo(cx, cy - r * 0.72f)
        featherPath.lineTo(cx - r * 2.15f, cy - r * 1.35f)
        featherPath.lineTo(cx - r * 2.15f, cy + r * 1.35f)
        featherPath.lineTo(cx, cy + r * 0.72f)
        featherPath.close()
        drawPath(
            path = featherPath,
            color = if (isPowered) Color(0xFFFFF2B2) else Color(0xFFF4F8F6)
        )
        // Cork tip leading forward
        drawCircle(
            color = if (isPowered) ChampionshipGold else ElectricLime,
            radius = r * 0.78f,
            center = Offset(cx + r * 0.25f, cy)
        )
    }
}
