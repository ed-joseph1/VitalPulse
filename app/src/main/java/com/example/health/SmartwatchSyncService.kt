package com.example.health

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.model.WorkoutType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.coroutines.resume
import kotlin.math.roundToLong

enum class HealthConnectAvailability {
  AVAILABLE,
  NEEDS_INSTALL_OR_UPDATE,
  NOT_SUPPORTED,
}

data class SyncedWorkoutRecord(
  val externalRecordId: String,
  val title: String,
  val activityType: WorkoutType,
  val durationMinutes: Long,
  val caloriesBurned: Long,
  val avgHeartRateBpm: Long,
  val sourceLabel: String,
)

data class SyncedWeightRecord(
  val externalRecordId: String,
  val weightKg: Double,
  val recordedAtEpochMs: Long,
  val sourceLabel: String,
)

data class SmartwatchSyncSnapshot(
  val dateKey: String,
  val steps: Long,
  val activeCaloriesBurned: Long,
  val activeMinutes: Long,
  val distanceMeters: Long,
  val avgHeartRateBpm: Long,
  val waterMl: Long = 0L,
  val workouts: List<SyncedWorkoutRecord>,
  val weights: List<SyncedWeightRecord>,
  val connectedSources: List<String>,
  val sourceLabel: String,
  val syncedAtEpochMs: Long,
)

class SmartwatchSyncService(private val context: Context) {

  private val appContext = context.applicationContext

  val requiredPermissions: Set<String> = setOf(
    HealthPermission.getReadPermission(StepsRecord::class),
    HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
    HealthPermission.getReadPermission(ExerciseSessionRecord::class),
    HealthPermission.getReadPermission(DistanceRecord::class),
    HealthPermission.getReadPermission(HeartRateRecord::class),
    HealthPermission.getWritePermission(HeartRateRecord::class),
    HealthPermission.getReadPermission(WeightRecord::class),
    HealthPermission.getWritePermission(WeightRecord::class),
    HealthPermission.getReadPermission(HydrationRecord::class),
    HealthPermission.getWritePermission(HydrationRecord::class),
  )

  fun checkAvailability(): HealthConnectAvailability {
    return when (HealthConnectClient.getSdkStatus(appContext, HEALTH_CONNECT_PACKAGE)) {
      HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
      HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
        HealthConnectAvailability.NEEDS_INSTALL_OR_UPDATE
      else -> HealthConnectAvailability.NOT_SUPPORTED
    }
  }

  private fun getClientOrNull(): HealthConnectClient? {
    return if (checkAvailability() == HealthConnectAvailability.AVAILABLE) {
      HealthConnectClient.getOrCreate(appContext)
    } else {
      null
    }
  }

  suspend fun getGrantedPermissions(): Set<String> {
    val client = getClientOrNull() ?: return emptySet()
    return try {
      client.permissionController.getGrantedPermissions()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to query Health Connect permissions", e)
      AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Failed to query Health Connect permissions", e)
      emptySet()
    }
  }

  fun createInstallOrUpdateIntent(): Intent {
    val uriString =
      "market://details?id=$HEALTH_CONNECT_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"
    return Intent(Intent.ACTION_VIEW).apply {
      setPackage("com.android.vending")
      data = Uri.parse(uriString)
      putExtra("overlay", true)
      putExtra("callerId", appContext.packageName)
    }
  }

  fun createHealthConnectSettingsIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
    } else {
      Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")
    }
  }

  fun hasPhoneStepSensor(): Boolean {
    val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    return sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
  }

  fun hasActivityRecognitionPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ContextCompat.checkSelfPermission(
        appContext,
        android.Manifest.permission.ACTIVITY_RECOGNITION,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  suspend fun syncDailyActivityFromWatch(dateKey: String): Result<SmartwatchSyncSnapshot> {
    val client = getClientOrNull()
      ?: return Result.failure(IllegalStateException("Health Connect is unavailable on this device."))

    return try {
      val granted = client.permissionController.getGrantedPermissions()
      val coreReadPerms = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
      )
      if (!granted.containsAll(coreReadPerms)) {
        return Result.failure(SecurityException("Health Connect permissions are not granted yet."))
      }

      val zone = ZoneId.systemDefault()
      val targetDate = LocalDate.parse(dateKey)
      val startInstant = targetDate.atStartOfDay(zone).toInstant()
      val endOfDayInstant = targetDate.plusDays(1).atStartOfDay(zone).toInstant()
      val nowInstant = Instant.now()
      val endInstant = if (endOfDayInstant.isAfter(nowInstant) && !startInstant.isAfter(nowInstant)) {
        nowInstant
      } else {
        endOfDayInstant
      }

      if (!endInstant.isAfter(startInstant)) {
        return Result.success(
          SmartwatchSyncSnapshot(
            dateKey = dateKey,
            steps = 0L,
            activeCaloriesBurned = 0L,
            activeMinutes = 0L,
            distanceMeters = 0L,
            avgHeartRateBpm = 0L,
            workouts = emptyList(),
            weights = emptyList(),
            connectedSources = emptyList(),
            sourceLabel = "Health Connect (Smartwatch)",
            syncedAtEpochMs = System.currentTimeMillis(),
          )
        )
      }

      val timeFilter = TimeRangeFilter.between(startInstant, endInstant)

      val aggregate = client.aggregate(
        AggregateRequest(
          metrics = setOf(
            StepsRecord.COUNT_TOTAL,
            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
            DistanceRecord.DISTANCE_TOTAL,
            ExerciseSessionRecord.EXERCISE_DURATION_TOTAL,
            HeartRateRecord.BPM_AVG,
          ),
          timeRangeFilter = timeFilter,
        )
      )

      val steps = (aggregate[StepsRecord.COUNT_TOTAL] ?: 0L).coerceIn(0L, 200_000L)
      val activeCalories = (aggregate[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0)
        .roundToLong()
        .coerceIn(0L, 20_000L)
      val distanceMeters = (aggregate[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0)
        .roundToLong()
        .coerceIn(0L, 500_000L)
      val exerciseMinutes = (aggregate[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes() ?: 0L)
        .coerceIn(0L, 1_440L)
      val avgHeartRate = (aggregate[HeartRateRecord.BPM_AVG] ?: 0L).coerceIn(0L, 250L)

      val waterMl = if (granted.contains(HealthPermission.getReadPermission(HydrationRecord::class))) {
        val hydrationAgg = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(HydrationRecord.VOLUME_TOTAL),
              timeRangeFilter = timeFilter,
            )
          )
        }.getOrNull()
        (hydrationAgg?.get(HydrationRecord.VOLUME_TOTAL)?.inMilliliters ?: 0.0)
          .roundToLong()
          .coerceIn(0L, 20_000L)
      } else {
        0L
      }

      val exerciseResponse = client.readRecords(
        ReadRecordsRequest(
          recordType = ExerciseSessionRecord::class,
          timeRangeFilter = timeFilter,
        )
      )

      val sourceNames = linkedSetOf<String>()
      aggregate.dataOrigins.forEach { origin ->
        sourceNames.add(formatOriginPackageName(origin.packageName))
      }

      val workouts = exerciseResponse.records.map { session ->
        val originLabel = formatOriginPackageName(session.metadata.dataOrigin.packageName)
        val devicePrefix = if (session.metadata.device?.type == Device.TYPE_WATCH) "Watch" else "Wearable"
        sourceNames.add("$originLabel ($devicePrefix)")

        val durationMin = Duration.between(session.startTime, session.endTime)
          .toMinutes()
          .coerceIn(1L, 1_440L)

        val sessionStats = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(
                ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                HeartRateRecord.BPM_AVG,
              ),
              timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
            )
          )
        }.getOrNull()

        val sessionCalories = (sessionStats?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0)
          .roundToLong()
          .coerceIn(0L, 10_000L)
        val sessionHr = (sessionStats?.get(HeartRateRecord.BPM_AVG) ?: 0L).coerceIn(0L, 250L)

        val type = mapExerciseType(session.exerciseType)
        val sanitizedId = "hc_${session.metadata.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(100)}"
        val title = session.title?.takeIf { it.isNotBlank() }?.take(100) ?: "${type.label} Session"

        SyncedWorkoutRecord(
          externalRecordId = sanitizedId,
          title = title,
          activityType = type,
          durationMinutes = durationMin,
          caloriesBurned = sessionCalories,
          avgHeartRateBpm = sessionHr,
          sourceLabel = "$originLabel ($devicePrefix)",
        )
      }

      // Read Weight records from past 30 days if READ_WEIGHT is granted
      val syncedWeights = if (granted.contains(HealthPermission.getReadPermission(WeightRecord::class))) {
        val weightStart = targetDate.minusDays(30).atStartOfDay(zone).toInstant()
        val weightResponse = runCatching {
          client.readRecords(
            ReadRecordsRequest(
              recordType = WeightRecord::class,
              timeRangeFilter = TimeRangeFilter.between(weightStart, endInstant),
            )
          )
        }.getOrNull()

        weightResponse?.records?.map { rec ->
          val originLabel = formatOriginPackageName(rec.metadata.dataOrigin.packageName)
          val sanitizedId = "hcw_${rec.metadata.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(100)}"
          SyncedWeightRecord(
            externalRecordId = sanitizedId,
            weightKg = rec.weight.inKilograms.coerceIn(20.0, 400.0),
            recordedAtEpochMs = rec.time.toEpochMilli(),
            sourceLabel = "Health Connect · $originLabel".take(80),
          )
        }.orEmpty()
      } else {
        emptyList()
      }

      val resolvedActiveMinutes = if (exerciseMinutes > 0L) {
        exerciseMinutes
      } else {
        (steps / 110L).coerceIn(0L, 1_440L)
      }

      val primarySourceLabel = if (sourceNames.isNotEmpty()) {
        "Health Connect · ${sourceNames.take(2).joinToString(", ")}"
      } else {
        "Health Connect (Smartwatch)"
      }.take(80)

      Result.success(
        SmartwatchSyncSnapshot(
          dateKey = dateKey,
          steps = steps,
          activeCaloriesBurned = activeCalories,
          activeMinutes = resolvedActiveMinutes,
          distanceMeters = distanceMeters,
          avgHeartRateBpm = avgHeartRate,
          waterMl = waterMl,
          workouts = workouts,
          weights = syncedWeights,
          connectedSources = sourceNames.toList(),
          sourceLabel = primarySourceLabel,
          syncedAtEpochMs = System.currentTimeMillis(),
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Smartwatch sync failed", e)
      AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Smartwatch Health Connect sync failed", e, "date=$dateKey")
      Result.failure(e)
    }
  }

  suspend fun writeHeartRateToHealthConnect(bpm: Long, recordedAtEpochMs: Long): Result<Boolean> {
    val client = getClientOrNull() ?: return Result.success(false)
    return try {
      val granted = client.permissionController.getGrantedPermissions()
      if (!granted.contains(HealthPermission.getWritePermission(HeartRateRecord::class))) {
        return Result.success(false)
      }
      val instant = Instant.ofEpochMilli(recordedAtEpochMs)
      val offset = ZoneOffset.systemDefault().rules.getOffset(instant)
      val record = HeartRateRecord(
        startTime = instant,
        startZoneOffset = offset,
        endTime = instant.plusSeconds(1),
        endZoneOffset = offset,
        samples = listOf(HeartRateRecord.Sample(time = instant, beatsPerMinute = bpm.coerceIn(25L, 250L))),
        metadata = Metadata.manualEntry(),
      )
      client.insertRecords(listOf(record))
      Result.success(true)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to write HeartRateRecord to Health Connect", e)
      AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Failed to write heart rate to Health Connect", e)
      Result.failure(e)
    }
  }

  suspend fun writeWeightToHealthConnect(weightKg: Double, recordedAtEpochMs: Long): Result<Boolean> {
    val client = getClientOrNull() ?: return Result.success(false)
    return try {
      val granted = client.permissionController.getGrantedPermissions()
      if (!granted.contains(HealthPermission.getWritePermission(WeightRecord::class))) {
        return Result.success(false)
      }
      val instant = Instant.ofEpochMilli(recordedAtEpochMs)
      val offset = ZoneOffset.systemDefault().rules.getOffset(instant)
      val record = WeightRecord(
        time = instant,
        zoneOffset = offset,
        weight = Mass.kilograms(weightKg.coerceIn(20.0, 400.0)),
        metadata = Metadata.manualEntry(),
      )
      client.insertRecords(listOf(record))
      Result.success(true)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to write WeightRecord to Health Connect", e)
      AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Failed to write weight to Health Connect", e)
      Result.failure(e)
    }
  }

  suspend fun writeHydrationToHealthConnect(volumeMl: Long, recordedAtEpochMs: Long): Result<Boolean> {
    if (volumeMl <= 0L) return Result.success(false)
    val client = getClientOrNull() ?: return Result.success(false)
    return try {
      val granted = client.permissionController.getGrantedPermissions()
      if (!granted.contains(HealthPermission.getWritePermission(HydrationRecord::class))) {
        return Result.success(false)
      }
      val instant = Instant.ofEpochMilli(recordedAtEpochMs)
      val offset = ZoneOffset.systemDefault().rules.getOffset(instant)
      val record = HydrationRecord(
        startTime = instant,
        startZoneOffset = offset,
        endTime = instant.plusSeconds(1),
        endZoneOffset = offset,
        volume = Volume.milliliters(volumeMl.coerceIn(1L, 10_000L).toDouble()),
        metadata = Metadata.manualEntry(),
      )
      client.insertRecords(listOf(record))
      Result.success(true)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to write HydrationRecord to Health Connect", e)
      AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Failed to write hydration to Health Connect", e)
      Result.failure(e)
    }
  }

  suspend fun readOnDeviceStepSensorOnce(): Result<Long> {
    if (!hasActivityRecognitionPermission()) {
      return Result.failure(SecurityException("Activity recognition permission is required for device step sensor."))
    }
    val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
      ?: return Result.failure(IllegalStateException("SensorManager unavailable."))
    val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
      ?: return Result.failure(IllegalStateException("No hardware step counter sensor found on this device."))

    val rawSteps = withTimeoutOrNull(2500L) {
      suspendCancellableCoroutine<Long?> { continuation ->
        val listener = object : SensorEventListener {
          override fun onSensorChanged(event: SensorEvent?) {
            val value = event?.values?.firstOrNull()?.toLong()
            sensorManager.unregisterListener(this)
            if (continuation.isActive) {
              continuation.resume(value)
            }
          }

          override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = sensorManager.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (!registered && continuation.isActive) {
          continuation.resume(null)
        }
        continuation.invokeOnCancellation {
          sensorManager.unregisterListener(listener)
        }
      }
    }

    return if (rawSteps != null) {
      Result.success(rawSteps.coerceIn(0L, 200_000L))
    } else {
      Result.failure(IllegalStateException("Step sensor timed out waiting for reading (walk a few steps or sync a smartwatch)."))
    }
  }

  private fun formatOriginPackageName(packageName: String): String {
    return when {
      packageName.contains("fitbit", ignoreCase = true) -> "Fitbit"
      packageName.contains("shealth", ignoreCase = true) ||
        packageName.contains("samsung", ignoreCase = true) -> "Samsung Health"
      packageName.contains("garmin", ignoreCase = true) -> "Garmin Connect"
      packageName.contains("fitness", ignoreCase = true) -> "Google Fit"
      packageName.contains("wear", ignoreCase = true) -> "Wear OS"
      packageName.contains("polar", ignoreCase = true) -> "Polar Flow"
      packageName.contains("strava", ignoreCase = true) -> "Strava"
      packageName.contains("oura", ignoreCase = true) -> "Oura"
      else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
  }

  private fun mapExerciseType(exerciseType: Int): WorkoutType {
    return when (exerciseType) {
      ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
      ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> WorkoutType.RUNNING
      ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> WorkoutType.WALKING
      ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
      ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> WorkoutType.CYCLING
      ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
      ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
      ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> WorkoutType.STRENGTH
      ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
      ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> WorkoutType.YOGA
      ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
      ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> WorkoutType.SWIMMING
      ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
      ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP -> WorkoutType.HIIT
      else -> WorkoutType.OTHER
    }
  }

  private companion object {
    const val TAG = "SmartwatchSyncService"
    const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"
  }
}
