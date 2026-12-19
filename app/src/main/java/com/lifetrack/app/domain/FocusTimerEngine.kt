package com.lifetrack.app.domain

import kotlin.math.abs

enum class FocusTimerMode(val label: String) {
    POMODORO("Pomodoro"),
    COUNTDOWN("Countdown"),
    STOPWATCH("Stopwatch")
}

enum class PomodoroPhase(val label: String) {
    FOCUS("Focus"),
    BREAK("Break")
}

/**
 * Pure state snapshot for the OLED Liquid-Glass Focus Timer.
 * Timer transitions never mutate or auto-complete any persisted Room session — the user still
 * explicitly confirms completion.
 */
data class FocusTimerState(
    val mode: FocusTimerMode = FocusTimerMode.POMODORO,
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val isRunning: Boolean = false,
    val elapsedSeconds: Int = 0,
    val targetSeconds: Int = 25 * 60,
    val focusDurationMinutes: Int = 25,
    val breakDurationMinutes: Int = 5,
    val completedPomodoros: Int = 0,
    val totalFocusSeconds: Int = 0,
    val aodMode: Boolean = false,
    val targetReached: Boolean = false
) {
    val remainingSeconds: Int
        get() = if (mode == FocusTimerMode.STOPWATCH) elapsedSeconds else (targetSeconds - elapsedSeconds).coerceAtLeast(0)

    val progressFraction: Float
        get() = when {
            mode == FocusTimerMode.STOPWATCH -> ((elapsedSeconds % 3600) / 3600f).coerceIn(0f, 1f)
            targetSeconds <= 0 -> 1f
            else -> (elapsedSeconds.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
        }
}

object FocusTimerEngine {
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 240

    fun initial(
        mode: FocusTimerMode = FocusTimerMode.POMODORO,
        targetMinutes: Int = 25,
        breakMinutes: Int = 5
    ): FocusTimerState {
        val safeFocus = targetMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        val safeBreak = breakMinutes.coerceIn(MIN_MINUTES, 60)
        return FocusTimerState(
            mode = mode,
            phase = PomodoroPhase.FOCUS,
            isRunning = false,
            elapsedSeconds = 0,
            targetSeconds = if (mode == FocusTimerMode.STOPWATCH) 0 else safeFocus * 60,
            focusDurationMinutes = safeFocus,
            breakDurationMinutes = safeBreak
        )
    }

    fun toggleRunning(state: FocusTimerState): FocusTimerState {
        if (state.mode == FocusTimerMode.COUNTDOWN && state.targetReached) {
            return state.copy(elapsedSeconds = 0, targetReached = false, isRunning = true)
        }
        return state.copy(isRunning = !state.isRunning, targetReached = false)
    }

    fun toggleAod(state: FocusTimerState): FocusTimerState = state.copy(aodMode = !state.aodMode)

    fun reset(state: FocusTimerState): FocusTimerState = state.copy(
        isRunning = false,
        elapsedSeconds = 0,
        phase = PomodoroPhase.FOCUS,
        targetSeconds = if (state.mode == FocusTimerMode.STOPWATCH) 0 else state.focusDurationMinutes * 60,
        targetReached = false
    )

    fun switchMode(
        state: FocusTimerState,
        mode: FocusTimerMode,
        targetMinutes: Int = state.focusDurationMinutes
    ): FocusTimerState = initial(
        mode = mode,
        targetMinutes = targetMinutes,
        breakMinutes = state.breakDurationMinutes
    ).copy(
        completedPomodoros = state.completedPomodoros,
        totalFocusSeconds = state.totalFocusSeconds,
        aodMode = state.aodMode
    )

    fun setDurationMinutes(state: FocusTimerState, minutes: Int): FocusTimerState {
        val safe = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES)
        return state.copy(
            isRunning = false,
            elapsedSeconds = 0,
            phase = PomodoroPhase.FOCUS,
            focusDurationMinutes = safe,
            targetSeconds = if (state.mode == FocusTimerMode.STOPWATCH) 0 else safe * 60,
            targetReached = false
        )
    }

    fun tick(state: FocusTimerState): FocusTimerState {
        if (!state.isRunning) return state
        val nextElapsed = state.elapsedSeconds + 1
        val nextFocusTotal = if (state.mode != FocusTimerMode.POMODORO || state.phase == PomodoroPhase.FOCUS) {
            state.totalFocusSeconds + 1
        } else {
            state.totalFocusSeconds
        }
        return when (state.mode) {
            FocusTimerMode.STOPWATCH -> state.copy(
                elapsedSeconds = nextElapsed,
                totalFocusSeconds = nextFocusTotal
            )
            FocusTimerMode.COUNTDOWN -> {
                if (nextElapsed >= state.targetSeconds) {
                    state.copy(
                        elapsedSeconds = state.targetSeconds,
                        totalFocusSeconds = nextFocusTotal,
                        isRunning = false,
                        targetReached = true
                    )
                } else {
                    state.copy(
                        elapsedSeconds = nextElapsed,
                        totalFocusSeconds = nextFocusTotal
                    )
                }
            }
            FocusTimerMode.POMODORO -> {
                if (nextElapsed >= state.targetSeconds) {
                    if (state.phase == PomodoroPhase.FOCUS) {
                        state.copy(
                            phase = PomodoroPhase.BREAK,
                            elapsedSeconds = 0,
                            targetSeconds = state.breakDurationMinutes * 60,
                            completedPomodoros = state.completedPomodoros + 1,
                            totalFocusSeconds = nextFocusTotal,
                            isRunning = true,
                            targetReached = false
                        )
                    } else {
                        state.copy(
                            phase = PomodoroPhase.FOCUS,
                            elapsedSeconds = 0,
                            targetSeconds = state.focusDurationMinutes * 60,
                            totalFocusSeconds = nextFocusTotal,
                            isRunning = true,
                            targetReached = false
                        )
                    }
                } else {
                    state.copy(
                        elapsedSeconds = nextElapsed,
                        totalFocusSeconds = nextFocusTotal
                    )
                }
            }
        }
    }

    fun formatClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    /**
     * Bounded Lissajous-like drift in dp ([-18f, 18f]) for OLED burn-in protection in AOD mode.
     * Moves deterministically once per minute so pixels never remain statically lit.
     */
    fun aodShiftDp(minuteIndex: Int): Pair<Float, Float> {
        val idx = abs(minuteIndex)
        val xStops = floatArrayOf(0f, 9f, 16f, 12f, 2f, -8f, -16f, -14f, -4f, 6f, 18f, -18f)
        val yStops = floatArrayOf(-12f, -16f, -4f, 10f, 16f, 12f, 2f, -10f, -18f, 6f, 14f, -6f)
        val x = xStops[idx % xStops.size].coerceIn(-18f, 18f)
        val y = yStops[(idx / 2 + idx) % yStops.size].coerceIn(-18f, 18f)
        return x to y
    }
}
