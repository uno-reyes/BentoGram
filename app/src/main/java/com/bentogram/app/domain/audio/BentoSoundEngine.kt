package com.bentogram.app.domain.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class BentoSound(val displayName: String, val rawOverrideName: String) {
    SOFT_TAP("Soft Bento Tap / Pop", "sfx_soft_tap"),
    SCALE_BEEP("Kitchen Scale Beep", "sfx_scale_beep"),
    TARE_CLICK("Tare / Bowl Click", "sfx_tare_click"),
    MEAL_LOGGED("Meal Logged Chime", "sfx_meal_logged"),
    WATER_BLOOP("Water Bubble Bloop", "sfx_water_bloop"),
    SCANNER_LOCK("Scanner Lock-On Blip", "sfx_scanner_lock"),
    LOCKED_CLUNK("Locked Card Clunk", "sfx_locked_clunk"),
    UNLOCK_SPARKLE("Unlock Sparkle Chime", "sfx_unlock_sparkle"),
    SUPP_CHECK("Supplement Check Pop", "sfx_supp_check"),
    GOAL_FANFARE("Goal Hit Fanfare", "sfx_goal_fanfare"),
    WATCHOUT_ALERT("Watch-Out Soft Alert", "sfx_watchout_alert")
}

/**
 * Procedural cozy PCM sound effects engine.
 * Synthesizes warm marimba/bell/kalimba WAV clips in memory and caches them into SoundPool
 * with zero external audio asset dependencies (plus optional res/raw override support).
 */
class BentoSoundEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val soundIds = mutableMapOf<BentoSound, Int>()

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var volume: Float = 0.75f

    init {
        scope.launch {
            preloadAllSounds()
        }
    }

    private fun preloadAllSounds() {
        val cacheDir = File(context.cacheDir, "bento_sfx").apply { mkdirs() }
        for (sound in BentoSound.entries) {
            val rawId = context.resources.getIdentifier(
                sound.rawOverrideName,
                "raw",
                context.packageName
            )
            if (rawId != 0) {
                soundIds[sound] = soundPool.load(context, rawId, 1)
                continue
            }
            val wavFile = File(cacheDir, "${sound.rawOverrideName}_v1.wav")
            if (!wavFile.exists() || wavFile.length() < 64) {
                val pcm = synthesizeSound(sound)
                val wavBytes = encodeWavPcm16(pcm, SAMPLE_RATE)
                FileOutputStream(wavFile).use { it.write(wavBytes) }
            }
            soundIds[sound] = soundPool.load(wavFile.absolutePath, 1)
        }
    }

    fun play(sound: BentoSound) {
        if (!enabled || volume <= 0.01f) return
        if (shouldAutoMute()) return
        val id = soundIds[sound] ?: return
        val v = volume.coerceIn(0f, 1f)
        soundPool.play(id, v, v, 1, 0, 1.0f)
    }

    private fun shouldAutoMute(): Boolean {
        val am = audioManager ?: return false
        val ringer = am.ringerMode
        if (ringer == AudioManager.RINGER_MODE_SILENT || ringer == AudioManager.RINGER_MODE_VIBRATE) {
            return true
        }
        val mode = am.mode
        if (mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
        ) {
            return true
        }
        val nm = notificationManager
        if (nm != null) {
            val filter = nm.currentInterruptionFilter
            if (filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                filter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
                filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
            ) {
                return true
            }
        }
        return false
    }

    fun release() {
        soundPool.release()
    }

    private fun synthesizeSound(sound: BentoSound): ShortArray {
        return when (sound) {
            BentoSound.SOFT_TAP -> renderNotes(
                listOf(Note(freq = 520.0, startMs = 0, durMs = 65, amp = 0.45, decay = 26.0, warmth = 0.25))
            )
            BentoSound.SCALE_BEEP -> renderNotes(
                listOf(Note(freq = 1760.0, startMs = 0, durMs = 70, amp = 0.35, decay = 22.0, warmth = 0.05))
            )
            BentoSound.TARE_CLICK -> renderNotes(
                listOf(
                    Note(freq = 980.0, startMs = 0, durMs = 35, amp = 0.40, decay = 40.0, warmth = 0.15),
                    Note(freq = 1320.0, startMs = 45, durMs = 45, amp = 0.42, decay = 35.0, warmth = 0.15)
                )
            )
            BentoSound.MEAL_LOGGED -> renderNotes(
                listOf(
                    Note(freq = 523.25, startMs = 0, durMs = 170, amp = 0.48, decay = 11.0, warmth = 0.35),
                    Note(freq = 659.25, startMs = 90, durMs = 230, amp = 0.50, decay = 9.0, warmth = 0.35)
                )
            )
            BentoSound.WATER_BLOOP -> renderSweep(
                startFreq = 320.0,
                endFreq = 780.0,
                durMs = 135,
                amp = 0.52
            )
            BentoSound.SCANNER_LOCK -> renderNotes(
                listOf(
                    Note(freq = 1174.66, startMs = 0, durMs = 50, amp = 0.36, decay = 28.0, warmth = 0.10),
                    Note(freq = 1567.98, startMs = 55, durMs = 80, amp = 0.40, decay = 20.0, warmth = 0.12)
                )
            )
            BentoSound.LOCKED_CLUNK -> renderNotes(
                listOf(
                    Note(freq = 210.0, startMs = 0, durMs = 95, amp = 0.50, decay = 22.0, warmth = 0.45),
                    Note(freq = 165.0, startMs = 50, durMs = 110, amp = 0.42, decay = 20.0, warmth = 0.45)
                )
            )
            BentoSound.UNLOCK_SPARKLE -> renderNotes(
                listOf(
                    Note(freq = 880.0, startMs = 0, durMs = 55, amp = 0.36, decay = 28.0, warmth = 0.15),
                    Note(freq = 1046.50, startMs = 50, durMs = 150, amp = 0.45, decay = 12.0, warmth = 0.30),
                    Note(freq = 1318.51, startMs = 110, durMs = 220, amp = 0.48, decay = 9.0, warmth = 0.30)
                )
            )
            BentoSound.SUPP_CHECK -> renderNotes(
                listOf(
                    Note(freq = 698.46, startMs = 0, durMs = 70, amp = 0.42, decay = 22.0, warmth = 0.25),
                    Note(freq = 880.0, startMs = 60, durMs = 110, amp = 0.45, decay = 16.0, warmth = 0.25)
                )
            )
            BentoSound.GOAL_FANFARE -> renderNotes(
                listOf(
                    Note(freq = 523.25, startMs = 0, durMs = 150, amp = 0.44, decay = 10.0, warmth = 0.35),
                    Note(freq = 659.25, startMs = 90, durMs = 160, amp = 0.46, decay = 10.0, warmth = 0.35),
                    Note(freq = 783.99, startMs = 180, durMs = 180, amp = 0.48, decay = 9.0, warmth = 0.35),
                    Note(freq = 1046.50, startMs = 270, durMs = 320, amp = 0.52, decay = 6.5, warmth = 0.38)
                )
            )
            BentoSound.WATCHOUT_ALERT -> renderNotes(
                listOf(
                    Note(freq = 392.0, startMs = 0, durMs = 130, amp = 0.42, decay = 14.0, warmth = 0.30),
                    Note(freq = 329.63, startMs = 140, durMs = 180, amp = 0.44, decay = 11.0, warmth = 0.30)
                )
            )
        }
    }

    private data class Note(
        val freq: Double,
        val startMs: Int,
        val durMs: Int,
        val amp: Double,
        val decay: Double,
        val warmth: Double
    )

    private fun renderNotes(notes: List<Note>): ShortArray {
        val totalMs = notes.maxOf { it.startMs + it.durMs } + 20
        val totalSamples = (SAMPLE_RATE * totalMs) / 1000
        val buffer = DoubleArray(totalSamples)

        for (n in notes) {
            val startSample = (SAMPLE_RATE * n.startMs) / 1000
            val durSamples = (SAMPLE_RATE * n.durMs) / 1000
            val attackSamples = (SAMPLE_RATE * 5) / 1000
            for (i in 0 until durSamples) {
                val idx = startSample + i
                if (idx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val env = attack * exp(-n.decay * t)
                val fundamental = sin(2.0 * PI * n.freq * t)
                val harmonic2 = sin(2.0 * PI * n.freq * 2.0 * t) * n.warmth
                val harmonic3 = sin(2.0 * PI * n.freq * 3.0 * t) * (n.warmth * 0.25)
                buffer[idx] += (fundamental + harmonic2 + harmonic3) * n.amp * env
            }
        }
        return ShortArray(totalSamples) { i ->
            (buffer[i].coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun renderSweep(startFreq: Double, endFreq: Double, durMs: Int, amp: Double): ShortArray {
        val totalSamples = (SAMPLE_RATE * durMs) / 1000
        val out = ShortArray(totalSamples)
        var phase = 0.0
        for (i in 0 until totalSamples) {
            val frac = i.toDouble() / totalSamples
            val freq = startFreq + (endFreq - startFreq) * frac * frac
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * frac) * exp(-2.5 * frac)
            val sample = (sin(phase) + 0.2 * sin(phase * 2.0)) * amp * env
            out[i] = (sample.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun encodeWavPcm16(samples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * 2
        val out = ByteArrayOutputStream(44 + dataSize)

        fun writeStr(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeStr("RIFF")
        writeIntLE(36 + dataSize)
        writeStr("WAVE")
        writeStr("fmt ")
        writeIntLE(16)
        writeShortLE(1) // PCM
        writeShortLE(1) // Mono
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        writeStr("data")
        writeIntLE(dataSize)
        for (s in samples) {
            writeShortLE(s.toInt())
        }
        return out.toByteArray()
    }

    companion object {
        private const val SAMPLE_RATE = 22050
    }
}
