package com.lifetrack.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifetrack.app.data.ActivityMode
import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.domain.Achievements
import com.lifetrack.app.domain.Analytics
import com.lifetrack.app.domain.CorrelationAnalytics
import com.lifetrack.app.domain.GoalSessionAnalytics
import com.lifetrack.app.domain.ProgressTracking
import com.lifetrack.app.ui.components.GlassPillBadge
import com.lifetrack.app.ui.components.GlowingProgressRing
import com.lifetrack.app.ui.components.HeatmapWidget
import com.lifetrack.app.ui.components.LiquidGlassCanvas
import com.lifetrack.app.ui.components.LiquidGlassCard
import com.lifetrack.app.ui.components.analyticsAmbientOrbs
import com.lifetrack.app.ui.components.moodEmoji
import com.lifetrack.app.ui.components.moodLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(habits: List<Habit>, logs: List<HabitLog>, today: LocalDate, pauses: List<HabitPause> = emptyList(),
                    activities: List<com.lifetrack.app.data.WorkoutActivity> = emptyList(),
                    activityEntries: List<com.lifetrack.app.data.ActivityEntry> = emptyList(),
                    streakProtections: List<com.lifetrack.app.data.StreakProtection> = emptyList(),
                    reflections: List<com.lifetrack.app.data.DailyReflection> = emptyList(),
                    achievements: List<com.lifetrack.app.domain.Achievements.Progress> = emptyList(),
                    onAchievements: () -> Unit = {},
                    sessions: List<GoalSession> = emptyList(),
                    onTogglePrivacyMask: (() -> Unit)? = null) {
    val context = LocalContext.current
    val active = habits.filterNot { it.isArchived }
    val first = habits.minOfOrNull { it.startDate } ?: today
    val allTime = remember(habits, logs, today, pauses) { Analytics.rate(habits, logs, first, today, pauses) }
    val leaderboard = remember(habits, logs, today, pauses, streakProtections) {
        active.map { it to Analytics.currentStreak(it, logs, today, pauses, streakProtections) }.filter { it.second > 0 }.sortedByDescending { it.second }
    }
    val correlations = remember(habits, logs, pauses, reflections, activities, activityEntries, sessions, today) {
        CorrelationAnalytics.computeInsights(habits, logs, pauses, reflections, activities, activityEntries, sessions, today)
    }
    val earned = achievements.count { it.achieved }
    val total = if (achievements.isEmpty()) Achievements.catalogue.size else achievements.size
    val almanac = almanacColors()
    LiquidGlassCanvas(orbs = analyticsAmbientOrbs()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("YOU VS. YOU · TELEMETRY", style = AlmanacType.labelCaps, color = almanac.amethyst)
                Text("Analytics", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                Text("You are your only competition.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onTogglePrivacyMask != null) {
                PrivacyMaskToggleButton(masked = LocalPrivacyMaskEnabled.current, onToggle = onTogglePrivacyMask)
            }
            IconButton(
                onClick = {
                    val last28 = today.minusDays(27)
                    val heat = (27 downTo 0).map { offset ->
                        val day = today.minusDays(offset.toLong())
                        val due = active.filter { Analytics.dueOn(it, day, pauses) }
                        if (due.isEmpty()) 0 else {
                            val dayLogs = logs.filter { it.date == day }.associateBy { it.habitId }
                            val done = due.count { dayLogs[it.id]?.status == LogStatus.COMPLETED }
                            val ratio = done.toDouble() / due.size.toDouble()
                            when {
                                ratio <= 0.0 -> 0
                                ratio < 0.34 -> 1
                                ratio < 0.67 -> 2
                                ratio < 1.0 -> 3
                                else -> 4
                            }
                        }
                    }
                    val studyMins = sessions.filter { it.plannedStartDate in last28..today }
                        .sumOf { GoalSessionAnalytics.actualMinutes(it) }
                    val studyLabel = if (studyMins >= 60) "${studyMins / 60}h ${studyMins % 60}m" else "${studyMins}m"
                    val bitmap = ShareCardExporter.renderWrappedCard(
                        title = "Personal Progress",
                        periodLabel = "Trailing 28 days · through $today",
                        completionPercent = if (allTime.opportunities == 0L) null else allTime.percent,
                        bestStreakDays = leaderboard.firstOrNull()?.second ?: 0,
                        studyHoursLabel = studyLabel,
                        milestonesEarnedLabel = "$earned / $total",
                        heatmapLevels28d = heat
                    )
                    ShareCardExporter.shareBitmap(context, bitmap, "lifetrack_wrapped_$today", "Share LifeTrack Wrapped")
                }
            ) {
                Icon(Icons.Outlined.Share, contentDescription = "Share progress card", tint = almanac.emerald)
            }
        }
        // The achievements flow emits after first collection; falling back to the static
        // catalogue size keeps the summary truthful ("0 / 13") during that first frame
        // instead of flashing "of 0" — same pattern as AchievementsScreen. Rendered
        // unconditionally so the row never appears and disappears.
        val percent = if (total == 0) "—" else "${(earned * 100.0 / total).roundToInt()}%"
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MetricCard("Milestones", "$earned / $total", Modifier.weight(1f))
            MetricCard("Earned", percent, Modifier.weight(1f))
            TextButton(onClick = onAchievements, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("View all")
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard("Active habits", active.size.toString(), Modifier.weight(1f))
            MetricCard("All-time rate", if (allTime.opportunities == 0L) "—" else "${allTime.percent}%", Modifier.weight(1f))
        }
        AnalyticsPanel {
            Text("A little, often", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(18.dp))
            val periods = remember(habits, logs, today, pauses) {
                listOf(
                    "Today" to Analytics.rate(habits, logs, today, today, pauses),
                    "This week" to Analytics.rate(habits, logs, Analytics.weekStart(today), today, pauses),
                    "This month" to Analytics.rate(habits, logs, today.withDayOfMonth(1), today, pauses)
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 260.dp || LocalDensity.current.fontScale > 1.4f) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        periods.forEach { (label, rate) -> ProgressRing(label, rate) }
                    }
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    periods.forEach { (label, rate) -> ProgressRing(label, rate) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Rates exclude skips, paused dates and unscheduled weekdays. Weekly \"X times per week\" habits are measured per week, not per day, so they stay out of daily rates and the heatmap. Future days never count.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ComparisonCard(habits, logs, today, pauses)
        if (correlations.isNotEmpty()) AnalyticsPanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = almanac.amethyst)
                Text("On-device correlations", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Computed locally with Pearson r & Spearman ρ over the last 90 days. Observational only — correlation does not prove causation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                correlations.forEach { insight ->
                    LiquidGlassCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${insight.sourceName} → ${insight.targetName}" + if (insight.nextDayLag) " (next day)" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                GlassPillBadge(
                                    "r=${String.format(Locale.US, "%.2f", insight.pearsonR)}",
                                    if (insight.pearsonR >= 0) almanac.emerald else almanac.gold
                                )
                            }
                            Text(
                                insight.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.privacyMaskBlur(LocalPrivacyMaskEnabled.current)
                            )
                            Text(
                                "ρ = ${String.format(Locale.US, "%.2f", insight.spearmanRho)} · n = ${insight.sampleDays} days · ${insight.strength.name.lowercase()}",
                                style = AlmanacType.monoCaption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        AnalyticsPanel { HeatmapWidget(habits, logs, today, pauses = pauses) }
        AnalyticsPanel { CategoryDonut(habits, logs, today, pauses) }
        AnalyticsPanel { WeeklyBars(habits, logs, today, pauses) }
        if (activities.isNotEmpty()) AnalyticsPanel {
            Text("Activities · last 28 days", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            val window = today.minusDays(27)
            activities.sortedBy { it.sortOrder }.forEach { activity ->
                // Positions, measurements and records carry no daily total; they show their current value instead.
                val directional = ProgressTracking.mode(activity) != ActivityMode.LOGGED
                val inWindow = activityEntries.filter { it.activityId == activity.id && it.date in window..today }
                    .sortedBy { it.date }
                val total = inWindow.sumOf { it.quantity }
                val current = ProgressTracking.current(activity, activityEntries.filter { it.activityId == activity.id })
                val datedText = if (inWindow.isEmpty()) "No entries in this window."
                    else "Oldest to newest: " + inWindow.joinToString(" · ") { entry ->
                        "${formatQuantityLabel(entry.quantity)} ${activity.unit} on ${entry.date}"
                    }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(activity.icon, modifier = Modifier.clearAndSetSemantics {})
                    Column(Modifier.weight(1f)) {
                        Text(activity.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${activity.unit}${activity.target?.let { " · " + (if (directional) "goal ${formatQuantityLabel(it)}" else "target ${formatQuantityLabel(it)}/day") } ?: ""} · ${inWindow.size} day${if (inWindow.size == 1) "" else "s"} logged",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (inWindow.isNotEmpty()) ExerciseTrace(activity, inWindow, modifier = Modifier.padding(top = 4.dp))
                        Text(datedText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if (directional) current?.let(::formatQuantityLabel) ?: "—" else formatQuantityLabel(total),
                        style = AlmanacType.monoData, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics {
                            contentDescription = if (directional) "${activity.name} current value: " +
                                (current?.let(::formatQuantityLabel) ?: "none") + " " + activity.unit
                            else "${activity.name} last 28 days total: " + formatQuantityLabel(total) + " " + activity.unit
                        })
                }
            }
            val anyDirectional = activities.any { ProgressTracking.mode(it) != ActivityMode.LOGGED }
            Text(if (anyDirectional) "Actual workout quantities by day. A day total can include multiple sets. Directional activities show their current value instead of a window total."
                else "Actual workout quantities by day. A day total can include multiple sets.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (reflections.isNotEmpty()) AnalyticsPanel {
            Text("Moods · last 28 days", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            val window = today.minusDays(27)
            val moodDays = reflections.filter { it.mood != null && it.date in window..today }.sortedBy { it.date }
            val completedDays = remember(logs) { logs.filter { it.status == LogStatus.COMPLETED }.map { it.date }.toSet() }
            val moodOnHabitDays = moodDays.filter { completedDays.contains(it.date) }.map { it.mood!!.toDouble() }
            val moodOnQuietDays = moodDays.filterNot { completedDays.contains(it.date) }.map { it.mood!!.toDouble() }
            fun average(values: List<Double>) = if (values.isEmpty()) null else values.sum() / values.size
            val habitAverage = average(moodOnHabitDays)
            val quietAverage = average(moodOnQuietDays)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Days with moods", "${moodDays.size}", Modifier.weight(1f))
                MetricCard("Avg on habit days", habitAverage?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f))
                MetricCard("Avg on quiet days", quietAverage?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f))
            }
            Text("Habit days = at least one completed check-in; quiet days = none. Moods are self-reported on a 1–5 scale.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Your self-reported moods next to whether any habit was completed that day. Descriptive only — this says nothing about what caused what.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (moodDays.isEmpty()) Text("No moods recorded in this window.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Text("Oldest to newest: " + moodDays.joinToString(" · ") { reflection ->
                "${moodEmoji(reflection.mood!!)} ${moodLabel(reflection.mood!!)} on ${reflection.date}"
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsPanel {
            Text("Streak leaderboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            if (leaderboard.isEmpty()) Text("Your next check-in can start a new streak.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            leaderboard.forEachIndexed { index, (habit, streak) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${index + 1}", style = AlmanacType.monoData, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(habit.icon, modifier = Modifier.clearAndSetSemantics {})
                    Text(habit.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("$streak ${if (streak == 1) "day" else "days"}", style = AlmanacType.monoData, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Streaks count completions; skips and freezes protect the chain without adding a day.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
    }
    }
}

/** Liquid Glass panel container for Analytics sections. */
@Composable
fun AnalyticsPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    LiquidGlassCard(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier) {
    LiquidGlassCard(modifier = modifier, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = AlmanacType.monoMetric, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ProgressRing(label: String, rate: Analytics.Rate) {
    val almanac = almanacColors()
    val (startCol, endCol) = when (label) {
        "Today" -> almanac.emerald to almanac.sapphire
        "This week" -> almanac.sapphire to almanac.amethyst
        else -> almanac.gold to almanac.coral
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlowingProgressRing(
            progress = rate.fraction,
            startColor = startCol,
            endColor = endCol,
            centerText = if (rate.opportunities == 0L) "—" else "${rate.percent}%",
            size = if (LocalDensity.current.fontScale > 1.4f) 104.dp else 74.dp,
            modifier = Modifier.semantics {
                contentDescription = if (rate.opportunities == 0L) "$label: no unskipped habits due"
                else "$label: ${rate.percent} percent, ${rate.completed} of ${rate.opportunities} completed"
            }
        )
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(if (rate.opportunities == 0L) (if (rate.skipped > 0L) "All skipped" else "None due") else "${rate.completed}/${rate.opportunities}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The four You-vs-you rates, computed together so recomposition skips all four traversals. */
private data class ComparisonRates(val thisWeek: Analytics.Rate, val previousWeek: Analytics.Rate, val thisMonth: Analytics.Rate, val previousMonth: Analytics.Rate)

@Composable
private fun ComparisonCard(habits: List<Habit>, logs: List<HabitLog>, today: LocalDate, pauses: List<HabitPause>) {
    val comparisons = remember(habits, logs, today, pauses) {
        val week = Analytics.weekStart(today)
        val elapsed = ChronoUnit.DAYS.between(week, today)
        val lastMonth = today.minusMonths(1).withDayOfMonth(1)
        val lastMonthEnd = lastMonth.withDayOfMonth(minOf(today.dayOfMonth, lastMonth.lengthOfMonth()))
        ComparisonRates(
            thisWeek = Analytics.rate(habits, logs, week, today, pauses),
            previousWeek = Analytics.rate(habits, logs, week.minusWeeks(1), week.minusWeeks(1).plusDays(elapsed), pauses),
            thisMonth = Analytics.rate(habits, logs, today.withDayOfMonth(1), today, pauses),
            previousMonth = Analytics.rate(habits, logs, lastMonth, lastMonthEnd, pauses)
        )
    }
    AnalyticsPanel {
        Text("You vs. you", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("Same elapsed days in each period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        ComparisonRow("This week", comparisons.thisWeek, comparisons.previousWeek, "last week")
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        ComparisonRow("This month", comparisons.thisMonth, comparisons.previousMonth, "last month")
    }
}

@Composable
private fun ComparisonRow(label: String, current: Analytics.Rate, previous: Analytics.Rate, previousLabel: String) {
    val difference = current.percent - previous.percent
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(if (previous.opportunities == 0L) "No comparable $previousLabel history" else "${previous.percent}% $previousLabel",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (current.opportunities == 0L) "—" else "${current.percent}%", style = MaterialTheme.typography.titleMedium.copy(fontFamily = AlmanacFonts.mono, fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            if (previous.opportunities > 0L && current.opportunities > 0L) Text(
                when { difference > 0 -> "+$difference pp"; difference < 0 -> "−${abs(difference)} pp"; else -> "Steady" },
                // onSecondaryContainer keeps the small "pp" delta at AA contrast in light mode.
                style = MaterialTheme.typography.labelSmall, color = if (difference >= 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val categoryPalette = listOf(Color(0xFF24E59C), Color(0xFF4F9BFF), Color(0xFFFFB547), Color(0xFFA370FF), Color(0xFFFF6B57), Color(0xFF38BDF8))

@Composable
private fun CategoryDonut(habits: List<Habit>, logs: List<HabitLog>, today: LocalDate, pauses: List<HabitPause>) {
    val categories = remember(habits, logs, today, pauses) {
        val byId = habits.associateBy { it.id }
        logs.filter { it.status == LogStatus.COMPLETED && it.date in today.minusDays(27)..today && byId[it.habitId]?.let { habit -> Analytics.eligible(habit, it.date, pauses) } == true }
            .groupingBy { byId.getValue(it.habitId).category }.eachCount().toList().sortedByDescending { it.second }
    }
    val total = categories.sumOf { it.second }
    val track = MaterialTheme.colorScheme.outlineVariant
    Text("Where your energy goes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text("Completions by category · last 28 days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(18.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 300.dp || LocalDensity.current.fontScale > 1.4f) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                CategoryDonutGraphic(categories, total, track)
                CategoryLegend(categories, Modifier.fillMaxWidth())
            }
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            CategoryDonutGraphic(categories, total, track)
            CategoryLegend(categories, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CategoryDonutGraphic(categories: List<Pair<String, Int>>, total: Int, track: Color) {
    Box(Modifier.size(if (LocalDensity.current.fontScale > 1.4f) 170.dp else 132.dp).semantics {
        contentDescription = "Category chart, $total total completions in 28 days"
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(12.dp)) {
            val stroke = Stroke(20.dp.toPx())
            if (total == 0) drawArc(track, 0f, 360f, false, style = stroke)
            var angle = -90f
            categories.forEachIndexed { index, (_, count) ->
                val sweep = 360f * count / total
                drawArc(categoryPalette[index % categoryPalette.size], angle,
                    (sweep - if (categories.size > 1) 3f else 0f).coerceAtLeast(0f), false, style = stroke)
                angle += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(total.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = AlmanacFonts.mono, fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            Text("check-ins", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun CategoryLegend(categories: List<Pair<String, Int>>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (categories.isEmpty()) Text("Your first check-in starts the picture.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        categories.forEachIndexed { index, (category, count) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).background(categoryPalette[index % categoryPalette.size], RoundedCornerShape(3.dp)))
                Text(category, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(count.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun WeeklyBars(habits: List<Habit>, logs: List<HabitLog>, today: LocalDate, pauses: List<HabitPause>) {
    val weeks = remember(habits, logs, today, pauses) { Analytics.weeklyVolumes(habits, logs, today, pauses) }
    var selected by remember(today) { mutableIntStateOf(7) }
    val maximum = (weeks.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val sage = MaterialTheme.colorScheme.secondary
    Text("Showing up, week by week", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text("Last 8 weeks · this week is in progress", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Text("Week of ${weeks[selected].first.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))}: ${weeks[selected].second} completions",
        style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
        weeks.forEachIndexed { index, (date, count) ->
            Column(Modifier.weight(1f).semantics { contentDescription = "Week of $date, $count completions" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth(.72f).height(maxOf(4f, 110f * count / maximum).dp)
                        .background(sage.copy(alpha = if (selected == index) 1f else .38f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                }
                Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            }
        }
    }
    Slider(value = selected.toFloat(), onValueChange = { selected = it.roundToInt().coerceIn(0, weeks.lastIndex) },
        valueRange = 0f..weeks.lastIndex.toFloat(), steps = weeks.size - 2,
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "Inspect weekly completion volume"
            stateDescription = "Week of ${weeks[selected].first}, ${weeks[selected].second} completions"
        })
}
