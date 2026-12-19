package com.lifetrack.app.domain

import com.lifetrack.app.data.GoalMilestone
import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.data.GoalTask
import com.lifetrack.app.data.GoalTaskStatus
import com.lifetrack.app.data.MilestoneStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class WorkloadRisk { HEALTHY, STRETCHED, OVERCOMMITTED, INSUFFICIENT_HISTORY }

data class BurnoutReport(
    val risk: WorkloadRisk,
    val rollingWeeklyCapacityMinutes: Int,
    val scheduledWeekMinutes: Int,
    val upcomingMilestonesCount: Int,
    val loadRatioPercent: Int?,
    val overflowSessionUuids: List<String>,
    val summary: String
)

/**
 * Pure overcommitment detector: compares the upcoming 7-day planned session + task + milestone
 * load against the user's rolling 4-week actual execution capacity. Never modifies schedules —
 * it only nominates overflow planned sessions for an optional one-tap +7d non-destructive shift.
 */
object BurnoutDetector {

    fun assessWeek(
        sessions: List<GoalSession>,
        tasks: List<GoalTask>,
        milestones: List<GoalMilestone>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BurnoutReport {
        val historyStart = today.minusDays(28)
        val historyEnd = today.minusDays(1)
        val weekEnd = today.plusDays(6)

        val actualSessionMinutesLast4Weeks = sessions
            .filter {
                val st = GoalSessionStatus.fromStored(it.status)
                st != GoalSessionStatus.CANCELED && st != GoalSessionStatus.SKIPPED &&
                    it.plannedStartDate in historyStart..historyEnd
            }
            .sumOf { GoalSessionAnalytics.actualMinutes(it) }

        val completedTaskMinutesLast4Weeks = tasks
            .filter { task ->
                GoalTaskStatus.fromStored(task.status) == GoalTaskStatus.COMPLETED &&
                    task.completedAt != null &&
                    Instant.ofEpochMilli(task.completedAt).atZone(zoneId).toLocalDate() in historyStart..historyEnd
            }
            .sumOf { (it.estimatedMinutes ?: 0).coerceAtLeast(0) }

        val total4WeekActual = actualSessionMinutesLast4Weeks + completedTaskMinutesLast4Weeks
        val rollingCapacity = (total4WeekActual / 4.0).roundToInt()

        val upcomingPlannedSessions = sessions
            .filter {
                GoalSessionStatus.fromStored(it.status) == GoalSessionStatus.PLANNED &&
                    it.plannedStartDate in today..weekEnd
            }
            .sortedWith(compareBy({ it.plannedStartDate }, { it.plannedStartTime }))

        val upcomingTaskMinutes = tasks
            .filter { task ->
                val st = GoalTaskStatus.fromStored(task.status)
                st != GoalTaskStatus.COMPLETED && st != GoalTaskStatus.SKIPPED &&
                    ((task.plannedDate != null && task.plannedDate in today..weekEnd) ||
                        (task.deadline != null && task.deadline in today..weekEnd))
            }
            .sumOf { (it.estimatedMinutes ?: 0).coerceAtLeast(0) }

        val upcomingMilestones = milestones.count { milestone ->
            MilestoneStatus.fromStored(milestone.status) == MilestoneStatus.PENDING &&
                milestone.targetDate != null &&
                milestone.targetDate in today..weekEnd
        }

        val scheduledSessionMinutes = upcomingPlannedSessions.sumOf { GoalSessionAnalytics.plannedMinutes(it) }
        val totalScheduledMinutes = scheduledSessionMinutes + upcomingTaskMinutes

        if (rollingCapacity <= 0) {
            val extremeLoad = totalScheduledMinutes > 1_800 || upcomingMilestones >= 4
            val overflow = if (extremeLoad) {
                pickOverflowSessions(upcomingPlannedSessions, capacityMinutes = 1_200, baseTaskMinutes = upcomingTaskMinutes)
            } else {
                emptyList()
            }
            return BurnoutReport(
                risk = if (extremeLoad) WorkloadRisk.OVERCOMMITTED else WorkloadRisk.INSUFFICIENT_HISTORY,
                rollingWeeklyCapacityMinutes = 0,
                scheduledWeekMinutes = totalScheduledMinutes,
                upcomingMilestonesCount = upcomingMilestones,
                loadRatioPercent = null,
                overflowSessionUuids = overflow,
                summary = if (extremeLoad) {
                    "Heavy week ahead (${formatHours(totalScheduledMinutes)} scheduled, $upcomingMilestones milestone${if (upcomingMilestones == 1) "" else "s"})."
                } else {
                    "Build 4 weeks of history for personalized capacity alerts."
                }
            )
        }

        val ratioPercent = ((totalScheduledMinutes * 100.0) / rollingCapacity.toDouble()).roundToInt()
        val risk = when {
            ratioPercent > 135 || (upcomingMilestones >= 3 && ratioPercent > 100) -> WorkloadRisk.OVERCOMMITTED
            ratioPercent > 115 -> WorkloadRisk.STRETCHED
            else -> WorkloadRisk.HEALTHY
        }

        val overflow = if (risk == WorkloadRisk.STRETCHED || risk == WorkloadRisk.OVERCOMMITTED) {
            pickOverflowSessions(upcomingPlannedSessions, rollingCapacity, upcomingTaskMinutes)
        } else {
            emptyList()
        }

        val summary = when (risk) {
            WorkloadRisk.OVERCOMMITTED ->
                "Overcommitted: ${formatHours(totalScheduledMinutes)} scheduled vs ${formatHours(rollingCapacity)}/wk avg ($ratioPercent%, $upcomingMilestones milestone${if (upcomingMilestones == 1) "" else "s"})."
            WorkloadRisk.STRETCHED ->
                "Stretched week: ${formatHours(totalScheduledMinutes)} scheduled vs ${formatHours(rollingCapacity)}/wk avg ($ratioPercent%)."
            WorkloadRisk.HEALTHY ->
                "Sustainable load: ${formatHours(totalScheduledMinutes)} vs ${formatHours(rollingCapacity)}/wk avg ($ratioPercent%)."
            WorkloadRisk.INSUFFICIENT_HISTORY ->
                "Build 4 weeks of history for personalized capacity alerts."
        }

        return BurnoutReport(
            risk = risk,
            rollingWeeklyCapacityMinutes = rollingCapacity,
            scheduledWeekMinutes = totalScheduledMinutes,
            upcomingMilestonesCount = upcomingMilestones,
            loadRatioPercent = ratioPercent,
            overflowSessionUuids = overflow,
            summary = summary
        )
    }

    private fun pickOverflowSessions(
        upcomingPlanned: List<GoalSession>,
        capacityMinutes: Int,
        baseTaskMinutes: Int
    ): List<String> {
        var running = baseTaskMinutes
        val overflow = mutableListOf<String>()
        for (session in upcomingPlanned) {
            val mins = GoalSessionAnalytics.plannedMinutes(session)
            if (running + mins > capacityMinutes && upcomingPlanned.size > overflow.size) {
                overflow += session.uuid
            } else {
                running += mins
            }
        }
        return overflow
    }

    private fun formatHours(minutes: Int): String {
        if (minutes < 60) return "${minutes}m"
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0) "${h}h" else "${h}h ${m}m"
    }
}
