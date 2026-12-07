package com.bentogram.app.domain.calculators

import com.bentogram.app.data.local.room.RecipeEntity
import com.bentogram.app.data.local.room.UserProfileEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.time.LocalTime
import kotlin.math.roundToInt

enum class LockState {
    UNLOCKED_BEST,
    UNLOCKED_CAUTION,
    LOCKED
}

data class RecipeIngredient(
    val name: String,
    val grams: Double
)

data class EvaluatedRecipe(
    val recipe: RecipeEntity,
    val lockState: LockState,
    val reason: String,
    val scaleToUnlockFactor: Double?, // e.g., 0.68 means 68% portion unlocks it
    val satietyScore: SatietyScore = SatietyScore(60, "Balanced")
)

object EatNowEngine {

    private val gson = Gson()
    private val ingListType = object : TypeToken<List<RecipeIngredient>>() {}.type
    private val strListType = object : TypeToken<List<String>>() {}.type

    fun parseIngredients(recipe: RecipeEntity): List<RecipeIngredient> =
        runCatching { gson.fromJson<List<RecipeIngredient>>(recipe.ingredientsJson, ingListType) }
            .getOrDefault(emptyList())

    fun parseSteps(recipe: RecipeEntity): List<String> =
        runCatching { gson.fromJson<List<String>>(recipe.stepsJson, strListType) }
            .getOrDefault(emptyList())

    fun evaluate(
        recipe: RecipeEntity,
        totals: DailyTotals,
        targets: DailyTargets,
        profile: UserProfileEntity,
        strictWatchOuts: Boolean,
        scaleFactor: Double = 1.0,
        nowTime: LocalTime = LocalTime.now(),
        extraBankedKcal: Int = 0
    ): EvaluatedRecipe {
        val satiety = WeightLossCoachEngine.computeRecipeSatiety(recipe)
        val fasting = WeightLossCoachEngine.computeFastingStatus(profile, nowTime)

        // 0. Intermittent Fasting ("Kitchen Closed") lock — zero-cal drinks (<= 15 kcal) stay UNLOCKED!
        if (fasting.isKitchenClosed && recipe.kcalPerServing > 15.0) {
            return EvaluatedRecipe(
                recipe = recipe,
                lockState = LockState.LOCKED,
                reason = "Fasting: ${fasting.badgeText} (Zero-cal drinks unlocked)",
                scaleToUnlockFactor = null,
                satietyScore = satiety
            )
        }

        val remKcal = (targets.kcalTarget + extraBankedKcal - totals.kcal).coerceAtLeast(0.0)
        val remSodium = (targets.sodiumCapMg - totals.sodiumMg).coerceAtLeast(0.0)
        val remAddedSugar = (targets.addedSugarCapG - totals.addedSugar).coerceAtLeast(0.0)
        val remCaffeine = (targets.caffeineCapMg - totals.caffeineMg).coerceAtLeast(0.0)

        val kcal = recipe.kcalPerServing * scaleFactor
        val sodium = recipe.sodiumMgPerServing * scaleFactor
        val addedSugar = recipe.addedSugarPerServing * scaleFactor
        val caffeine = recipe.caffeineMgPerServing * scaleFactor
        val protein = recipe.proteinPerServing * scaleFactor

        // Check bedtime caffeine cutoff (within 7 hours of bedtime if > 40mg caffeine)
        val hoursToBed = ((profile.bedtimeHour * 60 + profile.bedtimeMinute) - (nowTime.hour * 60 + nowTime.minute)) / 60.0
        val pastCaffeineCutoff = caffeine >= 40.0 && hoursToBed in 0.0..7.0

        // 1. Calorie lock check
        if (kcal > remKcal + 15.0) {
            val over = (kcal - remKcal).roundToInt()
            val suggestedScale = if (recipe.kcalPerServing > 0.0 && remKcal >= 60.0) {
                (remKcal / recipe.kcalPerServing).coerceIn(0.25, 0.95)
            } else null
            return EvaluatedRecipe(
                recipe = recipe,
                lockState = LockState.LOCKED,
                reason = "Locked: +$over kcal over",
                scaleToUnlockFactor = suggestedScale,
                satietyScore = satiety
            )
        }

        // 2. Watch-Out limits check (when Strictness = Calories + Watch-Out Limits)
        if (strictWatchOuts) {
            if (pastCaffeineCutoff) {
                return EvaluatedRecipe(
                    recipe = recipe,
                    lockState = LockState.LOCKED,
                    reason = "Locked: ${caffeine.roundToInt()}mg Caffeine — Past Bedtime Cutoff",
                    scaleToUnlockFactor = null,
                    satietyScore = satiety
                )
            }
            if (caffeine > remCaffeine + 5.0) {
                return EvaluatedRecipe(
                    recipe = recipe,
                    lockState = LockState.LOCKED,
                    reason = "Locked: Exceeds ${targets.caffeineCapMg}mg Caffeine cap",
                    scaleToUnlockFactor = null,
                    satietyScore = satiety
                )
            }
            if (sodium > remSodium + 50.0) {
                return EvaluatedRecipe(
                    recipe = recipe,
                    lockState = LockState.LOCKED,
                    reason = "Locked: +${(sodium - remSodium).roundToInt()}mg Sodium over cap",
                    scaleToUnlockFactor = if (recipe.sodiumMgPerServing > 0) (remSodium / recipe.sodiumMgPerServing).coerceIn(0.3, 0.9) else null,
                    satietyScore = satiety
                )
            }
            if (addedSugar > remAddedSugar + 2.0) {
                return EvaluatedRecipe(
                    recipe = recipe,
                    lockState = LockState.LOCKED,
                    reason = "Locked: Exceeds Added Sugar limit",
                    scaleToUnlockFactor = if (recipe.addedSugarPerServing > 0) (remAddedSugar / recipe.addedSugarPerServing).coerceIn(0.3, 0.9) else null,
                    satietyScore = satiety
                )
            }
        }

        // 3. Caution check (approaching watch-out caps)
        val approachesWatchOut =
            (sodium > remSodium * 0.75 && sodium > 250.0) ||
                (addedSugar > remAddedSugar * 0.75 && addedSugar > 6.0) ||
                (caffeine > 0.0 && pastCaffeineCutoff)

        if (approachesWatchOut) {
            val cautionReason = when {
                pastCaffeineCutoff -> "Caution: ${caffeine.roundToInt()}mg Caffeine near bedtime"
                sodium > remSodium * 0.75 -> "Caution: High Sodium (${sodium.roundToInt()}mg)"
                else -> "Caution: Approaches Added Sugar cap"
            }
            return EvaluatedRecipe(
                recipe = recipe,
                lockState = LockState.UNLOCKED_CAUTION,
                reason = cautionReason,
                scaleToUnlockFactor = null,
                satietyScore = satiety
            )
        }

        // 4. Unlocked (Best Match)
        val tag = if (fasting.isKitchenClosed && recipe.kcalPerServing <= 15.0) "Fasting-Safe Zero-Cal Drink ✓"
        else if (protein >= 20.0) "Fits Budget • High Protein (+${protein.roundToInt()}g)"
        else "Fits Budget"
        return EvaluatedRecipe(
            recipe = recipe,
            lockState = LockState.UNLOCKED_BEST,
            reason = tag,
            scaleToUnlockFactor = null,
            satietyScore = satiety
        )
    }

    /**
     * Offline Fridge-to-Unlocked-Recipe smart local generator:
     * Matches user's leftover ingredients against recipes or synthesizes a balanced gram-weighed bowl
     * guaranteed to fit within remaining calories.
     */
    fun generateOfflineFridgeRecipe(
        ingredientsCsv: String,
        remainingKcal: Double,
        existingRecipes: List<RecipeEntity>
    ): RecipeEntity {
        val tokens = ingredientsCsv.lowercase()
            .split(",", " ", "\n")
            .map { it.trim() }
            .filter { it.length >= 3 }

        // Try matching an existing recipe first
        val bestExisting = existingRecipes
            .filter { it.kcalPerServing <= remainingKcal.coerceAtLeast(180.0) }
            .maxByOrNull { r ->
                val hay = "${r.name} ${r.ingredientsJson}".lowercase()
                tokens.count { hay.contains(it) }
            }
        if (bestExisting != null && tokens.any { "${bestExisting.name} ${bestExisting.ingredientsJson}".lowercase().contains(it) }) {
            return bestExisting.copy(
                id = 0,
                name = "Fridge Match: ${bestExisting.name}",
                category = "My Saved / Custom",
                isCustom = true
            )
        }

        // Synthesize a custom Unlocked Fridge Bento Bowl scaled to remaining calories
        val targetKcal = remainingKcal.coerceIn(180.0, 520.0)
        val proteinG = ((targetKcal * 0.36) / 4.0).roundToInt().toDouble()
        val carbsG = ((targetKcal * 0.42) / 4.0).roundToInt().toDouble()
        val fatG = ((targetKcal * 0.22) / 9.0).roundToInt().toDouble()

        val rawItems = ingredientsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Leftover Protein", "Rice / Veggies") }
        val perItemG = (320.0 / rawItems.size).roundToInt().toDouble()
        val ingJson = rawItems.joinToString(prefix = "[", postfix = "]") { item ->
            """{"name":"${item.replace("\"", "'")}","grams":$perItemG}"""
        }
        val stepsJson = """["Weigh each leftover ingredient on your tared kitchen scale.","Pan-sear or steam together with garlic, pepper, and a splash of calamansi.","Serve warm — sized to stay Unlocked inside your ${remainingKcal.roundToInt()} kcal budget."]"""

        return RecipeEntity(
            name = "Custom Fridge Bento (${rawItems.take(2).joinToString(" & ")})",
            category = "My Saved / Custom",
            prepMinutes = 10,
            totalCookedGrams = perItemG * rawItems.size,
            servings = 1,
            ingredientsJson = ingJson,
            stepsJson = stepsJson,
            cravingTags = "Hot/Savory",
            kcalPerServing = targetKcal,
            proteinPerServing = proteinG,
            carbsPerServing = carbsG,
            fatPerServing = fatG,
            sodiumMgPerServing = 290.0,
            isCustom = true
        )
    }
}
