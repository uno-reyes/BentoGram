package com.bentogram.app.ui.screens.supps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bentogram.app.data.local.room.SupplementEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.domain.audio.SupplementReminderScheduler
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.theme.LocalBentoColors
import kotlin.math.roundToInt

/**
 * Supplements Tab ("Supps"):
 * - Two Modes: Powders (Food Scale grams) & Pills/Liquids (1-Tap Daily Stack Checklist)
 * - Combined Daily Totals & Upper-Limit Safety Warnings (Caffeine, Sodium, Iron, Vitamin D)
 * - Tub & Bottle Inventory Countdown with <= 5-day low-stock alert & 1-tap Refill
 * - Smart Timing Reminders (With Meal, Pre-Workout, Anytime)
 */
@Composable
fun SupplementsScreen(viewModel: MainViewModel) {
    val bento = LocalBentoColors.current
    val context = LocalContext.current
    val supplements by viewModel.supplementsFlow.collectAsState()
    val todayState by viewModel.todayUiState.collectAsState()

    var selectedTimingFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var powderToWeigh by remember { mutableStateOf<SupplementEntity?>(null) }

    val loggedSuppIdsToday = remember(todayState.todaySuppLogs) {
        todayState.todaySuppLogs.map { it.supplementId }.toSet()
    }

    val filtered = remember(supplements, selectedTimingFilter) {
        if (selectedTimingFilter == "ALL") supplements
        else supplements.filter { it.timingTag == selectedTimingFilter }
    }
    val pills = filtered.filter { it.mode == "PILL" }
    val powders = filtered.filter { it.mode == "POWDER" }

    // Safety upper-limit checks (food + supps combined)
    val safetyWarnings = buildList {
        if (todayState.totals.caffeineMg > todayState.targets.caffeineCapMg) {
            add("Caffeine (${todayState.totals.caffeineMg.roundToInt()}mg) exceeded ${todayState.targets.caffeineCapMg}mg cap.")
        }
        if (todayState.totals.sodiumMg > todayState.targets.sodiumCapMg) {
            add("Sodium (${todayState.totals.sodiumMg.roundToInt()}mg) exceeded ${todayState.targets.sodiumCapMg}mg cap.")
        }
        if (todayState.totals.ironMg > 45.0) {
            add("Iron (${todayState.totals.ironMg.roundToInt()}mg) above 45mg daily upper limit.")
        }
        if (todayState.totals.vitDMcg > 100.0) {
            add("Vitamin D (${todayState.totals.vitDMcg.roundToInt()}mcg) above 100mcg (4000 IU) upper limit.")
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("My Supplement Stack", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Merged into Today's rings • Auto-tracks tub inventory",
                        style = MaterialTheme.typography.labelMedium,
                        color = bento.mutedText
                    )
                }
                FilledTonalButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // Combined Safety Upper-Limit Warning Banner
        if (safetyWarnings.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = bento.berryContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Upper-Limit Safety Notice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = bento.berry)
                        safetyWarnings.forEach { w ->
                            Text("• $w", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Smart Timing Filter Chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL" to "All", "WITH_MEAL" to "With Meal", "PRE_WORKOUT" to "Pre-Workout", "ANYTIME" to "Anytime").forEach { (key, lbl) ->
                    FilterChip(
                        selected = selectedTimingFilter == key,
                        onClick = {
                            selectedTimingFilter = key
                            viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        // Section A: Pills & Liquids — 1-Tap Daily Stack Checklist
        item {
            Text("Pills & Liquids — 1-Tap Daily Stack", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = bento.taro)
        }
        items(pills, key = { it.id }) { supp ->
            val checkedToday = supp.id in loggedSuppIdsToday
            val daysLeft = if (supp.dailyDoseAmount > 0) (supp.totalRemaining / supp.dailyDoseAmount).roundToInt() else 99
            val isLowStock = daysLeft <= 5

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (checkedToday) bento.matchaContainer.copy(alpha = 0.6f) else bento.cardBg
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checkedToday,
                        onCheckedChange = {
                            if (!checkedToday) {
                                viewModel.logSupplement(supp, supp.servingAmount)
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(supp.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${supp.servingAmount.roundToInt()} ${supp.unit} • ${supp.timingTag.replace("_", " ")} • ${supp.totalRemaining.roundToInt()} left (~${daysLeft}d)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLowStock) bento.berry else bento.mutedText
                        )
                        if (isLowStock) {
                            Text("Low bottle alert! Restock soon.", style = MaterialTheme.typography.labelSmall, color = bento.berry, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = {
                        SupplementReminderScheduler.scheduleDailyReminder(context, supp.name, supp.timingTag)
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        viewModel.showBanner("Reminder set for ${supp.name} (${supp.timingTag.replace("_", " ")})")
                    }) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = "Remind", tint = bento.taro)
                    }
                    if (isLowStock) {
                        TextButton(onClick = { viewModel.refillSupplement(supp, 30.0) }) {
                            Text("Refill")
                        }
                    }
                }
            }
        }

        // Section B: Powders — Food Scale Grams Mode
        item {
            Spacer(Modifier.height(4.dp))
            Text("Powders — Kitchen Scale Grams", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = bento.matcha)
        }
        items(powders, key = { it.id }) { supp ->
            val daysLeft = if (supp.dailyDoseAmount > 0) (supp.totalRemaining / supp.dailyDoseAmount).roundToInt() else 99
            val isLowStock = daysLeft <= 5
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(supp.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Scoop: ${supp.servingAmount.roundToInt()}g • P ${supp.proteinPerServing.roundToInt()}g • Caf ${supp.caffeineMgPerServing.roundToInt()}mg",
                            style = MaterialTheme.typography.labelSmall,
                            color = bento.mutedText
                        )
                        Text(
                            "Tub left: ${supp.totalRemaining.roundToInt()}g (~${daysLeft} days) • ${supp.timingTag.replace("_", " ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLowStock) bento.berry else bento.matcha
                        )
                    }
                    FilledTonalButton(onClick = {
                        powderToWeigh = supp
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                    }) {
                        Icon(Icons.Rounded.Scale, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Weigh")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // Weigh Powder Dialog
    if (powderToWeigh != null) {
        val supp = powderToWeigh!!
        var gramsText by remember(supp) { mutableStateOf(supp.servingAmount.roundToInt().toString()) }
        val g = gramsText.toDoubleOrNull() ?: 0.0
        val factor = if (supp.servingAmount > 0) g / supp.servingAmount else 1.0

        AlertDialog(
            onDismissRequest = { powderToWeigh = null },
            title = { Text("Weigh ${supp.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gramsText,
                        onValueChange = { gramsText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Scale Weight (g)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Text(
                        "Computed: ${(supp.kcalPerServing * factor).roundToInt()} kcal • ${(supp.proteinPerServing * factor).roundToInt()}g P • ${(supp.caffeineMgPerServing * factor).roundToInt()}mg Caffeine",
                        style = MaterialTheme.typography.bodyMedium,
                        color = bento.matcha
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (g > 0) {
                        viewModel.logSupplement(supp, g)
                        powderToWeigh = null
                    }
                }) { Text("Confirm & Log") }
            },
            dismissButton = { TextButton(onClick = { powderToWeigh = null }) { Text("Cancel") } }
        )
    }

    // Add New Supplement Dialog
    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var isPowder by remember { mutableStateOf(true) }
        var serving by remember { mutableStateOf("30") }
        var remaining by remember { mutableStateOf("900") }
        var protein by remember { mutableStateOf("24") }
        var caffeine by remember { mutableStateOf("0") }
        var timing by remember { mutableStateOf("ANYTIME") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Supplement") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isPowder, onClick = { isPowder = true }, label = { Text("Powder (g)") })
                        FilterChip(selected = !isPowder, onClick = { isPowder = false }, label = { Text("Pill / Liquid") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = serving, onValueChange = { serving = it }, label = { Text("Dose") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = remaining, onValueChange = { remaining = it }, label = { Text("Tub/Bottle") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = protein, onValueChange = { protein = it }, label = { Text("Protein (g)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = caffeine, onValueChange = { caffeine = it }, label = { Text("Caffeine (mg)") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WITH_MEAL", "PRE_WORKOUT", "ANYTIME").forEach { t ->
                            FilterChip(selected = timing == t, onClick = { timing = t }, label = { Text(t.replace("_", " "), style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val s = serving.toDoubleOrNull() ?: 1.0
                        val rem = remaining.toDoubleOrNull() ?: 30.0
                        val p = protein.toDoubleOrNull() ?: 0.0
                        val caf = caffeine.toDoubleOrNull() ?: 0.0
                        viewModel.addSupplement(
                            SupplementEntity(
                                name = name.trim(),
                                mode = if (isPowder) "POWDER" else "PILL",
                                servingAmount = s,
                                unit = if (isPowder) "g" else "cap",
                                totalRemaining = rem,
                                dailyDoseAmount = s,
                                timingTag = timing,
                                kcalPerServing = p * 4.0,
                                proteinPerServing = p,
                                caffeineMgPerServing = caf,
                                isCreatine = name.contains("creatine", true)
                            )
                        )
                        showAddDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
