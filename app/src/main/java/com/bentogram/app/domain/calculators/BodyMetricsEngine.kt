package com.bentogram.app.domain.calculators

import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.data.local.room.UserProfileEntity
import com.bentogram.app.data.local.room.WeightLogEntity
import java.time.LocalDate
import java.time.Period
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.roundToInt

data class BodyFatResult(
    val bodyFatPct: Double,
    val fatMassKg: Double,
    val leanBodyMassKg: Double,
    val methodLabel: String
)

data class GoalDatePlan(
    val daysRemaining: Long,
    val requiredWeeklyKg: Double,
    val dailyCalorieAdjustment: Int,
    val targetDailyKcal: Int,
    val isUnsafePace: Boolean,
    val warningMessage: String?,
    val safeTargetEpochDay: Long
)

data class AdaptiveTdeeResult(
    val theoreticalTdee: Int,
    val calibratedTdee: Int?,
    val daysUsed: Int,
    val explanation: String
)

data class PaceStatus(
    val label: String, // "On Track", "Ahead by X days", "Behind Pace"
    val isPositive: Boolean
)

object BodyMetricsEngine {

    const val KCAL_PER_KG = 7700.0

    fun effectiveAge(profile: UserProfileEntity, today: LocalDate = LocalDate.now()): Int {
        val bd = profile.birthDateEpochDay ?: return profile.age.coerceIn(13, 100)
        val birthDate = LocalDate.ofEpochDay(bd)
        return Period.between(birthDate, today).years.coerceIn(13, 100)
    }

    fun computeBmi(weightKg: Double, heightCm: Double): Double {
        val m = (heightCm / 100.0).coerceAtLeast(0.5)
        return weightKg / (m * m)
    }

    /**
     * U.S. Navy Circumference Body Fat % Formula (Primary Method, cm inputs).
     */
    fun computeNavyBodyFat(
        sex: String,
        weightKg: Double,
        heightCm: Double,
        neckCm: Double,
        waistCm: Double,
        hipCm: Double? = null
    ): BodyFatResult {
        val h = heightCm.coerceAtLeast(100.0)
        val bfPct = if (sex.equals("FEMALE", true)) {
            val hip = (hipCm ?: (waistCm + 10.0)).coerceAtLeast(50.0)
            val diff = (waistCm + hip - neckCm).coerceAtLeast(10.0)
            (495.0 / (1.29579 - 0.35004 * log10(diff) + 0.22100 * log10(h)) - 450.0)
        } else {
            val diff = (waistCm - neckCm).coerceAtLeast(10.0)
            (495.0 / (1.0324 - 0.19077 * log10(diff) + 0.15456 * log10(h)) - 450.0)
        }.coerceIn(4.0, 55.0)

        val fatMass = weightKg * (bfPct / 100.0)
        val lbm = (weightKg - fatMass).coerceAtLeast(20.0)
        return BodyFatResult(
            bodyFatPct = bfPct,
            fatMassKg = fatMass,
            leanBodyMassKg = lbm,
            methodLabel = "U.S. Navy Circumference"
        )
    }

    /**
     * BMI-Based Starter Estimate (Deurenberg formula — Day-1 fallback).
     */
    fun computeBmiStarterBodyFat(sex: String, weightKg: Double, heightCm: Double, age: Int): BodyFatResult {
        val bmi = computeBmi(weightKg, heightCm)
        val sexFlag = if (sex.equals("FEMALE", true)) 0.0 else 1.0
        val bfPct = (1.20 * bmi + 0.23 * age - 10.8 * sexFlag - 5.4).coerceIn(5.0, 55.0)
        val fatMass = weightKg * (bfPct / 100.0)
        val lbm = (weightKg - fatMass).coerceAtLeast(20.0)
        return BodyFatResult(
            bodyFatPct = bfPct,
            fatMassKg = fatMass,
            leanBodyMassKg = lbm,
            methodLabel = "BMI Starter Estimate"
        )
    }

    /**
     * Offline Camera + Reference Object Height Estimator (e.g., A4 paper 29.7cm or Doorframe 200cm).
     */
    fun estimateHeightFromReferencePx(
        personHeightPx: Float,
        referenceObjectPx: Float,
        referenceRealCm: Double = 29.7 // Standard A4 paper height in cm
    ): Double {
        if (referenceObjectPx <= 1f || personHeightPx <= 1f) return 170.0
        return ((personHeightPx / referenceObjectPx) * referenceRealCm).coerceIn(110.0, 225.0)
    }

    fun computeBmr(profile: UserProfileEntity): Double {
        return if (profile.bodyFatPct != null && profile.bodyFatPct in 4.0..55.0) {
            val lbm = profile.currentWeightKg * (1.0 - profile.bodyFatPct / 100.0)
            370.0 + (21.6 * lbm)
        } else {
            val exactAge = effectiveAge(profile)
            val base = 10.0 * profile.currentWeightKg + 6.25 * profile.heightCm - 5.0 * exactAge
            if (profile.sex.equals("FEMALE", true)) base - 161.0 else base + 5.0
        }
    }

    fun computeTheoreticalTdee(profile: UserProfileEntity): Double {
        val mult = when (profile.activityLevel) {
            "SEDENTARY" -> 1.2
            "LIGHT" -> 1.375
            "MODERATE" -> 1.55
            "ACTIVE" -> 1.725
            "VERY_ACTIVE" -> 1.9
            else -> 1.55
        }
        return computeBmr(profile) * mult
    }

    /**
     * Adaptive TDEE Calibration:
     * After 14+ days of weight + food logs, compares moving-average weight delta against
     * average daily calories to infer real-world maintenance TDEE.
     */
    fun computeAdaptiveTdee(
        profile: UserProfileEntity,
        weightLogs: List<WeightLogEntity>,
        foodLogs: List<FoodLogEntity>
    ): AdaptiveTdeeResult {
        val theoretical = computeTheoreticalTdee(profile).roundToInt()
        val sortedW = weightLogs.sortedBy { it.dateEpochDay }
        if (sortedW.size < 14) {
            return AdaptiveTdeeResult(
                theoreticalTdee = theoretical,
                calibratedTdee = null,
                daysUsed = sortedW.size,
                explanation = "Log ${14 - sortedW.size} more days of weight & meals to unlock Adaptive TDEE."
            )
        }

        val recentW = sortedW.takeLast(28)
        val firstAvg = recentW.take(7).map { it.weightKg }.average()
        val lastAvg = recentW.takeLast(7).map { it.weightKg }.average()
        val spanDays = (recentW.last().dateEpochDay - recentW.first().dateEpochDay).coerceAtLeast(14)
        val deltaKg = lastAvg - firstAvg

        val startDay = recentW.first().dateEpochDay
        val endDay = recentW.last().dateEpochDay
        val dailyKcalTotals = foodLogs
            .filter { it.dateEpochDay in startDay..endDay }
            .groupBy { it.dateEpochDay }
            .values
            .map { dayList -> dayList.sumOf { it.kcal } }
            .filter { it > 600.0 }

        if (dailyKcalTotals.size < 7) {
            return AdaptiveTdeeResult(
                theoreticalTdee = theoretical,
                calibratedTdee = null,
                daysUsed = dailyKcalTotals.size,
                explanation = "Need at least 7 logged meal days in range to calibrate TDEE."
            )
        }

        val avgIntake = dailyKcalTotals.average()
        val impliedDailySurplus = (deltaKg * KCAL_PER_KG) / spanDays.toDouble()
        val calibrated = (avgIntake - impliedDailySurplus).roundToInt().coerceIn(1200, 4500)

        return AdaptiveTdeeResult(
            theoreticalTdee = theoretical,
            calibratedTdee = calibrated,
            daysUsed = recentW.size,
            explanation = "Calibrated from ${recentW.size}d trend (${String.format("%+.2f", deltaKg)} kg at ~${avgIntake.roundToInt()} kcal/day)."
        )
    }

    /**
     * Goal-Date Reverse Calculator with automatic safety guardrails:
     * - Warns if cut pace > 1.0 kg/week or bulk pace > 0.5 kg/week
     * - Enforces safe calorie floor (1,500 kcal men / 1,200 kcal women)
     * - Computes a 1-tap "Shift to Safe Date" recommendation
     */
    fun computeGoalDatePlan(
        profile: UserProfileEntity,
        tdee: Double,
        todayEpochDay: Long = LocalDate.now().toEpochDay()
    ): GoalDatePlan {
        val targetDay = if (profile.targetDateEpochDay > todayEpochDay) profile.targetDateEpochDay else todayEpochDay + 56
        val daysRem = (targetDay - todayEpochDay).coerceAtLeast(7)
        val kgToChange = profile.targetWeightKg - profile.currentWeightKg // negative = cut, positive = bulk
        val weeklyKg = (kgToChange / daysRem.toDouble()) * 7.0
        val dailyAdj = ((kgToChange * KCAL_PER_KG) / daysRem.toDouble()).roundToInt()

        val minFloor = if (profile.sex.equals("FEMALE", true)) 1200 else 1500
        val rawTargetKcal = tdee.roundToInt() + dailyAdj
        val clampedKcal = rawTargetKcal.coerceAtLeast(minFloor)

        val isCutTooFast = kgToChange < 0 && (abs(weeklyKg) > 1.0 || rawTargetKcal < minFloor)
        val isBulkTooFast = kgToChange > 0 && weeklyKg > 0.5
        val unsafe = isCutTooFast || isBulkTooFast

        val safeWeeklyRate = if (kgToChange < 0) -0.75 else 0.35
        val safeDays = if (abs(kgToChange) > 0.1) ceil((abs(kgToChange) / abs(safeWeeklyRate)) * 7.0).toLong().coerceAtLeast(14) else daysRem
        val safeTargetDay = todayEpochDay + safeDays

        val warning = when {
            isCutTooFast -> "Aggressive cut (${String.format("%.2f", abs(weeklyKg))} kg/wk) or below ${minFloor} kcal floor. Tap 'Shift to Safe Date' for sustainable fat loss."
            isBulkTooFast -> "Fast bulk (${String.format("%.2f", weeklyKg)} kg/wk > 0.5 kg/wk) increases fat gain. Shift to Safe Date for leaner gains."
            else -> null
        }

        return GoalDatePlan(
            daysRemaining = daysRem,
            requiredWeeklyKg = weeklyKg,
            dailyCalorieAdjustment = dailyAdj,
            targetDailyKcal = clampedKcal,
            isUnsafePace = unsafe,
            warningMessage = warning,
            safeTargetEpochDay = safeTargetDay
        )
    }

    /**
     * Computes moving average series for 7D, 14D, or 30D smoothing windows.
     */
    fun computeMovingAverage(logs: List<WeightLogEntity>, windowDays: Int): List<Pair<Long, Double>> {
        if (logs.isEmpty()) return emptyList()
        val sorted = logs.sortedBy { it.dateEpochDay }
        if (windowDays <= 1) return sorted.map { it.dateEpochDay to it.weightKg }
        return sorted.map { entry ->
            val window = sorted.filter { it.dateEpochDay in (entry.dateEpochDay - windowDays + 1)..entry.dateEpochDay }
            entry.dateEpochDay to window.map { it.weightKg }.average()
        }
    }

    fun evaluatePaceStatus(profile: UserProfileEntity, latestWeightKg: Double, todayEpochDay: Long = LocalDate.now().toEpochDay()): PaceStatus {
        val totalSpan = (profile.targetDateEpochDay - profile.startDateEpochDay).coerceAtLeast(1)
        val elapsed = (todayEpochDay - profile.startDateEpochDay).coerceIn(0, totalSpan)
        val expectedWeight = profile.startWeightKg + (profile.targetWeightKg - profile.startWeightKg) * (elapsed.toDouble() / totalSpan)
        val isCutting = profile.targetWeightKg < profile.startWeightKg
        val diffKg = if (isCutting) expectedWeight - latestWeightKg else latestWeightKg - expectedWeight
        val dailyRate = abs(profile.targetWeightKg - profile.startWeightKg) / totalSpan.toDouble()
        val daysDelta = if (dailyRate > 0.005) (diffKg / dailyRate).roundToInt() else 0

        return when {
            daysDelta >= 3 -> PaceStatus("Ahead by $daysDelta days", true)
            daysDelta <= -4 -> PaceStatus("Behind by ${abs(daysDelta)} days", false)
            else -> PaceStatus("On Track", true)
        }
    }
}
