package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object BackupNotificationHelper {

    private const val CHANNEL_BACKUP = "taqwa_backup_channel"
    private const val CHANNEL_REMINDER = "taqwa_reminder_channel"
    private const val NOTIF_BACKUP_ID = 1001
    private const val NOTIF_REMINDER_ID = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val backupChannel = NotificationChannel(
                CHANNEL_BACKUP,
                "ব্যাকআপ নোটিফিকেশন",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "ক্লাউড ও টেলিগ্রাম স্বয়ংক্রিয় ব্যাকআপের অবস্থা জানায়"
            }
            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDER,
                "বকেয়া রিমাইন্ডার",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "কাস্টমারদের অটোমেটিক এসএমএস রিমাইন্ডার আপডেট"
            }
            manager.createNotificationChannel(backupChannel)
            manager.createNotificationChannel(reminderChannel)
        }
    }

    fun showBackupNotification(context: Context, success: Boolean, message: String) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return
        val title = if (success) "ব্যাকআপ সফল হয়েছে" else "ব্যাকআপ ব্যর্থ হয়েছে"
        val notification = NotificationCompat.Builder(context, CHANNEL_BACKUP)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_BACKUP_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun showReminderNotification(context: Context, title: String, message: String) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_REMINDER_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
