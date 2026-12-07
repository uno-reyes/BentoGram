package com.bentogram.app.data.local.room

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.sin

/**
 * Populates 30 days of realistic weight logs, meals, caffeine/sodium entries,
 * hydration, supplements, bowl presets, and recipes so every chart, animation,
 * lock state, and Trend Detective insight can be tested immediately.
 */
object DemoDataSeeder {

    suspend fun loadDemoData(db: BentoDatabase) {
        val today = LocalDate.now()
        val todayEpoch = today.toEpochDay()
        val zone = ZoneId.systemDefault()

        // Ensure base seeds exist
        if (db.foodItemDao().count() == 0) db.foodItemDao().insertAll(SeedData.initialFoods())
        if (db.bowlPresetDao().count() == 0) db.bowlPresetDao().insertAll(SeedData.initialBowlPresets())
        if (db.supplementDao().count() == 0) db.supplementDao().insertAll(SeedData.initialSupplements())
        if (db.recipeDao().count() == 0) db.recipeDao().insertAll(SeedData.initialRecipes())

        // Reset logs so demo data is clean & repeatable
        db.foodLogDao().deleteAll()
        db.hydrationLogDao().deleteAll()
        db.supplementLogDao().deleteAll()
        db.weightLogDao().deleteAll()

        // Profile configured for a realistic 12-week cut starting 30 days ago
        val profile = UserProfileEntity(
            id = 1,
            name = "Mika",
            sex = "MALE",
            age = 27,
            heightCm = 171.0,
            startWeightKg = 74.8,
            currentWeightKg = 72.6,
            targetWeightKg = 68.0,
            startDateEpochDay = todayEpoch - 29,
            targetDateEpochDay = todayEpoch + 65,
            activityLevel = "MODERATE",
            goalMode = "CUT",
            bodyFatPct = 18.4,
            bedtimeHour = 23,
            bedtimeMinute = 0,
            caffeineCapMg = 400,
            sodiumCapMg = 2300,
            addedSugarCapG = 30,
            satFatCapG = 22,
            baseWaterTargetMl = 2500,
            customAllergensCsv = "peanuts,shrimp",
            ghostPin = "1234",
            reduceMotion = false,
            sfxEnabled = true,
            sfxVolume = 0.75f,
            darkModePref = "SYSTEM",
            onlineAiEnabled = true,
            hasCompletedOnboarding = true,
            isDemoDataLoaded = true
        )
        db.userProfileDao().upsert(profile)

        val weightLogs = mutableListOf<WeightLogEntity>()
        val foodLogs = mutableListOf<FoodLogEntity>()
        val hydrationLogs = mutableListOf<HydrationLogEntity>()
        val suppLogs = mutableListOf<SupplementLogEntity>()

        val supplements = db.supplementDao().getAllOnce()
        val whey = supplements.firstOrNull { it.name.contains("Whey", true) }
        val creatine = supplements.firstOrNull { it.name.contains("Creatine", true) }
        val multi = supplements.firstOrNull { it.name.contains("Multi", true) }

        for (offset in 29 downTo 0) {
            val day = today.minusDays(offset.toLong())
            val epoch = day.toEpochDay()
            val dayStartMs = day.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
            val isWeekend = day.dayOfWeek.value >= 6
            // Realistic downward cut trend + mild natural noise + high-sodium spike 3 days ago!
            val progress = (29 - offset) / 29.0
            val baseWeight = 74.8 - (2.25 * progress)
            val sodiumSpikeBump = if (offset == 2) 0.75 else if (offset == 1) 0.35 else 0.0
            val noise = sin(offset * 1.4) * 0.18
            val weight = ((baseWeight + sodiumSpikeBump + noise) * 10.0).toInt() / 10.0
            val bf = if (offset % 14 == 0) (19.6 - progress * 1.2) else null

            weightLogs += WeightLogEntity(
                dateEpochDay = epoch,
                timestampMs = dayStartMs,
                weightKg = weight,
                bodyFatPct = bf,
                neckCm = if (bf != null) 38.0 else null,
                waistCm = if (bf != null) (86.5 - progress * 2.1) else null,
                // Deliberate mild NEAT step drop in last 4 days so Trend Detective catches it!
                steps = if (offset in 1..4) 4400 + (offset * 210) else 8400 + (offset * 213) % 3200,
                note = if (offset == 2) "Late salty ramen & canton night" else ""
            )

            // Today gets partial realistic day (so Eat Now has Unlocked & Locked items to test!)
            if (offset == 0) {
                val nowMs = System.currentTimeMillis()
                foodLogs += listOf(
                    FoodLogEntity(
                        dateEpochDay = epoch,
                        timestampMs = nowMs - 5 * 3600_000L,
                        mealType = "Breakfast",
                        foodName = "Rolled Oats (Dry)",
                        grams = 50.0,
                        portionLabel = "50g scale",
                        kcal = 195.0, protein = 8.5, carbs = 33.2, fiber = 5.3, sugar = 0.5, addedSugar = 0.0,
                        fat = 3.5, satFat = 0.6, sodiumMg = 2.0, caffeineMg = 0.0, source = "SCALE"
                    ),
                    FoodLogEntity(
                        dateEpochDay = epoch,
                        timestampMs = nowMs - 5 * 3600_000L + 60_000L,
                        mealType = "Breakfast",
                        foodName = "Boiled Egg (Whole)",
                        grams = 100.0,
                        portionLabel = "2 eggs",
                        kcal = 155.0, protein = 12.6, carbs = 1.1, fiber = 0.0, sugar = 1.1, addedSugar = 0.0,
                        fat = 10.6, satFat = 3.3, sodiumMg = 124.0, caffeineMg = 0.0, source = "SCALE"
                    ),
                    FoodLogEntity(
                        dateEpochDay = epoch,
                        timestampMs = nowMs - 4 * 3600_000L,
                        mealType = "Drink",
                        foodName = "Iced Americano (Unsweetened)",
                        grams = 350.0,
                        portionLabel = "1 tall cup",
                        kcal = 11.0, protein = 0.7, carbs = 1.4, fiber = 0.0, sugar = 0.0, addedSugar = 0.0,
                        fat = 0.0, satFat = 0.0, sodiumMg = 18.0, caffeineMg = 135.0, source = "VISUAL"
                    ),
                    FoodLogEntity(
                        dateEpochDay = epoch,
                        timestampMs = nowMs - 2 * 3600_000L,
                        mealType = "Lunch",
                        foodName = "Chicken Breast (Cooked)",
                        grams = 180.0,
                        portionLabel = "180g scale",
                        kcal = 297.0, protein = 55.8, carbs = 0.0, fiber = 0.0, sugar = 0.0, addedSugar = 0.0,
                        fat = 6.5, satFat = 1.8, sodiumMg = 133.0, caffeineMg = 0.0, source = "SCALE"
                    ),
                    FoodLogEntity(
                        dateEpochDay = epoch,
                        timestampMs = nowMs - 2 * 3600_000L + 60_000L,
                        mealType = "Lunch",
                        foodName = "White Rice (Cooked)",
                        grams = 180.0,
                        portionLabel = "180g scale",
                        kcal = 234.0, protein = 4.9, carbs = 50.8, fiber = 0.7, sugar = 0.2, addedSugar = 0.0,
                        fat = 0.5, satFat = 0.2, sodiumMg = 2.0, caffeineMg = 0.0, source = "SCALE"
                    ),
                    FoodLogEntity(
                        dateEpochDay = epoch,
                        timestampMs = nowMs - 90 * 60_000L,
                        mealType = "Snack",
                        foodName = "Chicken Adobo (Home-style)",
                        grams = 140.0,
                        portionLabel = "140g scale",
                        kcal = 277.0, protein = 30.1, carbs = 5.3, fiber = 0.3, sugar = 1.7, addedSugar = 0.7,
                        fat = 14.8, satFat = 4.1, sodiumMg = 952.0, caffeineMg = 0.0, source = "SCALE"
                    )
                )
                hydrationLogs += listOf(
                    HydrationLogEntity(dateEpochDay = epoch, timestampMs = nowMs - 5 * 3600_000L, ml = 500, note = "Morning water"),
                    HydrationLogEntity(dateEpochDay = epoch, timestampMs = nowMs - 3 * 3600_000L, ml = 500, note = "Gym bottle"),
                    HydrationLogEntity(dateEpochDay = epoch, timestampMs = nowMs - 3600_000L, ml = 450, note = "Lunch glass")
                )
                if (creatine != null) {
                    suppLogs += SupplementLogEntity(
                        dateEpochDay = epoch, timestampMs = nowMs - 4 * 3600_000L,
                        supplementId = creatine.id, supplementName = creatine.name,
                        amount = 5.0, unit = "g", isCreatine = true
                    )
                }
                if (multi != null) {
                    suppLogs += SupplementLogEntity(
                        dateEpochDay = epoch, timestampMs = nowMs - 4 * 3600_000L,
                        supplementId = multi.id, supplementName = multi.name,
                        amount = 1.0, unit = "cap", ironMg = 8.0, vitDMcg = 15.0
                    )
                }
            } else {
                // Historical 29 days — weekends slightly higher kcal, offset==3 high sodium!
                val extraWeekend = if (isWeekend) 320.0 else 0.0
                val daySodium = if (offset == 3) 3450.0 else 1650.0 + (offset * 73) % 520
                val dayKcal = 1780.0 + extraWeekend + ((offset * 47) % 140)
                val dayProtein = if (isWeekend) 125.0 else 148.0 + (offset % 14)

                foodLogs += FoodLogEntity(
                    dateEpochDay = epoch,
                    timestampMs = dayStartMs + 4 * 3600_000L,
                    mealType = "Lunch",
                    foodName = if (offset == 3) "Instant Pancit Canton & Adobo" else "Chicken Rice Bento",
                    grams = 520.0,
                    portionLabel = "Daily logged meals",
                    kcal = dayKcal,
                    protein = dayProtein,
                    carbs = (dayKcal * 0.42) / 4.0,
                    fiber = 22.0,
                    sugar = 24.0,
                    addedSugar = if (isWeekend) 26.0 else 12.0,
                    fat = (dayKcal * 0.25) / 9.0,
                    satFat = if (isWeekend) 18.0 else 11.0,
                    sodiumMg = daySodium,
                    caffeineMg = if (offset % 3 == 0) 210.0 else 120.0,
                    source = "SCALE"
                )
                hydrationLogs += HydrationLogEntity(
                    dateEpochDay = epoch,
                    timestampMs = dayStartMs + 6 * 3600_000L,
                    ml = 2400 + (offset % 4) * 150,
                    note = "Daily total"
                )
                if (whey != null && offset % 2 == 0) {
                    suppLogs += SupplementLogEntity(
                        dateEpochDay = epoch, timestampMs = dayStartMs + 9 * 3600_000L,
                        supplementId = whey.id, supplementName = whey.name,
                        amount = 30.0, unit = "g", kcal = 115.0, protein = 25.0, sodiumMg = 65.0
                    )
                }
            }
        }

        db.weightLogDao().upsertAll(weightLogs)
        db.foodLogDao().insertAll(foodLogs)
        db.hydrationLogDao().insertAll(hydrationLogs)
        db.supplementLogDao().insertAll(suppLogs)
    }
}
