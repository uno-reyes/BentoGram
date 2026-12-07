package com.bentogram.app.domain.audio

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Local offline WorkManager scheduler for Daily Morning Weigh-In (7:30 AM)
 * and Evening Protein Pacing Check (7:30 PM) reminders.
 */
object DailyCheckInReminderScheduler {

    fun scheduleDailyReminders(context: Context) {
        scheduleAt(
            context = context,
            uniqueName = "bentogram_morning_weighin",
            targetTime = LocalTime.of(7, 30),
            title = "BentoGram Morning Check-In",
            body = "Time to log your daily weight & keep your trend line accurate!"
        )
        scheduleAt(
            context = context,
            uniqueName = "bentogram_evening_protein",
            targetTime = LocalTime.of(19, 30),
            title = "BentoGram Evening Protein Check",
            body = "Check your remaining protein & Eat Now picks before dinner!"
        )
    }

    fun cancelDailyReminders(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("bentogram_morning_weighin")
        wm.cancelUniqueWork("bentogram_evening_protein")
    }

    private fun scheduleAt(
        context: Context,
        uniqueName: String,
        targetTime: LocalTime,
        title: String,
        body: String
    ) {
        val now = LocalDateTime.now()
        var next = now.withHour(targetTime.hour).withMinute(targetTime.minute).withSecond(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delayMinutes = Duration.between(now, next).toMinutes().coerceAtLeast(1)

        val data = Data.Builder()
            .putString("title", title)
            .putString("body", body)
            .build()

        val req = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            uniqueName,
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }
}

class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString("title") ?: "BentoGram Reminder"
        val body = inputData.getString("body") ?: "Check in on your daily goals!"
        SupplementReminderScheduler.showNotification(applicationContext, title, body)
        return Result.success()
    }
}
