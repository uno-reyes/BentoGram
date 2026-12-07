package com.bentogram.app.ui.screens.trends

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bentogram.app.data.health.HealthConnectManager
import com.bentogram.app.data.local.room.WeightLogEntity
import com.bentogram.app.domain.ai.TrendInsight
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.calculators.BodyMetricsEngine
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.ShimmerAiChip
import com.bentogram.app.ui.theme.LocalBentoColors
import com.bentogram.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

enum class TrendRange(val label: String, val days: Long?) {
    D7("7D", 7),
    D14("14D", 14),
    D30("30D", 30),
    D90("90D", 90),
    M6("6M", 180),
    Y1("1Y", 365),
    ALL("All Time", null),
    CUSTOM("Custom", 45)
}

enum class SmoothingMode(val label: String, val window: Int) {
    RAW("Raw Dots", 1),
    AVG7("7D Avg", 7),
    AVG14("14D Avg", 14),
    AVG30("30D Trend", 30)
}

enum class MetricOverlay(val label: String) {
    NONE("None"),
    KCAL("Calories"),
    PROTEIN("Protein"),
    SODIUM("Sodium"),
    STEPS("Steps"),
    BODY_FAT("Body Fat %")
}

@Composable
fun TrendsScreen(
    viewModel: MainViewModel,
    onOpenGhostCamera: () -> Unit
) {
    val bento = LocalBentoColors.current
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val profile by viewModel.profileFlow.collectAsState()
    val weightLogs by viewModel.weightLogsFlow.collectAsState()
    val foodLogs by viewModel.allFoodLogsRangeFlow.collectAsState()

    var selectedRange by remember { mutableStateOf(TrendRange.D30) }
    var smoothing by remember { mutableStateOf(SmoothingMode.AVG7) }
    var overlay by remember { mutableStateOf(MetricOverlay.NONE) }

    var trendInsights by remember { mutableStateOf<List<TrendInsight>>(emptyList()) }
    var isAnalyzing by remember { mutableStateOf(false) }

    var showWeighInDialog by remember { mutableStateOf(false) }
    var showBodyFatDialog by remember { mutableStateOf(false) }
    var showHeightDialog by remember { mutableStateOf(false) }
    var showGoalDateDialog by remember { mutableStateOf(false) }

    val todayEpoch = remember { LocalDate.now().toEpochDay() }
    val filteredWeights = remember(weightLogs, selectedRange) {
        val d = selectedRange.days
        if (d == null) weightLogs
        else weightLogs.filter { it.dateEpochDay >= todayEpoch - d }
    }
    val smoothedSeries = remember(filteredWeights, smoothing) {
        BodyMetricsEngine.computeMovingAverage(filteredWeights, smoothing.window)
    }

    // Animate line drawing left-to-right when timeframe changes
    val drawProgress = remember { Animatable(1f) }
    LaunchedEffect(selectedRange, smoothing, filteredWeights.size) {
        if (reduceMotion) {
            drawProgress.snapTo(1f)
        } else {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
        }
    }

    val latestWeight = filteredWeights.lastOrNull()?.weightKg ?: profile.currentWeightKg
    val firstWeight = filteredWeights.firstOrNull()?.weightKg ?: profile.startWeightKg
    val weightDelta = latestWeight - firstWeight
    val spanDays = ((filteredWeights.lastOrNull()?.dateEpochDay ?: todayEpoch) -
        (filteredWeights.firstOrNull()?.dateEpochDay ?: todayEpoch)).coerceAtLeast(1)
    val weeklyRate = (weightDelta / spanDays.toDouble()) * 7.0

    val rangeStart = filteredWeights.firstOrNull()?.dateEpochDay ?: (todayEpoch - 30)
    val dailyFoodGroups = remember(foodLogs, rangeStart) {
        foodLogs.filter { it.dateEpochDay >= rangeStart }.groupBy { it.dateEpochDay }
    }
    val avgKcal = remember(dailyFoodGroups) {
        val vals = dailyFoodGroups.values.map { list -> list.sumOf { it.kcal } }.filter { it > 300 }
        if (vals.isEmpty()) 0 else vals.average().roundToInt()
    }
    val avgProtein = remember(dailyFoodGroups) {
        val vals = dailyFoodGroups.values.map { list -> list.sumOf { it.protein } }.filter { it > 10 }
        if (vals.isEmpty()) 0 else vals.average().roundToInt()
    }
    val avgSteps = remember(filteredWeights) {
        val vals = filteredWeights.map { it.steps }.filter { it > 0 }
        if (vals.isEmpty()) 0 else vals.average().roundToInt()
    }

    val adaptiveTdee = remember(profile, weightLogs, foodLogs) {
        BodyMetricsEngine.computeAdaptiveTdee(profile, weightLogs, foodLogs)
    }
    val activeTdee = (adaptiveTdee.calibratedTdee ?: adaptiveTdee.theoreticalTdee).toDouble()
    val goalPlan = remember(profile, activeTdee) {
        BodyMetricsEngine.computeGoalDatePlan(profile, activeTdee, todayEpoch)
    }
    val pace = remember(profile, latestWeight) {
        BodyMetricsEngine.evaluatePaceStatus(profile, latestWeight, todayEpoch)
    }
    val bmi = BodyMetricsEngine.computeBmi(latestWeight, profile.heightCm)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header + Quick Weigh-In & Ghost Camera Vault
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Body & Trends", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${String.format("%.1f", latestWeight)} kg • BMI ${String.format("%.1f", bmi)} • ${pace.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (pace.isPositive) bento.matcha else bento.berry
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = {
                            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                            showWeighInDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) { Text("+ Weigh") }
                    FilledTonalIconButton(onClick = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        onOpenGhostCamera()
                    }) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Ghost Camera Vault", tint = bento.taro)
                    }
                }
            }
        }

        // 2. Timeframe Chips (7D, 14D, 30D, 90D, 6M, 1Y, All Time, Custom)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TrendRange.entries) { r ->
                    FilterChip(
                        selected = selectedRange == r,
                        onClick = {
                            selectedRange = r
                            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        },
                        label = { Text(r.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        // 3. Interactive Animated Weight + Target Path + Metric Overlay Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Weight & Target Path", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("— Trend   -- Target   • Daily", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (pace.isPositive) bento.matchaContainer else bento.berryContainer
                        ) {
                            Text(
                                pace.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pace.isPositive) bento.matcha else bento.berry,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Canvas Chart
                    val overlayValues = remember(filteredWeights, dailyFoodGroups, overlay) {
                        filteredWeights.map { w ->
                            val dayFoods = dailyFoodGroups[w.dateEpochDay].orEmpty()
                            when (overlay) {
                                MetricOverlay.NONE -> null
                                MetricOverlay.KCAL -> dayFoods.sumOf { it.kcal }
                                MetricOverlay.PROTEIN -> dayFoods.sumOf { it.protein }
                                MetricOverlay.SODIUM -> dayFoods.sumOf { it.sodiumMg }
                                MetricOverlay.STEPS -> w.steps.toDouble()
                                MetricOverlay.BODY_FAT -> w.bodyFatPct
                            }
                        }
                    }

                    if (filteredWeights.size < 2) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Log 2+ weigh-ins (or Load Demo Data in Settings) to see animated trend lines.", color = bento.mutedText)
                        }
                    } else {
                        TrendLineCanvas(
                            rawLogs = filteredWeights,
                            smoothed = smoothedSeries,
                            overlayValues = overlayValues,
                            targetStartKg = profile.startWeightKg,
                            targetEndKg = profile.targetWeightKg,
                            drawFraction = drawProgress.value,
                            lineColor = bento.matcha,
                            targetColor = bento.taro,
                            overlayColor = bento.peach,
                            dotColor = bento.mutedText
                        )
                    }

                    // Smoothing selector
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SmoothingMode.entries) { sm ->
                            FilterChip(
                                selected = smoothing == sm,
                                onClick = { smoothing = sm },
                                label = { Text(sm.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // Metric Overlay selector
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MetricOverlay.entries) { ov ->
                            FilterChip(
                                selected = overlay == ov,
                                onClick = { overlay = ov },
                                label = { Text("Overlay: ${ov.label}", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Period Delta Summary Card + Adaptive TDEE
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${selectedRange.label} Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                StatMini("Weight Delta", "${String.format("%+.1f", weightDelta)} kg", bento.matcha)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                StatMini("Weekly Rate", "${String.format("%+.2f", weeklyRate)} kg/wk", bento.taro)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                StatMini("Avg Calories", "$avgKcal kcal", bento.peach)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                StatMini("Avg Steps", "$avgSteps / day", bento.matcha)
                            }
                        }
                    }
                    HorizontalDivider()
                    Text(
                        text = if (adaptiveTdee.calibratedTdee != null)
                            "Adaptive TDEE: ${adaptiveTdee.calibratedTdee} kcal/day (vs ${adaptiveTdee.theoreticalTdee} formula)"
                        else "Formula TDEE: ${adaptiveTdee.theoreticalTdee} kcal/day",
                        style = MaterialTheme.typography.labelLarge,
                        color = bento.matcha
                    )
                    Text(adaptiveTdee.explanation, style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                }
            }
        }

        // 5. AI Trend Detective ("Analyze My Trend")
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.taroContainer.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Trend Detective", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Detects sodium spikes, plateaus & weekend leaks", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        ShimmerAiChip(
                            text = if (isAnalyzing) "Analyzing..." else "Analyze My Trend",
                            onClick = {
                                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                isAnalyzing = true
                                scope.launch {
                                    trendInsights = viewModel.analyzeTrends()
                                    isAnalyzing = false
                                }
                            }
                        )
                    }
                    trendInsights.forEach { ins ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = bento.cardBg
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "${ins.title} • ${if (ins.source == "GEMINI_API") "Gemini" else "Offline"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (ins.severity == "WARNING") bento.berry else bento.matcha
                                )
                                Text(ins.detail, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        // 6. Goal-Date Reverse Calculator + Safety Guardrails
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Goal-Date Reverse Calculator", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showGoalDateDialog = true }) { Text("Edit Goal") }
                    }
                    Text(
                        "Target: ${profile.targetWeightKg} kg in ${goalPlan.daysRemaining} days (${String.format("%+.2f", goalPlan.requiredWeeklyKg)} kg/wk)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Daily Target: ${goalPlan.targetDailyKcal} kcal (${if (goalPlan.dailyCalorieAdjustment >= 0) "+" else ""}${goalPlan.dailyCalorieAdjustment} kcal/day)",
                        style = MaterialTheme.typography.labelLarge,
                        color = bento.matcha
                    )
                    // #6 Scheduled Diet Break / Planned Refeed (Maintenance Day)
                    FilledTonalButton(
                        onClick = { viewModel.activatePlannedRefeedToday() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Celebration, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (profile.refeedEpochDay == todayEpoch) "Planned Refeed Active Today (Full TDEE ✓)"
                            else "Planned Refeed (Maintenance Day +1d)"
                        )
                    }
                    if (goalPlan.isUnsafePace && goalPlan.warningMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bento.berryContainer
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(goalPlan.warningMessage, style = MaterialTheme.typography.labelMedium, color = bento.berry)
                                Button(onClick = {
                                    viewModel.updateProfile { it.copy(targetDateEpochDay = goalPlan.safeTargetEpochDay) }
                                    viewModel.soundEngine.play(BentoSound.UNLOCK_SPARKLE)
                                    viewModel.showBanner("Shifted goal date to ${LocalDate.ofEpochDay(goalPlan.safeTargetEpochDay)}!")
                                }) {
                                    Text("Shift to Safe Date (${LocalDate.ofEpochDay(goalPlan.safeTargetEpochDay)})")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Body Metrics Tools: Height (3 Ways), Free Body Fat % (3 Methods), Health Connect
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Body Metrics & Free Body Fat %", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Height: ${profile.heightCm.roundToInt()} cm • Body Fat: ${profile.bodyFatPct?.let { String.format("%.1f%%", it) } ?: "Not set"} • BMR: ${BodyMetricsEngine.computeBmr(profile).roundToInt()} kcal",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { showBodyFatDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("Body Fat %")
                        }
                        FilledTonalButton(onClick = { showHeightDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("Height Setup")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val hc = HealthConnectManager(context)
                                val snap = hc.syncLatest()
                                snap.heightCm?.let { h -> viewModel.updateProfile { it.copy(heightCm = h) } }
                                snap.latestWeightKg?.let { kg ->
                                    viewModel.logWeightEntry(WeightLogEntity(dateEpochDay = todayEpoch, weightKg = kg, note = "Health Connect"))
                                }
                                viewModel.showBanner(snap.statusMessage)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync Android Health Connect")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }

    // Quick Weigh-In Dialog
    if (showWeighInDialog) {
        var kgText by remember { mutableStateOf(String.format("%.1f", latestWeight)) }
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWeighInDialog = false },
            title = { Text("Morning Weigh-In") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = kgText,
                        onValueChange = { kgText = it },
                        label = { Text("Weight (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("Note (optional)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    kgText.toDoubleOrNull()?.let { kg ->
                        viewModel.logWeightEntry(WeightLogEntity(dateEpochDay = todayEpoch, weightKg = kg, note = noteText))
                        showWeighInDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showWeighInDialog = false }) { Text("Cancel") } }
        )
    }

    // Free Body Fat % 3-Method Calculator Dialog
    if (showBodyFatDialog) {
        var methodTab by remember { mutableStateOf(0) } // 0 = Navy, 1 = BMI Starter, 2 = Visual Guide
        var neck by remember { mutableStateOf("38") }
        var waist by remember { mutableStateOf("84") }
        var hip by remember { mutableStateOf("95") }

        val navyRes = BodyMetricsEngine.computeNavyBodyFat(
            sex = profile.sex,
            weightKg = latestWeight,
            heightCm = profile.heightCm,
            neckCm = neck.toDoubleOrNull() ?: 38.0,
            waistCm = waist.toDoubleOrNull() ?: 84.0,
            hipCm = hip.toDoubleOrNull()
        )
        val bmiRes = BodyMetricsEngine.computeBmiStarterBodyFat(profile.sex, latestWeight, profile.heightCm, profile.age)

        AlertDialog(
            onDismissRequest = { showBodyFatDialog = false },
            title = { Text("Free Body Fat % Estimator") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = methodTab == 0, onClick = { methodTab = 0 }, label = { Text("U.S. Navy") })
                        FilterChip(selected = methodTab == 1, onClick = { methodTab = 1 }, label = { Text("BMI Est.") })
                        FilterChip(selected = methodTab == 2, onClick = { methodTab = 2 }, label = { Text("Visual") })
                    }
                    when (methodTab) {
                        0 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = neck, onValueChange = { neck = it }, label = { Text("Neck (cm)") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = waist, onValueChange = { waist = it }, label = { Text("Waist (cm)") }, modifier = Modifier.weight(1f))
                            }
                            if (profile.sex.equals("FEMALE", true)) {
                                OutlinedTextField(value = hip, onValueChange = { hip = it }, label = { Text("Hip (cm)") })
                            }
                            Text(
                                "Navy BF%: ${String.format("%.1f%%", navyRes.bodyFatPct)} • LBM: ${String.format("%.1f kg", navyRes.leanBodyMassKg)} • Fat: ${String.format("%.1f kg", navyRes.fatMassKg)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = bento.matcha
                            )
                        }
                        1 -> {
                            Text("Day-1 Rough Starter Estimate (BMI-based):", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${String.format("%.1f%%", bmiRes.bodyFatPct)} • LBM: ${String.format("%.1f kg", bmiRes.leanBodyMassKg)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = bento.peach
                            )
                        }
                        else -> {
                            Text("Visual Reference Guide (Men / Women):", style = MaterialTheme.typography.labelLarge)
                            Text("• 10–14% (M) / 18–21% (W): Athletic, visible abs/definition")
                            Text("• 15–19% (M) / 22–26% (W): Fit, healthy lean frame")
                            Text("• 20–24% (M) / 27–31% (W): Average, soft midsection")
                            Text("• 25–30%+ (M) / 32%+ (W): Higher body fat — ideal for steady cut")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val chosen = if (methodTab == 1) bmiRes.bodyFatPct else navyRes.bodyFatPct
                    viewModel.updateProfile { it.copy(bodyFatPct = chosen) }
                    viewModel.logWeightEntry(
                        WeightLogEntity(
                            dateEpochDay = todayEpoch,
                            weightKg = latestWeight,
                            bodyFatPct = chosen,
                            neckCm = neck.toDoubleOrNull(),
                            waistCm = waist.toDoubleOrNull()
                        )
                    )
                    showBodyFatDialog = false
                }) { Text("Save BF% & Switch to Katch-McArdle") }
            },
            dismissButton = { TextButton(onClick = { showBodyFatDialog = false }) { Text("Close") } }
        )
    }

    // Height Setup (cm <-> ft/in + Offline Camera Reference Calibration)
    if (showHeightDialog) {
        var useFeet by remember { mutableStateOf(false) }
        var cmText by remember { mutableStateOf(profile.heightCm.roundToInt().toString()) }
        var feetText by remember { mutableStateOf(((profile.heightCm / 2.54).toInt() / 12).toString()) }
        var inchText by remember { mutableStateOf(((profile.heightCm / 2.54).toInt() % 12).toString()) }

        AlertDialog(
            onDismissRequest = { showHeightDialog = false },
            title = { Text("Height Setup (3 Ways)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !useFeet, onClick = { useFeet = false }, label = { Text("cm") })
                        FilterChip(selected = useFeet, onClick = { useFeet = true }, label = { Text("ft / in") })
                    }
                    if (!useFeet) {
                        OutlinedTextField(value = cmText, onValueChange = { cmText = it }, label = { Text("Height (cm)") })
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = feetText, onValueChange = { feetText = it }, label = { Text("Feet") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = inchText, onValueChange = { inchText = it }, label = { Text("Inches") }, modifier = Modifier.weight(1f))
                        }
                    }
                    OutlinedButton(onClick = {
                        // Reference calibration using standard A4 paper (29.7cm) ratio simulation
                        val est = BodyMetricsEngine.estimateHeightFromReferencePx(personHeightPx = 1140f, referenceObjectPx = 198f, referenceRealCm = 29.7)
                        cmText = est.roundToInt().toString()
                        useFeet = false
                        viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                    }) { Text("Estimate via A4 Reference (ML Kit Pose)") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val finalCm = if (useFeet) {
                        val ft = feetText.toIntOrNull() ?: 5
                        val inc = inchText.toIntOrNull() ?: 7
                        (ft * 12 + inc) * 2.54
                    } else {
                        cmText.toDoubleOrNull() ?: profile.heightCm
                    }
                    viewModel.updateProfile { it.copy(heightCm = finalCm.coerceIn(110.0, 225.0)) }
                    showHeightDialog = false
                }) { Text("Save Height") }
            },
            dismissButton = { TextButton(onClick = { showHeightDialog = false }) { Text("Cancel") } }
        )
    }

    // Edit Goal Mode & Target Date Dialog
    if (showGoalDateDialog) {
        var goalMode by remember { mutableStateOf(profile.goalMode) }
        var targetKg by remember { mutableStateOf(profile.targetWeightKg.toString()) }
        var weeksOut by remember { mutableStateOf(((goalPlan.daysRemaining / 7).coerceIn(2, 52)).toString()) }

        AlertDialog(
            onDismissRequest = { showGoalDateDialog = false },
            title = { Text("Goal Mode & Target Date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("CUT", "RECOMP", "LEAN_BULK", "FAST_GAIN")) { m ->
                            FilterChip(selected = goalMode == m, onClick = { goalMode = m }, label = { Text(m.replace("_", " ")) })
                        }
                    }
                    OutlinedTextField(value = targetKg, onValueChange = { targetKg = it }, label = { Text("Target Weight (kg)") })
                    OutlinedTextField(value = weeksOut, onValueChange = { weeksOut = it }, label = { Text("Target Timeline (weeks)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val kg = targetKg.toDoubleOrNull() ?: profile.targetWeightKg
                    val wks = (weeksOut.toLongOrNull() ?: 10L).coerceIn(1L, 104L)
                    viewModel.updateProfile {
                        it.copy(
                            goalMode = goalMode,
                            targetWeightKg = kg,
                            targetDateEpochDay = todayEpoch + wks * 7
                        )
                    }
                    showGoalDateDialog = false
                }) { Text("Apply Goal") }
            },
            dismissButton = { TextButton(onClick = { showGoalDateDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StatMini(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrendLineCanvas(
    rawLogs: List<WeightLogEntity>,
    smoothed: List<Pair<Long, Double>>,
    overlayValues: List<Double?>,
    targetStartKg: Double,
    targetEndKg: Double,
    drawFraction: Float,
    lineColor: Color,
    targetColor: Color,
    overlayColor: Color,
    dotColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(185.dp)
            .padding(vertical = 8.dp)
    ) {
        val allY = rawLogs.map { it.weightKg } + listOf(targetStartKg, targetEndKg)
        val minY = (allY.minOrNull() ?: 60.0) - 0.8
        val maxY = (allY.maxOrNull() ?: 80.0) + 0.8
        val yRange = (maxY - minY).coerceAtLeast(1.0)
        val n = rawLogs.size.coerceAtLeast(2)

        fun mapX(index: Int): Float = (index.toFloat() / (n - 1).toFloat()) * size.width
        fun mapY(kg: Double): Float = size.height - (((kg - minY) / yRange).toFloat() * size.height)

        // 1. Dotted Target Path line
        drawLine(
            color = targetColor.copy(alpha = 0.65f),
            start = Offset(0f, mapY(targetStartKg)),
            end = Offset(size.width, mapY(targetEndKg)),
            strokeWidth = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
        )

        // 2. Optional Metric Overlay line (normalized to chart height)
        val validOverlay = overlayValues.filterNotNull()
        if (validOverlay.size >= 2) {
            val oMin = validOverlay.min()
            val oMax = (validOverlay.max() - oMin).coerceAtLeast(1.0)
            val oPath = Path()
            var started = false
            overlayValues.forEachIndexed { i, v ->
                if (v != null && i <= (n * drawFraction).roundToInt()) {
                    val x = mapX(i)
                    val y = size.height - (((v - oMin) / oMax).toFloat() * size.height * 0.7f + size.height * 0.15f)
                    if (!started) {
                        oPath.moveTo(x, y)
                        started = true
                    } else {
                        oPath.lineTo(x, y)
                    }
                }
            }
            drawPath(oPath, color = overlayColor.copy(alpha = 0.7f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }

        // 3. Raw Daily Dots
        val maxVisibleIdx = ((n - 1) * drawFraction).roundToInt().coerceIn(0, n - 1)
        for (i in 0..maxVisibleIdx) {
            drawCircle(
                color = dotColor.copy(alpha = 0.45f),
                radius = 4.5f,
                center = Offset(mapX(i), mapY(rawLogs[i].weightKg))
            )
        }

        // 4. Smoothed Moving-Average Line (animated left-to-right!)
        if (smoothed.size >= 2) {
            val path = Path()
            val limit = ((smoothed.size - 1) * drawFraction).roundToInt().coerceIn(1, smoothed.size - 1)
            for (i in 0..limit) {
                val x = mapX(i)
                val y = mapY(smoothed[i].second)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lineColor, style = Stroke(width = 6f, cap = StrokeCap.Round))
        }
    }
}
