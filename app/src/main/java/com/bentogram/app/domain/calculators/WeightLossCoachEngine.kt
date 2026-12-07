package com.bentogram.app.domain.calculators

import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.data.local.room.RecipeEntity
import com.bentogram.app.data.local.room.UserProfileEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

data class FastingStatus(
    val enabled: Boolean,
    val isKitchenClosed: Boolean,
    val badgeText: String
)

data class SatietyScore(
    val score: Int, // 1..100
    val label: String // "Super Filling", "High Volume", "Balanced", "Calorie-Dense"
)

data class LiquidCalorieNudge(
    val drinkNames: List<String>,
    val totalLiquidKcal: Int,
    val message: String
)

/**
 * Pure offline math engine for all 7 Built-In Weight-Loss Techniques:
 * 1. Weekly Calorie Banking (Weekend Bento Bank)
 * 2. Volume Eating & Satiety Score
 * 3. Intermittent Fasting ("Kitchen Closed")
 * 4. NEAT Step-Floor Protection
 * 5. Protein & Fiber Pacing + Liquid Calorie Nudge
 * 6. Scheduled Diet Breaks / Planned Refeed Days
 * 7. 10-Minute Craving Pause (UI countdown)
 */
object WeightLossCoachEngine {

    /**
     * #1 Weekly Calorie Banking:
     * Sums calories eaten UNDER target on Mon–Thu (or prior days this week) up to weeklyBankCapKcal,
     * available as a "Weekend Bento Bank" on Fri/Sat/Sun (or displayed all week as accumulated bank).
     */
    fun computeWeeklyBankedKcal(
        profile: UserProfileEntity,
        dailyTargetKcal: Int,
        recentFoodLogs: List<FoodLogEntity>,
        today: LocalDate = LocalDate.now()
    ): Int {
        if (!profile.weeklyBankingEnabled) return 0
        val monday = today.with(DayOfWeek.MONDAY).toEpochDay()
        val todayEpoch = today.toEpochDay()
        if (todayEpoch <= monday) return 0

        val byDay = recentFoodLogs
            .filter { it.dateEpochDay in monday until todayEpoch }
            .groupBy { it.dateEpochDay }

        var banked = 0.0
        for (d in monday until todayEpoch) {
            val dayLogs = byDay[d] ?: continue
            val eaten = dayLogs.sumOf { it.kcal }
            if (eaten >= 600.0 && eaten < dailyTargetKcal) {
                banked += (dailyTargetKcal - eaten).coerceAtMost(300.0) // safe max 300/day bank
            }
        }
        return banked.roundToInt().coerceIn(0, profile.weeklyBankCapKcal)
    }

    /**
     * #2 Volume Eating & Satiety Score (1..100):
     * Rewards low calorie density (kcal per 100g) + high protein + high gram volume.
     */
    fun computeRecipeSatiety(recipe: RecipeEntity): SatietyScore {
        val grams = recipe.totalCookedGrams.coerceAtLeast(30.0)
        val kcalPer100g = (recipe.kcalPerServing / grams) * 100.0
        val proteinPer100kcal = if (recipe.kcalPerServing > 0) (recipe.proteinPerServing / recipe.kcalPerServing) * 100.0 else 0.0

        val densityScore = (100.0 - (kcalPer100g - 60.0) * 0.35).coerceIn(10.0, 70.0)
        val proteinBonus = (proteinPer100kcal * 3.2).coerceIn(0.0, 30.0)
        val total = (densityScore + proteinBonus).roundToInt().coerceIn(10, 100)

        val label = when {
            total >= 78 -> "Super Filling"
            total >= 62 -> "High Volume"
            total >= 45 -> "Balanced"
            else -> "Calorie-Dense"
        }
        return SatietyScore(total, label)
    }

    /**
     * #3 Intermittent Fasting ("Kitchen Closed") Status:
     */
    fun computeFastingStatus(
        profile: UserProfileEntity,
        now: LocalTime = LocalTime.now()
    ): FastingStatus {
        if (!profile.fastingEnabled) {
            return FastingStatus(enabled = false, isKitchenClosed = false, badgeText = "Fasting Off")
        }
        val startMin = profile.eatingWindowStartHour.coerceIn(0, 23) * 60
        val endMin = profile.eatingWindowEndHour.coerceIn(0, 23) * 60
        val nowMin = now.hour * 60 + now.minute

        val isOpen = if (startMin < endMin) {
            nowMin in startMin until endMin
        } else {
            nowMin >= startMin || nowMin < endMin
        }

        if (isOpen) {
            val minsLeft = if (endMin >= nowMin) endMin - nowMin else (24 * 60 - nowMin) + endMin
            val h = minsLeft / 60
            val m = minsLeft % 60
            return FastingStatus(
                enabled = true,
                isKitchenClosed = false,
                badgeText = "Kitchen Open • ${h}h ${m}m left"
            )
        } else {
            val minsToOpen = if (startMin >= nowMin) startMin - nowMin else (24 * 60 - nowMin) + startMin
            val h = minsToOpen / 60
            val m = minsToOpen % 60
            return FastingStatus(
                enabled = true,
                isKitchenClosed = true,
                badgeText = "Kitchen Opens in ${h}h ${m}m"
            )
        }
    }

    /**
     * #5a Protein & Fiber Pacing Check:
     */
    fun computeProteinFiberPacing(
        totals: DailyTotals,
        targets: DailyTargets,
        nowHour: Int = LocalTime.now().hour
    ): String {
        val pNow = totals.protein.roundToInt()
        val pGoal = targets.proteinTargetG
        val pRem = (pGoal - pNow).coerceAtLeast(0)
        val fiberNow = totals.fiber.roundToInt()
        return when {
            pNow >= pGoal -> "Protein goal hit ($pNow/${pGoal}g) & ${fiberNow}g fiber — great satiety!"
            nowHour >= 16 && pRem >= 45 -> "Protein so far: ${pNow}g / ${pGoal}g — aim for a high-protein dinner (+${pRem}g left)."
            fiberNow < 12 && nowHour >= 14 -> "Protein: ${pNow}g / ${pGoal}g • Fiber is low (${fiberNow}g) — add veggies or oats."
            else -> "Protein pacing: ${pNow}g / ${pGoal}g (${pRem}g left) • Fiber: ${fiberNow}g."
        }
    }

    /**
     * #5b Liquid Calorie Nudge:
     * Flags high-calorie sugary drinks (milk tea, 3-in-1 coffee, soda, juices).
     */
    fun detectLiquidCalorieNudge(todayFoodLogs: List<FoodLogEntity>): LiquidCalorieNudge? {
        val sugaryDrinks = todayFoodLogs.filter { log ->
            val isDrink = log.mealType.equals("Drink", true) ||
                log.foodName.contains("milk tea", true) ||
                log.foodName.contains("3-in-1", true) ||
                log.foodName.contains("soda", true) ||
                log.foodName.contains("cola", true) ||
                log.foodName.contains("juice", true) ||
                log.foodName.contains("energy drink", true) ||
                log.foodName.contains("latte", true)
            isDrink && log.kcal >= 60.0 && (log.sugar >= 7.0 || log.addedSugar >= 5.0)
        }
        if (sugaryDrinks.isEmpty()) return null
        val totalKcal = sugaryDrinks.sumOf { it.kcal }.roundToInt()
        val names = sugaryDrinks.map { it.foodName }.distinct()
        return LiquidCalorieNudge(
            drinkNames = names,
            totalLiquidKcal = totalKcal,
            message = "Liquid calories (${totalKcal} kcal from ${names.first()}) don't fill you up — swap to Iced Americano or zero-sugar to save ~${totalKcal} kcal?"
        )
    }

    /**
     * #6 Planned Refeed (Maintenance Day) check:
     */
    fun isRefeedToday(profile: UserProfileEntity, todayEpochDay: Long = LocalDate.now().toEpochDay()): Boolean =
        profile.refeedEpochDay == todayEpochDay
}
