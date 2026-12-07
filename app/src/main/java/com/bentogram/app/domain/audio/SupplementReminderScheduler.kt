package com.bentogram.app.domain.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Local WorkManager notification scheduler for Supplement Smart Timing Reminders
 * (With Meal, Pre-Workout, Anytime) — 100% offline.
 */
object SupplementReminderScheduler {

    const val CHANNEL_ID = "bentogram_supps"

    fun scheduleDailyReminder(context: Context, supplementName: String, timingTag: String) {
        val data = Data.Builder()
            .putString("supp_name", supplementName)
            .putString("timing_tag", timingTag)
            .build()

        val request = PeriodicWorkRequestBuilder<SupplementReminderWorker>(24, TimeUnit.HOURS)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "supp_reminder_${supplementName.hashCode()}",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun showNotification(context: Context, title: String, body: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Supplement Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        nm.notify(title.hashCode(), notif)
    }
}

class SupplementReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val name = inputData.getString("supp_name") ?: "Daily Supplement"
        val tag = inputData.getString("timing_tag") ?: "ANYTIME"
        val friendlyTag = tag.replace("_", " ").lowercase()
        SupplementReminderScheduler.showNotification(
            applicationContext,
            "BentoGram Supps: $name",
            "Time for your $friendlyTag dose!"
        )
        return Result.success()
    }
}
