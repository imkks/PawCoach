package com.krish.pawcoach.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.krish.pawcoach.R
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * On-device training audio — nothing leaves the device.
 *
 * - [click]: real 5 KB mechanical clicker sample (`R.raw.clicker`) played via
 *   low-latency [SoundPool], falling back to a synthesised PCM click-clack if
 *   not yet loaded.
 * - [whistleStart]/[whistleStop]: a continuous sine tone (dog-whistle range).
 * - [soothingStart]/[soothingStop]: a soft brown-noise "breathing" pad.
 *
 * All entry points are safe to call repeatedly and from the main thread;
 * streaming tones are written from a background thread. There is no
 * in-app mute setting; sounds use USAGE_MEDIA, so the system media
 * volume (and silent/vibrate mode) governs them.
 */
object PawAudio {

    private const val SAMPLE_RATE = 48_000

    // ---- clicker ---------------------------------------------------------

    /** Pre-rendered click PCM fallback so taps feel instant even before SoundPool loads. */
    private val clickPcm: ShortArray by lazy { renderClick() }

    @Volatile
    private var clickPool: SoundPool? = null

    @Volatile
    private var clickSoundId: Int = 0

    @Volatile
    private var clickLoaded: Boolean = false

    @Synchronized
    fun preloadClicker(context: Context) {
        if (clickPool != null) return
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { _, _, status ->
                // Only one sample is ever loaded into this pool, so a
                // successful load is the clicker. (Comparing against
                // clickSoundId raced its assignment after load().)
                if (status == 0) clickLoaded = true
            }
            clickSoundId = pool.load(context.applicationContext, R.raw.clicker, 1)
            if (clickSoundId == 0) {
                // Load refused: drop the pool so a later preload retries
                // instead of synth-fallback forever.
                pool.release()
                clickLoaded = false
                return
            }
            clickPool = pool
        } catch (_: Exception) {
            // Fall back silently to synthesised PCM click; leave the
            // pool unset so the next preload/click can retry.
            clickPool = null
            clickSoundId = 0
            clickLoaded = false
        }
    }

    /**
     * Plays one mechanical clicker click via [SoundPool] (`R.raw.clicker`),
     * falling back to the synthesised click PCM on the very first tap while
     * SoundPool finishes decoding.
     */
    fun click(context: Context) {
        try {
            if (clickPool == null) preloadClicker(context)
            val pool = clickPool
            if (pool != null && clickLoaded && clickSoundId != 0) {
                val streamId = pool.play(clickSoundId, 1f, 1f, 1, 0, 1f)
                if (streamId != 0) return
            }
            val pcm = clickPcm
            val track = buildTrack(pcm.size * 2, AudioTrack.MODE_STATIC)
            track.write(pcm, 0, pcm.size)
            // Release as soon as the marker at the end is reached.
            track.setNotificationMarkerPosition(pcm.size)
            track.setPlaybackPositionUpdateListener(
                object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(t: AudioTrack?) {
                        try {
                            t?.stop()
                        } catch (_: IllegalStateException) {
                        }
                        t?.release()
                    }

                    override fun onPeriodicNotification(t: AudioTrack?) = Unit
                },
                Handler(Looper.getMainLooper())
            )
            track.play()
        } catch (_: Exception) {
            // Audio is a nice-to-have; never crash training over it.
        }
    }

    /** Two fast decaying bursts — the classic metal clicker "click-clack". */
    private fun renderClick(): ShortArray {
        val durationMs = 90
        val frames = SAMPLE_RATE * durationMs / 1000
        val out = ShortArray(frames)
        val random = Random(42)
        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE
            // Burst 1 at t=0, burst 2 (the release clack) at t=28ms.
            val burst1 = burst(t, 0.0, random)
            val burst2 = burst(t, 0.028, random) * 0.8
            val sample = (burst1 + burst2).coerceIn(-1.0, 1.0)
            out[i] = (sample * Short.MAX_VALUE * 0.9).toInt().toShort()
        }
        return out
    }

    private fun burst(t: Double, start: Double, random: Random): Double {
        val dt = t - start
        if (dt < 0.0 || dt > 0.03) return 0.0
        val decay = exp(-dt * 220.0)
        // Bright resonant ping + a little noise for the mechanical edge.
        val ping = sin(2.0 * PI * 2_600.0 * dt) * 0.7 +
            sin(2.0 * PI * 4_100.0 * dt) * 0.3
        val noise = (random.nextDouble() * 2.0 - 1.0) * 0.35
        return (ping + noise) * decay
    }

    // ---- whistle ---------------------------------------------------------

    @Volatile
    private var whistleRunning = false
    private var whistleThread: Thread? = null
    private var whistleTrack: AudioTrack? = null

    /** Starts (or restarts at a new frequency) a continuous whistle tone. */
    @Synchronized
    fun whistleStart(freqHz: Int) {
        whistleStopLocked()
        val freq = freqHz.coerceIn(8_000, 22_000)
        whistleRunning = true
        val track = try {
            buildTrack(streamBufferBytes(), AudioTrack.MODE_STREAM)
        } catch (_: Exception) {
            whistleRunning = false
            return
        }
        whistleTrack = track
        whistleThread = Thread {
            try {
                track.play()
                val chunk = ShortArray(2_048)
                var phase = 0.0
                val phaseStep = 2.0 * PI * freq / SAMPLE_RATE
                var written = 0L
                while (whistleRunning) {
                    for (i in chunk.indices) {
                        // 40ms fade-in so the tone does not start with a pop.
                        val fade = (written / (SAMPLE_RATE * 0.04)).coerceAtMost(1.0)
                        chunk[i] = (sin(phase) * fade * Short.MAX_VALUE * 0.55)
                            .toInt().toShort()
                        phase += phaseStep
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                        written++
                    }
                    if (track.write(chunk, 0, chunk.size) < 0) break
                }
            } catch (_: Exception) {
                // Stopped or device error — fall through to release.
            } finally {
                try {
                    track.stop()
                } catch (_: IllegalStateException) {
                }
                track.release()
            }
        }.apply {
            name = "paw-whistle"
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun whistleStop() = whistleStopLocked()

    private fun whistleStopLocked() {
        whistleRunning = false
        // The writer thread owns stop()/release(); just unblock its write.
        try {
            whistleTrack?.pause()
            whistleTrack?.flush()
        } catch (_: IllegalStateException) {
        }
        whistleTrack = null
        whistleThread = null
    }

    // ---- soothing sound ----------------------------------------------------

    @Volatile
    private var soothingRunning = false
    private var soothingThread: Thread? = null
    private var soothingTrack: AudioTrack? = null

    /**
     * Starts a gentle generated soundscape: low-passed brown noise that
     * swells and settles like slow breathing, under a very soft warm pad.
     * Intended for crate/settle practice — keep the volume low.
     */
    @Synchronized
    fun soothingStart() {
        if (soothingRunning) return
        soothingRunning = true
        val track = try {
            buildTrack(streamBufferBytes(), AudioTrack.MODE_STREAM)
        } catch (_: Exception) {
            soothingRunning = false
            return
        }
        soothingTrack = track
        soothingThread = Thread {
            try {
                track.play()
                val chunk = ShortArray(2_048)
                val random = Random(7)
                var brown = 0.0
                var lowPassed = 0.0
                var written = 0L
                while (soothingRunning) {
                    for (i in chunk.indices) {
                        val t = written.toDouble() / SAMPLE_RATE
                        // Brown noise: integrated white noise, gently leaked.
                        val white = random.nextDouble() * 2.0 - 1.0
                        brown = (brown + 0.02 * white) / 1.02
                        // One-pole low-pass to take the hiss off.
                        lowPassed += 0.08 * (brown * 3.5 - lowPassed)
                        // Breathing swell: one slow cycle every ~10 seconds.
                        val breath = 0.72 + 0.28 * sin(2.0 * PI * 0.1 * t - PI / 2.0)
                        // Soft pad a fifth apart, barely there.
                        val pad = sin(2.0 * PI * 174.0 * t) * 0.05 +
                            sin(2.0 * PI * 261.0 * t) * 0.035
                        // 1.5s fade-in.
                        val fade = (written / (SAMPLE_RATE * 1.5)).coerceAtMost(1.0)
                        val sample = (lowPassed * breath + pad) * fade
                        chunk[i] = (sample.coerceIn(-1.0, 1.0) *
                            Short.MAX_VALUE * 0.5).toInt().toShort()
                        written++
                    }
                    if (track.write(chunk, 0, chunk.size) < 0) break
                }
            } catch (_: Exception) {
                // Stopped or device error — fall through to release.
            } finally {
                try {
                    track.stop()
                } catch (_: IllegalStateException) {
                }
                track.release()
            }
        }.apply {
            name = "paw-soothing"
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun soothingStop() = soothingStopLocked()

    private fun soothingStopLocked() {
        soothingRunning = false
        try {
            soothingTrack?.pause()
            soothingTrack?.flush()
        } catch (_: IllegalStateException) {
        }
        soothingTrack = null
        soothingThread = null
    }

    /** Stops every generated sound. Safe to call on dispose/exit. */
    @Synchronized
    fun release() {
        whistleStopLocked()
        soothingStopLocked()
    }

    // ---- helpers -----------------------------------------------------------

    private fun streamBufferBytes(): Int {
        val min = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        return maxOf(min, 8_192)
    }

    private fun buildTrack(bufferBytes: Int, transferMode: Int): AudioTrack {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()
        return AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(transferMode)
            .build()
    }
}
