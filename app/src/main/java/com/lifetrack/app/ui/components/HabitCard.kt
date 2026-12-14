package com.lifetrack.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.ui.AlmanacType
import com.lifetrack.app.ui.almanacColors

fun habitColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }
    .getOrDefault(Color(0xFF477A60))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CheckInButton(
    status: LogStatus?,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    label: String = "Habit",
    actionLabel: String? = null,
    progressFraction: Float? = null
) {
    val haptic = LocalHapticFeedback.current
    val preferences = LocalUiPreferences.current
    val almanac = almanacColors()
    // Status seals: done = sage fill, skipped = amber wash with ochre dash,
    // missed = terracotta wash with cross, partial = sunken fill with sage ring,
    // unmarked = white seal with hairline ring, rest = dashed hairline seal.
    val sage = MaterialTheme.colorScheme.secondary
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val target = when (status) {
        LogStatus.COMPLETED -> sage
        LogStatus.SKIPPED -> MaterialTheme.colorScheme.tertiaryContainer
        LogStatus.FAILED -> almanac.terracottaWash
        LogStatus.IN_PROGRESS -> MaterialTheme.colorScheme.surfaceVariant
        null -> MaterialTheme.colorScheme.surface
    }
    val background by animateColorAsState(target, animationSpec = if (preferences.animationsEnabled) tween(220) else snap(), label = "checkFill")
    val scale by animateFloatAsState(if (preferences.animationsEnabled && status == LogStatus.COMPLETED) 1.05f else 1f,
        animationSpec = if (preferences.animationsEnabled) tween(180) else snap(), label = "checkScale")
    val foreground = if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant else when (status) {
        LogStatus.COMPLETED -> Color.White
        LogStatus.FAILED -> almanac.terracotta
        LogStatus.SKIPPED -> MaterialTheme.colorScheme.tertiary
        LogStatus.IN_PROGRESS -> MaterialTheme.colorScheme.onSurface
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when (status) {
        LogStatus.IN_PROGRESS -> sage
        null -> almanac.glassRimTop
        else -> Color.Transparent
    }
    val borderWidth = if (status == LogStatus.IN_PROGRESS || status == null) 1.5.dp else 0.dp
    Box(
        modifier.size(52.dp).scale(scale).clip(CircleShape)
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    status == LogStatus.COMPLETED -> Color.Transparent
                    status == null -> if (almanac.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
                    else -> background
                }
            )
            .then(
                if (!enabled) Modifier.drawBehind {
                    val stroke = 1.dp.toPx()
                    drawCircle(
                        color = hairline,
                        radius = (size.minDimension - stroke) / 2f,
                        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                    )
                } else if (status != LogStatus.COMPLETED) Modifier.border(borderWidth, borderColor, CircleShape) else Modifier
            )
            .semantics {
                contentDescription = label
                stateDescription = when (status) {
                LogStatus.COMPLETED -> "Completed"
                LogStatus.SKIPPED -> "Skipped, streak protected"
                LogStatus.FAILED -> "Missed"
                LogStatus.IN_PROGRESS -> "In progress" + (progressFraction?.let { ", ${(it.coerceIn(0f, 1f) * 100).toInt()} percent" } ?: "")
                null -> if (enabled) "Not checked in" else "Check-in unavailable"
            } }
            .combinedClickable(
                interactionSource = null, indication = LocalIndication.current,
                enabled = enabled, role = Role.Button,
                hapticFeedbackEnabled = false,
                onClickLabel = actionLabel ?: if (status == LogStatus.COMPLETED) "Undo completion" else "Complete habit",
                // Long-press opens the full log editor (any status + note), not just a skip.
                onLongClickLabel = "Edit check-in and note",
                onClick = { if (preferences.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
                onLongClick = { if (preferences.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongClick() }
            ), contentAlignment = Alignment.Center
    ) {
        if (status == LogStatus.COMPLETED && enabled) {
            StudioOrb3D(
                size = 52.dp,
                topColor = Color(0xFF5CFFB9),
                midColor = Color(0xFF10B981),
                deepColor = Color(0xFF053B28)
            ) {
                Icon(Icons.Rounded.Check, "Completed", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        } else {
            if (status == LogStatus.IN_PROGRESS && progressFraction != null) {
                CircularProgressIndicator(progress = { progressFraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize().padding(3.dp),
                    color = sage, strokeWidth = 2.5.dp, trackColor = sage.copy(alpha = .18f))
            }
            when (status) {
                LogStatus.COMPLETED -> Icon(Icons.Rounded.Check, "Completed", tint = foreground, modifier = Modifier.size(26.dp))
                LogStatus.SKIPPED -> Icon(Icons.Rounded.Remove, "Skipped", tint = foreground)
                LogStatus.FAILED -> Icon(Icons.Rounded.Close, "Missed", tint = foreground)
                LogStatus.IN_PROGRESS -> Text("+", color = foreground, fontSize = 26.sp, fontWeight = FontWeight.Light)
                null -> Text("+", color = foreground, fontSize = 26.sp, fontWeight = FontWeight.Light)
            }
        }
    }
}

@Composable
fun HabitCard(
    habit: Habit,
    dayLabel: String,
    status: LogStatus?,
    stackLabel: String?,
    onOpen: () -> Unit,
    onCheckIn: () -> Unit,
    onLongCheckIn: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: (@Composable () -> Unit)? = null,
    quickActions: (@Composable () -> Unit)? = null,
    checkInEnabled: Boolean = true,
    progress: Int = 0,
    nudged: Boolean = false,
    scheduleNote: String? = null
) {
    val accent = habitColor(habit.colorHex)
    val almanac = almanacColors()
    val rimAccent = when {
        nudged -> almanac.gold
        status == LogStatus.COMPLETED -> almanac.emerald
        else -> null
    }
    val cardTint = when {
        status == LogStatus.COMPLETED && almanac.isDark -> Color(0xB310211B)
        status == LogStatus.COMPLETED -> Color(0xEBFFFFFF)
        else -> null
    }
    LiquidGlassCard(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        tint = cardTint,
        rimAccent = rimAccent,
        borderWidth = if (nudged) 1.75.dp else 1.dp
    ) {
        BoxWithConstraints {
            val compact = maxWidth < 340.dp
            Row(
                Modifier.padding(if (compact) PaddingValues(12.dp) else PaddingValues(horizontal = 15.dp, vertical = 14.dp)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
            ) {
                if (dragHandle != null) dragHandle()
                if (!compact) {
                    val topTint = Color(
                        red = (accent.red * 0.65f + 0.35f).coerceIn(0f, 1f),
                        green = (accent.green * 0.65f + 0.35f).coerceIn(0f, 1f),
                        blue = (accent.blue * 0.65f + 0.35f).coerceIn(0f, 1f)
                    )
                    val deepTint = Color(
                        red = (accent.red * 0.32f).coerceIn(0f, 1f),
                        green = (accent.green * 0.32f).coerceIn(0f, 1f),
                        blue = (accent.blue * 0.32f).coerceIn(0f, 1f)
                    )
                    StudioOrb3D(
                        size = 44.dp,
                        topColor = topTint,
                        midColor = accent,
                        deepColor = deepTint,
                        modifier = Modifier.clearAndSetSemantics {}
                    ) {
                        Text(habit.icon, fontSize = 20.sp)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (compact) Text(habit.icon, fontSize = 20.sp, modifier = Modifier.widthIn(max = 28.dp).clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Clip)
                        Text(habit.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text("$dayLabel · ${habit.category}", style = MaterialTheme.typography.labelMedium,
                        color = if (status == LogStatus.COMPLETED) almanac.emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                    scheduleNote?.let { note -> Text(note, style = AlmanacType.monoData, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (habit.targetCount > 1) {
                        val frac = (progress.toFloat() / habit.targetCount.coerceAtLeast(1)).coerceIn(0f, 1f)
                        Text("$progress / ${habit.targetCount} ${habit.targetUnit}",
                            style = AlmanacType.monoData, color = almanac.emerald)
                        LuminousProgressBar(
                            progress = frac,
                            startColor = almanac.sapphire,
                            endColor = almanac.emerald,
                            height = 6.dp
                        )
                    }
                    if (!stackLabel.isNullOrBlank()) Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        // onTertiaryContainer keeps the small caps text at AA contrast in light mode
                        // (raw tertiary reads 3.0:1 on paper); the container pair passes both modes.
                        Text("ANCHOR:", style = AlmanacType.monoCaption, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text("After $stackLabel", style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    else if (!habit.description.isNullOrBlank()) Text(habit.description.orEmpty(), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (quickActions != null) quickActions()
                CheckInButton(status, checkInEnabled, onCheckIn, onLongCheckIn, accent = accent, label = habit.name,
                    actionLabel = if (habit.targetCount > 1 && status != LogStatus.COMPLETED) "Add 1 ${habit.targetUnit}" else null,
                    progressFraction = if (habit.targetCount > 1) progress.toFloat() / habit.targetCount else null)
            }
        }
    }
}
