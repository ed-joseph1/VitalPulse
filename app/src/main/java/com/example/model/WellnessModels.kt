package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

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
  val targetWeightKg: Double? = null,
  val goalFocus: String = GoalFocus.MAINTAIN.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun focusEnum(): GoalFocus = GoalFocus.fromRaw(goalFocus)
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
  val servingLabel: String = "1 serving",
  val notes: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun mealTypeEnum(): MealType = MealType.fromRaw(mealType)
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
  val sourceLabel: String = "Not synced yet",
  val syncedAtEpochMs: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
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
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun activityTypeEnum(): WorkoutType = WorkoutType.fromRaw(activityType)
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
