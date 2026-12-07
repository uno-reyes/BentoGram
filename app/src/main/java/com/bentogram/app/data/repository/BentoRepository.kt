package com.bentogram.app.data.repository

import com.bentogram.app.data.local.room.*
import com.bentogram.app.domain.calculators.NutritionCalculator
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class BentoBackupPayload(
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val profile: UserProfileEntity?,
    val foods: List<FoodItemEntity>,
    val foodLogs: List<FoodLogEntity>,
    val bowlPresets: List<BowlPresetEntity>,
    val hydrationLogs: List<HydrationLogEntity>,
    val supplements: List<SupplementEntity>,
    val supplementLogs: List<SupplementLogEntity>,
    val recipes: List<RecipeEntity>,
    val weightLogs: List<WeightLogEntity>
)

class BentoRepository(private val db: BentoDatabase) {

    private val gson = Gson()

    suspend fun ensureSeeded() {
        if (db.foodItemDao().count() == 0) {
            db.foodItemDao().insertAll(SeedData.initialFoods())
        }
        if (db.bowlPresetDao().count() == 0) {
            db.bowlPresetDao().insertAll(SeedData.initialBowlPresets())
        }
        if (db.supplementDao().count() == 0) {
            db.supplementDao().insertAll(SeedData.initialSupplements())
        }
        if (db.recipeDao().count() == 0) {
            db.recipeDao().insertAll(SeedData.initialRecipes())
        }
        if (db.userProfileDao().getProfileOnce() == null) {
            val today = LocalDate.now().toEpochDay()
            db.userProfileDao().upsert(
                UserProfileEntity(
                    startDateEpochDay = today,
                    targetDateEpochDay = today + 84
                )
            )
        }
    }

    suspend fun loadDemoData() {
        DemoDataSeeder.loadDemoData(db)
    }

    suspend fun clearDemoData() {
        db.foodLogDao().deleteAll()
        db.hydrationLogDao().deleteAll()
        db.supplementLogDao().deleteAll()
        db.weightLogDao().deleteAll()
        val current = getProfileOnce()
        db.userProfileDao().upsert(current.copy(isDemoDataLoaded = false))
    }

    // === Profile ===
    fun observeProfile(): Flow<UserProfileEntity> =
        db.userProfileDao().observeProfile().map { it ?: UserProfileEntity() }

    suspend fun getProfileOnce(): UserProfileEntity =
        db.userProfileDao().getProfileOnce() ?: UserProfileEntity()

    suspend fun updateProfile(profile: UserProfileEntity) =
        db.userProfileDao().upsert(profile)

    // === Foods ===
    fun observeFoods(query: String = ""): Flow<List<FoodItemEntity>> =
        if (query.isBlank()) db.foodItemDao().observeAll() else db.foodItemDao().search(query)

    suspend fun getAllFoodsOnce(): List<FoodItemEntity> = db.foodItemDao().getAllOnce()

    suspend fun findFoodByBarcode(barcode: String): FoodItemEntity? =
        db.foodItemDao().findByBarcode(barcode)

    suspend fun saveFood(item: FoodItemEntity): Long = db.foodItemDao().insert(item)

    // === Food Logs ===
    fun observeFoodLogsForDay(epochDay: Long): Flow<List<FoodLogEntity>> =
        db.foodLogDao().observeByDay(epochDay)

    fun observeFoodLogsRange(startDay: Long, endDay: Long): Flow<List<FoodLogEntity>> =
        db.foodLogDao().observeRange(startDay, endDay)

    fun observeFrequentFoods(): Flow<List<FoodLogEntity>> =
        db.foodLogDao().observeFrequentFoods()

    suspend fun logFood(
        food: FoodItemEntity,
        grams: Double,
        mealType: String,
        portionLabel: String = "${grams.toInt()}g",
        source: String = "SCALE",
        alcoholDrinks: Double = 0.0,
        photoPath: String? = null,
        epochDay: Long = LocalDate.now().toEpochDay()
    ): Long {
        val scaled = NutritionCalculator.scaleFood(food, grams)
        return db.foodLogDao().insert(
            FoodLogEntity(
                dateEpochDay = epochDay,
                timestampMs = System.currentTimeMillis(),
                mealType = mealType,
                foodId = food.id,
                foodName = food.name,
                grams = grams,
                portionLabel = portionLabel,
                kcal = scaled.kcal,
                protein = scaled.protein,
                carbs = scaled.carbs,
                fiber = scaled.fiber,
                sugar = scaled.sugar,
                addedSugar = scaled.addedSugar,
                fat = scaled.fat,
                satFat = scaled.satFat,
                sodiumMg = scaled.sodiumMg,
                caffeineMg = scaled.caffeineMg,
                alcoholDrinks = alcoholDrinks,
                source = source,
                photoPath = photoPath
            )
        )
    }

    suspend fun logDirectFoodEntry(entry: FoodLogEntity): Long = db.foodLogDao().insert(entry)

    suspend fun deleteFoodLog(log: FoodLogEntity) = db.foodLogDao().delete(log)

    suspend fun copyYesterdayLogs(todayEpochDay: Long = LocalDate.now().toEpochDay()): Int {
        val yesterday = db.foodLogDao().getByDayOnce(todayEpochDay - 1)
        if (yesterday.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val copied = yesterday.map {
            it.copy(id = 0, dateEpochDay = todayEpochDay, timestampMs = now)
        }
        db.foodLogDao().insertAll(copied)
        return copied.size
    }

    // === Bowl Presets ===
    fun observeBowlPresets(): Flow<List<BowlPresetEntity>> = db.bowlPresetDao().observeAll()

    suspend fun saveBowlPreset(name: String, tareGrams: Double, iconType: String = "BOWL") {
        db.bowlPresetDao().insert(BowlPresetEntity(name = name, tareGrams = tareGrams, iconType = iconType))
    }

    suspend fun deleteBowlPreset(preset: BowlPresetEntity) = db.bowlPresetDao().delete(preset)

    // === Hydration ===
    fun observeHydrationForDay(epochDay: Long): Flow<List<HydrationLogEntity>> =
        db.hydrationLogDao().observeByDay(epochDay)

    suspend fun addWater(ml: Int, note: String = "Water", epochDay: Long = LocalDate.now().toEpochDay()) {
        db.hydrationLogDao().insert(
            HydrationLogEntity(dateEpochDay = epochDay, ml = ml, note = note)
        )
    }

    // === Supplements ===
    fun observeSupplements(): Flow<List<SupplementEntity>> = db.supplementDao().observeAll()

    fun observeSupplementLogsForDay(epochDay: Long): Flow<List<SupplementLogEntity>> =
        db.supplementLogDao().observeByDay(epochDay)

    suspend fun saveSupplement(supp: SupplementEntity): Long = db.supplementDao().insert(supp)

    suspend fun logSupplement(
        supp: SupplementEntity,
        amount: Double,
        epochDay: Long = LocalDate.now().toEpochDay()
    ) {
        val factor = if (supp.servingAmount > 0.0) amount / supp.servingAmount else 1.0
        db.supplementLogDao().insert(
            SupplementLogEntity(
                dateEpochDay = epochDay,
                timestampMs = System.currentTimeMillis(),
                supplementId = supp.id,
                supplementName = supp.name,
                amount = amount,
                unit = supp.unit,
                kcal = supp.kcalPerServing * factor,
                protein = supp.proteinPerServing * factor,
                carbs = supp.carbsPerServing * factor,
                fat = supp.fatPerServing * factor,
                caffeineMg = supp.caffeineMgPerServing * factor,
                sodiumMg = supp.sodiumMgPerServing * factor,
                ironMg = supp.ironMgPerServing * factor,
                vitDMcg = supp.vitDMcgPerServing * factor,
                isCreatine = supp.isCreatine
            )
        )
        // Decrement tub/bottle inventory
        val updatedRemaining = (supp.totalRemaining - amount).coerceAtLeast(0.0)
        db.supplementDao().update(supp.copy(totalRemaining = updatedRemaining))
    }

    suspend fun deleteSupplementLog(log: SupplementLogEntity) = db.supplementLogDao().delete(log)

    // === Recipes ===
    fun observeRecipes(): Flow<List<RecipeEntity>> = db.recipeDao().observeAll()

    suspend fun saveRecipe(recipe: RecipeEntity): Long = db.recipeDao().insert(recipe)

    suspend fun logRecipe(
        recipe: RecipeEntity,
        scaleFactor: Double = 1.0,
        epochDay: Long = LocalDate.now().toEpochDay()
    ) {
        val pctLabel = if (scaleFactor < 0.99) " (${(scaleFactor * 100).toInt()}% scaled)" else ""
        db.foodLogDao().insert(
            FoodLogEntity(
                dateEpochDay = epochDay,
                timestampMs = System.currentTimeMillis(),
                mealType = if (recipe.category == "Drinks & Coffee") "Drink" else "Meal",
                foodName = "${recipe.name}$pctLabel",
                grams = recipe.totalCookedGrams * scaleFactor,
                portionLabel = "${(recipe.totalCookedGrams * scaleFactor).toInt()}g recipe",
                kcal = recipe.kcalPerServing * scaleFactor,
                protein = recipe.proteinPerServing * scaleFactor,
                carbs = recipe.carbsPerServing * scaleFactor,
                sugar = recipe.sugarPerServing * scaleFactor,
                addedSugar = recipe.addedSugarPerServing * scaleFactor,
                fat = recipe.fatPerServing * scaleFactor,
                satFat = recipe.satFatPerServing * scaleFactor,
                sodiumMg = recipe.sodiumMgPerServing * scaleFactor,
                caffeineMg = recipe.caffeineMgPerServing * scaleFactor,
                source = "RECIPE"
            )
        )
    }

    // === Weight & Progress Photos ===
    fun observeWeightLogs(): Flow<List<WeightLogEntity>> = db.weightLogDao().observeAll()

    suspend fun logWeight(entry: WeightLogEntity) {
        db.weightLogDao().upsert(entry)
        val profile = getProfileOnce()
        db.userProfileDao().upsert(
            profile.copy(
                currentWeightKg = entry.weightKg,
                bodyFatPct = entry.bodyFatPct ?: profile.bodyFatPct
            )
        )
    }

    fun observeProgressPhotos(): Flow<List<ProgressPhotoEntity>> = db.progressPhotoDao().observeAll()

    suspend fun saveProgressPhoto(photo: ProgressPhotoEntity) = db.progressPhotoDao().insert(photo)

    suspend fun deleteProgressPhoto(photo: ProgressPhotoEntity) = db.progressPhotoDao().delete(photo)

    // === Offline AI Queue ===
    fun observeAiQueue(): Flow<List<OfflineAiQueueEntity>> = db.offlineAiQueueDao().observeAll()

    suspend fun enqueueAiTask(task: OfflineAiQueueEntity): Long = db.offlineAiQueueDao().insert(task)

    suspend fun getPendingAiTasks(): List<OfflineAiQueueEntity> = db.offlineAiQueueDao().getPending()

    suspend fun updateAiTask(task: OfflineAiQueueEntity) = db.offlineAiQueueDao().update(task)

    // === Backup & Export (JSON / CSV) ===
    suspend fun exportBackupJson(): String {
        val payload = BentoBackupPayload(
            profile = db.userProfileDao().getProfileOnce(),
            foods = db.foodItemDao().getAllOnce(),
            foodLogs = db.foodLogDao().getAllOnce(),
            bowlPresets = db.bowlPresetDao().getAllOnce(),
            hydrationLogs = db.hydrationLogDao().getAllOnce(),
            supplements = db.supplementDao().getAllOnce(),
            supplementLogs = db.supplementLogDao().getAllOnce(),
            recipes = db.recipeDao().getAllOnce(),
            weightLogs = db.weightLogDao().getAllOnce()
        )
        return gson.toJson(payload)
    }

    suspend fun importBackupJson(json: String): Boolean {
        return try {
            val payload = gson.fromJson(json, BentoBackupPayload::class.java) ?: return false
            payload.profile?.let { db.userProfileDao().upsert(it) }
            if (payload.foods.isNotEmpty()) db.foodItemDao().insertAll(payload.foods)
            if (payload.foodLogs.isNotEmpty()) db.foodLogDao().insertAll(payload.foodLogs)
            if (payload.bowlPresets.isNotEmpty()) db.bowlPresetDao().insertAll(payload.bowlPresets)
            if (payload.hydrationLogs.isNotEmpty()) db.hydrationLogDao().insertAll(payload.hydrationLogs)
            if (payload.supplements.isNotEmpty()) db.supplementDao().insertAll(payload.supplements)
            if (payload.supplementLogs.isNotEmpty()) db.supplementLogDao().insertAll(payload.supplementLogs)
            if (payload.recipes.isNotEmpty()) db.recipeDao().insertAll(payload.recipes)
            if (payload.weightLogs.isNotEmpty()) db.weightLogDao().upsertAll(payload.weightLogs)
            true
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun exportLogsCsv(): String {
        val logs = db.foodLogDao().getAllOnce()
        val sb = StringBuilder()
        sb.appendLine("date,meal_type,food_name,grams,kcal,protein_g,carbs_g,fat_g,sodium_mg,caffeine_mg,source")
        for (l in logs) {
            val dateStr = LocalDate.ofEpochDay(l.dateEpochDay).toString()
            val safeName = l.foodName.replace(",", " ")
            sb.appendLine(
                "$dateStr,${l.mealType},$safeName,${l.grams},${l.kcal.toInt()},${String.format("%.1f", l.protein)},${String.format("%.1f", l.carbs)},${String.format("%.1f", l.fat)},${l.sodiumMg.toInt()},${l.caffeineMg.toInt()},${l.source}"
            )
        }
        return sb.toString()
    }
}
