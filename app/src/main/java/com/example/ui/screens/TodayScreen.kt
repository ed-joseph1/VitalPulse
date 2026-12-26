package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DailyActivitySummary
import com.example.model.FoodLogEntry
import com.example.model.HeartRateEntry
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.model.WaterUnit
import com.example.model.WeightEntry
import com.example.model.WorkoutEntry
import com.example.ui.components.DateSwitcherBar
import com.example.ui.components.DualVitalityRings
import com.example.ui.components.MacroProgressBar
import com.example.ui.theme.CarbsAccent
import com.example.ui.theme.FatAccent
import com.example.ui.theme.HeartRateAccent
import com.example.ui.theme.HydrationAccent
import com.example.ui.theme.ProteinAccent
import kotlin.math.roundToInt

@Composable
fun TodayScreen(
  dateKey: String,
  goalsState: UiState<UserGoals>,
  foodLogsState: UiState<List<FoodLogEntry>>,
  activityState: UiState<DailyActivitySummary>,
  workoutsState: UiState<List<WorkoutEntry>>,
  heartRateLogsState: UiState<List<HeartRateEntry>>,
  weightLogsState: UiState<List<WeightEntry>>,
  isSyncing: Boolean,
  onShiftDate: (Long) -> Unit,
  onSyncWatch: () -> Unit,
  onAddWater: (Long) -> Unit,
  onSetWater: (Long) -> Unit,
  onOpenAddFood: () -> Unit,
  onOpenRestaurantPicker: () -> Unit,
  onOpenScanner: () -> Unit,
  onOpenWatchTab: () -> Unit,
  onOpenVitalsTab: () -> Unit,
  onOpenCoachTab: () -> Unit,
  onOpenFoodTab: () -> Unit,
  onOpenSettingsTab: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val goals = (goalsState as? UiState.Success)?.data ?: UserGoals()
  val waterUnit = goals.waterUnitEnum()
  val foods = (foodLogsState as? UiState.Success)?.data ?: emptyList()
  val activity = (activityState as? UiState.Success)?.data ?: DailyActivitySummary(dateKey = dateKey)
  val workouts = (workoutsState as? UiState.Success)?.data ?: emptyList()
  val latestHr = (heartRateLogsState as? UiState.Success)?.data?.firstOrNull()
  val latestWeight = (weightLogsState as? UiState.Success)?.data?.firstOrNull()

  val totalCaloriesEaten = foods.sumOf { it.calories }
  val totalProtein = foods.sumOf { it.proteinG }
  val totalCarbs = foods.sumOf { it.carbsG }
  val totalFat = foods.sumOf { it.fatG }
  val totalSugars = foods.sumOf { it.sugarsG ?: 0L }
  val totalSodium = foods.sumOf { it.sodiumMg ?: 0L }
  val totalFiber = foods.sumOf { it.fiberG ?: 0L }

  var showCustomWaterDialog by remember { mutableStateOf(false) }

  if (showCustomWaterDialog) {
    CustomWaterDialog(
      currentWaterMl = activity.waterMl,
      waterUnit = waterUnit,
      onDismiss = { showCustomWaterDialog = false },
      onAddAmount = { delta ->
        onAddWater(delta)
        showCustomWaterDialog = false
      },
      onSetTotal = { total ->
        onSetWater(total)
        showCustomWaterDialog = false
      },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 720.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Hello, ${goals.displayName.substringBefore(" ")}",
              style = MaterialTheme.typography.headlineMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${goals.focusEnum().label} Plan",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            onClick = onOpenWatchTab,
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.testTag("today_watch_chip"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Watch,
                contentDescription = "Smartwatch sync status",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = if (activity.syncedAtEpochMs > 0L) "Watch Synced" else "Connect Watch",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }
      }

      item {
        DateSwitcherBar(
          dateKey = dateKey,
          onPreviousDay = { onShiftDate(-1) },
          onNextDay = { onShiftDate(1) },
        )
      }

      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
              DualVitalityRings(
                caloriesEaten = totalCaloriesEaten,
                caloriesTarget = goals.calorieTarget,
                caloriesBurned = activity.activeCaloriesBurned,
                steps = activity.steps,
                stepsTarget = goals.stepsTarget,
              )

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                MetricRow(
                  icon = Icons.Rounded.Restaurant,
                  label = "Food Intake",
                  value = "$totalCaloriesEaten / ${goals.calorieTarget} kcal",
                )
                MetricRow(
                  icon = Icons.Rounded.LocalFireDepartment,
                  label = "Watch Burn",
                  value = "${activity.activeCaloriesBurned} kcal",
                )
                MetricRow(
                  icon = Icons.Rounded.DirectionsWalk,
                  label = "Watch Steps",
                  value = "${activity.steps} / ${goals.stepsTarget}",
                )
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = onOpenAddFood,
                  shape = RoundedCornerShape(14.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("today_add_food_button"),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Log Food", maxLines = 1)
                }
                FilledTonalButton(
                  onClick = onOpenRestaurantPicker,
                  shape = RoundedCornerShape(14.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("today_restaurant_menu_button"),
                ) {
                  Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Restaurants", maxLines = 1)
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilledTonalButton(
                  onClick = onOpenScanner,
                  shape = RoundedCornerShape(14.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("today_scan_food_button"),
                ) {
                  Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Scan QR", maxLines = 1)
                }
                OutlinedButton(
                  onClick = onSyncWatch,
                  enabled = !isSyncing,
                  shape = RoundedCornerShape(14.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("today_sync_watch_button"),
                ) {
                  if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  } else {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                  }
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Sync Watch", maxLines = 1)
                }
              }
            }
          }
        }
      }

      // Heart Rate & Weight Quick Snapshot
      item {
        Card(
          onClick = onOpenVitalsTab,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_vitals_card"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Heart Rate",
                tint = HeartRateAccent,
                modifier = Modifier.size(22.dp),
              )
              Column {
                Text(
                  text = "Heart Rate",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = latestHr?.let { "${it.bpm} bpm" }
                    ?: if (activity.avgHeartRateBpm > 0L) "${activity.avgHeartRateBpm} bpm" else "Log BPM",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Rounded.MonitorWeight,
                contentDescription = "Weight",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
              Column {
                Text(
                  text = "Body Weight",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = latestWeight?.let { goals.weightUnitEnum().formatValue(it.weightKg) } ?: "Log Weight",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
            }
          }
        }
      }

      // Upgraded Water & Hydration Tracker Card
      item {
        val targetMl = goals.waterTargetMl.coerceAtLeast(500L)
        val rawRatio = (activity.waterMl.toFloat() / targetMl.toFloat()).coerceIn(0f, 1f)
        val waterFraction by animateFloatAsState(
          targetValue = rawRatio,
          animationSpec = tween(durationMillis = 550),
          label = "waterProgress",
        )
        val pct = (rawRatio * 100f).roundToInt()
        val remainingMl = (targetMl - activity.waterMl).coerceAtLeast(0L)

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_water_card"),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WaterDrop,
                  contentDescription = "Water Intake",
                  tint = HydrationAccent,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text("Water & Hydration", style = MaterialTheme.typography.titleLarge)
                  Text(
                    text = if (remainingMl == 0L) {
                      "Daily hydration goal reached!"
                    } else {
                      "${waterUnit.formatValue(remainingMl)} remaining today"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (remainingMl == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                  color = HydrationAccent.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelLarge,
                    color = HydrationAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
                IconButton(
                  onClick = onOpenSettingsTab,
                  modifier = Modifier.testTag("today_water_settings_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Change water unit in settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "${waterUnit.formatValue(activity.waterMl)} consumed",
                  style = MaterialTheme.typography.labelMedium,
                )
                Text(
                  text = "Goal: ${waterUnit.formatValue(targetMl)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(12.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(fraction = waterFraction)
                    .height(12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HydrationAccent),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              waterUnit.quickAddOptions.forEachIndexed { index, (amountMl, label) ->
                FilledTonalButton(
                  onClick = { onAddWater(amountMl) },
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("water_quick_add_$index"),
                ) {
                  if (index == 0) {
                    Icon(Icons.Rounded.LocalDrink, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                  }
                  Text(label, maxLines = 1)
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { onAddWater(-waterUnit.quickSubtractMl) },
                enabled = activity.waterMl > 0L,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .weight(1f)
                  .testTag("water_quick_subtract"),
              ) {
                Text(waterUnit.quickSubtractLabel)
              }
              OutlinedButton(
                onClick = { showCustomWaterDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .weight(1f)
                  .testTag("water_custom_button"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Custom ${waterUnit.shortLabel}")
              }
            }
          }
        }
      }

      // Google AI Coach & Recipe Shortcut
      item {
        Card(
          onClick = onOpenCoachTab,
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
          ),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_ai_coach_card"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = "AI Coach",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Ask VitalPulse AI Coach",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = "Get macro advice, hydration tips, or generate a healthy recipe.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Daily Macros", style = MaterialTheme.typography.titleLarge)
              TextButton(onClick = onOpenFoodTab) {
                Text("View Meals (${foods.size})")
              }
            }
            MacroProgressBar(
              label = "Protein",
              grams = totalProtein,
              targetGrams = goals.proteinTargetG,
              accentColor = ProteinAccent,
            )
            MacroProgressBar(
              label = "Carbs",
              grams = totalCarbs,
              targetGrams = goals.carbsTargetG,
              accentColor = CarbsAccent,
            )
            MacroProgressBar(
              label = "Fats",
              grams = totalFat,
              targetGrams = goals.fatTargetG,
              accentColor = FatAccent,
            )
            if (totalSugars > 0L || totalSodium > 0L || totalFiber > 0L) {
              Text(
                text = "Sugars ${totalSugars}g · Fiber ${totalFiber}g · Sodium ${totalSodium} mg",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      item {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          ),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Activity Summary", style = MaterialTheme.typography.titleMedium)
              TextButton(onClick = onOpenWatchTab) {
                Text("Watch Hub")
              }
            }
            Text(
              text = "${activity.activeMinutes} active min · ${"%.2f".format(activity.distanceMeters / 1000.0)} km · ${workouts.size} workout(s)",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Source: ${activity.sourceLabel}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      item { Spacer(modifier = Modifier.height(120.dp)) }
    }
  }
}

@Composable
fun CustomWaterDialog(
  currentWaterMl: Long,
  waterUnit: WaterUnit = WaterUnit.OZ,
  onDismiss: () -> Unit,
  onAddAmount: (Long) -> Unit,
  onSetTotal: (Long) -> Unit,
) {
  var amountText by remember(waterUnit) { mutableStateOf(waterUnit.defaultCustomInput) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Log Water Intake") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Current intake today: ${waterUnit.formatValue(currentWaterMl)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { raw ->
            amountText = if (waterUnit == WaterUnit.OZ) {
              raw.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
            } else {
              raw.filter { ch -> ch.isDigit() }.take(5)
            }
            error = null
          },
          label = { Text("Amount in ${waterUnit.label.lowercase()}") },
          keyboardOptions = KeyboardOptions(
            keyboardType = if (waterUnit == WaterUnit.OZ) KeyboardType.Decimal else KeyboardType.Number,
          ),
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_water_input"),
        )
        if (error != null) {
          Text(
            text = error.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val parsed = amountText.trim().toDoubleOrNull()
          val amountMl = parsed?.let { waterUnit.toMl(it) }
          if (amountMl == null || amountMl !in 1L..10_000L) {
            error = if (waterUnit == WaterUnit.OZ) {
              "Enter an amount between 0.1 and 338 oz."
            } else {
              "Enter an amount between 1 and 10,000 ml."
            }
            return@Button
          }
          onAddAmount(amountMl)
        },
        modifier = Modifier.testTag("custom_water_add_button"),
      ) {
        Text("Add Water")
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(
          onClick = {
            val parsed = amountText.trim().toDoubleOrNull()
            val totalMl = parsed?.let { waterUnit.toMl(it) }
            if (totalMl == null || totalMl !in 0L..20_000L) {
              error = if (waterUnit == WaterUnit.OZ) {
                "Enter a total between 0 and 676 oz."
              } else {
                "Enter a total between 0 and 20,000 ml."
              }
              return@TextButton
            }
            onSetTotal(totalMl)
          },
        ) {
          Text("Set Total")
        }
        TextButton(onClick = onDismiss) {
          Text("Cancel")
        }
      }
    },
  )
}

@Composable
private fun MetricRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
