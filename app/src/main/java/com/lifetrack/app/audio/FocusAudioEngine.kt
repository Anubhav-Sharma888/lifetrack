package com.lifetrack.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class FocusSoundMode(val label: String, val subtitle: String) {
    OFF("Off", "Silent focus"),
    BROWN_NOISE("Brown Noise", "Warm deep rumble for reading"),
    PINK_NOISE("Pink Noise", "Balanced soft spectrum"),
    BINAURAL_BETA_14HZ("Binaural 14 Hz", "200 / 214 Hz · Focus (headphones)"),
    BINAURAL_GAMMA_40HZ("Binaural 40 Hz", "200 / 240 Hz · Deep work (headphones)")
}

/**
 * Pure Kotlin procedural synthesizer for offline background focus audio (zero MP3 assets,
 * zero network traffic, zero allocations in the inner sample loop).
 */
class FocusAudioSynthesizer(
    val sampleRate: Int = 44_100,
    seed: Long = 0x5EEDL
) {
    private val rng = Random(seed)
    private var brownLeft = 0.0
    private var brownRight = 0.0

    // Paul Kellet 7-stage pink noise filter states (left & right)
    private var b0L = 0.0; private var b1L = 0.0; private var b2L = 0.0
    private var b3L = 0.0; private var b4L = 0.0; private var b5L = 0.0; private var b6L = 0.0

    private var b0R = 0.0; private var b1R = 0.0; private var b2R = 0.0
    private var b3R = 0.0; private var b4R = 0.0; private var b5R = 0.0; private var b6R = 0.0

    private var phaseLeft = 0.0
    private var phaseRight = 0.0

    fun reset() {
        brownLeft = 0.0; brownRight = 0.0
        b0L = 0.0; b1L = 0.0; b2L = 0.0; b3L = 0.0; b4L = 0.0; b5L = 0.0; b6L = 0.0
        b0R = 0.0; b1R = 0.0; b2R = 0.0; b3R = 0.0; b4R = 0.0; b5R = 0.0; b6R = 0.0
        phaseLeft = 0.0; phaseRight = 0.0
    }

    /**
     * Fills interleaved stereo 16-bit PCM frames ([L0, R0, L1, R1, ...]).
     * Buffer length is rounded down to an even number of shorts if odd.
     */
    fun fillPcm16Stereo(mode: FocusSoundMode, buffer: ShortArray, volume: Float = 0.5f) {
        val safeVol = volume.coerceIn(0f, 1f).toDouble()
        val frames = buffer.size / 2
        if (mode == FocusSoundMode.OFF || safeVol <= 0.0) {
            buffer.fill(0)
            return
        }
        val scale = Short.MAX_VALUE * safeVol
        when (mode) {
            FocusSoundMode.BROWN_NOISE -> {
                for (i in 0 until frames) {
                    val whiteL = rng.nextDouble() * 2.0 - 1.0
                    val whiteR = rng.nextDouble() * 2.0 - 1.0
                    brownLeft = (brownLeft + 0.02 * whiteL) / 1.02
                    brownRight = (brownRight + 0.02 * whiteR) / 1.02
                    val sL = (brownLeft * 3.2).coerceIn(-1.0, 1.0)
                    val sR = (brownRight * 3.2).coerceIn(-1.0, 1.0)
                    buffer[i * 2] = (sL * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    buffer[i * 2 + 1] = (sR * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            FocusSoundMode.PINK_NOISE -> {
                for (i in 0 until frames) {
                    val whiteL = rng.nextDouble() * 2.0 - 1.0
                    b0L = 0.99886 * b0L + whiteL * 0.0555179
                    b1L = 0.99332 * b1L + whiteL * 0.0750759
                    b2L = 0.96900 * b2L + whiteL * 0.1538520
                    b3L = 0.86650 * b3L + whiteL * 0.3104856
                    b4L = 0.55000 * b4L + whiteL * 0.5329522
                    b5L = -0.7616 * b5L - whiteL * 0.0168980
                    val pinkL = (b0L + b1L + b2L + b3L + b4L + b5L + b6L + whiteL * 0.5362) * 0.11
                    b6L = whiteL * 0.115926

                    val whiteR = rng.nextDouble() * 2.0 - 1.0
                    b0R = 0.99886 * b0R + whiteR * 0.0555179
                    b1R = 0.99332 * b1R + whiteR * 0.0750759
                    b2R = 0.96900 * b2R + whiteR * 0.1538520
                    b3R = 0.86650 * b3R + whiteR * 0.3104856
                    b4R = 0.55000 * b4R + whiteR * 0.5329522
                    b5R = -0.7616 * b5R - whiteR * 0.0168980
                    val pinkR = (b0R + b1R + b2R + b3R + b4R + b5R + b6R + whiteR * 0.5362) * 0.11
                    b6R = whiteR * 0.115926

                    val sL = pinkL.coerceIn(-1.0, 1.0)
                    val sR = pinkR.coerceIn(-1.0, 1.0)
                    buffer[i * 2] = (sL * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    buffer[i * 2 + 1] = (sR * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            FocusSoundMode.BINAURAL_BETA_14HZ, FocusSoundMode.BINAURAL_GAMMA_40HZ -> {
                val baseHz = 200.0
                val beatHz = if (mode == FocusSoundMode.BINAURAL_BETA_14HZ) 14.0 else 40.0
                val twoPi = 2.0 * PI
                val stepL = twoPi * baseHz / sampleRate
                val stepR = twoPi * (baseHz + beatHz) / sampleRate
                val toneGain = 0.38
                for (i in 0 until frames) {
                    val sL = sin(phaseLeft) * toneGain
                    val sR = sin(phaseRight) * toneGain
                    phaseLeft += stepL
                    phaseRight += stepR
                    if (phaseLeft >= twoPi) phaseLeft -= twoPi
                    if (phaseRight >= twoPi) phaseRight -= twoPi
                    buffer[i * 2] = (sL * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    buffer[i * 2 + 1] = (sR * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            FocusSoundMode.OFF -> Unit
        }
    }
}

/**
 * Android AudioTrack wrapper that streams [FocusAudioSynthesizer] output on a background
 * coroutine without blocking the UI thread. Fails silently on headless/test devices lacking audio.
 */
class FocusAudioPlayer(private val sampleRate: Int = 44_100) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val synthesizer = FocusAudioSynthesizer(sampleRate = sampleRate)
    @Volatile private var currentMode: FocusSoundMode = FocusSoundMode.OFF
    @Volatile private var currentVolume: Float = 0.5f
    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null

    fun start(mode: FocusSoundMode, volume: Float = currentVolume) {
        currentVolume = volume.coerceIn(0f, 1f)
        if (mode == FocusSoundMode.OFF) {
            stop()
            return
        }
        if (currentMode == mode && playbackJob?.isActive == true) return
        stop()
        currentMode = mode
        playbackJob = scope.launch {
            val minBytes = runCatching {
                AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
            }.getOrDefault(0).coerceAtLeast(4096)
            val bufferSamples = (minBytes / 2).coerceAtLeast(2048).let { if (it % 2 == 0) it else it + 1 }
            val pcmBuffer = ShortArray(bufferSamples)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(bufferSamples * 2)
                    .build()
            }.getOrNull() ?: return@launch

            audioTrack = track
            try {
                synthesizer.reset()
                track.play()
                while (isActive && currentMode != FocusSoundMode.OFF) {
                    synthesizer.fillPcm16Stereo(currentMode, pcmBuffer, currentVolume)
                    track.write(pcmBuffer, 0, pcmBuffer.size, AudioTrack.WRITE_BLOCKING)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Hardware playback unavailable or detached; degrade gracefully.
            } finally {
                runCatching { track.pause() }
                runCatching { track.flush() }
                runCatching { track.release() }
                if (audioTrack === track) audioTrack = null
            }
        }
    }

    fun updateVolume(volume: Float) {
        currentVolume = volume.coerceIn(0f, 1f)
    }

    fun stop() {
        currentMode = FocusSoundMode.OFF
        playbackJob?.cancel()
        playbackJob = null
    }

    fun release() {
        stop()
        runCatching { audioTrack?.release() }
        audioTrack = null
    }
}
