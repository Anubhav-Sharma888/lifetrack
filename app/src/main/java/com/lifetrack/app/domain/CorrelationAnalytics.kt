package com.lifetrack.app.domain

import com.lifetrack.app.data.ActivityEntry
import com.lifetrack.app.data.DailyReflection
import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.WorkoutActivity
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

enum class CorrelationStrength { STRONG, MODERATE, WEAK }

data class CorrelationInsight(
    val id: String,
    val sourceName: String,
    val targetName: String,
    val pearsonR: Double,
    val spearmanRho: Double,
    val sampleDays: Int,
    val nextDayLag: Boolean,
    val strength: CorrelationStrength,
    val summary: String
)

/**
 * Pure on-device correlation engine (zero cloud AI, zero telemetry).
 * Computes Pearson r and tie-aware Spearman rho across aligned daily series for mood, habit
 * completion rate, study minutes, and workout/directional activities (same-day & next-day lag).
 */
object CorrelationAnalytics {
    const val MIN_SAMPLES = 5
    const val MIN_ABS_CORRELATION = 0.25
    private const val MAX_INSIGHTS = 8

    fun pearsonCorrelation(xs: List<Double>, ys: List<Double>): Double? {
        if (xs.size != ys.size || xs.size < MIN_SAMPLES) return null
        val n = xs.size.toDouble()
        val meanX = xs.sum() / n
        val meanY = ys.sum() / n
        var num = 0.0
        var sumSqX = 0.0
        var sumSqY = 0.0
        for (i in xs.indices) {
            val dx = xs[i] - meanX
            val dy = ys[i] - meanY
            num += dx * dy
            sumSqX += dx * dx
            sumSqY += dy * dy
        }
        val denom = sqrt(sumSqX * sumSqY)
        if (denom == 0.0 || !denom.isFinite()) return null
        return (num / denom).coerceIn(-1.0, 1.0)
    }

    fun spearmanCorrelation(xs: List<Double>, ys: List<Double>): Double? {
        if (xs.size != ys.size || xs.size < MIN_SAMPLES) return null
        return pearsonCorrelation(averageRanks(xs), averageRanks(ys))
    }

    internal fun averageRanks(values: List<Double>): List<Double> {
        val indexed = values.withIndex().sortedBy { it.value }
        val ranks = DoubleArray(values.size)
        var i = 0
        while (i < indexed.size) {
            var j = i
            while (j + 1 < indexed.size && indexed[j + 1].value == indexed[i].value) {
                j++
            }
            // Average 1-based rank across ties
            val avgRank = ((i + 1) + (j + 1)) / 2.0
            for (k in i..j) {
                ranks[indexed[k].index] = avgRank
            }
            i = j + 1
        }
        return ranks.toList()
    }

    private data class DailySeries(
        val id: String,
        val name: String,
        val unit: String,
        val values: Map<LocalDate, Double>
    )

    fun computeInsights(
        habits: List<Habit>,
        logs: List<HabitLog>,
        pauses: List<HabitPause>,
        reflections: List<DailyReflection>,
        activities: List<WorkoutActivity>,
        activityEntries: List<ActivityEntry>,
        sessions: List<GoalSession>,
        today: LocalDate,
        windowDays: Int = 90
    ): List<CorrelationInsight> {
        val start = today.minusDays((windowDays - 1).coerceAtLeast(1).toLong())
        val activeHabits = habits.filterNot { it.isArchived }

        // 1. Daily habit completion % (only days with >= 1 due habit)
        val logsByDate = logs.filter { it.date in start..today }.groupBy { it.date }
        val habitRateMap = mutableMapOf<LocalDate, Double>()
        var d = start
        while (!d.isAfter(today)) {
            val due = activeHabits.filter { Analytics.dueOn(it, d, pauses) }
            if (due.isNotEmpty()) {
                val dayLogs = logsByDate[d].orEmpty().associateBy { it.habitId }
                val completed = due.count { dayLogs[it.id]?.status == LogStatus.COMPLETED }
                habitRateMap[d] = (completed * 100.0) / due.size.toDouble()
            }
            d = d.plusDays(1)
        }

        // 2. Daily mood (1..5)
        val moodMap = reflections
            .filter { it.date in start..today && it.mood != null }
            .associate { it.date to it.mood!!.toDouble() }

        // 3. Daily actual study minutes (only days with recorded actual effort)
        val studyMinutesMap = sessions
            .filter { it.plannedStartDate in start..today }
            .groupBy { it.plannedStartDate }
            .mapValues { (_, rows) -> rows.sumOf { GoalSessionAnalytics.actualMinutes(it) }.toDouble() }
            .filterValues { it > 0.0 }

        val sources = mutableListOf<DailySeries>()
        if (moodMap.size >= MIN_SAMPLES) sources += DailySeries("mood", "Mood", "pts", moodMap)
        if (studyMinutesMap.size >= MIN_SAMPLES) sources += DailySeries("study", "Study time", "min", studyMinutesMap)
        activities.forEach { act ->
            val map = activityEntries
                .filter { it.activityId == act.id && it.date in start..today }
                .groupBy { it.date }
                .mapValues { (_, rows) -> rows.sumOf { it.quantity } }
            if (map.size >= MIN_SAMPLES) {
                sources += DailySeries("act_${act.id}", act.name, act.unit, map)
            }
        }

        val targets = mutableListOf<DailySeries>()
        if (habitRateMap.size >= MIN_SAMPLES) targets += DailySeries("habits", "Habit completion", "%", habitRateMap)
        if (moodMap.size >= MIN_SAMPLES) targets += DailySeries("mood", "Mood", "pts", moodMap)
        if (studyMinutesMap.size >= MIN_SAMPLES) targets += DailySeries("study", "Study time", "min", studyMinutesMap)

        val candidates = mutableListOf<CorrelationInsight>()
        val seenPairs = mutableSetOf<String>()

        for (src in sources) {
            for (tgt in targets) {
                if (src.id == tgt.id) continue
                val pairKey = listOf(src.id, tgt.id).sorted().joinToString("|")
                // Evaluate both same-day and next-day lag (src day D -> tgt day D+1)
                for (lag in listOf(false, true)) {
                    val key = if (lag) "${src.id}->${tgt.id}@lag1" else "$pairKey@lag0"
                    if (!seenPairs.add(key)) continue

                    val aligned = alignSeries(src.values, tgt.values, lag)
                    if (aligned.size < MIN_SAMPLES) continue
                    val xs = aligned.map { it.first }
                    val ys = aligned.map { it.second }
                    val r = pearsonCorrelation(xs, ys) ?: continue
                    val rho = spearmanCorrelation(xs, ys) ?: continue
                    val strengthScore = maxOf(abs(r), abs(rho))
                    if (strengthScore < MIN_ABS_CORRELATION) continue

                    val strength = when {
                        strengthScore >= 0.6 -> CorrelationStrength.STRONG
                        strengthScore >= 0.4 -> CorrelationStrength.MODERATE
                        else -> CorrelationStrength.WEAK
                    }
                    val summary = buildNarrative(src, tgt, xs, ys, r, lag)
                    candidates += CorrelationInsight(
                        id = key,
                        sourceName = src.name,
                        targetName = tgt.name,
                        pearsonR = r,
                        spearmanRho = rho,
                        sampleDays = aligned.size,
                        nextDayLag = lag,
                        strength = strength,
                        summary = summary
                    )
                }
            }
        }

        return candidates
            .sortedByDescending { maxOf(abs(it.pearsonR), abs(it.spearmanRho)) }
            .take(MAX_INSIGHTS)
    }

    private fun alignSeries(
        source: Map<LocalDate, Double>,
        target: Map<LocalDate, Double>,
        nextDayLag: Boolean
    ): List<Pair<Double, Double>> {
        val pairs = mutableListOf<Pair<Double, Double>>()
        for ((date, srcVal) in source) {
            val targetDate = if (nextDayLag) date.plusDays(1) else date
            val tgtVal = target[targetDate] ?: continue
            pairs += srcVal to tgtVal
        }
        return pairs
    }

    private fun buildNarrative(
        src: DailySeries,
        tgt: DailySeries,
        xs: List<Double>,
        ys: List<Double>,
        r: Double,
        nextDayLag: Boolean
    ): String {
        val sortedX = xs.sorted()
        val medianX = sortedX[sortedX.size / 2]
        val lowY = mutableListOf<Double>()
        val highY = mutableListOf<Double>()
        for (i in xs.indices) {
            if (xs[i] < medianX) lowY += ys[i] else highY += ys[i]
        }
        val timing = if (nextDayLag) "the day after" else "on days with"
        val unitLabel = if (src.unit.isNotBlank() && src.unit != "pts") " ${src.unit}" else ""
        if (lowY.size >= 2 && highY.size >= 2) {
            val avgLow = lowY.average()
            val avgHigh = highY.average()
            val lowStr = formatValue(avgLow, tgt.unit)
            val highStr = formatValue(avgHigh, tgt.unit)
            val medStr = formatValue(medianX, "")
            val diff = avgHigh - avgLow
            val sign = if (diff >= 0) "+" else ""
            val diffStr = "$sign${formatValue(diff, tgt.unit)}"
            return "${tgt.name} averages $lowStr $timing lower ${src.name} (< $medStr$unitLabel) vs $highStr ($diffStr)."
        }
        val direction = if (r >= 0) "moves up with" else "moves down with"
        return "${tgt.name} $direction ${src.name} ${if (nextDayLag) "the next day " else ""}(r = ${String.format(Locale.US, "%.2f", r)})."
    }

    private fun formatValue(value: Double, unit: String): String {
        val number = String.format(Locale.US, "%.1f", value).removeSuffix(".0")
        return when (unit) {
            "%" -> "$number%"
            "min" -> "$number min"
            "pts" -> "$number/5"
            else -> number
        }
    }
}
