package com.example.game.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.data.UiStrings
import com.example.game.model.ControlScheme
import com.example.game.model.ShotType
import com.example.ui.theme.ArenaOutline
import com.example.ui.theme.ArenaSurfaceHigh
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CourtMint
import com.example.ui.theme.DeepOnLime
import com.example.ui.theme.ElectricLime
import com.example.ui.theme.SmashCoral
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ergonomic landscape controls supporting both Standard (Joystick + Smash/Drop/Clear/Jump)
 * and One-Thumb smart gesture pad.
 */
@Composable
fun GameControlsOverlay(
    controlScheme: ControlScheme,
    strings: UiStrings,
    onMoveX: (Float) -> Unit,
    onJump: () -> Unit,
    onShot: (ShotType) -> Unit,
    modifier: Modifier = Modifier
) {
    if (controlScheme == ControlScheme.ONE_THUMB) {
        OneThumbPad(
            strings = strings,
            onMoveX = onMoveX,
            onJump = onJump,
            onShot = onShot,
            modifier = modifier
        )
    } else {
        StandardControls(
            strings = strings,
            onMoveX = onMoveX,
            onJump = onJump,
            onShot = onShot,
            modifier = modifier
        )
    }
}

@Composable
private fun StandardControls(
    strings: UiStrings,
    onMoveX: (Float) -> Unit,
    onJump: () -> Unit,
    onShot: (ShotType) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        VirtualJoystick(
            onMoveX = onMoveX,
            modifier = Modifier.testTag("virtual_joystick")
        )

        // Right-hand shot cluster: Jump, Clear, Drop, Smash
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionShotButton(
                    label = strings.clearLabel,
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    containerColor = ArenaSurfaceHigh.copy(alpha = 0.88f),
                    contentColor = CourtMint,
                    borderColor = CourtMint.copy(alpha = 0.55f),
                    sizeDp = 64,
                    onClick = { onShot(ShotType.CLEAR) },
                    modifier = Modifier.testTag("btn_clear")
                )
                ActionShotButton(
                    label = strings.jumpLabel,
                    icon = Icons.Rounded.ArrowUpward,
                    containerColor = ArenaSurfaceHigh.copy(alpha = 0.88f),
                    contentColor = Color.White,
                    borderColor = ArenaOutline,
                    sizeDp = 64,
                    onClick = onJump,
                    modifier = Modifier.testTag("btn_jump")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionShotButton(
                    label = strings.dropLabel,
                    icon = Icons.Rounded.SouthEast,
                    containerColor = ArenaSurfaceHigh.copy(alpha = 0.88f),
                    contentColor = ChampionshipGold,
                    borderColor = ChampionshipGold.copy(alpha = 0.6f),
                    sizeDp = 68,
                    onClick = { onShot(ShotType.DROP) },
                    modifier = Modifier.testTag("btn_drop")
                )
                ActionShotButton(
                    label = strings.smashLabel,
                    icon = Icons.Rounded.Bolt,
                    containerColor = ElectricLime.copy(alpha = 0.94f),
                    contentColor = DeepOnLime,
                    borderColor = Color.White.copy(alpha = 0.5f),
                    sizeDp = 76,
                    onClick = { onShot(ShotType.SMASH) },
                    modifier = Modifier.testTag("btn_smash")
                )
            }
        }
    }
}

@Composable
private fun VirtualJoystick(
    onMoveX: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxRadiusPx = with(LocalDensity.current) { 42.dp.toPx() }
    var knobOffsetX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(124.dp)
            .clip(CircleShape)
            .background(ArenaSurfaceHigh.copy(alpha = 0.72f))
            .border(1.5.dp, ArenaOutline.copy(alpha = 0.85f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val centerX = size.width / 2f
                    var curX = ((down.position.x - centerX) / maxRadiusPx).coerceIn(-1f, 1f)
                    knobOffsetX = curX * maxRadiusPx
                    onMoveX(curX)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            knobOffsetX = 0f
                            onMoveX(0f)
                            break
                        }
                        curX = ((change.position.x - centerX) / maxRadiusPx).coerceIn(-1f, 1f)
                        knobOffsetX = curX * maxRadiusPx
                        onMoveX(curX)
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Horizontal rail guide
        Box(
            modifier = Modifier
                .width(78.dp)
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(2.dp))
        )
        // Thumb knob
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffsetX.roundToInt(), 0) }
                .size(50.dp)
                .clip(CircleShape)
                .background(ElectricLime.copy(alpha = 0.92f))
                .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape)
        )
    }
}

@Composable
private fun ActionShotButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    sizeDp: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .size(sizeDp.dp)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .border(1.5.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        color = containerColor,
        shape = CircleShape
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun OneThumbPad(
    strings: UiStrings,
    onMoveX: (Float) -> Unit,
    onJump: () -> Unit,
    onShot: (ShotType) -> Unit,
    modifier: Modifier = Modifier
) {
    val dragScalePx = with(LocalDensity.current) { 54.dp.toPx() }
    val flickThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 14.dp, end = 20.dp, start = 20.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Surface(
                color = ArenaSurfaceHigh.copy(alpha = 0.62f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(
                    text = strings.oneThumbHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }

            // One-Thumb Touch Zone
            Box(
                modifier = Modifier
                    .size(width = 180.dp, height = 112.dp)
                    .testTag("one_thumb_pad")
                    .clip(RoundedCornerShape(24.dp))
                    .background(ArenaSurfaceHigh.copy(alpha = 0.78f))
                    .border(1.5.dp, ElectricLime.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startY = down.position.y
                            var flickHandled = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    onMoveX(0f)
                                    if (!flickHandled) {
                                        onShot(ShotType.DROP)
                                    }
                                    break
                                }
                                val dx = change.position.x - startX
                                val dy = change.position.y - startY
                                onMoveX((dx / dragScalePx).coerceIn(-1f, 1f))

                                if (!flickHandled && abs(dy) > flickThresholdPx) {
                                    flickHandled = true
                                    if (dy < 0f) {
                                        onJump()
                                        onShot(ShotType.CLEAR)
                                    } else {
                                        onShot(ShotType.SMASH)
                                    }
                                }
                                change.consume()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = strings.oneThumbLabel,
                        tint = ElectricLime,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = strings.oneThumbLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}
