package com.lifetrack.app.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifetrack.app.audio.FocusAudioPlayer
import com.lifetrack.app.audio.FocusSoundMode
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.domain.FocusTimerEngine
import com.lifetrack.app.domain.FocusTimerMode
import com.lifetrack.app.domain.HabitCreditPlan
import com.lifetrack.app.domain.PomodoroPhase
import com.lifetrack.app.ui.components.GlassPillBadge
import com.lifetrack.app.ui.components.GlowingProgressRing
import com.lifetrack.app.ui.components.LiquidGlassCanvas
import com.lifetrack.app.ui.components.LiquidGlassCard
import com.lifetrack.app.ui.components.StudioOrb3D
import com.lifetrack.app.ui.components.goalsAmbientOrbs
import kotlinx.coroutines.delay

/**
 * OLED Liquid-Glass Focus Timer with Pomodoro, Countdown, and Stopwatch modes, optional ultra-dim
 * Always-On Display (AOD) burn-in-safe clock face, procedural offline AudioTrack synthesizer
 * (brown noise, pink noise, binaural beats), and opt-in habit auto-credit when finishing a linked
 * Study Session.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FocusTimerScreen(
    sessionUuid: String? = null,
    vm: SessionViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val almanac = almanacColors()
    val activity = LocalActivity.current as? Activity
    val busy by vm.busy.collectAsStateWithLifecycle()

    var timerState by remember { mutableStateOf(FocusTimerEngine.initial(FocusTimerMode.POMODORO, 25)) }
    var soundMode by remember { mutableStateOf(FocusSoundMode.OFF) }
    var volume by remember { mutableFloatStateOf(0.45f) }
    var linkedCredits by remember { mutableStateOf<List<HabitCreditPlan>>(emptyList()) }
    val selectedCreditIds = remember { mutableStateListOf<Long>() }
    val sessionDetail by vm.detail.collectAsStateWithLifecycle()

    val audioPlayer = remember { FocusAudioPlayer() }

    LaunchedEffect(sessionUuid) {
        if (!sessionUuid.isNullOrBlank()) {
            vm.selectSession(sessionUuid)
        }
    }

    val activeSession = sessionDetail?.takeIf { !sessionUuid.isNullOrBlank() && it.uuid == sessionUuid }

    LaunchedEffect(activeSession?.uuid, activeSession?.goalId, timerState.totalFocusSeconds / 60) {
        val sess = activeSession
        if (sess != null && sess.goalId != null) {
            val mins = maxOf(1, timerState.totalFocusSeconds / 60)
            val plans = vm.linkedHabitCreditPlans(sess, mins)
            linkedCredits = plans
            if (selectedCreditIds.isEmpty() && plans.isNotEmpty()) {
                selectedCreditIds.addAll(plans.map { it.habitId })
            }
        } else {
            linkedCredits = emptyList()
        }
    }

    // 1-second timer tick loop
    LaunchedEffect(timerState.isRunning) {
        while (timerState.isRunning) {
            delay(1_000L)
            timerState = FocusTimerEngine.tick(timerState)
        }
    }

    // Keep screen on during active focus or AOD clock mode
    DisposableEffect(timerState.isRunning, timerState.aodMode) {
        val keepOn = timerState.isRunning || timerState.aodMode
        if (keepOn) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (keepOn) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Synchronize procedural AudioTrack engine with UI controls
    LaunchedEffect(soundMode, timerState.isRunning) {
        if (soundMode != FocusSoundMode.OFF && timerState.isRunning) {
            audioPlayer.start(soundMode, volume)
        } else {
            audioPlayer.stop()
        }
    }
    LaunchedEffect(volume) {
        audioPlayer.updateVolume(volume)
    }
    DisposableEffect(Unit) {
        onDispose { audioPlayer.release() }
    }

    // Ultra-dim OLED Always-On Display (AOD) Clock Face with periodic pixel shift
    if (timerState.aodMode) {
        val shift = FocusTimerEngine.aodShiftDp(timerState.elapsedSeconds / 60)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { timerState = FocusTimerEngine.toggleAod(timerState) }
                .semantics { contentDescription = "Always-on display mode. Tap anywhere to return." },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.offset(x = shift.first.dp, y = shift.second.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (timerState.mode == FocusTimerMode.POMODORO) timerState.phase.label.uppercase()
                    else timerState.mode.label.uppercase(),
                    style = AlmanacType.labelCaps,
                    color = Color(0xFF475569)
                )
                Text(
                    text = FocusTimerEngine.formatClock(timerState.remainingSeconds),
                    style = AlmanacType.monoData.copy(fontSize = 68.sp, fontWeight = FontWeight.Light),
                    color = Color(0xFF64748B)
                )
                if (activeSession != null) {
                    Text(
                        text = activeSession.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF334155),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = if (soundMode != FocusSoundMode.OFF && timerState.isRunning) {
                        "${soundMode.label} playing · Tap to wake"
                    } else {
                        "OLED burn-in safe · Tap anywhere to wake"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF334155)
                )
            }
        }
        return
    }

    val ringStart = when {
        timerState.mode == FocusTimerMode.POMODORO && timerState.phase == PomodoroPhase.BREAK -> almanac.emerald
        timerState.targetReached -> almanac.gold
        else -> almanac.sapphire
    }
    val ringEnd = when {
        timerState.mode == FocusTimerMode.POMODORO && timerState.phase == PomodoroPhase.BREAK -> almanac.sapphire
        timerState.targetReached -> almanac.emerald
        else -> almanac.amethyst
    }

    LiquidGlassCanvas(orbs = goalsAmbientOrbs()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("Focus timer") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { timerState = FocusTimerEngine.toggleAod(timerState) },
                            modifier = Modifier.semantics { contentDescription = "Enter Always-On OLED clock mode" }
                        ) {
                            Icon(Icons.Outlined.Bedtime, contentDescription = null, tint = almanac.amethyst)
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (activeSession != null) {
                    GlassPillBadge(text = "LINKED · ${activeSession.title}", accent = almanac.sapphire)
                }

                // Mode selector
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FocusTimerMode.entries.forEach { mode ->
                        FilterChip(
                            selected = timerState.mode == mode,
                            onClick = { timerState = FocusTimerEngine.switchMode(timerState, mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                // Duration presets for Pomodoro / Countdown
                AnimatedVisibility(visible = timerState.mode != FocusTimerMode.STOPWATCH) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 25, 45, 60, 90).forEach { mins ->
                            FilterChip(
                                selected = timerState.focusDurationMinutes == mins,
                                onClick = { timerState = FocusTimerEngine.setDurationMinutes(timerState, mins) },
                                label = { Text("${mins}m") }
                            )
                        }
                    }
                }

                // Centerpiece Liquid Glass Timer Ring
                LiquidGlassCard(
                    shape = RoundedCornerShape(30.dp),
                    rimAccent = ringStart,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = when {
                                timerState.targetReached -> "SESSION COMPLETE — CONFIRM BELOW"
                                timerState.mode == FocusTimerMode.POMODORO ->
                                    "${timerState.phase.label.uppercase()} · ROUND ${timerState.completedPomodoros + 1}"
                                else -> timerState.mode.label.uppercase()
                            },
                            style = AlmanacType.labelCaps,
                            color = ringStart
                        )
                        GlowingProgressRing(
                            progress = timerState.progressFraction,
                            startColor = ringStart,
                            endColor = ringEnd,
                            centerText = FocusTimerEngine.formatClock(timerState.remainingSeconds),
                            size = 220.dp,
                            strokeWidth = 14.dp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { timerState = FocusTimerEngine.reset(timerState) }
                            ) {
                                Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reset")
                            }
                            StudioOrb3D(
                                size = 72.dp,
                                topColor = if (timerState.isRunning) Color(0xFFFDE68A) else Color(0xFF5CFFB9),
                                midColor = if (timerState.isRunning) Color(0xFFF59E0B) else Color(0xFF12B87A),
                                deepColor = if (timerState.isRunning) Color(0xFF78350F) else Color(0xFF053B28),
                                modifier = Modifier
                                    .clickable {
                                        timerState = FocusTimerEngine.toggleRunning(timerState)
                                        if (timerState.isRunning && activeSession != null &&
                                            GoalSessionStatus.fromStored(activeSession.status) == GoalSessionStatus.PLANNED
                                        ) {
                                            vm.startSession(activeSession.uuid)
                                        }
                                    }
                                    .semantics {
                                        contentDescription = if (timerState.isRunning) "Pause timer" else "Start timer"
                                    }
                            ) {
                                Icon(
                                    imageVector = if (timerState.isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = { timerState = FocusTimerEngine.toggleAod(timerState) }
                            ) {
                                Icon(Icons.Outlined.Bedtime, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AOD")
                            }
                        }
                        if (timerState.completedPomodoros > 0 || timerState.totalFocusSeconds >= 60) {
                            Text(
                                "Focus logged: ${timerState.totalFocusSeconds / 60} min · ${timerState.completedPomodoros} Pomodoro${if (timerState.completedPomodoros == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Offline Synthesizer Focus Audio
                LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.GraphicEq, null, tint = almanac.emerald)
                            Text("Offline Focus Audio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Synthesized live on-device via AudioTrack — zero MP3 downloads or internet needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FocusSoundMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = soundMode == mode,
                                    onClick = { soundMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        if (soundMode != FocusSoundMode.OFF) {
                            Text(
                                soundMode.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = almanac.emerald
                            )
                            Slider(
                                value = volume,
                                onValueChange = { volume = it },
                                valueRange = 0.05f..1f
                            )
                        }
                    }
                }

                // Linked session explicit completion + opt-in Habit Auto-Credit
                if (activeSession != null &&
                    (GoalSessionStatus.fromStored(activeSession.status) == GoalSessionStatus.PLANNED ||
                        GoalSessionStatus.fromStored(activeSession.status) == GoalSessionStatus.IN_PROGRESS)
                ) {
                    LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Finish & credit linked habits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (linkedCredits.isEmpty()) {
                                Text(
                                    "Link quantitative habits to this session's goal to auto-credit them on completion.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                linkedCredits.forEach { plan ->
                                    val checked = plan.habitId in selectedCreditIds
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            if (checked) selectedCreditIds.remove(plan.habitId)
                                            else selectedCreditIds.add(plan.habitId)
                                        },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                if (it) {
                                                    if (plan.habitId !in selectedCreditIds) selectedCreditIds.add(plan.habitId)
                                                } else selectedCreditIds.remove(plan.habitId)
                                            }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(plan.habitName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(
                                                "+${plan.delta} ${plan.unit} (${plan.beforeProgress} → ${plan.afterProgress}/${plan.targetCount})" +
                                                    if (plan.willComplete) " · Completes habit" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = almanac.emerald
                                            )
                                        }
                                    }
                                }
                            }
                            Button(
                                enabled = !busy,
                                onClick = {
                                    audioPlayer.stop()
                                    val minutes = (timerState.totalFocusSeconds / 60).takeIf { it > 0 }
                                    vm.confirmCompletion(
                                        activeSession.uuid,
                                        creditHabitIds = selectedCreditIds.toList(),
                                        creditedMinutesOverride = minutes
                                    )
                                    onBack()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Complete session")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
