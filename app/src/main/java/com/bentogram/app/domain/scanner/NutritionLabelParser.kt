package com.bentogram.app.domain.scanner

import com.bentogram.app.data.local.room.FoodItemEntity
import com.google.mlkit.vision.text.Text
import kotlin.math.abs

data class ParsedNutritionLabel(
    val servingSizeG: Double = 100.0,
    val kcalPerServing: Double = 0.0,
    val proteinPerServing: Double = 0.0,
    val carbsPerServing: Double = 0.0,
    val fiberPerServing: Double = 0.0,
    val sugarPerServing: Double = 0.0,
    val fatPerServing: Double = 0.0,
    val satFatPerServing: Double = 0.0,
    val sodiumMgPerServing: Double = 0.0,
    val caffeineMgPerServing: Double = 0.0,
    val rawLines: List<String> = emptyList()
) {
    fun toFoodItemEntity(name: String): FoodItemEntity {
        val factor = if (servingSizeG > 0.0) 100.0 / servingSizeG else 1.0
        return FoodItemEntity(
            name = name.ifBlank { "Scanned Label Food" },
            category = "Scanned",
            defaultServingG = servingSizeG,
            visualPortionLabel = "1 serving (${servingSizeG.toInt()}g)",
            kcalPer100g = kcalPerServing * factor,
            proteinPer100g = proteinPerServing * factor,
            carbsPer100g = carbsPerServing * factor,
            fiberPer100g = fiberPerServing * factor,
            sugarPer100g = sugarPerServing * factor,
            addedSugarPer100g = sugarPerServing * factor * 0.5,
            fatPer100g = fatPerServing * factor,
            satFatPer100g = satFatPerServing * factor,
            unsatFatPer100g = ((fatPerServing - satFatPerServing).coerceAtLeast(0.0)) * factor,
            sodiumMgPer100g = sodiumMgPerServing * factor,
            caffeineMgPer100g = caffeineMgPerServing * factor,
            verificationTag = "VERIFIED"
        )
    }
}

data class IngredientRedFlags(
    val hiddenSugars: List<String>,
    val hiddenCaffeine: List<String>,
    val matchedAllergens: List<String>,
    val rawText: String
)

/**
 * Offline OCR parsers powered by ML Kit Text Recognition bounding-box geometry.
 */
object NutritionLabelParser {

    private val hiddenSugarTerms = listOf(
        "dextrose", "corn syrup", "high fructose", "maltodextrin", "sucrose",
        "fructose", "glucose syrup", "cane sugar", "invert sugar", "brown rice syrup",
        "agave", "molasses", "maltose", "galactose"
    )

    private val hiddenCaffeineTerms = listOf(
        "guarana", "green tea extract", "yerba mate", "kola nut", "caffeine anhydrous",
        "coffee bean extract", "matcha extract", "theobromine", "taurine"
    )

    /**
     * Groups ML Kit text lines that share similar vertical Y bounding-box coordinates
     * so two-column Nutrition Facts labels align cleanly (e.g. "Protein" on left + "24g" on right).
     */
    fun alignHorizontalLines(visionText: Text): List<String> {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return emptyList()

        val sorted = allLines.sortedBy { it.boundingBox?.centerY() ?: 0 }
        val rows = mutableListOf<MutableList<Text.Line>>()

        for (line in sorted) {
            val cy = line.boundingBox?.centerY() ?: 0
            val lineH = (line.boundingBox?.height() ?: 24).coerceAtLeast(16)
            val existingRow = rows.firstOrNull { row ->
                val refY = row.first().boundingBox?.centerY() ?: 0
                abs(refY - cy) <= (lineH * 0.65)
            }
            if (existingRow != null) {
                existingRow += line
            } else {
                rows += mutableListOf(line)
            }
        }

        return rows.map { row ->
            row.sortedBy { it.boundingBox?.left ?: 0 }.joinToString(" ") { it.text.trim() }
        }
    }

    fun parseNutritionLabel(visionText: Text): ParsedNutritionLabel {
        val lines = alignHorizontalLines(visionText)
        return parseNutritionLines(lines)
    }

    fun parseNutritionLines(lines: List<String>): ParsedNutritionLabel {
        var servingG = 100.0
        var kcal = 0.0
        var protein = 0.0
        var carbs = 0.0
        var fiber = 0.0
        var sugar = 0.0
        var fat = 0.0
        var satFat = 0.0
        var sodium = 0.0
        var caffeine = 0.0

        val numRegex = Regex("""(\d+(?:\.\d+)?)""")

        for (raw in lines) {
            val l = raw.lowercase()
            when {
                l.contains("serving size") || l.contains("per serving") -> {
                    val gMatch = Regex("""(\d+(?:\.\d+)?)\s*(g|ml)\b""").find(l)
                    gMatch?.groupValues?.get(1)?.toDoubleOrNull()?.let { if (it > 0) servingG = it }
                }
                (l.contains("calories") || l.contains("energy")) && !l.contains("from fat") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { kcal = it }
                }
                l.contains("protein") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { protein = it }
                }
                l.contains("total carb") || l.startsWith("carb") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { carbs = it }
                }
                l.contains("fiber") || l.contains("fibre") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { fiber = it }
                }
                l.contains("sugar") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { sugar = it }
                }
                l.contains("saturated") || l.contains("sat fat") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { satFat = it }
                }
                l.contains("total fat") || l.startsWith("fat") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { fat = it }
                }
                l.contains("sodium") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { sodium = it }
                }
                l.contains("caffeine") -> {
                    numRegex.find(l)?.groupValues?.get(1)?.toDoubleOrNull()?.let { caffeine = it }
                }
            }
        }

        return ParsedNutritionLabel(
            servingSizeG = servingG,
            kcalPerServing = kcal,
            proteinPerServing = protein,
            carbsPerServing = carbs,
            fiberPerServing = fiber,
            sugarPerServing = sugar,
            fatPerServing = fat,
            satFatPerServing = satFat,
            sodiumMgPerServing = sodium,
            caffeineMgPerServing = caffeine,
            rawLines = lines
        )
    }

    /**
     * Reads digital gram numbers off a kitchen scale LCD display (e.g. "185g", "240.5", "0142").
     */
    fun extractScaleGrams(visionText: Text): Double? {
        val text = visionText.text
        val matches = Regex("""\b(\d{1,4}(?:\.\d)?)\s*(?:g|gr|grams)?\b""", RegexOption.IGNORE_CASE)
            .findAll(text)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .filter { it in 1.0..5000.0 }
            .toList()
        return matches.maxOrNull()
    }

    /**
     * Scans the "Ingredients:" block offline and flags hidden added sugars,
     * hidden caffeine sources, and user-defined allergens.
     */
    fun scanIngredientRedFlags(rawText: String, customAllergensCsv: String): IngredientRedFlags {
        val lower = rawText.lowercase()
        val sugars = hiddenSugarTerms.filter { lower.contains(it) }
        val caffeine = hiddenCaffeineTerms.filter { lower.contains(it) }
        val userAllergens = customAllergensCsv.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        val matchedAllergens = userAllergens.filter { lower.contains(it) }

        return IngredientRedFlags(
            hiddenSugars = sugars,
            hiddenCaffeine = caffeine,
            matchedAllergens = matchedAllergens,
            rawText = rawText
        )
    }

    /**
     * Extracts probable dish names from restaurant menus / café boards / receipts.
     */
    fun extractMenuDishes(visionText: Text): List<String> {
        val lines = alignHorizontalLines(visionText)
        return lines
            .map { line ->
                // Strip trailing prices like "P185", "PHP 220", "$12.50"
                line.replace(Regex("""(?:\bPHP|\bP|\$|₱)\s*\d+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\s+\d{2,4}(?:\.\d{2})?$"""), "")
                    .trim()
            }
            .filter { it.length in 4..45 && it.any { ch -> ch.isLetter() } }
            .distinct()
            .take(15)
    }
}
