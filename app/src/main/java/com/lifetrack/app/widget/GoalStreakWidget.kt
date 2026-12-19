package com.lifetrack.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.lifetrack.app.MainActivity
import com.lifetrack.app.data.Goal
import com.lifetrack.app.data.GoalStatus
import com.lifetrack.app.data.GoalTask
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.domain.Analytics
import com.lifetrack.app.domain.PaceCalculator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first

data class GoalStreakWidgetSummary(
    val goalTitle: String?,
    val daysLeftText: String,
    val paceLine: String,
    val bestStreakDays: Int,
    val heatLevels7d: List<Int>
)

internal fun buildGoalStreakSummary(
    habits: List<Habit>,
    logs: List<HabitLog>,
    pauses: List<HabitPause>,
    goals: List<Goal>,
    tasks: List<GoalTask>,
    today: LocalDate
): GoalStreakWidgetSummary {
    val activeHabits = habits.filterNot { it.isArchived }
    val bestStreak = activeHabits.maxOfOrNull {
        Analytics.currentStreak(it, logs, today, pauses)
    } ?: 0

    // 7-day heatmap buckets (0 = none/rest, 1..4 = intensity quartile)
    val levels = (6 downTo 0).map { offset ->
        val day = today.minusDays(offset.toLong())
        val due = activeHabits.filter { Analytics.dueOn(it, day, pauses) }
        if (due.isEmpty()) 0 else {
            val dayLogs = logs.filter { it.date == day }.associateBy { it.habitId }
            val completed = due.count { dayLogs[it.id]?.status == LogStatus.COMPLETED }
            val ratio = completed.toDouble() / due.size.toDouble()
            when {
                ratio <= 0.0 -> 0
                ratio < 0.34 -> 1
                ratio < 0.67 -> 2
                ratio < 1.0 -> 3
                else -> 4
            }
        }
    }

    val nextGoal = goals
        .filter { !it.isArchived && GoalStatus.fromStored(it.status) != GoalStatus.COMPLETED && GoalStatus.fromStored(it.status) != GoalStatus.CANCELLED }
        .sortedWith(compareBy<Goal> { it.targetDate == null }.thenBy { it.targetDate })
        .firstOrNull()

    return if (nextGoal == null) {
        GoalStreakWidgetSummary(
            goalTitle = null,
            daysLeftText = "No active deadline",
            paceLine = "Open Goals to track a countdown",
            bestStreakDays = bestStreak,
            heatLevels7d = levels
        )
    } else {
        val goalTasks = tasks.filter { it.goalId == nextGoal.id }
        val pace = PaceCalculator.forGoal(nextGoal, goalTasks, today)
        val daysText = nextGoal.targetDate?.let { target ->
            val diff = ChronoUnit.DAYS.between(today, target)
            when {
                diff < 0 -> "${kotlin.math.abs(diff)}d overdue"
                diff == 0L -> "Due today"
                else -> "${diff}d left"
            }
        } ?: "Flexible date"
        GoalStreakWidgetSummary(
            goalTitle = nextGoal.title,
            daysLeftText = daysText,
            paceLine = pace.headline,
            bestStreakDays = bestStreak,
            heatLevels7d = levels
        )
    }
}

/**
 * Second Glance widget: OLED dark glass card displaying the nearest active goal countdown,
 * daily velocity headline, best habit streak, and a 7-day heatmap bar. Reads zero records
 * while App Lock is enabled.
 */
class GoalStreakWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now()
        val habitRepo = backgroundRepository(context)
        if (habitRepo.settings.first().appLockEnabled) {
            provideContent {
                LockedGoalStreakContent()
            }
            return
        }
        val snapshot = habitRepo.readSnapshot()
        val goalRepo = backgroundGoalRepository(context)
        val goals = goalRepo.goalsSnapshot()
        val tasks = goalRepo.tasksSnapshot()
        val summary = buildGoalStreakSummary(snapshot.habits, snapshot.logs, snapshot.pauses, goals, tasks, today)
        provideContent {
            GoalStreakContent(summary)
        }
    }
}

private val WidgetBg = Color(0xFF0A0F18)
private val WidgetEmerald = Color(0xFF34D399)
private val WidgetSapphire = Color(0xFF60A5FA)
private val WidgetGold = Color(0xFFFBBF24)
private val WidgetText = Color(0xFFF8FAFC)
private val WidgetMuted = Color(0xFF94A3B8)

@Composable
private fun LockedGoalStreakContent() {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(WidgetBg))
            .cornerRadius(20.dp)
            .padding(16.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "LifeTrack Vault",
            style = TextStyle(color = ColorProvider(WidgetText), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            "Locked · Tap to unlock goal countdown & streaks",
            style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 12.sp)
        )
    }
}

@Composable
private fun GoalStreakContent(summary: GoalStreakWidgetSummary) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(WidgetBg))
            .cornerRadius(20.dp)
            .padding(16.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "GOAL & STREAK",
                style = TextStyle(color = ColorProvider(WidgetSapphire), fontSize = 11.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                "🔥 ${summary.bestStreakDays}d",
                style = TextStyle(color = ColorProvider(WidgetGold), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        Text(
            summary.goalTitle ?: "Ready for a goal",
            maxLines = 1,
            style = TextStyle(color = ColorProvider(WidgetText), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        )
        Text(
            summary.daysLeftText,
            style = TextStyle(color = ColorProvider(WidgetEmerald), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            summary.paceLine,
            maxLines = 2,
            style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 11.sp)
        )
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            summary.heatLevels7d.forEachIndexed { index, level ->
                val color = when (level) {
                    1 -> Color(0xFF064E3B)
                    2 -> Color(0xFF047857)
                    3 -> Color(0xFF10B981)
                    4 -> Color(0xFF34D399)
                    else -> Color(0xFF1E293B)
                }
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(10.dp)
                        .cornerRadius(4.dp)
                        .background(ColorProvider(color))
                ) {}
                if (index < summary.heatLevels7d.lastIndex) {
                    Spacer(GlanceModifier.width(4.dp))
                }
            }
        }
    }
}

class GoalStreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoalStreakWidget()
}
