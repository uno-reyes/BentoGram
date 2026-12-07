package com.bentogram.app.domain.ai

import android.util.Base64
import com.bentogram.app.data.local.SecurePrefs
import com.bentogram.app.data.local.room.FoodItemEntity
import com.bentogram.app.data.local.room.FoodLogEntity
import com.bentogram.app.data.local.room.UserProfileEntity
import com.bentogram.app.data.local.room.WeightLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import kotlin.math.roundToInt

data class TrendInsight(
    val title: String,
    val detail: String,
    val severity: String, // INFO, POSITIVE, WARNING
    val source: String // OFFLINE_ENGINE or GEMINI_API
)

data class FoodNutrientEstimate(
    val foodName: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fiber: Double,
    val sugar: Double,
    val fat: Double,
    val satFat: Double,
    val sodiumMg: Double,
    val caffeineMg: Double,
    val potassiumMg: Double,
    val ironMg: Double,
    val calciumMg: Double,
    val vitCMg: Double,
    val sourceBadge: String // "From Your History", "Verified Offline DB", "Gemini AI Estimate", "Smart Offline Estimate"
)

/**
 * 2-Layer Hybrid AI Router:
 * - Layer 1 (100% Offline, Instant Default): Rich rule-based Trend Detective, local parsers, local math.
 * - Layer 2 (Optional Free Gemini Developer API): Enhances Trend Detective, Fridge Recipes, & queued scans
 *   when online & API key is configured, with zero crashes when blank or offline.
 */
class AiRouter(private val securePrefs: SecurePrefs) {

    fun hasOnlineKey(): Boolean = securePrefs.getGeminiApiKey().isNotBlank()

    /**
     * Simple "Name + Weight -> Macros & Micros" resolver:
     * 1. Checks user's past Food History first (exact or substring match)
     * 2. Checks local 106+ verified Room Food Catalog
     * 3. Uses optional Layer 2 Gemini API if online & key set
     * 4. Graceful smart offline nutrient heuristic fallback (zero crashes, 100% offline!)
     */
    suspend fun estimateFoodByNameAndWeight(
        foodName: String,
        grams: Double,
        historyLogs: List<FoodLogEntity>,
        catalog: List<FoodItemEntity>,
        allowOnline: Boolean
    ): FoodNutrientEstimate {
        val cleanName = foodName.trim()
        val g = grams.coerceAtLeast(1.0)

        // 1. Check Past History first!
        val histMatch = historyLogs.firstOrNull {
            it.grams > 0 && (it.foodName.equals(cleanName, true) || it.foodName.contains(cleanName, true))
        }
        if (histMatch != null) {
            val scale = g / histMatch.grams
            return FoodNutrientEstimate(
                foodName = histMatch.foodName,
                grams = g,
                kcal = histMatch.kcal * scale,
                protein = histMatch.protein * scale,
                carbs = histMatch.carbs * scale,
                fiber = histMatch.fiber * scale,
                sugar = histMatch.sugar * scale,
                fat = histMatch.fat * scale,
                satFat = histMatch.satFat * scale,
                sodiumMg = histMatch.sodiumMg * scale,
                caffeineMg = histMatch.caffeineMg * scale,
                potassiumMg = 180.0 * (g / 100.0),
                ironMg = 1.2 * (g / 100.0),
                calciumMg = 35.0 * (g / 100.0),
                vitCMg = 4.0 * (g / 100.0),
                sourceBadge = "From Your History ✓"
            )
        }

        // 2. Check Verified Offline Catalog (106+ everyday & Filipino foods)
        val catMatch = catalog.firstOrNull {
            it.name.equals(cleanName, true) ||
                it.name.contains(cleanName, true) ||
                (it.localName.isNotBlank() && it.localName.contains(cleanName, true))
        }
        if (catMatch != null) {
            val f = g / 100.0
            return FoodNutrientEstimate(
                foodName = catMatch.name,
                grams = g,
                kcal = catMatch.kcalPer100g * f,
                protein = catMatch.proteinPer100g * f,
                carbs = catMatch.carbsPer100g * f,
                fiber = catMatch.fiberPer100g * f,
                sugar = catMatch.sugarPer100g * f,
                fat = catMatch.fatPer100g * f,
                satFat = catMatch.satFatPer100g * f,
                sodiumMg = catMatch.sodiumMgPer100g * f,
                caffeineMg = catMatch.caffeineMgPer100g * f,
                potassiumMg = catMatch.potassiumMgPer100g * f,
                ironMg = catMatch.ironMgPer100g * f,
                calciumMg = catMatch.calciumMgPer100g * f,
                vitCMg = catMatch.vitCMgPer100g * f,
                sourceBadge = "Verified Offline DB ✓"
            )
        }

        // 3. Optional Layer 2 Gemini API estimate
        if (allowOnline && hasOnlineKey()) {
            val prompt = """Return ONLY valid JSON (no markdown) estimating nutrition for "$cleanName" weighing ${g.toInt()} grams:
{"kcal":0,"protein":0,"carbs":0,"fiber":0,"sugar":0,"fat":0,"satFat":0,"sodiumMg":0,"caffeineMg":0,"potassiumMg":0,"ironMg":0,"calciumMg":0,"vitCMg":0}"""
            val raw = callGeminiText(prompt)
            if (!raw.isNullOrBlank()) {
                val jsonStr = raw.substringAfter("{").substringBeforeLast("}")
                val parsed = runCatching { JSONObject("{$jsonStr}") }.getOrNull()
                if (parsed != null && parsed.optDouble("kcal", -1.0) >= 0.0) {
                    return FoodNutrientEstimate(
                        foodName = cleanName,
                        grams = g,
                        kcal = parsed.optDouble("kcal", 0.0),
                        protein = parsed.optDouble("protein", 0.0),
                        carbs = parsed.optDouble("carbs", 0.0),
                        fiber = parsed.optDouble("fiber", 0.0),
                        sugar = parsed.optDouble("sugar", 0.0),
                        fat = parsed.optDouble("fat", 0.0),
                        satFat = parsed.optDouble("satFat", 0.0),
                        sodiumMg = parsed.optDouble("sodiumMg", 0.0),
                        caffeineMg = parsed.optDouble("caffeineMg", 0.0),
                        potassiumMg = parsed.optDouble("potassiumMg", 0.0),
                        ironMg = parsed.optDouble("ironMg", 0.0),
                        calciumMg = parsed.optDouble("calciumMg", 0.0),
                        vitCMg = parsed.optDouble("vitCMg", 0.0),
                        sourceBadge = "Gemini AI Estimate ✨"
                    )
                }
            }
        }

        // 4. Smart Offline Heuristic Fallback (never crashes, estimates by food type keywords)
        val lower = cleanName.lowercase()
        val f = g / 100.0
        val vals = when {
            lower.contains("soup") || lower.contains("sabaw") || lower.contains("broth") -> listOf(75.0, 6.0, 7.0, 2.5, 420.0, 1.2)
            lower.contains("salad") || lower.contains("veggie") || lower.contains("gulay") -> listOf(45.0, 2.2, 7.5, 0.8, 120.0, 3.0)
            lower.contains("fried") || lower.contains("prito") || lower.contains("crispy") -> listOf(265.0, 16.0, 14.0, 16.0, 480.0, 0.8)
            lower.contains("cake") || lower.contains("cookie") || lower.contains("sweet") || lower.contains("dessert") -> listOf(340.0, 4.5, 52.0, 13.0, 210.0, 1.5)
            lower.contains("coffee") || lower.contains("tea") || lower.contains("drink") -> listOf(45.0, 0.8, 8.5, 1.0, 25.0, 0.0)
            lower.contains("meat") || lower.contains("pork") || lower.contains("beef") || lower.contains("chicken") || lower.contains("fish") -> listOf(195.0, 24.0, 2.0, 10.0, 380.0, 0.0)
            else -> listOf(165.0, 9.0, 20.0, 5.5, 310.0, 2.0)
        }
        val kcal100 = vals[0]
        val p100 = vals[1]
        val c100 = vals[2]
        val fat100 = vals[3]
        val sod100 = vals[4]
        val fib100 = vals[5]
        return FoodNutrientEstimate(
            foodName = cleanName,
            grams = g,
            kcal = kcal100 * f,
            protein = p100 * f,
            carbs = c100 * f,
            fiber = fib100 * f,
            sugar = (c100 * 0.18) * f,
            fat = fat100 * f,
            satFat = (fat100 * 0.32) * f,
            sodiumMg = sod100 * f,
            caffeineMg = if (lower.contains("coffee") || lower.contains("matcha")) 35.0 * f else 0.0,
            potassiumMg = 210.0 * f,
            ironMg = 1.4 * f,
            calciumMg = 40.0 * f,
            vitCMg = 6.0 * f,
            sourceBadge = "Smart Offline Estimate"
        )
    }

    /**
     * Layer 2 Gemini Vision Photo-to-Macros:
     * Sends the snapped meal JPEG (base64 inlineData) + kitchen-scale grams to Gemini 2.0 Flash
     * so the user can just snap a photo + enter weight and get the dish name, calories, macros & micros!
     */
    suspend fun estimateFoodFromPhoto(
        photoPath: String,
        hintName: String,
        grams: Double
    ): FoodNutrientEstimate? = withContext(Dispatchers.IO) {
        val apiKey = securePrefs.getGeminiApiKey()
        if (apiKey.isBlank()) return@withContext null
        val file = File(photoPath)
        if (!file.exists()) return@withContext null
        try {
            val bytes = file.readBytes()
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val prompt = buildString {
                append("Identify this food photo and estimate nutrition for ${grams.toInt()} grams. ")
                if (hintName.isNotBlank()) append("User hint: '$hintName'. ")
                append("""Return ONLY valid JSON (no markdown): {"name":"","kcal":0,"protein":0,"carbs":0,"fiber":0,"sugar":0,"fat":0,"satFat":0,"sodiumMg":0,"caffeineMg":0,"potassiumMg":0,"ironMg":0,"calciumMg":0,"vitCMg":0}""")
            }
            val parts = JSONArray()
                .put(JSONObject().put("text", prompt))
                .put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", b64)
                    )
                )
            val body = JSONObject().put(
                "contents",
                JSONArray().put(JSONObject().put("parts", parts))
            )
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != 200) return@withContext null
            val respText = conn.inputStream.bufferedReader().use { it.readText() }
            val text = JSONObject(respText)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text") ?: return@withContext null
            val jsonStr = text.substringAfter("{").substringBeforeLast("}")
            val parsed = JSONObject("{$jsonStr}")
            val detectedName = parsed.optString("name").ifBlank { hintName.ifBlank { "Scanned Meal" } }
            FoodNutrientEstimate(
                foodName = detectedName,
                grams = grams.coerceAtLeast(1.0),
                kcal = parsed.optDouble("kcal", 0.0),
                protein = parsed.optDouble("protein", 0.0),
                carbs = parsed.optDouble("carbs", 0.0),
                fiber = parsed.optDouble("fiber", 0.0),
                sugar = parsed.optDouble("sugar", 0.0),
                fat = parsed.optDouble("fat", 0.0),
                satFat = parsed.optDouble("satFat", 0.0),
                sodiumMg = parsed.optDouble("sodiumMg", 0.0),
                caffeineMg = parsed.optDouble("caffeineMg", 0.0),
                potassiumMg = parsed.optDouble("potassiumMg", 0.0),
                ironMg = parsed.optDouble("ironMg", 0.0),
                calciumMg = parsed.optDouble("calciumMg", 0.0),
                vitCMg = parsed.optDouble("vitCMg", 0.0),
                sourceBadge = "Gemini Vision Photo ✨"
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun analyzeTrend(
        profile: UserProfileEntity,
        weightLogs: List<WeightLogEntity>,
        foodLogs: List<FoodLogEntity>,
        allowOnline: Boolean
    ): List<TrendInsight> {
        val localInsights = runOfflineTrendDetective(profile, weightLogs, foodLogs)
        if (!allowOnline || !hasOnlineKey()) {
            return localInsights
        }

        val prompt = buildString {
            appendLine("You are BentoGram's concise metabolic coach. Give 2 short actionable insights (max 25 words each) based on:")
            appendLine("Goal: ${profile.goalMode}, Current: ${profile.currentWeightKg}kg, Target: ${profile.targetWeightKg}kg")
            appendLine("Local findings: ${localInsights.joinToString(" | ") { "${it.title}: ${it.detail}" }}")
        }
        val geminiReply = callGeminiText(prompt)
        return if (!geminiReply.isNullOrBlank()) {
            listOf(
                TrendInsight(
                    title = "Gemini Metabolic Coach",
                    detail = geminiReply.trim(),
                    severity = "POSITIVE",
                    source = "GEMINI_API"
                )
            ) + localInsights
        } else {
            localInsights
        }
    }

    /**
     * Layer 1 Offline Trend Detective:
     * Detects high-sodium water retention spikes, weekend calorie leaks, plateaus, and caffeine risks.
     */
    fun runOfflineTrendDetective(
        profile: UserProfileEntity,
        weightLogs: List<WeightLogEntity>,
        foodLogs: List<FoodLogEntity>
    ): List<TrendInsight> {
        val insights = mutableListOf<TrendInsight>()
        val sortedW = weightLogs.sortedBy { it.dateEpochDay }
        val dailyFoods = foodLogs.groupBy { it.dateEpochDay }

        // 1. High-Sodium Overnight Water Retention Spike Check
        for (i in 1 until sortedW.size) {
            val prev = sortedW[i - 1]
            val curr = sortedW[i]
            val jump = curr.weightKg - prev.weightKg
            if (jump >= 0.45) {
                val prevSodium = dailyFoods[prev.dateEpochDay]?.sumOf { it.sodiumMg } ?: 0.0
                if (prevSodium >= profile.sodiumCapMg) {
                    val dateStr = LocalDate.ofEpochDay(curr.dateEpochDay).toString()
                    insights += TrendInsight(
                        title = "Water Retention Spike Detected ($dateStr)",
                        detail = "+${String.format("%.1f", jump)} kg jump followed a high-sodium day (${prevSodium.roundToInt()}mg). Likely temporary water weight — hydrate well!",
                        severity = "WARNING",
                        source = "OFFLINE_ENGINE"
                    )
                    break
                }
            }
        }

        // 2. Weekend Calorie Leak Check
        val weekdayKcals = mutableListOf<Double>()
        val weekendKcals = mutableListOf<Double>()
        dailyFoods.forEach { (epochDay, logs) ->
            val sum = logs.sumOf { it.kcal }
            if (sum > 600.0) {
                val dow = LocalDate.ofEpochDay(epochDay).dayOfWeek.value
                if (dow >= 6) weekendKcals += sum else weekdayKcals += sum
            }
        }
        if (weekdayKcals.isNotEmpty() && weekendKcals.isNotEmpty()) {
            val wdAvg = weekdayKcals.average()
            val weAvg = weekendKcals.average()
            val diff = (weAvg - wdAvg).roundToInt()
            if (diff >= 220) {
                insights += TrendInsight(
                    title = "Weekend Calorie Leak (+$diff kcal)",
                    detail = "Weekends average ${weAvg.roundToInt()} kcal vs ${wdAvg.roundToInt()} kcal on weekdays. Pre-logging Saturday dinner keeps weekly pace steady.",
                    severity = "WARNING",
                    source = "OFFLINE_ENGINE"
                )
            }
        }

        // 3. NEAT Step-Floor Drop Check (Technique #4)
        val recentSteps = sortedW.takeLast(5).map { it.steps }.filter { it > 0 }
        if (recentSteps.size >= 3) {
            val avgRecentSteps = recentSteps.average().roundToInt()
            if (avgRecentSteps < profile.stepFloorTarget - 1500) {
                insights += TrendInsight(
                    title = "NEAT Step-Floor Drop ($avgRecentSteps avg)",
                    detail = "Recent daily steps dropped below your ${profile.stepFloorTarget} floor. Quiet activity drops burn ~150–250 fewer kcal/day and can mask fat loss!",
                    severity = "WARNING",
                    source = "OFFLINE_ENGINE"
                )
            }
        }

        // 4. 14-Day Trend / Plateau Check
        if (sortedW.size >= 14) {
            val first7 = sortedW.takeLast(14).take(7).map { it.weightKg }.average()
            val last7 = sortedW.takeLast(7).map { it.weightKg }.average()
            val delta = last7 - first7
            if (profile.goalMode == "CUT" && delta < -0.15) {
                insights += TrendInsight(
                    title = "Healthy Fat-Loss Momentum",
                    detail = "7-day moving average dropped ${String.format("%.2f", -delta)} kg over the last week. Keep protein high to preserve lean mass.",
                    severity = "POSITIVE",
                    source = "OFFLINE_ENGINE"
                )
            } else if (profile.goalMode == "CUT" && delta >= -0.05) {
                insights += TrendInsight(
                    title = "Possible 2-Week Plateau",
                    detail = "7-day average shifted ${String.format("%+.2f", delta)} kg. Check hidden cooking oils/sauces or add +1,500 daily steps.",
                    severity = "INFO",
                    source = "OFFLINE_ENGINE"
                )
            }
        }

        if (insights.isEmpty()) {
            insights += TrendInsight(
                title = "Steady Consistency",
                detail = "Log daily morning weights and weighed meals for 7–14 days to unlock deeper sodium, plateau, and weekend insights.",
                severity = "INFO",
                source = "OFFLINE_ENGINE"
            )
        }
        return insights
    }

    suspend fun callGeminiText(prompt: String): String? = withContext(Dispatchers.IO) {
        val apiKey = securePrefs.getGeminiApiKey()
        if (apiKey.isBlank()) return@withContext null
        try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != 200) return@withContext null
            val respText = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(respText)
            json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
        } catch (_: Throwable) {
            null
        }
    }
}
