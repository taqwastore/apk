package com.example.worker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.remote.BakiKhataRepository
import com.example.messaging.DueMessageHelper
import com.example.util.BackupNotificationHelper
import com.example.util.BengaliFormatter
import com.example.util.SecurityPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

class AutoSmsReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (Firebase.auth.currentUser == null) return Result.success()
        val prefs = SecurityPreferences(applicationContext)
        if (!prefs.isAutoSmsReminderEnabled()) return Result.success()

        val repo = BakiKhataRepository(applicationContext)
        val profile = repo.getShopProfileOnce()
        val customers = repo.getCustomersOnce().getOrNull() ?: return Result.retry()

        val intervalMillis = prefs.getReminderIntervalDays().toLong() * 86_400_000L
        val now = System.currentTimeMillis()
        val eligible = customers.filter { customer ->
            if (customer.currentDue <= 0.0 || customer.phone.isBlank()) return@filter false
            val lastTouch = maxOf(customer.lastReminderSentAt ?: 0L, customer.lastTransactionAt)
            lastTouch == 0L || (now - lastTouch) >= intervalMillis
        }

        if (eligible.isEmpty()) return Result.success()

        val hasSmsPermission = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasSmsPermission) {
            var sentCount = 0
            for (customer in eligible.take(20)) {
                val msg = DueMessageHelper.buildDueMessage(
                    customerName = customer.name,
                    dueAmount = customer.currentDue,
                    shopName = profile.shopName
                )
                val sent = DueMessageHelper.sendDirectSms(applicationContext, customer.phone, msg)
                if (sent.isSuccess) {
                    sentCount++
                    repo.markReminderSent(customer.id)
                }
            }
            if (sentCount > 0) {
                BackupNotificationHelper.showReminderNotification(
                    context = applicationContext,
                    title = "অটোমেটিক SMS রিমাইন্ডার পাঠানো হয়েছে",
                    message = "${BengaliFormatter.formatInt(sentCount)} জন বাকি কাস্টমারকে বকেয়া রিমাইন্ডার SMS পাঠানো হয়েছে।"
                )
            }
        } else {
            BackupNotificationHelper.showReminderNotification(
                context = applicationContext,
                title = "বকেয়া রিমাইন্ডার প্রস্তুত",
                message = "${BengaliFormatter.formatInt(eligible.size)} জন কাস্টমারের বকেয়া রিমাইন্ডার পাঠানোর সময় হয়েছে। অ্যাপ খুলে SMS পাঠান।"
            )
        }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "taqwa_daily_auto_sms_reminder"

        fun scheduleDailyReminder(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoSmsReminderWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelDailyReminder(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
