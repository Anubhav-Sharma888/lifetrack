package com.lifetrack.app.ui

import android.app.Application
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import com.lifetrack.app.data.AppDatabase
import com.lifetrack.app.data.Goal
import com.lifetrack.app.data.GoalRepository
import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.HabitRepository
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.data.SessionRecoveryRepository
import com.lifetrack.app.data.SessionRepository
import com.lifetrack.app.widget.buildGoalStreakSummary
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], qualifiers = "w360dp-h800dp")
@LooperMode(LooperMode.Mode.PAUSED)
class NewFeaturesIntegrationTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var db: AppDatabase
    private lateinit var habitRepo: HabitRepository
    private lateinit var goalRepo: GoalRepository
    private lateinit var sessionRepo: SessionRepository
    private lateinit var sessionVm: SessionViewModel

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        habitRepo = HabitRepository(db, context)
        goalRepo = GoalRepository(db)
        sessionRepo = SessionRepository(db)
        sessionVm = SessionViewModel(sessionRepo, SessionRecoveryRepository(db), goalRepo, habitRepo, context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `creditHabitProgress increments quantitative habit and preserves note`() = runBlocking {
        val today = LocalDate.now()
        val habitId = habitRepo.saveHabit(
            Habit(
                name = "Code",
                description = null,
                icon = "💻",
                colorHex = "#10B981",
                category = "Study",
                startDate = today.minusDays(1),
                scheduledDays = (1..7).toList(),
                targetCount = 60,
                targetUnit = "mins"
            )
        )
        habitRepo.setProgress(habitId, today, 15, note = "Warmup")
        val completedFirst = habitRepo.creditHabitProgress(habitId, today, 30)
        assertFalse(completedFirst)

        var log = habitRepo.logs.first().first { it.habitId == habitId && it.date == today }
        assertEquals(45, log.progress)
        assertEquals("Warmup", log.note)
        assertEquals(LogStatus.IN_PROGRESS, log.status)

        val completedSecond = habitRepo.creditHabitProgress(habitId, today, 45)
        assertTrue(completedSecond)

        log = habitRepo.logs.first().first { it.habitId == habitId && it.date == today }
        assertEquals(60, log.progress)
        assertEquals(LogStatus.COMPLETED, log.status)
        assertEquals("Warmup", log.note)
    }

    @Test
    fun `completing linked session with opt-in credits linked quantitative habit`() = runBlocking {
        val today = LocalDate.now()
        val habitId = habitRepo.saveHabit(
            Habit(
                name = "Deep Study",
                description = null,
                icon = "📘",
                colorHex = "#3B82F6",
                category = "Study",
                startDate = today.minusDays(2),
                scheduledDays = (1..7).toList(),
                targetCount = 60,
                targetUnit = "mins"
            )
        )
        val goal = goalRepo.saveGoal(
            Goal(
                uuid = "aaaaaaaa-aaaa-4aaa-8aaa-000000000001",
                title = "Exam Mastery",
                targetDate = today.plusDays(10)
            )
        )
        goalRepo.linkHabit(goal.id, habitId)
        val session = sessionRepo.save(
            GoalSession(
                uuid = "bbbbbbbb-bbbb-4bbb-8bbb-000000000001",
                title = "Algorithms Sprint",
                plannedStartDate = today,
                plannedStartTime = LocalTime.of(9, 0),
                plannedEndDate = today,
                plannedEndTime = LocalTime.of(9, 45),
                timezoneId = "UTC",
                goalId = goal.id
            )
        )

        val plans = sessionVm.linkedHabitCreditPlans(session, 45)
        assertEquals(1, plans.size)
        assertEquals(45, plans[0].delta)

        sessionVm.confirmCompletion(session.uuid, creditHabitIds = listOf(habitId), creditedMinutesOverride = 45)
        awaitIdle { !sessionVm.busy.value && sessionRepo.sessionByUuid(session.uuid)?.status == GoalSessionStatus.COMPLETED.name }

        val updatedLog = habitRepo.logs.first().firstOrNull { it.habitId == habitId && it.date == today }
        assertNotNull(updatedLog)
        assertEquals(45, updatedLog!!.progress)
        assertEquals(LogStatus.IN_PROGRESS, updatedLog.status)
    }

    @Test
    fun `share card exporter renders non-blank wrapped and trophy bitmaps`() {
        val wrapped = ShareCardExporter.renderWrappedCard(
            title = "Semester Recap",
            periodLabel = "Last 28 days",
            completionPercent = 84,
            bestStreakDays = 21,
            studyHoursLabel = "18h 30m",
            milestonesEarnedLabel = "9 / 13",
            heatmapLevels28d = List(28) { it % 5 }
        )
        assertEquals(ShareCardExporter.CARD_WIDTH, wrapped.width)
        assertEquals(ShareCardExporter.CARD_HEIGHT, wrapped.height)
        assertFalse(wrapped.isRecycled)
        val wrappedBytes = java.io.ByteArrayOutputStream().use { out ->
            assertTrue(wrapped.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out))
            out.toByteArray()
        }
        assertTrue("Expected non-empty PNG bytes", wrappedBytes.isNotEmpty())

        val trophy = ShareCardExporter.renderTrophyCard(
            trophyTitle = "30-Day Streak",
            trophySubtitle = "Held an unbroken chain for 30 days",
            categoryLabel = "Consistency",
            earnedDateText = "VERIFIED ON-DEVICE"
        )
        assertEquals(ShareCardExporter.CARD_WIDTH, trophy.width)
        assertEquals(ShareCardExporter.CARD_HEIGHT, trophy.height)
        assertFalse(trophy.isRecycled)
        val trophyBytes = java.io.ByteArrayOutputStream().use { out ->
            assertTrue(trophy.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out))
            out.toByteArray()
        }
        assertTrue("Expected non-empty PNG bytes", trophyBytes.isNotEmpty())
    }

    @Test
    fun `privacy mask hides sensitive note text and reveals when disabled`() {
        assertEquals("Private note hidden", maskPrivateText("Slept poorly after exam", masked = true))
        assertEquals("Slept poorly after exam", maskPrivateText("Slept poorly after exam", masked = false))
    }

    @Test
    fun `goal streak widget summary computes countdown, streak and 7-day heatmap`() {
        val today = LocalDate.of(2026, 6, 15)
        val habit = Habit(
            id = 1L, name = "Read", description = null, icon = "📖", colorHex = "#10B981",
            category = "Study", startDate = today.minusDays(5), scheduledDays = (1..7).toList(),
            targetCount = 1, targetUnit = "times"
        )
        val logs = (0..2).map { HabitLog((it + 1).toLong(), 1L, today.minusDays(it.toLong()), LogStatus.COMPLETED, progress = 1) }
        val goal = Goal(id = 1L, uuid = "cccccccc-cccc-4ccc-8ccc-000000000001", title = "Midterm", targetDate = today.plusDays(7))
        val summary = buildGoalStreakSummary(listOf(habit), logs, emptyList(), listOf(goal), emptyList(), today)
        assertEquals("Midterm", summary.goalTitle)
        assertEquals("7d left", summary.daysLeftText)
        assertEquals(3, summary.bestStreakDays)
        assertEquals(7, summary.heatLevels7d.size)
        assertEquals(4, summary.heatLevels7d.last())
    }

    @Test
    fun `focus timer screen renders modes, offline audio picker and toggles AOD`() {
        compose.setContent {
            MaterialTheme {
                FocusTimerScreen(sessionUuid = null, vm = sessionVm, onBack = {})
            }
        }
        compose.onNodeWithText("Pomodoro").assertIsDisplayed()
        compose.onNodeWithText("Countdown").assertIsDisplayed()
        compose.onNodeWithText("Stopwatch").assertIsDisplayed()
        compose.onNodeWithText("Offline Focus Audio").assertIsDisplayed()
        compose.onNodeWithText("AOD").performClick()
        compose.onNodeWithText("OLED burn-in safe · Tap anywhere to wake").assertIsDisplayed()
    }

    private fun awaitIdle(timeoutMs: Long = 10_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (runBlocking { predicate() }) return
            Thread.sleep(20)
        }
        throw AssertionError("Timed out waiting for async session state")
    }
}
