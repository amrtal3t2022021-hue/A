package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.game.model.GameSettings
import com.example.game.model.WeaponId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural combat audio & haptic synthesizer.
 * Generates punchy gunshots, headshot pings, reloads, zombie snarls, power-grid klaxons,
 * terminal chimes, and ambient bunker rumble cleanly without external audio files.
 */
class CombatAudioEngine(context: Context) {

    private val sampleRate = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var settingsProvider: () -> GameSettings = { GameSettings() }

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private val audioAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    // Pre-synthesized PCM clips for ultra-low-latency playback
    private val shotPistol = synthShot(durationSec = 0.16f, baseFreq = 180f, noiseMix = 0.65f, decay = 22f)
    private val shotRifle = synthShot(durationSec = 0.19f, baseFreq = 140f, noiseMix = 0.78f, decay = 18f)
    private val shotShotgun = synthShot(durationSec = 0.34f, baseFreq = 85f, noiseMix = 0.90f, decay = 9.5f)
    private val shotSmg = synthShot(durationSec = 0.11f, baseFreq = 220f, noiseMix = 0.60f, decay = 28f)
    private val shotTesla = synthTesla()
    private val hitTick = synthTone(0.045f, 1650f, 900f, 38f)
    private val headshotDing = synthTone(0.11f, 2280f, 1980f, 22f)
    private val reloadClip = synthReload()
    private val meleeClip = synthShot(0.12f, 260f, 0.85f, 24f)
    private val buyChime = synthChord(0.28f, floatArrayOf(523f, 659f, 784f))
    private val powerKlaxon = synthKlaxon()
    private val zombieGrowl = synthGrowl(0.45f, 72f)
    private val bossRoar = synthGrowl(0.85f, 44f)
    private val roundBell = synthTone(0.85f, 196f, 146f, 3.8f)

    private var ambientJob: Job? = null

    fun bindSettings(provider: () -> GameSettings) {
        settingsProvider = provider
    }

    fun startAmbience() {
        if (ambientJob?.isActive == true) return
        ambientJob = scope.launch {
            val frameSamples = sampleRate / 2
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(frameSamples * 2)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(audioAttrs)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val buf = ShortArray(frameSamples)
            var phase1 = 0.0
            var phase2 = 0.0
            runCatching { track.play() }
            try {
                while (true) {
                    val s = settingsProvider()
                    val vol = (s.masterVolume * s.musicVolume * 0.22f).coerceIn(0f, 0.4f)
                    for (i in buf.indices) {
                        phase1 += 2.0 * PI * 42.0 / sampleRate
                        phase2 += 2.0 * PI * 63.3 / sampleRate
                        val hum = sin(phase1) * 0.55 + sin(phase2) * 0.35 + (Random.nextFloat() - 0.5f) * 0.14
                        buf[i] = (hum * vol * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    track.write(buf, 0, buf.size)
                }
            } finally {
                runCatching { track.stop(); track.release() }
            }
        }
    }

    fun stopAmbience() {
        ambientJob?.cancel()
        ambientJob = null
    }

    fun playGunshot(weaponId: WeaponId) {
        val s = settingsProvider()
        val clip = when (weaponId) {
            WeaponId.M9_SIDEARM -> shotPistol
            WeaponId.AK74_RIFLE, WeaponId.RPK_LMG -> shotRifle
            WeaponId.TRENCH_SHOTGUN -> shotShotgun
            WeaponId.PP19_SMG -> shotSmg
            WeaponId.TESLA_PROTO -> shotTesla
        }
        playClip(clip, s.masterVolume * s.sfxVolume * 0.85f)
        hapticPulse(if (weaponId == WeaponId.TRENCH_SHOTGUN) 48L else 22L, if (weaponId == WeaponId.TRENCH_SHOTGUN) 180 else 110)
    }

    fun playHit(isHeadshot: Boolean) {
        val s = settingsProvider()
        playClip(if (isHeadshot) headshotDing else hitTick, s.masterVolume * s.sfxVolume * 0.72f)
        if (isHeadshot) hapticPulse(26L, 140)
    }

    fun playReload() {
        val s = settingsProvider()
        playClip(reloadClip, s.masterVolume * s.sfxVolume * 0.6f)
    }

    fun playMelee() {
        val s = settingsProvider()
        playClip(meleeClip, s.masterVolume * s.sfxVolume * 0.78f)
        hapticPulse(34L, 150)
    }

    fun playBuy() {
        val s = settingsProvider()
        playClip(buyChime, s.masterVolume * s.sfxVolume * 0.7f)
        hapticPulse(28L, 120)
    }

    fun playPowerOn() {
        val s = settingsProvider()
        playClip(powerKlaxon, s.masterVolume * s.sfxVolume * 0.85f)
        hapticPulse(95L, 210)
    }

    fun playZombieGrowl(isBoss: Boolean = false) {
        val s = settingsProvider()
        playClip(if (isBoss) bossRoar else zombieGrowl, s.masterVolume * s.zombieVolume * 0.78f)
    }

    fun playRoundStart() {
        val s = settingsProvider()
        playClip(roundBell, s.masterVolume * s.zombieVolume * 0.8f)
    }

    fun playDamageHit() {
        hapticPulse(58L, 200)
    }

    private fun playClip(pcm: ShortArray, gain: Float) {
        val clamped = gain.coerceIn(0f, 1f)
        if (clamped < 0.02f) return
        scope.launch {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(audioAttrs)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(clamped)
                track.play()
                Thread.sleep(((pcm.size.toFloat() / sampleRate) * 1000f).toLong() + 40L)
                track.release()
            }
        }
    }

    private fun hapticPulse(durationMs: Long, amp: Int) {
        val s = settingsProvider()
        val vib = vibrator ?: return
        if (!s.hapticsEnabled || !vib.hasVibrator()) return
        val scaledAmp = (amp * s.hapticsIntensity).toInt().coerceIn(1, 255)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, scaledAmp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    private fun synthShot(durationSec: Float, baseFreq: Float, noiseMix: Float, decay: Float): ShortArray {
        val n = (sampleRate * durationSec).toInt()
        val out = ShortArray(n)
        val rng = Random(baseFreq.toInt())
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * decay)
            val freq = baseFreq * exp(-t * 14f) + 38f
            phase += 2.0 * PI * freq / sampleRate
            val body = sin(phase).toFloat()
            val noise = rng.nextFloat() * 2f - 1f
            val sample = (body * (1f - noiseMix) + noise * noiseMix) * env
            out[i] = (sample * 29000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthTesla(): ShortArray {
        val n = (sampleRate * 0.24f).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 11f)
            val freq = 980f * exp(-t * 5.2f) + 120f + sin(t * 90f) * 85f
            phase += 2.0 * PI * freq / sampleRate
            out[i] = (sin(phase) * env * 24000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthTone(durationSec: Float, f0: Float, f1: Float, decay: Float): ShortArray {
        val n = (sampleRate * durationSec).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val p = i.toFloat() / n
            val freq = f0 + (f1 - f0) * p
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * decay)
            out[i] = (sin(phase) * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthReload(): ShortArray {
        val n = (sampleRate * 0.28f).toInt()
        val out = ShortArray(n)
        val rng = Random(42)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val click1 = if (t < 0.06f) exp(-t * 55f) else 0f
            val click2 = if (t > 0.16f) exp(-(t - 0.16f) * 65f) else 0f
            val env = click1 + click2 * 1.15f
            out[i] = ((rng.nextFloat() * 2f - 1f) * env * 19000f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthChord(durationSec: Float, freqs: FloatArray): ShortArray {
        val n = (sampleRate * durationSec).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 8f)
            var sum = 0.0
            for (f in freqs) sum += sin(2.0 * PI * f * t)
            out[i] = ((sum / freqs.size) * env * 20000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthKlaxon(): ShortArray {
        val n = (sampleRate * 0.65f).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val freq = 240f + 220f * (sin(t * 14f) * 0.5f + 0.5f)
            phase += 2.0 * PI * freq / sampleRate
            val env = (1f - t / 0.65f).coerceIn(0f, 1f)
            out[i] = (sin(phase) * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun synthGrowl(durationSec: Float, baseFreq: Float): ShortArray {
        val n = (sampleRate * durationSec).toInt()
        val out = ShortArray(n)
        val rng = Random(99)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = sin(PI * (t / durationSec)).toFloat().coerceIn(0f, 1f)
            val freq = baseFreq + sin(t * 28f) * 14f
            phase += 2.0 * PI * freq / sampleRate
            val rasp = sin(phase).toFloat() * 0.65f + (rng.nextFloat() * 2f - 1f) * 0.35f
            out[i] = (rasp * env * 19500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun release() {
        stopAmbience()
        scope.cancel()
    }
}
