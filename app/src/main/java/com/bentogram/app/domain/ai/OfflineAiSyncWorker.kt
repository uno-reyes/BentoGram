package com.bentogram.app.domain.ai

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bentogram.app.BentoGramApp

/**
 * Processes queued offline AI tasks (e.g., Smart Scan photos taken without internet)
 * automatically via Layer 2 Gemini API once Wi-Fi / mobile data reconnects.
 */
class OfflineAiSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BentoGramApp ?: return Result.success()
        val router = AiRouter(app.securePrefs)
        if (!router.hasOnlineKey()) return Result.success()

        val pending = app.repository.getPendingAiTasks()
        for (task in pending) {
            val reply = router.callGeminiText(
                "BentoGram queued task (${task.taskType}): ${task.payloadText}. Provide brief food item + estimated gram breakdown."
            )
            if (!reply.isNullOrBlank()) {
                app.repository.updateAiTask(task.copy(status = "DONE", resultJson = reply))
            }
        }
        return Result.success()
    }

    companion object {
        fun scheduleWhenOnline(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<OfflineAiSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "bentogram_offline_ai_sync",
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }
}
