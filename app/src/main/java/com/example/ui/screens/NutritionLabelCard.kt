package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MealType
import com.example.model.NutritionLookupResult
import kotlin.math.roundToLong

@Composable
fun NutritionFactsPreviewCard(
  item: NutritionLookupResult,
  initialMealType: MealType = MealType.SNACK,
  logButtonLabel: String = "Log to Food Journal",
  onLog: (scaled: NutritionLookupResult, mealType: MealType) -> Unit,
  modifier: Modifier = Modifier,
) {
  var multiplier by remember(item) { mutableFloatStateOf(1f) }
  var selectedMeal by remember(item) { mutableStateOf(initialMealType) }
  val multipliers = listOf(0.5f, 1f, 1.5f, 2f)

  fun scale(value: Long): Long = (value * multiplier).roundToLong()
  fun scaleNullable(value: Long?): Long? = value?.let { (it * multiplier).roundToLong() }

  val scaledCalories = scale(item.calories)
  val scaledProtein = scale(item.proteinG)
  val scaledCarbs = scale(item.carbsG)
  val scaledFat = scale(item.fatG)
  val scaledSatFat = scaleNullable(item.saturatedFatG)
  val scaledTransFat = scaleNullable(item.transFatG)
  val scaledSugars = scaleNullable(item.sugarsG)
  val scaledAddedSugars = scaleNullable(item.addedSugarsG)
  val scaledFiber = scaleNullable(item.fiberG)
  val scaledSodium = scaleNullable(item.sodiumMg)
  val scaledChol = scaleNullable(item.cholesterolMg)

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = item.name,
            style = MaterialTheme.typography.titleLarge,
          )
          val origin = item.restaurantName ?: item.brand
          if (!origin.isNullOrBlank()) {
            Text(
              text = origin,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = if (multiplier == 1f) item.servingLabel else "${multiplier}x · ${item.servingLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          if (!item.nutriScore.isNullOrBlank()) {
            Surface(
              color = when (item.nutriScore) {
                "A", "B" -> MaterialTheme.colorScheme.primaryContainer
                "C" -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.errorContainer
              },
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = "Nutri-Score ${item.nutriScore}",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Surface(
            color = if (item.isAiEstimate) {
              MaterialTheme.colorScheme.secondaryContainer
            } else {
              MaterialTheme.colorScheme.primaryContainer
            },
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = if (item.isAiEstimate) "AI Estimate" else "Verified DB",
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      }

      HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Calories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("$scaledCalories kcal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      NutritionRow("Total Fat", "${scaledFat}g", bold = true)
      if (scaledSatFat != null) NutritionRow("  Saturated Fat", "${scaledSatFat}g")
      if (scaledTransFat != null) NutritionRow("  Trans Fat", "${scaledTransFat}g")
      if (scaledChol != null) NutritionRow("Cholesterol", "${scaledChol} mg", bold = true)
      if (scaledSodium != null) NutritionRow("Sodium", "${scaledSodium} mg", bold = true)
      NutritionRow("Total Carbohydrate", "${scaledCarbs}g", bold = true)
      if (scaledFiber != null) NutritionRow("  Dietary Fiber", "${scaledFiber}g")
      if (scaledSugars != null) {
        NutritionRow(
          label = "  Total Sugars",
          value = "${scaledSugars}g",
          highlight = scaledSugars >= 15L,
        )
      }
      if (scaledAddedSugars != null) NutritionRow("    Added Sugars", "${scaledAddedSugars}g")
      NutritionRow("Protein", "${scaledProtein}g", bold = true)

      if (!item.ingredientsSummary.isNullOrBlank()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
          text = item.ingredientsSummary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Text("Servings", style = MaterialTheme.typography.labelMedium)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        multipliers.forEach { m ->
          val label = if (m == 1f) "1x" else "${m}x"
          FilterChip(
            selected = multiplier == m,
            onClick = { multiplier = m },
            label = { Text(label) },
          )
        }
      }

      Text("Meal", style = MaterialTheme.typography.labelMedium)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MealType.entries.forEach { meal ->
          FilterChip(
            selected = selectedMeal == meal,
            onClick = { selectedMeal = meal },
            label = { Text(meal.label) },
          )
        }
      }

      Spacer(modifier = Modifier.height(2.dp))
      Button(
        onClick = {
          val scaledItem = item.copy(
            servingLabel = if (multiplier == 1f) item.servingLabel else "${multiplier}x ${item.servingLabel}".take(60),
            calories = scaledCalories,
            proteinG = scaledProtein,
            carbsG = scaledCarbs,
            fatG = scaledFat,
            saturatedFatG = scaledSatFat,
            transFatG = scaledTransFat,
            sugarsG = scaledSugars,
            addedSugarsG = scaledAddedSugars,
            fiberG = scaledFiber,
            sodiumMg = scaledSodium,
            cholesterolMg = scaledChol,
          )
          onLog(scaledItem, selectedMeal)
        },
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("log_nutrition_lookup_button"),
      ) {
        Text(logButtonLabel)
      }
    }
  }
}

@Composable
private fun NutritionRow(
  label: String,
  value: String,
  bold: Boolean = false,
  highlight: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
      color = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (bold || highlight) FontWeight.SemiBold else FontWeight.Normal,
      color = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
  }
}
