package com.bentogram.app.ui.screens.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bentogram.app.data.local.room.FoodItemEntity
import com.bentogram.app.data.local.room.OfflineAiQueueEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.scanner.*
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.ShimmerAiChip
import com.bentogram.app.ui.theme.LocalBentoColors
import com.bentogram.app.ui.theme.LocalReduceMotion
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.roundToInt

enum class ScannerMode(val label: String, val hint: String) {
    FOOD_ID("Food ID", "Point at food for offline top-3 chips or Smart Scan"),
    LABEL_OCR("Label OCR", "Align Nutrition / Supplement Facts inside the reticle"),
    SCALE_LCD("Scale LCD", "Center your kitchen scale's digital gram readout"),
    RED_FLAGS("Ingredients", "Scan 'Ingredients:' to catch hidden sugar, caffeine & allergens"),
    MENU_RECEIPT("Menu / Receipt", "Scan café board or receipt for Unlocked dish picks"),
    BARCODE("Barcode", "Scan any product barcode (Room offline + Open Food Facts)")
}

/**
 * 480p throttled (15-20 FPS) CameraX Scanner optimized for entry/mid-level Android hardware
 * (e.g., Realme C61 / Unisoc T612) with glowing reticle, sweeping laser, and bundled ML Kit.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun ScannerScreen(
    viewModel: MainViewModel,
    onScaleGramsCaptured: (Double) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val bento = LocalBentoColors.current
    val reduceMotion = LocalReduceMotion.current
    val profile by viewModel.profileFlow.collectAsState()
    val foods by viewModel.foodsFlow.collectAsState()
    val todayState by viewModel.todayUiState.collectAsState()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPerm = it
    }

    var mode by remember { mutableStateOf(ScannerMode.LABEL_OCR) }
    var smartScanOnline by remember { mutableStateOf(false) }

    // Scanner results state
    var foodChips by remember { mutableStateOf<List<FoodChipPrediction>>(emptyList()) }
    var parsedLabel by remember { mutableStateOf<ParsedNutritionLabel?>(null) }
    var detectedScaleGrams by remember { mutableStateOf<Double?>(null) }
    var redFlags by remember { mutableStateOf<IngredientRedFlags?>(null) }
    var menuDishes by remember { mutableStateOf<List<String>>(emptyList()) }
    var scannedBarcodeFood by remember { mutableStateOf<Pair<String, FoodItemEntity?>?>(null) }

    val foodClassifier = remember { OfflineFoodClassifier(context) }
    val barcodeLookup = remember { BarcodeLookupService(viewModel.repository) }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            foodClassifier.close()
            textRecognizer.close()
            barcodeScanner.close()
            cameraExecutor.shutdown()
        }
    }

    // Track last analyzed frame timestamp for 15-20 FPS throttling (~60ms interval)
    val lastFrameMs = remember { longArrayOf(0L) }
    val currentModeState = rememberUpdatedState(mode)
    val currentAllergensState = rememberUpdatedState(profile.customAllergensCsv)
    val currentFoodsState = rememberUpdatedState(foods)
    val currentOnlineState = rememberUpdatedState(profile.onlineAiEnabled)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Animated Mode Pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ScannerMode.entries) { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = {
                        mode = m
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                    },
                    label = { Text(m.label) }
                )
            }
        }

        // CameraX Preview Container (480p throttled) + Reticle + Sweeping OCR Laser
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1A1816)),
            contentAlignment = Alignment.Center
        ) {
            if (!hasCameraPerm) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                    Text("Camera permission needed for offline OCR & Barcode", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera")
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val resolutionSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(640, 480),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()

                            val preview = Preview.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .build()
                                .also { it.surfaceProvider = previewView.surfaceProvider }

                            val analysis = ImageAnalysis.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                val now = System.currentTimeMillis()
                                // Throttle to ~16 FPS (62ms min interval) for Unisoc T612 thermal efficiency
                                if (now - lastFrameMs[0] < 62L) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                lastFrameMs[0] = now
                                val mediaImage = imageProxy.image
                                if (mediaImage == null) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }

                                val activeMode = currentModeState.value
                                val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

                                when (activeMode) {
                                    ScannerMode.BARCODE -> {
                                        barcodeScanner.process(inputImage)
                                            .addOnSuccessListener { barcodes ->
                                                val code = barcodes.firstOrNull()?.rawValue
                                                if (!code.isNullOrBlank() && scannedBarcodeFood?.first != code) {
                                                    viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                                                    scope.launch {
                                                        val res = barcodeLookup.lookup(code, currentOnlineState.value)
                                                        scannedBarcodeFood = code to res.food
                                                    }
                                                }
                                            }
                                            .addOnCompleteListener { imageProxy.close() }
                                    }
                                    ScannerMode.FOOD_ID -> {
                                        val bmp = runCatching { imageProxy.toBitmap() }.getOrNull()
                                        if (foodChips.isEmpty()) {
                                            foodChips = foodClassifier.classifyTop3(bmp, currentFoodsState.value)
                                        }
                                        imageProxy.close()
                                    }
                                    else -> {
                                        textRecognizer.process(inputImage)
                                            .addOnSuccessListener { visionText ->
                                                if (visionText.text.isBlank()) return@addOnSuccessListener
                                                when (activeMode) {
                                                    ScannerMode.LABEL_OCR -> {
                                                        val parsed = NutritionLabelParser.parseNutritionLabel(visionText)
                                                        if (parsed.kcalPerServing > 0 || parsed.proteinPerServing > 0) {
                                                            if (parsedLabel == null) viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                                                            parsedLabel = parsed
                                                        }
                                                    }
                                                    ScannerMode.SCALE_LCD -> {
                                                        val g = NutritionLabelParser.extractScaleGrams(visionText)
                                                        if (g != null && g != detectedScaleGrams) {
                                                            detectedScaleGrams = g
                                                            viewModel.soundEngine.play(BentoSound.SCALE_BEEP)
                                                        }
                                                    }
                                                    ScannerMode.RED_FLAGS -> {
                                                        redFlags = NutritionLabelParser.scanIngredientRedFlags(
                                                            visionText.text,
                                                            currentAllergensState.value
                                                        )
                                                    }
                                                    ScannerMode.MENU_RECEIPT -> {
                                                        val dishes = NutritionLabelParser.extractMenuDishes(visionText)
                                                        if (dishes.isNotEmpty()) menuDishes = dishes
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                            .addOnCompleteListener { imageProxy.close() }
                                    }
                                }
                            }

                            runCatching {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    }
                )

                // Animated Glowing Corner-Bracket Reticle + Sweeping OCR Laser
                ScannerReticleOverlay(
                    accentColor = bento.matcha,
                    reduceMotion = reduceMotion,
                    isScaleCrop = mode == ScannerMode.SCALE_LCD
                )
            }

            // Hint Pill at bottom of preview
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.62f)
            ) {
                Text(
                    text = mode.hint,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // Mode-Specific Interactive Results Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (mode) {
                ScannerMode.FOOD_ID -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (foodClassifier.isModelLoaded()) "LiteRT On-Device Top-3" else "Offline Food Quick-Match",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        ShimmerAiChip(
                            text = if (smartScanOnline) "Smart Scan: ON" else "Smart Scan (AI)",
                            onClick = {
                                smartScanOnline = !smartScanOnline
                                viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                if (smartScanOnline) {
                                    scope.launch {
                                        viewModel.repository.enqueueAiTask(
                                            OfflineAiQueueEntity(
                                                taskType = "SMART_SCAN_PHOTO",
                                                payloadText = "Mixed-plate photo queued for Layer 2 Gemini analysis"
                                            )
                                        )
                                        viewModel.showBanner("Smart Scan enabled (offline queue active if no internet).")
                                    }
                                }
                            }
                        )
                    }
                    val displayChips = foodChips.ifEmpty { foodClassifier.classifyTop3(null, foods) }
                    displayChips.forEach { pred ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = bento.cardBg)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(pred.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${(pred.confidence * 100).roundToInt()}% match", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                                }
                                Button(onClick = {
                                    pred.matchedFood?.let { f ->
                                        viewModel.logFoodWithScale(f, f.defaultServingG, "Lunch", "${f.defaultServingG.toInt()}g scan", "OCR")
                                    }
                                }) { Text("Log") }
                            }
                        }
                    }
                }

                ScannerMode.LABEL_OCR -> {
                    LabelOcrResultCard(
                        parsed = parsedLabel,
                        onLoadSample = {
                            parsedLabel = NutritionLabelParser.parseNutritionLines(
                                listOf(
                                    "Serving Size 35g",
                                    "Calories 140",
                                    "Total Fat 2g",
                                    "Saturated Fat 0.5g",
                                    "Total Carbohydrate 6g",
                                    "Dietary Fiber 1g",
                                    "Total Sugars 2g",
                                    "Protein 24g",
                                    "Sodium 180mg"
                                )
                            )
                            viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                        },
                        onSaveAndLog = { name, edited ->
                            scope.launch {
                                val entity = edited.toFoodItemEntity(name)
                                val id = viewModel.repository.saveFood(entity)
                                viewModel.logFoodWithScale(entity.copy(id = id), edited.servingSizeG, "Snack", "1 scanned serving", "OCR")
                                parsedLabel = null
                            }
                        }
                    )
                }

                ScannerMode.SCALE_LCD -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = bento.matchaContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Kitchen Scale LCD Reader", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = detectedScaleGrams?.let { "Detected: ${it.roundToInt()} g" } ?: "Point at digital scale display...",
                                style = MaterialTheme.typography.headlineSmall,
                                color = bento.matcha
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = detectedScaleGrams != null,
                                    onClick = {
                                        detectedScaleGrams?.let {
                                            viewModel.soundEngine.play(BentoSound.SCALE_BEEP)
                                            onScaleGramsCaptured(it)
                                        }
                                    }
                                ) { Text("Use in Kitchen Scale") }
                                OutlinedButton(onClick = {
                                    detectedScaleGrams = 185.0
                                    viewModel.soundEngine.play(BentoSound.SCALE_BEEP)
                                }) { Text("Simulate 185g") }
                            }
                        }
                    }
                }

                ScannerMode.RED_FLAGS -> {
                    val flags = redFlags
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = bento.cardBg)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Ingredient Red-Flag Check", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                TextButton(onClick = {
                                    redFlags = NutritionLabelParser.scanIngredientRedFlags(
                                        "Ingredients: Water, High Fructose Corn Syrup, Maltodextrin, Guarana Extract, Green Tea Extract, Peanuts",
                                        profile.customAllergensCsv
                                    )
                                    viewModel.soundEngine.play(BentoSound.WATCHOUT_ALERT)
                                }) { Text("Test Sample") }
                            }
                            if (flags == null) {
                                Text("Point at any 'Ingredients:' block to scan 100% offline.", style = MaterialTheme.typography.bodyMedium, color = bento.mutedText)
                            } else {
                                RedFlagRow("Hidden Added Sugars", flags.hiddenSugars, bento.peach)
                                RedFlagRow("Hidden Caffeine Sources", flags.hiddenCaffeine, bento.taro)
                                RedFlagRow("Your Allergens", flags.matchedAllergens, bento.berry)
                                if (flags.hiddenSugars.isEmpty() && flags.hiddenCaffeine.isEmpty() && flags.matchedAllergens.isEmpty()) {
                                    Text("Clean label! No red flags detected.", color = bento.matcha, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                ScannerMode.MENU_RECEIPT -> {
                    val remKcal = (todayState.targets.kcalTarget - todayState.totals.kcal).roundToInt()
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = bento.cardBg)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Menu / Receipt Picks ($remKcal kcal left)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                TextButton(onClick = {
                                    menuDishes = listOf("Chicken Inasal Pecho", "Grilled Bangus Belly", "Pork Sisig Platter", "Iced Americano")
                                    viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                                }) { Text("Sample Menu") }
                            }
                            menuDishes.forEach { dish ->
                                val matched = foods.firstOrNull {
                                    it.name.contains(dish.split(" ").first(), true) || dish.contains(it.name.split(" ").first(), true)
                                }
                                val estKcal = ((matched?.kcalPer100g ?: 180.0) * ((matched?.defaultServingG ?: 160.0) / 100.0)).roundToInt()
                                val unlocked = estKcal <= remKcal
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dish, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (unlocked) "UNLOCKED (~$estKcal kcal) • Fits today's budget"
                                            else "OVER BUDGET (~$estKcal kcal) • Ask for half rice / sauce on side",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (unlocked) bento.matcha else bento.berry
                                        )
                                    }
                                    if (matched != null) {
                                        FilledTonalButton(onClick = {
                                            viewModel.logFoodWithScale(matched, matched.defaultServingG, "Lunch", "Menu pick", "OCR")
                                        }) { Text("Log") }
                                    }
                                }
                            }
                        }
                    }
                }

                ScannerMode.BARCODE -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = bento.cardBg)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Offline-First Barcode Lookup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val pair = scannedBarcodeFood
                            if (pair == null) {
                                Text("Scan any barcode — checks local Room DB first, then caches Open Food Facts.", style = MaterialTheme.typography.bodyMedium, color = bento.mutedText)
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        val res = barcodeLookup.lookup("4800092110018", false)
                                        scannedBarcodeFood = "4800092110018" to res.food
                                        viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                                    }
                                }) { Text("Test Offline Barcode (Century Tuna)") }
                            } else {
                                Text("Code: ${pair.first}", style = MaterialTheme.typography.labelMedium, color = bento.mutedText)
                                val found = pair.second
                                if (found != null) {
                                    Text(found.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${found.kcalPer100g.roundToInt()} kcal • ${found.proteinPer100g.roundToInt()}g P per 100g", style = MaterialTheme.typography.bodyMedium)
                                    Button(onClick = {
                                        viewModel.logFoodWithScale(found, found.defaultServingG, "Snack", "Barcode scan", "OCR")
                                        scannedBarcodeFood = null
                                    }) { Text("Log ${found.defaultServingG.toInt()}g") }
                                } else {
                                    Text("Not found locally. Switch to Label OCR to save it permanently!", color = bento.peach)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerReticleOverlay(
    accentColor: Color,
    reduceMotion: Boolean,
    isScaleCrop: Boolean
) {
    val infinite = rememberInfiniteTransition(label = "ocr_laser")
    val beamPos by infinite.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val left = if (isScaleCrop) size.width * 0.22f else size.width * 0.12f
        val right = if (isScaleCrop) size.width * 0.78f else size.width * 0.88f
        val top = if (isScaleCrop) size.height * 0.26f else size.height * 0.14f
        val bottom = if (isScaleCrop) size.height * 0.72f else size.height * 0.84f
        val corner = 26f
        val stroke = 5f

        // 4 glowing corner brackets
        val brackets = listOf(
            Offset(left, top) to Offset(left + corner, top),
            Offset(left, top) to Offset(left, top + corner),
            Offset(right, top) to Offset(right - corner, top),
            Offset(right, top) to Offset(right, top + corner),
            Offset(left, bottom) to Offset(left + corner, bottom),
            Offset(left, bottom) to Offset(left, bottom - corner),
            Offset(right, bottom) to Offset(right - corner, bottom),
            Offset(right, bottom) to Offset(right, bottom - corner)
        )
        brackets.forEach { (s, e) ->
            drawLine(accentColor, start = s, end = e, strokeWidth = stroke, cap = StrokeCap.Round)
        }

        // Smooth sweeping OCR laser beam
        if (!reduceMotion) {
            val y = top + (bottom - top) * ((beamPos - 0.18f) / 0.64f).coerceIn(0f, 1f)
            drawLine(
                color = accentColor.copy(alpha = 0.85f),
                start = Offset(left + 8f, y),
                end = Offset(right - 8f, y),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun LabelOcrResultCard(
    parsed: ParsedNutritionLabel?,
    onLoadSample: () -> Unit,
    onSaveAndLog: (String, ParsedNutritionLabel) -> Unit
) {
    val bento = LocalBentoColors.current
    var foodName by remember(parsed) { mutableStateOf("Scanned Protein Bar") }
    var servingText by remember(parsed) { mutableStateOf(parsed?.servingSizeG?.roundToInt()?.toString() ?: "100") }
    var kcalText by remember(parsed) { mutableStateOf(parsed?.kcalPerServing?.roundToInt()?.toString() ?: "0") }
    var proteinText by remember(parsed) { mutableStateOf(parsed?.proteinPerServing?.roundToInt()?.toString() ?: "0") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bento.cardBg)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Nutrition Label OCR (Auto per-100g)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = onLoadSample) { Text("Test Sample") }
            }
            if (parsed == null) {
                Text("Point at any Nutrition / Supplement Facts table. Bounding-box alignment converts it to per-100g automatically.", style = MaterialTheme.typography.bodyMedium, color = bento.mutedText)
            } else {
                OutlinedTextField(value = foodName, onValueChange = { foodName = it }, label = { Text("Food / Supp Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = servingText, onValueChange = { servingText = it }, label = { Text("Serving (g)") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = kcalText, onValueChange = { kcalText = it }, label = { Text("kcal") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = proteinText, onValueChange = { proteinText = it }, label = { Text("Protein (g)") }, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        val updated = parsed.copy(
                            servingSizeG = servingText.toDoubleOrNull() ?: 100.0,
                            kcalPerServing = kcalText.toDoubleOrNull() ?: 0.0,
                            proteinPerServing = proteinText.toDoubleOrNull() ?: 0.0
                        )
                        onSaveAndLog(foodName, updated)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Permanently to Room & Log") }
            }
        }
    }
}

@Composable
private fun RedFlagRow(title: String, items: List<String>, color: Color) {
    if (items.isNotEmpty()) {
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = color)
            Text(items.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
