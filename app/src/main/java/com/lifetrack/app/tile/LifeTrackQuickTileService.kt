package com.lifetrack.app.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lifetrack.app.MainActivity
import com.lifetrack.app.domain.DeepLinkRouter
import com.lifetrack.app.widget.backgroundRepository
import com.lifetrack.app.widget.backgroundSessionRepository
import com.lifetrack.app.widget.refreshWidgets
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile (notification shade):
 * - When App Lock is enabled: never reads or displays habit/session names; tapping opens the app.
 * - When a study session is IN_PROGRESS: opens the Focus Timer for that session.
 * - Otherwise: checks off the top incomplete due habit in one tap, or launches the Focus Timer.
 */
class LifeTrackQuickTileService : TileService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        serviceScope.launch {
            val state = loadState()
            when (val action = state.action) {
                QuickTileAction.OpenLockedApp -> launchDeepLink(null)
                is QuickTileAction.OpenActiveSession -> launchDeepLink(DeepLinkRouter.buildFocusUri(action.sessionUuid))
                QuickTileAction.OpenFocusTimer -> launchDeepLink(DeepLinkRouter.buildFocusUri())
                is QuickTileAction.CompleteHabit -> {
                    val repo = backgroundRepository(applicationContext)
                    runCatching { repo.completeHabit(action.habitId, LocalDate.now()) }
                    runCatching { refreshWidgets(applicationContext) }
                    refreshTileState()
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun refreshTileState() {
        serviceScope.launch {
            val state = loadState()
            val tile = qsTile ?: return@launch
            tile.label = state.label
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = state.subtitle
            }
            tile.state = if (state.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            runCatching { tile.updateTile() }
        }
    }

    private suspend fun loadState(): QuickTileState = try {
        val repo = backgroundRepository(applicationContext)
        val locked = repo.settings.first().appLockEnabled
        if (locked) {
            QuickTileLogic.resolve(true, emptyList(), emptyList(), emptyList(), emptyList(), LocalDate.now())
        } else {
            val today = LocalDate.now()
            val snapshot = repo.readSnapshot(today)
            val sessions = runCatching {
                backgroundSessionRepository(applicationContext).sessionsInProgress()
            }.getOrDefault(emptyList())
            QuickTileLogic.resolve(false, snapshot.habits, snapshot.logs, snapshot.pauses, sessions, today)
        }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        QuickTileState("LifeTrack", "Tap to open", false, QuickTileAction.OpenLockedApp)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchDeepLink(uriString: String?) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            if (uriString != null) data = Uri.parse(uriString)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(
                applicationContext,
                9101,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching { startActivityAndCollapse(pi) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { startActivityAndCollapse(intent) }
        }
    }
}
