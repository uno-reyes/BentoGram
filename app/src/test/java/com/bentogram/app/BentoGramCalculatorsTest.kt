package com.bentogram.app

import com.bentogram.app.data.local.room.SeedData
import com.bentogram.app.data.local.room.UserProfileEntity
import com.bentogram.app.domain.calculators.*
import com.bentogram.app.domain.scanner.NutritionLabelParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class BentoGramCalculatorsTest {

    @Test
    fun seedDataHas100PlusFoodsAnd30PlusRecipes() {
        assertTrue("Expected 100+ foods", SeedData.initialFoods().size >= 100)
        assertTrue("Expected 30+ recipes", SeedData.initialRecipes().size >= 30)
    }

    @Test
    fun per100gScalingAndRawCookedConversionAreAccurate() {
        val chicken = SeedData.initialFoods().first { it.name.contains("Chicken Breast (Cooked)") }
        val scaled = NutritionCalculator.scaleFood(chicken, 150.0)
        assertEquals(247.5, scaled.kcal, 0.5)
        assertEquals(46.5, scaled.protein, 0.5)

        val cookedRice = NutritionCalculator.convertRawCooked(100.0, 2.8, toCooked = true)
        assertEquals(280.0, cookedRice, 0.01)
    }

    @Test
    fun caffeineHalfLifeDecayIsExact() {
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val fiveHoursBeforeBed = today.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val activeAt23 = NutritionCalculator.computeActiveCaffeineAtBedtime(
            entries = listOf(fiveHoursBeforeBed to 200.0),
            bedtimeHour = 23,
            bedtimeMinute = 0,
            today = today
        )
        assertEquals(100.0, activeAt23, 0.5)
    }

    @Test
    fun taglishMealParserMatchesFilipinoAndEnglishItems() {
        val catalog = SeedData.initialFoods()
        val parsed = TaglishMealParser.parse("180g kanin, 2 boiled eggs, 1 scoop whey, iced 3-in-1 coffee", catalog)
        assertEquals(4, parsed.size)
        assertTrue(parsed.all { it.matchedFood != null })
        assertEquals(180.0, parsed[0].grams, 0.1)
    }

    @Test
    fun navyBodyFatAndGoalDateSafetyGuardrailWork() {
        val bf = BodyMetricsEngine.computeNavyBodyFat(
            sex = "MALE", weightKg = 74.0, heightCm = 172.0, neckCm = 38.0, waistCm = 86.0
        )
        assertTrue(bf.bodyFatPct in 10.0..28.0)
        assertEquals(74.0, bf.fatMassKg + bf.leanBodyMassKg, 0.01)

        val today = LocalDate.now().toEpochDay()
        val aggressiveProfile = UserProfileEntity(
            sex = "MALE",
            currentWeightKg = 80.0,
            targetWeightKg = 70.0,
            startDateEpochDay = today,
            targetDateEpochDay = today + 21 // 10kg in 3 weeks -> unsafe!
        )
        val plan = BodyMetricsEngine.computeGoalDatePlan(aggressiveProfile, 2400.0, today)
        assertTrue(plan.isUnsafePace)
        assertTrue(plan.targetDailyKcal >= 1500)
        assertTrue(plan.safeTargetEpochDay > aggressiveProfile.targetDateEpochDay)
    }

    @Test
    fun eatNowLockAndScaleToUnlockWork() {
        val recipe = SeedData.initialRecipes().first { it.kcalPerServing >= 450.0 }
        val profile = UserProfileEntity(bedtimeHour = 23, bedtimeMinute = 0)
        val totals = DailyTotals(1700.0, 120.0, 180.0, 20.0, 15.0, 5.0, 50.0, 10.0, 1200.0, 100.0, 0.0, 0.0, 0.0, 2000, 20.0, false)
        val targets = DailyTargets(2000, 150, 200, 60, 2500, emptyList(), 400, 2300, 30, 22)

        val eval = EatNowEngine.evaluate(recipe, totals, targets, profile, strictWatchOuts = true, scaleFactor = 1.0, nowTime = LocalTime.of(12, 0))
        assertEquals(LockState.LOCKED, eval.lockState)
        assertNotNull(eval.scaleToUnlockFactor)

        val unlocked = EatNowEngine.evaluate(recipe, totals, targets, profile, strictWatchOuts = true, scaleFactor = eval.scaleToUnlockFactor!!, nowTime = LocalTime.of(12, 0))
        assertNotEquals(LockState.LOCKED, unlocked.lockState)
    }

    @Test
    fun redFlagScannerDetectsHiddenSugarCaffeineAndAllergens() {
        val flags = NutritionLabelParser.scanIngredientRedFlags(
            "Ingredients: Maltodextrin, High Fructose Corn Syrup, Guarana, Roasted Peanuts",
            "peanuts,shrimp"
        )
        assertTrue(flags.hiddenSugars.isNotEmpty())
        assertTrue(flags.hiddenCaffeine.contains("guarana"))
        assertTrue(flags.matchedAllergens.contains("peanuts"))
    }

    @Test
    fun weightLossTechniquesEngineWorksEndToEnd() {
        // 1. Satiety / Volume Eating score: High-protein veggie bowl scores higher than calorie-dense snack
        val chickenBowl = SeedData.initialRecipes().first { it.name.contains("Matcha Bento Chicken") }
        val satiety = WeightLossCoachEngine.computeRecipeSatiety(chickenBowl)
        assertTrue("Expected high satiety score", satiety.score >= 60)

        // 2. Intermittent Fasting: Kitchen Closed locks meals, keeps zero-cal Americano unlocked
        val fastingProfile = UserProfileEntity(fastingEnabled = true, eatingWindowStartHour = 12, eatingWindowEndHour = 20)
        val morning = LocalTime.of(9, 30)
        val fStatus = WeightLossCoachEngine.computeFastingStatus(fastingProfile, morning)
        assertTrue(fStatus.isKitchenClosed)

        val americano = SeedData.initialRecipes().first { it.name.contains("Iced Black Americano") }
        val totals = DailyTotals(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, false)
        val targets = DailyTargets(2000, 150, 200, 60, 2500, emptyList(), 400, 2300, 30, 22)

        val lockedMeal = EatNowEngine.evaluate(chickenBowl, totals, targets, fastingProfile, true, nowTime = morning)
        val unlockedCoffee = EatNowEngine.evaluate(americano, totals, targets, fastingProfile, true, nowTime = morning)
        assertEquals(LockState.LOCKED, lockedMeal.lockState)
        assertEquals(LockState.UNLOCKED_BEST, unlockedCoffee.lockState)

        // 3. Planned Refeed raises today's budget to full TDEE
        val today = LocalDate.now().toEpochDay()
        val cutTargets = NutritionCalculator.computeDailyTargets(UserProfileEntity(goalMode = "CUT"), totals)
        val refeedTargets = NutritionCalculator.computeDailyTargets(UserProfileEntity(goalMode = "CUT", refeedEpochDay = today), totals)
        assertTrue(refeedTargets.kcalTarget > cutTargets.kcalTarget + 300)
    }
}
