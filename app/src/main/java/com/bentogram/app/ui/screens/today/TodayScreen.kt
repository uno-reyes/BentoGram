package com.bentogram.app.ui.screens.today

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.TodayUiState
import com.bentogram.app.ui.components.*
import com.bentogram.app.ui.theme.LocalBentoColors
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TodayScreen(
    viewModel: MainViewModel,
    onNavigateToLog: () -> Unit,
    onNavigateToEatNow: () -> Unit
) {
    val state by viewModel.todayUiState.collectAsState()
    val allFoodLogs by viewModel.allFoodLogsRangeFlow.collectAsState()
    val bento = LocalBentoColors.current
    val haptic = LocalHapticFeedback.current

    var showDailyCheckInDialog by remember { mutableStateOf(false) }
    var showQuickLogFoodDialog by remember { mutableStateOf(false) }
    var showFoodHistoryDialog by remember { mutableStateOf(false) }
    var mealToEdit by remember { mutableStateOf<FoodLogEntity?>(null) }
    var selectedMealFilter by remember { mutableStateOf("All") }
    var watchOutsExpanded by remember { mutableStateOf(false) }

    val filteredTodayLogs = remember(state.todayFoodLogs, selectedMealFilter) {
        if (selectedMealFilter == "All") state.todayFoodLogs
        else state.todayFoodLogs.filter { it.mealType.equals(selectedMealFilter, true) }
    }

    LaunchedEffect(state.confettiTrigger) {
        if (state.confettiTrigger > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 0. Demo Data Active Banner (1-Tap Unload)
            if (state.profile.isDemoDataLoaded) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = bento.taroContainer,
                        border = BorderStroke(1.dp, bento.taro.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = bento.taro, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Demo Mode Active", style = MaterialTheme.typography.labelLarge, color = bento.taro, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { viewModel.clearDemoData() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("Unload Demo", style = MaterialTheme.typography.labelMedium, color = bento.berry, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 1. Compact Bento Hero Card (Remaining Calories + Mascot + 2 Primary Actions)
            item {
                TodayHeroCard(
                    state = state,
                    onQuickLogFood = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        showQuickLogFoodDialog = true
                    },
                    onEatNow = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        onNavigateToEatNow()
                    }
                )
            }

            // 2. True 2-Column Bento Grid: [Daily Weight & Height] | [NEAT Step Floor]
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DailyWeightTile(
                        state = state,
                        onClick = {
                            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                            showDailyCheckInDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NeatStepsTile(
                        steps = state.todaySteps,
                        stepFloor = state.profile.stepFloorTarget,
                        onAddSteps = { viewModel.addTodaySteps(1000) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Daily Macros Card (Protein, Carbs, Fat + Pacing + Inline Liquid Calorie Nudge)
            item {
                MacroRingsCard(state = state)
            }

            // 4. Compact Hydration Card
            item {
                HydrationCard(
                    state = state,
                    onAddWater = { ml -> viewModel.addWater(ml) }
                )
            }

            // 5. Collapsible Watch-Out Limits Card (Clean & Uncluttered!)
            item {
                WatchOutDashboardCard(
                    state = state,
                    expanded = watchOutsExpanded,
                    onToggleExpand = {
                        watchOutsExpanded = !watchOutsExpanded
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                    }
                )
            }

            // 6. Today's Meals Header + History & Copy Yesterday
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "Today's Meals (${state.todayFoodLogs.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Tap + Log Food below anytime", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(
                                onClick = { viewModel.copyYesterdayMeals() },
                                label = { Text("Copy Yest.", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            )
                            AssistChip(
                                onClick = {
                                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                    showFoodHistoryDialog = true
                                },
                                label = { Text("History", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }

                    // Meal Type Filter Row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("All", "Breakfast", "Lunch", "Dinner", "Snack", "Drink")) { filter ->
                            FilterChip(
                                selected = selectedMealFilter == filter,
                                onClick = {
                                    selectedMealFilter = filter
                                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                },
                                label = { Text(filter, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // 7. Frequent Quick-Repeat Strip (only shown when user has frequent items)
            if (state.frequentFoods.isNotEmpty() && selectedMealFilter == "All") {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.frequentFoods.take(6), key = { "freq_${it.id}" }) { item ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { viewModel.quickLogFrequent(item) },
                                color = bento.matchaContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = bento.matcha, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        "${item.foodName.take(18)} (${item.kcal.roundToInt()} kcal)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 8. Logged Food List
            if (filteredTodayLogs.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HappyAvocadoIcon(size = 44.dp)
                            Text(
                                if (selectedMealFilter == "All") "No meals logged yet today" else "No $selectedMealFilter logged yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Tap '+ Log Food' to snap a photo, type the name & grams, and get instant calories & micros.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = bento.mutedText
                            )
                        }
                    }
                }
            } else {
                items(filteredTodayLogs, key = { it.id }) { log ->
                    AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 4 }) {
                        FoodLogRowCard(
                            log = log,
                            onEdit = {
                                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                mealToEdit = log
                            },
                            onDelete = { viewModel.deleteFoodLog(log) }
                        )
                    }
                }
            }
        }

        // Thumb-Friendly Floating Action Button pinned at bottom-right!
        ExtendedFloatingActionButton(
            onClick = {
                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                showQuickLogFoodDialog = true
            },
            containerColor = bento.matcha,
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp),
            icon = { Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(20.dp)) },
            text = { Text("Log Food", fontWeight = FontWeight.Bold) }
        )

        // Celebratory Confetti Overlay
        ConfettiSparkleBurst(triggerKey = state.confettiTrigger)
    }

    // Dialogs
    if (showDailyCheckInDialog) {
        DailyWeightHeightDialog(
            currentWeightKg = state.todayWeightLog?.weightKg ?: state.profile.currentWeightKg,
            currentHeightCm = state.profile.heightCm,
            currentNote = state.todayWeightLog?.note.orEmpty(),
            onDismiss = { showDailyCheckInDialog = false },
            onSave = { kg, cm, note ->
                viewModel.logDailyWeightAndHeight(kg, cm, note)
                showDailyCheckInDialog = false
            }
        )
    }

    if (showQuickLogFoodDialog) {
        QuickLogFoodDialog(
            viewModel = viewModel,
            onDismiss = { showQuickLogFoodDialog = false },
            onOpenFullScaleTab = onNavigateToLog
        )
    }

    if (showFoodHistoryDialog) {
        FoodHistoryDialog(
            allLogs = allFoodLogs,
            onLogAgain = { log -> viewModel.quickLogFrequent(log) },
            onDelete = { log -> viewModel.deleteFoodLog(log) },
            onDismiss = { showFoodHistoryDialog = false }
        )
    }

    if (mealToEdit != null) {
        EditLoggedMealDialog(
            log = mealToEdit!!,
            onSave = { updated ->
                viewModel.updateFoodLog(updated)
                mealToEdit = null
            },
            onDismiss = { mealToEdit = null }
        )
    }
}

@Composable
private fun TodayHeroCard(
    state: TodayUiState,
    onQuickLogFood: () -> Unit,
    onEatNow: () -> Unit
) {
    val bento = LocalBentoColors.current
    val remainingKcal = (state.targets.kcalTarget - state.totals.kcal).roundToInt()
    val isOver = remainingKcal < 0
    val kcalProgress = (state.totals.kcal / state.targets.kcalTarget.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    val greeting = when (LocalTime.now().hour) {
        in 4..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, bento.matcha.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(bento.matchaContainer.copy(alpha = 0.45f), bento.cardBg)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$greeting, ${state.profile.name}",
                        style = MaterialTheme.typography.labelLarge,
                        color = bento.matcha,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isOver) "Over Daily Budget" else "Calories Left Today",
                        style = MaterialTheme.typography.labelMedium,
                        color = bento.mutedText
                    )
                    RollingOdometerNumber(
                        value = abs(remainingKcal),
                        suffix = "kcal",
                        color = if (isOver) bento.berry else MaterialTheme.colorScheme.onSurface
                    )
                    if (state.isRefeedToday) {
                        Text("Planned Refeed (Full TDEE ✓)", style = MaterialTheme.typography.labelSmall, color = bento.taro, fontWeight = FontWeight.Bold)
                    } else if (state.fastingStatus.enabled) {
                        Text(state.fastingStatus.badgeText, style = MaterialTheme.typography.labelSmall, color = if (state.fastingStatus.isKitchenClosed) bento.taro else bento.matcha, fontWeight = FontWeight.Bold)
                    } else if (state.weeklyBankedKcal > 0) {
                        Text("Weekend Bank: +${state.weeklyBankedKcal} kcal", style = MaterialTheme.typography.labelSmall, color = bento.matcha, fontWeight = FontWeight.SemiBold)
                    }
                }
                SmilingOnigiriOnScale(size = 82.dp, isFasting = state.fastingStatus.isKitchenClosed)
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Eaten: ${state.totals.kcal.roundToInt()} kcal", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Text("Goal: ${state.targets.kcalTarget} kcal", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                }
                LinearProgressIndicator(
                    progress = { kcalProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = if (isOver) bento.berry else bento.matcha,
                    trackColor = bento.matchaContainer
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BentoBounceSurface(
                    onClick = onQuickLogFood,
                    modifier = Modifier.weight(1f),
                    color = bento.matcha,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Snap & Log", style = MaterialTheme.typography.labelLarge)
                    }
                }
                BentoBounceSurface(
                    onClick = onEatNow,
                    modifier = Modifier.weight(1f),
                    color = bento.peachContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.RestaurantMenu, contentDescription = null, modifier = Modifier.size(17.dp), tint = bento.peach)
                        Spacer(Modifier.width(6.dp))
                        Text("Eat Now", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyWeightTile(
    state: TodayUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bento = LocalBentoColors.current
    val done = state.hasLoggedWeightToday
    val kg = state.todayWeightLog?.weightKg ?: state.profile.currentWeightKg

    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (done) bento.matchaContainer.copy(alpha = 0.45f) else bento.peachContainer.copy(alpha = 0.65f)
        ),
        border = BorderStroke(1.2.dp, if (done) bento.matcha.copy(alpha = 0.45f) else bento.peach)
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.MonitorWeight,
                    contentDescription = null,
                    tint = if (done) bento.matcha else bento.peach,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (done) "Done ✓" else "Check-In",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (done) bento.matcha else bento.peach
                )
            }
            Text(
                text = "${String.format("%.1f", kg)} kg",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (done) "Height ${state.profile.heightCm.roundToInt()} cm • Edit" else "Tap to log weight",
                style = MaterialTheme.typography.labelSmall,
                color = bento.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NeatStepsTile(
    steps: Int,
    stepFloor: Int,
    onAddSteps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bento = LocalBentoColors.current
    val ratio = (steps.toFloat() / stepFloor.coerceAtLeast(1)).coerceIn(0f, 1f)
    val hit = steps >= stepFloor

    Card(
        onClick = onAddSteps,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    contentDescription = null,
                    tint = if (hit) bento.matcha else bento.taro,
                    modifier = Modifier.size(20.dp)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = bento.taroContainer
                ) {
                    Text(
                        "+1k",
                        style = MaterialTheme.typography.labelSmall,
                        color = bento.taro,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "$steps",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (hit) bento.matcha else bento.taro,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                text = "Floor: $stepFloor steps",
                style = MaterialTheme.typography.labelSmall,
                color = bento.mutedText
            )
        }
    }
}

@Composable
private fun MacroRingsCard(state: TodayUiState) {
    val bento = LocalBentoColors.current
    val pProg = (state.totals.protein / state.targets.proteinTargetG.coerceAtLeast(1)).toFloat()
    val cProg = (state.totals.carbs / state.targets.carbsTargetG.coerceAtLeast(1)).toFloat()
    val fProg = (state.totals.fat / state.targets.fatTargetG.coerceAtLeast(1)).toFloat()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SpringyMacroRing(
                    progress = pProg,
                    color = bento.matcha,
                    trackColor = bento.matchaContainer,
                    label = "Protein",
                    valueText = "${state.totals.protein.roundToInt()}g",
                    subText = "/ ${state.targets.proteinTargetG}g",
                    size = 92.dp
                )
                SpringyMacroRing(
                    progress = cProg,
                    color = bento.peach,
                    trackColor = bento.peachContainer,
                    label = "Carbs",
                    valueText = "${state.totals.carbs.roundToInt()}g",
                    subText = "/ ${state.targets.carbsTargetG}g",
                    size = 92.dp
                )
                SpringyMacroRing(
                    progress = fProg,
                    color = bento.taro,
                    trackColor = bento.taroContainer,
                    label = "Fat",
                    valueText = "${state.totals.fat.roundToInt()}g",
                    subText = "/ ${state.targets.fatTargetG}g",
                    size = 92.dp
                )
            }
            Text(
                text = state.proteinFiberPacing.ifBlank {
                    "Fiber ${state.totals.fiber.roundToInt()}g • Sugar ${state.totals.sugar.roundToInt()}g"
                },
                style = MaterialTheme.typography.labelSmall,
                color = bento.mutedText
            )
            if (state.liquidCalorieNudge != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = bento.peachContainer.copy(alpha = 0.7f)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalCafe, contentDescription = null, tint = bento.peach, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(state.liquidCalorieNudge.message, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun HydrationCard(
    state: TodayUiState,
    onAddWater: (Int) -> Unit
) {
    val bento = LocalBentoColors.current
    val progress = state.totals.waterMl.toFloat() / state.targets.waterTargetMl.coerceAtLeast(1)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = bento.water, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Water: ${state.totals.waterMl} / ${state.targets.waterTargetMl} ml", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { onAddWater(250) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) { Text("+250ml", style = MaterialTheme.typography.labelSmall) }
                    FilledTonalButton(
                        onClick = { onAddWater(500) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) { Text("+500ml", style = MaterialTheme.typography.labelSmall) }
                }
            }
            LiquidFillWaterBar(progress = progress, height = 14.dp)
            if (state.targets.waterBonusReasons.isNotEmpty()) {
                Text(
                    text = "Bonus: ${state.targets.waterBonusReasons.joinToString(" • ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = bento.water
                )
            }
        }
    }
}

@Composable
private fun WatchOutDashboardCard(
    state: TodayUiState,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val bento = LocalBentoColors.current
    val bedTimeLabel = String.format("%02d:%02d", state.profile.bedtimeHour, state.profile.bedtimeMinute)
    val activeBedMg = state.totals.activeCaffeineAtBedtimeMg.roundToInt()
    val caffeineWarn = state.totals.caffeineMg > state.targets.caffeineCapMg || activeBedMg > 50

    Card(
        onClick = onToggleExpand,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SleepyCoffeeMug(size = 44.dp, isWarning = caffeineWarn)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Watch-Out Limits", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (activeBedMg > 0) "~${activeBedMg}mg caffeine at $bedTimeLabel • Sod ${state.totals.sodiumMg.roundToInt()}mg"
                        else "Sleep-safe • Sod ${state.totals.sodiumMg.roundToInt()}mg • Sugar ${state.totals.addedSugar.roundToInt()}g",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (caffeineWarn) bento.berry else bento.matcha
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Toggle details",
                    tint = bento.mutedText
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    WatchOutBar("Caffeine", state.totals.caffeineMg.roundToInt(), state.targets.caffeineCapMg, "mg", bento.taro, bento.berry)
                    WatchOutBar("Sodium", state.totals.sodiumMg.roundToInt(), state.targets.sodiumCapMg, "mg", bento.peach, bento.berry)
                    WatchOutBar("Added Sugar", state.totals.addedSugar.roundToInt(), state.targets.addedSugarCapG, "g", bento.peach, bento.berry)
                    WatchOutBar("Saturated Fat", state.totals.satFat.roundToInt(), state.targets.satFatCapG, "g", bento.matcha, bento.berry)
                }
            }
        }
    }
}

@Composable
private fun WatchOutBar(
    label: String,
    current: Int,
    cap: Int,
    unit: String,
    normalColor: Color,
    overColor: Color
) {
    val ratio = (current.toFloat() / cap.coerceAtLeast(1)).coerceIn(0f, 1f)
    val isOver = current > cap
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(
                "$current / $cap $unit",
                style = MaterialTheme.typography.labelSmall,
                color = if (isOver) overColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isOver) FontWeight.Bold else FontWeight.Normal
            )
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (isOver) overColor else normalColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun FoodLogRowCard(
    log: FoodLogEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val bento = LocalBentoColors.current
    Card(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val mealBmp = remember(log.photoPath) {
                log.photoPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
            }
            if (mealBmp != null) {
                Image(
                    bitmap = mealBmp.asImageBitmap(),
                    contentDescription = log.foodName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(bento.matchaContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = log.mealType.take(1).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = bento.matcha
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(log.foodName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${log.mealType} • ${log.grams.roundToInt()}g • P ${log.protein.roundToInt()}g • C ${log.carbs.roundToInt()}g • F ${log.fat.roundToInt()}g",
                    style = MaterialTheme.typography.labelSmall,
                    color = bento.mutedText
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${log.kcal.roundToInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = bento.matcha)
                Text("kcal", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = bento.mutedText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DailyWeightHeightDialog(
    currentWeightKg: Double,
    currentHeightCm: Double,
    currentNote: String,
    onDismiss: () -> Unit,
    onSave: (Double, Double, String) -> Unit
) {
    var weightText by remember { mutableStateOf(String.format("%.1f", currentWeightKg)) }
    var useFeet by remember { mutableStateOf(false) }
    var heightCmText by remember { mutableStateOf(currentHeightCm.roundToInt().toString()) }
    var feetText by remember { mutableStateOf(((currentHeightCm / 2.54).toInt() / 12).toString()) }
    var inchText by remember { mutableStateOf(((currentHeightCm / 2.54).toInt() % 12).toString()) }
    var noteText by remember { mutableStateOf(currentNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Weight & Height Check-In", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Today's Weight (kg)") },
                    leadingIcon = { Icon(Icons.Rounded.MonitorWeight, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Height", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !useFeet, onClick = { useFeet = false }, label = { Text("cm") })
                        FilterChip(selected = useFeet, onClick = { useFeet = true }, label = { Text("ft / in") })
                    }
                }
                if (!useFeet) {
                    OutlinedTextField(
                        value = heightCmText,
                        onValueChange = { heightCmText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Height (cm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = feetText,
                            onValueChange = { feetText = it.filter(Char::isDigit).take(1) },
                            label = { Text("Feet") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = inchText,
                            onValueChange = { inchText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Inches") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val kg = weightText.toDoubleOrNull() ?: currentWeightKg
                val cm = if (useFeet) {
                    val ft = feetText.toIntOrNull() ?: 5
                    val inc = inchText.toIntOrNull() ?: 7
                    (ft * 12 + inc) * 2.54
                } else {
                    heightCmText.toDoubleOrNull() ?: currentHeightCm
                }
                onSave(kg.coerceIn(25.0, 260.0), cm.coerceIn(110.0, 225.0), noteText.trim())
            }) { Text("Save Check-In") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
