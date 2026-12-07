package com.bentogram.app.ui.screens.eatnow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bentogram.app.data.local.room.RecipeEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.calculators.EatNowEngine
import com.bentogram.app.domain.calculators.EvaluatedRecipe
import com.bentogram.app.domain.calculators.LockState
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.BentoPadlockBadge
import com.bentogram.app.ui.components.ShimmerAiChip
import com.bentogram.app.ui.theme.LocalBentoColors
import com.bentogram.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val EAT_NOW_CATEGORIES = listOf(
    "All",
    "Snacks",
    "Full Meals",
    "High-Protein Boosters",
    "Drinks & Coffee",
    "Sweet / Cravings",
    "My Saved / Custom"
)

private val CRAVING_SWAPS = listOf("Crunchy/Salty", "Cold/Sweet", "Creamy", "Hot/Savory")

@Composable
fun EatNowScreen(viewModel: MainViewModel) {
    val bento = LocalBentoColors.current
    val todayState by viewModel.todayUiState.collectAsState()
    val recipes by viewModel.recipesFlow.collectAsState()

    var selectedCategory by remember { mutableStateOf("All") }
    var selectedCraving by remember { mutableStateOf<String?>(null) }
    var strictWatchOuts by remember { mutableStateOf(true) }
    var hideLocked by remember { mutableStateOf(false) }
    var sortMostFilling by remember { mutableStateOf(false) }
    var useWeekendBank by remember { mutableStateOf(false) }

    // Map of recipeId -> user-applied Scale-to-Unlock factor (e.g., 0.68)
    val unlockedScaleOverrides = remember { mutableStateMapOf<Long, Double>() }

    var activeDetailRecipe by remember { mutableStateOf<Pair<RecipeEntity, Double>?>(null) }
    var cravingPauseRecipe by remember { mutableStateOf<EvaluatedRecipe?>(null) }
    var showCreateRecipeDialog by remember { mutableStateOf(false) }
    var showFridgeDialog by remember { mutableStateOf(false) }

    val extraBank = if (useWeekendBank && todayState.profile.weeklyBankingEnabled) todayState.weeklyBankedKcal else 0
    val remKcal = (todayState.targets.kcalTarget + extraBank - todayState.totals.kcal).coerceAtLeast(0.0).roundToInt()
    val remProtein = (todayState.targets.proteinTargetG - todayState.totals.protein).coerceAtLeast(0.0).roundToInt()
    val remSodium = (todayState.targets.sodiumCapMg - todayState.totals.sodiumMg).coerceAtLeast(0.0).roundToInt()
    val remSugar = (todayState.targets.addedSugarCapG - todayState.totals.addedSugar).coerceAtLeast(0.0).roundToInt()
    val remCaf = (todayState.targets.caffeineCapMg - todayState.totals.caffeineMg).coerceAtLeast(0.0).roundToInt()

    val evaluatedList = remember(
        recipes, todayState.totals, todayState.targets, todayState.profile,
        selectedCategory, selectedCraving, strictWatchOuts, hideLocked, sortMostFilling, extraBank, unlockedScaleOverrides.toMap()
    ) {
        val list = recipes
            .filter { r ->
                (selectedCategory == "All" || r.category == selectedCategory || (selectedCategory == "My Saved / Custom" && r.isCustom)) &&
                    (selectedCraving == null || r.cravingTags.contains(selectedCraving!!, ignoreCase = true))
            }
            .map { r ->
                val scale = unlockedScaleOverrides[r.id] ?: 1.0
                EatNowEngine.evaluate(r, todayState.totals, todayState.targets, todayState.profile, strictWatchOuts, scale, extraBankedKcal = extraBank)
            }
            .filter { !hideLocked || it.lockState != LockState.LOCKED }

        if (sortMostFilling) {
            list.sortedWith(compareBy<EvaluatedRecipe> { it.lockState.ordinal }.thenByDescending { it.satietyScore.score })
        } else {
            list.sortedBy { it.lockState.ordinal }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Sticky Live Budget Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = bento.cardBg,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Live Eat Now Budget", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "$remKcal kcal left • ${remProtein}g protein needed",
                            style = MaterialTheme.typography.labelLarge,
                            color = bento.matcha
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ShimmerAiChip(
                            text = "Fridge",
                            onClick = {
                                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                showFridgeDialog = true
                            }
                        )
                        FilledTonalIconButton(onClick = { showCreateRecipeDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Create Recipe")
                        }
                    }
                }
                Text(
                    "Caps left: Caf ${remCaf}mg • Sodium ${remSodium}mg • Added Sugar ${remSugar}g",
                    style = MaterialTheme.typography.labelSmall,
                    color = bento.mutedText
                )
                if (todayState.profile.weeklyBankingEnabled && todayState.weeklyBankedKcal > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Weekend Bento Bank: +${todayState.weeklyBankedKcal} kcal",
                            style = MaterialTheme.typography.labelMedium,
                            color = bento.taro,
                            fontWeight = FontWeight.Bold
                        )
                        FilterChip(
                            selected = useWeekendBank,
                            onClick = {
                                useWeekendBank = !useWeekendBank
                                viewModel.soundEngine.play(if (useWeekendBank) BentoSound.UNLOCK_SPARKLE else BentoSound.SOFT_TAP)
                            },
                            label = { Text(if (useWeekendBank) "Bank Applied ✓" else "Use Bank", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (todayState.fastingStatus.isKitchenClosed) {
                    Text(
                        "Fasting Mode: ${todayState.fastingStatus.badgeText} — Zero-cal drinks stay unlocked!",
                        style = MaterialTheme.typography.labelMedium,
                        color = bento.taro,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 2. Category Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EAT_NOW_CATEGORIES) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                            },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // 3. Single Clean Horizontal Filter & Craving Toolbar (Zero Wrapping!)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = sortMostFilling,
                                onClick = {
                                    sortMostFilling = !sortMostFilling
                                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                },
                                label = { Text(if (sortMostFilling) "Sort: Most Filling" else "Sort: Best Match", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = strictWatchOuts,
                                onClick = { strictWatchOuts = !strictWatchOuts },
                                label = { Text(if (strictWatchOuts) "Strict Watch-Outs" else "Calories Only", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = hideLocked,
                                onClick = { hideLocked = !hideLocked },
                                label = { Text(if (hideLocked) "Unlocked Only" else "Show All", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            Text(
                                "Craving:",
                                style = MaterialTheme.typography.labelMedium,
                                color = bento.mutedText,
                                modifier = Modifier.padding(top = 8.dp, end = 2.dp)
                            )
                        }
                        items(CRAVING_SWAPS) { craving ->
                            val active = selectedCraving == craving
                            AssistChip(
                                onClick = {
                                    selectedCraving = if (active) null else craving
                                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                },
                                label = { Text(craving, style = MaterialTheme.typography.labelSmall) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (active) bento.peachContainer else Color.Transparent
                                )
                            )
                        }
                    }
                }
            }

            // 4. Recipe Cards with 3-State Lock Engine & Scale-to-Unlock
            items(evaluatedList, key = { it.recipe.id }) { eval ->
                val activeScale = unlockedScaleOverrides[eval.recipe.id] ?: 1.0
                EatNowRecipeCard(
                    evaluated = eval,
                    appliedScale = activeScale,
                    onTapUnlocked = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        activeDetailRecipe = eval.recipe to activeScale
                    },
                    onTapLockedShake = {
                        viewModel.soundEngine.play(BentoSound.LOCKED_CLUNK)
                        cravingPauseRecipe = eval
                    },
                    onScaleToUnlock = { factor ->
                        unlockedScaleOverrides[eval.recipe.id] = factor
                        viewModel.soundEngine.play(BentoSound.UNLOCK_SPARKLE)
                    },
                    onQuickEat = {
                        viewModel.logRecipe(eval.recipe, activeScale)
                    }
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Recipe Detail Modal Dialog
    if (activeDetailRecipe != null) {
        val (recipe, scale) = activeDetailRecipe!!
        val ingredients = EatNowEngine.parseIngredients(recipe)
        val steps = EatNowEngine.parseSteps(recipe)
        AlertDialog(
            onDismissRequest = { activeDetailRecipe = null },
            title = {
                Column {
                    Text(recipe.name, fontWeight = FontWeight.Bold)
                    if (scale < 0.99) {
                        Text(
                            "Scaled to ${(scale * 100).roundToInt()}% portion to fit budget",
                            style = MaterialTheme.typography.labelMedium,
                            color = bento.matcha
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${(recipe.kcalPerServing * scale).roundToInt()} kcal • P ${(recipe.proteinPerServing * scale).roundToInt()}g • C ${(recipe.carbsPerServing * scale).roundToInt()}g • F ${(recipe.fatPerServing * scale).roundToInt()}g • ${recipe.prepMinutes} min",
                        style = MaterialTheme.typography.labelLarge,
                        color = bento.matcha
                    )
                    Text("Gram Ingredients:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ingredients.forEach { ing ->
                        Text("• ${ing.name}: ${(ing.grams * scale).roundToInt()}g", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (steps.isNotEmpty()) {
                        Text("Steps:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        steps.forEachIndexed { idx, step ->
                            Text("${idx + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.logRecipe(recipe, scale)
                    activeDetailRecipe = null
                }) { Text("Eat & Log") }
            },
            dismissButton = {
                TextButton(onClick = { activeDetailRecipe = null }) { Text("Close") }
            }
        )
    }

    // Create Custom Recipe Dialog
    if (showCreateRecipeDialog) {
        var name by remember { mutableStateOf("") }
        var kcal by remember { mutableStateOf("380") }
        var protein by remember { mutableStateOf("34") }
        var carbs by remember { mutableStateOf("40") }
        var fat by remember { mutableStateOf("8") }
        var grams by remember { mutableStateOf("320") }
        var ingLine by remember { mutableStateOf("Chicken Breast 150g, Rice 150g") }

        AlertDialog(
            onDismissRequest = { showCreateRecipeDialog = false },
            title = { Text("Create Custom Recipe") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Recipe Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = kcal, onValueChange = { kcal = it }, label = { Text("kcal") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = protein, onValueChange = { protein = it }, label = { Text("Protein") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = carbs, onValueChange = { carbs = it }, label = { Text("Carbs") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = fat, onValueChange = { fat = it }, label = { Text("Fat") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = grams, onValueChange = { grams = it }, label = { Text("Cooked Weight (g)") }, singleLine = true)
                    OutlinedTextField(value = ingLine, onValueChange = { ingLine = it }, label = { Text("Ingredients") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val recipe = RecipeEntity(
                            name = name.trim(),
                            category = "My Saved / Custom",
                            prepMinutes = 15,
                            totalCookedGrams = grams.toDoubleOrNull() ?: 300.0,
                            ingredientsJson = """[{"name":"${ingLine.replace("\"", "'")}","grams":${grams.toDoubleOrNull() ?: 300.0}}]""",
                            stepsJson = """["Weigh ingredients on your kitchen scale and cook to taste."]""",
                            cravingTags = "Hot/Savory",
                            kcalPerServing = kcal.toDoubleOrNull() ?: 350.0,
                            proteinPerServing = protein.toDoubleOrNull() ?: 30.0,
                            carbsPerServing = carbs.toDoubleOrNull() ?: 35.0,
                            fatPerServing = fat.toDoubleOrNull() ?: 8.0,
                            isCustom = true
                        )
                        viewModel.saveRecipe(recipe)
                        showCreateRecipeDialog = false
                    }
                }) { Text("Save Recipe") }
            },
            dismissButton = { TextButton(onClick = { showCreateRecipeDialog = false }) { Text("Cancel") } }
        )
    }

    // 10-Minute Craving Pause Dialog (Technique #7)
    if (cravingPauseRecipe != null) {
        val lockedEval = cravingPauseRecipe!!
        var secondsLeft by remember(lockedEval) { mutableStateOf(600) }
        var timerRunning by remember(lockedEval) { mutableStateOf(false) }

        LaunchedEffect(timerRunning) {
            while (timerRunning && secondsLeft > 0) {
                delay(1000L)
                secondsLeft -= 1
            }
        }
        val mins = secondsLeft / 60
        val secs = secondsLeft % 60

        AlertDialog(
            onDismissRequest = { cravingPauseRecipe = null },
            title = { Text("10-Minute Craving Pause") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${lockedEval.recipe.name} is currently ${lockedEval.reason}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Cravings peak and fade in ~10 minutes. Drink a glass of water first — if you still want it after, scale it to fit!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = bento.mutedText
                    )
                    if (timerRunning) {
                        Text(
                            text = String.format("%02d:%02d remaining", mins, secs),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = bento.matcha
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            viewModel.addWater(250)
                            timerRunning = true
                        }) { Text("Wait 10m + 250ml Water") }
                    }
                }
            },
            confirmButton = {
                if (lockedEval.scaleToUnlockFactor != null) {
                    Button(onClick = {
                        unlockedScaleOverrides[lockedEval.recipe.id] = lockedEval.scaleToUnlockFactor
                        viewModel.soundEngine.play(BentoSound.UNLOCK_SPARKLE)
                        cravingPauseRecipe = null
                    }) { Text("Scale (${(lockedEval.scaleToUnlockFactor * 100).roundToInt()}%)") }
                } else {
                    TextButton(onClick = { cravingPauseRecipe = null }) { Text("Got It") }
                }
            },
            dismissButton = {
                TextButton(onClick = { cravingPauseRecipe = null }) { Text("Close") }
            }
        )
    }

    // Fridge-to-Unlocked-Recipe Dialog
    if (showFridgeDialog) {
        var fridgeInput by remember { mutableStateOf("chicken breast, eggs, tomato, rice") }
        AlertDialog(
            onDismissRequest = { showFridgeDialog = false },
            title = { Text("Fridge-to-Unlocked-Recipe") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter leftover ingredients. Generates a gram-weighed meal guaranteed to fit your $remKcal kcal remaining budget!",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = fridgeInput,
                        onValueChange = { fridgeInput = it },
                        label = { Text("Leftover ingredients (comma-separated)") },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val generated = EatNowEngine.generateOfflineFridgeRecipe(
                        ingredientsCsv = fridgeInput,
                        remainingKcal = remKcal.toDouble(),
                        existingRecipes = recipes
                    )
                    viewModel.saveRecipe(generated)
                    activeDetailRecipe = generated to 1.0
                    showFridgeDialog = false
                }) { Text("Generate Unlocked") }
            },
            dismissButton = { TextButton(onClick = { showFridgeDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EatNowRecipeCard(
    evaluated: EvaluatedRecipe,
    appliedScale: Double,
    onTapUnlocked: () -> Unit,
    onTapLockedShake: () -> Unit,
    onScaleToUnlock: (Double) -> Unit,
    onQuickEat: () -> Unit
) {
    val bento = LocalBentoColors.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val shakeX = remember { Animatable(0f) }

    val isLocked = evaluated.lockState == LockState.LOCKED
    val cardBg by animateColorAsState(
        targetValue = when (evaluated.lockState) {
            LockState.UNLOCKED_BEST -> bento.cardBg
            LockState.UNLOCKED_CAUTION -> bento.peachContainer.copy(alpha = 0.45f)
            LockState.LOCKED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(350),
        label = "card_bg"
    )

    val badgeColor = when (evaluated.lockState) {
        LockState.UNLOCKED_BEST -> bento.matcha
        LockState.UNLOCKED_CAUTION -> bento.peach
        LockState.LOCKED -> bento.berry
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(shakeX.value.roundToInt(), 0) }
            .alpha(if (isLocked) 0.72f else 1f)
            .clip(RoundedCornerShape(20.dp))
            .clickable {
                if (isLocked) {
                    onTapLockedShake()
                    if (!reduceMotion) {
                        scope.launch {
                            shakeX.animateTo(12f, tween(50))
                            shakeX.animateTo(-12f, tween(50))
                            shakeX.animateTo(8f, tween(50))
                            shakeX.animateTo(0f, tween(50))
                        }
                    }
                } else {
                    onTapUnlocked()
                }
            },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    BentoPadlockBadge(isLocked = isLocked, size = 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(evaluated.recipe.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${evaluated.recipe.category} • ${evaluated.recipe.prepMinutes} min • ${(evaluated.recipe.totalCookedGrams * appliedScale).roundToInt()}g • ${evaluated.satietyScore.label} (${evaluated.satietyScore.score})",
                            style = MaterialTheme.typography.labelSmall,
                            color = bento.mutedText
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${(evaluated.recipe.kcalPerServing * appliedScale).roundToInt()} kcal",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                    Text(
                        "P ${(evaluated.recipe.proteinPerServing * appliedScale).roundToInt()}g",
                        style = MaterialTheme.typography.labelSmall,
                        color = bento.mutedText
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (appliedScale < 0.99 && !isLocked) "Unlocked at ${(appliedScale * 100).roundToInt()}% portion!"
                    else evaluated.reason,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                if (isLocked && evaluated.scaleToUnlockFactor != null) {
                    FilledTonalButton(
                        onClick = { onScaleToUnlock(evaluated.scaleToUnlockFactor) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Scale to Unlock (${(evaluated.scaleToUnlockFactor * 100).roundToInt()}%)", style = MaterialTheme.typography.labelSmall)
                    }
                } else if (!isLocked) {
                    FilledTonalButton(
                        onClick = onQuickEat,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Eat & Log", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
