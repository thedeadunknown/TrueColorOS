package com.truecoloros.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.truecoloros.app.MainActivity
import com.truecoloros.app.R

/** Notification shown by the background update check. */
object UpdateNotifier {
    const val EXTRA_OPEN_UPDATE = "com.truecoloros.app.extra.OPEN_UPDATE"

    private const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 0x0ADD
    private const val PREFS = "aod_preferences"
    private const val KEY_LAST_NOTIFIED = "update_last_notified"

    fun notifyIfNew(context: Context, release: UpdateRelease) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_NOTIFIED, null) == release.versionName) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        ensureChannel(context)

        val openUpdate = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_OPEN_UPDATE, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openUpdate,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_update)
            .setContentTitle("TrueColorOS ${release.versionName} is available")
            .setContentText("Tap to see what's new and update.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    UpdateNotes.toPlainText(release.notes)
                        .take(500)
                        .ifBlank { "Tap to see what's new and update." },
                ),
            )
            .setContentIntent(pendingIntent)
            .addAction(0, "Update", pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
        prefs.edit().putString(KEY_LAST_NOTIFIED, release.versionName).apply()
    }

    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "App updates",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Tells you when a newer TrueColorOS build is available."
            // Visible status bar icon and heads-up without an unexpected chime.
            setSound(null, null)
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }
}
