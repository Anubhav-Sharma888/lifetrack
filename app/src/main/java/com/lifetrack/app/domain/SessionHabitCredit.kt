package com.lifetrack.app.domain

import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.goalOn
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Preview of an explicit, opt-in habit progress credit triggered when the user completes a linked
 * Study Session. Never mutates anything itself; repositories apply the credit only after explicit
 * user confirmation.
 */
data class HabitCreditPlan(
    val habitId: Long,
    val habitName: String,
    val unit: String,
    val beforeProgress: Int,
    val delta: Int,
    val afterProgress: Int,
    val targetCount: Int,
    val willComplete: Boolean
)

object SessionHabitCredit {
    private val MINUTE_UNITS = setOf("min", "mins", "minute", "minutes", "m")
    private val HOUR_UNITS = setOf("hr", "hrs", "hour", "hours", "h")

    fun computeDelta(habit: Habit, sessionMinutes: Int): Int {
        val safeMinutes = sessionMinutes.coerceAtLeast(1)
        val unit = habit.targetUnit.trim().lowercase()
        return when {
            habit.targetCount <= 1 -> 1
            unit in MINUTE_UNITS -> safeMinutes
            unit in HOUR_UNITS -> (safeMinutes / 60.0).roundToInt().coerceAtLeast(1)
            else -> 1
        }
    }

    fun plan(
        habit: Habit,
        existingLog: HabitLog?,
        sessionMinutes: Int,
        date: LocalDate,
        pauses: List<HabitPause>
    ): HabitCreditPlan? {
        if (habit.isArchived) return null
        if (!Analytics.eligible(habit, date, pauses)) return null
        if (existingLog?.status == LogStatus.COMPLETED) return null
        val target = habit.goalOn(date).targetCount.coerceAtLeast(1)
        val before = (existingLog?.progress ?: 0).coerceIn(0, target)
        val delta = computeDelta(habit.goalOn(date), sessionMinutes)
        val after = (before + delta).coerceAtMost(target)
        return HabitCreditPlan(
            habitId = habit.id,
            habitName = habit.name,
            unit = habit.goalOn(date).targetUnit,
            beforeProgress = before,
            delta = delta,
            afterProgress = after,
            targetCount = target,
            willComplete = after >= target
        )
    }
}
