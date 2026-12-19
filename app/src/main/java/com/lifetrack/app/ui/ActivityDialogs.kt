package com.lifetrack.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lifetrack.app.data.ActivityEntry
import com.lifetrack.app.data.ActivityMode
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.WorkoutActivity
import com.lifetrack.app.domain.PaceCalculator
import com.lifetrack.app.domain.ProgressTracking
import com.lifetrack.app.ui.components.ActivityTrend
import com.lifetrack.app.ui.components.AlmanacStat
import com.lifetrack.app.ui.components.GlassPillBadge
import com.lifetrack.app.ui.components.LiquidGlassCanvas
import com.lifetrack.app.ui.components.LiquidGlassCard
import com.lifetrack.app.ui.components.StudioOrb3D
import com.lifetrack.app.ui.components.TrackingModeSelector
import com.lifetrack.app.ui.components.TrackingSummary
import com.lifetrack.app.ui.components.activitiesAmbientOrbs
import com.lifetrack.app.ui.components.moodEmoji
import com.lifetrack.app.ui.components.moodLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun formatQuantityLabel(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString()
    else String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

private fun recorderLabel(status: LogStatus, progress: Int, isFrozen: Boolean): String = when (status) {
    LogStatus.COMPLETED -> "Completed"
    LogStatus.SKIPPED -> if (isFrozen) "Frozen" else "Skipped"
    LogStatus.FAILED -> "Missed"
    LogStatus.IN_PROGRESS -> "$progress in progress"
}

/** Flight Recorder: seven-day recording strip. The orange marker tracks the selected day;
 *  a filled tick marks days with completed recordings. Cells are at least 48dp wide
 *  (horizontally scrollable on narrow screens) and expose full date, selection and
 *  recording state to accessibility services. Tapping a day switches the date. */
@Composable
fun RecordingStrip(selected: LocalDate, today: LocalDate, completedDates: Set<LocalDate>, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val almanac = almanacColors()
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (6 downTo 0).forEach { ago ->
            val day = today.minusDays(ago.toLong())
            val isSelected = day == selected
            val hasLogs = day in completedDates
            val dayLabel = day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
            val shape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .clip(shape)
                    .background(
                        if (isSelected) almanac.emerald.copy(alpha = if (almanac.isDark) 0.20f else 0.16f)
                        else Color.Transparent,
                        shape
                    )
                    .then(
                        if (isSelected) Modifier.border(1.dp, almanac.emerald.copy(alpha = 0.60f), shape)
                        else Modifier
                    )
                    .clickable(enabled = day <= today, role = Role.Button, onClick = { onSelect(day) })
                    .semantics {
                        contentDescription = "$dayLabel · " + when {
                            hasLogs && isSelected -> "has recordings · selected day"
                            hasLogs -> "has recordings"
                            isSelected -> "selected day · no recordings yet"
                            else -> "no recordings yet"
                        }
                        this.selected = isSelected
                    }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())).take(1),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) almanac.emerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${day.dayOfMonth}",
                    style = AlmanacType.monoData,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(
                    when {
                        hasLogs -> almanac.emerald
                        isSelected -> almanac.gold
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                    }
                ))
            }
        }
    }
}

/** Flight Recorder spine: thin vertical rule with a node dot, wrapping recorder rows. */
@Composable
fun SpineItem(nodeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
            Box(Modifier.width(2.dp).height(14.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Box(Modifier.size(9.dp).clip(CircleShape).border(2.dp, nodeColor, CircleShape).background(MaterialTheme.colorScheme.surface))
            Box(Modifier.width(2.dp).height(14.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

/** Exercise trace: recent entries as scaled ticks on a shared baseline, units in the label. */
@Composable
fun ExerciseTrace(activity: WorkoutActivity, entries: List<ActivityEntry>, modifier: Modifier = Modifier) {
    if (entries.isEmpty()) return
    val ordered = entries.sortedBy { it.date }
    // Completed countdowns log zero, so the tallest bar may be zero: scale 1 keeps heights finite instead of NaN.
    val max = ordered.maxOf { it.quantity }.takeIf { it > 0.0 } ?: 1.0
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(34.dp).padding(bottom = 3.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ordered.forEach { entry ->
                Box(Modifier.weight(1f).height((30 * (entry.quantity / max).coerceIn(0.0, 1.0)).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
                    .semantics { contentDescription = entry.date.toString() + ": " + formatQuantityLabel(entry.quantity) + " " + activity.unit })
            }
        }
        HorizontalDivider(color = baseline)
        Text(when (ProgressTracking.mode(activity)) {
                ActivityMode.INCREASING -> "Positions · "
                ActivityMode.DECREASING -> "Measurements · "
                ActivityMode.PERSONAL_BEST -> "Attempts · "
                ActivityMode.LOGGED -> "Daily totals · "
            } + activity.unit + " · oldest to newest", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Recent habit recordings as dated spine rows with labeled status nodes. */
@Composable
fun HistorySpine(logs: List<HabitLog>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        logs.sortedByDescending { it.date }.take(10).forEach { log ->
            SpineItem(nodeColor = when (log.status) {
                LogStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                LogStatus.SKIPPED -> MaterialTheme.colorScheme.tertiary
                LogStatus.FAILED -> almanacColors().terracotta
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }) {
                Column {
                    Text(recorderLabel(log.status, log.progress, log.isFrozen),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(log.date.toString(), style = AlmanacType.monoCaption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    log.note?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

@Composable
fun ActivitiesScreen(state: LifeTrackState, vm: HabitViewModel) {
    var selectedDay by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val firstDay = LocalDate.of(1900, 1, 1)
    val day = selectedDay?.let(LocalDate::parse)?.coerceIn(firstDay, state.today) ?: state.today
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault()) }
    val activitiesById = remember(state.activities) { state.activities.associateBy { it.id } }
    val recentDays = remember(state.activityEntries, day) {
        state.activityEntries.filter { it.date <= day }
            .groupBy { it.date }.toSortedMap(reverseOrder()).entries.take(7)
    }

    val almanac = almanacColors()
    LiquidGlassCanvas(orbs = activitiesAmbientOrbs()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "heading") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Activity ledger", style = AlmanacType.labelCaps, color = almanac.gold)
                Text("Activities", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                Text("Record workouts and other activities alongside your habits.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "date-nav") {
            LiquidGlassCard(shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = day > firstDay, onClick = { selectedDay = day.minusDays(1).toString() }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous day")
                    }
                    TextButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                        Text(if (day == state.today) "Today · ${day.format(dateFormat)}" else day.format(dateFormat))
                    }
                    IconButton(enabled = day < state.today, onClick = { selectedDay = day.plusDays(1).toString() }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next day")
                    }
                }
            }
        }
        if (day != state.today) item(key = "back-today") {
            TextButton(onClick = { selectedDay = null }) { Text("Back to today") }
        }
        item(key = "activity-section") { ActivitySection(state, vm, day) }
        item(key = "recent-heading") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recent activity by date", style = MaterialTheme.typography.titleLarge)
                if (recentDays.isEmpty()) {
                    Text("No activity entries through this date.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(recentDays, key = { (date, _) -> date.toString() }) { (date, entries) ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(date.format(dateFormat), style = MaterialTheme.typography.titleMedium)
                    entries.sortedBy { activitiesById[it.activityId]?.sortOrder }.forEach { entry ->
                        activitiesById[entry.activityId]?.let { activity ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("${activity.name} · ${formatQuantityLabel(entry.quantity)} ${activity.unit}",
                                style = MaterialTheme.typography.bodyMedium)
                            entry.note?.takeIf(String::isNotBlank)?.let { note ->
                                Text(note, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    state.reflections.firstOrNull { it.date == date }?.let { reflection ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        reflection.mood?.let { mood ->
                            Text("${moodEmoji(mood)} ${moodLabel(mood)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        reflection.journal?.takeIf(String::isNotBlank)?.let { journal ->
                            Text(journal, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    }
    if (showDatePicker) DateSelectionDialog(day, latest = state.today, onDismiss = { showDatePicker = false }, onSelect = { selectedDay = it.toString(); showDatePicker = false })
}

/** Shared activity actions for Today and the Activities screen. */
@Composable
private fun ActivityPaceDialog(
    activity: WorkoutActivity,
    entries: List<ActivityEntry>,
    today: LocalDate,
    onDismiss: () -> Unit
) {
    var horizonDays by rememberSaveable(activity.id) { mutableIntStateOf(30) }
    var bufferDays by rememberSaveable(activity.id) { mutableIntStateOf(3) }
    val targetDate = today.plusDays(horizonDays.toLong())
    val report = remember(activity, entries, targetDate, today, bufferDays) {
        PaceCalculator.forDirectionalActivity(activity, entries, targetDate, today, bufferDays)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = almanacColors().glassSurface
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${activity.icon} ${activity.name} · Velocity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(report.headline, style = MaterialTheme.typography.bodyLarge, color = almanacColors().emerald)
                report.recentDailyVelocity?.let {
                    Text(
                        "Recent pace: ${formatQuantityLabel(it)} ${activity.unit}/day" +
                            (report.projectedFinishDate?.let { d -> " · Projected finish $d" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("Target horizon", style = AlmanacType.labelCaps, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(14, 30, 60, 90).forEach { days ->
                        FilterChip(
                            selected = horizonDays == days,
                            onClick = { horizonDays = days },
                            label = { Text("${days}d") }
                        )
                    }
                }
                Text("Early-finish buffer", style = AlmanacType.labelCaps, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 3, 7).forEach { buf ->
                        FilterChip(
                            selected = bufferDays == buf,
                            onClick = { bufferDays = buf },
                            label = { Text(if (buf == 0) "None" else "-${buf}d") }
                        )
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Close") }
            }
        }
    }
}

@Composable
fun ActivitySection(state: LifeTrackState, vm: HabitViewModel, date: LocalDate, modifier: Modifier = Modifier) {
    val busy by vm.busy.collectAsState()
    var editingActivityId by rememberSaveable { mutableStateOf<Long?>(null) }
    var loggingActivityId by rememberSaveable { mutableStateOf<Long?>(null) }
    var loggingDate by rememberSaveable { mutableStateOf<String?>(null) }
    var historyActivityId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingActivityId by rememberSaveable { mutableStateOf<Long?>(null) }
    var paceActivityId by rememberSaveable { mutableStateOf<Long?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Activities", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(enabled = !busy, onClick = { editingActivityId = 0L }) {
                Icon(Icons.Outlined.Add, null); Text("Activity")
            }
        }
        if (state.activities.isEmpty()) {
            Text("Track workouts, runs and repetitions — any activity, any day, in any combination.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { editingActivityId = 0L }) { Text("Add your first activity") }
        } else {
            val entriesByActivity = remember(state.activityEntries) { state.activityEntries.groupBy { it.activityId } }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.activities.sortedBy { it.sortOrder }.forEach { activity ->
                    val entry = entriesByActivity[activity.id]?.firstOrNull { it.date == date }
                    val directional = ProgressTracking.mode(activity) != ActivityMode.LOGGED
                    val weekAgo = date.minusDays(6)
                    val week = (entriesByActivity[activity.id].orEmpty()).filter { it.date in weekAgo..date }
                    // Window totals are meaningless for positions, measurements and records; those get the tracking summary instead.
                    val weekLabel = if (directional) "" else if (week.isEmpty()) "No entries this week"
                        else "${formatQuantityLabel(week.sumOf { it.quantity })} ${activity.unit} this week"
                    val recent = entriesByActivity[activity.id].orEmpty().sortedByDescending { it.date }.take(14)
                    val almanac = almanacColors()
                    val modeAccent = when (ProgressTracking.mode(activity)) {
                        ActivityMode.INCREASING -> almanac.sapphire
                        ActivityMode.DECREASING -> almanac.emerald
                        ActivityMode.PERSONAL_BEST -> almanac.gold
                        ActivityMode.LOGGED -> almanac.amethyst
                    }
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        rimAccent = if (entry != null) modeAccent else null
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StudioOrb3D(
                                    size = 40.dp,
                                    topColor = Color(
                                        (modeAccent.red * 0.65f + 0.35f).coerceIn(0f, 1f),
                                        (modeAccent.green * 0.65f + 0.35f).coerceIn(0f, 1f),
                                        (modeAccent.blue * 0.65f + 0.35f).coerceIn(0f, 1f)
                                    ),
                                    midColor = modeAccent,
                                    deepColor = Color(modeAccent.red * 0.3f, modeAccent.green * 0.3f, modeAccent.blue * 0.3f),
                                    modifier = Modifier.clearAndSetSemantics {}
                                ) {
                                    Text(activity.icon, fontSize = 18.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(activity.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(activity.unit + (if (weekLabel.isEmpty()) "" else " · $weekLabel"),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    entry?.note?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) {
                                    entry?.let {
                                        GlassPillBadge("${formatQuantityLabel(it.quantity)} ${activity.unit}", modeAccent)
                                    }
                                }
                                IconButton(enabled = !busy, onClick = { historyActivityId = activity.id }) {
                                    Icon(Icons.Outlined.History, "History for ${activity.name}")
                                }
                                if (directional && activity.target != null) {
                                    TextButton(enabled = !busy, onClick = { paceActivityId = activity.id }) {
                                        Text("Pace")
                                    }
                                }
                                Button(enabled = !busy, onClick = { loggingActivityId = activity.id; loggingDate = date.toString() },
                                    modifier = Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp)) {
                                    Text(if (entry == null) "Log" else "Edit")
                                }
                            }
                            TrackingSummary(activity, entriesByActivity[activity.id].orEmpty())
                            if (recent.isNotEmpty()) ExerciseTrace(activity, recent)
                        }
                    }
                }
            }
        }
    }
    paceActivityId?.let { id ->
        val activity = state.activities.firstOrNull { it.id == id }
        if (activity != null) {
            ActivityPaceDialog(
                activity = activity,
                entries = state.activityEntries.filter { it.activityId == id },
                today = date,
                onDismiss = { paceActivityId = null }
            )
        }
    }
    editingActivityId?.let { id -> ActivityEditorDialog(id, state, vm, onDismiss = { editingActivityId = null }) }
    loggingActivityId?.let { id ->
        ActivityLogDialog(id, loggingDate?.let(LocalDate::parse) ?: date, state, vm, onDismiss = { loggingActivityId = null })
    }
    historyActivityId?.let { id ->
        state.activities.firstOrNull { it.id == id }?.let { activity ->
            ActivityHistoryDialog(activity, state, vm,
                onDismiss = { historyActivityId = null },
                onLogFor = { logDate -> historyActivityId = null; loggingActivityId = activity.id; loggingDate = logDate.toString() },
                onDelete = { historyActivityId = null; deletingActivityId = activity.id })
        }
    }
    deletingActivityId?.let { id ->
        state.activities.firstOrNull { it.id == id }?.let { activity ->
            val entryCount = state.activityEntries.count { it.activityId == id }
            AlertDialog(onDismissRequest = { deletingActivityId = null }, title = { Text("Delete this activity?") }, text = {
                Text("Deleting ${activity.name} also removes its $entryCount logged ${if (entryCount == 1) "entry" else "entries"}. This cannot be undone.")
            }, confirmButton = { TextButton(enabled = !busy, onClick = { vm.deleteActivity(id, onSaved = { deletingActivityId = null }) }) {
                Text("Delete activity", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { deletingActivityId = null }) { Text("Keep activity") } })
        }
    }
}

@Composable
fun ActivityEditorDialog(id: Long, state: LifeTrackState, vm: HabitViewModel, onDismiss: () -> Unit) {
    val existing = state.activities.firstOrNull { it.id == id }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var icon by rememberSaveable { mutableStateOf(existing?.icon ?: "💪") }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: "") }
    var target by rememberSaveable { mutableStateOf(existing?.target?.let { formatQuantityLabel(it) } ?: "") }
    // The whole entity is rebuilt on save, so the tracking style and baseline must survive every edit.
    var mode by rememberSaveable { mutableStateOf(existing?.trackingMode ?: ActivityMode.LOGGED.name) }
    var starting by rememberSaveable { mutableStateOf(existing?.startingValue?.let { formatQuantityLabel(it) } ?: "") }
    val selectedMode = ActivityMode.fromStored(mode)
    // A leftover baseline on LOGGED or PERSONAL_BEST is invisible in this form yet still reclassifies
    // the activity as directional for exports, so switching modes clears it and malformed numbers block saving.
    val positional = selectedMode == ActivityMode.INCREASING || selectedMode == ActivityMode.DECREASING
    val numbersParse = (target.isBlank() || target.toDoubleOrNull() != null) &&
        (starting.isBlank() || starting.toDoubleOrNull() != null)
    val busy by vm.busy.collectAsState()
    val operationError by vm.operationError.collectAsState()
    LaunchedEffect(id) { vm.clearOperationError() }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(if (existing == null) "New activity" else "Edit activity") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { if (it.length <= 80) name = it }, label = { Text("Activity name") }, singleLine = true, colors = almanacFieldColors())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(icon, { if (it.length <= 32) icon = it }, label = { Text("Emoji") }, singleLine = true, colors = almanacFieldColors(), modifier = Modifier.weight(1f))
                OutlinedTextField(unit, { if (it.length <= 24) unit = it }, label = { Text("Unit · pushups, miles…") }, singleLine = true, colors = almanacFieldColors(), modifier = Modifier.weight(2f))
            }
            TrackingModeSelector(selected = selectedMode, onSelect = { newMode ->
                mode = newMode.name
                if (newMode != ActivityMode.INCREASING && newMode != ActivityMode.DECREASING) starting = ""
            }, enabled = !busy)
            if (positional) {
                OutlinedTextField(starting, { if (it.length <= 9 && (it.isEmpty() || it.all { c -> c.isDigit() || c == '.' })) starting = it },
                    label = { Text("Starting value · optional") }, singleLine = true, colors = almanacFieldColors(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            }
            OutlinedTextField(target, { if (it.length <= 7 && it.all { c -> c.isDigit() || c == '.' }) target = it },
                label = { Text(if (selectedMode == ActivityMode.LOGGED) "Daily target · optional" else "Goal value · optional") },
                singleLine = true, colors = almanacFieldColors(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            if (!numbersParse) Text("Enter whole numbers or one decimal point — values with more are not saved.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Text(when (selectedMode) {
                ActivityMode.LOGGED -> "Actual quantities are recorded as-is: logging 32 against a 20 target is a good day, never an overshoot."
                ActivityMode.INCREASING -> "Entries record the position reached by that date — page 50 today, resume at 51 tomorrow. The starting value anchors progress."
                ActivityMode.DECREASING -> "Entries record the measurement on that date, counting down from the starting value toward the goal. Zero is reachable."
                ActivityMode.PERSONAL_BEST -> "Every entry is an attempt; your best attempt ever is the record."
            }, style = MaterialTheme.typography.bodySmall)
            Text("Switching the tracking style re-reads existing entries under the new meaning; recorded values never change.",
                style = MaterialTheme.typography.bodySmall)
            operationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(enabled = !busy && numbersParse, onClick = {
        vm.saveActivity(WorkoutActivity(id = existing?.id ?: 0, name = name.trim(), icon = icon.trim().ifBlank { "💪" },
            unit = unit.trim(), target = target.toDoubleOrNull(), trackingMode = mode,
            startingValue = if (positional) starting.toDoubleOrNull() else null,
            sortOrder = existing?.sortOrder ?: state.activities.size,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(), updatedAt = System.currentTimeMillis()),
            onSaved = { onDismiss() })
    }) { Text(if (busy) "Saving…" else "Save activity") } }, dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun ActivityLogDialog(activityId: Long, date: LocalDate, state: LifeTrackState, vm: HabitViewModel, onDismiss: () -> Unit) {
    val activity = state.activities.firstOrNull { it.id == activityId } ?: return
    val entry = state.activityEntries.firstOrNull { it.activityId == activityId && it.date == date }
    var quantity by rememberSaveable(activityId, date) {
        mutableStateOf(ProgressTracking.continuation(activity, state.activityEntries.filter { it.activityId == activityId }, date)
            ?.let { formatQuantityLabel(it) } ?: "")
    }
    var note by rememberSaveable(activityId, date) { mutableStateOf(entry?.note ?: "") }
    var clearConfirm by rememberSaveable(activityId, date) { mutableStateOf(false) }
    val busy by vm.busy.collectAsState()
    val operationError by vm.operationError.collectAsState()
    LaunchedEffect(activityId, date) { vm.clearOperationError() }
    val allowsZero = ProgressTracking.mode(activity) == ActivityMode.DECREASING
    // Custom dialog shell, mirroring LogEditorDialog: platform-default width off (its
    // width-derivation measure-loops inside narrow windows under Robolectric), a finite
    // viewport with an inner scroll and an always-visible footer.
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(20.dp)) {
            // Window-sized cap from LocalWindowInfo (pixels, density-converted) per the Compose
            // lint guidance — mirrors LogEditorDialog's finite viewport in HabitDetailScreen.
            Column(Modifier.heightIn(max = with(LocalDensity.current) {
                (LocalWindowInfo.current.containerSize.height * 0.85f).toDp()
            }).padding(24.dp)) {
                Text("${activity.icon} ${activity.name}", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(quantity, { if (it.length <= 9 && (it.isEmpty() || it.all { c -> c.isDigit() || c == '.' })) quantity = it },
                        label = { Text("Quantity · ${activity.unit}") }, singleLine = true, colors = almanacFieldColors(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                    Text(when (ProgressTracking.mode(activity)) {
                        ActivityMode.LOGGED -> if (activity.target != null)
                            "Target ${formatQuantityLabel(activity.target)} — actuals are recorded exactly as performed, even beyond it."
                            else "No target — log the real number. Same-day logs replace the previous value."
                        ActivityMode.INCREASING -> "Entries record the position reached — the field starts one past your last position."
                        ActivityMode.DECREASING -> "Entries record the measurement on that date; the field continues from your last reading."
                        ActivityMode.PERSONAL_BEST -> "Each entry is an attempt — the field starts one past your best."
                    }, style = MaterialTheme.typography.bodySmall)
                    // Two-step clear confirmation, armed in place: an error warning plus swapped
                    // buttons, all inside this single dialog window. (A second window stacked on
                    // a PLATFORM AlertDialog wedges the compose idle state under Robolectric;
                    // stacked on this custom shell it settles, as LogEditorDialog's confirm
                    // shows — the in-place arm keeps this screen's flows uniform anyway.)
                    if (clearConfirm) Text(
                        "Tap \"Confirm clear\" below — the logged quantity and its note for ${date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))} are removed. This cannot be undone.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(note, { if (it.length <= 1000) note = it }, label = { Text("Note · optional") }, singleLine = true, colors = almanacFieldColors())
                    operationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (entry != null) if (clearConfirm) {
                        TextButton(enabled = !busy, onClick = { clearConfirm = false }) { Text("Keep it") }
                        TextButton(enabled = !busy, onClick = { clearConfirm = false; vm.clearActivityEntry(activityId, date, onSaved = onDismiss) }) {
                            Text("Confirm clear", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        TextButton(enabled = !busy, onClick = { clearConfirm = true }) {
                            Text("Clear entry", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
                    TextButton(enabled = !busy && quantity.toDoubleOrNull()?.let { it > 0 || (allowsZero && it == 0.0) } == true, onClick = {
                        vm.setActivityEntry(activityId, date, quantity.toDouble(), note.ifBlank { null }, onSaved = onDismiss)
                    }) { Text(if (busy) "Saving…" else "Save entry") }
                }
            }
        }
    }
}

@Composable
fun ActivityHistoryDialog(activity: WorkoutActivity, state: LifeTrackState, vm: HabitViewModel,
                          onDismiss: () -> Unit, onLogFor: (LocalDate) -> Unit, onDelete: () -> Unit) {
    val history = state.activityEntries.filter { it.activityId == activity.id }.sortedByDescending { it.date }
    val mode = ProgressTracking.mode(activity)
    val directional = mode != ActivityMode.LOGGED
    val monthAgo = state.today.minusDays(27)
    val inWindow = history.filter { it.date >= monthAgo }
    val total = inWindow.sumOf { it.quantity }
    val best = inWindow.maxOfOrNull { it.quantity } ?: 0.0
    AlertDialog(onDismissRequest = onDismiss, title = { Text("${activity.icon} ${activity.name}") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("History · newest first", style = MaterialTheme.typography.titleSmall)
            if (activity.target != null) Text(
                when (mode) {
                    ActivityMode.INCREASING -> "Goal ${formatQuantityLabel(activity.target)} ${activity.unit} · entries record the position reached on each date."
                    ActivityMode.DECREASING -> "Goal ${formatQuantityLabel(activity.target)} ${activity.unit} · entries record the measurement on each date."
                    ActivityMode.PERSONAL_BEST -> "Goal ${formatQuantityLabel(activity.target)} ${activity.unit} · each entry is an attempt; your best attempt ever is the record."
                    ActivityMode.LOGGED -> "Target ${formatQuantityLabel(activity.target)} ${activity.unit} per day · actuals may sit above or below it."
                },
                style = MaterialTheme.typography.bodySmall)
            // Window sums are meaningless for positions, measurements and records; those show current, start and goal.
            if (directional) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AlmanacStat(ProgressTracking.current(activity, history)?.let(::formatQuantityLabel) ?: "—",
                    if (mode == ActivityMode.PERSONAL_BEST) "BEST EVER" else "CURRENT", Modifier.weight(1f))
                // Without an explicit starting value the baseline is the earliest reading, so label it honestly.
                AlmanacStat(ProgressTracking.baseline(activity, history)?.let(::formatQuantityLabel) ?: "—",
                    if (activity.startingValue == null) "FIRST" else "START", Modifier.weight(1f))
                AlmanacStat(activity.target?.let(::formatQuantityLabel) ?: "—", "GOAL", Modifier.weight(1f))
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AlmanacStat("${formatQuantityLabel(total)}", "LAST 28 DAYS", Modifier.weight(1f))
                AlmanacStat("${inWindow.size}", "DAYS LOGGED", Modifier.weight(1f))
                AlmanacStat("${formatQuantityLabel(best)}", "BEST DAY", Modifier.weight(1f))
            }
            if (history.isEmpty()) Text("No entries yet — log the first entry from the Activities screen.", style = MaterialTheme.typography.bodySmall)
            else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Activity progression", style = MaterialTheme.typography.titleMedium)
                if (directional) ActivityTrend(activity, history) else ExerciseTrace(activity, history.take(14))
                Text("Entries", style = MaterialTheme.typography.titleMedium)
                history.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Date seal: two-line month / day stamp.
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(entry.date.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(entry.date.format(DateTimeFormatter.ofPattern("d", Locale.getDefault())),
                                style = AlmanacType.monoData, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${formatQuantityLabel(entry.quantity)} ${activity.unit}", style = AlmanacType.monoData, color = MaterialTheme.colorScheme.onSurface)
                            entry.note?.let { note ->
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.padding(top = 4.dp)) {
                                    Text(note, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                        IconButton(onClick = { onLogFor(entry.date) }) {
                            Icon(Icons.Outlined.Edit, "Edit ${activity.name} entry for ${entry.date}")
                        }
                    }
                }
            }
            TextButton(enabled = !vm.busy.collectAsState().value, onClick = onDelete) {
                Text("Delete activity", color = MaterialTheme.colorScheme.error) }
            Text("History sits alongside habit consistency in Analytics.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}
