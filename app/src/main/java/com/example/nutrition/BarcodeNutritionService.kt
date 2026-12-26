package com.example.nutrition

import com.example.ai.WellnessAiService
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.model.FoodSourceType
import com.example.model.NutritionLookupResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

class BarcodeNutritionService(
  private val aiService: WellnessAiService,
  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .build(),
) {

  suspend fun lookupScannedCode(rawValue: String, isQrCode: Boolean): Result<NutritionLookupResult> {
    val trimmed = rawValue.trim()
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Scanned code was empty."))
    }

    // 1. Check if QR payload is already structured JSON with nutrition facts
    if (trimmed.startsWith("{")) {
      parseNutritionJsonPayload(trimmed, isQrCode)?.let { return Result.success(it) }
    }

    // 2. Extract numeric barcode (handles direct UPC/EAN barcodes and Open Food Facts / GS1 URLs)
    val extractedBarcode = extractBarcodeDigits(trimmed)
    if (extractedBarcode != null) {
      val offResult = fetchFromOpenFoodFacts(extractedBarcode)
      if (offResult.isSuccess) {
        return offResult
      }
      val err = offResult.exceptionOrNull()
      if (err is CancellationException) throw err
    }

    // 3. Fallback: use Firebase AI Logic to interpret QR text/URL or unknown barcode
    val aiResult = aiService.lookupProductOrQrNutrition(
      rawCode = trimmed,
      extractedBarcode = extractedBarcode,
      isQrCode = isQrCode,
    )
    return if (aiResult.isSuccess) {
      aiResult
    } else {
      val message = if (extractedBarcode != null) {
        "Product barcode $extractedBarcode wasn't found in Open Food Facts. Try entering the product name or nutrition manually."
      } else {
        aiResult.exceptionOrNull()?.localizedMessage
          ?: "Couldn't extract nutrition facts from that code. Try entering it manually."
      }
      Result.failure(IllegalStateException(message))
    }
  }

  private suspend fun fetchFromOpenFoodFacts(barcode: String): Result<NutritionLookupResult> =
    withContext(Dispatchers.IO) {
      try {
        val url =
          "https://world.openfoodfacts.org/api/v2/product/$barcode.json" +
            "?fields=product_name,product_name_en,brands,serving_size,nutriments,nutriscore_grade,ingredients_text,ingredients_text_en"
        val request = Request.Builder()
          .url(url)
          .header("User-Agent", "VitalPulse-Android/2.0 (nutrition tracker)")
          .build()

        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            return@withContext Result.failure(IllegalStateException("Open Food Facts returned HTTP ${response.code}"))
          }
          val bodyStr = response.body?.string().orEmpty()
          if (bodyStr.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Empty response from Open Food Facts"))
          }
          val root = JSONObject(bodyStr)
          if (root.optInt("status", 0) != 1) {
            return@withContext Result.failure(IllegalStateException("Barcode not found in Open Food Facts"))
          }
          val product = root.optJSONObject("product")
            ?: return@withContext Result.failure(IllegalStateException("Missing product object"))

          val rawName = product.optString("product_name").ifBlank {
            product.optString("product_name_en")
          }.trim()
          if (rawName.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Product name missing in database"))
          }

          val brand = product.optString("brands").split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
          val servingSizeRaw = product.optString("serving_size").trim()
          val nutriments = product.optJSONObject("nutriments") ?: JSONObject()

          // Prefer per-serving values if available, otherwise fall back to per 100g / 100ml
          val hasServingEnergy = nutriments.has("energy-kcal_serving") &&
            !nutriments.isNull("energy-kcal_serving")
          val suffix = if (hasServingEnergy && servingSizeRaw.isNotBlank()) "_serving" else "_100g"
          val servingLabel = if (hasServingEnergy && servingSizeRaw.isNotBlank()) {
            servingSizeRaw.take(60)
          } else {
            "Per 100g / 100ml"
          }

          fun readLong(key: String): Long? {
            val specificKey = "$key$suffix"
            val value = when {
              nutriments.has(specificKey) && !nutriments.isNull(specificKey) -> nutriments.optDouble(specificKey, Double.NaN)
              nutriments.has("${key}_100g") && !nutriments.isNull("${key}_100g") -> nutriments.optDouble("${key}_100g", Double.NaN)
              nutriments.has(key) && !nutriments.isNull(key) -> nutriments.optDouble(key, Double.NaN)
              else -> Double.NaN
            }
            return if (value.isFinite() && value >= 0.0) value.roundToLong() else null
          }

          fun readEnergyKcal(): Long {
            val direct = readLong("energy-kcal")
            if (direct != null) return direct.coerceIn(0L, 10_000L)
            val kj = readLong("energy-kj") ?: readLong("energy")
            return if (kj != null) (kj / 4.184).roundToLong().coerceIn(0L, 10_000L) else 0L
          }

          // Open Food Facts reports sodium in grams; convert to milligrams (mg)
          val sodiumG = run {
            val spec = "sodium$suffix"
            val raw = when {
              nutriments.has(spec) && !nutriments.isNull(spec) -> nutriments.optDouble(spec, Double.NaN)
              nutriments.has("sodium_100g") && !nutriments.isNull("sodium_100g") -> nutriments.optDouble("sodium_100g", Double.NaN)
              else -> Double.NaN
            }
            if (raw.isFinite() && raw >= 0.0) raw else null
          }
          val sodiumMg = sodiumG?.let { (it * 1000.0).roundToLong().coerceIn(0L, 20_000L) }
            ?: run {
              val saltSpec = "salt$suffix"
              val saltG = when {
                nutriments.has(saltSpec) && !nutriments.isNull(saltSpec) -> nutriments.optDouble(saltSpec, Double.NaN)
                nutriments.has("salt_100g") && !nutriments.isNull("salt_100g") -> nutriments.optDouble("salt_100g", Double.NaN)
                else -> Double.NaN
              }
              if (saltG.isFinite() && saltG >= 0.0) {
                (saltG * 393.4).roundToLong().coerceIn(0L, 20_000L)
              } else {
                null
              }
            }

          val nutriScore = product.optString("nutriscore_grade")
            .trim()
            .uppercase()
            .takeIf { it in setOf("A", "B", "C", "D", "E") }

          val ingredients = product.optString("ingredients_text_en")
            .ifBlank { product.optString("ingredients_text") }
            .trim()
            .take(240)
            .takeIf { it.isNotBlank() }

          Result.success(
            NutritionLookupResult(
              name = rawName.take(100),
              brand = brand?.take(80),
              barcode = barcode,
              sourceType = FoodSourceType.BARCODE,
              servingLabel = servingLabel,
              calories = readEnergyKcal(),
              proteinG = (readLong("proteins") ?: 0L).coerceIn(0L, 1_000L),
              carbsG = (readLong("carbohydrates") ?: 0L).coerceIn(0L, 1_000L),
              fatG = (readLong("fat") ?: 0L).coerceIn(0L, 1_000L),
              saturatedFatG = readLong("saturated-fat")?.coerceIn(0L, 500L),
              transFatG = readLong("trans-fat")?.coerceIn(0L, 200L),
              sugarsG = readLong("sugars")?.coerceIn(0L, 1_000L),
              addedSugarsG = readLong("added-sugars")?.coerceIn(0L, 1_000L),
              fiberG = readLong("fiber")?.coerceIn(0L, 500L),
              sodiumMg = sodiumMg,
              cholesterolMg = readLong("cholesterol")?.let { raw ->
                // OFF stores cholesterol in grams if < 2 and labeled g, or mg otherwise
                if (raw in 1L..2L) raw * 1000L else raw
              }?.coerceIn(0L, 5_000L),
              nutriScore = nutriScore,
              ingredientsSummary = ingredients,
              isAiEstimate = false,
            )
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        AppErrorReporter.record(DiagnosticCategory.APP, "Open Food Facts lookup failed", e, "barcode=$barcode")
        Result.failure(e)
      }
    }

  private fun parseNutritionJsonPayload(rawJson: String, isQrCode: Boolean): NutritionLookupResult? {
    return runCatching {
      val obj = JSONObject(rawJson)
      val name = obj.optString("name")
        .ifBlank { obj.optString("product_name") }
        .ifBlank { obj.optString("title") }
        .trim()
      if (name.isBlank()) return null
      NutritionLookupResult(
        name = name.take(100),
        brand = obj.optString("brand").takeIf { it.isNotBlank() }?.take(80),
        barcode = obj.optString("barcode").takeIf { it.isNotBlank() }?.take(64),
        sourceType = if (isQrCode) FoodSourceType.QR else FoodSourceType.BARCODE,
        servingLabel = obj.optString("serving").ifBlank { obj.optString("servingLabel", "1 serving") }.take(60),
        calories = obj.optLong("calories", 0L).coerceIn(0L, 10_000L),
        proteinG = obj.optLong("proteinG", obj.optLong("protein", 0L)).coerceIn(0L, 1_000L),
        carbsG = obj.optLong("carbsG", obj.optLong("carbs", 0L)).coerceIn(0L, 1_000L),
        fatG = obj.optLong("fatG", obj.optLong("fat", 0L)).coerceIn(0L, 1_000L),
        saturatedFatG = if (obj.has("saturatedFatG")) obj.optLong("saturatedFatG").coerceIn(0L, 500L) else null,
        transFatG = if (obj.has("transFatG")) obj.optLong("transFatG").coerceIn(0L, 200L) else null,
        sugarsG = if (obj.has("sugarsG")) obj.optLong("sugarsG").coerceIn(0L, 1_000L)
        else if (obj.has("sugars")) obj.optLong("sugars").coerceIn(0L, 1_000L) else null,
        addedSugarsG = if (obj.has("addedSugarsG")) obj.optLong("addedSugarsG").coerceIn(0L, 1_000L) else null,
        fiberG = if (obj.has("fiberG")) obj.optLong("fiberG").coerceIn(0L, 500L) else null,
        sodiumMg = if (obj.has("sodiumMg")) obj.optLong("sodiumMg").coerceIn(0L, 20_000L) else null,
        cholesterolMg = if (obj.has("cholesterolMg")) obj.optLong("cholesterolMg").coerceIn(0L, 5_000L) else null,
        isAiEstimate = false,
      )
    }.getOrNull()
  }

  private fun extractBarcodeDigits(raw: String): String? {
    // Direct UPC / EAN / GTIN barcode
    val stripped = raw.replace(Regex("[\\s-]"), "")
    if (stripped.matches(Regex("^\\d{8,14}$"))) {
      return stripped
    }
    // Open Food Facts or GS1 Digital Link URL containing /product/012345... or /01/012345...
    val urlMatch = Regex("/(?:product|01)/(\\d{8,14})").find(raw)
    if (urlMatch != null) {
      return urlMatch.groupValues[1]
    }
    return null
  }
}

object NutritionJsonCodec {
  fun encodeList(items: List<NutritionLookupResult>): String {
    val array = JSONArray()
    items.forEach { item ->
      array.put(
        JSONObject().apply {
          put("name", item.name)
          item.brand?.let { put("brand", it) }
          item.restaurantName?.let { put("restaurantName", it) }
          item.barcode?.let { put("barcode", it) }
          put("sourceType", item.sourceType.name)
          put("servingLabel", item.servingLabel)
          put("calories", item.calories)
          put("proteinG", item.proteinG)
          put("carbsG", item.carbsG)
          put("fatG", item.fatG)
          item.saturatedFatG?.let { put("saturatedFatG", it) }
          item.transFatG?.let { put("transFatG", it) }
          item.sugarsG?.let { put("sugarsG", it) }
          item.addedSugarsG?.let { put("addedSugarsG", it) }
          item.fiberG?.let { put("fiberG", it) }
          item.sodiumMg?.let { put("sodiumMg", it) }
          item.cholesterolMg?.let { put("cholesterolMg", it) }
          item.nutriScore?.let { put("nutriScore", it) }
          item.ingredientsSummary?.let { put("ingredientsSummary", it) }
          put("isAiEstimate", item.isAiEstimate)
        }
      )
    }
    return array.toString()
  }

  fun decodeList(rawJson: String?): List<NutritionLookupResult> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(rawJson)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val name = obj.optString("name").trim()
          if (name.isEmpty()) continue
          add(
            NutritionLookupResult(
              name = name,
              brand = obj.optString("brand").takeIf { it.isNotBlank() },
              restaurantName = obj.optString("restaurantName").takeIf { it.isNotBlank() },
              barcode = obj.optString("barcode").takeIf { it.isNotBlank() },
              sourceType = FoodSourceType.fromRaw(obj.optString("sourceType", FoodSourceType.RESTAURANT.name)),
              servingLabel = obj.optString("servingLabel", "1 serving"),
              calories = obj.optLong("calories", 0L),
              proteinG = obj.optLong("proteinG", 0L),
              carbsG = obj.optLong("carbsG", 0L),
              fatG = obj.optLong("fatG", 0L),
              saturatedFatG = if (obj.has("saturatedFatG") && !obj.isNull("saturatedFatG")) obj.optLong("saturatedFatG") else null,
              transFatG = if (obj.has("transFatG") && !obj.isNull("transFatG")) obj.optLong("transFatG") else null,
              sugarsG = if (obj.has("sugarsG") && !obj.isNull("sugarsG")) obj.optLong("sugarsG") else null,
              addedSugarsG = if (obj.has("addedSugarsG") && !obj.isNull("addedSugarsG")) obj.optLong("addedSugarsG") else null,
              fiberG = if (obj.has("fiberG") && !obj.isNull("fiberG")) obj.optLong("fiberG") else null,
              sodiumMg = if (obj.has("sodiumMg") && !obj.isNull("sodiumMg")) obj.optLong("sodiumMg") else null,
              cholesterolMg = if (obj.has("cholesterolMg") && !obj.isNull("cholesterolMg")) obj.optLong("cholesterolMg") else null,
              nutriScore = obj.optString("nutriScore").takeIf { it.isNotBlank() },
              ingredientsSummary = obj.optString("ingredientsSummary").takeIf { it.isNotBlank() },
              isAiEstimate = obj.optBoolean("isAiEstimate", true),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }
}
