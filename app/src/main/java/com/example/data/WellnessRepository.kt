package com.example.data

import android.content.Context
import com.example.R
import com.example.health.SmartwatchSyncSnapshot
import com.example.model.DailyActivitySummary
import com.example.model.DateUtils
import com.example.model.ErrorReportCategory
import com.example.model.ErrorReportEntry
import com.example.model.FoodLogEntry
import com.example.model.GoalFocus
import com.example.model.HeartRateContext
import com.example.model.HeartRateEntry
import com.example.model.MealType
import com.example.model.UserGoals
import com.example.model.WeightEntry
import com.example.model.WorkoutEntry
import com.example.model.WorkoutType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class WellnessRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(expectedUserId: String): String {
    val uid = auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user write." }
    return uid
  }

  private fun userDocRef(userId: String) = db.collection("users").document(userId)

  fun observeUserGoals(userId: String): Flow<UserGoals?> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId"
    emitAll(
      userDocRef(userId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(UserGoals::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.GET, path, userId)
          throw error
        }
    )
  }

  suspend fun ensureDefaultGoals(userId: String, displayName: String): Result<Unit> {
    val docPath = "users/$userId"
    return try {
      val uid = requireUserId(userId)
      val ref = userDocRef(uid)
      val existing = ref.get().await()
      if (!existing.exists()) {
        val cleanName = displayName.trim().ifBlank { "VitalPulse Member" }.take(80)
        val defaults = GoalFocus.MAINTAIN
        val payload = mapOf(
          "userId" to uid,
          "displayName" to cleanName,
          "calorieTarget" to defaults.calorieTarget,
          "proteinTargetG" to defaults.proteinG,
          "carbsTargetG" to defaults.carbsG,
          "fatTargetG" to defaults.fatG,
          "stepsTarget" to defaults.stepsTarget,
          "activeCaloriesTarget" to defaults.activeCaloriesTarget,
          "activeMinutesTarget" to defaults.activeMinutesTarget,
          "waterTargetMl" to defaults.waterTargetMl,
          "goalFocus" to defaults.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        ref.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateUserGoals(
    userId: String,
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
  ): Result<Unit> {
    val docPath = "users/$userId"
    return try {
      val uid = requireUserId(userId)
      val cleanName = displayName.trim().ifBlank { "VitalPulse Member" }.take(80)
      val boundedCalories = calorieTarget.coerceIn(500L, 10_000L)
      val boundedProtein = proteinTargetG.coerceIn(10L, 500L)
      val boundedCarbs = carbsTargetG.coerceIn(10L, 1_000L)
      val boundedFat = fatTargetG.coerceIn(10L, 400L)
      val boundedSteps = stepsTarget.coerceIn(1_000L, 100_000L)
      val boundedActiveCal = activeCaloriesTarget.coerceIn(50L, 5_000L)
      val boundedActiveMin = activeMinutesTarget.coerceIn(5L, 600L)
      val boundedWater = waterTargetMl.coerceIn(500L, 10_000L)
      val boundedWeight = targetWeightKg?.coerceIn(20.0, 400.0)

      val ref = userDocRef(uid)
      val existing = ref.get().await()
      if (existing.exists()) {
        val updates = mapOf(
          "displayName" to cleanName,
          "calorieTarget" to boundedCalories,
          "proteinTargetG" to boundedProtein,
          "carbsTargetG" to boundedCarbs,
          "fatTargetG" to boundedFat,
          "stepsTarget" to boundedSteps,
          "activeCaloriesTarget" to boundedActiveCal,
          "activeMinutesTarget" to boundedActiveMin,
          "waterTargetMl" to boundedWater,
          "targetWeightKg" to (boundedWeight ?: FieldValue.delete()),
          "goalFocus" to goalFocus.name,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        ref.update(updates).await()
      } else {
        val createMap = mapOf(
          "userId" to uid,
          "displayName" to cleanName,
          "calorieTarget" to boundedCalories,
          "proteinTargetG" to boundedProtein,
          "carbsTargetG" to boundedCarbs,
          "fatTargetG" to boundedFat,
          "stepsTarget" to boundedSteps,
          "activeCaloriesTarget" to boundedActiveCal,
          "activeMinutesTarget" to boundedActiveMin,
          "waterTargetMl" to boundedWater,
          "targetWeightKg" to boundedWeight,
          "goalFocus" to goalFocus.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        ref.set(createMap).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  fun observeFoodLogsForDate(userId: String, dateKey: String): Flow<List<FoodLogEntry>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/foodLogs"
    emitAll(
      userDocRef(userId).collection("foodLogs")
        .whereEqualTo("dateKey", dateKey)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(FoodLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.LIST, path, userId)
          throw error
        }
    )
  }

  suspend fun addFoodLog(
    userId: String,
    dateKey: String,
    name: String,
    mealType: MealType,
    calories: Long,
    proteinG: Long,
    carbsG: Long,
    fatG: Long,
    servingLabel: String,
    notes: String?,
  ): Result<Unit> {
    var docPath = "users/$userId/foodLogs"
    return try {
      val uid = requireUserId(userId)
      val cleanName = name.trim().take(100)
      require(cleanName.isNotEmpty()) { "Food name cannot be empty." }
      require(dateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Invalid date format." }
      val cleanServing = servingLabel.trim().ifBlank { "1 serving" }.take(60)
      val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(200)

      val ref = userDocRef(uid).collection("foodLogs").document()
      docPath = ref.path

      val payload = mapOf(
        "userId" to uid,
        "dateKey" to dateKey,
        "name" to cleanName,
        "mealType" to mealType.name,
        "calories" to calories.coerceIn(0L, 10_000L),
        "proteinG" to proteinG.coerceIn(0L, 1_000L),
        "carbsG" to carbsG.coerceIn(0L, 1_000L),
        "fatG" to fatG.coerceIn(0L, 1_000L),
        "servingLabel" to cleanServing,
        "notes" to cleanNotes,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

      ref.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteFoodLog(userId: String, foodLogId: String): Result<Unit> {
    val docPath = "users/$userId/foodLogs/$foodLogId"
    return try {
      val uid = requireUserId(userId)
      require(foodLogId.isNotBlank()) { "Food log ID must not be blank." }
      userDocRef(uid).collection("foodLogs").document(foodLogId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  fun observeDailyActivity(userId: String, dateKey: String): Flow<DailyActivitySummary?> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/dailyActivities/$dateKey"
    emitAll(
      userDocRef(userId).collection("dailyActivities").document(dateKey)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(DailyActivitySummary::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.GET, path, userId)
          throw error
        }
    )
  }

  fun observeRecentDailyActivities(userId: String): Flow<List<DailyActivitySummary>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/dailyActivities"
    emitAll(
      userDocRef(userId).collection("dailyActivities")
        .orderBy("dateKey", Query.Direction.DESCENDING)
        .limit(7)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(DailyActivitySummary::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.dateKey }
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.LIST, path, userId)
          throw error
        }
    )
  }

  suspend fun saveSyncedActivitySnapshot(
    userId: String,
    snapshot: SmartwatchSyncSnapshot,
  ): Result<Unit> {
    val docPath = "users/$userId/dailyActivities/${snapshot.dateKey}"
    return try {
      val uid = requireUserId(userId)
      val ref = userDocRef(uid).collection("dailyActivities").document(snapshot.dateKey)
      val existing = ref.get().await()
      val boundedSource = snapshot.sourceLabel.trim().ifBlank { "Health Connect (Smartwatch)" }.take(80)

      val existingWater = existing.getLong("waterMl") ?: 0L
      val mergedWater = maxOf(existingWater, snapshot.waterMl.coerceIn(0L, 20_000L))

      if (existing.exists()) {
        ref.update(
          mapOf(
            "steps" to snapshot.steps.coerceIn(0L, 200_000L),
            "activeCaloriesBurned" to snapshot.activeCaloriesBurned.coerceIn(0L, 20_000L),
            "activeMinutes" to snapshot.activeMinutes.coerceIn(0L, 1_440L),
            "distanceMeters" to snapshot.distanceMeters.coerceIn(0L, 500_000L),
            "avgHeartRateBpm" to snapshot.avgHeartRateBpm.coerceIn(0L, 250L),
            "waterMl" to mergedWater,
            "sourceLabel" to boundedSource,
            "syncedAtEpochMs" to snapshot.syncedAtEpochMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        ref.set(
          mapOf(
            "userId" to uid,
            "dateKey" to snapshot.dateKey,
            "steps" to snapshot.steps.coerceIn(0L, 200_000L),
            "activeCaloriesBurned" to snapshot.activeCaloriesBurned.coerceIn(0L, 20_000L),
            "activeMinutes" to snapshot.activeMinutes.coerceIn(0L, 1_440L),
            "distanceMeters" to snapshot.distanceMeters.coerceIn(0L, 500_000L),
            "avgHeartRateBpm" to snapshot.avgHeartRateBpm.coerceIn(0L, 250L),
            "waterMl" to snapshot.waterMl.coerceIn(0L, 20_000L),
            "sourceLabel" to boundedSource,
            "syncedAtEpochMs" to snapshot.syncedAtEpochMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }

      for (workout in snapshot.workouts) {
        val docId = workout.externalRecordId.take(120)
        val wRef = userDocRef(uid).collection("workouts").document(docId)
        val wExisting = wRef.get().await()
        val cleanTitle = workout.title.trim().ifBlank { "${workout.activityType.label} Session" }.take(100)
        val cleanSource = workout.sourceLabel.trim().ifBlank { "Health Connect (Smartwatch)" }.take(80)

        if (wExisting.exists()) {
          wRef.update(
            mapOf(
              "dateKey" to snapshot.dateKey,
              "title" to cleanTitle,
              "activityType" to workout.activityType.name,
              "durationMinutes" to workout.durationMinutes.coerceIn(1L, 1_440L),
              "caloriesBurned" to workout.caloriesBurned.coerceIn(0L, 10_000L),
              "avgHeartRateBpm" to workout.avgHeartRateBpm.coerceIn(0L, 250L),
              "sourceLabel" to cleanSource,
              "externalRecordId" to docId,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        } else {
          wRef.set(
            mapOf(
              "userId" to uid,
              "dateKey" to snapshot.dateKey,
              "title" to cleanTitle,
              "activityType" to workout.activityType.name,
              "durationMinutes" to workout.durationMinutes.coerceIn(1L, 1_440L),
              "caloriesBurned" to workout.caloriesBurned.coerceIn(0L, 10_000L),
              "avgHeartRateBpm" to workout.avgHeartRateBpm.coerceIn(0L, 250L),
              "sourceLabel" to cleanSource,
              "externalRecordId" to docId,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }

      // Persist synced Health Connect heart rate summary if available
      if (snapshot.avgHeartRateBpm in 25L..250L) {
        val hrDocId = "hc_avg_${snapshot.dateKey}"
        val hrRef = userDocRef(uid).collection("heartRateLogs").document(hrDocId)
        val hrExisting = hrRef.get().await()
        if (hrExisting.exists()) {
          hrRef.update(
            mapOf(
              "bpm" to snapshot.avgHeartRateBpm,
              "sourceLabel" to boundedSource,
              "recordedAtEpochMs" to snapshot.syncedAtEpochMs.coerceAtLeast(0L),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        } else {
          hrRef.set(
            mapOf(
              "userId" to uid,
              "dateKey" to snapshot.dateKey,
              "bpm" to snapshot.avgHeartRateBpm,
              "contextLabel" to HeartRateContext.GENERAL.name,
              "sourceLabel" to boundedSource,
              "recordedAtEpochMs" to snapshot.syncedAtEpochMs.coerceAtLeast(0L),
              "externalRecordId" to hrDocId,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }

      // Persist synced Health Connect weight records (recent smart scale / watch entries)
      for (weight in snapshot.weights) {
        val wDocId = weight.externalRecordId.take(120)
        val wRef = userDocRef(uid).collection("weightLogs").document(wDocId)
        val wExisting = wRef.get().await()
        val weightDateKey = Instant.ofEpochMilli(weight.recordedAtEpochMs)
          .atZone(ZoneId.systemDefault())
          .toLocalDate()
          .format(DateTimeFormatter.ISO_LOCAL_DATE)
        val cleanSource = weight.sourceLabel.trim().ifBlank { "Health Connect" }.take(80)
        val boundedKg = weight.weightKg.coerceIn(20.0, 400.0)

        if (wExisting.exists()) {
          wRef.update(
            mapOf(
              "dateKey" to weightDateKey,
              "weightKg" to boundedKg,
              "sourceLabel" to cleanSource,
              "recordedAtEpochMs" to weight.recordedAtEpochMs.coerceAtLeast(0L),
              "externalRecordId" to wDocId,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        } else {
          wRef.set(
            mapOf(
              "userId" to uid,
              "dateKey" to weightDateKey,
              "weightKg" to boundedKg,
              "sourceLabel" to cleanSource,
              "recordedAtEpochMs" to weight.recordedAtEpochMs.coerceAtLeast(0L),
              "externalRecordId" to wDocId,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun saveSensorStepCount(
    userId: String,
    dateKey: String,
    steps: Long,
  ): Result<Unit> {
    val docPath = "users/$userId/dailyActivities/$dateKey"
    return try {
      val uid = requireUserId(userId)
      val ref = userDocRef(uid).collection("dailyActivities").document(dateKey)
      val existing = ref.get().await()
      val boundedSteps = steps.coerceIn(0L, 200_000L)
      val estCalories = (boundedSteps * 0.04).toLong().coerceIn(0L, 20_000L)
      val estMinutes = (boundedSteps / 110L).coerceIn(0L, 1_440L)
      val estDistance = (boundedSteps * 0.76).toLong().coerceIn(0L, 500_000L)

      if (existing.exists()) {
        ref.update(
          mapOf(
            "steps" to boundedSteps,
            "activeCaloriesBurned" to estCalories,
            "activeMinutes" to estMinutes,
            "distanceMeters" to estDistance,
            "sourceLabel" to "Device Step Sensor",
            "syncedAtEpochMs" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        ref.set(
          mapOf(
            "userId" to uid,
            "dateKey" to dateKey,
            "steps" to boundedSteps,
            "activeCaloriesBurned" to estCalories,
            "activeMinutes" to estMinutes,
            "distanceMeters" to estDistance,
            "avgHeartRateBpm" to 0L,
            "waterMl" to 0L,
            "sourceLabel" to "Device Step Sensor",
            "syncedAtEpochMs" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateWaterIntake(
    userId: String,
    dateKey: String,
    newWaterMl: Long,
  ): Result<Unit> {
    val docPath = "users/$userId/dailyActivities/$dateKey"
    return try {
      val uid = requireUserId(userId)
      val ref = userDocRef(uid).collection("dailyActivities").document(dateKey)
      val existing = ref.get().await()
      val boundedWater = newWaterMl.coerceIn(0L, 20_000L)

      if (existing.exists()) {
        ref.update(
          mapOf(
            "waterMl" to boundedWater,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        ref.set(
          mapOf(
            "userId" to uid,
            "dateKey" to dateKey,
            "steps" to 0L,
            "activeCaloriesBurned" to 0L,
            "activeMinutes" to 0L,
            "distanceMeters" to 0L,
            "avgHeartRateBpm" to 0L,
            "waterMl" to boundedWater,
            "sourceLabel" to "Manual Log",
            "syncedAtEpochMs" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeWorkoutsForDate(userId: String, dateKey: String): Flow<List<WorkoutEntry>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/workouts"
    emitAll(
      userDocRef(userId).collection("workouts")
        .whereEqualTo("dateKey", dateKey)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(WorkoutEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.LIST, path, userId)
          throw error
        }
    )
  }

  suspend fun addManualWorkout(
    userId: String,
    dateKey: String,
    title: String,
    activityType: WorkoutType,
    durationMinutes: Long,
    caloriesBurned: Long,
    avgHeartRateBpm: Long,
  ): Result<Unit> {
    var docPath = "users/$userId/workouts"
    return try {
      val uid = requireUserId(userId)
      val cleanTitle = title.trim().take(100)
      require(cleanTitle.isNotEmpty()) { "Workout title cannot be empty." }
      val boundedDuration = durationMinutes.coerceIn(1L, 1_440L)
      val boundedCalories = caloriesBurned.coerceIn(0L, 10_000L)
      val boundedHr = avgHeartRateBpm.coerceIn(0L, 250L)

      val wRef = userDocRef(uid).collection("workouts").document()
      docPath = wRef.path

      wRef.set(
        mapOf(
          "userId" to uid,
          "dateKey" to dateKey,
          "title" to cleanTitle,
          "activityType" to activityType.name,
          "durationMinutes" to boundedDuration,
          "caloriesBurned" to boundedCalories,
          "avgHeartRateBpm" to boundedHr,
          "sourceLabel" to "Manual Log",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      val actRef = userDocRef(uid).collection("dailyActivities").document(dateKey)
      val actSnap = actRef.get().await()
      if (actSnap.exists()) {
        val currentMin = actSnap.getLong("activeMinutes") ?: 0L
        val currentCal = actSnap.getLong("activeCaloriesBurned") ?: 0L
        actRef.update(
          mapOf(
            "activeMinutes" to (currentMin + boundedDuration).coerceIn(0L, 1_440L),
            "activeCaloriesBurned" to (currentCal + boundedCalories).coerceIn(0L, 20_000L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        actRef.set(
          mapOf(
            "userId" to uid,
            "dateKey" to dateKey,
            "steps" to 0L,
            "activeCaloriesBurned" to boundedCalories,
            "activeMinutes" to boundedDuration,
            "distanceMeters" to 0L,
            "avgHeartRateBpm" to boundedHr,
            "waterMl" to 0L,
            "sourceLabel" to "Manual Log",
            "syncedAtEpochMs" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteWorkout(userId: String, workoutId: String): Result<Unit> {
    val docPath = "users/$userId/workouts/$workoutId"
    return try {
      val uid = requireUserId(userId)
      require(workoutId.isNotBlank()) { "Workout ID must not be blank." }
      userDocRef(uid).collection("workouts").document(workoutId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  // --- Heart Rate Logs ---

  fun observeHeartRateLogs(userId: String): Flow<List<HeartRateEntry>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/heartRateLogs"
    emitAll(
      userDocRef(userId).collection("heartRateLogs")
        .orderBy("recordedAtEpochMs", Query.Direction.DESCENDING)
        .limit(30)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(HeartRateEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.LIST, path, userId)
          throw error
        }
    )
  }

  suspend fun addHeartRateLog(
    userId: String,
    dateKey: String,
    bpm: Long,
    context: HeartRateContext,
    sourceLabel: String = "Manual Log",
    recordedAtEpochMs: Long = System.currentTimeMillis(),
  ): Result<Unit> {
    var docPath = "users/$userId/heartRateLogs"
    return try {
      val uid = requireUserId(userId)
      val boundedBpm = bpm.coerceIn(25L, 250L)
      val cleanSource = sourceLabel.trim().ifBlank { "Manual Log" }.take(80)
      val ref = userDocRef(uid).collection("heartRateLogs").document()
      docPath = ref.path
      ref.set(
        mapOf(
          "userId" to uid,
          "dateKey" to dateKey,
          "bpm" to boundedBpm,
          "contextLabel" to context.name,
          "sourceLabel" to cleanSource,
          "recordedAtEpochMs" to recordedAtEpochMs.coerceAtLeast(0L),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteHeartRateLog(userId: String, logId: String): Result<Unit> {
    val docPath = "users/$userId/heartRateLogs/$logId"
    return try {
      val uid = requireUserId(userId)
      require(logId.isNotBlank())
      userDocRef(uid).collection("heartRateLogs").document(logId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  // --- Weight Logs ---

  fun observeWeightLogs(userId: String): Flow<List<WeightEntry>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/weightLogs"
    emitAll(
      userDocRef(userId).collection("weightLogs")
        .orderBy("recordedAtEpochMs", Query.Direction.DESCENDING)
        .limit(30)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(WeightEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.LIST, path, userId)
          throw error
        }
    )
  }

  suspend fun addWeightLog(
    userId: String,
    dateKey: String,
    weightKg: Double,
    bodyFatPercent: Double?,
    notes: String?,
    sourceLabel: String = "Manual Log",
    recordedAtEpochMs: Long = System.currentTimeMillis(),
  ): Result<Unit> {
    var docPath = "users/$userId/weightLogs"
    return try {
      val uid = requireUserId(userId)
      val boundedKg = weightKg.coerceIn(20.0, 400.0)
      val boundedFat = bodyFatPercent?.coerceIn(2.0, 75.0)
      val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
      val cleanSource = sourceLabel.trim().ifBlank { "Manual Log" }.take(80)

      val ref = userDocRef(uid).collection("weightLogs").document()
      docPath = ref.path
      val payload = mapOf(
        "userId" to uid,
        "dateKey" to dateKey,
        "weightKg" to boundedKg,
        "bodyFatPercent" to boundedFat,
        "notes" to cleanNotes,
        "sourceLabel" to cleanSource,
        "recordedAtEpochMs" to recordedAtEpochMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

      ref.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteWeightLog(userId: String, logId: String): Result<Unit> {
    val docPath = "users/$userId/weightLogs/$logId"
    return try {
      val uid = requireUserId(userId)
      require(logId.isNotBlank())
      userDocRef(uid).collection("weightLogs").document(logId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  // --- Error Reports ---

  fun observeErrorReports(userId: String): Flow<List<ErrorReportEntry>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/errorReports"
    emitAll(
      userDocRef(userId).collection("errorReports")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(20)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(ErrorReportEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          logStreamErrorIfActive(error, OperationType.LIST, path, userId)
          throw error
        }
    )
  }

  suspend fun submitErrorReport(
    userId: String,
    category: ErrorReportCategory,
    title: String,
    description: String,
    includeDiagnostics: Boolean,
  ): Result<Unit> {
    var docPath = "users/$userId/errorReports"
    return try {
      val uid = requireUserId(userId)
      val cleanTitle = title.trim().take(120)
      val cleanDescription = description.trim().take(1000)
      require(cleanTitle.isNotEmpty()) { "Report title cannot be empty." }
      require(cleanDescription.isNotEmpty()) { "Please describe what happened." }

      val diag = if (includeDiagnostics) AppErrorReporter.formatDiagnosticBundle().take(4000) else null
      val ref = userDocRef(uid).collection("errorReports").document()
      docPath = ref.path

      val payload = mapOf(
        "userId" to uid,
        "category" to category.name,
        "title" to cleanTitle,
        "description" to cleanDescription,
        "diagnosticLog" to diag,
        "appVersion" to AppErrorReporter.appVersionLabel(),
        "deviceModel" to AppErrorReporter.deviceSummary(),
        "status" to "SUBMITTED",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

      ref.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteErrorReport(userId: String, reportId: String): Result<Unit> {
    val docPath = "users/$userId/errorReports/$reportId"
    return try {
      val uid = requireUserId(userId)
      require(reportId.isNotBlank())
      userDocRef(uid).collection("errorReports").document(reportId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  private fun logStreamErrorIfActive(
    error: Throwable,
    operationType: OperationType,
    path: String,
    userId: String,
  ) {
    val firestoreError = generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
    if (firestoreError == null && error is CancellationException) return
    val toLog = firestoreError ?: (error as? Exception)
    if (toLog != null && auth.currentUser?.uid == userId) {
      handleFirestoreError(toLog, operationType, path)
    }
  }
}
