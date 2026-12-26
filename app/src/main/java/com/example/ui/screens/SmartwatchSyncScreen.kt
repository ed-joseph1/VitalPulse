package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Watch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.example.R
import com.example.health.HealthConnectAvailability
import com.example.health.SmartwatchSyncService
import com.example.location.DeviceGeoLocation
import com.example.model.DailyActivitySummary
import com.example.model.SyncChangeLogEntry
import com.example.model.TelemetryJsonCodec
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.model.WeightEntry
import com.example.model.WorkoutEntry
import com.example.model.WorkoutType
import com.example.ui.components.DateSwitcherBar
import com.example.ui.components.SevenDayStepsChart
import com.example.ui.components.WorkoutGpsMapCard
import com.example.ui.theme.HeartRateAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SmartwatchSyncScreen(
  dateKey: String,
  goalsState: UiState<UserGoals>,
  activityState: UiState<DailyActivitySummary>,
  recentActivitiesState: UiState<List<DailyActivitySummary>>,
  workoutsState: UiState<List<WorkoutEntry>>,
  weightLogsState: UiState<List<WeightEntry>>,
  syncLogsState: UiState<List<SyncChangeLogEntry>>,
  availability: HealthConnectAvailability,
  grantedPermissions: Set<String>,
  requiredPermissions: Set<String>,
  connectedSources: List<String>,
  originStepCounts: Map<String, Long>,
  routeConsentPending: Boolean,
  currentGeoLocation: DeviceGeoLocation?,
  isLocating: Boolean,
  hasPhoneStepSensor: Boolean,
  isSyncing: Boolean,
  syncService: SmartwatchSyncService,
  onShiftDate: (Long) -> Unit,
  onHealthPermissionsResult: (Set<String>) -> Unit,
  onSyncWatchNow: () -> Unit,
  onSyncPhoneSensor: () -> Unit,
  onRequestCurrentLocation: () -> Unit,
  onAddManualWorkout: (String, WorkoutType, Long, Long, Long) -> Unit,
  onDeleteWorkout: (String) -> Unit,
  onDeleteSyncLog: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val goals = (goalsState as? UiState.Success)?.data ?: UserGoals()
  val activity = (activityState as? UiState.Success)?.data ?: DailyActivitySummary(dateKey = dateKey)
  val recentActivities = (recentActivitiesState as? UiState.Success)?.data ?: emptyList()
  val workouts = (workoutsState as? UiState.Success)?.data ?: emptyList()
  val weightLogs = (weightLogsState as? UiState.Success)?.data ?: emptyList()
  val syncLogs = (syncLogsState as? UiState.Success)?.data ?: emptyList()

  val latestWeight = weightLogs.firstOrNull()
  val latestBodyFat = activity.bodyFatPercent ?: weightLogs.firstOrNull { it.bodyFatPercent != null }?.bodyFatPercent
  val distanceByActivity = remember(activity.distanceByActivityJson, workouts, activity.distanceMeters) {
    val decoded = TelemetryJsonCodec.decodeDistanceByActivity(activity.distanceByActivityJson)
    if (decoded.isNotEmpty()) {
      decoded
    } else {
      val fromWorkouts = linkedMapOf<String, Long>()
      workouts.forEach { w ->
        val dist = w.distanceMeters ?: 0L
        if (dist > 0L) {
          val lbl = w.activityTypeEnum().label
          fromWorkouts[lbl] = (fromWorkouts[lbl] ?: 0L) + dist
        }
      }
      val rem = activity.distanceMeters - fromWorkouts.values.sum()
      if (rem > 0L) fromWorkouts["Walking"] = (fromWorkouts["Walking"] ?: 0L) + rem
      fromWorkouts
    }
  }

  val stepsPermissionGranted = syncService.hasStepsReadPermission(grantedPermissions)
  val allHealthPermissionsGranted = grantedPermissions.containsAll(requiredPermissions)
  val healthConnected = availability == HealthConnectAvailability.AVAILABLE && stepsPermissionGranted
  var showAddWorkoutDialog by remember { mutableStateOf(false) }
  var selectedMapWorkoutId by remember { mutableStateOf<String?>(null) }

  val workoutsWithRoutes = remember(workouts) {
    workouts.filter { TelemetryJsonCodec.decodeRoutePoints(it.routePointsJson).isNotEmpty() }
  }
  val activeMapWorkout = remember(workouts, selectedMapWorkoutId) {
    workouts.firstOrNull { it.id == selectedMapWorkoutId } ?: workoutsWithRoutes.firstOrNull()
  }
  val activeRoutePoints = remember(activeMapWorkout?.routePointsJson) {
    TelemetryJsonCodec.decodeRoutePoints(activeMapWorkout?.routePointsJson)
  }

  val healthPermissionLauncher = rememberLauncherForActivityResult(
    contract = PermissionController.createRequestPermissionResultContract(),
    onResult = onHealthPermissionsResult,
  )

  val stepSensorPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = { granted ->
      if (granted) onSyncPhoneSensor()
    },
  )

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { result ->
      val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
        result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      if (granted) onRequestCurrentLocation()
    },
  )

  if (showAddWorkoutDialog) {
    AddWorkoutDialog(
      onDismiss = { showAddWorkoutDialog = false },
      onSave = { title, type, duration, calories, hr ->
        onAddManualWorkout(title, type, duration, calories, hr)
        showAddWorkoutDialog = false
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
          Column {
            Text("Smartwatch & Activity", style = MaterialTheme.typography.headlineMedium)
            Text(
              text = "Wearable sync via Health Connect",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          FilledTonalButton(
            onClick = { showAddWorkoutDialog = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("open_add_workout_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Workout")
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

      // Smartwatch Connection Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            if (!healthConnected) {
              Image(
                painter = painterResource(id = R.drawable.img_smartwatch_sync),
                contentDescription = "Smartwatch activity sync illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(160.dp)
                  .clip(RoundedCornerShape(18.dp)),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = if (healthConnected) {
                    Icons.Rounded.CheckCircle
                  } else {
                    Icons.Rounded.Watch
                  },
                  contentDescription = "Connection status",
                  tint = if (healthConnected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.secondary
                  },
                )
                Column {
                  val statusTitle = when {
                    availability == HealthConnectAvailability.NOT_SUPPORTED -> "Health Connect Unavailable"
                    availability == HealthConnectAvailability.NEEDS_INSTALL_OR_UPDATE -> "Install Health Connect"
                    healthConnected && allHealthPermissionsGranted -> "Google Health Synced"
                    healthConnected -> "Steps Synced (Partial Access)"
                    else -> "Connect Google Health"
                  }
                  Text(statusTitle, style = MaterialTheme.typography.titleMedium)
                  val statusSubtitle = when {
                    availability == HealthConnectAvailability.NOT_SUPPORTED ->
                      "Requires Android 9+ with Health Connect. Use phone step counter or manual workouts below."
                    availability == HealthConnectAvailability.NEEDS_INSTALL_OR_UPDATE ->
                      "Install or update Health Connect from Google Play to pull Google Health, Wear OS, Galaxy Watch, Fitbit, or Garmin data."
                    healthConnected && connectedSources.isNotEmpty() ->
                      "Sources: ${connectedSources.joinToString(", ")}"
                    healthConnected ->
                      "Auto-syncs every time you open VitalPulse."
                    else ->
                      "Grant Health Connect access to keep steps in sync with Google Health automatically."
                  }
                  Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              when {
                availability == HealthConnectAvailability.NEEDS_INSTALL_OR_UPDATE -> {
                  Button(
                    onClick = {
                      runCatching { context.startActivity(syncService.createInstallOrUpdateIntent()) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .weight(1f)
                      .testTag("install_health_connect_button"),
                  ) {
                    Text("Get Health Connect")
                  }
                }
                availability == HealthConnectAvailability.AVAILABLE && !stepsPermissionGranted -> {
                  Button(
                    onClick = { healthPermissionLauncher.launch(requiredPermissions) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .weight(1f)
                      .testTag("grant_health_permissions_button"),
                  ) {
                    Icon(Icons.Rounded.Watch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Connect Google Health")
                  }
                }
                healthConnected -> {
                  Button(
                    onClick = onSyncWatchNow,
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .weight(1f)
                      .testTag("sync_watch_now_button"),
                  ) {
                    if (isSyncing) {
                      CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                      )
                    } else {
                      Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync Health Connect")
                  }
                  OutlinedButton(
                    onClick = {
                      runCatching { context.startActivity(syncService.createHealthConnectSettingsIntent()) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("open_hc_settings_button"),
                  ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Health Connect Settings")
                  }
                }
              }
            }

            if (healthConnected && !allHealthPermissionsGranted) {
              OutlinedButton(
                onClick = { healthPermissionLauncher.launch(requiredPermissions) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Grant All Permissions (Routes, Body Fat, HR, Water)")
              }
            }

            if (originStepCounts.isNotEmpty()) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = "Step Sources (Health Connect deduplicates automatically)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  originStepCounts.forEach { (origin, count) ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(origin, style = MaterialTheme.typography.bodySmall)
                      Text("$count steps", style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
              }
            }

            if (hasPhoneStepSensor && !stepsPermissionGranted) {
              OutlinedButton(
                onClick = {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !syncService.hasActivityRecognitionPermission()) {
                    stepSensorPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                  } else {
                    onSyncPhoneSensor()
                  }
                },
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("sync_phone_sensor_button"),
              ) {
                Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Use Phone Daily Step Counter")
              }
            }

            if (activity.syncedAtEpochMs > 0L) {
              val timeStr = remember(activity.syncedAtEpochMs) {
                SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(activity.syncedAtEpochMs))
              }
              Text(
                text = "Last synced: $timeStr · Source: ${activity.sourceLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Live Telemetry 3x2 Grid (Steps, Active Energy, Distance, Avg HR, Weight, Body Fat %)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryTile(
              icon = Icons.Rounded.DirectionsWalk,
              label = "Steps",
              value = "${activity.steps}",
              subtitle = "Goal ${goals.stepsTarget}",
              accent = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f),
            )
            TelemetryTile(
              icon = Icons.Rounded.LocalFireDepartment,
              label = "Active Energy",
              value = "${activity.activeCaloriesBurned} kcal",
              subtitle = "Goal ${goals.activeCaloriesTarget} kcal",
              accent = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryTile(
              icon = Icons.Rounded.Route,
              label = "Distance",
              value = "${"%.2f".format(activity.distanceMeters / 1000.0)} km",
              subtitle = "${activity.activeMinutes} active min",
              accent = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.weight(1f),
            )
            TelemetryTile(
              icon = Icons.Rounded.Favorite,
              label = "Avg Heart Rate",
              value = if (activity.avgHeartRateBpm > 0L) "${activity.avgHeartRateBpm} bpm" else "—",
              subtitle = if (activity.avgHeartRateBpm > 0L) "From wearable" else "Sync watch HR",
              accent = HeartRateAccent,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            TelemetryTile(
              icon = Icons.Rounded.MonitorWeight,
              label = "Weight",
              value = latestWeight?.let { goals.weightUnitEnum().formatValue(it.weightKg) } ?: "—",
              subtitle = latestWeight?.sourceLabel ?: "Sync or log in Vitals",
              accent = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f),
            )
            TelemetryTile(
              icon = Icons.Rounded.Timer,
              label = "Body Fat %",
              value = latestBodyFat?.let { "${"%.1f".format(it)}%" } ?: "—",
              subtitle = if (latestBodyFat != null) "Health Connect / Log" else "Grant Body Fat read",
              accent = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Distance by Activity Breakdown (Walked, Run, Cycling, etc.)
      if (distanceByActivity.isNotEmpty()) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.large,
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("Distance by Activity", style = MaterialTheme.typography.titleLarge)
              distanceByActivity.forEach { (label, meters) ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(label, style = MaterialTheme.typography.bodyMedium)
                  Text(
                    text = "${"%.2f".format(meters / 1000.0)} km",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }

      // Interactive GPS Route Map
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (workouts.size > 1) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              workouts.forEach { w ->
                val hasPts = TelemetryJsonCodec.decodeRoutePoints(w.routePointsJson).isNotEmpty()
                FilterChip(
                  selected = activeMapWorkout?.id == w.id,
                  onClick = { selectedMapWorkoutId = w.id },
                  label = { Text(if (hasPts) "${w.title} (GPS)" else w.title, maxLines = 1) },
                )
              }
            }
          }
          WorkoutGpsMapCard(
            title = activeMapWorkout?.title ?: "GPS Activity Map",
            routePoints = activeRoutePoints,
            currentLocation = currentGeoLocation,
            distanceMeters = activeMapWorkout?.distanceMeters ?: activity.distanceMeters,
            steps = activeMapWorkout?.steps ?: activity.steps,
            avgHeartRateBpm = activeMapWorkout?.avgHeartRateBpm?.takeIf { it > 0L } ?: activity.avgHeartRateBpm,
            isLocating = isLocating,
            routeConsentPending = routeConsentPending,
            onLocateMe = {
              locationPermissionLauncher.launch(
                arrayOf(
                  Manifest.permission.ACCESS_FINE_LOCATION,
                  Manifest.permission.ACCESS_COARSE_LOCATION,
                )
              )
            },
          )
        }
      }

      // Sync Change Log
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = MaterialTheme.shapes.large,
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("sync_change_log_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Update,
                contentDescription = "Sync change log",
                tint = MaterialTheme.colorScheme.primary,
              )
              Text("Sync Change Log", style = MaterialTheme.typography.titleLarge)
            }
            if (syncLogs.isEmpty()) {
              Text(
                text = "Every sync compares your latest steps, distance, active energy, body fat, weight, and workouts against the last sync and logs any changes here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              syncLogs.take(8).forEach { log ->
                val changes = remember(log.changesJson) { TelemetryJsonCodec.decodeStringList(log.changesJson) }
                val timeStr = remember(log.syncedAtEpochMs) {
                  SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(log.syncedAtEpochMs))
                }
                Surface(
                  color = if (log.hasChanges) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                  } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                  },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = if (log.hasChanges) "Changed · $timeStr" else "No Change · $timeStr",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (log.hasChanges) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.onSurfaceVariant
                        },
                      )
                      IconButton(onClick = { onDeleteSyncLog(log.id) }) {
                        Icon(
                          imageVector = Icons.Rounded.DeleteOutline,
                          contentDescription = "Delete sync log entry",
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                    if (changes.isEmpty()) {
                      Text(
                        text = log.summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    } else {
                      changes.forEach { line ->
                        Text(
                          text = "• $line",
                          style = MaterialTheme.typography.bodySmall,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 7-Day Trend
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
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Recent Step Trend", style = MaterialTheme.typography.titleLarge)
              Text(
                text = "Goal: ${goals.stepsTarget}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
              )
            }
            if (recentActivities.isEmpty()) {
              Text(
                text = "Sync your smartwatch or log daily activity to build your multi-day step chart.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              SevenDayStepsChart(
                activities = recentActivities,
                stepsTarget = goals.stepsTarget,
              )
            }
          }
        }
      }

      // Workouts List
      item {
        Text("Workouts (${workouts.size})", style = MaterialTheme.typography.titleLarge)
      }

      if (workouts.isEmpty()) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.DirectionsRun,
                contentDescription = "No workouts",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
              )
              Text("No workouts recorded for this day", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Workouts recorded on your smartwatch sync automatically via Health Connect, or add one manually.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(workouts, key = { it.id }) { workout ->
          WorkoutCard(
            workout = workout,
            onDelete = { onDeleteWorkout(workout.id) },
          )
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
private fun TelemetryTile(
  icon: ImageVector,
  label: String,
  value: String,
  subtitle: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun WorkoutCard(
  workout: WorkoutEntry,
  onDelete: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("workout_item_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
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
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.FitnessCenter,
              contentDescription = workout.activityTypeEnum().label,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = workout.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val hrPart = if (workout.avgHeartRateBpm > 0L) " · ${workout.avgHeartRateBpm} bpm" else ""
          val distPart = workout.distanceMeters?.takeIf { it > 0L }?.let { " · ${"%.2f".format(it / 1000.0)} km" } ?: ""
          val stepsPart = workout.steps?.takeIf { it > 0L }?.let { " · $it steps" } ?: ""
          Text(
            text = "${workout.activityTypeEnum().label} · ${workout.durationMinutes} min · ${workout.caloriesBurned} kcal$distPart$hrPart",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "${workout.sourceLabel}$stepsPart",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete_workout_${workout.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Delete ${workout.title}",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun AddWorkoutDialog(
  onDismiss: () -> Unit,
  onSave: (String, WorkoutType, Long, Long, Long) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf(WorkoutType.RUNNING) }
  var durationText by remember { mutableStateOf("30") }
  var caloriesText by remember { mutableStateOf("240") }
  var hrText by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Log Workout") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it; error = null },
          label = { Text("Workout Name") },
          placeholder = { Text("e.g., Evening 5K Run") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("workout_title_input"),
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WorkoutType.entries.forEach { type ->
            FilterChip(
              selected = selectedType == type,
              onClick = { selectedType = type },
              label = { Text(type.label) },
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = durationText,
            onValueChange = { durationText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Minutes") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = caloriesText,
            onValueChange = { caloriesText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Calories") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }

        OutlinedTextField(
          value = hrText,
          onValueChange = { hrText = it.filter { ch -> ch.isDigit() } },
          label = { Text("Avg Heart Rate BPM (optional)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
          val cleanTitle = title.trim().ifBlank { "${selectedType.label} Session" }
          val duration = durationText.toLongOrNull() ?: 0L
          if (duration !in 1L..1440L) {
            error = "Duration must be between 1 and 1440 minutes."
            return@Button
          }
          val calories = (caloriesText.toLongOrNull() ?: 0L).coerceIn(0L, 10_000L)
          val hr = (hrText.toLongOrNull() ?: 0L).coerceIn(0L, 250L)
          onSave(cleanTitle, selectedType, duration, calories, hr)
        },
        modifier = Modifier.testTag("save_workout_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
