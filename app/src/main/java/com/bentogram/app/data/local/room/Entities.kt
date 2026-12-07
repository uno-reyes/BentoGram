package com.bentogram.app.data.local.room

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "food_items",
    indices = [Index("name"), Index("barcode")]
)
data class FoodItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val localName: String = "",
    val category: String = "Everyday", // Everyday, Protein, Carb, Snack, Drink, Filipino, Dairy, FruitVeg, FastFood
    val barcode: String? = null,
    val defaultServingG: Double = 100.0,
    val visualPortionLabel: String = "1 serving",
    // Per 100g Macros
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fiberPer100g: Double = 0.0,
    val sugarPer100g: Double = 0.0,
    val addedSugarPer100g: Double = 0.0,
    val fatPer100g: Double,
    val satFatPer100g: Double = 0.0,
    val unsatFatPer100g: Double = 0.0,
    val cholesterolMgPer100g: Double = 0.0,
    // Per 100g Watch-Outs & Micronutrients
    val caffeineMgPer100g: Double = 0.0,
    val sodiumMgPer100g: Double = 0.0,
    val potassiumMgPer100g: Double = 0.0,
    val ironMgPer100g: Double = 0.0,
    val calciumMgPer100g: Double = 0.0,
    val magnesiumMgPer100g: Double = 0.0,
    val zincMgPer100g: Double = 0.0,
    val vitAMcgPer100g: Double = 0.0,
    val vitCMgPer100g: Double = 0.0,
    val vitDMcgPer100g: Double = 0.0,
    val vitBMgPer100g: Double = 0.0,
    // Conversion & metadata
    val rawToCookedRatio: Double = 1.0, // e.g., rice 2.8, chicken breast 0.75, beef 0.72, pasta 2.2
    val verificationTag: String = "VERIFIED", // VERIFIED or ESTIMATED
    val isFavorite: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "food_logs",
    indices = [Index("dateEpochDay")]
)
data class FoodLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val mealType: String = "Meal", // Breakfast, Lunch, Dinner, Snack, Drink
    val foodId: Long? = null,
    val foodName: String,
    val grams: Double,
    val portionLabel: String = "",
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fiber: Double = 0.0,
    val sugar: Double = 0.0,
    val addedSugar: Double = 0.0,
    val fat: Double,
    val satFat: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val caffeineMg: Double = 0.0,
    val alcoholDrinks: Double = 0.0,
    val source: String = "SCALE", // SCALE, VISUAL, OCR, AI, RECIPE, VOICE
    val photoPath: String? = null
)

@Entity(tableName = "bowl_presets")
data class BowlPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val tareGrams: Double,
    val iconType: String = "BOWL" // BOWL, PLATE, SHAKER, MUG, BOX
)

@Entity(
    tableName = "hydration_logs",
    indices = [Index("dateEpochDay")]
)
data class HydrationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val ml: Int,
    val note: String = "Water"
)

@Entity(tableName = "supplements")
data class SupplementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mode: String = "POWDER", // POWDER (food scale grams) or PILL (1-tap checklist)
    val servingAmount: Double = 30.0, // grams for powder, count/ml for pill
    val unit: String = "g",
    val totalRemaining: Double = 900.0,
    val dailyDoseAmount: Double = 30.0,
    val timingTag: String = "ANYTIME", // WITH_MEAL, PRE_WORKOUT, ANYTIME
    val isInDailyStack: Boolean = true,
    val kcalPerServing: Double = 0.0,
    val proteinPerServing: Double = 0.0,
    val carbsPerServing: Double = 0.0,
    val fatPerServing: Double = 0.0,
    val caffeineMgPerServing: Double = 0.0,
    val sodiumMgPerServing: Double = 0.0,
    val ironMgPerServing: Double = 0.0,
    val vitDMcgPerServing: Double = 0.0,
    val vitCMgPerServing: Double = 0.0,
    val calciumMgPerServing: Double = 0.0,
    val magnesiumMgPerServing: Double = 0.0,
    val zincMgPerServing: Double = 0.0,
    val isCreatine: Boolean = false
)

@Entity(
    tableName = "supplement_logs",
    indices = [Index("dateEpochDay")]
)
data class SupplementLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val supplementId: Long,
    val supplementName: String,
    val amount: Double,
    val unit: String,
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val caffeineMg: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val ironMg: Double = 0.0,
    val vitDMcg: Double = 0.0,
    val isCreatine: Boolean = false
)

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // Snacks, Full Meals, High-Protein Boosters, Drinks & Coffee, Sweet / Cravings, My Saved / Custom
    val prepMinutes: Int = 15,
    val totalCookedGrams: Double = 350.0,
    val servings: Int = 1,
    val ingredientsJson: String, // JSON array of {name, grams}
    val stepsJson: String, // JSON array of strings
    val cravingTags: String = "", // Crunchy/Salty, Cold/Sweet, Creamy, Hot/Savory
    val kcalPerServing: Double,
    val proteinPerServing: Double,
    val carbsPerServing: Double,
    val fatPerServing: Double,
    val satFatPerServing: Double = 0.0,
    val sugarPerServing: Double = 0.0,
    val addedSugarPerServing: Double = 0.0,
    val sodiumMgPerServing: Double = 0.0,
    val caffeineMgPerServing: Double = 0.0,
    val isCustom: Boolean = false
)

@Entity(
    tableName = "weight_logs",
    indices = [Index(value = ["dateEpochDay"], unique = true)]
)
data class WeightLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val weightKg: Double,
    val bodyFatPct: Double? = null,
    val neckCm: Double? = null,
    val waistCm: Double? = null,
    val hipCm: Double? = null,
    val steps: Int = 0,
    val note: String = ""
)

@Entity(
    tableName = "progress_photos",
    indices = [Index("dateEpochDay")]
)
data class ProgressPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val filePath: String,
    val weightKg: Double? = null,
    val note: String = ""
)

@Entity(tableName = "offline_ai_queue")
data class OfflineAiQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val taskType: String, // SMART_SCAN_PHOTO, TAGLISH_PARSE, FRIDGE_RECIPE, MENU_ANALYZE
    val payloadText: String = "",
    val imageUri: String? = null,
    val status: String = "PENDING", // PENDING, DONE, FAILED
    val resultJson: String = ""
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "Bento Friend",
    val sex: String = "MALE", // MALE or FEMALE
    val age: Int = 27,
    val birthDateEpochDay: Long? = null, // Exact birthday for accurate age calculation
    val heightCm: Double = 170.0,
    val startWeightKg: Double = 74.0,
    val currentWeightKg: Double = 74.0,
    val targetWeightKg: Double = 68.0,
    val startDateEpochDay: Long = 0L,
    val targetDateEpochDay: Long = 0L,
    val activityLevel: String = "MODERATE", // SEDENTARY, LIGHT, MODERATE, ACTIVE, VERY_ACTIVE
    val goalMode: String = "CUT", // CUT, RECOMP, LEAN_BULK, FAST_GAIN
    val bodyFatPct: Double? = null,
    val bedtimeHour: Int = 23,
    val bedtimeMinute: Int = 0,
    val caffeineCapMg: Int = 400,
    val sodiumCapMg: Int = 2300,
    val addedSugarCapG: Int = 30,
    val satFatCapG: Int = 22,
    val baseWaterTargetMl: Int = 2500,
    val customAllergensCsv: String = "peanuts,shrimp",
    val ghostPin: String = "1234",
    val reduceMotion: Boolean = false,
    val sfxEnabled: Boolean = true,
    val sfxVolume: Float = 0.75f,
    val darkModePref: String = "SYSTEM", // SYSTEM, LIGHT, DARK
    val onlineAiEnabled: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val isDemoDataLoaded: Boolean = false,
    // 7 Weight-Loss Techniques settings
    val weeklyBankingEnabled: Boolean = true,
    val weeklyBankCapKcal: Int = 800,
    val fastingEnabled: Boolean = false,
    val eatingWindowStartHour: Int = 12,
    val eatingWindowEndHour: Int = 20,
    val stepFloorTarget: Int = 8000,
    val refeedEpochDay: Long = 0L
)
