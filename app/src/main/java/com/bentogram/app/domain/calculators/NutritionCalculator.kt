package com.bentogram.app.domain.calculators

import com.bentogram.app.data.local.room.FoodItemEntity
import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.data.local.room.SupplementLogEntity
import com.bentogram.app.data.local.room.UserProfileEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.pow
import kotlin.math.roundToInt

data class ScaledNutrients(
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fiber: Double,
    val sugar: Double,
    val addedSugar: Double,
    val fat: Double,
    val satFat: Double,
    val sodiumMg: Double,
    val caffeineMg: Double
)

data class DailyTargets(
    val kcalTarget: Int,
    val proteinTargetG: Int,
    val carbsTargetG: Int,
    val fatTargetG: Int,
    val waterTargetMl: Int,
    val waterBonusReasons: List<String>,
    val caffeineCapMg: Int,
    val sodiumCapMg: Int,
    val addedSugarCapG: Int,
    val satFatCapG: Int
)

data class DailyTotals(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fiber: Double,
    val sugar: Double,
    val addedSugar: Double,
    val fat: Double,
    val satFat: Double,
    val sodiumMg: Double,
    val caffeineMg: Double,
    val ironMg: Double,
    val vitDMcg: Double,
    val alcoholDrinks: Double,
    val waterMl: Int,
    val activeCaffeineAtBedtimeMg: Double,
    val hasCreatineToday: Boolean
)

object NutritionCalculator {

    fun scaleFood(food: FoodItemEntity, grams: Double): ScaledNutrients {
        val factor = (grams.coerceAtLeast(0.0)) / 100.0
        return ScaledNutrients(
            grams = grams,
            kcal = food.kcalPer100g * factor,
            protein = food.proteinPer100g * factor,
            carbs = food.carbsPer100g * factor,
            fiber = food.fiberPer100g * factor,
            sugar = food.sugarPer100g * factor,
            addedSugar = food.addedSugarPer100g * factor,
            fat = food.fatPer100g * factor,
            satFat = food.satFatPer100g * factor,
            sodiumMg = food.sodiumMgPer100g * factor,
            caffeineMg = food.caffeineMgPer100g * factor
        )
    }

    /**
     * Converts raw <-> cooked weight using standard yield ratios
     * (e.g., rice 2.8x, chicken breast 0.75x, beef 0.72x, pasta 2.2x).
     */
    fun convertRawCooked(grams: Double, ratio: Double, toCooked: Boolean): Double {
        if (ratio <= 0.0) return grams
        return if (toCooked) grams * ratio else grams / ratio
    }

    /**
     * Batch Recipe Yield Splitter: given total raw macros for a pot and final cooked weight (g),
     * calculates exact macros for a single weighed serving (g).
     */
    fun splitBatchServing(
        totalPotKcal: Double,
        totalPotProtein: Double,
        totalPotCarbs: Double,
        totalPotFat: Double,
        totalPotSodiumMg: Double,
        finalCookedPotGrams: Double,
        servingGrams: Double
    ): ScaledNutrients {
        val frac = if (finalCookedPotGrams > 0.0) servingGrams / finalCookedPotGrams else 0.0
        return ScaledNutrients(
            grams = servingGrams,
            kcal = totalPotKcal * frac,
            protein = totalPotProtein * frac,
            carbs = totalPotCarbs * frac,
            fiber = 0.0,
            sugar = 0.0,
            addedSugar = 0.0,
            fat = totalPotFat * frac,
            satFat = 0.0,
            sodiumMg = totalPotSodiumMg * frac,
            caffeineMg = 0.0
        )
    }

    /**
     * Models 5-hour caffeine half-life from each logged drink/pre-workout timestamp
     * to compute remaining active caffeine (mg) at the user's configured bedtime.
     */
    fun computeActiveCaffeineAtBedtime(
        entries: List<Pair<Long, Double>>, // (timestampMs, caffeineMg)
        bedtimeHour: Int,
        bedtimeMinute: Int,
        today: LocalDate = LocalDate.now()
    ): Double {
        if (entries.isEmpty()) return 0.0
        val zone = ZoneId.systemDefault()
        val bedtimeMs = today.atTime(LocalTime.of(bedtimeHour.coerceIn(0, 23), bedtimeMinute.coerceIn(0, 59)))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        return entries.sumOf { (ts, mg) ->
            if (mg <= 0.0) 0.0
            else {
                val hoursUntilBed = ((bedtimeMs - ts).toDouble() / 3_600_000.0).coerceAtLeast(0.0)
                mg * 0.5.pow(hoursUntilBed / 5.0)
            }
        }
    }

    fun computeDailyTotals(
        foodLogs: List<FoodLogEntity>,
        suppLogs: List<SupplementLogEntity>,
        waterMl: Int,
        profile: UserProfileEntity
    ): DailyTotals {
        val caffeineEntries = mutableListOf<Pair<Long, Double>>()
        foodLogs.filter { it.caffeineMg > 0 }.forEach { caffeineEntries += it.timestampMs to it.caffeineMg }
        suppLogs.filter { it.caffeineMg > 0 }.forEach { caffeineEntries += it.timestampMs to it.caffeineMg }

        val activeAtBed = computeActiveCaffeineAtBedtime(
            entries = caffeineEntries,
            bedtimeHour = profile.bedtimeHour,
            bedtimeMinute = profile.bedtimeMinute
        )

        return DailyTotals(
            kcal = foodLogs.sumOf { it.kcal } + suppLogs.sumOf { it.kcal },
            protein = foodLogs.sumOf { it.protein } + suppLogs.sumOf { it.protein },
            carbs = foodLogs.sumOf { it.carbs } + suppLogs.sumOf { it.carbs },
            fiber = foodLogs.sumOf { it.fiber },
            sugar = foodLogs.sumOf { it.sugar },
            addedSugar = foodLogs.sumOf { it.addedSugar },
            fat = foodLogs.sumOf { it.fat } + suppLogs.sumOf { it.fat },
            satFat = foodLogs.sumOf { it.satFat },
            sodiumMg = foodLogs.sumOf { it.sodiumMg } + suppLogs.sumOf { it.sodiumMg },
            caffeineMg = foodLogs.sumOf { it.caffeineMg } + suppLogs.sumOf { it.caffeineMg },
            ironMg = suppLogs.sumOf { it.ironMg },
            vitDMcg = suppLogs.sumOf { it.vitDMcg },
            alcoholDrinks = foodLogs.sumOf { it.alcoholDrinks },
            waterMl = waterMl,
            activeCaffeineAtBedtimeMg = activeAtBed,
            hasCreatineToday = suppLogs.any { it.isCreatine }
        )
    }

    /**
     * Computes daily calorie/macro targets (using Mifflin-St Jeor or Katch-McArdle if BF% logged)
     * plus auto-adjusted hydration bonuses (+250-500ml for high sodium, creatine, or caffeine).
     */
    fun computeDailyTargets(
        profile: UserProfileEntity,
        totals: DailyTotals,
        calibratedTdeeOverride: Double? = null
    ): DailyTargets {
        val bmr = if (profile.bodyFatPct != null && profile.bodyFatPct in 4.0..55.0) {
            val lbm = profile.currentWeightKg * (1.0 - profile.bodyFatPct / 100.0)
            370.0 + (21.6 * lbm) // Katch-McArdle
        } else {
            val exactAge = BodyMetricsEngine.effectiveAge(profile)
            val base = 10.0 * profile.currentWeightKg + 6.25 * profile.heightCm - 5.0 * exactAge
            if (profile.sex.equals("FEMALE", true)) base - 161.0 else base + 5.0 // Mifflin-St Jeor
        }

        val mult = when (profile.activityLevel) {
            "SEDENTARY" -> 1.2
            "LIGHT" -> 1.375
            "MODERATE" -> 1.55
            "ACTIVE" -> 1.725
            "VERY_ACTIVE" -> 1.9
            else -> 1.55
        }

        val tdee = calibratedTdeeOverride ?: (bmr * mult)
        val isRefeedToday = WeightLossCoachEngine.isRefeedToday(profile)
        val delta = if (isRefeedToday) {
            0.0 // Planned Refeed: Full Maintenance TDEE today!
        } else {
            when (profile.goalMode) {
                "CUT" -> -450.0
                "RECOMP" -> -100.0
                "LEAN_BULK" -> 250.0
                "FAST_GAIN" -> 450.0
                else -> -350.0
            }
        }
        val floor = if (profile.sex.equals("FEMALE", true)) 1200.0 else 1500.0
        val kcalTarget = (tdee + delta).coerceAtLeast(floor).roundToInt()

        val proteinPerKg = when (profile.goalMode) {
            "CUT" -> 2.1
            "RECOMP" -> 2.0
            "LEAN_BULK" -> 1.8
            else -> 1.7
        }
        val proteinG = (profile.currentWeightKg * proteinPerKg).roundToInt().coerceIn(70, 260)
        val fatG = (profile.currentWeightKg * 0.8).roundToInt().coerceIn(40, 120)
        val remainingKcal = (kcalTarget - (proteinG * 4) - (fatG * 9)).coerceAtLeast(200)
        val carbsG = (remainingKcal / 4.0).roundToInt()

        var waterBonus = 0
        val reasons = mutableListOf<String>()
        if (totals.hasCreatineToday) {
            waterBonus += 500
            reasons += "+500ml Creatine"
        }
        if (totals.caffeineMg >= 100.0) {
            waterBonus += 250
            reasons += "+250ml Caffeine"
        }
        if (totals.sodiumMg >= 1800.0) {
            waterBonus += 350
            reasons += "+350ml High Sodium"
        }

        return DailyTargets(
            kcalTarget = kcalTarget,
            proteinTargetG = proteinG,
            carbsTargetG = carbsG,
            fatTargetG = fatG,
            waterTargetMl = profile.baseWaterTargetMl + waterBonus,
            waterBonusReasons = reasons,
            caffeineCapMg = profile.caffeineCapMg,
            sodiumCapMg = profile.sodiumCapMg,
            addedSugarCapG = profile.addedSugarCapG,
            satFatCapG = profile.satFatCapG
        )
    }
}
