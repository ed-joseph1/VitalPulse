package com.example.ai

import android.util.Log
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.model.CoachChatMessage
import com.example.model.GeneratedRecipe
import com.example.model.MealType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

  private companion object {
    const val TAG = "WellnessAiService"
    const val PRIMARY_TIMEOUT_MS = 25_000L
    const val FALLBACK_TIMEOUT_MS = 35_000L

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
