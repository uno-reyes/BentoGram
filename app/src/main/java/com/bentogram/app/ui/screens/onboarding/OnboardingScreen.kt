package com.bentogram.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bentogram.app.data.local.room.UserProfileEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.calculators.BodyMetricsEngine
import com.bentogram.app.domain.calculators.DailyTotals
import com.bentogram.app.domain.calculators.NutritionCalculator
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.BentoBounceSurface
import com.bentogram.app.ui.components.BentoLogoIcon
import com.bentogram.app.ui.components.SmilingOnigiriOnScale
import com.bentogram.app.ui.theme.LocalBentoColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * First-time Welcome & Profile Setup Flow:
 * Captures Name, Sex, Age, Starting Weight, Height (cm or ft/in), Target Weight,
 * Goal Mode, Activity Level, and Bedtime Caffeine Cutoff with live macro preview.
 */
@Composable
fun OnboardingScreen(
    viewModel: MainViewModel,
    onFinished: () -> Unit
) {
    val bento = LocalBentoColors.current
    val existing by viewModel.profileFlow.collectAsState()

    var step by remember { mutableStateOf(0) } // 0, 1, 2
    var name by remember { mutableStateOf(if (existing.name == "Bento Friend") "" else existing.name) }
    var sex by remember { mutableStateOf(existing.sex) }
    val initialBirth = remember(existing.birthDateEpochDay) {
        existing.birthDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().minusYears(existing.age.toLong())
    }
    var birthYearText by remember { mutableStateOf(initialBirth.year.toString()) }
    var birthMonthText by remember { mutableStateOf(initialBirth.monthValue.toString().padStart(2, '0')) }
    var birthDayText by remember { mutableStateOf(initialBirth.dayOfMonth.toString().padStart(2, '0')) }

    var weightText by remember { mutableStateOf(String.format("%.1f", existing.currentWeightKg)) }
    var targetWeightText by remember { mutableStateOf(String.format("%.1f", existing.targetWeightKg)) }
    var useFeetInches by remember { mutableStateOf(false) }
    var heightCmText by remember { mutableStateOf(existing.heightCm.roundToInt().toString()) }
    var feetText by remember { mutableStateOf(((existing.heightCm / 2.54).toInt() / 12).toString()) }
    var inchText by remember { mutableStateOf(((existing.heightCm / 2.54).toInt() % 12).toString()) }

    var goalMode by remember { mutableStateOf(existing.goalMode) }
    var activityLevel by remember { mutableStateOf(existing.activityLevel) }
    var bedtimeHour by remember { mutableStateOf(existing.bedtimeHour) }

    val resolvedHeightCm = if (useFeetInches) {
        val ft = feetText.toIntOrNull() ?: 5
        val inc = inchText.toIntOrNull() ?: 7
        ((ft * 12 + inc) * 2.54).coerceIn(110.0, 225.0)
    } else {
        (heightCmText.toDoubleOrNull() ?: 170.0).coerceIn(110.0, 225.0)
    }
    val resolvedWeight = (weightText.toDoubleOrNull() ?: 70.0).coerceIn(30.0, 250.0)
    val resolvedTargetWeight = (targetWeightText.toDoubleOrNull() ?: resolvedWeight).coerceIn(30.0, 250.0)
    val resolvedBirthDate = runCatching {
        val y = (birthYearText.toIntOrNull() ?: 1999).coerceIn(1925, LocalDate.now().year - 13)
        val m = (birthMonthText.toIntOrNull() ?: 1).coerceIn(1, 12)
        val maxD = LocalDate.of(y, m, 1).lengthOfMonth()
        val d = (birthDayText.toIntOrNull() ?: 1).coerceIn(1, maxD)
        LocalDate.of(y, m, d)
    }.getOrDefault(LocalDate.now().minusYears(25))
    val resolvedBirthEpochDay = resolvedBirthDate.toEpochDay()
    val resolvedAge = BodyMetricsEngine.effectiveAge(UserProfileEntity(birthDateEpochDay = resolvedBirthEpochDay))

    val previewProfile = UserProfileEntity(
        name = name.ifBlank { "Friend" },
        sex = sex,
        age = resolvedAge,
        birthDateEpochDay = resolvedBirthEpochDay,
        heightCm = resolvedHeightCm,
        currentWeightKg = resolvedWeight,
        targetWeightKg = resolvedTargetWeight,
        goalMode = goalMode,
        activityLevel = activityLevel,
        bedtimeHour = bedtimeHour
    )
    val previewTargets = NutritionCalculator.computeDailyTargets(
        previewProfile,
        DailyTotals(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, false)
    )
    val previewBmi = BodyMetricsEngine.computeBmi(resolvedWeight, resolvedHeightCm)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(bento.matchaContainer.copy(alpha = 0.55f), MaterialTheme.colorScheme.background)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Cozy Header with Onigiri Mascot & Step Dots
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = bento.matcha.copy(alpha = 0.16f)
                ) {
                    Text(
                        "Step ${step + 1} of 3",
                        style = MaterialTheme.typography.labelMedium,
                        color = bento.matcha,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when (step) {
                        0 -> "Welcome to BentoGram!"
                        1 -> "Your Body Baseline"
                        else -> "Your Goal & Daily Plan"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when (step) {
                        0 -> "Let's personalize your kitchen-scale nutrition & fitness companion."
                        1 -> "We use your weight & height to compute exact calories and protein."
                        else -> "Pick your pace — you can adjust anytime in Trends."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = bento.mutedText
                )
            }
            SmilingOnigiriOnScale(size = 82.dp)
        }

        // Step Progress Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (idx <= step) bento.matcha else bento.matchaContainer)
                )
            }
        }

        // Step Card Content
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = bento.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            AnimatedContent(targetState = step, label = "onboarding_step") { currentStep ->
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (currentStep) {
                        0 -> {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Your Nickname") },
                                placeholder = { Text("e.g. Alex, Mika") },
                                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text("Biological Sex (for accurate BMR & Body Fat %)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("MALE" to "Male", "FEMALE" to "Female").forEach { (key, label) ->
                                    val selected = sex == key
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                sex = key
                                                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                            },
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) bento.matchaContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) bento.matcha else Color.Transparent
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) bento.matcha else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            Text("Your Birthday (for exact BMR & metabolic age)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = birthMonthText,
                                    onValueChange = { birthMonthText = it.filter(Char::isDigit).take(2) },
                                    label = { Text("MM") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = birthDayText,
                                    onValueChange = { birthDayText = it.filter(Char::isDigit).take(2) },
                                    label = { Text("DD") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = birthYearText,
                                    onValueChange = { birthYearText = it.filter(Char::isDigit).take(4) },
                                    label = { Text("YYYY") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1.4f)
                                )
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = bento.matchaContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = "Birthday: ${resolvedBirthDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))} • Exact Age: $resolvedAge yrs",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = bento.matcha,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        1 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = weightText,
                                    onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Current Weight (kg)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = targetWeightText,
                                    onValueChange = { targetWeightText = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Target Weight (kg)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Height", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = !useFeetInches, onClick = { useFeetInches = false }, label = { Text("cm") })
                                    FilterChip(selected = useFeetInches, onClick = { useFeetInches = true }, label = { Text("ft / in") })
                                }
                            }

                            if (!useFeetInches) {
                                OutlinedTextField(
                                    value = heightCmText,
                                    onValueChange = { heightCmText = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Height (cm)") },
                                    leadingIcon = { Icon(Icons.Rounded.Straighten, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = feetText,
                                        onValueChange = { feetText = it.filter(Char::isDigit).take(1) },
                                        label = { Text("Feet") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = inchText,
                                        onValueChange = { inchText = it.filter(Char::isDigit).take(2) },
                                        label = { Text("Inches") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Instant Friendly BMI Summary Pill
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = bento.matchaContainer.copy(alpha = 0.6f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Starting BMI", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "${String.format("%.1f", previewBmi)} • ${resolvedHeightCm.roundToInt()} cm",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = bento.matcha
                                    )
                                }
                            }
                        }

                        else -> {
                            Text("Choose Your Goal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val goals = listOf(
                                Triple("CUT", "Lose Fat (Cut)", "Steady calorie deficit with high protein"),
                                Triple("RECOMP", "Body Recomp", "Slight deficit to lose fat & build muscle"),
                                Triple("LEAN_BULK", "Lean Bulk", "Controlled surplus for clean muscle gain"),
                                Triple("FAST_GAIN", "Faster Weight Gain", "Higher surplus for faster weight gain")
                            )
                            goals.forEach { (key, title, desc) ->
                                val selected = goalMode == key
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            goalMode = key
                                            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) bento.matchaContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) bento.matcha else Color.Transparent)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (selected) bento.matcha else MaterialTheme.colorScheme.onSurface)
                                        Text(desc, style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                                    }
                                }
                            }

                            Text("Daily Activity Level", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("SEDENTARY" to "Desk", "LIGHT" to "Light", "MODERATE" to "Active", "ACTIVE" to "Athlete").forEach { (k, lbl) ->
                                    FilterChip(
                                        selected = activityLevel == k,
                                        onClick = { activityLevel = k },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Text("Bedtime (for Caffeine Sleep Cutoff): ${bedtimeHour}:00", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = bedtimeHour.toFloat(),
                                onValueChange = { bedtimeHour = it.roundToInt() },
                                valueRange = 20f..23f,
                                steps = 2
                            )

                            // Live Personalized Daily Target Preview
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = bento.peachContainer
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Your Personalized Daily Bento Plan", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${previewTargets.kcalTarget} kcal • ${previewTargets.proteinTargetG}g Protein • ${previewTargets.carbsTargetG}g Carbs • ${previewTargets.fatTargetG}g Fat",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Navigation Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = {
                        step -= 1
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Back") }
            }
            BentoBounceSurface(
                onClick = {
                    if (step < 2) {
                        step += 1
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                    } else {
                        viewModel.completeOnboarding(
                            name = name,
                            sex = sex,
                            birthDateEpochDay = resolvedBirthEpochDay,
                            weightKg = resolvedWeight,
                            heightCm = resolvedHeightCm,
                            targetWeightKg = resolvedTargetWeight,
                            goalMode = goalMode,
                            activityLevel = activityLevel,
                            bedtimeHour = bedtimeHour
                        )
                        onFinished()
                    }
                },
                modifier = Modifier.weight(1.6f),
                color = bento.matcha,
                contentColor = Color.White
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (step < 2) "Continue →" else "Start My BentoGram!",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (step == 0) {
            TextButton(
                onClick = {
                    viewModel.loadDemoData()
                    onFinished()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Just exploring? Load 30-Day Demo Data (removable anytime)")
            }
        }
    }
}
