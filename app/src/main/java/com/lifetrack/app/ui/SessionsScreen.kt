package com.lifetrack.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import com.lifetrack.app.ui.components.GlassPillBadge
import com.lifetrack.app.ui.components.LiquidGlassCanvas
import com.lifetrack.app.ui.components.LiquidGlassCard
import com.lifetrack.app.ui.components.goalsAmbientOrbs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifetrack.app.data.GoalSessionStatus
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun rememberTimeFormatter(): DateTimeFormatter =
    remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }

/**
 * The sessions overview (Prompt 5): upcoming, in-progress, awaiting-review (a derived read-time
 * state — an unconfirmed session past its end is never auto-completed) and a bounded history.
 * Reached from Goals; no sixth bottom destination.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionsScreen(vm: SessionViewModel = hiltViewModel(), onBack: () -> Unit,
                            onOpenSession: (String) -> Unit, onAdd: () -> Unit,
                            onOpenFocus: (() -> Unit)? = null) {
    val state by vm.overview.collectAsStateWithLifecycle()
    val burnout by vm.burnoutReport.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    val dateFormatter = rememberRowDateFormatter()
    val timeFormatter = rememberTimeFormatter()

    val almanac = almanacColors()
    LiquidGlassCanvas(orbs = goalsAmbientOrbs()) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("Study sessions") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (onOpenFocus != null) {
                        IconButton(onClick = onOpenFocus) {
                            Icon(Icons.Outlined.Timer, contentDescription = "Open focus timer", tint = almanac.emerald)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                containerColor = almanac.sapphire,
                contentColor = Color.White,
                shape = RoundedCornerShape(999.dp),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Schedule session") }
            )
        }
    ) { padding ->
        when {
            !state.loaded -> Unit
            state.upcoming.isEmpty() && state.inProgress.isEmpty() &&
                state.awaitingReview.isEmpty() && state.history.isEmpty() ->
                Column(
                    Modifier.fillMaxSize().padding(padding).padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Outlined.EventNote, contentDescription = null,
                        modifier = Modifier.heightIn(min = 48.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    Text("Schedule focused work time", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Plan study sessions for your goals, get a reminder when they start, and " +
                            "confirm what you actually finished.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                burnout?.let { report ->
                    if (report.risk == com.lifetrack.app.domain.WorkloadRisk.STRETCHED ||
                        report.risk == com.lifetrack.app.domain.WorkloadRisk.OVERCOMMITTED
                    ) {
                        item(key = "burnout-banner") {
                            BurnoutAlertBanner(
                                report = report,
                                enabled = !busy,
                                onRescheduleOverflow = { vm.rescheduleOverflowSessions(report.overflowSessionUuids) }
                            )
                        }
                    }
                }
                if (state.inProgress.isNotEmpty()) {
                    item(key = "in-progress-header") { SectionHeader("In progress") }
                    items(state.inProgress, key = { it.session.uuid }) { SessionCard(it, dateFormatter, timeFormatter, onOpenSession) }
                }
                if (state.awaitingReview.isNotEmpty()) {
                    item(key = "review-header") { SectionHeader("Awaiting review") }
                    items(state.awaitingReview, key = { it.session.uuid }) { SessionCard(it, dateFormatter, timeFormatter, onOpenSession) }
                }
                if (state.upcoming.isNotEmpty()) {
                    item(key = "upcoming-header") { SectionHeader("Upcoming") }
                    items(state.upcoming, key = { it.session.uuid }) { SessionCard(it, dateFormatter, timeFormatter, onOpenSession) }
                }
                if (state.history.isNotEmpty()) {
                    item(key = "history-header") { SectionHeader("Completed history") }
                    items(state.history, key = { it.session.uuid }) { SessionCard(it, dateFormatter, timeFormatter, onOpenSession) }
                }
            }
        }
    }
    }
}

@Composable
internal fun BurnoutAlertBanner(
    report: com.lifetrack.app.domain.BurnoutReport,
    enabled: Boolean,
    onRescheduleOverflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val almanac = almanacColors()
    val accent = if (report.risk == com.lifetrack.app.domain.WorkloadRisk.OVERCOMMITTED) {
        MaterialTheme.colorScheme.error
    } else almanac.gold
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        rimAccent = accent
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = accent)
                Text(
                    if (report.risk == com.lifetrack.app.domain.WorkloadRisk.OVERCOMMITTED) "Overcommitment warning"
                    else "Heavy week ahead",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
            }
            Text(report.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (report.overflowSessionUuids.isNotEmpty()) {
                Button(
                    enabled = enabled,
                    onClick = onRescheduleOverflow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reschedule ${report.overflowSessionUuids.size} overflow session${if (report.overflowSessionUuids.size == 1) "" else "s"} +7 days")
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun SessionCard(card: SessionCardState, dateFormatter: DateTimeFormatter,
                        timeFormatter: DateTimeFormatter, onOpen: (String) -> Unit) {
    val session = card.session
    val state = GoalSessionStatus.fromStored(session.status)
    val stateLabel = when {
        card.bucket == SessionBucket.AWAITING_REVIEW -> "Review needed"
        state == GoalSessionStatus.PARTIAL -> "Partial"
        state == GoalSessionStatus.SKIPPED -> "Skipped"
        state == GoalSessionStatus.COMPLETED -> "Completed"
        state == GoalSessionStatus.IN_PROGRESS -> "In progress"
        state == GoalSessionStatus.CANCELED -> "Canceled"
        else -> "Planned"
    }
    val description = "${session.title}. $stateLabel. Planned " +
        "${session.plannedStartDate.format(dateFormatter)} from " +
        "${session.plannedStartTime.format(timeFormatter)} to ${session.plannedEndTime.format(timeFormatter)}." +
        (card.goalTitle?.let { " Goal: $it." } ?: "") +
        (card.taskTitle?.let { " Task: $it." } ?: "")
    val almanac = almanacColors()
    val isReview = card.bucket == SessionBucket.AWAITING_REVIEW
    val isInProgress = state == GoalSessionStatus.IN_PROGRESS
    val cardTint = when {
        isReview -> if (almanac.isDark) Color(0xCC2A1210) else Color(0xEBFEE2E2)
        isInProgress -> if (almanac.isDark) Color(0xD9111E36) else Color(0xEBDBEAFE)
        else -> null
    }
    val rimAccent = when {
        isReview -> almanac.coral
        isInProgress -> almanac.sapphire
        else -> null
    }
    LiquidGlassCard(
        onClick = { onOpen(session.uuid) },
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        shape = RoundedCornerShape(22.dp),
        tint = cardTint,
        rimAccent = rimAccent
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(session.title, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                SessionStatusBadge(stateLabel, card.bucket == SessionBucket.AWAITING_REVIEW)
            }
            Text(
                "${session.plannedStartDate.format(dateFormatter)} · " +
                    "${session.plannedStartTime.format(timeFormatter)}–${session.plannedEndTime.format(timeFormatter)}",
                style = MaterialTheme.typography.bodyMedium
            )
            card.goalTitle?.let {
                Text("Goal: $it", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            card.taskTitle?.let {
                Text("Task: $it", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (state in setOf(GoalSessionStatus.COMPLETED, GoalSessionStatus.PARTIAL)) {
                val reportedText = session.reportedMinutes?.let { " · $it min reported" } ?: ""
                Text("Started ${session.actualStartAt?.let { "at a recorded time" } ?: "—"} · " +
                    "ended ${session.actualEndAt?.let { "at a recorded time" } ?: "—"}$reportedText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun SessionStatusBadge(label: String, highlight: Boolean) {
    val almanac = almanacColors()
    val accent = when {
        highlight -> almanac.coral
        label == "In progress" -> almanac.sapphire
        label == "Completed" -> almanac.emerald
        label == "Partial" || label == "Partially completed" -> almanac.gold
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    GlassPillBadge(label, accent)
}
