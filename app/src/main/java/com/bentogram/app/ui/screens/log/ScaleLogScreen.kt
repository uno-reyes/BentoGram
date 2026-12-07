package com.bentogram.app.ui.screens.log

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bentogram.app.data.local.room.BowlPresetEntity
import com.bentogram.app.data.local.room.FoodItemEntity
import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.calculators.NutritionCalculator
import com.bentogram.app.domain.calculators.ParsedMealItem
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.components.BentoBounceSurface
import com.bentogram.app.ui.components.RollingOdometerNumber
import com.bentogram.app.ui.components.SmilingOnigiriOnScale
import com.bentogram.app.ui.theme.LocalBentoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Kitchen-Scale Gram Engine + Tare/Cumulative Plating + Bowl Presets +
 * No-Scale Visual Portions + Raw<->Cooked Converter + Batch Pot Yield Splitter +
 * Taglish Voice/Text Quick-Log.
 */
@Composable
fun ScaleLogScreen(
    viewModel: MainViewModel,
    initialGramsFromScanner: Double? = null,
    onOpenScanner: (() -> Unit)? = null
) {
    val bento = LocalBentoColors.current
    val scope = rememberCoroutineScope()
    val query by viewModel.foodSearchQuery.collectAsState()
    val foods by viewModel.foodsFlow.collectAsState()
    val bowlPresets by viewModel.bowlPresetsFlow.collectAsState()

    var selectedFood by remember { mutableStateOf<FoodItemEntity?>(null) }
    var gramsInput by remember { mutableStateOf("150") }
    var mealType by remember { mutableStateOf("Lunch") }
    var activeTareOffset by remember { mutableStateOf(0.0) }
    var activeBowlName by remember { mutableStateOf<String?>(null) }
    var isCookedMode by remember { mutableStateOf(true) }
    var scaleDip by remember { mutableStateOf(0f) }

    // Dialogs
    var showAddBowlDialog by remember { mutableStateOf(false) }
    var showBatchSplitter by remember { mutableStateOf(false) }
    var showTaglishSheet by remember { mutableStateOf(false) }
    var taglishInput by remember { mutableStateOf("") }
    var parsedItems by remember { mutableStateOf<List<ParsedMealItem>>(emptyList()) }

    // Cumulative plate queue
    var plateItems by remember { mutableStateOf<List<Pair<FoodItemEntity, Double>>>(emptyList()) }

    LaunchedEffect(initialGramsFromScanner) {
        if (initialGramsFromScanner != null && initialGramsFromScanner > 0.0) {
            gramsInput = initialGramsFromScanner.roundToInt().toString()
        }
    }

    // SpeechRecognizer launcher for Taglish Voice Quick-Log
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                taglishInput = spoken
                showTaglishSheet = true
                scope.launch { parsedItems = viewModel.parseTaglishOffline(spoken) }
            }
        }
    }

    val rawGrams = gramsInput.toDoubleOrNull() ?: 0.0
    val netGrams = (rawGrams - activeTareOffset).coerceAtLeast(0.0)

    LaunchedEffect(gramsInput) {
        if (rawGrams > 0) {
            scaleDip = 1f
            delay(180)
            scaleDip = 0f
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Top Action Bar: Voice Taglish, Batch Pot Splitter, 4-Mode Scanner
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say e.g. '180g rice, 2 boiled eggs, iced 3-in-1 coffee'")
                        }
                        try {
                            voiceLauncher.launch(intent)
                        } catch (_: Throwable) {
                            showTaglishSheet = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Voice Log", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        showTaglishSheet = true
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Taglish", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        showBatchSplitter = true
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.SoupKitchen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pot Split", maxLines = 1)
                }
            }
        }

        // Saved Bowl & Plate Tare Presets
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bowl & Plate Tare Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showAddBowlDialog = true }) {
                            Text("+ Add Bowl")
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = activeTareOffset == 0.0,
                                onClick = {
                                    activeTareOffset = 0.0
                                    activeBowlName = null
                                    viewModel.soundEngine.play(BentoSound.TARE_CLICK)
                                },
                                label = { Text("Zero (0g)") }
                            )
                        }
                        items(bowlPresets, key = { it.id }) { bowl ->
                            FilterChip(
                                selected = activeBowlName == bowl.name,
                                onClick = {
                                    activeTareOffset = bowl.tareGrams
                                    activeBowlName = bowl.name
                                    viewModel.soundEngine.play(BentoSound.TARE_CLICK)
                                },
                                label = { Text("${bowl.name} (-${bowl.tareGrams.toInt()}g)") }
                            )
                        }
                    }
                }
            }
        }

        // Active Kitchen-Scale Weigher Card when a food is selected
        if (selectedFood != null) {
            item {
                val food = selectedFood!!
                val scaled = NutritionCalculator.scaleFood(food, netGrams)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = bento.matchaContainer.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SmilingOnigiriOnScale(size = 64.dp, scaleDipAmount = scaleDip)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(food.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${food.verificationTag} • ${food.kcalPer100g.roundToInt()} kcal / 100g",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = bento.mutedText
                                )
                            }
                            IconButton(onClick = { selectedFood = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close")
                            }
                        }

                        // Scale weight input + live odometer kcal
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = gramsInput,
                                onValueChange = { gramsInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text(if (activeTareOffset > 0) "Gross Weight (g)" else "Scale Weight (g)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                RollingOdometerNumber(
                                    value = scaled.kcal.roundToInt(),
                                    suffix = "kcal",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    "P ${scaled.protein.roundToInt()}g • C ${scaled.carbs.roundToInt()}g • F ${scaled.fat.roundToInt()}g",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = bento.mutedText
                                )
                            }
                        }

                        if (activeTareOffset > 0) {
                            Text(
                                "Net food weight: ${netGrams.roundToInt()}g (${rawGrams.roundToInt()}g − ${activeTareOffset.roundToInt()}g ${activeBowlName})",
                                style = MaterialTheme.typography.labelMedium,
                                color = bento.matcha
                            )
                        }

                        // No-Scale Visual Portion Fallback Chips
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                food.visualPortionLabel to food.defaultServingG,
                                "1 cup" to 150.0,
                                "1 palm" to 120.0,
                                "1 piece" to 60.0
                            ).distinctBy { it.first }.take(4).forEach { (lbl, g) ->
                                AssistChip(
                                    onClick = {
                                        gramsInput = g.roundToInt().toString()
                                        viewModel.soundEngine.play(BentoSound.SCALE_BEEP)
                                    },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        // 1-Tap Raw <-> Cooked Converter (when applicable)
                        if (food.rawToCookedRatio != 1.0) {
                            AssistChip(
                                onClick = {
                                    isCookedMode = !isCookedMode
                                    val converted = NutritionCalculator.convertRawCooked(
                                        grams = netGrams,
                                        ratio = food.rawToCookedRatio,
                                        toCooked = isCookedMode
                                    )
                                    gramsInput = converted.roundToInt().toString()
                                    viewModel.soundEngine.play(BentoSound.TARE_CLICK)
                                },
                                leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = {
                                    Text(
                                        if (isCookedMode) "Converted to Cooked (${food.rawToCookedRatio}x) — Tap for Raw"
                                        else "Converted to Raw — Tap for Cooked (${food.rawToCookedRatio}x)"
                                    )
                                }
                            )
                        }

                        // Meal Type selector
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Breakfast", "Lunch", "Dinner", "Snack", "Drink").forEach { m ->
                                FilterChip(
                                    selected = mealType == m,
                                    onClick = { mealType = m },
                                    label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        // Action Buttons: Log Now + Add Next Item (Tare)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (netGrams > 0) {
                                        plateItems = plateItems + (food to netGrams)
                                        activeTareOffset = rawGrams // Cumulative Tare!
                                        activeBowlName = "Cumulative Plate"
                                        selectedFood = null
                                        viewModel.soundEngine.play(BentoSound.TARE_CLICK)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Add Next (Tare)")
                            }
                            BentoBounceSurface(
                                onClick = {
                                    if (netGrams > 0) {
                                        viewModel.soundEngine.play(BentoSound.SCALE_BEEP)
                                        viewModel.logFoodWithScale(food, netGrams, mealType, "${netGrams.roundToInt()}g scale")
                                        selectedFood = null
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                color = bento.matcha,
                                contentColor = Color.White
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Confirm & Log", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cumulative Plate Banner
        if (plateItems.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = bento.peachContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Cumulative Plate (${plateItems.size} items)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        plateItems.forEach { (f, g) ->
                            Text("• ${f.name} — ${g.roundToInt()}g", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                plateItems = emptyList()
                                activeTareOffset = 0.0
                                activeBowlName = null
                            }) { Text("Clear") }
                            Button(onClick = {
                                plateItems.forEach { (f, g) ->
                                    viewModel.logFoodWithScale(f, g, mealType, "${g.roundToInt()}g plate")
                                }
                                plateItems = emptyList()
                                activeTareOffset = 0.0
                                activeBowlName = null
                            }) { Text("Log Whole Plate") }
                        }
                    }
                }
            }
        }

        // Food Search Bar
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.setFoodSearchQuery(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search 100+ offline & Filipino foods (kanin, manok, adobo...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setFoodSearchQuery("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                singleLine = true
            )
        }

        // Food Catalog List
        items(foods.take(50), key = { it.id }) { food ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        selectedFood = food
                        gramsInput = food.defaultServingG.roundToInt().toString()
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(food.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        val sub = buildString {
                            if (food.localName.isNotBlank()) append("${food.localName} • ")
                            append("${food.category} • ${food.verificationTag}")
                        }
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "${food.kcalPer100g.roundToInt()} kcal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = bento.matcha
                        )
                        Text(
                            "P ${food.proteinPer100g.roundToInt()}g / 100g",
                            style = MaterialTheme.typography.labelSmall,
                            color = bento.mutedText
                        )
                    }
                }
            }
        }
    }

    // Add Bowl Preset Dialog
    if (showAddBowlDialog) {
        var name by remember { mutableStateOf("") }
        var tare by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBowlDialog = false },
            title = { Text("Save Bowl / Plate Tare") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Container Name (e.g. Blue Bowl)") })
                    OutlinedTextField(
                        value = tare,
                        onValueChange = { tare = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Empty Weight (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val g = tare.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && g > 0) {
                        viewModel.saveBowlPreset(name.trim(), g)
                        showAddBowlDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddBowlDialog = false }) { Text("Cancel") } }
        )
    }

    // Batch Recipe Yield Splitter Dialog
    if (showBatchSplitter) {
        var potName by remember { mutableStateOf("Home-cooked Pot") }
        var totalKcal by remember { mutableStateOf("1400") }
        var totalProtein by remember { mutableStateOf("120") }
        var finalCookedG by remember { mutableStateOf("950") }
        var myServingG by remember { mutableStateOf("240") }

        val split = NutritionCalculator.splitBatchServing(
            totalPotKcal = totalKcal.toDoubleOrNull() ?: 0.0,
            totalPotProtein = totalProtein.toDoubleOrNull() ?: 0.0,
            totalPotCarbs = 0.0,
            totalPotFat = 0.0,
            totalPotSodiumMg = 0.0,
            finalCookedPotGrams = finalCookedG.toDoubleOrNull() ?: 1.0,
            servingGrams = myServingG.toDoubleOrNull() ?: 0.0
        )

        AlertDialog(
            onDismissRequest = { showBatchSplitter = false },
            title = { Text("Batch Pot Yield Splitter") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = potName, onValueChange = { potName = it }, label = { Text("Dish Name") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = totalKcal, onValueChange = { totalKcal = it }, label = { Text("Pot kcal") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = totalProtein, onValueChange = { totalProtein = it }, label = { Text("Pot P(g)") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = finalCookedG, onValueChange = { finalCookedG = it }, label = { Text("Cooked Pot (g)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = myServingG, onValueChange = { myServingG = it }, label = { Text("My Bowl (g)") }, modifier = Modifier.weight(1f))
                    }
                    Text(
                        "Your serving: ${split.kcal.roundToInt()} kcal • ${split.protein.roundToInt()}g Protein",
                        style = MaterialTheme.typography.titleSmall,
                        color = bento.matcha
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.logDirectEntry(
                        FoodLogEntity(
                            dateEpochDay = 0L,
                            mealType = mealType,
                            foodName = potName.ifBlank { "Batch Meal" },
                            grams = split.grams,
                            portionLabel = "${split.grams.roundToInt()}g pot split",
                            kcal = split.kcal,
                            protein = split.protein,
                            carbs = 0.0,
                            fat = 0.0,
                            source = "SCALE"
                        )
                    )
                    showBatchSplitter = false
                }) { Text("Log Serving") }
            },
            dismissButton = { TextButton(onClick = { showBatchSplitter = false }) { Text("Cancel") } }
        )
    }

    // Taglish Quick-Log Confirmation Dialog
    if (showTaglishSheet) {
        AlertDialog(
            onDismissRequest = { showTaglishSheet = false },
            title = { Text("Taglish / English Quick-Log") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = taglishInput,
                        onValueChange = {
                            taglishInput = it
                            scope.launch { parsedItems = viewModel.parseTaglishOffline(it) }
                        },
                        label = { Text("e.g. 180g rice, 2 boiled eggs, 1 scoop whey") },
                        minLines = 2
                    )
                    if (parsedItems.isNotEmpty()) {
                        Text("Matched offline:", style = MaterialTheme.typography.labelLarge, color = bento.matcha)
                        parsedItems.forEach { item ->
                            val label = item.matchedFood?.name ?: "Unmatched (${item.rawPhrase})"
                            Text("• $label — ${item.grams.roundToInt()}g", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedItems.any { it.matchedFood != null },
                    onClick = {
                        parsedItems.forEach { item ->
                            item.matchedFood?.let { f ->
                                viewModel.logFoodWithScale(f, item.grams, mealType, item.portionNote, "VOICE")
                            }
                        }
                        taglishInput = ""
                        parsedItems = emptyList()
                        showTaglishSheet = false
                    }
                ) { Text("Log All") }
            },
            dismissButton = { TextButton(onClick = { showTaglishSheet = false }) { Text("Close") } }
        )
    }
}
