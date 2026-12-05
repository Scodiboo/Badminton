package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.game.engine.GameAudioCallback
import com.example.game.model.TimingQuality
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesizes crisp low-latency PCM sound effects in memory (zero audio asset footprint)
 * and provides tactile haptic pulses for smashes, perfect hits, and scoring.
 */
class SoundAndHapticsManager(private val context: Context) : GameAudioCallback {

    @Volatile var soundEnabled: Boolean = true
    @Volatile var hapticsEnabled: Boolean = true

    private val sampleRate = 22050
    private val audioExecutor = Executors.newSingleThreadExecutor()

    private val hitBuffer by lazy { generatePluckTone(freq = 540f, durationSec = 0.075f, decay = 38f, gain = 0.45f) }
    private val smashBuffer by lazy { generateSmashTone() }
    private val perfectBuffer by lazy { generateChimeTone(freq1 = 880f, freq2 = 1320f, durationSec = 0.14f) }
    private val netBuffer by lazy { generatePluckTone(freq = 165f, durationSec = 0.10f, decay = 26f, gain = 0.50f) }
    private val pointWinBuffer by lazy { generateChimeTone(freq1 = 660f, freq2 = 990f, durationSec = 0.18f) }
    private val pointLoseBuffer by lazy { generateChimeTone(freq1 = 360f, freq2 = 250f, durationSec = 0.20f) }
    private val victoryBuffer by lazy { generateVictoryFanfare() }

    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    override fun onRacketHit(isSmash: Boolean, timing: TimingQuality) {
        if (soundEnabled) {
            playPcm(if (isSmash) smashBuffer else hitBuffer)
            if (timing == TimingQuality.PERFECT) {
                playPcm(perfectBuffer)
            }
        }
        if (hapticsEnabled) {
            when {
                isSmash && timing == TimingQuality.PERFECT -> vibrateMs(42L, 220)
                isSmash -> vibrateMs(30L, 175)
                timing == TimingQuality.PERFECT -> vibrateMs(22L, 140)
                else -> vibrateMs(12L, 90)
            }
        }
    }

    override fun onNetHit() {
        if (soundEnabled) playPcm(netBuffer)
        if (hapticsEnabled) vibrateMs(24L, 120)
    }

    override fun onPointScored(winnerIsHumanTeam: Boolean) {
        if (soundEnabled) {
            playPcm(if (winnerIsHumanTeam) pointWinBuffer else pointLoseBuffer)
        }
        if (hapticsEnabled && winnerIsHumanTeam) {
            vibrateMs(28L, 150)
        }
    }

    override fun onMatchOver(humanWon: Boolean) {
        if (soundEnabled) {
            playPcm(if (humanWon) victoryBuffer else pointLoseBuffer)
        }
        if (hapticsEnabled) {
            vibrateMs(65L, 240)
        }
    }

    fun playUiTap() {
        if (soundEnabled) playPcm(hitBuffer)
        if (hapticsEnabled) vibrateMs(10L, 70)
    }

    private fun playPcm(samples: ShortArray) {
        audioExecutor.execute {
            runCatching {
                val byteLen = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(byteLen)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                val sleepMs = (samples.size * 1000L / sampleRate) + 20L
                Thread.sleep(sleepMs)
                track.stop()
                track.release()
            }
        }
    }

    private fun vibrateMs(durationMs: Long, amplitude: Int) {
        runCatching {
            val vib = vibrator ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    private fun generatePluckTone(freq: Float, durationSec: Float, decay: Float, gain: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        return ShortArray(count) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-decay * t)
            val wave = sin(2.0 * PI * freq * t) + 0.35 * sin(2.0 * PI * freq * 2.1 * t)
            (wave * env * gain * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun generateSmashTone(): ShortArray {
        val durationSec = 0.13f
        val count = (sampleRate * durationSec).toInt()
        return ShortArray(count) { i ->
            val t = i.toFloat() / sampleRate
            val env = exp(-26f * t)
            val sweepFreq = 720f - (440f * (t / durationSec))
            val punch = sin(2.0 * PI * sweepFreq * t) + 0.5 * sin(2.0 * PI * 140.0 * t)
            (punch * env * 0.55f * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun generateChimeTone(freq1: Float, freq2: Float, durationSec: Float): ShortArray {
        val count = (sampleRate * durationSec).toInt()
        val half = count / 2
        return ShortArray(count) { i ->
            val t = i.toFloat() / sampleRate
            val freq = if (i < half) freq1 else freq2
            val localT = if (i < half) t else (i - half).toFloat() / sampleRate
            val env = exp(-16f * localT)
            val wave = sin(2.0 * PI * freq * t)
            (wave * env * 0.36f * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun generateVictoryFanfare(): ShortArray {
        val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f)
        val noteDur = 0.10f
        val samplesPerNote = (sampleRate * noteDur).toInt()
        val out = ShortArray(samplesPerNote * notes.size)
        for (n in notes.indices) {
            val freq = notes[n]
            for (i in 0 until samplesPerNote) {
                val t = i.toFloat() / sampleRate
                val env = exp(-10f * t)
                val wave = sin(2.0 * PI * freq * t)
                out[n * samplesPerNote + i] =
                    (wave * env * 0.40f * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    fun release() {
        audioExecutor.shutdownNow()
    }
}
