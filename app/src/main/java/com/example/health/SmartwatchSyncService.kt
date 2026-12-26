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
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRouteResult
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
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.Volume
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.model.RoutePoint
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
  val distanceMeters: Long? = null,
  val steps: Long? = null,
  val routePoints: List<RoutePoint> = emptyList(),
)

data class SyncedWeightRecord(
  val externalRecordId: String,
  val weightKg: Double,
  val recordedAtEpochMs: Long,
  val sourceLabel: String,
  val bodyFatPercent: Double? = null,
)

data class SmartwatchSyncSnapshot(
  val dateKey: String,
  val steps: Long,
  val activeCaloriesBurned: Long,
  val activeMinutes: Long,
  val distanceMeters: Long,
  val avgHeartRateBpm: Long,
  val waterMl: Long = 0L,
  val latestBodyFatPercent: Double? = null,
  val distanceByActivityMeters: Map<String, Long> = emptyMap(),
  val workouts: List<SyncedWorkoutRecord>,
  val weights: List<SyncedWeightRecord>,
  val connectedSources: List<String>,
  val originStepCounts: Map<String, Long> = emptyMap(),
  val routeConsentPending: Boolean = false,
  val sourceLabel: String,
  val syncedAtEpochMs: Long,
)

class SmartwatchSyncService(private val context: Context) {

  private val appContext = context.applicationContext
  private val sensorPrefs by lazy {
    appContext.getSharedPreferences(STEP_SENSOR_PREFS, Context.MODE_PRIVATE)
  }

  val requiredPermissions: Set<String> = setOf(
    HealthPermission.getReadPermission(StepsRecord::class),
    HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
    HealthPermission.getReadPermission(ExerciseSessionRecord::class),
    PERMISSION_READ_EXERCISE_ROUTES,
    HealthPermission.getReadPermission(DistanceRecord::class),
    HealthPermission.getReadPermission(HeartRateRecord::class),
    HealthPermission.getWritePermission(HeartRateRecord::class),
    HealthPermission.getReadPermission(WeightRecord::class),
    HealthPermission.getWritePermission(WeightRecord::class),
    HealthPermission.getReadPermission(BodyFatRecord::class),
    HealthPermission.getWritePermission(BodyFatRecord::class),
    HealthPermission.getReadPermission(HydrationRecord::class),
    HealthPermission.getWritePermission(HydrationRecord::class),
  )

  fun hasStepsReadPermission(granted: Set<String>): Boolean =
    granted.contains(HealthPermission.getReadPermission(StepsRecord::class))

  fun hasAnyReadPermission(granted: Set<String>): Boolean =
    granted.any { perm ->
      perm == HealthPermission.getReadPermission(StepsRecord::class) ||
        perm == HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) ||
        perm == HealthPermission.getReadPermission(ExerciseSessionRecord::class) ||
        perm == HealthPermission.getReadPermission(DistanceRecord::class) ||
        perm == HealthPermission.getReadPermission(HeartRateRecord::class) ||
        perm == HealthPermission.getReadPermission(WeightRecord::class) ||
        perm == HealthPermission.getReadPermission(BodyFatRecord::class) ||
        perm == HealthPermission.getReadPermission(HydrationRecord::class)
    }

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
      if (!hasAnyReadPermission(granted)) {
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
            originStepCounts = emptyMap(),
            sourceLabel = "Health Connect",
            syncedAtEpochMs = System.currentTimeMillis(),
          )
        )
      }

      val timeFilter = TimeRangeFilter.between(startInstant, endInstant)
      val sourceNames = linkedSetOf<String>()
      val originStepCounts = linkedMapOf<String, Long>()

      // Aggregate each metric independently so missing optional permissions never block step sync.
      val steps = if (granted.contains(HealthPermission.getReadPermission(StepsRecord::class))) {
        val stepsAgg = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(StepsRecord.COUNT_TOTAL),
              timeRangeFilter = timeFilter,
            )
          )
        }.onFailure { err ->
          Log.w(TAG, "Steps aggregate failed", err)
          AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Steps aggregate failed", err, "date=$dateKey")
        }.getOrNull()

        val origins = stepsAgg?.dataOrigins.orEmpty()
        origins.forEach { origin ->
          val label = formatOriginPackageName(origin.packageName)
          sourceNames.add(label)
          val perOriginSteps = runCatching {
            client.aggregate(
              AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = timeFilter,
                dataOriginFilter = setOf(origin),
              )
            )[StepsRecord.COUNT_TOTAL] ?: 0L
          }.getOrDefault(0L)
          if (perOriginSteps > 0L) {
            originStepCounts[label] = (originStepCounts[label] ?: 0L) + perOriginSteps
          }
        }
        (stepsAgg?.get(StepsRecord.COUNT_TOTAL) ?: 0L).coerceIn(0L, 200_000L)
      } else {
        0L
      }

      val activeCalories = if (granted.contains(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class))) {
        val calAgg = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
              timeRangeFilter = timeFilter,
            )
          )
        }.getOrNull()
        calAgg?.dataOrigins?.forEach { origin ->
          sourceNames.add(formatOriginPackageName(origin.packageName))
        }
        (calAgg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0)
          .roundToLong()
          .coerceIn(0L, 20_000L)
      } else {
        0L
      }

      val distanceMeters = if (granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))) {
        val distAgg = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(DistanceRecord.DISTANCE_TOTAL),
              timeRangeFilter = timeFilter,
            )
          )
        }.getOrNull()
        distAgg?.dataOrigins?.forEach { origin ->
          sourceNames.add(formatOriginPackageName(origin.packageName))
        }
        (distAgg?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters ?: 0.0)
          .roundToLong()
          .coerceIn(0L, 500_000L)
      } else {
        0L
      }

      val exerciseMinutes = if (granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))) {
        val exAgg = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL),
              timeRangeFilter = timeFilter,
            )
          )
        }.getOrNull()
        (exAgg?.get(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)?.toMinutes() ?: 0L)
          .coerceIn(0L, 1_440L)
      } else {
        0L
      }

      val avgHeartRate = if (granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))) {
        val hrAgg = runCatching {
          client.aggregate(
            AggregateRequest(
              metrics = setOf(HeartRateRecord.BPM_AVG),
              timeRangeFilter = timeFilter,
            )
          )
        }.getOrNull()
        hrAgg?.dataOrigins?.forEach { origin ->
          sourceNames.add(formatOriginPackageName(origin.packageName))
        }
        (hrAgg?.get(HeartRateRecord.BPM_AVG) ?: 0L).coerceIn(0L, 250L)
      } else {
        0L
      }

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

      var routeConsentPending = false
      val distanceByActivity = linkedMapOf<String, Long>()

      val workouts = if (granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))) {
        val hasRouteRead = granted.contains(PERMISSION_READ_EXERCISE_ROUTES)
        val exerciseResponse = runCatching {
          client.readRecords(
            ReadRecordsRequest(
              recordType = ExerciseSessionRecord::class,
              timeRangeFilter = timeFilter,
            )
          )
        }.getOrNull()

        exerciseResponse?.records?.map { session ->
          val originLabel = formatOriginPackageName(session.metadata.dataOrigin.packageName)
          val devicePrefix = if (session.metadata.device?.type == Device.TYPE_WATCH) "Watch" else "Wearable"
          sourceNames.add("$originLabel ($devicePrefix)")

          val durationMin = Duration.between(session.startTime, session.endTime)
            .toMinutes()
            .coerceIn(1L, 1_440L)

          val sessionMetrics = buildSet {
            if (granted.contains(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class))) {
              add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            }
            if (granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))) {
              add(HeartRateRecord.BPM_AVG)
            }
            if (granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))) {
              add(DistanceRecord.DISTANCE_TOTAL)
            }
            if (granted.contains(HealthPermission.getReadPermission(StepsRecord::class))) {
              add(StepsRecord.COUNT_TOTAL)
            }
          }
          val sessionStats = if (sessionMetrics.isNotEmpty()) {
            runCatching {
              client.aggregate(
                AggregateRequest(
                  metrics = sessionMetrics,
                  timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
                )
              )
            }.getOrNull()
          } else {
            null
          }

          val sessionCalories = (sessionStats?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0)
            .roundToLong()
            .coerceIn(0L, 10_000L)
          val sessionHr = (sessionStats?.get(HeartRateRecord.BPM_AVG) ?: 0L).coerceIn(0L, 250L)
          val sessionDistanceM = (sessionStats?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters ?: 0.0)
            .roundToLong()
            .coerceIn(0L, 500_000L)
            .takeIf { it > 0L }
          val sessionSteps = (sessionStats?.get(StepsRecord.COUNT_TOTAL) ?: 0L)
            .coerceIn(0L, 200_000L)
            .takeIf { it > 0L }

          val type = mapExerciseType(session.exerciseType)
          if (sessionDistanceM != null && sessionDistanceM > 0L) {
            distanceByActivity[type.label] = (distanceByActivity[type.label] ?: 0L) + sessionDistanceM
          }

          val routePoints = if (hasRouteRead) {
            val detail = runCatching {
              client.readRecord(ExerciseSessionRecord::class, session.metadata.id)
            }.getOrNull()
            when (val routeResult = detail?.record?.exerciseRouteResult) {
              is ExerciseRouteResult.Data -> {
                val raw = routeResult.exerciseRoute.route
                downsampleRoutePoints(raw.map { loc ->
                  RoutePoint(
                    lat = loc.latitude,
                    lng = loc.longitude,
                    timestampEpochMs = loc.time.toEpochMilli(),
                  )
                })
              }
              is ExerciseRouteResult.ConsentRequired -> {
                routeConsentPending = true
                emptyList()
              }
              else -> emptyList()
            }
          } else {
            when (session.exerciseRouteResult) {
              is ExerciseRouteResult.ConsentRequired -> {
                routeConsentPending = true
                emptyList()
              }
              else -> emptyList()
            }
          }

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
            distanceMeters = sessionDistanceM,
            steps = sessionSteps,
            routePoints = routePoints,
          )
        }.orEmpty()
      } else {
        emptyList()
      }

      // Attribute any remaining daily distance outside explicit workout sessions to Walking
      val trackedWorkoutDistance = distanceByActivity.values.sum()
      if (distanceMeters > trackedWorkoutDistance) {
        val remaining = distanceMeters - trackedWorkoutDistance
        distanceByActivity["Walking"] = (distanceByActivity["Walking"] ?: 0L) + remaining
      }

      // Read Body Fat records from past 30 days if READ_BODY_FAT is granted
      val bodyFatStart = targetDate.minusDays(30).atStartOfDay(zone).toInstant()
      val bodyFatRecords = if (granted.contains(HealthPermission.getReadPermission(BodyFatRecord::class))) {
        runCatching {
          client.readRecords(
            ReadRecordsRequest(
              recordType = BodyFatRecord::class,
              timeRangeFilter = TimeRangeFilter.between(bodyFatStart, endInstant),
            )
          ).records
        }.getOrDefault(emptyList())
      } else {
        emptyList()
      }

      val latestBodyFatPercent = bodyFatRecords
        .maxByOrNull { it.time }
        ?.percentage?.value
        ?.coerceIn(2.0, 75.0)

      // Read Weight records from past 30 days if READ_WEIGHT is granted
      val syncedWeights = if (granted.contains(HealthPermission.getReadPermission(WeightRecord::class))) {
        val weightResponse = runCatching {
          client.readRecords(
            ReadRecordsRequest(
              recordType = WeightRecord::class,
              timeRangeFilter = TimeRangeFilter.between(bodyFatStart, endInstant),
            )
          )
        }.getOrNull()

        weightResponse?.records?.map { rec ->
          val originLabel = formatOriginPackageName(rec.metadata.dataOrigin.packageName)
          val sanitizedId = "hcw_${rec.metadata.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(100)}"
          val recMs = rec.time.toEpochMilli()
          val matchedBf = bodyFatRecords
            .minByOrNull { kotlin.math.abs(it.time.toEpochMilli() - recMs) }
            ?.takeIf { kotlin.math.abs(it.time.toEpochMilli() - recMs) <= 24L * 60L * 60L * 1000L }
            ?.percentage?.value
            ?.coerceIn(2.0, 75.0)
          SyncedWeightRecord(
            externalRecordId = sanitizedId,
            weightKg = rec.weight.inKilograms.coerceIn(20.0, 400.0),
            recordedAtEpochMs = recMs,
            sourceLabel = "Health Connect · $originLabel".take(80),
            bodyFatPercent = matchedBf,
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
        "Health Connect"
      }.take(80)

      // Keep the phone step sensor baseline calibrated against today's Health Connect step count
      // so fallback sensor reads never report cumulative steps-since-boot.
      if (dateKey == LocalDate.now().toString() && steps > 0L) {
        calibrateStepSensorBaselineIfAvailable(dateKey, steps)
      }

      Result.success(
        SmartwatchSyncSnapshot(
          dateKey = dateKey,
          steps = steps,
          activeCaloriesBurned = activeCalories,
          activeMinutes = resolvedActiveMinutes,
          distanceMeters = distanceMeters,
          avgHeartRateBpm = avgHeartRate,
          waterMl = waterMl,
          latestBodyFatPercent = latestBodyFatPercent,
          distanceByActivityMeters = distanceByActivity,
          workouts = workouts,
          weights = syncedWeights,
          connectedSources = sourceNames.toList(),
          originStepCounts = originStepCounts,
          routeConsentPending = routeConsentPending,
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

  suspend fun writeBodyFatToHealthConnect(bodyFatPercent: Double, recordedAtEpochMs: Long): Result<Boolean> {
    val client = getClientOrNull() ?: return Result.success(false)
    return try {
      val granted = client.permissionController.getGrantedPermissions()
      if (!granted.contains(HealthPermission.getWritePermission(BodyFatRecord::class))) {
        return Result.success(false)
      }
      val instant = Instant.ofEpochMilli(recordedAtEpochMs)
      val offset = ZoneOffset.systemDefault().rules.getOffset(instant)
      val record = BodyFatRecord(
        time = instant,
        zoneOffset = offset,
        percentage = Percentage(bodyFatPercent.coerceIn(2.0, 75.0)),
        metadata = Metadata.manualEntry(),
      )
      client.insertRecords(listOf(record))
      Result.success(true)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to write BodyFatRecord to Health Connect", e)
      AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Failed to write body fat to Health Connect", e)
      Result.failure(e)
    }
  }

  private fun downsampleRoutePoints(points: List<RoutePoint>, maxPoints: Int = 180): List<RoutePoint> {
    if (points.size <= maxPoints) return points
    val step = points.size.toDouble() / maxPoints.toDouble()
    return buildList {
      var idx = 0.0
      while (idx.toInt() < points.size && size < maxPoints - 1) {
        add(points[idx.toInt()])
        idx += step
      }
      add(points.last())
    }
  }

  suspend fun readOnDeviceStepSensorOnce(dateKey: String = LocalDate.now().toString()): Result<Long> {
    if (!hasActivityRecognitionPermission()) {
      return Result.failure(SecurityException("Activity recognition permission is required for device step sensor."))
    }
    val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
      ?: return Result.failure(IllegalStateException("SensorManager unavailable."))
    val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
      ?: return Result.failure(IllegalStateException("No hardware step counter sensor found on this device."))

    val rawStepsSinceBoot = withTimeoutOrNull(2500L) {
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

    if (rawStepsSinceBoot == null) {
      return Result.failure(IllegalStateException("Step sensor timed out waiting for reading (walk a few steps or sync Health Connect)."))
    }

    // TYPE_STEP_COUNTER returns cumulative steps since last device reboot, NOT today's steps.
    // Convert it into today's step count using a reboot-safe per-day baseline.
    val todaySteps = computeDailySensorSteps(dateKey, rawStepsSinceBoot)
    return Result.success(todaySteps.coerceIn(0L, 200_000L))
  }

  private fun computeDailySensorSteps(dateKey: String, rawSinceBoot: Long): Long {
    val savedDate = sensorPrefs.getString(KEY_BASELINE_DATE, null)
    val savedBaseline = sensorPrefs.getLong(KEY_BASELINE_RAW_STEPS, -1L)

    val baseline = when {
      savedDate != dateKey || savedBaseline < 0L -> {
        sensorPrefs.edit()
          .putString(KEY_BASELINE_DATE, dateKey)
          .putLong(KEY_BASELINE_RAW_STEPS, rawSinceBoot)
          .putLong(KEY_LAST_RAW_STEPS, rawSinceBoot)
          .apply()
        rawSinceBoot
      }
      rawSinceBoot < savedBaseline -> {
        // Device rebooted since baseline was recorded; start counting from 0 post-reboot.
        sensorPrefs.edit()
          .putLong(KEY_BASELINE_RAW_STEPS, 0L)
          .putLong(KEY_LAST_RAW_STEPS, rawSinceBoot)
          .apply()
        0L
      }
      else -> {
        sensorPrefs.edit().putLong(KEY_LAST_RAW_STEPS, rawSinceBoot).apply()
        savedBaseline
      }
    }
    return (rawSinceBoot - baseline).coerceAtLeast(0L)
  }

  private fun calibrateStepSensorBaselineIfAvailable(dateKey: String, knownTodaySteps: Long) {
    val lastRaw = sensorPrefs.getLong(KEY_LAST_RAW_STEPS, -1L)
    if (lastRaw >= knownTodaySteps && lastRaw >= 0L) {
      sensorPrefs.edit()
        .putString(KEY_BASELINE_DATE, dateKey)
        .putLong(KEY_BASELINE_RAW_STEPS, lastRaw - knownTodaySteps)
        .apply()
    }
  }

  private fun formatOriginPackageName(packageName: String): String {
    return when {
      packageName.equals("android", ignoreCase = true) -> "Phone (Android)"
      packageName.contains("healthdata", ignoreCase = true) -> "Health Connect"
      packageName.contains("fitbit", ignoreCase = true) -> "Fitbit"
      packageName.contains("shealth", ignoreCase = true) ||
        packageName.contains("samsung", ignoreCase = true) -> "Samsung Health"
      packageName.contains("garmin", ignoreCase = true) -> "Garmin Connect"
      packageName.contains("fitness", ignoreCase = true) -> "Google Fit / Health"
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
    const val PERMISSION_READ_EXERCISE_ROUTES = "android.permission.health.READ_EXERCISE_ROUTES"
    const val STEP_SENSOR_PREFS = "vitalpulse_step_sensor_prefs"
    const val KEY_BASELINE_DATE = "baseline_date"
    const val KEY_BASELINE_RAW_STEPS = "baseline_raw_steps"
    const val KEY_LAST_RAW_STEPS = "last_raw_steps"
  }
}
