package com.bentogram.app.ui.screens.today

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.domain.ai.FoodNutrientEstimate
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.ShimmerAiChip
import com.bentogram.app.ui.theme.LocalBentoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

fun saveBitmapToMealPhoto(context: Context, bitmap: Bitmap): String? {
    return runCatching {
        val dir = File(context.filesDir, "meal_photos").apply { mkdirs() }
        val file = File(dir, "meal_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        file.absolutePath
    }.getOrNull()
}

fun copyUriToMealPhoto(context: Context, uri: Uri): String? {
    return runCatching {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        val bmp = BitmapFactory.decodeStream(input)
        input.close()
        if (bmp == null) return null
        val maxDim = maxOf(bmp.width, bmp.height).coerceAtLeast(1)
        val scale = (640f / maxDim).coerceAtMost(1f)
        val finalBmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).roundToInt(), (bmp.height * scale).roundToInt(), true)
        } else bmp
        saveBitmapToMealPhoto(context, finalBmp)
    }.getOrNull()
}

/**
 * Simple 3-step Quick Food Logger right on the Today tab:
 * 1. Snap or pick a photo of your food
 * 2. Enter the food name & weight (g)
 * 3. History / Offline DB / Gemini AI automatically calculates Calories, Macros & Micros!
 */
@Composable
fun QuickLogFoodDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onOpenFullScaleTab: () -> Unit
) {
    val bento = LocalBentoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allFoods by viewModel.foodsFlow.collectAsState()
    val historyLogs by viewModel.allFoodLogsRangeFlow.collectAsState()

    var foodName by remember { mutableStateOf("") }
    var gramsText by remember { mutableStateOf("150") }
    var mealType by remember { mutableStateOf("Lunch") }
    var photoPath by remember { mutableStateOf<String?>(null) }

    var estimate by remember { mutableStateOf<FoodNutrientEstimate?>(null) }
    var isEstimating by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            photoPath = saveBitmapToMealPhoto(context, bmp)
            viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            photoPath = copyUriToMealPhoto(context, uri)
            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
        }
    }

    // Quick suggestion chips combining user's recent history + matching catalog items
    val quickSuggestions = remember(foodName, historyLogs, allFoods) {
        val q = foodName.trim()
        val fromHistory = historyLogs.map { it.foodName }.distinct()
            .filter { q.isEmpty() || it.contains(q, true) }
            .take(4)
        val fromCatalog = allFoods
            .filter { q.isEmpty() || it.name.contains(q, true) || it.localName.contains(q, true) }
            .map { it.name }
            .take(6)
        (fromHistory + fromCatalog).distinct().take(6)
    }

    // Auto-estimate Macros & Micros smoothly whenever Name + Grams change!
    val grams = gramsText.toDoubleOrNull() ?: 0.0
    LaunchedEffect(foodName, grams) {
        if (foodName.trim().length >= 2 && grams > 0.0) {
            delay(300) // gentle debounce while typing
            isEstimating = true
            estimate = viewModel.estimateFoodByNameAndWeight(foodName.trim(), grams)
            isEstimating = false
        } else {
            estimate = null
        }
    }

    val previewBitmap = remember(photoPath) {
        photoPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(26.dp),
            color = bento.cardBg,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Snap & Log Food", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Photo + Name + Weight → Auto Calories & Micros", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // STEP 1: Take Photo or Pick Gallery
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = bento.matchaContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, bento.matcha.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap.asImageBitmap(),
                                        contentDescription = "Food photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(bento.matcha),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        if (previewBitmap != null) "1. Food Photo Added ✓" else "1. Snap Your Food",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("Camera or Gallery (optional)", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalIconButton(onClick = { cameraLauncher.launch(null) }) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = "Take Photo")
                                }
                                FilledTonalIconButton(onClick = { galleryLauncher.launch("image/*") }) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery")
                                }
                            }
                        }
                    }

                    // Gemini Vision Photo Auto-ID button when a photo is attached!
                    if (photoPath != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            ShimmerAiChip(
                                text = if (isEstimating) "Analyzing Photo..." else "Identify Photo with Gemini Vision ✨",
                                onClick = {
                                    if (!isEstimating && photoPath != null) {
                                        scope.launch {
                                            isEstimating = true
                                            val visionEst = viewModel.estimateFoodFromPhoto(
                                                photoPath = photoPath!!,
                                                hintName = foodName,
                                                grams = grams.coerceAtLeast(100.0)
                                            )
                                            if (visionEst != null) {
                                                foodName = visionEst.foodName
                                                estimate = visionEst
                                                viewModel.soundEngine.play(BentoSound.UNLOCK_SPARKLE)
                                            } else {
                                                viewModel.showBanner("Add your free Gemini API key in Settings to enable Vision Photo ID!")
                                            }
                                            isEstimating = false
                                        }
                                    }
                                }
                            )
                        }
                    }

                    // STEP 2: Food Name + Weight (g)
                    OutlinedTextField(
                        value = foodName,
                        onValueChange = { foodName = it },
                        label = { Text("2. Food Name (e.g. Chicken Adobo, Rice, Eggs)") },
                        leadingIcon = { Icon(Icons.Rounded.Restaurant, contentDescription = null) },
                        trailingIcon = {
                            if (foodName.isNotEmpty()) {
                                IconButton(onClick = { foodName = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Quick Suggestion Chips (from History + Catalog)
                    if (quickSuggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickSuggestions) { sug ->
                                AssistChip(
                                    onClick = {
                                        foodName = sug
                                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                    },
                                    label = { Text(sug, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = gramsText,
                            onValueChange = { gramsText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("3. Weight (grams)") },
                            leadingIcon = { Icon(Icons.Rounded.Scale, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.2f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(100, 150, 200).forEach { gPreset ->
                                FilterChip(
                                    selected = gramsText == gPreset.toString(),
                                    onClick = {
                                        gramsText = gPreset.toString()
                                        viewModel.soundEngine.play(BentoSound.SCALE_BEEP)
                                    },
                                    label = { Text("${gPreset}g", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    // Meal Type Pills
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Breakfast", "Lunch", "Dinner", "Snack", "Drink")) { m ->
                            FilterChip(
                                selected = mealType == m,
                                onClick = {
                                    mealType = m
                                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                },
                                label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // AUTO-COMPUTED MACROS & MICROS RESULT CARD
                    if (isEstimating) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Calculating calories & micros from history / AI...", style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (estimate != null) {
                        val est = estimate!!
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = bento.matchaContainer.copy(alpha = 0.65f)),
                            border = BorderStroke(1.5.dp, bento.matcha)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = bento.matcha
                                    ) {
                                        Text(
                                            est.sourceBadge,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        "${est.kcal.roundToInt()} kcal",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = bento.matcha
                                    )
                                }

                                // Macros Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Protein: ${est.protein.roundToInt()}g", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text("Carbs: ${est.carbs.roundToInt()}g", style = MaterialTheme.typography.labelLarge)
                                    Text("Fat: ${est.fat.roundToInt()}g", style = MaterialTheme.typography.labelLarge)
                                }

                                HorizontalDivider(color = bento.matcha.copy(alpha = 0.25f))

                                // Micros Summary
                                Text(
                                    "Micros & Watch-Outs (${est.grams.roundToInt()}g):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = bento.mutedText
                                )
                                Text(
                                    "Fiber ${est.fiber.roundToInt()}g • Sugar ${est.sugar.roundToInt()}g • Sodium ${est.sodiumMg.roundToInt()}mg • Potassium ${est.potassiumMg.roundToInt()}mg",
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    "Iron ${String.format("%.1f", est.ironMg)}mg • Calcium ${est.calciumMg.roundToInt()}mg • Vit C ${est.vitCMg.roundToInt()}mg" +
                                        if (est.caffeineMg > 0) " • Caffeine ${est.caffeineMg.roundToInt()}mg" else "",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                // Bottom Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenFullScaleTab()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("OCR / Scale") }
                    Button(
                        enabled = estimate != null && !isEstimating,
                        onClick = {
                            estimate?.let { est ->
                                viewModel.logEstimatedFood(est, mealType, photoPath)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.weight(1.5f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Save & Log to Today") }
                }
            }
        }
    }
}

/**
 * Interactive Meal Editor: tap any logged meal on Today to adjust grams (auto-scaling macros!),
 * rename it, change meal type, or attach/update its photo.
 */
@Composable
fun EditLoggedMealDialog(
    log: FoodLogEntity,
    onSave: (FoodLogEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bento = LocalBentoColors.current
    var name by remember(log) { mutableStateOf(log.foodName) }
    var gramsText by remember(log) { mutableStateOf(log.grams.roundToInt().toString()) }
    var mealType by remember(log) { mutableStateOf(log.mealType) }
    var photoPath by remember(log) { mutableStateOf(log.photoPath) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) photoPath = saveBitmapToMealPhoto(context, bmp)
    }

    val newGrams = (gramsText.toDoubleOrNull() ?: log.grams).coerceAtLeast(1.0)
    val ratio = if (log.grams > 0.0) newGrams / log.grams else 1.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Logged Meal", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Food Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gramsText,
                    onValueChange = { gramsText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Weight (g) — auto-scales calories & macros") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Scaled: ${(log.kcal * ratio).roundToInt()} kcal • P ${(log.protein * ratio).roundToInt()}g • C ${(log.carbs * ratio).roundToInt()}g • F ${(log.fat * ratio).roundToInt()}g",
                    style = MaterialTheme.typography.labelLarge,
                    color = bento.matcha
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("Breakfast", "Lunch", "Dinner", "Snack", "Drink")) { m ->
                        FilterChip(
                            selected = mealType == m,
                            onClick = { mealType = m },
                            label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedButton(onClick = { cameraLauncher.launch(null) }) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photoPath != null) "Retake Meal Photo" else "Add Meal Photo")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    log.copy(
                        foodName = name.trim().ifBlank { log.foodName },
                        grams = newGrams,
                        mealType = mealType,
                        portionLabel = "${newGrams.roundToInt()}g",
                        kcal = log.kcal * ratio,
                        protein = log.protein * ratio,
                        carbs = log.carbs * ratio,
                        fiber = log.fiber * ratio,
                        sugar = log.sugar * ratio,
                        addedSugar = log.addedSugar * ratio,
                        fat = log.fat * ratio,
                        satFat = log.satFat * ratio,
                        sodiumMg = log.sodiumMg * ratio,
                        caffeineMg = log.caffeineMg * ratio,
                        photoPath = photoPath
                    )
                )
            }) { Text("Save Changes") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Full Food History Dialog grouped by date (newest first) with photo thumbnails and 1-tap "Log Again".
 */
@Composable
fun FoodHistoryDialog(
    allLogs: List<FoodLogEntity>,
    onLogAgain: (FoodLogEntity) -> Unit,
    onDelete: (FoodLogEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val bento = LocalBentoColors.current
    val today = remember { LocalDate.now().toEpochDay() }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy") }

    val groupedByDay = remember(allLogs) {
        allLogs.groupBy { it.dateEpochDay }
            .entries
            .sortedByDescending { it.key }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(26.dp),
            color = bento.cardBg,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Food History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${allLogs.size} total meals logged • Tap 'Again' to quick-log", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                if (groupedByDay.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No food history yet. Log your first meal on Today!", color = bento.mutedText)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        groupedByDay.forEach { (epochDay, dayLogs) ->
                            val dateLabel = when (epochDay) {
                                today -> "Today"
                                today - 1 -> "Yesterday"
                                else -> LocalDate.ofEpochDay(epochDay).format(fmt)
                            }
                            val dayKcal = dayLogs.sumOf { it.kcal }.roundToInt()
                            val dayProtein = dayLogs.sumOf { it.protein }.roundToInt()

                            item(key = "hdr_$epochDay") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(dateLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = bento.matcha)
                                    Text("$dayKcal kcal • ${dayProtein}g P", style = MaterialTheme.typography.labelMedium, color = bento.mutedText)
                                }
                            }

                            items(dayLogs, key = { it.id }) { log ->
                                val bmp = remember(log.photoPath) {
                                    log.photoPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = log.foodName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                            Spacer(Modifier.width(10.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(log.foodName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${log.mealType} • ${log.grams.roundToInt()}g • ${log.kcal.roundToInt()} kcal • ${log.protein.roundToInt()}g P",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = bento.mutedText
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { onLogAgain(log) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                        ) { Text("Again", style = MaterialTheme.typography.labelSmall) }
                                        IconButton(onClick = { onDelete(log) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp), tint = bento.mutedText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
