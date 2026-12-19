package com.lifetrack.app.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifetrack.app.data.AppSettings
import com.lifetrack.app.data.BackupFileKind
import com.lifetrack.app.data.FreezeUsage
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitRepository
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.HabitPause
import com.lifetrack.app.data.WorkoutActivity
import com.lifetrack.app.data.ActivityEntry
import com.lifetrack.app.data.CheckInUndo
import com.lifetrack.app.data.DailyReflection
import com.lifetrack.app.data.AchievementAcknowledgment
import com.lifetrack.app.data.StreakProtection
import com.lifetrack.app.domain.Achievements
import com.lifetrack.app.reminder.BackupReminderScheduler
import com.lifetrack.app.reminder.DailyCheckInReminderScheduler
import com.lifetrack.app.reminder.DailyReminderStore
import com.lifetrack.app.reminder.HabitReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class LifeTrackState(
    val habits: List<Habit> = emptyList(),
    val logs: List<HabitLog> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val freezes: List<FreezeUsage> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val loaded: Boolean = false,
    val pauses: List<HabitPause> = emptyList(),
    val activities: List<WorkoutActivity> = emptyList(),
    val activityEntries: List<ActivityEntry> = emptyList(),
    val streakProtections: List<StreakProtection> = emptyList(),
    val reflections: List<DailyReflection> = emptyList(),
    val loadError: String? = null
)

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class CheckedIn(val habitId: Long, val day: Long) : UiEvent
    data class Undoable(val text: String, val token: Long) : UiEvent
    data object DataReset : UiEvent
}

@HiltViewModel
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class HabitViewModel @Inject constructor(
    private val repository: HabitRepository,
    private val dailyReminderStore: DailyReminderStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    private val date = MutableStateFlow(LocalDate.now())
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    private val mutationMutex = Mutex()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _operationError = MutableStateFlow<String?>(null)
    val operationError = _operationError.asStateFlow()
    private val _importKind = MutableStateFlow<BackupFileKind?>(null)
    val importKind: StateFlow<BackupFileKind?> = _importKind.asStateFlow()
    val events = _events.asSharedFlow()
    /** Stays true after a reset until real data exists again, so Today can show the fresh-start empty state. */
    private val _wasReset = MutableStateFlow(false)
    val wasReset: StateFlow<Boolean> = _wasReset.asStateFlow()
    private val reload = MutableStateFlow(0)
    private val undoHistory = linkedMapOf<Long, CheckInUndo>()
    private var undoSequence = 0L
    val state = reload.flatMapLatest { combine(repository.habits, repository.logs, repository.settings, repository.freezes, date) {
            habits, logs, settings, freezes, today ->
        LifeTrackState(habits, logs, settings, freezes, today, loaded = true)
    }.combine(repository.pauses) { current, pauses -> current.copy(pauses = pauses) }
        .combine(repository.activities) { current, activities -> current.copy(activities = activities) }
        .combine(repository.activityEntries) { current, entries -> current.copy(activityEntries = entries) }
        .combine(repository.streakProtections) { current, protections -> current.copy(streakProtections = protections) }
        .combine(repository.reflections) { current, reflections -> current.copy(reflections = reflections) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(LifeTrackState(loadError = "Your local data could not be opened. Retry or restart the app; do not clear storage."))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LifeTrackState())

    init {
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                refreshToday()
                delay(30_000)
            }
        }
    }

    fun refreshToday() { date.value = LocalDate.now() }
    fun retryLoading() { reload.value++ }
    fun clearOperationError() { _operationError.value = null }

    private fun perform(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutationMutex.withLock {
                _operationError.value = null
                _busy.value = true
                try { block() }
                catch (exception: CancellationException) { throw exception }
                catch (exception: Exception) {
                    val message = when (exception) {
                        is IllegalArgumentException, is IllegalStateException -> exception.message ?: "The change could not be saved."
                        is java.io.IOException, is SecurityException -> "The file could not be accessed. Choose a writable location and try again."
                        else -> "The operation could not be completed. Please try again."
                    }
                    _operationError.value = message
                    _events.emit(UiEvent.Message(message))
                }
                finally { _busy.value = false }
            }
        }
    }

    fun saveHabit(habit: Habit, onSaved: (Long) -> Unit = {}) = perform {
        val id = repository.saveHabit(habit)
        if (habit.id == 0L) _wasReset.value = false
        _events.emit(UiEvent.Message("Habit saved"))
        onSaved(id)
    }

    fun archiveHabit(id: Long, archive: Boolean) = perform {
        repository.archiveHabit(id, archive)
        _events.emit(UiEvent.Message(if (archive) "Habit archived. Its history is safe." else "Habit restored"))
    }

    fun deleteHabit(id: Long, onDeleted: () -> Unit = {}) = perform {
        repository.deleteHabit(id)
        _events.emit(UiEvent.Message("Habit and its history deleted"))
        onDeleted()
    }

    fun reorderHabits(ids: List<Long>) = perform { repository.reorderHabits(ids) }

    fun setLog(id: Long, date: LocalDate, status: LogStatus, note: String? = null, onSaved: () -> Unit = {}) = perform {
        val newlyCompleted = repository.setLog(id, date, status, note)
        if (newlyCompleted) {
            val habit = state.value.habits.firstOrNull { it.id == id }
            val day = habit?.let { ChronoUnit.DAYS.between(it.startDate, date) + 1 } ?: 0
            _events.emit(UiEvent.CheckedIn(id, day))
        } else _events.emit(UiEvent.Message(if (status == LogStatus.SKIPPED) "Skipped. Your chain is protected." else "Check-in saved"))
        onSaved()
    }

    fun setProgress(id: Long, date: LocalDate, progress: Int, note: String? = null, onSaved: () -> Unit = {}) = perform {
        val newlyCompleted = repository.setProgress(id, date, progress, note)
        if (newlyCompleted) {
            val day = state.value.habits.firstOrNull { it.id == id }?.let { ChronoUnit.DAYS.between(it.startDate, date) + 1 } ?: 0
            _events.emit(UiEvent.CheckedIn(id, day))
        } else _events.emit(UiEvent.Message("Progress saved"))
        onSaved()
    }

    fun incrementProgress(id: Long, date: LocalDate, percent: Int? = null) = perform {
        if (repository.incrementProgress(id, date, percent)) {
            val day = state.value.habits.firstOrNull { it.id == id }?.let { ChronoUnit.DAYS.between(it.startDate, date) + 1 } ?: 0
            _events.emit(UiEvent.CheckedIn(id, day))
        } else _events.emit(UiEvent.Message("Progress saved"))
    }

    fun quickCheckIn(id: Long, date: LocalDate) = perform {
        val undo = repository.toggleCompletion(id, date)
        val token = ++undoSequence
        undoHistory[token] = undo
        while (undoHistory.size > 20) undoHistory.remove(undoHistory.keys.first())
        val completed = undo.after?.status == LogStatus.COMPLETED
        if (completed && undo.before?.status != LogStatus.COMPLETED) {
            val day = state.value.habits.firstOrNull { it.id == id }?.let { ChronoUnit.DAYS.between(it.startDate, date) + 1 } ?: 0
            _events.emit(UiEvent.CheckedIn(id, day))
        }
        _events.emit(UiEvent.Undoable(if (completed) "Check-in saved" else "Completion undone; your note is safe", token))
    }

    /** Idempotent trigger-based completion for NFC tags / deep links (never undoes completed work). */
    fun quickCheckInFromTrigger(habitId: Long) = perform {
        val today = state.value.today
        val newlyCompleted = repository.completeHabit(habitId, today)
        val name = state.value.habits.firstOrNull { it.id == habitId }?.name ?: "Habit"
        if (newlyCompleted) {
            val day = state.value.habits.firstOrNull { it.id == habitId }?.let { ChronoUnit.DAYS.between(it.startDate, today) + 1 } ?: 0
            _events.emit(UiEvent.CheckedIn(habitId, day))
            _events.emit(UiEvent.Message("Checked in: $name"))
        } else {
            _events.emit(UiEvent.Message("$name is already completed today"))
        }
    }

    fun undoCheckIn(token: Long) = perform {
        val receipt = undoHistory[token] ?: throw IllegalArgumentException("This undo is no longer available.")
        repository.undoCheckIn(receipt)
        undoHistory.remove(token)
        _events.emit(UiEvent.Message("Previous check-in restored"))
    }

    fun clearLog(id: Long, date: LocalDate, onSaved: () -> Unit = {}) = perform {
        repository.clearLog(id, date)
        _events.emit(UiEvent.Message("Check-in cleared"))
        onSaved()
    }

    fun freeze(id: Long, date: LocalDate, note: String? = null, onSaved: () -> Unit = {}) = perform {
        repository.useFreeze(id, date, note)
        _events.emit(UiEvent.Message("Streak protected with this month's freeze"))
        onSaved()
    }

    fun setStreakProtection(id: Long, date: LocalDate, protectChain: Boolean) = perform {
        repository.setStreakProtection(id, date, protectChain)
        _events.emit(UiEvent.Message(if (protectChain) "Partial day protected — your chain continues"
            else "Partial day recorded — the chain breaks here"))
    }

    fun clearStreakProtection(id: Long, date: LocalDate) = perform {
        repository.clearStreakProtection(id, date)
        _events.emit(UiEvent.Message("Streak decision removed — the policy decides again"))
    }

    fun setReflection(date: LocalDate, mood: Int?, journal: String?) = perform {
        repository.setReflection(date, mood, journal)
        _events.emit(UiEvent.Message("Reflection saved"))
    }

    fun clearReflection(date: LocalDate) = perform {
        repository.clearReflection(date)
        _events.emit(UiEvent.Message("Reflection removed"))
    }

    /** Derived achievement state over canonical data, recomputed whenever any input changes
     *  (including the day rolling over — `date` refreshes every 30 seconds and at resume). */
    val achievements: StateFlow<List<Achievements.Progress>> = combine(
        repository.habits, repository.logs, repository.pauses, repository.activities,
        repository.activityEntries, repository.reflections, repository.streakProtections,
        repository.achievementAcknowledgments, date
    ) { values ->
        val habits = values[0] as List<Habit>
        val logs = values[1] as List<HabitLog>
        val pauses = values[2] as List<HabitPause>
        val activities = values[3] as List<WorkoutActivity>
        val entries = values[4] as List<ActivityEntry>
        val reflections = values[5] as List<DailyReflection>
        val protections = values[6] as List<StreakProtection>
        val acknowledgments = values[7] as List<AchievementAcknowledgment>
        val today = values[8] as LocalDate
        Achievements.evaluate(Achievements.Inputs(
            habits = habits, logs = logs, pauses = pauses, protections = protections,
            activities = activities, activityEntries = entries,
            reflections = reflections, acknowledgments = acknowledgments, today = today
        ))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val achievementAcknowledgments: StateFlow<List<AchievementAcknowledgment>> =
        repository.achievementAcknowledgments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Session state for the celebration flow: the first evaluation silently marks milestones that
    // predate the celebrations feature as seen; everything earned afterwards celebrates once.
    // Both flags are written from perform (main) and read from the Default-dispatcher driver.
    @Volatile private var achievementsSeeded = false
    private val celebratedThisSession = mutableSetOf<String>()
    /** True while a reset/import transaction is mid-flight and flows are re-emitting transitional
     *  data: the driver skips entirely, because a stale achieved-but-unacknowledged milestone in
     *  those emissions must never celebrate or re-persist its acknowledgment row. */
    @Volatile private var celebrationSuppressed = false
    private val _achievementCelebration = MutableSharedFlow<Achievements.Progress>(extraBufferCapacity = 4)
    val achievementCelebration = _achievementCelebration.asSharedFlow()

    init {
        // Celebration driver: milestones earned after the celebrations feature was introduced
        // fire exactly one acknowledgment + one celebration; milestones that predate the feature
        // are marked seen quietly on the first evaluation (no fabricated unlock events).
        viewModelScope.launch(Dispatchers.Default) {
            achievements.collect { list ->
                if (celebrationSuppressed) return@collect
                val newlyEarned = list.filter {
                    it.achieved && !it.acknowledged && celebratedThisSession.add(it.definition.id)
                }
                if (newlyEarned.isEmpty()) return@collect
                if (!achievementsSeeded) {
                    achievementsSeeded = true
                    newlyEarned.forEach { repository.acknowledgeAchievement(it.definition.id) }
                } else {
                    newlyEarned.forEach { progress ->
                        // A reset may have begun while this emission was in flight: the
                        // mid-emission re-check keeps a wiped journey from celebrating or
                        // re-persisting an acknowledgment row into the fresh database.
                        if (celebrationSuppressed) return@forEach
                        repository.acknowledgeAchievement(progress.definition.id)
                        _achievementCelebration.tryEmit(progress)
                    }
                }
            }
        }
    }

    fun acknowledgeAchievement(achievementId: String) = perform {
        repository.acknowledgeAchievement(achievementId)
    }

    fun updateSettings(settings: AppSettings) = perform { repository.updateSettings(settings) }

    fun saveActivity(activity: WorkoutActivity, onSaved: (WorkoutActivity) -> Unit = {}) = perform {
        val saved = repository.saveActivity(activity)
        _events.emit(UiEvent.Message(if (activity.id == 0L) "Activity ready — log the first session" else "Activity updated"))
        onSaved(saved)
    }

    fun deleteActivity(id: Long, onSaved: () -> Unit = {}) = perform {
        repository.deleteActivity(id)
        _events.emit(UiEvent.Message("Activity and its history deleted"))
        onSaved()
    }

    fun setActivityEntry(activityId: Long, date: LocalDate, quantity: Double, note: String? = null, onSaved: () -> Unit = {}) = perform {
        repository.setActivityEntry(activityId, date, quantity, note)
        _events.emit(UiEvent.Message("Activity entry saved"))
        onSaved()
    }

    fun clearActivityEntry(activityId: Long, date: LocalDate, onSaved: () -> Unit = {}) = perform {
        repository.clearActivityEntry(activityId, date)
        _events.emit(UiEvent.Message("Activity entry cleared"))
        onSaved()
    }

    val dailyReminderMinutes: StateFlow<Int?> = dailyReminderStore.minutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setDailyReminder(minutesOfDay: Int?) = perform {
        dailyReminderStore.set(minutesOfDay)
        DailyCheckInReminderScheduler.sync(appContext, minutesOfDay)
        _events.emit(UiEvent.Message(if (minutesOfDay == null) "Daily reminder turned off" else "Daily reminder scheduled"))
    }

    fun export(uri: Uri, password: CharArray? = null, onSaved: () -> Unit = {}) = perform {
        try {
            repository.exportTo(uri, password)
            _events.emit(UiEvent.Message("Backup exported. Keep a copy somewhere safe."))
            onSaved()
        } finally { password?.fill('\u0000') }
    }
    /** Inspect the selected file without modifying the database or prompting for credentials. */
    fun inspectImport(uri: Uri) {
        _importKind.value = null
        perform { _importKind.value = repository.inspectBackup(uri) }
    }

    fun clearImportInspection() {
        _importKind.value = null
        _operationError.value = null
    }

    fun mergeImport(uri: Uri, password: CharArray? = null, onSaved: () -> Unit = {}) = perform {
        achievementsSeeded = false
        celebratedThisSession.clear()
        try {
            val summary = repository.mergeFrom(uri, password)
            undoHistory.clear()
            _wasReset.value = false
            _events.emit(UiEvent.Message(summary.toUserMessage()))
            onSaved()
        } finally { password?.fill('\u0000') }
    }

    fun isDatabaseVaultEnabled(): Boolean = repository.isDatabaseVaultEnabled()

    fun toggleDatabaseVault(enable: Boolean, onResult: (com.lifetrack.app.data.VaultResult) -> Unit) = perform {
        val result = repository.toggleDatabaseVault(enable)
        when (result) {
            is com.lifetrack.app.data.VaultResult.Success -> _events.emit(UiEvent.Message(result.message))
            is com.lifetrack.app.data.VaultResult.Failure -> _operationError.value = result.reason
        }
        onResult(result)
    }

    fun import(uri: Uri, password: CharArray? = null, onSaved: () -> Unit = {}) = perform {
        // Seed flags move BEFORE the restore: the post-commit flow re-emission must run in
        // seed mode (silent acknowledgments), never in celebrate mode, or a restored earned
        // milestone whose ack row is missing could celebrate as if newly earned.
        achievementsSeeded = false
        celebratedThisSession.clear()
        try {
            repository.importFrom(uri, password)
            undoHistory.clear()
            _wasReset.value = false
            _events.emit(UiEvent.Message("Backup restored successfully"))
            onSaved()
        } finally { password?.fill('\u0000') }
    }

    fun exportCsv(uri: Uri) = perform {
        repository.exportCsvTo(uri)
        _events.emit(UiEvent.Message("CSV exported. It is a spreadsheet copy, not a backup."))
    }

    /** Room flows re-emit when the transaction commits, so LifeTrackApplication refreshes the widgets without an explicit call. */
    fun resetAllData() = perform {
        // Suppress the celebration driver BEFORE the erase: the flows re-emit transitional data
        // as the tables commit, and a stale achieved-but-unacknowledged milestone in those
        // emissions must never celebrate or re-persist its acknowledgment row. Celebrate mode
        // stays on (a reset restarts the journey — re-earned milestones celebrate again), and
        // the driver resumes once the erase block completes: the only post-commit emission of a
        // reset is the settled fresh state, where nothing is achieved.
        celebrationSuppressed = true
        achievementsSeeded = true
        celebratedThisSession.clear()
        try {
            val habitIds = repository.resetAllData()
            // The erase is committed at this point, so DataReset fires first and post-commit
            // cleanup trouble must not report the erase itself as failed.
            _events.emit(UiEvent.DataReset)
            val cleanupFailed = try {
                dailyReminderStore.set(null)
                DailyCheckInReminderScheduler.sync(appContext, null)
                BackupReminderScheduler.sync(appContext, false)
                HabitReminderScheduler.cancelNotifications(appContext, habitIds)
                false
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { true }
            undoHistory.clear()
            _events.emit(UiEvent.Message(if (cleanupFailed) "Your data was erased, but reminder cleanup failed. Restart the app to finish it." else "LifeTrack was reset"))
            _wasReset.value = true
        } finally {
            // A failed reset must not leave the driver suppressed for the whole session.
            celebrationSuppressed = false
        }
    }
}
