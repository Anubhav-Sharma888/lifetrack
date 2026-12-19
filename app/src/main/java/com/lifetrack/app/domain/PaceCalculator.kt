package com.lifetrack.app.domain

import com.lifetrack.app.data.ActivityEntry
import com.lifetrack.app.data.ActivityMode
import com.lifetrack.app.data.Goal
import com.lifetrack.app.data.GoalStatus
import com.lifetrack.app.data.GoalTask
import com.lifetrack.app.data.GoalTaskStatus
import com.lifetrack.app.data.WorkoutActivity
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

enum class PaceStatus { COMPLETED, ON_TRACK, ACCELERATE, OVERDUE, NO_DEADLINE }

data class GoalPaceReport(
    val status: PaceStatus,
    val remainingTasks: Int,
    val remainingEstimatedMinutes: Int,
    val daysRemaining: Long?,
    val effectiveDaysRemaining: Long?,
    val bufferDays: Int,
    val requiredTasksPerDay: Double?,
    val requiredMinutesPerDay: Double?,
    val headline: String
)

data class ActivityPaceReport(
    val status: PaceStatus,
    val remainingUnits: Double?,
    val daysRemaining: Long?,
    val effectiveDaysRemaining: Long?,
    val bufferDays: Int,
    val requiredUnitsPerDay: Double?,
    val recentDailyVelocity: Double?,
    val projectedFinishDate: LocalDate?,
    val headline: String
)

/**
 * Pure, deterministic velocity calculator for exam/goal deadlines and directional activities
 * (e.g., book pages, syllabus units, target weight). Dynamically adjusts as days pass or items
 * are skipped/missed — zero stored state, zero automatic completion writes.
 */
object PaceCalculator {

    fun forGoal(
        goal: Goal,
        tasks: List<GoalTask>,
        today: LocalDate,
        bufferDays: Int = 0
    ): GoalPaceReport {
        val safeBuffer = bufferDays.coerceAtLeast(0)
        val openTasks = tasks.filter {
            GoalTaskStatus.fromStored(it.status) != GoalTaskStatus.COMPLETED
        }
        val remainingTasks = openTasks.size
        val remainingMinutes = openTasks.sumOf { (it.estimatedMinutes ?: 0).coerceAtLeast(0) }
        val target = goal.targetDate
        val daysRemaining = target?.let { ChronoUnit.DAYS.between(today, it) }

        if (GoalStatus.fromStored(goal.status) == GoalStatus.COMPLETED || (tasks.isNotEmpty() && remainingTasks == 0)) {
            return GoalPaceReport(
                status = PaceStatus.COMPLETED,
                remainingTasks = 0,
                remainingEstimatedMinutes = 0,
                daysRemaining = daysRemaining,
                effectiveDaysRemaining = daysRemaining?.let { (it - safeBuffer).coerceAtLeast(0) },
                bufferDays = safeBuffer,
                requiredTasksPerDay = 0.0,
                requiredMinutesPerDay = 0.0,
                headline = "All planned tasks cleared."
            )
        }

        if (target == null || daysRemaining == null) {
            return GoalPaceReport(
                status = PaceStatus.NO_DEADLINE,
                remainingTasks = remainingTasks,
                remainingEstimatedMinutes = remainingMinutes,
                daysRemaining = null,
                effectiveDaysRemaining = null,
                bufferDays = safeBuffer,
                requiredTasksPerDay = null,
                requiredMinutesPerDay = null,
                headline = "$remainingTasks open task${if (remainingTasks == 1) "" else "s"} · set a target date for daily pace."
            )
        }

        if (daysRemaining < 0) {
            return GoalPaceReport(
                status = PaceStatus.OVERDUE,
                remainingTasks = remainingTasks,
                remainingEstimatedMinutes = remainingMinutes,
                daysRemaining = daysRemaining,
                effectiveDaysRemaining = 0,
                bufferDays = safeBuffer,
                requiredTasksPerDay = remainingTasks.toDouble(),
                requiredMinutesPerDay = remainingMinutes.toDouble(),
                headline = "${abs(daysRemaining)}d overdue · $remainingTasks task${if (remainingTasks == 1) "" else "s"} left."
            )
        }

        // Inclusive of today: target == today means 1 working day left.
        val rawEffective = daysRemaining + 1 - safeBuffer
        val effectiveDays = rawEffective.coerceAtLeast(1)
        val tasksPerDay = remainingTasks.toDouble() / effectiveDays.toDouble()
        val minutesPerDay = remainingMinutes.toDouble() / effectiveDays.toDouble()
        val bufferSuffix = if (safeBuffer > 0 && rawEffective >= 1) {
            " to finish $safeBuffer day${if (safeBuffer == 1) "" else "s"} early"
        } else if (safeBuffer > 0) {
            " (buffer exhausted)"
        } else ""
        val status = when {
            tasksPerDay > 2.0 || minutesPerDay > 120.0 -> PaceStatus.ACCELERATE
            else -> PaceStatus.ON_TRACK
        }
        val minPart = if (remainingMinutes > 0) " (~${formatOneDecimal(minutesPerDay)} min/day)" else ""
        val headline = "Complete ${formatOneDecimal(tasksPerDay)} tasks/day$minPart$bufferSuffix."

        return GoalPaceReport(
            status = status,
            remainingTasks = remainingTasks,
            remainingEstimatedMinutes = remainingMinutes,
            daysRemaining = daysRemaining,
            effectiveDaysRemaining = effectiveDays,
            bufferDays = safeBuffer,
            requiredTasksPerDay = tasksPerDay,
            requiredMinutesPerDay = minutesPerDay,
            headline = headline
        )
    }

    fun forDirectionalActivity(
        activity: WorkoutActivity,
        entries: List<ActivityEntry>,
        targetDate: LocalDate?,
        today: LocalDate,
        bufferDays: Int = 0
    ): ActivityPaceReport {
        val safeBuffer = bufferDays.coerceAtLeast(0)
        val mode = ProgressTracking.mode(activity)
        val target = activity.target
        val current = ProgressTracking.current(activity, entries)
        val daysRemaining = targetDate?.let { ChronoUnit.DAYS.between(today, it) }

        if (target == null || current == null || (mode != ActivityMode.INCREASING && mode != ActivityMode.DECREASING)) {
            return ActivityPaceReport(
                status = PaceStatus.NO_DEADLINE,
                remainingUnits = null,
                daysRemaining = daysRemaining,
                effectiveDaysRemaining = null,
                bufferDays = safeBuffer,
                requiredUnitsPerDay = null,
                recentDailyVelocity = null,
                projectedFinishDate = null,
                headline = "Add a target and log entries to calculate daily velocity."
            )
        }

        val remaining = if (mode == ActivityMode.INCREASING) {
            (target - current).coerceAtLeast(0.0)
        } else {
            (current - target).coerceAtLeast(0.0)
        }

        val recentVelocity = computeRecentVelocity(mode, entries, today)
        val projectedFinish = if (recentVelocity != null && recentVelocity > 0.0 && remaining > 0.0) {
            today.plusDays(ceil(remaining / recentVelocity).toLong())
        } else null

        if (remaining <= 0.0) {
            return ActivityPaceReport(
                status = PaceStatus.COMPLETED,
                remainingUnits = 0.0,
                daysRemaining = daysRemaining,
                effectiveDaysRemaining = daysRemaining?.let { (it - safeBuffer).coerceAtLeast(0) },
                bufferDays = safeBuffer,
                requiredUnitsPerDay = 0.0,
                recentDailyVelocity = recentVelocity,
                projectedFinishDate = today,
                headline = "Target reached (${formatOneDecimal(current)} ${activity.unit})."
            )
        }

        if (targetDate == null || daysRemaining == null) {
            val proj = projectedFinish?.let { " · projected $it" } ?: ""
            return ActivityPaceReport(
                status = PaceStatus.NO_DEADLINE,
                remainingUnits = remaining,
                daysRemaining = null,
                effectiveDaysRemaining = null,
                bufferDays = safeBuffer,
                requiredUnitsPerDay = null,
                recentDailyVelocity = recentVelocity,
                projectedFinishDate = projectedFinish,
                headline = "${formatOneDecimal(remaining)} ${activity.unit} left$proj."
            )
        }

        if (daysRemaining < 0) {
            return ActivityPaceReport(
                status = PaceStatus.OVERDUE,
                remainingUnits = remaining,
                daysRemaining = daysRemaining,
                effectiveDaysRemaining = 0,
                bufferDays = safeBuffer,
                requiredUnitsPerDay = remaining,
                recentDailyVelocity = recentVelocity,
                projectedFinishDate = projectedFinish,
                headline = "${abs(daysRemaining)}d overdue · ${formatOneDecimal(remaining)} ${activity.unit} remaining."
            )
        }

        val rawEffective = daysRemaining + 1 - safeBuffer
        val effectiveDays = rawEffective.coerceAtLeast(1)
        val requiredPerDay = remaining / effectiveDays.toDouble()
        val verb = if (mode == ActivityMode.INCREASING) "Gain" else "Reduce"
        val bufferSuffix = if (safeBuffer > 0 && rawEffective >= 1) {
            " to finish $safeBuffer day${if (safeBuffer == 1) "" else "s"} before target date"
        } else if (safeBuffer > 0) {
            " (buffer exhausted)"
        } else ""
        val status = when {
            recentVelocity == null -> PaceStatus.ON_TRACK
            recentVelocity + 0.001 >= requiredPerDay -> PaceStatus.ON_TRACK
            else -> PaceStatus.ACCELERATE
        }
        val headline = "$verb ${formatOneDecimal(requiredPerDay)} ${activity.unit}/day$bufferSuffix."

        return ActivityPaceReport(
            status = status,
            remainingUnits = remaining,
            daysRemaining = daysRemaining,
            effectiveDaysRemaining = effectiveDays,
            bufferDays = safeBuffer,
            requiredUnitsPerDay = requiredPerDay,
            recentDailyVelocity = recentVelocity,
            projectedFinishDate = projectedFinish,
            headline = headline
        )
    }

    private fun computeRecentVelocity(
        mode: ActivityMode,
        entries: List<ActivityEntry>,
        today: LocalDate
    ): Double? {
        val window = entries.filter { it.date >= today.minusDays(13) && it.date <= today }.sortedBy { it.date }
        val pool = if (window.size >= 2) window else entries.filter { it.date <= today }.sortedBy { it.date }
        if (pool.size < 2) return null
        val first = pool.first()
        val last = pool.last()
        val days = ChronoUnit.DAYS.between(first.date, last.date)
        if (days <= 0) return null
        val delta = if (mode == ActivityMode.INCREASING) last.quantity - first.quantity else first.quantity - last.quantity
        return if (delta > 0.0) delta / days.toDouble() else null
    }

    private fun formatOneDecimal(value: Double): String {
        val rounded = String.format(Locale.US, "%.1f", value)
        return rounded.removeSuffix(".0")
    }
}
