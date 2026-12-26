package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.example.model.DateUtils
import com.example.model.HeartRateContext
import com.example.model.HeartRateEntry
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.model.WeightEntry
import com.example.model.WeightUnit
import com.example.ui.components.WeightTrendChart
import com.example.ui.theme.HeartRateAccent
import com.example.ui.theme.HydrationAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun VitalsScreen(
  dateKey: String,
  goalsState: UiState<UserGoals>,
  activityState: UiState<DailyActivitySummary>,
  recentActivitiesState: UiState<List<DailyActivitySummary>>,
  heartRateLogsState: UiState<List<HeartRateEntry>>,
  weightLogsState: UiState<List<WeightEntry>>,
  isSyncing: Boolean,
  onSyncWatchNow: () -> Unit,
  onAddWater: (Long) -> Unit,
  onSetWater: (Long) -> Unit,
  onLogHeartRate: (Long, HeartRateContext) -> Unit,
  onDeleteHeartRate: (String) -> Unit,
  onLogWeight: (Double, Double?, String?) -> Unit,
  onDeleteWeight: (String) -> Unit,
  onUpdateWeightUnit: (WeightUnit) -> Unit,
  onOpenSettingsTab: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val goals = (goalsState as? UiState.Success)?.data ?: UserGoals()
  val waterUnit = goals.waterUnitEnum()
  val weightUnit = goals.weightUnitEnum()
  val useLbs = weightUnit == WeightUnit.LB
  val activity = (activityState as? UiState.Success)?.data ?: DailyActivitySummary(dateKey = dateKey)
  val recentActivities = (recentActivitiesState as? UiState.Success)?.data ?: emptyList()
  val hrLogs = (heartRateLogsState as? UiState.Success)?.data ?: emptyList()
  val weightLogs = (weightLogsState as? UiState.Success)?.data ?: emptyList()

  var showLogHrDialog by remember { mutableStateOf(false) }
  var showLogWeightDialog by remember { mutableStateOf(false) }
  var showCustomWaterDialog by remember { mutableStateOf(false) }

  val latestHr = hrLogs.firstOrNull()
  val restingAvgHr = remember(hrLogs) {
    val resting = hrLogs.filter { it.contextEnum() == HeartRateContext.RESTING }
    if (resting.isNotEmpty()) resting.map { it.bpm }.average().toLong() else null
  }
  val latestWeight = weightLogs.firstOrNull()

  if (showLogHrDialog) {
    LogHeartRateDialog(
      onDismiss = { showLogHrDialog = false },
      onSave = { bpm, ctx ->
        onLogHeartRate(bpm, ctx)
        showLogHrDialog = false
      },
    )
  }

  if (showLogWeightDialog) {
    LogWeightDialog(
      useLbs = useLbs,
      initialWeightKg = latestWeight?.weightKg ?: 70.0,
      onDismiss = { showLogWeightDialog = false },
      onSave = { kg, bodyFat, notes ->
        onLogWeight(kg, bodyFat, notes)
        showLogWeightDialog = false
      },
    )
  }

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
            Text("Vitals & Hydration", style = MaterialTheme.typography.headlineMedium)
            Text(
              text = "Heart rate, body weight & water intake synced with Health Connect",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = onSyncWatchNow,
            enabled = !isSyncing,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("vitals_sync_watch_button"),
          ) {
            if (isSyncing) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("Sync")
          }
        }
      }

      // Summary Row: Latest HR & Latest Weight
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.large,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.weight(1f),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Favorite,
                  contentDescription = "Heart rate",
                  tint = HeartRateAccent,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Heart Rate",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = latestHr?.let { "${it.bpm} bpm" } ?: "—",
                style = MaterialTheme.typography.headlineSmall,
              )
              Text(
                text = when {
                  restingAvgHr != null -> "Resting avg: $restingAvgHr bpm"
                  latestHr != null -> latestHr.contextEnum().label
                  else -> "Tap below to record"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(4.dp))
              FilledTonalButton(
                onClick = { showLogHrDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("open_log_heart_rate_button"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Log BPM")
              }
            }
          }

          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.large,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.weight(1f),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.MonitorWeight,
                    contentDescription = "Body weight",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Weight",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Surface(
                  onClick = {
                    onUpdateWeightUnit(if (useLbs) WeightUnit.KG else WeightUnit.LB)
                  },
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.testTag("weight_unit_toggle"),
                ) {
                  Text(
                    text = if (useLbs) "lb" else "kg",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }

              val displayVal = latestWeight?.let { entry ->
                val v = if (useLbs) entry.weightKg * 2.20462 else entry.weightKg
                "${"%.1f".format(v)} ${if (useLbs) "lb" else "kg"}"
              } ?: "—"

              Text(
                text = displayVal,
                style = MaterialTheme.typography.headlineSmall,
              )

              val deltaText = if (latestWeight != null && goals.targetWeightKg != null) {
                val diffKg = latestWeight.weightKg - goals.targetWeightKg
                val diffDisplay = if (useLbs) abs(diffKg) * 2.20462 else abs(diffKg)
                val unit = if (useLbs) "lb" else "kg"
                when {
                  abs(diffKg) < 0.2 -> "At goal weight!"
                  diffKg > 0 -> "${"%.1f".format(diffDisplay)} $unit to target"
                  else -> "${"%.1f".format(diffDisplay)} $unit under target"
                }
              } else {
                latestWeight?.bodyFatPercent?.let { "Body fat: ${"%.1f".format(it)}%" } ?: "Set target in Goals"
              }

              Text(
                text = deltaText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val latestBf = activity.bodyFatPercent ?: weightLogs.firstOrNull { it.bodyFatPercent != null }?.bodyFatPercent
              if (latestBf != null && goals.targetWeightKg != null) {
                Text(
                  text = "Body fat: ${"%.1f".format(latestBf)}%",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.secondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(modifier = Modifier.height(4.dp))
              Button(
                onClick = { showLogWeightDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("open_log_weight_button"),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Log Weight")
              }
            }
          }
        }
      }

      // Water & Hydration Tracker Card
      item {
        val targetMl = goals.waterTargetMl.coerceAtLeast(500L)
        val waterFraction by animateFloatAsState(
          targetValue = (activity.waterMl.toFloat() / targetMl.toFloat()).coerceIn(0f, 1f),
          animationSpec = tween(durationMillis = 550),
          label = "vitalsWaterProgress",
        )

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("vitals_water_card"),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WaterDrop,
                  contentDescription = "Water intake",
                  tint = HydrationAccent,
                )
                Text("Daily Water Intake", style = MaterialTheme.typography.titleLarge)
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "${waterUnit.formatValue(activity.waterMl, false)} / ${waterUnit.formatValue(targetMl)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = HydrationAccent,
                )
                IconButton(
                  onClick = onOpenSettingsTab,
                  modifier = Modifier.testTag("vitals_water_settings_button"),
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

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth(fraction = waterFraction)
                  .height(10.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(HydrationAccent),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val firstPreset = waterUnit.quickAddOptions[0]
              val secondPreset = waterUnit.quickAddOptions[1]
              FilledTonalButton(
                onClick = { onAddWater(firstPreset.first) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text(firstPreset.second)
              }
              FilledTonalButton(
                onClick = { onAddWater(secondPreset.first) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text(secondPreset.second)
              }
              OutlinedButton(
                onClick = { showCustomWaterDialog = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text("Custom")
              }
            }

            if (recentActivities.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                recentActivities.takeLast(5).forEach { day ->
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                      text = waterUnit.formatCompact(day.waterMl),
                      style = MaterialTheme.typography.labelSmall,
                      color = if (day.waterMl >= targetMl) HydrationAccent else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = DateUtils.shortDayLabel(day.dateKey),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Weight Trend Chart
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
            Text("Body Weight Trend", style = MaterialTheme.typography.titleLarge)
            if (weightLogs.isEmpty()) {
              Text(
                text = "Log your weight or sync a smart scale through Health Connect to track your trend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              WeightTrendChart(
                entries = weightLogs,
                targetWeightKg = goals.targetWeightKg,
                useLbs = useLbs,
              )
            }
          }
        }
      }

      // Recent Heart Rate Logs
      item {
        Text("Heart Rate History (${hrLogs.size})", style = MaterialTheme.typography.titleLarge)
      }

      if (hrLogs.isEmpty()) {
        item {
          EmptyVitalsCard(
            title = "No heart rate logs yet",
            subtitle = "Record resting, active, or post-workout BPM or sync your smartwatch.",
          )
        }
      } else {
        items(hrLogs.take(15), key = { "hr_${it.id}" }) { item ->
          HeartRateLogCard(
            entry = item,
            onDelete = { onDeleteHeartRate(item.id) },
          )
        }
      }

      // Recent Weight Logs
      item {
        Text("Weight History (${weightLogs.size})", style = MaterialTheme.typography.titleLarge)
      }

      if (weightLogs.isEmpty()) {
        item {
          EmptyVitalsCard(
            title = "No weight entries yet",
            subtitle = "Track weigh-ins manually or pull them automatically from Health Connect.",
          )
        }
      } else {
        items(weightLogs.take(15), key = { "wt_${it.id}" }) { item ->
          WeightLogCard(
            entry = item,
            useLbs = useLbs,
            onDelete = { onDeleteWeight(item.id) },
          )
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
private fun EmptyVitalsCard(title: String, subtitle: String) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun HeartRateLogCard(
  entry: HeartRateEntry,
  onDelete: () -> Unit,
) {
  val timeStr = remember(entry.recordedAtEpochMs) {
    if (entry.recordedAtEpochMs > 0L) {
      SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(entry.recordedAtEpochMs))
    } else {
      entry.dateKey
    }
  }
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("heart_rate_item_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          color = HeartRateAccent.copy(alpha = 0.14f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.size(42.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Favorite,
              contentDescription = "Heart rate reading",
              tint = HeartRateAccent,
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "${entry.bpm} bpm · ${entry.contextEnum().label}",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "$timeStr · ${entry.sourceLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete_hr_${entry.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Delete heart rate reading",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun WeightLogCard(
  entry: WeightEntry,
  useLbs: Boolean,
  onDelete: () -> Unit,
) {
  val timeStr = remember(entry.recordedAtEpochMs) {
    if (entry.recordedAtEpochMs > 0L) {
      SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(entry.recordedAtEpochMs))
    } else {
      entry.dateKey
    }
  }
  val displayWeight = if (useLbs) entry.weightKg * 2.20462 else entry.weightKg
  val unitLabel = if (useLbs) "lb" else "kg"

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("weight_item_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.size(42.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.MonitorWeight,
              contentDescription = "Weight reading",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          val fatPart = entry.bodyFatPercent?.let { " · ${"%.1f".format(it)}% BF" } ?: ""
          Text(
            text = "${"%.1f".format(displayWeight)} $unitLabel$fatPart",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "$timeStr · ${entry.sourceLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (!entry.notes.isNullOrBlank()) {
            Text(
              text = entry.notes,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete_weight_${entry.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Delete weight reading",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun LogHeartRateDialog(
  onDismiss: () -> Unit,
  onSave: (Long, HeartRateContext) -> Unit,
) {
  var bpmText by remember { mutableStateOf("68") }
  var selectedContext by remember { mutableStateOf(HeartRateContext.RESTING) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Record Heart Rate") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = bpmText,
          onValueChange = { bpmText = it.filter { ch -> ch.isDigit() }; error = null },
          label = { Text("Beats Per Minute (BPM)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_bpm_input"),
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          HeartRateContext.entries.forEach { ctx ->
            FilterChip(
              selected = selectedContext == ctx,
              onClick = { selectedContext = ctx },
              label = { Text(ctx.label) },
            )
          }
        }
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
          val bpm = bpmText.toLongOrNull() ?: 0L
          if (bpm !in 25L..250L) {
            error = "Enter a valid heart rate between 25 and 250 bpm."
            return@Button
          }
          onSave(bpm, selectedContext)
        },
        modifier = Modifier.testTag("save_heart_rate_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun LogWeightDialog(
  useLbs: Boolean,
  initialWeightKg: Double,
  onDismiss: () -> Unit,
  onSave: (Double, Double?, String?) -> Unit,
) {
  val initialDisplay = if (useLbs) initialWeightKg * 2.20462 else initialWeightKg
  var weightText by remember { mutableStateOf("%.1f".format(Locale.US, initialDisplay)) }
  var bodyFatText by remember { mutableStateOf("") }
  var notesText by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Record Body Weight") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = weightText,
          onValueChange = { weightText = it; error = null },
          label = { Text("Weight (${if (useLbs) "lbs" else "kg"})") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("weight_value_input"),
        )
        OutlinedTextField(
          value = bodyFatText,
          onValueChange = { bodyFatText = it; error = null },
          label = { Text("Body Fat % (optional)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notesText,
          onValueChange = { notesText = it.take(200) },
          label = { Text("Notes (optional)") },
          placeholder = { Text("e.g., Morning fasted weigh-in") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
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
          val entered = weightText.trim().toDoubleOrNull()
          if (entered == null) {
            error = "Enter a valid number."
            return@Button
          }
          val kg = if (useLbs) entered / 2.20462 else entered
          if (kg !in 20.0..400.0) {
            error = "Weight must be between 20 kg and 400 kg (44 - 880 lbs)."
            return@Button
          }
          val bf = bodyFatText.trim().toDoubleOrNull()
          if (bodyFatText.isNotBlank() && (bf == null || bf !in 2.0..75.0)) {
            error = "Body fat must be between 2% and 75%."
            return@Button
          }
          onSave(kg, bf, notesText.trim().ifBlank { null })
        },
        modifier = Modifier.testTag("save_weight_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
