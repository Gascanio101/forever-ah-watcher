package dev.gabs.foreverahwatcher.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.gabs.foreverahwatcher.MainActivity
import dev.gabs.foreverahwatcher.R
import dev.gabs.foreverahwatcher.domain.AlertCopy

class AlertNotifier(private val context: Context) {
    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Price targets",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Hourly alerts when a watched auction stays at its buy or sell target."
            enableVibration(true)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    fun show(watchId: Long, copy: AlertCopy) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val id = notificationId(watchId)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_stack)
            .setContentTitle(copy.title)
            .setContentText(copy.text.lineSequence().firstOrNull())
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(System.currentTimeMillis())
            .build()
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(id)
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS was denied. The watchlist banner explains how to allow it.
        }
    }

    fun cancel(watchId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(watchId))
    }

    companion object {
        const val CHANNEL_ID = "price_targets"

        fun notificationId(watchId: Long): Int {
            val narrowed = (watchId % Int.MAX_VALUE).toInt()
            return if (narrowed == 0) 1 else kotlin.math.abs(narrowed)
        }
    }
}
