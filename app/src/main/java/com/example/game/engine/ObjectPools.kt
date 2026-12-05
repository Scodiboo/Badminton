package com.example.game.engine

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pre-allocated object pool for shuttlecock trail points to eliminate per-frame GC allocations.
 */
class ShuttleTrailPool(val capacity: Int = 28) {
    class TrailNode(
        var x: Float = 0f,
        var y: Float = 0f,
        var alpha: Float = 0f,
        var isPowered: Boolean = false,
        var active: Boolean = false
    )

    val nodes: Array<TrailNode> = Array(capacity) { TrailNode() }
    private var head: Int = 0

    fun emit(x: Float, y: Float, isPowered: Boolean) {
        val node = nodes[head]
        node.x = x
        node.y = y
        node.alpha = 1f
        node.isPowered = isPowered
        node.active = true
        head = (head + 1) % capacity
    }

    fun update(dt: Float) {
        val decay = dt * 3.8f
        for (i in 0 until capacity) {
            val n = nodes[i]
            if (n.active) {
                n.alpha -= decay
                if (n.alpha <= 0f) {
                    n.alpha = 0f
                    n.active = false
                }
            }
        }
    }

    fun clear() {
        for (i in 0 until capacity) {
            nodes[i].active = false
            nodes[i].alpha = 0f
        }
    }
}

/**
 * Pre-allocated object pool for impact sparks and feather burst particles.
 */
class HitParticlePool(val capacity: Int = 48) {
    class Particle(
        var x: Float = 0f,
        var y: Float = 0f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var life: Float = 0f,
        var maxLife: Float = 0.35f,
        var size: Float = 1f,
        var isGold: Boolean = false,
        var active: Boolean = false
    )

    val particles: Array<Particle> = Array(capacity) { Particle() }
    private var cursor: Int = 0

    fun spawnBurst(x: Float, y: Float, count: Int, speed: Float, isGold: Boolean) {
        val clamped = count.coerceAtMost(capacity)
        for (i in 0 until clamped) {
            val p = particles[cursor]
            cursor = (cursor + 1) % capacity
            val angle = Random.nextFloat() * (Math.PI.toFloat() * 2f)
            val mag = speed * (0.45f + Random.nextFloat() * 0.75f)
            p.x = x
            p.y = y
            p.vx = cos(angle) * mag
            p.vy = sin(angle) * mag + 1.2f
            p.maxLife = 0.25f + Random.nextFloat() * 0.22f
            p.life = p.maxLife
            p.size = if (isGold) 1.35f else 0.9f
            p.isGold = isGold
            p.active = true
        }
    }

    fun update(dt: Float) {
        for (i in 0 until capacity) {
            val p = particles[i]
            if (p.active) {
                p.life -= dt
                if (p.life <= 0f) {
                    p.active = false
                } else {
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.vy -= 9.5f * dt
                    p.vx *= (1f - 2.5f * dt).coerceAtLeast(0f)
                }
            }
        }
    }

    fun clear() {
        for (i in 0 until capacity) {
            particles[i].active = false
        }
    }
}
