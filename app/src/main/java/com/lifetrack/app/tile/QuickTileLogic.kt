package com.lifetrack.app.tile

import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.domain.Analytics
import java.time.LocalDate

sealed interface QuickTileAction {
    data object OpenLockedApp : QuickTileAction
    data class OpenActiveSession(val sessionUuid: String, val title: String) : QuickTileAction
    data class CompleteHabit(val habitId: Long, val habitName: String) : QuickTileAction
    data object OpenFocusTimer : QuickTileAction
}

data class QuickTileState(
    val label: String,
    val subtitle: String,
    val isActive: Boolean,
    val action: QuickTileAction
)

/**
 * Pure Quick Settings Tile state resolver so tile behavior is 100% unit-testable.
 * Never leaks habit names or session titles when [appLockEnabled] is true.
 */
object QuickTileLogic {
    fun resolve(
        appLockEnabled: Boolean,
        habits: List<Habit>,
        logs: List<HabitLog>,
        pauses: List<HabitPause>,
        sessions: List<GoalSession>,
        today: LocalDate
    ): QuickTileState {
        if (appLockEnabled) {
            return QuickTileState(
                label = "LifeTrack",
                subtitle = "Locked — tap to open",
                isActive = false,
                action = QuickTileAction.OpenLockedApp
            )
        }
        val activeSession = sessions.firstOrNull {
            GoalSessionStatus.fromStored(it.status) == GoalSessionStatus.IN_PROGRESS
        }
        if (activeSession != null) {
            return QuickTileState(
                label = "Focus active",
                subtitle = activeSession.title.take(28),
                isActive = true,
                action = QuickTileAction.OpenActiveSession(activeSession.uuid, activeSession.title)
            )
        }
        val todayLogs = logs.filter { it.date == today }.associateBy { it.habitId }
        val nextDue = habits
            .filter { !it.isArchived && Analytics.dueOn(it, today, pauses) }
            .sortedBy { it.sortOrder }
            .firstOrNull { todayLogs[it.id]?.status != LogStatus.COMPLETED }
        if (nextDue != null) {
            return QuickTileState(
                label = nextDue.name.take(22),
                subtitle = "Tap to complete",
                isActive = false,
                action = QuickTileAction.CompleteHabit(nextDue.id, nextDue.name)
            )
        }
        return QuickTileState(
            label = "All done",
            subtitle = "Tap to start focus",
            isActive = true,
            action = QuickTileAction.OpenFocusTimer
        )
    }
}
