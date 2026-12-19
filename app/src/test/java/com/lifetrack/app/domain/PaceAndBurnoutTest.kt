package com.lifetrack.app.domain

import com.lifetrack.app.data.ActivityEntry
import com.lifetrack.app.data.ActivityMode
import com.lifetrack.app.data.Goal
import com.lifetrack.app.data.GoalMilestone
import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.data.GoalTask
import com.lifetrack.app.data.GoalTaskStatus
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.MilestoneStatus
import com.lifetrack.app.data.WorkoutActivity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceAndBurnoutTest {
    private val today = LocalDate.of(2026, 6, 10)

    private fun makeGoal(targetDate: LocalDate?): Goal = Goal(
        id = 1L,
        uuid = "00000000-0000-4000-8000-000000000001",
        title = "Finals Prep",
        targetDate = targetDate
    )

    private fun makeTask(id: Long, status: GoalTaskStatus, estimatedMinutes: Int? = 60, plannedDate: LocalDate? = null): GoalTask = GoalTask(
        id = id,
        uuid = "00000000-0000-4000-8000-%012d".format(id),
        goalId = 1L,
        title = "Task $id",
        status = status.name,
        estimatedMinutes = estimatedMinutes,
        plannedDate = plannedDate
    )

    @Test
    fun `goal pace adjusts dynamically with buffer and skipped tasks`() {
        val goal = makeGoal(targetDate = today.plusDays(9)) // 10 inclusive days
        val tasks = listOf(
            makeTask(1, GoalTaskStatus.COMPLETED, 60),
            makeTask(2, GoalTaskStatus.NOT_STARTED, 60),
            makeTask(3, GoalTaskStatus.NOT_STARTED, 60),
            makeTask(4, GoalTaskStatus.SKIPPED, 60)
        )
        val report = PaceCalculator.forGoal(goal, tasks, today, bufferDays = 0)
        assertEquals(3, report.remainingTasks) // skipped still counts as remaining uncompleted work
        assertEquals(10L, report.effectiveDaysRemaining)
        assertEquals(0.3, report.requiredTasksPerDay!!, 0.01)

        // With 3-day early buffer -> 7 effective days
        val buffered = PaceCalculator.forGoal(goal, tasks, today, bufferDays = 3)
        assertEquals(7L, buffered.effectiveDaysRemaining)
        assertEquals(3.0 / 7.0, buffered.requiredTasksPerDay!!, 0.01)
        assertTrue(buffered.headline.contains("3 days early"))
    }

    @Test
    fun `directional activity pace calculates required reading pages per day`() {
        val book = WorkoutActivity(
            id = 1L,
            name = "Deep Work Book",
            icon = "📖",
            unit = "pages",
            trackingMode = ActivityMode.INCREASING.name,
            startingValue = 0.0,
            target = 200.0
        )
        val entries = listOf(
            ActivityEntry(1L, 1L, today.minusDays(5), 50.0),
            ActivityEntry(2L, 1L, today, 100.0)
        )
        // 100 pages remaining, target in 10 days (11 inclusive) with 3-day buffer = 8 days -> 12.5 pages/day
        val report = PaceCalculator.forDirectionalActivity(book, entries, today.plusDays(10), today, bufferDays = 3)
        assertEquals(100.0, report.remainingUnits!!, 0.01)
        assertEquals(12.5, report.requiredUnitsPerDay!!, 0.01)
        assertEquals(10.0, report.recentDailyVelocity!!, 0.01)
        assertEquals(PaceStatus.ACCELERATE, report.status)
        assertTrue(report.headline.contains("12.5 pages/day"))
        assertTrue(report.headline.contains("3 days before target date"))
    }

    @Test
    fun `burnout detector flags overcommitted week and nominates overflow planned sessions`() {
        val zone = ZoneId.of("UTC")
        // Prior 4 weeks: 4 completed 60-min sessions -> 60 min/week avg capacity
        val historical = (1..4).map { wk ->
            val startDay = today.minusDays((wk * 7).toLong())
            GoalSession(
                id = wk.toLong(),
                uuid = "11111111-1111-4111-8111-%012d".format(wk),
                title = "Hist $wk",
                plannedStartDate = startDay,
                plannedStartTime = LocalTime.of(9, 0),
                plannedEndDate = startDay,
                plannedEndTime = LocalTime.of(10, 0),
                timezoneId = zone.id,
                reportedMinutes = 60,
                status = GoalSessionStatus.COMPLETED.name
            )
        }
        // Upcoming week: 3 planned 60-min sessions = 180 min vs 60 min/wk avg (300%)
        val upcoming = (1..3).map { i ->
            val d = today.plusDays(i.toLong())
            GoalSession(
                id = (10 + i).toLong(),
                uuid = "22222222-2222-4222-8222-%012d".format(i),
                title = "Up $i",
                plannedStartDate = d,
                plannedStartTime = LocalTime.of(14, 0),
                plannedEndDate = d,
                plannedEndTime = LocalTime.of(15, 0),
                timezoneId = zone.id,
                status = GoalSessionStatus.PLANNED.name
            )
        }
        val report = BurnoutDetector.assessWeek(historical + upcoming, emptyList(), emptyList(), today, zone)
        assertEquals(WorkloadRisk.OVERCOMMITTED, report.risk)
        assertEquals(60, report.rollingWeeklyCapacityMinutes)
        assertEquals(180, report.scheduledWeekMinutes)
        assertEquals(300, report.loadRatioPercent)
        assertEquals(2, report.overflowSessionUuids.size)
    }

    @Test
    fun `burnout detector reports insufficient history when no prior execution exists`() {
        val report = BurnoutDetector.assessWeek(emptyList(), emptyList(), listOf(
            GoalMilestone(1L, "33333333-3333-4333-8333-000000000001", 1L, title = "M1", targetDate = today.plusDays(2), status = MilestoneStatus.PENDING.name)
        ), today)
        assertEquals(WorkloadRisk.INSUFFICIENT_HISTORY, report.risk)
        assertNull(report.loadRatioPercent)
    }

    @Test
    fun `session habit auto credit credits minutes for quantitative habits and skips completed or paused`() {
        val coding = Habit(
            id = 5L,
            name = "Deep Coding",
            description = null,
            icon = "💻",
            colorHex = "#10B981",
            category = "Study",
            startDate = today.minusDays(10),
            scheduledDays = (1..7).toList(),
            targetCount = 60,
            targetUnit = "mins"
        )
        val partial = HabitLog(1L, 5L, today, LogStatus.IN_PROGRESS, progress = 20)
        val plan = SessionHabitCredit.plan(coding, partial, sessionMinutes = 45, date = today, pauses = emptyList())
        assertNotNull(plan)
        assertEquals(45, plan!!.delta)
        assertEquals(60, plan.afterProgress)
        assertTrue(plan.willComplete)

        // Already completed -> null
        val done = HabitLog(2L, 5L, today, LogStatus.COMPLETED, progress = 60)
        assertNull(SessionHabitCredit.plan(coding, done, sessionMinutes = 30, date = today, pauses = emptyList()))

        // Paused -> null
        val pause = HabitPause(1L, 5L, startDate = today, endDate = null)
        assertNull(SessionHabitCredit.plan(coding, null, sessionMinutes = 30, date = today, pauses = listOf(pause)))
    }
}
