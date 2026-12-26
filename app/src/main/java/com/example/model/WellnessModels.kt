package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

enum class GoalFocus(
  val label: String,
  val subtitle: String,
  val calorieTarget: Long,
  val proteinG: Long,
  val carbsG: Long,
  val fatG: Long,
  val stepsTarget: Long,
  val activeCaloriesTarget: Long,
  val activeMinutesTarget: Long,
  val waterTargetMl: Long,
) {
  MAINTAIN(
    label = "Balanced Vitality",
    subtitle = "Steady energy, balanced macros, and daily movement",
    calorieTarget = 2200L,
    proteinG = 140L,
    carbsG = 240L,
    fatG = 72L,
    stepsTarget = 10000L,
    activeCaloriesTarget = 500L,
    activeMinutesTarget = 45L,
    waterTargetMl = 2500L,
  ),
  FAT_LOSS(
    label = "Lean Cut",
    subtitle = "Calorie deficit with high protein retention and high step volume",
    calorieTarget = 1850L,
    proteinG = 160L,
    carbsG = 165L,
    fatG = 60L,
    stepsTarget = 12000L,
    activeCaloriesTarget = 600L,
    activeMinutesTarget = 55L,
    waterTargetMl = 3000L,
  ),
  MUSCLE_GAIN(
    label = "Strength Build",
    subtitle = "Moderate surplus fueled by protein and complex carbs",
    calorieTarget = 2650L,
    proteinG = 185L,
    carbsG = 310L,
    fatG = 75L,
    stepsTarget = 8500L,
    activeCaloriesTarget = 450L,
    activeMinutesTarget = 50L,
    waterTargetMl = 3000L,
  ),
  ENDURANCE(
    label = "Endurance Fuel",
    subtitle = "Higher carbohydrate availability for cardio & watch workouts",
    calorieTarget = 2550L,
    proteinG = 145L,
    carbsG = 340L,
    fatG = 68L,
    stepsTarget = 14000L,
    activeCaloriesTarget = 750L,
    activeMinutesTarget = 75L,
    waterTargetMl = 3500L,
  );

  companion object {
    fun fromRaw(raw: String?): GoalFocus =
      entries.firstOrNull { it.name == raw } ?: MAINTAIN
  }
}

enum class MealType(val label: String) {
  BREAKFAST("Breakfast"),
  LUNCH("Lunch"),
  DINNER("Dinner"),
  SNACK("Snack");

  companion object {
    fun fromRaw(raw: String?): MealType =
      entries.firstOrNull { it.name == raw } ?: SNACK
  }
}

enum class WorkoutType(val label: String) {
  RUNNING("Running"),
  WALKING("Walking"),
  CYCLING("Cycling"),
  STRENGTH("Strength"),
  YOGA("Yoga"),
  SWIMMING("Swimming"),
  HIIT("HIIT"),
  OTHER("Workout");

  companion object {
    fun fromRaw(raw: String?): WorkoutType =
      entries.firstOrNull { it.name == raw } ?: OTHER
  }
}

enum class HeartRateContext(val label: String) {
  RESTING("Resting"),
  ACTIVE("Active"),
  POST_WORKOUT("Post-Workout"),
  GENERAL("General");

  companion object {
    fun fromRaw(raw: String?): HeartRateContext =
      entries.firstOrNull { it.name == raw } ?: GENERAL
  }
}

enum class ErrorReportCategory(val label: String) {
  BUG("App Bug"),
  SYNC_ISSUE("Watch Sync"),
  DATA_ERROR("Data / Cloud"),
  CRASH("Crash / Freeze"),
  OTHER("Other");

  companion object {
    fun fromRaw(raw: String?): ErrorReportCategory =
      entries.firstOrNull { it.name == raw } ?: OTHER
  }
}

enum class WaterUnit(
  val label: String,
  val shortLabel: String,
  val mlPerUnit: Double,
  val quickAddOptions: List<Pair<Long, String>>,
  val quickSubtractMl: Long,
  val quickSubtractLabel: String,
  val defaultCustomInput: String,
) {
  OZ(
    label = "Fluid Ounces (oz)",
    shortLabel = "oz",
    mlPerUnit = 29.5735,
    quickAddOptions = listOf(237L to "+8 oz", 473L to "+16 oz", 710L to "+24 oz"),
    quickSubtractMl = 237L,
    quickSubtractLabel = "-8 oz",
    defaultCustomInput = "12",
  ),
  ML(
    label = "Milliliters (ml)",
    shortLabel = "ml",
    mlPerUnit = 1.0,
    quickAddOptions = listOf(250L to "+250ml", 500L to "+500ml", 750L to "+750ml"),
    quickSubtractMl = 250L,
    quickSubtractLabel = "-250 ml",
    defaultCustomInput = "350",
  );

  fun fromMl(ml: Long): Double = ml.toDouble() / mlPerUnit

  fun toMl(amount: Double): Long = (amount * mlPerUnit).roundToLong()

  fun formatNumber(ml: Long): String = when (this) {
    OZ -> {
      val rounded = (fromMl(ml) * 10.0).roundToInt() / 10.0
      if (abs(rounded - rounded.roundToInt()) < 0.05) {
        rounded.roundToInt().toString()
      } else {
        String.format(Locale.US, "%.1f", rounded)
      }
    }
    ML -> ml.toString()
  }

  fun formatValue(ml: Long, includeUnit: Boolean = true): String {
    val num = formatNumber(ml)
    return if (includeUnit) "$num $shortLabel" else num
  }

  fun formatCompact(ml: Long): String = when (this) {
    OZ -> "${fromMl(ml).roundToInt()} oz"
    ML -> String.format(Locale.US, "%.1fL", ml / 1000.0)
  }

  companion object {
    fun fromRaw(raw: String?): WaterUnit =
      entries.firstOrNull { it.name == raw } ?: OZ
  }
}

enum class WeightUnit(
  val label: String,
  val shortLabel: String,
  val lbsPerKg: Double = 2.20462,
) {
  LB(
    label = "Pounds (lb)",
    shortLabel = "lb",
  ),
  KG(
    label = "Kilograms (kg)",
    shortLabel = "kg",
  );

  fun fromKg(kg: Double): Double = when (this) {
    LB -> kg * lbsPerKg
    KG -> kg
  }

  fun toKg(amount: Double): Double = when (this) {
    LB -> amount / lbsPerKg
    KG -> amount
  }

  fun formatNumber(kg: Double): String =
    String.format(Locale.US, "%.1f", fromKg(kg))

  fun formatValue(kg: Double, includeUnit: Boolean = true): String {
    val num = formatNumber(kg)
    return if (includeUnit) "$num $shortLabel" else num
  }

  companion object {
    fun fromRaw(raw: String?): WeightUnit =
      entries.firstOrNull { it.name == raw } ?: LB
  }
}

@Keep
@IgnoreExtraProperties
data class UserGoals(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "VitalPulse Member",
  val calorieTarget: Long = 2200L,
  val proteinTargetG: Long = 140L,
  val carbsTargetG: Long = 240L,
  val fatTargetG: Long = 72L,
  val stepsTarget: Long = 10000L,
  val activeCaloriesTarget: Long = 500L,
  val activeMinutesTarget: Long = 45L,
  val waterTargetMl: Long = 2500L,
  val waterUnit: String = WaterUnit.OZ.name,
  val weightUnit: String = WeightUnit.LB.name,
  val targetWeightKg: Double? = null,
  val goalFocus: String = GoalFocus.MAINTAIN.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun focusEnum(): GoalFocus = GoalFocus.fromRaw(goalFocus)
  fun waterUnitEnum(): WaterUnit = WaterUnit.fromRaw(waterUnit)
  fun weightUnitEnum(): WeightUnit = WeightUnit.fromRaw(weightUnit)
}

enum class FoodSourceType(val label: String) {
  MANUAL("Manual"),
  PRESET("Quick Food"),
  BARCODE("Barcode"),
  QR("QR Code"),
  RESTAURANT("Restaurant"),
  AI_RECIPE("AI Recipe");

  companion object {
    fun fromRaw(raw: String?): FoodSourceType =
      entries.firstOrNull { it.name == raw } ?: MANUAL
  }
}

@Keep
@IgnoreExtraProperties
data class FoodLogEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val dateKey: String = "",
  val name: String = "",
  val mealType: String = MealType.SNACK.name,
  val calories: Long = 0L,
  val proteinG: Long = 0L,
  val carbsG: Long = 0L,
  val fatG: Long = 0L,
  val sugarsG: Long? = null,
  val addedSugarsG: Long? = null,
  val saturatedFatG: Long? = null,
  val transFatG: Long? = null,
  val fiberG: Long? = null,
  val sodiumMg: Long? = null,
  val cholesterolMg: Long? = null,
  val brand: String? = null,
  val restaurantName: String? = null,
  val barcode: String? = null,
  val sourceType: String? = null,
  val servingLabel: String = "1 serving",
  val notes: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun mealTypeEnum(): MealType = MealType.fromRaw(mealType)
  fun sourceEnum(): FoodSourceType = FoodSourceType.fromRaw(sourceType)
}

@Keep
@IgnoreExtraProperties
data class SavedRestaurant(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val cuisine: String = "Restaurant",
  val favoriteOrder: String? = null,
  val menuCacheJson: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class NutritionLookupResult(
  val name: String,
  val brand: String? = null,
  val restaurantName: String? = null,
  val barcode: String? = null,
  val sourceType: FoodSourceType = FoodSourceType.BARCODE,
  val servingLabel: String = "1 serving",
  val calories: Long = 0L,
  val proteinG: Long = 0L,
  val carbsG: Long = 0L,
  val fatG: Long = 0L,
  val saturatedFatG: Long? = null,
  val transFatG: Long? = null,
  val sugarsG: Long? = null,
  val addedSugarsG: Long? = null,
  val fiberG: Long? = null,
  val sodiumMg: Long? = null,
  val cholesterolMg: Long? = null,
  val nutriScore: String? = null,
  val ingredientsSummary: String? = null,
  val isAiEstimate: Boolean = false,
)

data class RestaurantPreset(
  val name: String,
  val cuisine: String,
)

object PopularRestaurantsCatalog {
  val items: List<RestaurantPreset> = listOf(
    RestaurantPreset("Chipotle", "Mexican Grill"),
    RestaurantPreset("Sweetgreen", "Salads & Bowls"),
    RestaurantPreset("Chick-fil-A", "Chicken & Fast Casual"),
    RestaurantPreset("Panera Bread", "Bakery & Cafe"),
    RestaurantPreset("Starbucks", "Coffee & Breakfast"),
    RestaurantPreset("Subway", "Sandwiches"),
    RestaurantPreset("CAVA", "Mediterranean Bowls"),
    RestaurantPreset("Panda Express", "Chinese"),
    RestaurantPreset("McDonald's", "Fast Food"),
    RestaurantPreset("Taco Bell", "Tex-Mex"),
  )
}

@Keep
@IgnoreExtraProperties
data class DailyActivitySummary(
  @DocumentId val id: String = "",
  val userId: String = "",
  val dateKey: String = "",
  val steps: Long = 0L,
  val activeCaloriesBurned: Long = 0L,
  val activeMinutes: Long = 0L,
  val distanceMeters: Long = 0L,
  val avgHeartRateBpm: Long = 0L,
  val waterMl: Long = 0L,
  val bodyFatPercent: Double? = null,
  val distanceByActivityJson: String? = null,
  val sourceLabel: String = "Not synced yet",
  val syncedAtEpochMs: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class RoutePoint(
  val lat: Double,
  val lng: Double,
  val timestampEpochMs: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class WorkoutEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val dateKey: String = "",
  val title: String = "",
  val activityType: String = WorkoutType.OTHER.name,
  val durationMinutes: Long = 1L,
  val caloriesBurned: Long = 0L,
  val avgHeartRateBpm: Long = 0L,
  val sourceLabel: String = "Manual Log",
  val externalRecordId: String? = null,
  val distanceMeters: Long? = null,
  val steps: Long? = null,
  val routePointsJson: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun activityTypeEnum(): WorkoutType = WorkoutType.fromRaw(activityType)
}

@Keep
@IgnoreExtraProperties
data class SyncChangeLogEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val dateKey: String = "",
  val syncedAtEpochMs: Long = 0L,
  val sourceLabel: String = "Health Connect",
  val hasChanges: Boolean = false,
  val summaryText: String = "",
  val changesJson: String = "[]",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class NearbyRestaurant(
  val name: String,
  val cuisine: String,
  val lat: Double,
  val lng: Double,
  val distanceMeters: Int,
  val address: String? = null,
)

object TelemetryJsonCodec {
  fun encodeRoutePoints(points: List<RoutePoint>): String? {
    if (points.isEmpty()) return null
    val array = org.json.JSONArray()
    points.take(200).forEach { pt ->
      val obj = org.json.JSONObject()
      obj.put("lat", Math.round(pt.lat * 1_000_000.0) / 1_000_000.0)
      obj.put("lng", Math.round(pt.lng * 1_000_000.0) / 1_000_000.0)
      if (pt.timestampEpochMs > 0L) {
        obj.put("t", pt.timestampEpochMs)
      }
      array.put(obj)
    }
    return array.toString().takeIf { it.length <= 15_800 }
  }

  fun decodeRoutePoints(json: String?): List<RoutePoint> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
      val array = org.json.JSONArray(json)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val lat = obj.optDouble("lat", Double.NaN)
          val lng = obj.optDouble("lng", Double.NaN)
          if (!lat.isNaN() && !lng.isNaN()) {
            add(RoutePoint(lat = lat, lng = lng, timestampEpochMs = obj.optLong("t", 0L)))
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  fun encodeDistanceByActivity(map: Map<String, Long>): String? {
    val nonEmpty = map.filterValues { it > 0L }
    if (nonEmpty.isEmpty()) return null
    val obj = org.json.JSONObject()
    nonEmpty.forEach { (k, v) -> obj.put(k, v) }
    return obj.toString().take(1_950)
  }

  fun decodeDistanceByActivity(json: String?): Map<String, Long> {
    if (json.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = org.json.JSONObject(json)
      val out = linkedMapOf<String, Long>()
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        val v = obj.optLong(k, 0L)
        if (v > 0L) out[k] = v
      }
      out
    }.getOrDefault(emptyMap())
  }

  fun encodeStringList(items: List<String>): String {
    val array = org.json.JSONArray()
    items.forEach { array.put(it.take(180)) }
    return array.toString().take(3_950)
  }

  fun decodeStringList(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
      val array = org.json.JSONArray(json)
      buildList {
        for (i in 0 until array.length()) {
          val s = array.optString(i)
          if (!s.isNullOrBlank()) add(s)
        }
      }
    }.getOrDefault(emptyList())
  }
}

@Keep
@IgnoreExtraProperties
data class HeartRateEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val dateKey: String = "",
  val bpm: Long = 70L,
  val contextLabel: String = HeartRateContext.GENERAL.name,
  val sourceLabel: String = "Manual Log",
  val recordedAtEpochMs: Long = 0L,
  val externalRecordId: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun contextEnum(): HeartRateContext = HeartRateContext.fromRaw(contextLabel)
}

@Keep
@IgnoreExtraProperties
data class WeightEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val dateKey: String = "",
  val weightKg: Double = 70.0,
  val bodyFatPercent: Double? = null,
  val notes: String? = null,
  val sourceLabel: String = "Manual Log",
  val recordedAtEpochMs: Long = 0L,
  val externalRecordId: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ErrorReportEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val category: String = ErrorReportCategory.BUG.name,
  val title: String = "",
  val description: String = "",
  val diagnosticLog: String? = null,
  val appVersion: String = "1.0",
  val deviceModel: String = "Android",
  val status: String = "SUBMITTED",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun categoryEnum(): ErrorReportCategory = ErrorReportCategory.fromRaw(category)
}

data class GeneratedRecipe(
  val recipeName: String,
  val summary: String,
  val mealType: MealType,
  val prepTimeMinutes: Int,
  val servings: Int,
  val caloriesPerServing: Long,
  val proteinG: Long,
  val carbsG: Long,
  val fatG: Long,
  val ingredients: List<String>,
  val steps: List<String>,
)

data class CoachChatMessage(
  val id: String,
  val fromUser: Boolean,
  val text: String,
)

enum class TrainingFocus(val label: String, val workoutType: WorkoutType) {
  FULL_BODY("Full Body", WorkoutType.STRENGTH),
  UPPER_BODY("Upper Body", WorkoutType.STRENGTH),
  LOWER_BODY("Lower Body", WorkoutType.STRENGTH),
  CORE("Core & Abs", WorkoutType.STRENGTH),
  CARDIO_HIIT("Cardio HIIT", WorkoutType.HIIT),
  MOBILITY("Mobility", WorkoutType.YOGA),
}

enum class TrainingEquipment(val label: String) {
  BODYWEIGHT("Bodyweight"),
  DUMBBELLS("Dumbbells"),
  BANDS("Resistance Bands"),
  FULL_GYM("Full Gym"),
}

data class TrainingExerciseFrame(
  val index: Int,
  val name: String,
  val targetMuscles: String,
  val setsRepsLabel: String,
  val workSeconds: Int,
  val restSeconds: Int,
  val formCues: List<String>,
  val coachScript: String,
  val visualPrompt: String,
)

data class GeneratedTrainingSession(
  val title: String,
  val summary: String,
  val focus: TrainingFocus,
  val equipment: TrainingEquipment,
  val difficulty: String,
  val totalDurationMinutes: Long,
  val estimatedCalories: Long,
  val exercises: List<TrainingExerciseFrame>,
)

data class FoodPreset(
  val name: String,
  val defaultMeal: MealType,
  val calories: Long,
  val proteinG: Long,
  val carbsG: Long,
  val fatG: Long,
  val servingLabel: String,
)

object FoodPresetsCatalog {
  val items: List<FoodPreset> = listOf(
    FoodPreset("Greek Yogurt & Berries Bowl", MealType.BREAKFAST, 290, 22, 34, 6, "1 bowl (250g)"),
    FoodPreset("Avocado Sourdough & 2 Eggs", MealType.BREAKFAST, 430, 19, 32, 24, "2 slices"),
    FoodPreset("Protein Oatmeal & Chia", MealType.BREAKFAST, 380, 26, 48, 9, "1 bowl"),
    FoodPreset("Egg White Veggie Omelette", MealType.BREAKFAST, 240, 28, 10, 8, "3 egg whites + greens"),
    FoodPreset("Banana Peanut Butter Smoothie", MealType.BREAKFAST, 410, 24, 44, 15, "1 tall glass"),
    FoodPreset("Grilled Chicken Quinoa Bowl", MealType.LUNCH, 520, 44, 48, 14, "1 bowl (380g)"),
    FoodPreset("Salmon & Avocado Poke Bowl", MealType.LUNCH, 590, 36, 54, 23, "1 medium bowl"),
    FoodPreset("Turkey & Hummus Whole-Grain Wrap", MealType.LUNCH, 440, 32, 42, 14, "1 wrap"),
    FoodPreset("Mediterranean Chickpea Salad", MealType.LUNCH, 390, 16, 46, 16, "1 large bowl"),
    FoodPreset("Tuna Salad on Rye", MealType.LUNCH, 410, 34, 30, 15, "1 sandwich"),
    FoodPreset("Herb-Roasted Salmon & Sweet Potato", MealType.DINNER, 580, 42, 46, 22, "1 plate"),
    FoodPreset("Lean Beef Stir-Fry & Brown Rice", MealType.DINNER, 610, 45, 58, 18, "1 bowl"),
    FoodPreset("Tofu Coconut Curry & Jasmine Rice", MealType.DINNER, 510, 22, 62, 18, "1 bowl"),
    FoodPreset("Grilled Chicken Breast & Asparagus", MealType.DINNER, 410, 48, 18, 13, "200g + veggies"),
    FoodPreset("Shrimp Zucchini Noodles & Pesto", MealType.DINNER, 360, 33, 16, 18, "1 bowl"),
    FoodPreset("Whey Protein Shake", MealType.SNACK, 150, 28, 4, 2, "1 scoop (30g)"),
    FoodPreset("Apple & Almond Butter", MealType.SNACK, 210, 5, 24, 11, "1 apple + 1 tbsp"),
    FoodPreset("Roasted Almonds", MealType.SNACK, 170, 6, 6, 15, "28g handful"),
    FoodPreset("Cottage Cheese & Pineapple", MealType.SNACK, 180, 18, 16, 4, "150g cup"),
    FoodPreset("Edamame Sea Salt Cup", MealType.SNACK, 140, 13, 10, 5, "1 cup"),
  )
}

object DateUtils {
  private val keyFormatter = DateTimeFormatter.ISO_LOCAL_DATE
  private val displayFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")

  fun todayKey(): String = LocalDate.now().format(keyFormatter)

  fun shiftDateKey(dateKey: String, deltaDays: Long): String {
    val parsed = runCatching { LocalDate.parse(dateKey, keyFormatter) }.getOrElse { LocalDate.now() }
    return parsed.plusDays(deltaDays).format(keyFormatter)
  }

  fun formatDisplayDate(dateKey: String): String {
    val parsed = runCatching { LocalDate.parse(dateKey, keyFormatter) }.getOrNull() ?: return dateKey
    val today = LocalDate.now()
    return when (parsed) {
      today -> "Today · ${parsed.format(displayFormatter)}"
      today.minusDays(1) -> "Yesterday · ${parsed.format(displayFormatter)}"
      else -> parsed.format(displayFormatter)
    }
  }

  fun shortDayLabel(dateKey: String): String {
    val parsed = runCatching { LocalDate.parse(dateKey, keyFormatter) }.getOrNull() ?: return dateKey
    return parsed.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
  }
}
