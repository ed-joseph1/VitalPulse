package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CoachChatMessage
import com.example.model.GeneratedRecipe
import com.example.model.GeneratedTrainingSession
import com.example.model.MealType
import com.example.model.TrainingEquipment
import com.example.model.TrainingFocus
import com.example.viewmodel.ExerciseVisualState
import com.example.viewmodel.RecipeGenerationState
import com.example.viewmodel.TrainingSessionState

@Composable
fun CoachScreen(
  messages: List<CoachChatMessage>,
  streamingText: String?,
  isCoachLoading: Boolean,
  coachError: String?,
  recipeState: RecipeGenerationState,
  trainingState: TrainingSessionState,
  exerciseVisuals: Map<Int, ExerciseVisualState>,
  onSendCoachMessage: (String) -> Unit,
  onDismissCoachError: () -> Unit,
  onGenerateRecipe: (MealType, String, String) -> Unit,
  onLogRecipe: (GeneratedRecipe) -> Unit,
  onGenerateTraining: (TrainingFocus, Long, TrainingEquipment, String) -> Unit,
  onGenerateExerciseVisual: (Int) -> Unit,
  onLogTrainingSession: (GeneratedTrainingSession) -> Unit,
  onOpenErrorReporter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier = Modifier
        .widthIn(max = 720.dp)
        .fillMaxSize()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("AI Wellness Coach", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Personalized coaching, healthy recipes & guided training",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = "AI Coach",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
      }

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
          modifier = Modifier.testTag("coach_tab_chat"),
        ) {
          Text("Chat", maxLines = 1)
        }
        SegmentedButton(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
          modifier = Modifier.testTag("coach_tab_recipes"),
        ) {
          Text("Recipes", maxLines = 1)
        }
        SegmentedButton(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
          modifier = Modifier.testTag("coach_tab_training"),
        ) {
          Text("Training", maxLines = 1)
        }
      }

      when (selectedTab) {
        0 -> CoachChatPane(
          messages = messages,
          streamingText = streamingText,
          isLoading = isCoachLoading,
          errorMessage = coachError,
          onSend = onSendCoachMessage,
          onDismissError = onDismissCoachError,
          onOpenErrorReporter = onOpenErrorReporter,
          modifier = Modifier.weight(1f),
        )
        1 -> HealthyRecipesPane(
          recipeState = recipeState,
          onGenerate = onGenerateRecipe,
          onLogRecipe = onLogRecipe,
          onOpenErrorReporter = onOpenErrorReporter,
          modifier = Modifier.weight(1f),
        )
        else -> TrainingStudioPane(
          trainingState = trainingState,
          exerciseVisuals = exerciseVisuals,
          onGenerateSession = onGenerateTraining,
          onGenerateVisual = onGenerateExerciseVisual,
          onLogSession = onLogTrainingSession,
          onOpenErrorReporter = onOpenErrorReporter,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun CoachChatPane(
  messages: List<CoachChatMessage>,
  streamingText: String?,
  isLoading: Boolean,
  errorMessage: String?,
  onSend: (String) -> Unit,
  onDismissError: () -> Unit,
  onOpenErrorReporter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var inputText by remember { mutableStateOf("") }
  val listState = rememberLazyListState()

  val quickPrompts = listOf(
    "How am I doing on today's macros?",
    "Suggest a 15-min recovery workout",
    "High-protein dinner ideas for my target",
    "Am I hydrated enough today?",
  )

  LaunchedEffect(messages.size, streamingText) {
    val targetIndex = (messages.size + if (streamingText != null) 1 else 0 - 1).coerceAtLeast(0)
    if (targetIndex > 0) {
      listState.animateScrollToItem(targetIndex)
    }
  }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      quickPrompts.forEach { prompt ->
        AssistChip(
          onClick = { if (!isLoading) onSend(prompt) },
          label = { Text(prompt, style = MaterialTheme.typography.labelMedium) },
        )
      }
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(vertical = 4.dp),
    ) {
      items(messages, key = { it.id }) { msg ->
        ChatBubble(fromUser = msg.fromUser, text = msg.text)
      }

      if (streamingText != null) {
        item(key = "streaming") {
          ChatBubble(
            fromUser = false,
            text = streamingText.ifBlank { "Thinking..." },
            isStreaming = true,
          )
        }
      }
    }

    if (errorMessage != null) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onOpenErrorReporter) {
              Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Report Issue")
            }
            TextButton(onClick = onDismissError) {
              Text("Dismiss")
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = inputText,
        onValueChange = { inputText = it },
        placeholder = { Text("Ask your AI fitness & nutrition coach...") },
        maxLines = 3,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
          .weight(1f)
          .testTag("coach_chat_input"),
      )
      FilledIconButton(
        onClick = {
          val msg = inputText.trim()
          if (msg.isNotEmpty()) {
            inputText = ""
            onSend(msg)
          }
        },
        enabled = !isLoading && inputText.isNotBlank(),
        modifier = Modifier
          .size(48.dp)
          .testTag("coach_send_button"),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
        }
      }
    }
  }
}

@Composable
private fun ChatBubble(
  fromUser: Boolean,
  text: String,
  isStreaming: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start,
  ) {
    Surface(
      color = if (fromUser) {
        MaterialTheme.colorScheme.primary
      } else {
        MaterialTheme.colorScheme.surface
      },
      shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (fromUser) 18.dp else 4.dp,
        bottomEnd = if (fromUser) 4.dp else 18.dp,
      ),
      tonalElevation = if (fromUser) 0.dp else 2.dp,
      modifier = Modifier.widthIn(max = 520.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(
          text = text,
          style = MaterialTheme.typography.bodyMedium,
          color = if (fromUser) {
            MaterialTheme.colorScheme.onPrimary
          } else {
            MaterialTheme.colorScheme.onSurface
          },
        )
        if (isStreaming) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Streaming live...",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

@Composable
private fun HealthyRecipesPane(
  recipeState: RecipeGenerationState,
  onGenerate: (MealType, String, String) -> Unit,
  onLogRecipe: (GeneratedRecipe) -> Unit,
  onOpenErrorReporter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedMeal by remember { mutableStateOf(MealType.DINNER) }
  var dietaryFocus by remember { mutableStateOf("High protein, whole foods") }
  var ingredients by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    contentPadding = PaddingValues(bottom = 24.dp),
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("AI Healthy Recipe Builder", style = MaterialTheme.typography.titleLarge)

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            MealType.entries.forEach { meal ->
              FilterChip(
                selected = selectedMeal == meal,
                onClick = { selectedMeal = meal },
                label = { Text(meal.label) },
              )
            }
          }

          OutlinedTextField(
            value = dietaryFocus,
            onValueChange = { dietaryFocus = it.take(120) },
            label = { Text("Dietary Focus or Craving") },
            placeholder = { Text("e.g., Mediterranean, dairy-free, quick 20-min") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("recipe_preferences_input"),
          )

          OutlinedTextField(
            value = ingredients,
            onValueChange = { ingredients = it.take(200) },
            label = { Text("Ingredients on Hand (optional)") },
            placeholder = { Text("e.g., salmon, spinach, quinoa, lemon") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("recipe_ingredients_input"),
          )

          val isLoading = recipeState is RecipeGenerationState.Loading
          Button(
            onClick = { onGenerate(selectedMeal, dietaryFocus, ingredients) },
            enabled = !isLoading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("generate_recipe_button"),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Crafting Recipe...")
            } else {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Generate Healthy Recipe")
            }
          }
        }
      }
    }

    when (recipeState) {
      RecipeGenerationState.Idle -> {
        item {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text("Tailored to your calorie & macro targets", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Tap Generate above to get a custom recipe with macros and 1-tap Food Journal logging.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      RecipeGenerationState.Loading -> Unit

      is RecipeGenerationState.Error -> {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = recipeState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              TextButton(onClick = onOpenErrorReporter) {
                Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Report Issue")
              }
            }
          }
        }
      }

      is RecipeGenerationState.Success -> {
        val recipe = recipeState.recipe
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.large,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("generated_recipe_card"),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(recipe.recipeName, style = MaterialTheme.typography.headlineSmall)
              if (recipe.summary.isNotBlank()) {
                Text(
                  text = recipe.summary,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(10.dp),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      Icons.Rounded.Schedule,
                      contentDescription = null,
                      modifier = Modifier.size(15.dp),
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                      text = "${recipe.prepTimeMinutes} min · ${recipe.servings} serving(s)",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
                Text(
                  text = "${recipe.caloriesPerServing} kcal",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }

              Text(
                text = "P ${recipe.proteinG}g · C ${recipe.carbsG}g · F ${recipe.fatG}g (per serving)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              HorizontalDivider()

              Text("Ingredients", style = MaterialTheme.typography.titleMedium)
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                recipe.ingredients.forEach { ing ->
                  Text("• $ing", style = MaterialTheme.typography.bodyMedium)
                }
              }

              HorizontalDivider()

              Text("Instructions", style = MaterialTheme.typography.titleMedium)
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recipe.steps.forEachIndexed { idx, step ->
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      text = "${idx + 1}.",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(step, style = MaterialTheme.typography.bodyMedium)
                  }
                }
              }

              FilledTonalButton(
                onClick = { onLogRecipe(recipe) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("log_generated_recipe_button"),
              ) {
                Icon(Icons.Rounded.Restaurant, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Log 1 Serving to Food Journal")
              }
            }
          }
        }
      }
    }
  }
}
