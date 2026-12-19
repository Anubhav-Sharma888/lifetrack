package com.lifetrack.app.data

import android.app.Application
import androidx.room.Room
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class BackupMergeAndVaultTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `mergeIntoDatabase preserves existing data and settings, merges missing rows, and is idempotent`() = runBlocking {
        val today = LocalDate.of(2026, 6, 15)
        val dao = db.dao()
        val goalDao = db.goalDao()

        // Existing local state: appLockEnabled = true, 1 habit with today completed, 1 goal
        dao.saveSettings(AppSettings(theme = "DARK", appLockEnabled = true))
        val existingHabitId = dao.insertHabit(
            Habit(
                name = "Read",
                description = "Keep existing",
                icon = "📖",
                colorHex = "#10B981",
                category = "Growth",
                startDate = today.minusDays(10),
                scheduledDays = (1..7).toList(),
                targetCount = 1,
                targetUnit = "times"
            )
        )
        dao.insertLogs(listOf(HabitLog(habitId = existingHabitId, date = today, status = LogStatus.COMPLETED, progress = 1, note = "Local note")))
        val existingGoal = Goal(
            id = 0,
            uuid = "11111111-1111-4111-8111-000000000001",
            title = "Existing Goal"
        )
        goalDao.insertGoal(existingGoal)

        // Incoming backup: matching "Read" habit (with an extra log on yesterday + conflicting log on today),
        // one brand-new "Meditate" habit, one existing goal UUID, one new goal UUID + task + session, one reflection
        val incomingBackup = LifeTrackBackup(
            formatVersion = 14,
            exportedAt = System.currentTimeMillis(),
            habits = listOf(
                Habit(
                    id = 100L,
                    name = "  read ",
                    description = "Incoming overwrite ignored",
                    icon = "📚",
                    colorHex = "#3B82F6",
                    category = "Growth",
                    startDate = today.minusDays(10),
                    scheduledDays = (1..7).toList(),
                    targetCount = 1,
                    targetUnit = "times"
                ),
                Habit(
                    id = 200L,
                    name = "Meditate",
                    description = "New habit",
                    icon = "🧘",
                    colorHex = "#8B5CF6",
                    category = "Wellness",
                    startDate = today.minusDays(5),
                    scheduledDays = (1..7).toList(),
                    targetCount = 1,
                    targetUnit = "times",
                    afterHabitId = 100L
                )
            ),
            logs = listOf(
                // Same day as local log -> MUST keep existing local note
                HabitLog(id = 1L, habitId = 100L, date = today, status = LogStatus.FAILED, progress = 0, note = "Incoming conflict"),
                // Missing yesterday log on matched habit -> MUST be added
                HabitLog(id = 2L, habitId = 100L, date = today.minusDays(1), status = LogStatus.COMPLETED, progress = 1, note = "Merged yesterday"),
                // Log for brand new habit -> MUST remap habitId to newly created ID
                HabitLog(id = 3L, habitId = 200L, date = today, status = LogStatus.COMPLETED, progress = 1)
            ),
            settings = AppSettings(theme = "LIGHT", appLockEnabled = false),
            freezes = emptyList(),
            dailyReflections = listOf(DailyReflection(date = today.minusDays(2), mood = 5, journal = "Great day")),
            goals = listOf(
                Goal(id = 10L, uuid = "11111111-1111-4111-8111-000000000001", title = "Should Keep Existing Title"),
                Goal(id = 20L, uuid = "22222222-2222-4222-8222-000000000002", title = "Imported New Goal")
            ),
            goalTasks = listOf(
                GoalTask(id = 30L, uuid = "33333333-3333-4333-8333-000000000003", goalId = 20L, title = "Task under new goal")
            ),
            goalSessions = listOf(
                GoalSession(
                    id = 40L,
                    uuid = "44444444-4444-4444-8444-000000000004",
                    title = "Imported Session",
                    plannedStartDate = today.plusDays(1),
                    plannedStartTime = LocalTime.of(10, 0),
                    plannedEndDate = today.plusDays(1),
                    plannedEndTime = LocalTime.of(11, 0),
                    timezoneId = "UTC",
                    goalId = 20L,
                    taskId = 30L
                )
            )
        )

        val firstSummary = BackupMergeImport.mergeIntoDatabase(db, incomingBackup)
        assertEquals(1, firstSummary.habitsAdded)
        assertEquals(1, firstSummary.habitsMatched)
        assertEquals(2, firstSummary.logsAdded)
        assertEquals(1, firstSummary.reflectionsAdded)
        assertEquals(1, firstSummary.goalsAdded)
        assertEquals(1, firstSummary.sessionsAdded)

        // Settings untouched (appLockEnabled stays true, theme stays DARK)
        val settingsAfter = dao.getSettings()!!
        assertTrue(settingsAfter.appLockEnabled)
        assertEquals("DARK", settingsAfter.theme)

        // Existing Read habit kept original description & today log note
        val allHabits = dao.allHabits()
        assertEquals(2, allHabits.size)
        val read = allHabits.first { it.id == existingHabitId }
        assertEquals("Keep existing", read.description)
        val meditate = allHabits.first { it.name == "Meditate" }
        assertEquals(existingHabitId, meditate.afterHabitId)

        val readToday = dao.log(existingHabitId, today)!!
        assertEquals(LogStatus.COMPLETED, readToday.status)
        assertEquals("Local note", readToday.note)
        assertEquals("Merged yesterday", dao.log(existingHabitId, today.minusDays(1))?.note)
        assertEquals(LogStatus.COMPLETED, dao.log(meditate.id, today)?.status)

        // Existing goal untouched; new goal/task/session remapped cleanly
        assertEquals(2, goalDao.allGoals().size)
        assertEquals("Existing Goal", goalDao.goalByUuid("11111111-1111-4111-8111-000000000001")?.title)
        val newGoal = goalDao.goalByUuid("22222222-2222-4222-8222-000000000002")!!
        val newTask = goalDao.taskByUuid("33333333-3333-4333-8333-000000000003")!!
        assertEquals(newGoal.id, newTask.goalId)
        val newSession = db.sessionDao().sessionByUuid("44444444-4444-4444-8444-000000000004")!!
        assertEquals(newGoal.id, newSession.goalId)
        assertEquals(newTask.id, newSession.taskId)

        // Repeat merge MUST be idempotent (0 rows added)
        val secondSummary = BackupMergeImport.mergeIntoDatabase(db, incomingBackup)
        assertEquals(0, secondSummary.habitsAdded)
        assertEquals(0, secondSummary.logsAdded)
        assertEquals(0, secondSummary.goalsAdded)
        assertEquals(0, secondSummary.sessionsAdded)
        assertEquals(0, secondSummary.reflectionsAdded)
    }

    @Test
    fun `isPlaintextSqliteHeader distinguishes plaintext sqlite from encrypted bytes`() {
        val sqliteBytes = "SQLite format 3\u0000extra-bytes".toByteArray(Charsets.US_ASCII)
        val encryptedBytes = byteArrayOf(0x7A, 0x11, 0x5E, 0x2F, 0x9B.toByte(), 0x01, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte(), 0x99.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())
        val shortBytes = "SQLite".toByteArray(Charsets.US_ASCII)

        assertTrue(DatabaseVault.isPlaintextSqliteHeader(sqliteBytes))
        assertFalse(DatabaseVault.isPlaintextSqliteHeader(encryptedBytes))
        assertFalse(DatabaseVault.isPlaintextSqliteHeader(shortBytes))
    }
}
