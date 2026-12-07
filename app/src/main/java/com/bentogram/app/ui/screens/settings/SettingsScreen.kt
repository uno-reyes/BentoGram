package com.bentogram.app.ui.screens.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.theme.LocalBentoColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenProfileSetup: () -> Unit = {}
) {
    val profile by viewModel.profileFlow.collectAsState()
    val bento = LocalBentoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKeyText by remember { mutableStateOf(viewModel.getGeminiApiKey()) }
    var allergensText by remember(profile.customAllergensCsv) { mutableStateOf(profile.customAllergensCsv) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.repository.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                viewModel.showBanner("Exported full BentoGram JSON backup!")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.repository.exportLogsCsv()
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                viewModel.showBanner("Exported food logs CSV!")
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                val ok = if (text != null) viewModel.repository.importBackupJson(text) else false
                viewModel.showBanner(if (ok) "Backup restored!" else "Could not import backup JSON.")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Settings & Sound Studio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }

        // My Profile & Goals Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val exactAge = com.bentogram.app.domain.calculators.BodyMetricsEngine.effectiveAge(profile)
                        val bdayStr = profile.birthDateEpochDay?.let {
                            " • Born ${java.time.LocalDate.ofEpochDay(it).format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy"))}"
                        }.orEmpty()
                        Text("${profile.name} • ${profile.sex} • $exactAge yrs$bdayStr", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${String.format("%.1f", profile.currentWeightKg)} kg → ${String.format("%.1f", profile.targetWeightKg)} kg • ${profile.heightCm.toInt()} cm • ${profile.goalMode.replace("_", " ")}",
                            style = MaterialTheme.typography.labelMedium,
                            color = bento.mutedText
                        )
                    }
                    FilledTonalButton(onClick = {
                        viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                        onOpenProfileSetup()
                    }) { Text("Edit Profile") }
                }
            }
        }

        // Demo Data Card (Load AND Unload / Clear!)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.matchaContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (profile.isDemoDataLoaded) "Demo Data (Currently Active)" else "Instant 30-Day Demo Data",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Populates 30 days of realistic weight logs, meals, caffeine, hydration, supplements, bowls, and recipes. You can unload it anytime without losing your food catalog.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.loadDemoData() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load Demo")
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearDemoData() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = bento.berry)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Unload / Clear")
                        }
                    }
                }
            }
        }

        // Cozy Sound Effects Studio
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cozy Sound Effects (BentoSoundEngine)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Sound Effects", style = MaterialTheme.typography.bodyLarge)
                            Text("Auto-mutes in Silent, Vibrate, DND & calls", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        Switch(
                            checked = profile.sfxEnabled,
                            onCheckedChange = { checked ->
                                viewModel.updateProfile { it.copy(sfxEnabled = checked) }
                            }
                        )
                    }
                    Text("SFX Volume: ${(profile.sfxVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = profile.sfxVolume,
                        onValueChange = { v ->
                            viewModel.soundEngine.volume = v
                            viewModel.updateProfile { it.copy(sfxVolume = v) }
                        },
                        valueRange = 0f..1f
                    )
                    Text("Test Sounds Preview Panel", style = MaterialTheme.typography.labelLarge, color = bento.matcha)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BentoSound.entries.forEach { sfx ->
                            AssistChip(
                                onClick = { viewModel.soundEngine.play(sfx) },
                                label = { Text(sfx.displayName, style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                }
            }
        }

        // Weight-Loss Coaching Techniques Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Weight-Loss Techniques", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Weekly Calorie Banking", style = MaterialTheme.typography.bodyLarge)
                            Text("Banks weekday savings into a Weekend Bento Bank", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        Switch(
                            checked = profile.weeklyBankingEnabled,
                            onCheckedChange = { checked ->
                                viewModel.updateProfile { it.copy(weeklyBankingEnabled = checked) }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Intermittent Fasting (Kitchen Closed)", style = MaterialTheme.typography.bodyLarge)
                            Text("Window: ${profile.eatingWindowStartHour}:00–${profile.eatingWindowEndHour}:00 • Zero-cal drinks stay unlocked", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        Switch(
                            checked = profile.fastingEnabled,
                            onCheckedChange = { checked ->
                                viewModel.updateProfile { it.copy(fastingEnabled = checked) }
                            }
                        )
                    }
                    if (profile.fastingEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = profile.eatingWindowStartHour == 12 && profile.eatingWindowEndHour == 20,
                                onClick = { viewModel.updateProfile { it.copy(eatingWindowStartHour = 12, eatingWindowEndHour = 20) } },
                                label = { Text("16:8 (12–8 PM)") }
                            )
                            FilterChip(
                                selected = profile.eatingWindowStartHour == 10 && profile.eatingWindowEndHour == 20,
                                onClick = { viewModel.updateProfile { it.copy(eatingWindowStartHour = 10, eatingWindowEndHour = 20) } },
                                label = { Text("14:10 (10–8 PM)") }
                            )
                        }
                    }
                    Text("NEAT Step Floor: ${profile.stepFloorTarget} steps/day", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7500, 8000, 10000).forEach { target ->
                            FilterChip(
                                selected = profile.stepFloorTarget == target,
                                onClick = { viewModel.updateProfile { it.copy(stepFloorTarget = target) } },
                                label = { Text("$target") }
                            )
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily Weigh-In & Protein Reminders", style = MaterialTheme.typography.bodyLarge)
                            Text("7:30 AM Morning Weigh-In + 7:30 PM Protein Check", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        FilledTonalButton(onClick = {
                            com.bentogram.app.domain.audio.DailyCheckInReminderScheduler.scheduleDailyReminders(context)
                            viewModel.soundEngine.play(BentoSound.SUPP_CHECK)
                            viewModel.showBanner("Scheduled 7:30 AM Weigh-In & 7:30 PM Protein reminders!")
                        }) { Text("Enable") }
                    }
                }
            }
        }

        // Appearance & Accessibility
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme & Motion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SYSTEM", "LIGHT", "DARK").forEach { mode ->
                            FilterChip(
                                selected = profile.darkModePref == mode,
                                onClick = {
                                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                                    viewModel.updateProfile { it.copy(darkModePref = mode) }
                                },
                                label = { Text(mode) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Reduce Motion", style = MaterialTheme.typography.bodyLarge)
                            Text("Disables idle mascot loops & spring animations", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                        }
                        Switch(
                            checked = profile.reduceMotion,
                            onCheckedChange = { checked ->
                                viewModel.updateProfile { it.copy(reduceMotion = checked) }
                            }
                        )
                    }
                }
            }
        }

        // Hybrid AI Router (Layer 2 Optional Free Gemini API)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Hybrid AI (Optional Free Gemini API)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "100% optional. Leave blank to stay strictly offline. Stored securely via EncryptedSharedPreferences.",
                        style = MaterialTheme.typography.labelSmall,
                        color = bento.mutedText
                    )
                    OutlinedTextField(
                        value = apiKeyText,
                        onValueChange = { apiKeyText = it },
                        label = { Text("Gemini API Key (Optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Online AI Layer 2")
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = profile.onlineAiEnabled,
                                onCheckedChange = { checked ->
                                    viewModel.updateProfile { it.copy(onlineAiEnabled = checked) }
                                }
                            )
                        }
                        Button(onClick = {
                            viewModel.saveGeminiApiKey(apiKeyText)
                            viewModel.showBanner("Gemini API key saved securely.")
                        }) { Text("Save Key") }
                    }
                }
            }
        }

        // Allergens & Watch-Out Bedtime
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Allergens & Sleep Cutoff", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = allergensText,
                        onValueChange = {
                            allergensText = it
                            viewModel.updateProfile { p -> p.copy(customAllergensCsv = it) }
                        },
                        label = { Text("Custom Allergens (comma-separated)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text(
                        "Bedtime: ${String.format("%02d:%02d", profile.bedtimeHour, profile.bedtimeMinute)} • Caffeine Cap: ${profile.caffeineCapMg}mg • Sodium Cap: ${profile.sodiumCapMg}mg",
                        style = MaterialTheme.typography.labelMedium,
                        color = bento.mutedText
                    )
                }
            }
        }

        // 1-Tap Local Backup & Export (SAF)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Local Backup & Export", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { exportJsonLauncher.launch("bentogram_backup.json") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Export JSON") }
                        FilledTonalButton(
                            onClick = { exportCsvLauncher.launch("bentogram_logs.csv") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Export CSV") }
                    }
                    OutlinedButton(
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Import JSON Backup") }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
