package com.bentogram.app.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.temporal.ChronoUnit

data class HealthSyncSnapshot(
    val heightCm: Double?,
    val latestWeightKg: Double?,
    val todaySteps: Long,
    val recentWorkouts: Int,
    val statusMessage: String
)

/**
 * Local Android Health Connect sync wrapper for Weight, Height, Steps, and Workouts.
 * Gracefully reports status if Health Connect is not installed or permissions are not yet granted.
 */
class HealthConnectManager(private val context: Context) {

    val requiredPermissions = setOf(
        HealthPermission.getReadPermission(HeightRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )

    fun isAvailable(): Boolean {
        return try {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun syncLatest(): HealthSyncSnapshot {
        if (!isAvailable()) {
            return HealthSyncSnapshot(null, null, 0L, 0, "Health Connect not installed on this device.")
        }
        return try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return HealthSyncSnapshot(null, null, 0L, 0, "Grant Health Connect permissions in system settings to sync.")
            }
            val now = Instant.now()
            val thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS)
            val startOfDay = now.truncatedTo(ChronoUnit.DAYS)

            val heights = client.readRecords(
                ReadRecordsRequest(HeightRecord::class, TimeRangeFilter.between(thirtyDaysAgo, now))
            ).records
            val weights = client.readRecords(
                ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(thirtyDaysAgo, now))
            ).records
            val steps = client.readRecords(
                ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(startOfDay, now))
            ).records
            val workouts = client.readRecords(
                ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(thirtyDaysAgo, now))
            ).records

            val heightCm = heights.lastOrNull()?.height?.inMeters?.times(100.0)
            val latestKg = weights.lastOrNull()?.weight?.inKilograms
            val totalSteps = steps.sumOf { it.count }

            HealthSyncSnapshot(
                heightCm = heightCm,
                latestWeightKg = latestKg,
                todaySteps = totalSteps,
                recentWorkouts = workouts.size,
                statusMessage = "Synced from Health Connect (${totalSteps} steps today, ${workouts.size} workouts)."
            )
        } catch (t: Throwable) {
            HealthSyncSnapshot(null, null, 0L, 0, "Health Connect sync skipped: ${t.message ?: "unavailable"}")
        }
    }
}
