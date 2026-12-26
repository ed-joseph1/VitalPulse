package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.GoalFocus
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.model.WaterUnit
import com.example.model.WeightUnit
import com.example.ui.theme.HydrationAccent
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun GoalsPlannerScreen(
  goalsState: UiState<UserGoals>,
  userEmail: String?,
  diagnosticCount: Int,
  onSaveGoals: (
    displayName: String,
    calorieTarget: Long,
    proteinTargetG: Long,
    carbsTargetG: Long,
    fatTargetG: Long,
    stepsTarget: Long,
    activeCaloriesTarget: Long,
    activeMinutesTarget: Long,
    waterTargetMl: Long,
    waterUnit: WaterUnit,
    weightUnit: WeightUnit,
    targetWeightKg: Double?,
    goalFocus: GoalFocus,
  ) -> Unit,
  onUpdateWaterUnit: (WaterUnit) -> Unit,
  onUpdateWeightUnit: (WeightUnit) -> Unit,
  onOpenErrorReporter: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val remoteGoals = (goalsState as? UiState.Success)?.data ?: UserGoals()

  var displayName by remember(remoteGoals.userId) { mutableStateOf(remoteGoals.displayName) }
  var selectedFocus by remember(remoteGoals.userId) { mutableStateOf(remoteGoals.focusEnum()) }
  var calorieTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.calorieTarget) }
  var proteinTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.proteinTargetG) }
  var carbsTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.carbsTargetG) }
  var fatTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.fatTargetG) }
  var stepsTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.stepsTarget) }
  var activeCaloriesTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.activeCaloriesTarget) }
  var activeMinutesTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.activeMinutesTarget) }
  var waterTarget by remember(remoteGoals.userId) { mutableLongStateOf(remoteGoals.waterTargetMl) }
  var waterUnit by remember(remoteGoals.userId) { mutableStateOf(remoteGoals.waterUnitEnum()) }
  var weightUnit by remember(remoteGoals.userId) { mutableStateOf(remoteGoals.weightUnitEnum()) }
  var targetWeightText by remember(remoteGoals.userId) {
    val unit = remoteGoals.weightUnitEnum()
    mutableStateOf(remoteGoals.targetWeightKg?.let { unit.formatNumber(it) } ?: "")
  }
  var targetWeightError by remember { mutableStateOf<String?>(null) }

  val switchWeightUnit: (WeightUnit) -> Unit = { newUnit ->
    if (weightUnit != newUnit) {
      val currentNumber = targetWeightText.trim().toDoubleOrNull()
      if (currentNumber != null) {
        val currentKg = weightUnit.toKg(currentNumber)
        targetWeightText = newUnit.formatNumber(currentKg)
      }
      weightUnit = newUnit
      targetWeightError = null
      onUpdateWeightUnit(newUnit)
    }
  }

  LaunchedEffect(remoteGoals) {
    if (remoteGoals.userId.isNotBlank()) {
      val unit = remoteGoals.weightUnitEnum()
      displayName = remoteGoals.displayName
      selectedFocus = remoteGoals.focusEnum()
      calorieTarget = remoteGoals.calorieTarget
      proteinTarget = remoteGoals.proteinTargetG
      carbsTarget = remoteGoals.carbsTargetG
      fatTarget = remoteGoals.fatTargetG
      stepsTarget = remoteGoals.stepsTarget
      activeCaloriesTarget = remoteGoals.activeCaloriesTarget
      activeMinutesTarget = remoteGoals.activeMinutesTarget
      waterTarget = remoteGoals.waterTargetMl
      waterUnit = remoteGoals.waterUnitEnum()
      weightUnit = unit
      targetWeightText = remoteGoals.targetWeightKg?.let { unit.formatNumber(it) } ?: ""
    }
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
        Column {
          Text("Goals & Settings", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Manage measurement units, fitness focus, and daily nutrition targets.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Measurement Units Settings Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_units_card"),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Text("Measurement Units", style = MaterialTheme.typography.titleLarge)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WaterDrop,
                  contentDescription = "Water units",
                  tint = HydrationAccent,
                )
                Column {
                  Text("Water Intake", style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = "Applies to tracking, goals, and quick-add buttons.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                WaterUnit.entries.forEachIndexed { index, unit ->
                  SegmentedButton(
                    selected = waterUnit == unit,
                    onClick = {
                      if (waterUnit != unit) {
                        waterUnit = unit
                        onUpdateWaterUnit(unit)
                      }
                    },
                    shape = SegmentedButtonDefaults.itemShape(
                      index = index,
                      count = WaterUnit.entries.size,
                    ),
                    modifier = Modifier.testTag("water_unit_segment_${unit.name.lowercase()}"),
                  ) {
                    Text(if (unit == WaterUnit.OZ) "Ounces (oz)" else "Milliliters (ml)")
                  }
                }
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.MonitorWeight,
                  contentDescription = "Weight units",
                  tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                  Text("Weight & Target Weight", style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = "Applies to target weight, weigh-ins, and trends.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                WeightUnit.entries.forEachIndexed { index, unit ->
                  SegmentedButton(
                    selected = weightUnit == unit,
                    onClick = { switchWeightUnit(unit) },
                    shape = SegmentedButtonDefaults.itemShape(
                      index = index,
                      count = WeightUnit.entries.size,
                    ),
                    modifier = Modifier.testTag("weight_unit_segment_${unit.name.lowercase()}"),
                  ) {
                    Text(if (unit == WeightUnit.LB) "Pounds (lb)" else "Kilograms (kg)")
                  }
                }
              }
            }
          }
        }
      }

      // Focus Presets
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Goal Focus", style = MaterialTheme.typography.titleLarge)
          GoalFocus.entries.forEach { focus ->
            val isSelected = selectedFocus == focus
            Surface(
              onClick = {
                selectedFocus = focus
                calorieTarget = focus.calorieTarget
                proteinTarget = focus.proteinG
                carbsTarget = focus.carbsG
                fatTarget = focus.fatG
                stepsTarget = focus.stepsTarget
                activeCaloriesTarget = focus.activeCaloriesTarget
                activeMinutesTarget = focus.activeMinutesTarget
                waterTarget = focus.waterTargetMl
              },
              color = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surface
              },
              shape = MaterialTheme.shapes.medium,
              tonalElevation = if (isSelected) 2.dp else 1.dp,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("goal_focus_${focus.name}"),
            ) {
              Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = focus.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isSelected) {
                      MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                      MaterialTheme.colorScheme.onSurface
                    },
                  )
                  Text(
                    text = focus.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) {
                      MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  )
                }
                if (isSelected) {
                  Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
            }
          }
        }
      }

      // Nutrition Targets
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("Nutrition Targets", style = MaterialTheme.typography.titleLarge)

            GoalSlider(
              label = "Daily Calorie Target",
              value = calorieTarget,
              valueLabel = "$calorieTarget kcal",
              range = 1200f..4000f,
              step = 50L,
              onValueChange = { calorieTarget = it },
            )
            GoalSlider(
              label = "Protein",
              value = proteinTarget,
              valueLabel = "${proteinTarget}g",
              range = 40f..300f,
              step = 5L,
              onValueChange = { proteinTarget = it },
            )
            GoalSlider(
              label = "Carbohydrates",
              value = carbsTarget,
              valueLabel = "${carbsTarget}g",
              range = 50f..500f,
              step = 5L,
              onValueChange = { carbsTarget = it },
            )
            GoalSlider(
              label = "Fats",
              value = fatTarget,
              valueLabel = "${fatTarget}g",
              range = 25f..180f,
              step = 5L,
              onValueChange = { fatTarget = it },
            )
          }
        }
      }

      // Smartwatch & Activity Targets
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("Smartwatch & Activity Targets", style = MaterialTheme.typography.titleLarge)

            GoalSlider(
              label = "Daily Steps Goal",
              value = stepsTarget,
              valueLabel = "$stepsTarget steps",
              range = 2000f..25000f,
              step = 500L,
              onValueChange = { stepsTarget = it },
            )
            GoalSlider(
              label = "Active Burn Goal",
              value = activeCaloriesTarget,
              valueLabel = "$activeCaloriesTarget kcal",
              range = 150f..1500f,
              step = 25L,
              onValueChange = { activeCaloriesTarget = it },
            )
            GoalSlider(
              label = "Active Exercise Minutes",
              value = activeMinutesTarget,
              valueLabel = "$activeMinutesTarget min",
              range = 15f..180f,
              step = 5L,
              onValueChange = { activeMinutesTarget = it },
            )
            if (waterUnit == WaterUnit.OZ) {
              val targetOz = WaterUnit.OZ.fromMl(waterTarget).roundToLong().coerceIn(32L, 168L)
              GoalSlider(
                label = "Hydration Target",
                value = targetOz,
                valueLabel = "$targetOz oz",
                range = 32f..168f,
                step = 4L,
                onValueChange = { oz -> waterTarget = WaterUnit.OZ.toMl(oz.toDouble()).coerceIn(500L, 10_000L) },
              )
            } else {
              GoalSlider(
                label = "Hydration Target",
                value = waterTarget,
                valueLabel = "$waterTarget ml",
                range = 1000f..5000f,
                step = 250L,
                onValueChange = { waterTarget = it },
              )
            }
          }
        }
      }

      // Profile Name, Target Weight & Save
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            OutlinedTextField(
              value = displayName,
              onValueChange = { displayName = it.take(80) },
              label = { Text("Profile Name") },
              leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_name_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = targetWeightText,
                onValueChange = {
                  targetWeightText = it
                  targetWeightError = null
                },
                label = { Text("Target Weight (${weightUnit.shortLabel}, optional)") },
                placeholder = { Text(if (weightUnit == WeightUnit.LB) "e.g., 150.0" else "e.g., 68.0") },
                leadingIcon = { Icon(Icons.Rounded.MonitorWeight, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = targetWeightError != null,
                modifier = Modifier
                  .weight(1f)
                  .testTag("target_weight_input"),
              )
              OutlinedButton(
                onClick = {
                  switchWeightUnit(if (weightUnit == WeightUnit.LB) WeightUnit.KG else WeightUnit.LB)
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                modifier = Modifier.testTag("target_weight_unit_toggle"),
              ) {
                Text(weightUnit.shortLabel)
              }
            }
            if (targetWeightError != null) {
              Text(
                text = targetWeightError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }

            Button(
              onClick = {
                val trimmed = targetWeightText.trim()
                val parsedTargetKg = if (trimmed.isEmpty()) {
                  null
                } else {
                  val entered = trimmed.toDoubleOrNull()
                  val kg = entered?.let { weightUnit.toKg(it) }
                  if (kg == null || kg !in 20.0..400.0) {
                    targetWeightError = if (weightUnit == WeightUnit.LB) {
                      "Enter a weight between 44 and 880 lb."
                    } else {
                      "Enter a weight between 20 and 400 kg."
                    }
                    return@Button
                  }
                  kg
                }
                onSaveGoals(
                  displayName.trim().ifBlank { "VitalPulse Member" },
                  calorieTarget,
                  proteinTarget,
                  carbsTarget,
                  fatTarget,
                  stepsTarget,
                  activeCaloriesTarget,
                  activeMinutesTarget,
                  waterTarget,
                  waterUnit,
                  weightUnit,
                  parsedTargetKg,
                  selectedFocus,
                )
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_goals_button"),
            ) {
              Icon(Icons.Rounded.Flag, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Save Daily Plan")
            }
          }
        }
      }

      // Error Reporter & Diagnostics Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text("Error Reporter & Diagnostics", style = MaterialTheme.typography.titleSmall)
              Text(
                text = if (diagnosticCount == 0) {
                  "All systems healthy · Report bugs or export logs"
                } else {
                  "$diagnosticCount diagnostic event(s) recorded"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            FilledTonalButton(
              onClick = onOpenErrorReporter,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("open_error_reporter_button"),
            ) {
              Icon(Icons.Rounded.BugReport, contentDescription = "Open error reporter")
              Spacer(modifier = Modifier.width(6.dp))
              Text("Report")
            }
          }
        }
      }

      // Account Card
      item {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          ),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Signed-in Account", style = MaterialTheme.typography.titleSmall)
              Text(
                text = userEmail ?: "Google Account Connected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            OutlinedButton(
              onClick = onSignOut,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = "Sign out",
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Sign Out")
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
private fun GoalSlider(
  label: String,
  value: Long,
  valueLabel: String,
  range: ClosedFloatingPointRange<Float>,
  step: Long,
  onValueChange: (Long) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(label, style = MaterialTheme.typography.titleSmall)
      Text(
        text = valueLabel,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    Slider(
      value = value.toFloat().coerceIn(range.start, range.endInclusive),
      onValueChange = { raw ->
        val snapped = ((raw / step).roundToLong() * step)
          .coerceIn(range.start.toLong(), range.endInclusive.toLong())
        onValueChange(snapped)
      },
      valueRange = range,
    )
  }
}
