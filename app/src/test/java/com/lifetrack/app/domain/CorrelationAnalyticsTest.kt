package com.lifetrack.app.domain

import com.lifetrack.app.data.ActivityEntry
import com.lifetrack.app.data.DailyReflection
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.WorkoutActivity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrelationAnalyticsTest {

    @Test
    fun `pearson and spearman handle perfect linear, inverse, ties and insufficient samples`() {
        assertNull(CorrelationAnalytics.pearsonCorrelation(listOf(1.0, 2.0, 3.0), listOf(2.0, 4.0, 6.0)))
        assertNull(CorrelationAnalytics.pearsonCorrelation(listOf(5.0, 5.0, 5.0, 5.0, 5.0), listOf(1.0, 2.0, 3.0, 4.0, 5.0)))

        val xs = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
        val ys = listOf(2.0, 4.0, 6.0, 8.0, 10.0, 12.0)
        assertEquals(1.0, CorrelationAnalytics.pearsonCorrelation(xs, ys)!!, 1e-6)
        assertEquals(1.0, CorrelationAnalytics.spearmanCorrelation(xs, ys)!!, 1e-6)

        val inv = listOf(12.0, 10.0, 8.0, 6.0, 4.0, 2.0)
        assertEquals(-1.0, CorrelationAnalytics.pearsonCorrelation(xs, inv)!!, 1e-6)

        // Average ranks with ties: [10, 20, 20, 30] -> [1.0, 2.5, 2.5, 4.0]
        assertEquals(listOf(1.0, 2.5, 2.5, 4.0), CorrelationAnalytics.averageRanks(listOf(10.0, 20.0, 20.0, 30.0)))
    }

    @Test
    fun `computeInsights discovers next-day sleep to habit completion correlation`() {
        val today = LocalDate.of(2026, 6, 20)
        val start = today.minusDays(20)
        val habit = Habit(
            id = 1L, name = "Focus", description = null, icon = "🎯", colorHex = "#10B981",
            category = "Study", startDate = start, scheduledDays = (1..7).toList(), targetCount = 1, targetUnit = "times"
        )
        val sleep = WorkoutActivity(id = 1L, name = "Sleep", icon = "😴", unit = "hrs")

        val entries = mutableListOf<ActivityEntry>()
        val logs = mutableListOf<HabitLog>()
        val reflections = mutableListOf<DailyReflection>()
        var id = 1L
        for (i in 0..14) {
            val day = start.plusDays(i.toLong())
            val goodSleep = i % 2 == 0
            entries += ActivityEntry(id, 1L, day, if (goodSleep) 8.0 else 5.0)
            // Next day habit completion matches prior night's sleep strongly
            val nextDay = day.plusDays(1)
            if (!nextDay.isAfter(today)) {
                logs += HabitLog(id, 1L, nextDay, if (goodSleep) LogStatus.COMPLETED else LogStatus.FAILED, progress = if (goodSleep) 1 else 0)
            }
            reflections += DailyReflection(day, mood = if (goodSleep) 5 else 2)
            id++
        }

        val insights = CorrelationAnalytics.computeInsights(
            habits = listOf(habit),
            logs = logs,
            pauses = emptyList(),
            reflections = reflections,
            activities = listOf(sleep),
            activityEntries = entries,
            sessions = emptyList(),
            today = today
        )

        val sleepLag = insights.firstOrNull { it.sourceName == "Sleep" && it.targetName == "Habit completion" && it.nextDayLag }
        assertNotNull("Expected next-day Sleep -> Habit completion insight, got $insights", sleepLag)
        assertTrue(sleepLag!!.pearsonR > 0.8)
        assertEquals(CorrelationStrength.STRONG, sleepLag.strength)
        assertTrue(sleepLag.summary.contains("the day after"))
    }
}
