package com.lifetrack.app.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupAndSessionNotifTest {

    @Test
    fun `selectAutoBackupsToPrune keeps latest N auto backups and ignores unrelated files`() {
        val files = listOf(
            "notes.txt" to "id-notes",
            "lifetrack-manual-2026-06-01.json" to "id-manual",
            "lifetrack-auto-2026-06-01-100.json" to "id-1",
            "lifetrack-auto-2026-06-02-200.json" to "id-2",
            "lifetrack-auto-2026-06-03-300.json" to "id-3",
            "lifetrack-auto-2026-06-04-400.json" to "id-4",
            "lifetrack-auto-2026-06-05-500.json" to "id-5",
            "lifetrack-auto-2026-06-06-600.json" to "id-6",
            "lifetrack-auto-2026-06-07-700.json" to "id-7",
            "lifetrack-auto-2026-06-08-800.json" to "id-8",
            "lifetrack-auto-2026-06-09-900.json" to "id-9"
        )
        val toPrune = selectAutoBackupsToPrune(files, maxKeep = 7)
        assertEquals(listOf("id-2", "id-1"), toPrune)
    }

    @Test
    fun `selectAutoBackupsToPrune returns empty when count is within retention limit`() {
        val files = (1..7).map { "lifetrack-auto-2026-06-0$it-${it}00.json" to "id-$it" }
        assertTrue(selectAutoBackupsToPrune(files, maxKeep = 7).isEmpty())
    }
}
