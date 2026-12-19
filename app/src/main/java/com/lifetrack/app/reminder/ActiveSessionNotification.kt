package com.lifetrack.app.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lifetrack.app.MainActivity
import com.lifetrack.app.data.GoalSession
import com.lifetrack.app.data.GoalSessionStatus
import com.lifetrack.app.data.SessionRecoveryRepository
import com.lifetrack.app.data.SessionTimePolicy
import com.lifetrack.app.widget.backgroundSessionRepository
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Live countdown notification for `IN_PROGRESS` Study Sessions:
 * - Shows a native Android Chronometer countdown (or count-up once elapsed) with zero polling.
 * - Exposes two explicit actions: **Complete** and **+5 min** (extends plannedEnd by 5 minutes).
 * - Lock-screen safe (`VISIBILITY_PRIVATE` with generic public text).
 */
object ActiveSessionNotification {
    const val CHANNEL = "lifetrack-active-session"
    const val ACTION_COMPLETE = "com.lifetrack.app.action.SESSION_COMPLETE"
    const val ACTION_PLUS_FIVE = "com.lifetrack.app.action.SESSION_PLUS_FIVE"
    const val EXTRA_SESSION_UUID = "session_uuid"
    private const val NOTIFICATION_ID = 4201

    private fun tag(uuid: String) = "active-session-$uuid"

    fun showOrUpdate(context: Context, session: GoalSession) {
        if (GoalSessionStatus.fromStored(session.status) != GoalSessionStatus.IN_PROGRESS) {
            cancel(context, session.uuid)
            return
        }
        if (!SessionReminderWorker.notificationsAllowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Active study sessions", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Live countdown controls while a study session is in progress."
            }
        )

        val now = System.currentTimeMillis()
        val endMillis = SessionTimePolicy.endInstant(session).toEpochMilli()
        val countDown = endMillis > now
        val chronometerWhen = if (countDown) endMillis else (session.actualStartAt ?: now)

        val openIntent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("lifetrack://focus/${session.uuid}"))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(
            context,
            ("active-open-${session.uuid}").hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completePi = PendingIntent.getBroadcast(
            context,
            ("active-complete-${session.uuid}").hashCode(),
            Intent(context, ActiveSessionActionReceiver::class.java)
                .setAction(ACTION_COMPLETE)
                .putExtra(EXTRA_SESSION_UUID, session.uuid),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val plusFivePi = PendingIntent.getBroadcast(
            context,
            ("active-plus5-${session.uuid}").hashCode(),
            Intent(context, ActiveSessionActionReceiver::class.java)
                .setAction(ACTION_PLUS_FIVE)
                .putExtra(EXTRA_SESSION_UUID, session.uuid),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("LifeTrack Focus")
            .setContentText("A study session is in progress.")
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(session.title)
            .setContentText(if (countDown) "In progress · Tap to open Focus Timer" else "Elapsed time · Confirm when finished")
            .setWhen(chronometerWhen)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(countDown)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .addAction(0, "Complete", completePi)
            .addAction(0, "+5 min", plusFivePi)
            .build()

        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(context).notify(tag(session.uuid), NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context, sessionUuid: String) {
        NotificationManagerCompat.from(context).cancel(tag(sessionUuid), NOTIFICATION_ID)
    }
}

class ActiveSessionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uuid = intent.getStringExtra(ActiveSessionNotification.EXTRA_SESSION_UUID) ?: return
        val action = intent.action ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = backgroundSessionRepository(context)
                val session = repo.sessionByUuid(uuid)
                if (session == null || GoalSessionStatus.fromStored(session.status) != GoalSessionStatus.IN_PROGRESS) {
                    ActiveSessionNotification.cancel(context, uuid)
                    return@launch
                }
                when (action) {
                    ActiveSessionNotification.ACTION_COMPLETE -> {
                        repo.confirmCompletion(uuid)
                        ActiveSessionNotification.cancel(context, uuid)
                        runCatching { SessionReminderScheduler.reconcileAll(context, repo) }
                    }
                    ActiveSessionNotification.ACTION_PLUS_FIVE -> {
                        val zone = runCatching { ZoneId.of(session.timezoneId) }.getOrDefault(ZoneId.systemDefault())
                        val newEnd = SessionTimePolicy.endInstant(session).plusMillis(5 * 60_000L).atZone(zone)
                        val updated = repo.save(
                            session.copy(
                                plannedEndDate = newEnd.toLocalDate(),
                                plannedEndTime = newEnd.toLocalTime().withSecond(0).withNano(0)
                            )
                        )
                        ActiveSessionNotification.showOrUpdate(context, updated)
                        runCatching { SessionReminderScheduler.reconcileAll(context, repo) }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Best-effort notification control; never crash the receiver.
            } finally {
                pending.finish()
            }
        }
    }
}
