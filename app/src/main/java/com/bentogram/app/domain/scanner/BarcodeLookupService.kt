package com.bentogram.app.domain.scanner

import com.bentogram.app.data.local.room.FoodItemEntity
import com.bentogram.app.data.repository.BentoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class BarcodeLookupResult(
    val food: FoodItemEntity?,
    val source: String // LOCAL_ROOM, OPEN_FOOD_FACTS_CACHED, NOT_FOUND
)

/**
 * Checks local Room database first (100% offline), then optionally queries
 * Open Food Facts API when online and permanently caches the item into Room.
 */
class BarcodeLookupService(private val repository: BentoRepository) {

    suspend fun lookup(barcode: String, allowOnline: Boolean): BarcodeLookupResult {
        // 1. Offline Room lookup first
        repository.findFoodByBarcode(barcode)?.let {
            return BarcodeLookupResult(it, "LOCAL_ROOM")
        }
        if (!allowOnline) {
            return BarcodeLookupResult(null, "NOT_FOUND")
        }
        // 2. Optional online Open Food Facts lookup + permanent local Room cache
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("https://world.openfoodfacts.org/api/v2/product/$barcode.json")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "BentoGram-Android/1.0")
                }
                if (conn.responseCode != 200) return@withContext BarcodeLookupResult(null, "NOT_FOUND")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                if (root.optInt("status", 0) != 1) return@withContext BarcodeLookupResult(null, "NOT_FOUND")
                val product = root.getJSONObject("product")
                val nutriments = product.optJSONObject("nutriments") ?: JSONObject()

                val name = product.optString("product_name").ifBlank { "Barcode $barcode" }
                val kcal = nutriments.optDouble("energy-kcal_100g", 0.0)
                val protein = nutriments.optDouble("proteins_100g", 0.0)
                val carbs = nutriments.optDouble("carbohydrates_100g", 0.0)
                val fiber = nutriments.optDouble("fiber_100g", 0.0)
                val sugar = nutriments.optDouble("sugars_100g", 0.0)
                val fat = nutriments.optDouble("fat_100g", 0.0)
                val satFat = nutriments.optDouble("saturated-fat_100g", 0.0)
                val sodiumG = nutriments.optDouble("sodium_100g", 0.0)

                val entity = FoodItemEntity(
                    name = name,
                    category = "Barcode",
                    barcode = barcode,
                    defaultServingG = 100.0,
                    visualPortionLabel = "100g",
                    kcalPer100g = kcal,
                    proteinPer100g = protein,
                    carbsPer100g = carbs,
                    fiberPer100g = fiber,
                    sugarPer100g = sugar,
                    addedSugarPer100g = sugar * 0.5,
                    fatPer100g = fat,
                    satFatPer100g = satFat,
                    unsatFatPer100g = (fat - satFat).coerceAtLeast(0.0),
                    sodiumMgPer100g = sodiumG * 1000.0,
                    verificationTag = "VERIFIED"
                )
                val id = repository.saveFood(entity)
                BarcodeLookupResult(entity.copy(id = id), "OPEN_FOOD_FACTS_CACHED")
            } catch (_: Throwable) {
                BarcodeLookupResult(null, "NOT_FOUND")
            }
        }
    }
}
