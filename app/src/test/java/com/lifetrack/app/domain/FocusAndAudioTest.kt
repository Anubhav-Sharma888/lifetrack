package com.lifetrack.app.domain

import com.lifetrack.app.audio.FocusAudioSynthesizer
import com.lifetrack.app.audio.FocusSoundMode
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusAndAudioTest {

    @Test
    fun `pomodoro cycles focus to break and counts completed rounds`() {
        var state = FocusTimerEngine.initial(FocusTimerMode.POMODORO, targetMinutes = 1, breakMinutes = 1)
        state = FocusTimerEngine.toggleRunning(state)
        repeat(59) { state = FocusTimerEngine.tick(state) }
        assertEquals(PomodoroPhase.FOCUS, state.phase)
        assertEquals(0, state.completedPomodoros)
        assertEquals(1, state.remainingSeconds)

        // 60th tick transitions into BREAK and increments completedPomodoros
        state = FocusTimerEngine.tick(state)
        assertEquals(PomodoroPhase.BREAK, state.phase)
        assertEquals(1, state.completedPomodoros)
        assertEquals(60, state.remainingSeconds)
        assertTrue(state.isRunning)

        // Next 60 ticks return to FOCUS without bumping completedPomodoros
        repeat(60) { state = FocusTimerEngine.tick(state) }
        assertEquals(PomodoroPhase.FOCUS, state.phase)
        assertEquals(1, state.completedPomodoros)
        assertEquals(60, state.totalFocusSeconds)
    }

    @Test
    fun `countdown stops and flags targetReached at zero`() {
        var state = FocusTimerEngine.initial(FocusTimerMode.COUNTDOWN, targetMinutes = 1)
        state = FocusTimerEngine.toggleRunning(state)
        repeat(60) { state = FocusTimerEngine.tick(state) }
        assertFalse(state.isRunning)
        assertTrue(state.targetReached)
        assertEquals(0, state.remainingSeconds)

        // Ticking while stopped is a no-op
        val after = FocusTimerEngine.tick(state)
        assertEquals(state, after)
    }

    @Test
    fun `stopwatch counts upward indefinitely and formats clock`() {
        var state = FocusTimerEngine.initial(FocusTimerMode.STOPWATCH)
        state = FocusTimerEngine.toggleRunning(state)
        repeat(3661) { state = FocusTimerEngine.tick(state) }
        assertEquals(3661, state.remainingSeconds)
        assertEquals("01:01:01", FocusTimerEngine.formatClock(state.remainingSeconds))
        assertEquals("04:05", FocusTimerEngine.formatClock(245))
    }

    @Test
    fun `aod pixel shift stays bounded and shifts over time`() {
        val shifts = (0..11).map { FocusTimerEngine.aodShiftDp(it) }
        shifts.forEach { (x, y) ->
            assertTrue("x out of bounds: $x", x in -18f..18f)
            assertTrue("y out of bounds: $y", y in -18f..18f)
        }
        assertNotEquals(shifts[0], shifts[1])
        assertNotEquals(shifts[1], shifts[2])
    }

    @Test
    fun `synthesizer outputs bounded non-silent stereo pcm for all active sound modes`() {
        val synth = FocusAudioSynthesizer(sampleRate = 44_100, seed = 42L)
        val buffer = ShortArray(4096)

        // OFF produces pure silence
        synth.fillPcm16Stereo(FocusSoundMode.OFF, buffer, volume = 0.8f)
        assertTrue(buffer.all { it == 0.toShort() })

        for (mode in listOf(
            FocusSoundMode.BROWN_NOISE,
            FocusSoundMode.PINK_NOISE,
            FocusSoundMode.BINAURAL_BETA_14HZ,
            FocusSoundMode.BINAURAL_GAMMA_40HZ
        )) {
            synth.reset()
            synth.fillPcm16Stereo(mode, buffer, volume = 0.6f)
            val nonZero = buffer.count { it != 0.toShort() }
            assertTrue("$mode produced too few non-zero samples", nonZero > buffer.size / 2)
            assertTrue("$mode exceeded pcm headroom", buffer.all { abs(it.toInt()) <= Short.MAX_VALUE })
        }
    }

    @Test
    fun `binaural beats generate distinct frequencies between left and right channels`() {
        val synth = FocusAudioSynthesizer(sampleRate = 44_100)
        // Generate 0.5 seconds of stereo audio (22050 frames = 44100 shorts)
        val buffer = ShortArray(44_100)
        synth.fillPcm16Stereo(FocusSoundMode.BINAURAL_GAMMA_40HZ, buffer, volume = 0.5f)

        var zeroCrossL = 0
        var zeroCrossR = 0
        for (i in 1 until buffer.size / 2) {
            if (buffer[(i - 1) * 2] < 0 && buffer[i * 2] >= 0) zeroCrossL++
            if (buffer[(i - 1) * 2 + 1] < 0 && buffer[i * 2 + 1] >= 0) zeroCrossR++
        }
        // In 0.5s: Left 200Hz ~ 100 crossings, Right 240Hz ~ 120 crossings
        assertTrue("Expected ~100 left crossings, got $zeroCrossL", zeroCrossL in 98..102)
        assertTrue("Expected ~120 right crossings, got $zeroCrossR", zeroCrossR in 118..122)
    }
}
