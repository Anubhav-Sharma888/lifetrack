package com.lifetrack.app.domain

import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.data.Habit
import com.lifetrack.app.data.HabitLog
import com.lifetrack.app.data.LogStatus
import com.lifetrack.app.tile.QuickTileAction
import com.lifetrack.app.tile.QuickTileLogic
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinkAndQrTest {

    @Test
    fun `deep link router parses valid lifetrack URIs and rejects invalid inputs`() {
        assertEquals(LifeTrackDeepLink.OpenSession("abc-123"), DeepLinkRouter.parseUri("lifetrack://session/abc-123"))
        assertEquals(LifeTrackDeepLink.QuickCheckIn(42L), DeepLinkRouter.parseUri("lifetrack://checkin/42"))
        assertEquals(LifeTrackDeepLink.QuickCheckIn(null), DeepLinkRouter.parseUri("lifetrack://checkin"))
        assertEquals(LifeTrackDeepLink.OpenFocusTimer(null), DeepLinkRouter.parseUri("lifetrack://focus"))
        assertEquals(LifeTrackDeepLink.OpenFocusTimer("sess-9"), DeepLinkRouter.parseUri("lifetrack://focus/sess-9"))
        assertEquals(LifeTrackDeepLink.LogMood, DeepLinkRouter.parseUri("lifetrack://mood"))
        assertEquals(LifeTrackDeepLink.OpenSettings, DeepLinkRouter.parseUri("lifetrack://settings"))

        assertNull(DeepLinkRouter.parseUri("https://example.com/checkin/42"))
        assertNull(DeepLinkRouter.parseUri("lifetrack://checkin/notanumber"))
        assertNull(DeepLinkRouter.parseUri("lifetrack://checkin/-5"))
        assertNull(DeepLinkRouter.parseUri("lifetrack://session"))
        assertNull(DeepLinkRouter.parseUri("lifetrack://unknown/1"))
        assertNull(DeepLinkRouter.parseUri(null))
    }

    @Test
    fun `offline qr encoder produces valid matrix with finder patterns for check-in and session links`() {
        val checkInQr = OfflineQrEncoder.encode(DeepLinkRouter.buildHabitCheckInUri(123L))
        assertTrue(checkInQr.size >= 21)
        // Top-left finder corners are dark; separator cell (7,0) is light
        assertTrue(checkInQr.get(0, 0))
        assertTrue(checkInQr.get(6, 0))
        assertTrue(checkInQr.get(0, 6))
        assertTrue(checkInQr.get(3, 3))
        assertFalse(checkInQr.get(7, 0))
        assertFalse(checkInQr.get(0, 7))

        val sessionUri = DeepLinkRouter.buildSessionFocusUri("12345678-1234-4123-8123-1234567890ab")
        val sessionQr = OfflineQrEncoder.encode(sessionUri)
        assertTrue("Expected version 3/4 matrix for UUID URI, got ${sessionQr.size}", sessionQr.size >= 29)
    }

    @Test
    fun `quick tile respects app lock and prioritizes active session over due habit`() {
        val today = LocalDate.of(2026, 6, 10)
        val habit = Habit(
            id = 7L, name = "Read 20 pages", description = null, icon = "📚", colorHex = "#10B981",
            category = "Growth", startDate = today.minusDays(2), scheduledDays = (1..7).toList(),
            targetCount = 1, targetUnit = "times"
        )
        val session = GoalSession(
            id = 1L, uuid = "aaaa-bbbb", title = "Algorithms Block",
            plannedStartDate = today, plannedStartTime = LocalTime.of(10, 0),
            plannedEndDate = today, plannedEndTime = LocalTime.of(11, 0),
            timezoneId = "UTC", status = GoalSessionStatus.IN_PROGRESS.name
        )

        val locked = QuickTileLogic.resolve(true, listOf(habit), emptyList(), emptyList(), listOf(session), today)
        assertEquals(QuickTileAction.OpenLockedApp, locked.action)
        assertFalse(locked.label.contains("Read"))
        assertFalse(locked.subtitle.contains("Algorithms"))

        val active = QuickTileLogic.resolve(false, listOf(habit), emptyList(), emptyList(), listOf(session), today)
        assertTrue(active.action is QuickTileAction.OpenActiveSession)

        val due = QuickTileLogic.resolve(false, listOf(habit), emptyList(), emptyList(), emptyList(), today)
        assertEquals(QuickTileAction.CompleteHabit(7L, "Read 20 pages"), due.action)

        val allDone = QuickTileLogic.resolve(
            false,
            listOf(habit),
            listOf(HabitLog(1L, 7L, today, LogStatus.COMPLETED, progress = 1)),
            emptyList(),
            emptyList(),
            today
        )
        assertEquals(QuickTileAction.OpenFocusTimer, allDone.action)
    }
}
