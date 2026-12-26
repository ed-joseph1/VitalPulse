package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.model.CoachChatMessage
import com.example.model.FoodSourceType
import com.example.model.GeneratedRecipe
import com.example.model.GeneratedTrainingSession
import com.example.model.MealType
import com.example.model.NutritionLookupResult
import com.example.model.TrainingEquipment
import com.example.model.TrainingExerciseFrame
import com.example.model.TrainingFocus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class WellnessAiService {

  private val coachInstruction = content {
    text(
      """
      You are VitalPulse Coach, a supportive, evidence-based fitness and nutrition coach.
      Use the user's real daily numbers (calories eaten vs target, macros, hydration/water intake, smartwatch steps, active burn, heart rate, and weight) to give concise, actionable, practical advice.
      Keep responses encouraging, structured with short bullets when helpful, and avoid diagnosing medical conditions.
      """.trimIndent()
    )
  }

  private val recipeSchema = Schema.obj(
    properties = mapOf(
      "recipeName" to Schema.string(description = "Title of the healthy recipe"),
      "summary" to Schema.string(description = "Short 1-2 sentence appetizing summary"),
      "prepTimeMinutes" to Schema.integer(description = "Total preparation and cooking time in minutes"),
      "servings" to Schema.integer(description = "Number of servings"),
      "caloriesPerServing" to Schema.integer(description = "Estimated kilocalories per serving"),
      "proteinG" to Schema.integer(description = "Protein grams per serving"),
      "carbsG" to Schema.integer(description = "Carbohydrate grams per serving"),
      "fatG" to Schema.integer(description = "Fat grams per serving"),
      "ingredients" to Schema.array(
        items = Schema.string(),
        description = "Ingredients with exact quantities",
      ),
      "steps" to Schema.array(
        items = Schema.string(),
        description = "Clear step-by-step preparation instructions",
      ),
    ),
  )

  private val nutritionItemProperties = mapOf(
    "name" to Schema.string(description = "Food, drink, or menu dish name"),
    "brand" to Schema.string(description = "Brand or restaurant name if known, or empty string"),
    "servingLabel" to Schema.string(description = "Serving size description, e.g. '1 bowl (420g)' or '1 bottle (355 ml)'"),
    "calories" to Schema.integer(description = "Estimated calories (kcal)"),
    "proteinG" to Schema.integer(description = "Protein in grams"),
    "carbsG" to Schema.integer(description = "Total carbohydrates in grams"),
    "fatG" to Schema.integer(description = "Total fat in grams"),
    "saturatedFatG" to Schema.integer(description = "Saturated fat in grams"),
    "transFatG" to Schema.integer(description = "Trans fat in grams"),
    "sugarsG" to Schema.integer(description = "Total sugars in grams"),
    "addedSugarsG" to Schema.integer(description = "Added sugars in grams"),
    "fiberG" to Schema.integer(description = "Dietary fiber in grams"),
    "sodiumMg" to Schema.integer(description = "Sodium in milligrams"),
    "cholesterolMg" to Schema.integer(description = "Cholesterol in milligrams"),
    "ingredientsSummary" to Schema.string(description = "Short 1-sentence nutrition note or key ingredients"),
  )

  private val singleNutritionSchema = Schema.obj(properties = nutritionItemProperties)

  private val restaurantMenuSchema = Schema.obj(
    properties = mapOf(
      "items" to Schema.array(
        items = Schema.obj(properties = nutritionItemProperties),
        description = "List of popular menu items with complete nutrition facts",
      ),
    ),
  )

  private val trainingSessionSchema = Schema.obj(
    properties = mapOf(
      "title" to Schema.string(description = "Energetic, descriptive title for the guided training session"),
      "summary" to Schema.string(description = "1-2 sentence overview of the workout structure and goal"),
      "difficulty" to Schema.string(description = "Beginner, Intermediate, or Advanced"),
      "estimatedCalories" to Schema.integer(description = "Estimated total active calories burned"),
      "exercises" to Schema.array(
        items = Schema.obj(
          properties = mapOf(
            "name" to Schema.string(description = "Clear exercise name"),
            "targetMuscles" to Schema.string(description = "Primary muscle groups worked"),
            "setsRepsLabel" to Schema.string(description = "Short target label, e.g. '45s work' or '3 x 12 reps'"),
            "workSeconds" to Schema.integer(description = "Work interval length in seconds (20 to 90)"),
            "restSeconds" to Schema.integer(description = "Rest interval length in seconds (10 to 60)"),
            "formCues" to Schema.array(
              items = Schema.string(),
              description = "2 to 3 concise, actionable posture and form cues",
            ),
            "coachScript" to Schema.string(description = "1-2 natural spoken coaching sentences to read aloud during the interval"),
            "visualPrompt" to Schema.string(description = "Detailed visual description of a clean, athletic fitness illustration showing correct form in a bright modern studio"),
          ),
        ),
        description = "4 to 6 sequential exercises including warm-up and cool-down",
      ),
    ),
  )

  private fun createCoachModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = coachInstruction,
    )

  private fun createRecipeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = recipeSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = coachInstruction,
    )

  private fun createTrainingModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = trainingSessionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = coachInstruction,
    )

  private val primaryCoachModel by lazy {
    createCoachModel("gemini-4-hydrogen", ThinkingLevel.LOW)
  }

  private val fallbackCoachModel by lazy {
    createCoachModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
  }

  private val primaryRecipeModel by lazy {
    createRecipeModel("gemini-4-hydrogen", ThinkingLevel.LOW)
  }

  private val fallbackRecipeModel by lazy {
    createRecipeModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
  }

  private val primaryTrainingModel by lazy {
    createTrainingModel("gemini-4-hydrogen", ThinkingLevel.LOW)
  }

  private val fallbackTrainingModel by lazy {
    createTrainingModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
  }

  private val trainingVisualModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-nano-banana-2.1",
      generationConfig = generationConfig {
        responseModalities = listOf(ResponseModality.IMAGE)
        imageConfig = ImageConfig.builder()
          .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
          .setImageSize(ImageSize.SIZE_1K)
          .build()
      },
    )
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  suspend fun streamCoachReply(
    history: List<CoachChatMessage>,
    userMessage: String,
    wellnessContext: String,
    onPartialText: (String) -> Unit,
  ): Result<String> {
    return try {
      val sdkHistory: List<Content> = history.takeLast(12).map { msg ->
        content(role = if (msg.fromUser) "user" else "model") {
          text(msg.text)
        }
      }
      val promptWithContext = """
        [Current Daily Snapshot]
        $wellnessContext

        User Question: $userMessage
      """.trimIndent()

      val fullReply = runWithFallback(primaryCoachModel, fallbackCoachModel) { model ->
        val chat = model.startChat(history = sdkHistory)
        val accumulated = StringBuilder()
        chat.sendMessageStream(promptWithContext).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) {
            accumulated.append(delta)
            onPartialText(accumulated.toString())
          }
        }
        accumulated.toString()
      }

      if (fullReply.isBlank()) {
        Result.failure(IllegalStateException("AI Coach returned an empty response."))
      } else {
        Result.success(fullReply)
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Coach streaming timed out", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "AI Coach response timed out", e)
      Result.failure(IllegalStateException("Coach request timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Coach generation failed", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "AI Coach request failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateHealthyRecipe(
    mealType: MealType,
    dietaryPreferences: String,
    ingredientsOnHand: String,
    wellnessContext: String,
  ): Result<GeneratedRecipe> {
    return try {
      val prompt = """
        Create one delicious, healthy ${mealType.label.lowercase()} recipe tailored to the user's daily nutrition status and fitness goal.
        Daily Context: $wellnessContext
        Dietary focus or craving: ${dietaryPreferences.ifBlank { "Balanced whole-food nutrition" }}
        Ingredients on hand / preferred: ${ingredientsOnHand.ifBlank { "Any wholesome ingredients" }}
        Ensure realistic macros and concise, clear steps.
      """.trimIndent()

      val jsonString = runWithFallback(primaryRecipeModel, fallbackRecipeModel) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

      if (jsonString.isBlank()) {
        return Result.failure(IllegalStateException("Recipe generator returned empty JSON."))
      }

      val json = JSONObject(jsonString)
      val ingredientsArray = json.getJSONArray("ingredients")
      val stepsArray = json.getJSONArray("steps")
      val recipe = GeneratedRecipe(
        recipeName = json.getString("recipeName").take(100),
        summary = json.optString("summary", ""),
        mealType = mealType,
        prepTimeMinutes = json.optInt("prepTimeMinutes", 20).coerceIn(1, 240),
        servings = json.optInt("servings", 1).coerceIn(1, 12),
        caloriesPerServing = json.optLong("caloriesPerServing", 400L).coerceIn(0L, 5000L),
        proteinG = json.optLong("proteinG", 25L).coerceIn(0L, 500L),
        carbsG = json.optLong("carbsG", 40L).coerceIn(0L, 500L),
        fatG = json.optLong("fatG", 14L).coerceIn(0L, 300L),
        ingredients = (0 until ingredientsArray.length()).map { ingredientsArray.getString(it) },
        steps = (0 until stepsArray.length()).map { stepsArray.getString(it) },
      )
      Result.success(recipe)
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Recipe generation timed out", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Recipe generation timed out", e)
      Result.failure(IllegalStateException("Recipe generation timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Recipe generation failed", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Recipe generation failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateTrainingSession(
    focus: TrainingFocus,
    durationMinutes: Long,
    equipment: TrainingEquipment,
    customGoal: String,
    wellnessContext: String,
  ): Result<GeneratedTrainingSession> {
    return try {
      val prompt = """
        Design a safe, motivating guided exercise training storyboard tailored to the user's current wellness metrics.
        Focus: ${focus.label}
        Duration: $durationMinutes minutes
        Equipment available: ${equipment.label}
        Custom goals / limitations: ${customGoal.ifBlank { "Balanced strength, mobility, and safe progression" }}
        User Daily Context: $wellnessContext
        Include 4 to 6 exercises with realistic workSeconds (20-90), restSeconds (10-60), crisp formCues, a natural spoken coachScript, and a clear visualPrompt describing the exercise pose without overlaid text.
      """.trimIndent()

      val jsonString = runWithFallback(primaryTrainingModel, fallbackTrainingModel) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

      if (jsonString.isBlank()) {
        return Result.failure(IllegalStateException("Training studio returned empty JSON."))
      }

      val root = JSONObject(jsonString)
      val exercisesArray = root.getJSONArray("exercises")
      val exercises = buildList {
        for (i in 0 until exercisesArray.length()) {
          val obj = exercisesArray.optJSONObject(i) ?: continue
          val cuesArray = obj.optJSONArray("formCues")
          val cues = if (cuesArray != null) {
            (0 until cuesArray.length()).mapNotNull { idx ->
              cuesArray.optString(idx).trim().takeIf { it.isNotBlank() }
            }
          } else {
            emptyList()
          }
          add(
            TrainingExerciseFrame(
              index = i,
              name = obj.optString("name", "Exercise ${i + 1}").trim().ifBlank { "Exercise ${i + 1}" }.take(80),
              targetMuscles = obj.optString("targetMuscles", focus.label).trim().ifBlank { focus.label }.take(80),
              setsRepsLabel = obj.optString("setsRepsLabel", "45s work").trim().ifBlank { "45s work" }.take(40),
              workSeconds = obj.optInt("workSeconds", 45).coerceIn(20, 90),
              restSeconds = obj.optInt("restSeconds", 20).coerceIn(10, 60),
              formCues = cues.ifEmpty { listOf("Maintain steady breathing and controlled tempo.") },
              coachScript = obj.optString("coachScript", "Keep your core braced and move with control.").trim(),
              visualPrompt = obj.optString("visualPrompt", "Clean athletic demonstration of ${obj.optString("name", "exercise")}").trim(),
            )
          )
        }
      }

      if (exercises.isEmpty()) {
        return Result.failure(IllegalStateException("Training session contained no exercises."))
      }

      Result.success(
        GeneratedTrainingSession(
          title = root.optString("title", "${focus.label} Guided Training").trim().take(100),
          summary = root.optString("summary", "").trim(),
          focus = focus,
          equipment = equipment,
          difficulty = root.optString("difficulty", "Intermediate").trim().ifBlank { "Intermediate" },
          totalDurationMinutes = durationMinutes.coerceIn(5L, 90L),
          estimatedCalories = root.optLong("estimatedCalories", durationMinutes * 7L).coerceIn(20L, 1500L),
          exercises = exercises,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Training session generation timed out", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Training session generation timed out", e)
      Result.failure(IllegalStateException("Training session generation timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Training session generation failed", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Training session generation failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateExerciseVisualFrame(
    exerciseName: String,
    targetMuscles: String,
    visualPrompt: String,
  ): Result<Bitmap> {
    return try {
      val prompt = """
        Clean, bright modern fitness studio illustration demonstrating proper exercise form for "$exerciseName" targeting $targetMuscles.
        Scene details: $visualPrompt
        Style: crisp editorial fitness coaching artwork, clear body alignment, neutral light background, soft teal accents, no text, no watermarks, no overlaid UI labels.
      """.trimIndent()

      val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
        val response = trainingVisualModel.generateContent(prompt)
        response.candidates.firstOrNull()
          ?.content?.parts?.filterIsInstance<ImagePart>()
          ?.firstOrNull()
          ?.image
      }

      if (bitmap != null) {
        Result.success(bitmap)
      } else {
        Result.failure(IllegalStateException("No exercise visual was returned by the model."))
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Exercise visual generation timed out", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Exercise visual timed out", e)
      Result.failure(IllegalStateException("Visual generation timed out after 60 seconds. Please try again."))
    } catch (e: QuotaExceededException) {
      Log.e(TAG, "Exercise visual quota exceeded", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Exercise visual quota exceeded", e)
      Result.failure(
        IllegalStateException("Rate limit or plan quota exceeded for AI visuals (Nano Banana requires Firebase Blaze billing).")
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Exercise visual generation failed", e)
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Exercise visual generation failed", e)
      Result.failure(e)
    }
  }

  private fun createStructuredModel(
    schema: Schema,
    modelName: String,
    level: ThinkingLevel,
  ): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = coachInstruction,
    )

  suspend fun lookupProductOrQrNutrition(
    rawCode: String,
    extractedBarcode: String?,
    isQrCode: Boolean,
  ): Result<NutritionLookupResult> {
    return try {
      val prompt = """
        Identify the packaged food or drink from this scanned ${if (isQrCode) "QR code payload" else "barcode"} and provide accurate nutrition facts per typical serving.
        Payload: ${rawCode.take(500)}
        ${if (extractedBarcode != null) "Barcode digits: $extractedBarcode" else ""}
        If the payload is only a bare number you don't recognize, return realistic best-effort nutritional values and note it clearly in ingredientsSummary.
      """.trimIndent()

      val primary = createStructuredModel(singleNutritionSchema, "gemini-4-hydrogen", ThinkingLevel.LOW)
      val fallback = createStructuredModel(singleNutritionSchema, "gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)

      val jsonString = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }
      if (jsonString.isBlank()) {
        return Result.failure(IllegalStateException("Nutrition lookup returned empty response."))
      }
      val item = parseNutritionObject(
        obj = JSONObject(jsonString),
        sourceType = if (isQrCode) FoodSourceType.QR else FoodSourceType.BARCODE,
        barcode = extractedBarcode,
        restaurantName = null,
        isAiEstimate = true,
      )
      Result.success(item)
    } catch (e: TimeoutCancellationException) {
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "QR nutrition lookup timed out", e)
      Result.failure(IllegalStateException("Nutrition lookup timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "QR nutrition lookup failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateRestaurantMenuItems(
    restaurantName: String,
    cuisine: String,
    wellnessContext: String,
    excludeNames: List<String> = emptyList(),
  ): Result<List<NutritionLookupResult>> {
    return try {
      val excludeClause = if (excludeNames.isNotEmpty()) {
        "\nDo NOT repeat these existing items: ${excludeNames.take(30).joinToString(", ")}."
      } else {
        ""
      }
      val prompt = """
        Provide 8 popular, realistic menu items for the restaurant "$restaurantName" ($cuisine).
        Include a mix of entrees, lighter/healthier bowls or salads, sides, and popular drinks so the user can pick a full meal of what they eat.$excludeClause
        User context (for highlighting helpful choices): $wellnessContext
        Include full estimated nutrition facts per serving (calories, protein, carbs, fat, saturated fat, trans fat, sugars, added sugars, fiber, sodium in mg, cholesterol in mg).
      """.trimIndent()

      val primary = createStructuredModel(restaurantMenuSchema, "gemini-4-hydrogen", ThinkingLevel.LOW)
      val fallback = createStructuredModel(restaurantMenuSchema, "gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)

      val jsonString = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }
      if (jsonString.isBlank()) {
        return Result.failure(IllegalStateException("Menu auto-fill returned empty response."))
      }
      val root = JSONObject(jsonString)
      val array = root.getJSONArray("items")
      val items = buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          add(
            parseNutritionObject(
              obj = obj,
              sourceType = FoodSourceType.RESTAURANT,
              barcode = null,
              restaurantName = restaurantName.trim().take(80),
              isAiEstimate = true,
            )
          )
        }
      }
      if (items.isEmpty()) {
        Result.failure(IllegalStateException("No menu items generated for $restaurantName."))
      } else {
        Result.success(items)
      }
    } catch (e: TimeoutCancellationException) {
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Restaurant menu auto-fill timed out", e)
      Result.failure(IllegalStateException("Restaurant auto-fill timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Restaurant menu auto-fill failed", e)
      Result.failure(e)
    }
  }

  suspend fun autoFillRestaurantDish(
    restaurantName: String,
    dishDescription: String,
    wellnessContext: String,
  ): Result<NutritionLookupResult> {
    return try {
      val prompt = """
        Estimate accurate nutrition facts for this exact meal ordered from "$restaurantName":
        Order: "$dishDescription"
        User context: $wellnessContext
        Return realistic values for calories, protein, carbs, fat, saturated fat, trans fat, sugars, added sugars, fiber, sodium in mg, cholesterol in mg, and servingLabel.
      """.trimIndent()

      val primary = createStructuredModel(singleNutritionSchema, "gemini-4-hydrogen", ThinkingLevel.LOW)
      val fallback = createStructuredModel(singleNutritionSchema, "gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)

      val jsonString = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }
      if (jsonString.isBlank()) {
        return Result.failure(IllegalStateException("Dish auto-fill returned empty response."))
      }
      val item = parseNutritionObject(
        obj = JSONObject(jsonString),
        sourceType = FoodSourceType.RESTAURANT,
        barcode = null,
        restaurantName = restaurantName.trim().take(80),
        isAiEstimate = true,
      )
      Result.success(item)
    } catch (e: TimeoutCancellationException) {
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Restaurant dish auto-fill timed out", e)
      Result.failure(IllegalStateException("Dish auto-fill timed out. Please try again."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      AppErrorReporter.record(DiagnosticCategory.AI_COACH, "Restaurant dish auto-fill failed", e)
      Result.failure(e)
    }
  }

  private fun parseNutritionObject(
    obj: JSONObject,
    sourceType: FoodSourceType,
    barcode: String?,
    restaurantName: String?,
    isAiEstimate: Boolean,
  ): NutritionLookupResult {
    return NutritionLookupResult(
      name = obj.optString("name", "Logged Food").trim().ifBlank { "Logged Food" }.take(100),
      brand = obj.optString("brand").trim().takeIf { it.isNotBlank() }?.take(80),
      restaurantName = restaurantName,
      barcode = barcode,
      sourceType = sourceType,
      servingLabel = obj.optString("servingLabel", "1 serving").trim().ifBlank { "1 serving" }.take(60),
      calories = obj.optLong("calories", 0L).coerceIn(0L, 10_000L),
      proteinG = obj.optLong("proteinG", 0L).coerceIn(0L, 1_000L),
      carbsG = obj.optLong("carbsG", 0L).coerceIn(0L, 1_000L),
      fatG = obj.optLong("fatG", 0L).coerceIn(0L, 1_000L),
      saturatedFatG = obj.optLong("saturatedFatG", 0L).coerceIn(0L, 500L),
      transFatG = obj.optLong("transFatG", 0L).coerceIn(0L, 200L),
      sugarsG = obj.optLong("sugarsG", 0L).coerceIn(0L, 1_000L),
      addedSugarsG = obj.optLong("addedSugarsG", 0L).coerceIn(0L, 1_000L),
      fiberG = obj.optLong("fiberG", 0L).coerceIn(0L, 500L),
      sodiumMg = obj.optLong("sodiumMg", 0L).coerceIn(0L, 20_000L),
      cholesterolMg = obj.optLong("cholesterolMg", 0L).coerceIn(0L, 5_000L),
      ingredientsSummary = obj.optString("ingredientsSummary").trim().takeIf { it.isNotBlank() }?.take(220),
      isAiEstimate = isAiEstimate,
    )
  }

  private companion object {
    const val TAG = "WellnessAiService"
    const val PRIMARY_TIMEOUT_MS = 25_000L
    const val FALLBACK_TIMEOUT_MS = 35_000L
    const val IMAGE_TIMEOUT_MS = 60_000L

    val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
      "unavailable",
      "overloaded",
      "high demand",
      "resource exhausted",
      "resource_exhausted",
      "quota",
      "rate limit",
      "too many requests",
      "deadline exceeded",
    )
  }
}
