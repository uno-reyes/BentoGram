package com.bentogram.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bentogram.app.data.local.SecurePrefs
import com.bentogram.app.data.local.room.*
import com.bentogram.app.data.repository.BentoRepository
import com.bentogram.app.domain.ai.AiRouter
import com.bentogram.app.domain.ai.FoodNutrientEstimate
import com.bentogram.app.domain.ai.TrendInsight
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.audio.BentoSoundEngine
import com.bentogram.app.domain.calculators.DailyTargets
import com.bentogram.app.domain.calculators.DailyTotals
import com.bentogram.app.domain.calculators.FastingStatus
import com.bentogram.app.domain.calculators.LiquidCalorieNudge
import com.bentogram.app.domain.calculators.NutritionCalculator
import com.bentogram.app.domain.calculators.ParsedMealItem
import com.bentogram.app.domain.calculators.TaglishMealParser
import com.bentogram.app.domain.calculators.WeightLossCoachEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodayUiState(
    val profile: UserProfileEntity = UserProfileEntity(),
    val totals: DailyTotals = DailyTotals(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, false),
    val targets: DailyTargets = DailyTargets(2000, 145, 200, 60, 2500, emptyList(), 400, 2300, 30, 22),
    val todayFoodLogs: List<FoodLogEntity> = emptyList(),
    val todaySuppLogs: List<SupplementLogEntity> = emptyList(),
    val frequentFoods: List<FoodLogEntity> = emptyList(),
    val todayWeightLog: WeightLogEntity? = null,
    val fastingStatus: FastingStatus = FastingStatus(false, false, "Fasting Off"),
    val weeklyBankedKcal: Int = 0,
    val proteinFiberPacing: String = "",
    val liquidCalorieNudge: LiquidCalorieNudge? = null,
    val isRefeedToday: Boolean = false,
    val todaySteps: Int = 0,
    val confettiTrigger: Int = 0,
    val statusBanner: String? = null
) {
    val hasLoggedWeightToday: Boolean get() = todayWeightLog != null
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    val repository: BentoRepository,
    val soundEngine: BentoSoundEngine,
    val securePrefs: SecurePrefs
) : ViewModel() {

    private val todayEpochDay: Long
        get() = LocalDate.now().toEpochDay()

    private val _confettiTrigger = MutableStateFlow(0)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _foodSearchQuery = MutableStateFlow("")
    val foodSearchQuery: StateFlow<String> = _foodSearchQuery.asStateFlow()

    val profileFlow: StateFlow<UserProfileEntity> = repository.observeProfile()
        .onEach { p ->
            soundEngine.enabled = p.sfxEnabled
            soundEngine.volume = p.sfxVolume
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfileEntity())

    val foodsFlow: StateFlow<List<FoodItemEntity>> = _foodSearchQuery
        .flatMapLatest { q -> repository.observeFoods(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bowlPresetsFlow: StateFlow<List<BowlPresetEntity>> = repository.observeBowlPresets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val supplementsFlow: StateFlow<List<SupplementEntity>> = repository.observeSupplements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recipesFlow: StateFlow<List<RecipeEntity>> = repository.observeRecipes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val weightLogsFlow: StateFlow<List<WeightLogEntity>> = repository.observeWeightLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val progressPhotosFlow: StateFlow<List<ProgressPhotoEntity>> = repository.observeProgressPhotos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiQueueFlow: StateFlow<List<OfflineAiQueueEntity>> = repository.observeAiQueue()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFoodLogsRangeFlow: StateFlow<List<FoodLogEntity>> =
        repository.observeFoodLogsRange(todayEpochDay - 365, todayEpochDay)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val todayFoodLogsFlow = repository.observeFoodLogsForDay(todayEpochDay)
    private val todaySuppLogsFlow = repository.observeSupplementLogsForDay(todayEpochDay)
    private val todayHydrationFlow = repository.observeHydrationForDay(todayEpochDay)
    private val frequentFoodsFlow = repository.observeFrequentFoods()

    val todayUiState: StateFlow<TodayUiState> = combine(
        profileFlow,
        todayFoodLogsFlow,
        todaySuppLogsFlow,
        todayHydrationFlow,
        frequentFoodsFlow
    ) { profile, foodLogs, suppLogs, hydration, frequent ->
        val waterMl = hydration.sumOf { it.ml }
        val totals = NutritionCalculator.computeDailyTotals(foodLogs, suppLogs, waterMl, profile)
        val targets = NutritionCalculator.computeDailyTargets(profile, totals)
        TodayUiState(
            profile = profile,
            totals = totals,
            targets = targets,
            todayFoodLogs = foodLogs,
            todaySuppLogs = suppLogs,
            frequentFoods = frequent
        )
    }.combine(weightLogsFlow) { state, weights ->
        val todayWeight = weights.lastOrNull { it.dateEpochDay == todayEpochDay }
        val fasting = WeightLossCoachEngine.computeFastingStatus(state.profile)
        val pacing = WeightLossCoachEngine.computeProteinFiberPacing(state.totals, state.targets)
        val liquidNudge = WeightLossCoachEngine.detectLiquidCalorieNudge(state.todayFoodLogs)
        val isRefeed = WeightLossCoachEngine.isRefeedToday(state.profile, todayEpochDay)
        state.copy(
            todayWeightLog = todayWeight,
            todaySteps = todayWeight?.steps ?: 0,
            fastingStatus = fasting,
            proteinFiberPacing = pacing,
            liquidCalorieNudge = liquidNudge,
            isRefeedToday = isRefeed
        )
    }.combine(allFoodLogsRangeFlow) { state, allLogs ->
        val banked = WeightLossCoachEngine.computeWeeklyBankedKcal(
            profile = state.profile,
            dailyTargetKcal = state.targets.kcalTarget,
            recentFoodLogs = allLogs
        )
        state.copy(weeklyBankedKcal = banked)
    }.combine(_confettiTrigger) { state, confetti ->
        state.copy(confettiTrigger = confetti)
    }.combine(_statusBanner) { state, banner ->
        state.copy(statusBanner = banner)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())

    fun setFoodSearchQuery(q: String) {
        _foodSearchQuery.value = q
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun addWater(ml: Int) {
        viewModelScope.launch {
            repository.addWater(ml, "Quick Water", todayEpochDay)
            soundEngine.play(BentoSound.WATER_BLOOP)
        }
    }

    fun logFoodWithScale(
        food: FoodItemEntity,
        grams: Double,
        mealType: String,
        portionLabel: String = "${grams.toInt()}g",
        source: String = "SCALE",
        photoPath: String? = null
    ) {
        viewModelScope.launch {
            val prev = todayUiState.value
            val prevProteinHit = prev.totals.protein >= prev.targets.proteinTargetG
            repository.logFood(food, grams, mealType, portionLabel, source, photoPath = photoPath, epochDay = todayEpochDay)
            val added = NutritionCalculator.scaleFood(food, grams)
            val newProteinHit = (prev.totals.protein + added.protein) >= prev.targets.proteinTargetG
            val crossedWatchOut =
                (prev.totals.caffeineMg + added.caffeineMg) > prev.targets.caffeineCapMg ||
                    (prev.totals.sodiumMg + added.sodiumMg) > prev.targets.sodiumCapMg ||
                    (prev.totals.addedSugar + added.addedSugar) > prev.targets.addedSugarCapG

            when {
                !prevProteinHit && newProteinHit -> {
                    soundEngine.play(BentoSound.GOAL_FANFARE)
                    _confettiTrigger.value += 1
                    _statusBanner.value = "Protein goal hit! Nice bento work!"
                }
                crossedWatchOut -> {
                    soundEngine.play(BentoSound.WATCHOUT_ALERT)
                    _statusBanner.value = "Logged ${food.name} — Watch-Out limit crossed."
                }
                else -> {
                    soundEngine.play(BentoSound.MEAL_LOGGED)
                    _statusBanner.value = "Logged ${grams.toInt()}g ${food.name}"
                }
            }
        }
    }

    fun logDirectEntry(entry: FoodLogEntity) {
        viewModelScope.launch {
            repository.logDirectFoodEntry(entry.copy(dateEpochDay = todayEpochDay))
            soundEngine.play(BentoSound.MEAL_LOGGED)
            _statusBanner.value = "Logged ${entry.foodName}"
        }
    }

    fun deleteFoodLog(log: FoodLogEntity) {
        viewModelScope.launch {
            repository.deleteFoodLog(log)
            soundEngine.play(BentoSound.SOFT_TAP)
        }
    }

    fun copyYesterdayMeals() {
        viewModelScope.launch {
            val count = repository.copyYesterdayLogs(todayEpochDay)
            if (count > 0) {
                soundEngine.play(BentoSound.MEAL_LOGGED)
                _statusBanner.value = "Copied $count items from yesterday!"
            } else {
                soundEngine.play(BentoSound.LOCKED_CLUNK)
                _statusBanner.value = "No meals found from yesterday."
            }
        }
    }

    fun quickLogFrequent(log: FoodLogEntity) {
        viewModelScope.launch {
            repository.logDirectFoodEntry(
                log.copy(id = 0, dateEpochDay = todayEpochDay, timestampMs = System.currentTimeMillis())
            )
            soundEngine.play(BentoSound.MEAL_LOGGED)
            _statusBanner.value = "Quick-logged ${log.foodName}"
        }
    }

    fun saveBowlPreset(name: String, tareGrams: Double) {
        viewModelScope.launch {
            repository.saveBowlPreset(name, tareGrams)
            soundEngine.play(BentoSound.TARE_CLICK)
        }
    }

    fun deleteBowlPreset(preset: BowlPresetEntity) {
        viewModelScope.launch {
            repository.deleteBowlPreset(preset)
            soundEngine.play(BentoSound.SOFT_TAP)
        }
    }

    suspend fun parseTaglishOffline(text: String): List<ParsedMealItem> {
        val allFoods = repository.getAllFoodsOnce()
        return TaglishMealParser.parse(text, allFoods)
    }

    fun updateProfile(transform: (UserProfileEntity) -> UserProfileEntity) {
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            val updated = transform(current)
            repository.updateProfile(updated)
            soundEngine.enabled = updated.sfxEnabled
            soundEngine.volume = updated.sfxVolume
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            repository.loadDemoData()
            soundEngine.play(BentoSound.GOAL_FANFARE)
            _confettiTrigger.value += 1
            _statusBanner.value = "Loaded 30 days of realistic BentoGram demo data!"
        }
    }

    fun clearDemoData() {
        viewModelScope.launch {
            repository.clearDemoData()
            soundEngine.play(BentoSound.TARE_CLICK)
            _statusBanner.value = "Demo data unloaded! Ready for your own logs."
        }
    }

    fun completeOnboarding(
        name: String,
        sex: String,
        birthDateEpochDay: Long,
        weightKg: Double,
        heightCm: Double,
        targetWeightKg: Double,
        goalMode: String,
        activityLevel: String,
        bedtimeHour: Int
    ) {
        viewModelScope.launch {
            val today = todayEpochDay
            val current = repository.getProfileOnce()
            val computedAge = com.bentogram.app.domain.calculators.BodyMetricsEngine.effectiveAge(
                current.copy(birthDateEpochDay = birthDateEpochDay)
            )
            repository.updateProfile(
                current.copy(
                    name = name.ifBlank { "Bento Friend" },
                    sex = sex,
                    age = computedAge,
                    birthDateEpochDay = birthDateEpochDay,
                    startWeightKg = weightKg,
                    currentWeightKg = weightKg,
                    targetWeightKg = targetWeightKg,
                    heightCm = heightCm.coerceIn(110.0, 225.0),
                    startDateEpochDay = today,
                    targetDateEpochDay = today + 84,
                    goalMode = goalMode,
                    activityLevel = activityLevel,
                    bedtimeHour = bedtimeHour.coerceIn(18, 23),
                    bedtimeMinute = 0,
                    hasCompletedOnboarding = true
                )
            )
            repository.logWeight(
                WeightLogEntity(
                    dateEpochDay = today,
                    weightKg = weightKg,
                    note = "Starting check-in"
                )
            )
            soundEngine.play(BentoSound.GOAL_FANFARE)
            _confettiTrigger.value += 1
            _statusBanner.value = "Welcome to BentoGram, ${name.ifBlank { "Friend" }}!"
        }
    }

    fun logDailyWeightAndHeight(weightKg: Double, heightCm: Double, note: String = "") {
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            val existingToday = weightLogsFlow.value.lastOrNull { it.dateEpochDay == todayEpochDay }
            repository.updateProfile(
                current.copy(
                    currentWeightKg = weightKg,
                    heightCm = heightCm.coerceIn(110.0, 225.0)
                )
            )
            repository.logWeight(
                WeightLogEntity(
                    dateEpochDay = todayEpochDay,
                    weightKg = weightKg,
                    steps = existingToday?.steps ?: 0,
                    note = note
                )
            )
            soundEngine.play(BentoSound.SCALE_BEEP)
            _statusBanner.value = "Daily check-in saved: ${String.format("%.1f", weightKg)} kg • ${heightCm.toInt()} cm"
        }
    }

    fun addTodaySteps(deltaSteps: Int) {
        viewModelScope.launch {
            val profile = repository.getProfileOnce()
            val existing = weightLogsFlow.value.lastOrNull { it.dateEpochDay == todayEpochDay }
            val prevSteps = existing?.steps ?: 0
            val newSteps = (prevSteps + deltaSteps).coerceAtLeast(0)
            repository.logWeight(
                (existing ?: WeightLogEntity(dateEpochDay = todayEpochDay, weightKg = profile.currentWeightKg))
                    .copy(steps = newSteps)
            )
            if (prevSteps < profile.stepFloorTarget && newSteps >= profile.stepFloorTarget) {
                soundEngine.play(BentoSound.GOAL_FANFARE)
                _confettiTrigger.value += 1
                _statusBanner.value = "NEAT Step Floor hit (${newSteps} steps)! Great metabolism boost!"
            } else {
                soundEngine.play(BentoSound.SOFT_TAP)
            }
        }
    }

    fun activatePlannedRefeedToday() {
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            if (current.refeedEpochDay == todayEpochDay) {
                _statusBanner.value = "Planned Refeed is already active for today!"
                return@launch
            }
            val nextTargetDay = if (current.targetDateEpochDay > todayEpochDay) current.targetDateEpochDay + 1 else todayEpochDay + 57
            repository.updateProfile(
                current.copy(
                    refeedEpochDay = todayEpochDay,
                    targetDateEpochDay = nextTargetDay
                )
            )
            soundEngine.play(BentoSound.UNLOCK_SPARKLE)
            _statusBanner.value = "Planned Refeed active! Budget raised to full TDEE & target date shifted +1 day."
        }
    }

    fun saveGeminiApiKey(key: String) {
        securePrefs.setGeminiApiKey(key)
        soundEngine.play(BentoSound.SOFT_TAP)
    }

    fun getGeminiApiKey(): String = securePrefs.getGeminiApiKey()

    fun logSupplement(supp: SupplementEntity, amount: Double) {
        viewModelScope.launch {
            repository.logSupplement(supp, amount, todayEpochDay)
            soundEngine.play(if (supp.mode == "POWDER") BentoSound.SCALE_BEEP else BentoSound.SUPP_CHECK)
            _statusBanner.value = "Logged ${amount.toInt()}${supp.unit} ${supp.name}"
        }
    }

    fun refillSupplement(supp: SupplementEntity, addAmount: Double) {
        viewModelScope.launch {
            repository.saveSupplement(supp.copy(totalRemaining = supp.totalRemaining + addAmount))
            soundEngine.play(BentoSound.SOFT_TAP)
            _statusBanner.value = "Refilled ${supp.name} (+${addAmount.toInt()}${supp.unit})"
        }
    }

    fun addSupplement(supp: SupplementEntity) {
        viewModelScope.launch {
            repository.saveSupplement(supp)
            soundEngine.play(BentoSound.SUPP_CHECK)
            _statusBanner.value = "Added ${supp.name} to your stack!"
        }
    }

    fun logRecipe(recipe: RecipeEntity, scaleFactor: Double = 1.0) {
        viewModelScope.launch {
            repository.logRecipe(recipe, scaleFactor, todayEpochDay)
            soundEngine.play(BentoSound.MEAL_LOGGED)
            val pct = if (scaleFactor < 0.99) " (${(scaleFactor * 100).toInt()}%)" else ""
            _statusBanner.value = "Logged ${recipe.name}$pct!"
        }
    }

    fun saveRecipe(recipe: RecipeEntity) {
        viewModelScope.launch {
            repository.saveRecipe(recipe)
            soundEngine.play(BentoSound.UNLOCK_SPARKLE)
            _statusBanner.value = "Saved ${recipe.name} to Recipes!"
        }
    }

    private val aiRouter = AiRouter(securePrefs)

    fun logWeightEntry(entry: WeightLogEntity) {
        viewModelScope.launch {
            repository.logWeight(entry)
            soundEngine.play(BentoSound.SCALE_BEEP)
            _statusBanner.value = "Logged ${String.format("%.1f", entry.weightKg)} kg!"
        }
    }

    fun saveProgressPhoto(photo: ProgressPhotoEntity) {
        viewModelScope.launch {
            repository.saveProgressPhoto(photo)
            _statusBanner.value = "Saved private Ghost Camera check-in!"
        }
    }

    suspend fun analyzeTrends(): List<TrendInsight> {
        val profile = repository.getProfileOnce()
        val weights = weightLogsFlow.value
        val foods = allFoodLogsRangeFlow.value
        return aiRouter.analyzeTrend(profile, weights, foods, profile.onlineAiEnabled)
    }

    suspend fun estimateFoodByNameAndWeight(name: String, grams: Double): FoodNutrientEstimate {
        val profile = repository.getProfileOnce()
        val catalog = repository.getAllFoodsOnce()
        val history = allFoodLogsRangeFlow.value
        return aiRouter.estimateFoodByNameAndWeight(
            foodName = name,
            grams = grams,
            historyLogs = history,
            catalog = catalog,
            allowOnline = profile.onlineAiEnabled
        )
    }

    suspend fun estimateFoodFromPhoto(photoPath: String, hintName: String, grams: Double): FoodNutrientEstimate? {
        return aiRouter.estimateFoodFromPhoto(photoPath, hintName, grams)
    }

    fun updateFoodLog(updated: FoodLogEntity) {
        viewModelScope.launch {
            repository.logDirectFoodEntry(updated)
            soundEngine.play(BentoSound.SOFT_TAP)
            _statusBanner.value = "Updated ${updated.foodName} (${updated.grams.toInt()}g)"
        }
    }

    fun logEstimatedFood(estimate: FoodNutrientEstimate, mealType: String, photoPath: String?) {
        viewModelScope.launch {
            val prev = todayUiState.value
            val prevProteinHit = prev.totals.protein >= prev.targets.proteinTargetG

            // Permanently cache new AI/custom items into Room food_items so future logs work 100% offline!
            val factor100 = if (estimate.grams > 0.0) 100.0 / estimate.grams else 1.0
            if (estimate.sourceBadge.contains("Estimate")) {
                repository.saveFood(
                    FoodItemEntity(
                        name = estimate.foodName,
                        category = "My Foods",
                        defaultServingG = estimate.grams,
                        visualPortionLabel = "${estimate.grams.toInt()}g",
                        kcalPer100g = estimate.kcal * factor100,
                        proteinPer100g = estimate.protein * factor100,
                        carbsPer100g = estimate.carbs * factor100,
                        fiberPer100g = estimate.fiber * factor100,
                        sugarPer100g = estimate.sugar * factor100,
                        fatPer100g = estimate.fat * factor100,
                        satFatPer100g = estimate.satFat * factor100,
                        sodiumMgPer100g = estimate.sodiumMg * factor100,
                        caffeineMgPer100g = estimate.caffeineMg * factor100,
                        potassiumMgPer100g = estimate.potassiumMg * factor100,
                        ironMgPer100g = estimate.ironMg * factor100,
                        calciumMgPer100g = estimate.calciumMg * factor100,
                        vitCMgPer100g = estimate.vitCMg * factor100,
                        verificationTag = "ESTIMATED"
                    )
                )
            }

            repository.logDirectFoodEntry(
                FoodLogEntity(
                    dateEpochDay = todayEpochDay,
                    timestampMs = System.currentTimeMillis(),
                    mealType = mealType,
                    foodName = estimate.foodName,
                    grams = estimate.grams,
                    portionLabel = "${estimate.grams.toInt()}g",
                    kcal = estimate.kcal,
                    protein = estimate.protein,
                    carbs = estimate.carbs,
                    fiber = estimate.fiber,
                    sugar = estimate.sugar,
                    addedSugar = estimate.sugar * 0.4,
                    fat = estimate.fat,
                    satFat = estimate.satFat,
                    sodiumMg = estimate.sodiumMg,
                    caffeineMg = estimate.caffeineMg,
                    source = if (photoPath != null) "PHOTO" else "AI",
                    photoPath = photoPath
                )
            )
            val newProteinHit = (prev.totals.protein + estimate.protein) >= prev.targets.proteinTargetG
            if (!prevProteinHit && newProteinHit) {
                soundEngine.play(BentoSound.GOAL_FANFARE)
                _confettiTrigger.value += 1
                _statusBanner.value = "Protein goal hit! Logged ${estimate.foodName}"
            } else {
                soundEngine.play(BentoSound.MEAL_LOGGED)
                _statusBanner.value = "Logged ${estimate.grams.toInt()}g ${estimate.foodName} (${estimate.kcal.toInt()} kcal)"
            }
        }
    }

    companion object {
        fun factory(
            repository: BentoRepository,
            soundEngine: BentoSoundEngine,
            securePrefs: SecurePrefs
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(repository, soundEngine, securePrefs) as T
            }
        }
    }
}
