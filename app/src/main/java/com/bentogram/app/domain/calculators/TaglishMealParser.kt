package com.bentogram.app.domain.calculators

import com.bentogram.app.data.local.room.FoodItemEntity

data class ParsedMealItem(
    val rawPhrase: String,
    val matchedFood: FoodItemEntity?,
    val grams: Double,
    val portionNote: String
)

/**
 * Layer 1 (100% Offline) Taglish & English Natural-Language Meal Parser.
 * Parses phrases like: "180g rice, 2 boiled eggs, 1 scoop whey, iced 3-in-1 coffee"
 * or "1 cup kanin, 150g manok, 2 itlog".
 */
object TaglishMealParser {

    private val aliasMap = mapOf(
        "kanin" to "White Rice (Cooked)",
        "rice" to "White Rice (Cooked)",
        "sinaing" to "White Rice (Cooked)",
        "sinangag" to "Garlic Fried Rice",
        "manok" to "Chicken Breast (Cooked)",
        "chicken" to "Chicken Breast (Cooked)",
        "pecho" to "Chicken Breast (Cooked)",
        "itlog" to "Boiled Egg (Whole)",
        "egg" to "Boiled Egg (Whole)",
        "eggs" to "Boiled Egg (Whole)",
        "boiled egg" to "Boiled Egg (Whole)",
        "boiled eggs" to "Boiled Egg (Whole)",
        "whey" to "Whey Protein Isolate Powder",
        "protein" to "Whey Protein Isolate Powder",
        "3-in-1" to "3-in-1 Instant Coffee (Mixed)",
        "3 in 1" to "3-in-1 Instant Coffee (Mixed)",
        "kape" to "Black Brewed Coffee",
        "coffee" to "Black Brewed Coffee",
        "americano" to "Iced Americano (Unsweetened)",
        "matcha" to "Iced Matcha Latte (Light Sugar)",
        "tokwa" to "Firm Tofu",
        "tofu" to "Firm Tofu",
        "taho" to "Taho (Sweet Tofu with Arnibal)",
        "pandesal" to "Pandesal",
        "saging" to "Banana (Lakatan / Cavendish)",
        "banana" to "Banana (Lakatan / Cavendish)",
        "tuna" to "Canned Tuna in Water (Drained)",
        "bangus" to "Milkfish (Bangus, Grilled)",
        "adobo" to "Chicken Adobo (Home-style)",
        "tinola" to "Chicken Tinola",
        "sinigang" to "Pork Sinigang",
        "oats" to "Rolled Oats (Dry)",
        "oatmeal" to "Rolled Oats (Dry)",
        "kamote" to "Sweet Potato (Boiled)",
        "peanut butter" to "Peanut Butter (Natural)",
        "canton" to "Instant Pancit Canton"
    )

    private val qtyUnitRegex = Regex(
        """(\d+(?:\.\d+)?)\s*(g|gram|grams|ml|cup|cups|scoop|scoops|pc|pcs|piece|pieces|slice|slices|tbsp|can|cans|sachet|sachets|bowl|bowls|mug|mugs|bottle|bottles)?\s+(.+)""",
        RegexOption.IGNORE_CASE
    )

    fun parse(input: String, catalog: List<FoodItemEntity>): List<ParsedMealItem> {
        if (input.isBlank()) return emptyList()
        val segments = input.split(",", " and ", " at ", " + ", ";", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return segments.map { phrase ->
            val match = qtyUnitRegex.find(phrase)
            val qty = match?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
            val unit = match?.groupValues?.get(2)?.lowercase().orEmpty()
            val foodQuery = (match?.groupValues?.get(3) ?: phrase).trim()

            val food = findBestMatch(foodQuery, catalog)
            val grams = when (unit) {
                "g", "gram", "grams", "ml" -> qty
                "cup", "cups" -> (food?.defaultServingG ?: 150.0) * qty
                "scoop", "scoops" -> 30.0 * qty
                "tbsp" -> 15.0 * qty
                "pc", "pcs", "piece", "pieces", "slice", "slices", "can", "cans",
                "sachet", "sachets", "bowl", "bowls", "mug", "mugs", "bottle", "bottles" ->
                    (food?.defaultServingG ?: 100.0) * qty
                "" -> {
                    if (match != null && qty > 20.0) qty // e.g., "180 rice" -> 180g
                    else (food?.defaultServingG ?: 100.0) * qty
                }
                else -> (food?.defaultServingG ?: 100.0) * qty
            }
            val label = if (unit.isNotEmpty()) "${formatQty(qty)} $unit" else "${grams.toInt()}g"
            ParsedMealItem(
                rawPhrase = phrase,
                matchedFood = food,
                grams = grams.coerceIn(1.0, 3000.0),
                portionNote = label
            )
        }
    }

    private fun findBestMatch(query: String, catalog: List<FoodItemEntity>): FoodItemEntity? {
        val q = query.lowercase()
        // 1. Check Taglish alias map
        for ((alias, canonical) in aliasMap) {
            if (q.contains(alias)) {
                catalog.firstOrNull { it.name.equals(canonical, ignoreCase = true) }?.let { return it }
            }
        }
        // 2. Direct substring match on name or localName
        catalog.firstOrNull {
            it.name.lowercase().contains(q) || (it.localName.isNotBlank() && it.localName.lowercase().contains(q))
        }?.let { return it }

        // 3. Token overlap score
        val tokens = q.split(" ").filter { it.length >= 3 }
        return catalog.maxByOrNull { item ->
            val hay = "${item.name} ${item.localName}".lowercase()
            tokens.count { hay.contains(it) }
        }?.takeIf { item ->
            val hay = "${item.name} ${item.localName}".lowercase()
            tokens.any { hay.contains(it) }
        }
    }

    private fun formatQty(q: Double): String =
        if (q == q.toLong().toDouble()) q.toLong().toString() else String.format("%.1f", q)
}
