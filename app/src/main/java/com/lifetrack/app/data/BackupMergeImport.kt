package com.lifetrack.app.data

import androidx.room.withTransaction
import com.lifetrack.app.domain.Achievements
import java.time.LocalDate

enum class BackupImportMode { REPLACE_ALL, MERGE_KEEP_EXISTING }

data class BackupMergeSummary(
    val habitsAdded: Int,
    val habitsMatched: Int,
    val logsAdded: Int,
    val activitiesAdded: Int,
    val activityEntriesAdded: Int,
    val reflectionsAdded: Int,
    val goalsAdded: Int,
    val sessionsAdded: Int,
    val alarmsAdded: Int
) {
    fun toUserMessage(): String {
        val parts = mutableListOf<String>()
        if (habitsAdded > 0) parts += "+$habitsAdded habit${if (habitsAdded == 1) "" else "s"}"
        if (logsAdded > 0) parts += "+$logsAdded log${if (logsAdded == 1) "" else "s"}"
        if (activitiesAdded > 0) parts += "+$activitiesAdded activit${if (activitiesAdded == 1) "y" else "ies"}"
        if (activityEntriesAdded > 0) parts += "+$activityEntriesAdded entr${if (activityEntriesAdded == 1) "y" else "ies"}"
        if (reflectionsAdded > 0) parts += "+$reflectionsAdded reflection${if (reflectionsAdded == 1) "" else "s"}"
        if (goalsAdded > 0) parts += "+$goalsAdded goal${if (goalsAdded == 1) "" else "s"}"
        if (sessionsAdded > 0) parts += "+$sessionsAdded session${if (sessionsAdded == 1) "" else "s"}"
        if (alarmsAdded > 0) parts += "+$alarmsAdded alarm${if (alarmsAdded == 1) "" else "s"}"
        return if (parts.isEmpty()) "Merge complete — everything in this backup already exists"
        else "Merged safely: ${parts.joinToString(", ")}"
    }
}

/**
 * Non-destructive, transactional merge import for full LifeTrack backups (formats v1–v14).
 *
 * Guarantees:
 * - Never deletes any existing row.
 * - Never overwrites local [AppSettings] (app lock, theme, preferences stay untouched).
 * - Matches habits by `(name.trim().lowercase(), startDate)`, activities by
 *   `(name.trim().lowercase(), unit.trim().lowercase())`, and goals/phases/milestones/tasks/
 *   sessions/alarms by their permanent canonical UUID.
 * - Repeated merges of the same backup are strictly idempotent.
 */
object BackupMergeImport {

    suspend fun mergeIntoDatabase(db: AppDatabase, normalized: LifeTrackBackup): BackupMergeSummary =
        db.withTransaction {
            val dao = db.dao()
            val goalDao = db.goalDao()
            val sessionDao = db.sessionDao()
            val alarmDao = db.alarmDao()

            // ---- Habits ----
            val existingHabits = dao.allHabits()
            val habitByKey = existingHabits.associateBy { habitKey(it.name, it.startDate) }.toMutableMap()
            val habitIdMap = mutableMapOf<Long, Long>()
            var habitsAdded = 0
            var habitsMatched = 0
            val pendingStackLinks = mutableListOf<Pair<Long, Long>>() // (newHabitId, oldAfterHabitId)

            for (incoming in normalized.habits) {
                val key = habitKey(incoming.name, incoming.startDate)
                val existing = habitByKey[key]
                if (existing != null) {
                    habitIdMap[incoming.id] = existing.id
                    habitsMatched++
                } else {
                    val insertedId = dao.insertHabit(incoming.copy(id = 0, afterHabitId = null))
                    val saved = incoming.copy(id = insertedId, afterHabitId = null)
                    habitByKey[key] = saved
                    habitIdMap[incoming.id] = insertedId
                    habitsAdded++
                    incoming.afterHabitId?.let { parentOldId ->
                        pendingStackLinks += insertedId to parentOldId
                    }
                }
            }

            // Re-link newly added habit stacks only where the mapped parent exists and avoids self-edges.
            for ((newChildId, oldParentId) in pendingStackLinks) {
                val mappedParentId = habitIdMap[oldParentId] ?: continue
                if (mappedParentId == newChildId) continue
                val child = dao.habit(newChildId) ?: continue
                dao.updateHabit(child.copy(afterHabitId = mappedParentId))
            }

            // ---- Habit Logs ----
            val existingLogKeys = dao.allLogs().map { it.habitId to it.date }.toMutableSet()
            var logsAdded = 0
            val logsToInsert = mutableListOf<HabitLog>()
            for (log in normalized.logs) {
                val mappedHabitId = habitIdMap[log.habitId] ?: continue
                val key = mappedHabitId to log.date
                if (existingLogKeys.add(key)) {
                    logsToInsert += log.copy(id = 0, habitId = mappedHabitId)
                    logsAdded++
                }
            }
            if (logsToInsert.isNotEmpty()) dao.insertLogs(logsToInsert)

            // ---- Habit Pauses ----
            val existingPauseKeys = dao.allPauses().map { it.habitId to it.startDate }.toMutableSet()
            val pausesToInsert = mutableListOf<HabitPause>()
            for (pause in normalized.pauses) {
                val mappedHabitId = habitIdMap[pause.habitId] ?: continue
                if (existingPauseKeys.add(mappedHabitId to pause.startDate)) {
                    pausesToInsert += pause.copy(id = 0, habitId = mappedHabitId)
                }
            }
            if (pausesToInsert.isNotEmpty()) dao.insertPauses(pausesToInsert)

            // ---- Streak Protections ----
            val existingProtectionKeys = dao.allStreakProtections().map { it.habitId to it.date }.toMutableSet()
            val protectionsToInsert = mutableListOf<StreakProtection>()
            for (protection in normalized.streakProtections) {
                val mappedHabitId = habitIdMap[protection.habitId] ?: continue
                if (existingProtectionKeys.add(mappedHabitId to protection.date)) {
                    protectionsToInsert += protection.copy(habitId = mappedHabitId)
                }
            }
            if (protectionsToInsert.isNotEmpty()) dao.insertStreakProtections(protectionsToInsert)

            // ---- Freezes ----
            val existingFreezeMonths = dao.allFreezes().map { it.month }.toMutableSet()
            val freezesToInsert = normalized.freezes.filter { existingFreezeMonths.add(it.month) }
            if (freezesToInsert.isNotEmpty()) dao.insertFreezes(freezesToInsert)

            // ---- Activities & Entries ----
            val existingActivities = dao.allActivities()
            val activityByKey = existingActivities.associateBy { activityKey(it.name, it.unit) }.toMutableMap()
            val activityIdMap = mutableMapOf<Long, Long>()
            var activitiesAdded = 0
            for (act in normalized.activities) {
                val key = activityKey(act.name, act.unit)
                val existing = activityByKey[key]
                if (existing != null) {
                    activityIdMap[act.id] = existing.id
                } else {
                    val insertedId = dao.insertActivity(act.copy(id = 0))
                    val saved = act.copy(id = insertedId)
                    activityByKey[key] = saved
                    activityIdMap[act.id] = insertedId
                    activitiesAdded++
                }
            }

            val existingEntryKeys = dao.allActivityEntries().map { it.activityId to it.date }.toMutableSet()
            var activityEntriesAdded = 0
            val entriesToInsert = mutableListOf<ActivityEntry>()
            for (entry in normalized.activityEntries) {
                val mappedActId = activityIdMap[entry.activityId] ?: continue
                if (existingEntryKeys.add(mappedActId to entry.date)) {
                    entriesToInsert += entry.copy(id = 0, activityId = mappedActId)
                    activityEntriesAdded++
                }
            }
            if (entriesToInsert.isNotEmpty()) dao.insertActivityEntries(entriesToInsert)

            // ---- Daily Reflections ----
            val existingReflectionDates = dao.allReflections().map { it.date }.toMutableSet()
            val reflectionsToInsert = normalized.dailyReflections.filter { existingReflectionDates.add(it.date) }
            if (reflectionsToInsert.isNotEmpty()) dao.insertReflections(reflectionsToInsert)

            // ---- Achievement Acknowledgments ----
            val knownAchievementIds = Achievements.catalogue.map { it.id }.toSet()
            val existingAcks = dao.allAchievementAcknowledgments().map { it.achievementId }.toMutableSet()
            val acksToInsert = normalized.achievementAcknowledgments.filter {
                it.achievementId in knownAchievementIds && existingAcks.add(it.achievementId)
            }
            if (acksToInsert.isNotEmpty()) dao.insertAchievementAcknowledgments(acksToInsert)

            // ---- Goals (matched by permanent UUID) ----
            val goalIdMap = mutableMapOf<Long, Long>()
            val existingGoalsByUuid = goalDao.allGoals().associateBy { it.uuid }.toMutableMap()
            var goalsAdded = 0
            for (goal in normalized.goals) {
                val existing = existingGoalsByUuid[goal.uuid]
                if (existing != null) {
                    goalIdMap[goal.id] = existing.id
                } else {
                    val insertedId = goalDao.insertGoal(goal.copy(id = 0))
                    val saved = goal.copy(id = insertedId)
                    existingGoalsByUuid[goal.uuid] = saved
                    goalIdMap[goal.id] = insertedId
                    goalsAdded++
                }
            }

            // ---- Phases ----
            val phaseIdMap = mutableMapOf<Long, Long>()
            val existingPhasesByUuid = goalDao.allPhases().associateBy { it.uuid }.toMutableMap()
            for (phase in normalized.goalPhases) {
                val mappedGoalId = goalIdMap[phase.goalId] ?: continue
                val existing = existingPhasesByUuid[phase.uuid]
                if (existing != null) {
                    phaseIdMap[phase.id] = existing.id
                } else {
                    val insertedId = goalDao.insertPhase(phase.copy(id = 0, goalId = mappedGoalId))
                    val saved = phase.copy(id = insertedId, goalId = mappedGoalId)
                    existingPhasesByUuid[phase.uuid] = saved
                    phaseIdMap[phase.id] = insertedId
                }
            }

            // ---- Milestones ----
            val milestoneIdMap = mutableMapOf<Long, Long>()
            val existingMilestonesByUuid = goalDao.allMilestones().associateBy { it.uuid }.toMutableMap()
            for (milestone in normalized.goalMilestones) {
                val mappedGoalId = goalIdMap[milestone.goalId] ?: continue
                val existing = existingMilestonesByUuid[milestone.uuid]
                if (existing != null) {
                    milestoneIdMap[milestone.id] = existing.id
                } else {
                    val mappedPhaseId = milestone.phaseId?.let { phaseIdMap[it] }
                    val insertedId = goalDao.insertMilestone(
                        milestone.copy(id = 0, goalId = mappedGoalId, phaseId = mappedPhaseId)
                    )
                    val saved = milestone.copy(id = insertedId, goalId = mappedGoalId, phaseId = mappedPhaseId)
                    existingMilestonesByUuid[milestone.uuid] = saved
                    milestoneIdMap[milestone.id] = insertedId
                }
            }

            // ---- Tasks ----
            val taskIdMap = mutableMapOf<Long, Long>()
            val existingTasksByUuid = goalDao.allTasks().associateBy { it.uuid }.toMutableMap()
            for (task in normalized.goalTasks) {
                val mappedGoalId = goalIdMap[task.goalId] ?: continue
                val existing = existingTasksByUuid[task.uuid]
                if (existing != null) {
                    taskIdMap[task.id] = existing.id
                } else {
                    val mappedPhaseId = task.phaseId?.let { phaseIdMap[it] }
                    val mappedMilestoneId = task.milestoneId?.let { milestoneIdMap[it] }
                    val insertedId = goalDao.insertTask(
                        task.copy(id = 0, goalId = mappedGoalId, phaseId = mappedPhaseId, milestoneId = mappedMilestoneId)
                    )
                    val saved = task.copy(id = insertedId, goalId = mappedGoalId, phaseId = mappedPhaseId, milestoneId = mappedMilestoneId)
                    existingTasksByUuid[task.uuid] = saved
                    taskIdMap[task.id] = insertedId
                }
            }

            // ---- Task Dependencies ----
            val existingDepKeys = goalDao.allDependencies().map { it.dependentTaskId to it.prerequisiteTaskId }.toMutableSet()
            val depsToInsert = mutableListOf<GoalTaskDependency>()
            for (dep in normalized.goalTaskDependencies) {
                val mappedDep = taskIdMap[dep.dependentTaskId] ?: continue
                val mappedPre = taskIdMap[dep.prerequisiteTaskId] ?: continue
                if (mappedDep != mappedPre && existingDepKeys.add(mappedDep to mappedPre)) {
                    depsToInsert += GoalTaskDependency(mappedDep, mappedPre)
                }
            }
            if (depsToInsert.isNotEmpty()) goalDao.insertDependencies(depsToInsert)

            // ---- Schedule Revisions (uuid-bound audit rows) ----
            val existingRevKeys = goalDao.allScheduleRevisions()
                .map { Triple(it.entityUuid, it.field, it.changedAt) }
                .toMutableSet()
            val revsToInsert = normalized.goalScheduleRevisions
                .filter { existingRevKeys.add(Triple(it.entityUuid, it.field, it.changedAt)) }
                .map { it.copy(id = 0) }
            if (revsToInsert.isNotEmpty()) goalDao.insertScheduleRevisions(revsToInsert)

            // ---- Goal ↔ Habit Links ----
            val existingLinkKeys = goalDao.allGoalHabitLinks().map { it.goalId to it.habitId }.toMutableSet()
            for (link in normalized.goalHabitLinks) {
                val mappedGoalId = goalIdMap[link.goalId] ?: continue
                val mappedHabitId = habitIdMap[link.habitId] ?: continue
                if (existingLinkKeys.add(mappedGoalId to mappedHabitId)) {
                    goalDao.insertGoalHabitLink(link.copy(goalId = mappedGoalId, habitId = mappedHabitId))
                }
            }

            // ---- Study Sessions ----
            val existingSessionUuids = sessionDao.allSessions().map { it.uuid }.toMutableSet()
            var sessionsAdded = 0
            val sessionsToInsert = mutableListOf<GoalSession>()
            for (rawSession in normalized.goalSessions) {
                val session = GoalSessionValidator.normalizeForImport(rawSession)
                if (existingSessionUuids.add(session.uuid)) {
                    sessionsToInsert += session.copy(
                        id = 0,
                        goalId = session.goalId?.let { goalIdMap[it] },
                        phaseId = session.phaseId?.let { phaseIdMap[it] },
                        taskId = session.taskId?.let { taskIdMap[it] }
                    )
                    sessionsAdded++
                }
            }
            if (sessionsToInsert.isNotEmpty()) sessionDao.insertSessions(sessionsToInsert)

            // ---- Habit Ringing Alarms ----
            val existingAlarmUuids = alarmDao.allAlarms().map { it.uuid }.toMutableSet()
            var alarmsAdded = 0
            val alarmsToInsert = mutableListOf<HabitAlarm>()
            for (rawAlarm in normalized.habitAlarms) {
                val alarm = HabitAlarmValidator.normalizeForImport(rawAlarm)
                val mappedHabitId = habitIdMap[alarm.habitId] ?: continue
                if (existingAlarmUuids.add(alarm.uuid)) {
                    alarmsToInsert += alarm.copy(id = 0, habitId = mappedHabitId)
                    alarmsAdded++
                }
            }
            if (alarmsToInsert.isNotEmpty()) alarmDao.insertAlarms(alarmsToInsert)

            BackupMergeSummary(
                habitsAdded = habitsAdded,
                habitsMatched = habitsMatched,
                logsAdded = logsAdded,
                activitiesAdded = activitiesAdded,
                activityEntriesAdded = activityEntriesAdded,
                reflectionsAdded = reflectionsToInsert.size,
                goalsAdded = goalsAdded,
                sessionsAdded = sessionsAdded,
                alarmsAdded = alarmsAdded
            )
        }

    private fun habitKey(name: String, startDate: LocalDate): Pair<String, LocalDate> =
        name.trim().lowercase() to startDate

    private fun activityKey(name: String, unit: String): Pair<String, String> =
        name.trim().lowercase() to unit.trim().lowercase()
}
