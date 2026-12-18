package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.WellnessAiService
import com.example.data.AppErrorReporter
import com.example.data.DiagnosticCategory
import com.example.data.DiagnosticEvent
import com.example.data.WellnessRepository
import com.example.health.HealthConnectAvailability
import com.example.health.SmartwatchSyncService
import com.example.model.CoachChatMessage
import com.example.model.DailyActivitySummary
import com.example.model.DateUtils
import com.example.model.ErrorReportCategory
import com.example.model.ErrorReportEntry
import com.example.model.FoodLogEntry
import com.example.model.GeneratedRecipe
import com.example.model.GoalFocus
import com.example.model.HeartRateContext
import com.example.model.HeartRateEntry
import com.example.model.MealType
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.model.WeightEntry
import com.example.model.WorkoutEntry
import com.example.model.WorkoutType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface RecipeGenerationState {
  data object Idle : RecipeGenerationState
  data object Loading : RecipeGenerationState
  data class Success(val recipe: GeneratedRecipe) : RecipeGenerationState
  data class Error(val message: String) : RecipeGenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class VitalPulseViewModel(
  private val repository: WellnessRepository,
  private val syncService: SmartwatchSyncService,
  private val aiService: WellnessAiService,
  private val currentUserId: String,
  private val defaultDisplayName: String,
) : ViewModel() {

  private val _selectedDateKey = MutableStateFlow(DateUtils.todayKey())
  val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

  private val _healthConnectAvailability = MutableStateFlow(syncService.checkAvailability())
  val healthConnectAvailability: StateFlow<HealthConnectAvailability> = _healthConnectAvailability.asStateFlow()

  private val _grantedHealthPermissions = MutableStateFlow<Set<String>>(emptySet())
  val grantedHealthPermissions: StateFlow<Set<String>> = _grantedHealthPermissions.asStateFlow()

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val _connectedWatchSources = MutableStateFlow<List<String>>(emptyList())
  val connectedWatchSources: StateFlow<List<String>> = _connectedWatchSources.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

  val diagnosticEvents: StateFlow<List<DiagnosticEvent>> = AppErrorReporter.events
  val requiredHealthPermissions: Set<String> = syncService.requiredPermissions
  val hasPhoneStepSensor: Boolean = syncService.hasPhoneStepSensor()

  // AI Coach State
  private val _coachMessages = MutableStateFlow<List<CoachChatMessage>>(
    listOf(
      CoachChatMessage(
        id = "welcome",
        fromUser = false,
        text = "Hi! I'm your VitalPulse AI Coach. Ask me how to hit your macro targets, optimize recovery from today's watch workouts, or plan balanced meals.",
      )
    )
  )
  val coachMessages: StateFlow<List<CoachChatMessage>> = _coachMessages.asStateFlow()

  private val _coachStreamingText = MutableStateFlow<String?>(null)
  val coachStreamingText: StateFlow<String?> = _coachStreamingText.asStateFlow()

  private val _isCoachLoading = MutableStateFlow(false)
  val isCoachLoading: StateFlow<Boolean> = _isCoachLoading.asStateFlow()

  private val _coachError = MutableStateFlow<String?>(null)
  val coachError: StateFlow<String?> = _coachError.asStateFlow()

  private val _recipeState = MutableStateFlow<RecipeGenerationState>(RecipeGenerationState.Idle)
  val recipeState: StateFlow<RecipeGenerationState> = _recipeState.asStateFlow()

  val goalsState: StateFlow<UiState<UserGoals>> = repository.observeUserGoals(currentUserId)
    .map<UserGoals?, UiState<UserGoals>> { goals ->
      UiState.Success(goals ?: UserGoals(userId = currentUserId, displayName = defaultDisplayName))
    }
    .unwrapFirestoreErrors("goals")
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val foodLogsState: StateFlow<UiState<List<FoodLogEntry>>> = _selectedDateKey
    .flatMapLatest { dateKey -> repository.observeFoodLogsForDate(currentUserId, dateKey) }
    .map<List<FoodLogEntry>, UiState<List<FoodLogEntry>>> { UiState.Success(it) }
    .unwrapFirestoreErrors("food logs")
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val dailyActivityState: StateFlow<UiState<DailyActivitySummary>> = _selectedDateKey
    .flatMapLatest { dateKey -> repository.observeDailyActivity(currentUserId, dateKey) }
    .map<DailyActivitySummary?, UiState<DailyActivitySummary>> { summary ->
      UiState.Success(summary ?: DailyActivitySummary(userId = currentUserId, dateKey = _selectedDateKey.value))
    }
    .unwrapFirestoreErrors("daily activity")
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val recentActivitiesState: StateFlow<UiState<List<DailyActivitySummary>>> =
    repository.observeRecentDailyActivities(currentUserId)
      .map<List<DailyActivitySummary>, UiState<List<DailyActivitySummary>>> { UiState.Success(it) }
      .unwrapFirestoreErrors("activity history")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val workoutsState: StateFlow<UiState<List<WorkoutEntry>>> = _selectedDateKey
    .flatMapLatest { dateKey -> repository.observeWorkoutsForDate(currentUserId, dateKey) }
    .map<List<WorkoutEntry>, UiState<List<WorkoutEntry>>> { UiState.Success(it) }
    .unwrapFirestoreErrors("workouts")
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val heartRateLogsState: StateFlow<UiState<List<HeartRateEntry>>> =
    repository.observeHeartRateLogs(currentUserId)
      .map<List<HeartRateEntry>, UiState<List<HeartRateEntry>>> { UiState.Success(it) }
      .unwrapFirestoreErrors("heart rate logs")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val weightLogsState: StateFlow<UiState<List<WeightEntry>>> =
    repository.observeWeightLogs(currentUserId)
      .map<List<WeightEntry>, UiState<List<WeightEntry>>> { UiState.Success(it) }
      .unwrapFirestoreErrors("weight logs")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val errorReportsState: StateFlow<UiState<List<ErrorReportEntry>>> =
    repository.observeErrorReports(currentUserId)
      .map<List<ErrorReportEntry>, UiState<List<ErrorReportEntry>>> { UiState.Success(it) }
      .unwrapFirestoreErrors("error reports")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  init {
    viewModelScope.launch {
      repository.ensureDefaultGoals(currentUserId, defaultDisplayName)
      refreshHealthConnectStatus(autoSyncIfGranted = true)
    }
  }

  fun selectDate(dateKey: String) {
    _selectedDateKey.value = dateKey
  }

  fun shiftDate(deltaDays: Long) {
    val candidate = DateUtils.shiftDateKey(_selectedDateKey.value, deltaDays)
    val today = DateUtils.todayKey()
    if (candidate <= today) {
      _selectedDateKey.value = candidate
    }
  }

  fun refreshHealthConnectStatus(autoSyncIfGranted: Boolean = false) {
    viewModelScope.launch {
      val availability = syncService.checkAvailability()
      _healthConnectAvailability.value = availability
      if (availability == HealthConnectAvailability.AVAILABLE) {
        val granted = syncService.getGrantedPermissions()
        _grantedHealthPermissions.value = granted
        if (autoSyncIfGranted && granted.containsAll(requiredHealthPermissions)) {
          syncSmartwatchNow(silent = true)
        }
      } else {
        _grantedHealthPermissions.value = emptySet()
      }
    }
  }

  fun onHealthPermissionsResult(granted: Set<String>) {
    _grantedHealthPermissions.value = granted
    if (granted.containsAll(requiredHealthPermissions)) {
      syncSmartwatchNow(silent = false)
    } else {
      _snackbarEvents.tryEmit("Grant all Health Connect permissions to sync smartwatch data.")
    }
  }

  fun syncSmartwatchNow(silent: Boolean = false) {
    if (_isSyncing.value) return
    viewModelScope.launch {
      _isSyncing.value = true
      val dateKey = _selectedDateKey.value
      val syncResult = syncService.syncDailyActivityFromWatch(dateKey)
      syncResult
        .onSuccess { snapshot ->
          _connectedWatchSources.value = snapshot.connectedSources
          repository.saveSyncedActivitySnapshot(currentUserId, snapshot)
            .onSuccess {
              if (!silent) {
                val msg = if (snapshot.steps == 0L && snapshot.workouts.isEmpty() && snapshot.weights.isEmpty()) {
                  "Synced with Health Connect · No watch records found for ${DateUtils.formatDisplayDate(dateKey)} yet."
                } else {
                  "Smartwatch synced: ${snapshot.steps} steps, ${snapshot.activeCaloriesBurned} kcal burned."
                }
                _snackbarEvents.tryEmit(msg)
              }
            }
            .onFailure { err ->
              _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save synced smartwatch data.")
            }
        }
        .onFailure { err ->
          if (!silent) {
            _snackbarEvents.tryEmit(err.localizedMessage ?: "Unable to read from Health Connect.")
          }
        }
      _isSyncing.value = false
    }
  }

  fun syncFromPhoneStepSensor() {
    if (_isSyncing.value) return
    viewModelScope.launch {
      _isSyncing.value = true
      val dateKey = _selectedDateKey.value
      syncService.readOnDeviceStepSensorOnce()
        .onSuccess { steps ->
          repository.saveSensorStepCount(currentUserId, dateKey, steps)
            .onSuccess {
              _snackbarEvents.tryEmit("Synced $steps steps from device sensor.")
            }
            .onFailure { err ->
              _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save step count.")
            }
        }
        .onFailure { err ->
          AppErrorReporter.record(DiagnosticCategory.SMARTWATCH_SYNC, "Phone step sensor failed", err)
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Step sensor unavailable.")
        }
      _isSyncing.value = false
    }
  }

  fun addWater(deltaMl: Long) {
    val currentWater = (dailyActivityState.value as? UiState.Success)?.data?.waterMl ?: 0L
    val nextWater = (currentWater + deltaMl).coerceIn(0L, 20_000L)
    viewModelScope.launch {
      repository.updateWaterIntake(currentUserId, _selectedDateKey.value, nextWater)
        .onSuccess {
          if (deltaMl > 0L) {
            val wroteHc = syncService.writeHydrationToHealthConnect(deltaMl, System.currentTimeMillis()).getOrDefault(false)
            val suffix = if (wroteHc) " & synced to Health Connect" else ""
            _snackbarEvents.tryEmit("Added +${deltaMl} ml water ($nextWater ml today)$suffix")
          } else {
            _snackbarEvents.tryEmit("Updated water intake to $nextWater ml")
          }
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update hydration.")
        }
    }
  }

  fun setWaterTotal(newTotalMl: Long) {
    val currentWater = (dailyActivityState.value as? UiState.Success)?.data?.waterMl ?: 0L
    val bounded = newTotalMl.coerceIn(0L, 20_000L)
    val delta = bounded - currentWater
    viewModelScope.launch {
      repository.updateWaterIntake(currentUserId, _selectedDateKey.value, bounded)
        .onSuccess {
          if (delta > 0L) {
            syncService.writeHydrationToHealthConnect(delta, System.currentTimeMillis())
          }
          _snackbarEvents.tryEmit("Hydration updated to $bounded ml")
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update hydration.")
        }
    }
  }

  fun addFoodLog(
    name: String,
    mealType: MealType,
    calories: Long,
    proteinG: Long,
    carbsG: Long,
    fatG: Long,
    servingLabel: String,
    notes: String?,
  ) {
    viewModelScope.launch {
      repository.addFoodLog(
        userId = currentUserId,
        dateKey = _selectedDateKey.value,
        name = name,
        mealType = mealType,
        calories = calories,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        servingLabel = servingLabel,
        notes = notes,
      ).onSuccess {
        _snackbarEvents.tryEmit("Logged $name ($calories kcal)")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to log food.")
      }
    }
  }

  fun deleteFoodLog(foodLogId: String) {
    viewModelScope.launch {
      repository.deleteFoodLog(currentUserId, foodLogId)
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to remove food item.")
        }
    }
  }

  fun addManualWorkout(
    title: String,
    activityType: WorkoutType,
    durationMinutes: Long,
    caloriesBurned: Long,
    avgHeartRateBpm: Long,
  ) {
    viewModelScope.launch {
      repository.addManualWorkout(
        userId = currentUserId,
        dateKey = _selectedDateKey.value,
        title = title,
        activityType = activityType,
        durationMinutes = durationMinutes,
        caloriesBurned = caloriesBurned,
        avgHeartRateBpm = avgHeartRateBpm,
      ).onSuccess {
        _snackbarEvents.tryEmit("Logged $title ($durationMinutes min)")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to log workout.")
      }
    }
  }

  fun deleteWorkout(workoutId: String) {
    viewModelScope.launch {
      repository.deleteWorkout(currentUserId, workoutId)
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to remove workout.")
        }
    }
  }

  // --- Heart Rate & Body Weight ---

  fun logHeartRate(bpm: Long, context: HeartRateContext) {
    viewModelScope.launch {
      val nowMs = System.currentTimeMillis()
      val dateKey = _selectedDateKey.value
      repository.addHeartRateLog(
        userId = currentUserId,
        dateKey = dateKey,
        bpm = bpm,
        context = context,
        sourceLabel = "Manual Log",
        recordedAtEpochMs = nowMs,
      ).onSuccess {
        val wroteToHc = syncService.writeHeartRateToHealthConnect(bpm, nowMs).getOrDefault(false)
        val suffix = if (wroteToHc) " & synced to Health Connect" else ""
        _snackbarEvents.tryEmit("Recorded $bpm bpm (${context.label})$suffix")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to record heart rate.")
      }
    }
  }

  fun deleteHeartRateLog(logId: String) {
    viewModelScope.launch {
      repository.deleteHeartRateLog(currentUserId, logId)
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to delete heart rate entry.")
        }
    }
  }

  fun logWeight(weightKg: Double, bodyFatPercent: Double?, notes: String?) {
    viewModelScope.launch {
      val nowMs = System.currentTimeMillis()
      val dateKey = _selectedDateKey.value
      repository.addWeightLog(
        userId = currentUserId,
        dateKey = dateKey,
        weightKg = weightKg,
        bodyFatPercent = bodyFatPercent,
        notes = notes,
        sourceLabel = "Manual Log",
        recordedAtEpochMs = nowMs,
      ).onSuccess {
        val wroteToHc = syncService.writeWeightToHealthConnect(weightKg, nowMs).getOrDefault(false)
        val suffix = if (wroteToHc) " & synced to Health Connect" else ""
        _snackbarEvents.tryEmit("Recorded ${"%.1f".format(weightKg)} kg$suffix")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to record body weight.")
      }
    }
  }

  fun deleteWeightLog(logId: String) {
    viewModelScope.launch {
      repository.deleteWeightLog(currentUserId, logId)
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to delete weight entry.")
        }
    }
  }

  fun saveGoals(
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
  ) {
    viewModelScope.launch {
      repository.updateUserGoals(
        userId = currentUserId,
        displayName = displayName,
        calorieTarget = calorieTarget,
        proteinTargetG = proteinTargetG,
        carbsTargetG = carbsTargetG,
        fatTargetG = fatTargetG,
        stepsTarget = stepsTarget,
        activeCaloriesTarget = activeCaloriesTarget,
        activeMinutesTarget = activeMinutesTarget,
        waterTargetMl = waterTargetMl,
        targetWeightKg = targetWeightKg,
        goalFocus = goalFocus,
      ).onSuccess {
        _snackbarEvents.tryEmit("Fitness & nutrition goals updated")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save goals.")
      }
    }
  }

  // --- Error Reporter & Diagnostics ---

  fun clearDiagnosticEvents() {
    AppErrorReporter.clear()
    _snackbarEvents.tryEmit("Diagnostic buffer cleared")
  }

  fun submitErrorReport(
    category: ErrorReportCategory,
    title: String,
    description: String,
    includeDiagnostics: Boolean,
  ) {
    viewModelScope.launch {
      repository.submitErrorReport(
        userId = currentUserId,
        category = category,
        title = title,
        description = description,
        includeDiagnostics = includeDiagnostics,
      ).onSuccess {
        _snackbarEvents.tryEmit("Error report saved. Thank you for helping improve VitalPulse!")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to submit error report.")
      }
    }
  }

  fun deleteErrorReport(reportId: String) {
    viewModelScope.launch {
      repository.deleteErrorReport(currentUserId, reportId)
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to delete report.")
        }
    }
  }

  // --- Google AI Coach & Healthy Recipe Generator ---

  fun sendCoachMessage(rawMessage: String) {
    val cleanMessage = rawMessage.trim()
    if (cleanMessage.isEmpty() || _isCoachLoading.value) return

    val historyBeforeUser = _coachMessages.value.filter { it.id != "welcome" }
    val userBubble = CoachChatMessage(
      id = UUID.randomUUID().toString(),
      fromUser = true,
      text = cleanMessage,
    )
    _coachMessages.update { it + userBubble }
    _coachError.value = null
    _coachStreamingText.value = ""
    _isCoachLoading.value = true

    val contextSummary = buildWellnessContextSummary()

    viewModelScope.launch {
      val result = aiService.streamCoachReply(
        history = historyBeforeUser,
        userMessage = cleanMessage,
        wellnessContext = contextSummary,
        onPartialText = { partial -> _coachStreamingText.value = partial },
      )
      result.onSuccess { reply ->
        _coachMessages.update { current ->
          current + CoachChatMessage(
            id = UUID.randomUUID().toString(),
            fromUser = false,
            text = reply,
          )
        }
      }.onFailure { err ->
        _coachError.value = err.localizedMessage ?: "Unable to reach VitalPulse AI Coach right now."
      }
      _coachStreamingText.value = null
      _isCoachLoading.value = false
    }
  }

  fun dismissCoachError() {
    _coachError.value = null
  }

  fun generateHealthyRecipe(
    mealType: MealType,
    dietaryPreferences: String,
    ingredientsOnHand: String,
  ) {
    if (_recipeState.value is RecipeGenerationState.Loading) return
    _recipeState.value = RecipeGenerationState.Loading
    val contextSummary = buildWellnessContextSummary()

    viewModelScope.launch {
      val result = aiService.generateHealthyRecipe(
        mealType = mealType,
        dietaryPreferences = dietaryPreferences,
        ingredientsOnHand = ingredientsOnHand,
        wellnessContext = contextSummary,
      )
      _recipeState.value = result.fold(
        onSuccess = { RecipeGenerationState.Success(it) },
        onFailure = { err ->
          RecipeGenerationState.Error(err.localizedMessage ?: "Unable to generate recipe right now.")
        },
      )
    }
  }

  fun logGeneratedRecipe(recipe: GeneratedRecipe) {
    addFoodLog(
      name = recipe.recipeName,
      mealType = recipe.mealType,
      calories = recipe.caloriesPerServing,
      proteinG = recipe.proteinG,
      carbsG = recipe.carbsG,
      fatG = recipe.fatG,
      servingLabel = "1 of ${recipe.servings} serving(s) (${recipe.prepTimeMinutes}m)",
      notes = recipe.summary.take(200),
    )
  }

  private fun buildWellnessContextSummary(): String {
    val goals = (goalsState.value as? UiState.Success)?.data ?: UserGoals()
    val foods = (foodLogsState.value as? UiState.Success)?.data ?: emptyList()
    val activity = (dailyActivityState.value as? UiState.Success)?.data ?: DailyActivitySummary()
    val latestHr = (heartRateLogsState.value as? UiState.Success)?.data?.firstOrNull()
    val latestWeight = (weightLogsState.value as? UiState.Success)?.data?.firstOrNull()

    val eatenCal = foods.sumOf { it.calories }
    val protein = foods.sumOf { it.proteinG }
    val carbs = foods.sumOf { it.carbsG }
    val fat = foods.sumOf { it.fatG }
    val hrPart = latestHr?.let { "${it.bpm} bpm (${it.contextEnum().label})" } ?: "none logged"
    val weightPart = latestWeight?.let { "${"%.1f".format(it.weightKg)} kg" } ?: "none logged"
    val targetWeightPart = goals.targetWeightKg?.let { "${"%.1f".format(it)} kg" } ?: "not set"

    return """
      Date: ${_selectedDateKey.value}, Goal Focus: ${goals.focusEnum().label}
      Calories: $eatenCal / ${goals.calorieTarget} kcal eaten (Protein ${protein}g/${goals.proteinTargetG}g, Carbs ${carbs}g/${goals.carbsTargetG}g, Fat ${fat}g/${goals.fatTargetG}g)
      Watch Activity: ${activity.steps} / ${goals.stepsTarget} steps, ${activity.activeCaloriesBurned} active kcal burned, ${activity.activeMinutes} active min, water ${activity.waterMl} / ${goals.waterTargetMl} ml
      Vitals: Latest Heart Rate $hrPart, Latest Weight $weightPart (Target Weight: $targetWeightPart)
    """.trimIndent()
  }

  private fun <T> Flow<UiState<T>>.unwrapFirestoreErrors(label: String): Flow<UiState<T>> =
    catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing $label", rootError)
      AppErrorReporter.record(DiagnosticCategory.FIRESTORE, "Stream error observing $label", rootError)
      emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
    }

  private companion object {
    const val TAG = "VitalPulseVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
