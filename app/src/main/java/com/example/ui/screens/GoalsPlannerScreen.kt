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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
    targetWeightKg: Double?,
    goalFocus: GoalFocus,
  ) -> Unit,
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
  var targetWeightText by remember(remoteGoals.userId) {
    mutableStateOf(remoteGoals.targetWeightKg?.let { "%.1f".format(Locale.US, it) } ?: "")
  }

  LaunchedEffect(remoteGoals) {
    if (remoteGoals.userId.isNotBlank()) {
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
      targetWeightText = remoteGoals.targetWeightKg?.let { "%.1f".format(Locale.US, it) } ?: ""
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
          Text("Fitness Goal Planner", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Choose a focus preset or tune your daily nutrition, weight & watch targets.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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

            OutlinedTextField(
              value = targetWeightText,
              onValueChange = { targetWeightText = it },
              label = { Text("Target Weight (kg, optional)") },
              placeholder = { Text("e.g., 68.0") },
              leadingIcon = { Icon(Icons.Rounded.MonitorWeight, contentDescription = null) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("target_weight_input"),
            )

            Button(
              onClick = {
                val parsedTargetWeight = targetWeightText.trim().toDoubleOrNull()?.coerceIn(20.0, 400.0)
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
                  parsedTargetWeight,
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
