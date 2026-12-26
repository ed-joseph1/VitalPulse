package com.example.viewmodel

import android.graphics.Bitmap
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
import com.example.location.DeviceGeoLocation
import com.example.location.LocationRestaurantService
import com.example.model.CoachChatMessage
import com.example.model.DailyActivitySummary
import com.example.model.DateUtils
import com.example.model.ErrorReportCategory
import com.example.model.ErrorReportEntry
import com.example.model.FoodLogEntry
import com.example.model.FoodSourceType
import com.example.model.GeneratedRecipe
import com.example.model.GeneratedTrainingSession
import com.example.model.GoalFocus
import com.example.model.HeartRateContext
import com.example.model.HeartRateEntry
import com.example.model.MealType
import com.example.model.NearbyRestaurant
import com.example.model.NutritionLookupResult
import com.example.model.SavedRestaurant
import com.example.model.SyncChangeLogEntry
import com.example.model.TrainingEquipment
import com.example.model.TrainingFocus
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.model.WaterUnit
import com.example.model.WeightEntry
import com.example.model.WeightUnit
import com.example.model.WorkoutEntry
import com.example.model.WorkoutType
import com.example.nutrition.BarcodeNutritionService
import com.example.nutrition.NutritionJsonCodec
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

sealed interface TrainingSessionState {
  data object Idle : TrainingSessionState
  data object Loading : TrainingSessionState
  data class Success(val session: GeneratedTrainingSession) : TrainingSessionState
  data class Error(val message: String) : TrainingSessionState
}

sealed interface ExerciseVisualState {
  data object Idle : ExerciseVisualState
  data object Loading : ExerciseVisualState
  data class Success(val bitmap: Bitmap) : ExerciseVisualState
  data class Error(val message: String) : ExerciseVisualState
}

sealed interface BarcodeLookupState {
  data object Idle : BarcodeLookupState
  data class Loading(val rawCode: String) : BarcodeLookupState
  data class Success(val result: NutritionLookupResult) : BarcodeLookupState
  data class Error(val message: String) : BarcodeLookupState
}

@OptIn(ExperimentalCoroutinesApi::class)
class VitalPulseViewModel(
  private val repository: WellnessRepository,
  private val syncService: SmartwatchSyncService,
  private val aiService: WellnessAiService,
  private val barcodeService: BarcodeNutritionService,
  private val locationService: LocationRestaurantService,
  private val currentUserId: String,
  private val defaultDisplayName: String,
) : ViewModel() {

  private var lastKnownTodayKey = DateUtils.todayKey()
  private var lastAutoSyncEpochMs = 0L

  private val _selectedDateKey = MutableStateFlow(lastKnownTodayKey)
  val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

  private val _healthConnectAvailability = MutableStateFlow(syncService.checkAvailability())
  val healthConnectAvailability: StateFlow<HealthConnectAvailability> = _healthConnectAvailability.asStateFlow()

  private val _grantedHealthPermissions = MutableStateFlow<Set<String>>(emptySet())
  val grantedHealthPermissions: StateFlow<Set<String>> = _grantedHealthPermissions.asStateFlow()

  private val _isSyncing = MutableStateFlow(false)
  val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

  private val _connectedWatchSources = MutableStateFlow<List<String>>(emptyList())
  val connectedWatchSources: StateFlow<List<String>> = _connectedWatchSources.asStateFlow()

  private val _originStepCounts = MutableStateFlow<Map<String, Long>>(emptyMap())
  val originStepCounts: StateFlow<Map<String, Long>> = _originStepCounts.asStateFlow()

  private val _routeConsentPending = MutableStateFlow(false)
  val routeConsentPending: StateFlow<Boolean> = _routeConsentPending.asStateFlow()

  private val _currentGeoLocation = MutableStateFlow<DeviceGeoLocation?>(null)
  val currentGeoLocation: StateFlow<DeviceGeoLocation?> = _currentGeoLocation.asStateFlow()

  private val _isLocating = MutableStateFlow(false)
  val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

  private val _nearbyRestaurants = MutableStateFlow<List<NearbyRestaurant>>(emptyList())
  val nearbyRestaurants: StateFlow<List<NearbyRestaurant>> = _nearbyRestaurants.asStateFlow()

  private val _nearbyError = MutableStateFlow<String?>(null)
  val nearbyError: StateFlow<String?> = _nearbyError.asStateFlow()

  private val _isNearbyLoading = MutableStateFlow(false)
  val isNearbyLoading: StateFlow<Boolean> = _isNearbyLoading.asStateFlow()

  private val _nearbyPullProgress = MutableStateFlow<String?>(null)
  val nearbyPullProgress: StateFlow<String?> = _nearbyPullProgress.asStateFlow()

  private val _barcodeLookupState = MutableStateFlow<BarcodeLookupState>(BarcodeLookupState.Idle)
  val barcodeLookupState: StateFlow<BarcodeLookupState> = _barcodeLookupState.asStateFlow()

  private val _isRestaurantLoading = MutableStateFlow(false)
  val isRestaurantLoading: StateFlow<Boolean> = _isRestaurantLoading.asStateFlow()

  private val _restaurantError = MutableStateFlow<String?>(null)
  val restaurantError: StateFlow<String?> = _restaurantError.asStateFlow()

  private val _autoFilledDish = MutableStateFlow<NutritionLookupResult?>(null)
  val autoFilledDish: StateFlow<NutritionLookupResult?> = _autoFilledDish.asStateFlow()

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

  private val _trainingState = MutableStateFlow<TrainingSessionState>(TrainingSessionState.Idle)
  val trainingState: StateFlow<TrainingSessionState> = _trainingState.asStateFlow()

  private val _exerciseVisuals = MutableStateFlow<Map<Int, ExerciseVisualState>>(emptyMap())
  val exerciseVisuals: StateFlow<Map<Int, ExerciseVisualState>> = _exerciseVisuals.asStateFlow()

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

  val restaurantsState: StateFlow<UiState<List<SavedRestaurant>>> =
    repository.observeRestaurants(currentUserId)
      .map<List<SavedRestaurant>, UiState<List<SavedRestaurant>>> { UiState.Success(it) }
      .unwrapFirestoreErrors("restaurants")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val syncLogsState: StateFlow<UiState<List<SyncChangeLogEntry>>> =
    repository.observeSyncLogs(currentUserId)
      .map<List<SyncChangeLogEntry>, UiState<List<SyncChangeLogEntry>>> { UiState.Success(it) }
      .unwrapFirestoreErrors("sync change logs")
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

  fun onAppResumed() {
    val currentToday = DateUtils.todayKey()
    if (currentToday != lastKnownTodayKey) {
      if (_selectedDateKey.value == lastKnownTodayKey) {
        _selectedDateKey.value = currentToday
      }
      lastKnownTodayKey = currentToday
      lastAutoSyncEpochMs = 0L
    }
    val now = System.currentTimeMillis()
    val shouldAutoSync = now - lastAutoSyncEpochMs >= AUTO_SYNC_THROTTLE_MS
    refreshHealthConnectStatus(autoSyncIfGranted = shouldAutoSync)
  }

  fun selectDate(dateKey: String) {
    _selectedDateKey.value = dateKey
    if (syncService.hasAnyReadPermission(_grantedHealthPermissions.value)) {
      syncSmartwatchNow(silent = true)
    }
  }

  fun shiftDate(deltaDays: Long) {
    val candidate = DateUtils.shiftDateKey(_selectedDateKey.value, deltaDays)
    val today = DateUtils.todayKey()
    if (candidate <= today) {
      _selectedDateKey.value = candidate
      if (syncService.hasAnyReadPermission(_grantedHealthPermissions.value)) {
        syncSmartwatchNow(silent = true)
      }
    }
  }

  fun refreshHealthConnectStatus(autoSyncIfGranted: Boolean = false) {
    viewModelScope.launch {
      val availability = syncService.checkAvailability()
      _healthConnectAvailability.value = availability
      if (availability == HealthConnectAvailability.AVAILABLE) {
        val granted = syncService.getGrantedPermissions()
        _grantedHealthPermissions.value = granted
        if (autoSyncIfGranted && syncService.hasAnyReadPermission(granted)) {
          syncSmartwatchNow(silent = true)
        }
      } else {
        _grantedHealthPermissions.value = emptySet()
      }
    }
  }

  fun onHealthPermissionsResult(granted: Set<String>) {
    _grantedHealthPermissions.value = granted
    if (syncService.hasStepsReadPermission(granted) || syncService.hasAnyReadPermission(granted)) {
      syncSmartwatchNow(silent = false)
    } else {
      _snackbarEvents.tryEmit("Grant Health Connect permissions to sync your Google Health & smartwatch steps.")
    }
  }

  fun syncSmartwatchNow(silent: Boolean = false) {
    if (_isSyncing.value) return
    viewModelScope.launch {
      _isSyncing.value = true
      lastAutoSyncEpochMs = System.currentTimeMillis()
      val dateKey = _selectedDateKey.value
      val syncResult = syncService.syncDailyActivityFromWatch(dateKey)
      syncResult
        .onSuccess { snapshot ->
          _connectedWatchSources.value = snapshot.connectedSources
          _originStepCounts.value = snapshot.originStepCounts
          _routeConsentPending.value = snapshot.routeConsentPending
          val unit = (goalsState.value as? UiState.Success)?.data?.waterUnitEnum() ?: WaterUnit.OZ
          repository.saveSyncedActivitySnapshot(
            userId = currentUserId,
            snapshot = snapshot,
            alwaysLogChangeResult = !silent,
            waterUnit = unit,
          ).onSuccess { logEntry ->
            if (!silent) {
              val msg = if (logEntry != null) {
                "Synced · ${logEntry.summaryText}"
              } else {
                "Synced with Health Connect: ${snapshot.steps} steps, ${snapshot.activeCaloriesBurned} kcal."
              }
              _snackbarEvents.tryEmit(msg)
            }
          }.onFailure { err ->
            _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save synced activity data.")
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

  fun deleteSyncLog(logId: String) {
    viewModelScope.launch {
      repository.deleteSyncLog(currentUserId, logId)
    }
  }

  fun fetchCurrentGpsLocation() {
    if (_isLocating.value) return
    _isLocating.value = true
    viewModelScope.launch {
      locationService.getCurrentLocation()
        .onSuccess { loc ->
          _currentGeoLocation.value = loc
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Unable to access GPS location.")
        }
      _isLocating.value = false
    }
  }

  fun findNearbyRestaurantsFromGps() {
    if (_isNearbyLoading.value) return
    _isNearbyLoading.value = true
    _nearbyError.value = null
    viewModelScope.launch {
      val locResult = locationService.getCurrentLocation()
      val loc = locResult.getOrNull()
      if (loc == null) {
        _nearbyError.value = locResult.exceptionOrNull()?.localizedMessage ?: "Unable to determine GPS location."
        _isNearbyLoading.value = false
        return@launch
      }
      _currentGeoLocation.value = loc
      locationService.fetchNearbyRestaurants(loc)
        .onSuccess { places ->
          _nearbyRestaurants.value = places
          if (places.isEmpty()) {
            _nearbyError.value = "No restaurants found within 1.5 km."
          } else {
            _snackbarEvents.tryEmit("Found ${places.size} restaurants near you via GPS.")
          }
        }
        .onFailure { err ->
          _nearbyError.value = err.localizedMessage ?: "Could not load nearby restaurants."
        }
      _isNearbyLoading.value = false
    }
  }

  fun saveNearbyRestaurantAndPullFoods(nearby: NearbyRestaurant) {
    if (_isRestaurantLoading.value) return
    val existingNames = (restaurantsState.value as? UiState.Success)?.data
      ?.map { it.name.lowercase() }
      ?.toSet()
      .orEmpty()
    if (existingNames.contains(nearby.name.lowercase())) {
      _snackbarEvents.tryEmit("${nearby.name} is already saved in your database.")
      return
    }
    addRestaurant(nearby.name, nearby.cuisine, null)
  }

  fun pullTopNearbyRestaurantsToDatabase(maxCount: Int = 5) {
    if (_isRestaurantLoading.value) return
    val existingNames = (restaurantsState.value as? UiState.Success)?.data
      ?.map { it.name.lowercase() }
      ?.toSet()
      .orEmpty()
    val toPull = _nearbyRestaurants.value
      .filterNot { existingNames.contains(it.name.lowercase()) }
      .take(maxCount)
    if (toPull.isEmpty()) {
      _snackbarEvents.tryEmit("All nearby restaurants are already saved.")
      return
    }

    _isRestaurantLoading.value = true
    viewModelScope.launch {
      var savedCount = 0
      val contextSummary = buildWellnessContextSummary()
      for ((index, spot) in toPull.withIndex()) {
        _nearbyPullProgress.value = "Saving ${index + 1}/${toPull.size}: ${spot.name}…"
        val menuResult = aiService.generateRestaurantMenuItems(
          restaurantName = spot.name,
          cuisine = spot.cuisine,
          wellnessContext = contextSummary,
        )
        val cacheJson = menuResult.getOrNull()?.let { NutritionJsonCodec.encodeList(it) }
        val saveRes = repository.addRestaurant(
          userId = currentUserId,
          name = spot.name,
          cuisine = spot.cuisine,
          favoriteOrder = spot.address?.let { "Near $it" },
          menuCacheJson = cacheJson,
        )
        if (saveRes.isSuccess) savedCount++
      }
      _nearbyPullProgress.value = null
      _isRestaurantLoading.value = false
      _snackbarEvents.tryEmit("Saved $savedCount nearby restaurant(s) & foods to your database.")
    }
  }

  fun syncFromPhoneStepSensor() {
    if (_isSyncing.value) return
    viewModelScope.launch {
      _isSyncing.value = true
      val dateKey = _selectedDateKey.value
      if (syncService.hasStepsReadPermission(_grantedHealthPermissions.value)) {
        // When Health Connect step access is granted, keep Health Connect as the authoritative source
        // so phone sensor offsets can never drift away from Google Health.
        syncService.syncDailyActivityFromWatch(dateKey)
          .onSuccess { snapshot ->
            _connectedWatchSources.value = snapshot.connectedSources
            _originStepCounts.value = snapshot.originStepCounts
            _routeConsentPending.value = snapshot.routeConsentPending
            repository.saveSyncedActivitySnapshot(currentUserId, snapshot, alwaysLogChangeResult = true)
            _snackbarEvents.tryEmit("Synced ${snapshot.steps} steps directly from Health Connect.")
          }
          .onFailure { err ->
            _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not sync Health Connect steps.")
          }
        _isSyncing.value = false
        return@launch
      }

      syncService.readOnDeviceStepSensorOnce(dateKey)
        .onSuccess { steps ->
          repository.saveSensorStepCount(currentUserId, dateKey, steps)
            .onSuccess {
              _snackbarEvents.tryEmit("Synced $steps steps today from phone step sensor.")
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
    val unit = (goalsState.value as? UiState.Success)?.data?.waterUnitEnum() ?: WaterUnit.OZ
    val currentWater = (dailyActivityState.value as? UiState.Success)?.data?.waterMl ?: 0L
    val nextWater = (currentWater + deltaMl).coerceIn(0L, 20_000L)
    viewModelScope.launch {
      repository.updateWaterIntake(currentUserId, _selectedDateKey.value, nextWater)
        .onSuccess {
          if (deltaMl > 0L) {
            val wroteHc = syncService.writeHydrationToHealthConnect(deltaMl, System.currentTimeMillis()).getOrDefault(false)
            val suffix = if (wroteHc) " & synced to Health Connect" else ""
            _snackbarEvents.tryEmit(
              "Added +${unit.formatValue(deltaMl)} water (${unit.formatValue(nextWater)} today)$suffix"
            )
          } else {
            _snackbarEvents.tryEmit("Updated water intake to ${unit.formatValue(nextWater)}")
          }
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update hydration.")
        }
    }
  }

  fun setWaterTotal(newTotalMl: Long) {
    val unit = (goalsState.value as? UiState.Success)?.data?.waterUnitEnum() ?: WaterUnit.OZ
    val currentWater = (dailyActivityState.value as? UiState.Success)?.data?.waterMl ?: 0L
    val bounded = newTotalMl.coerceIn(0L, 20_000L)
    val delta = bounded - currentWater
    viewModelScope.launch {
      repository.updateWaterIntake(currentUserId, _selectedDateKey.value, bounded)
        .onSuccess {
          if (delta > 0L) {
            syncService.writeHydrationToHealthConnect(delta, System.currentTimeMillis())
          }
          _snackbarEvents.tryEmit("Hydration updated to ${unit.formatValue(bounded)}")
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update hydration.")
        }
    }
  }

  fun updateWaterUnit(waterUnit: WaterUnit) {
    viewModelScope.launch {
      repository.updateWaterUnit(currentUserId, defaultDisplayName, waterUnit)
        .onSuccess {
          _snackbarEvents.tryEmit("Water unit updated to ${waterUnit.label}")
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update water unit.")
        }
    }
  }

  fun updateWeightUnit(weightUnit: WeightUnit) {
    viewModelScope.launch {
      repository.updateWeightUnit(currentUserId, defaultDisplayName, weightUnit)
        .onSuccess {
          _snackbarEvents.tryEmit("Weight unit updated to ${weightUnit.label}")
        }
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update weight unit.")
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
    sugarsG: Long? = null,
    addedSugarsG: Long? = null,
    saturatedFatG: Long? = null,
    transFatG: Long? = null,
    fiberG: Long? = null,
    sodiumMg: Long? = null,
    cholesterolMg: Long? = null,
    brand: String? = null,
    restaurantName: String? = null,
    barcode: String? = null,
    sourceType: FoodSourceType = FoodSourceType.MANUAL,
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
        sugarsG = sugarsG,
        addedSugarsG = addedSugarsG,
        saturatedFatG = saturatedFatG,
        transFatG = transFatG,
        fiberG = fiberG,
        sodiumMg = sodiumMg,
        cholesterolMg = cholesterolMg,
        brand = brand,
        restaurantName = restaurantName,
        barcode = barcode,
        sourceType = sourceType,
      ).onSuccess {
        _snackbarEvents.tryEmit("Logged $name ($calories kcal)")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to log food.")
      }
    }
  }

  fun logNutritionLookup(item: NutritionLookupResult, mealType: MealType) {
    addFoodLog(
      name = item.name,
      mealType = mealType,
      calories = item.calories,
      proteinG = item.proteinG,
      carbsG = item.carbsG,
      fatG = item.fatG,
      servingLabel = item.servingLabel,
      notes = item.ingredientsSummary?.take(200),
      sugarsG = item.sugarsG,
      addedSugarsG = item.addedSugarsG,
      saturatedFatG = item.saturatedFatG,
      transFatG = item.transFatG,
      fiberG = item.fiberG,
      sodiumMg = item.sodiumMg,
      cholesterolMg = item.cholesterolMg,
      brand = item.brand,
      restaurantName = item.restaurantName,
      barcode = item.barcode,
      sourceType = item.sourceType,
    )
  }

  fun logMultipleNutritionLookups(
    itemsWithQuantity: List<Pair<NutritionLookupResult, Int>>,
    mealType: MealType,
  ) {
    val valid = itemsWithQuantity.filter { it.second > 0 }
    if (valid.isEmpty()) return
    val dateKey = _selectedDateKey.value
    viewModelScope.launch {
      var loggedCount = 0
      var totalCalories = 0L
      var lastError: String? = null
      valid.forEach { (item, rawQty) ->
        val qty = rawQty.coerceIn(1, 20)
        val scaledServing = if (qty == 1) item.servingLabel else "${qty}x ${item.servingLabel}".take(60)
        val calories = (item.calories * qty).coerceIn(0L, 10_000L)
        repository.addFoodLog(
          userId = currentUserId,
          dateKey = dateKey,
          name = item.name,
          mealType = mealType,
          calories = calories,
          proteinG = (item.proteinG * qty).coerceIn(0L, 1_000L),
          carbsG = (item.carbsG * qty).coerceIn(0L, 1_000L),
          fatG = (item.fatG * qty).coerceIn(0L, 1_000L),
          servingLabel = scaledServing,
          notes = item.ingredientsSummary?.take(200),
          sugarsG = item.sugarsG?.let { (it * qty).coerceIn(0L, 1_000L) },
          addedSugarsG = item.addedSugarsG?.let { (it * qty).coerceIn(0L, 1_000L) },
          saturatedFatG = item.saturatedFatG?.let { (it * qty).coerceIn(0L, 500L) },
          transFatG = item.transFatG?.let { (it * qty).coerceIn(0L, 200L) },
          fiberG = item.fiberG?.let { (it * qty).coerceIn(0L, 500L) },
          sodiumMg = item.sodiumMg?.let { (it * qty).coerceIn(0L, 20_000L) },
          cholesterolMg = item.cholesterolMg?.let { (it * qty).coerceIn(0L, 5_000L) },
          brand = item.brand,
          restaurantName = item.restaurantName,
          barcode = item.barcode,
          sourceType = item.sourceType,
        ).onSuccess {
          loggedCount++
          totalCalories += calories
        }.onFailure { err ->
          lastError = err.localizedMessage
        }
      }
      if (loggedCount > 0) {
        val origin = valid.first().first.restaurantName
        val suffix = if (!origin.isNullOrBlank()) " from $origin" else ""
        val label = if (loggedCount == 1) valid.first().first.name else "$loggedCount items$suffix"
        _snackbarEvents.tryEmit("Logged $label ($totalCalories kcal)")
      } else {
        _snackbarEvents.tryEmit(lastError ?: "Failed to log selected items.")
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

  // --- Barcode / QR Code Nutrition Lookup ---

  fun lookupScannedCode(rawValue: String, isQrCode: Boolean) {
    if (_barcodeLookupState.value is BarcodeLookupState.Loading) return
    _barcodeLookupState.value = BarcodeLookupState.Loading(rawValue)
    viewModelScope.launch {
      val result = barcodeService.lookupScannedCode(rawValue, isQrCode)
      _barcodeLookupState.value = result.fold(
        onSuccess = { BarcodeLookupState.Success(it) },
        onFailure = { err ->
          BarcodeLookupState.Error(err.localizedMessage ?: "Unable to retrieve product nutrition.")
        },
      )
    }
  }

  fun resetBarcodeLookup() {
    _barcodeLookupState.value = BarcodeLookupState.Idle
  }

  // --- Saved Restaurants & Auto-Fill ---

  private fun safeEncodeMenuCache(items: List<NutritionLookupResult>): String {
    val capped = mutableListOf<NutritionLookupResult>()
    items.forEach { candidate ->
      capped.add(candidate)
      val encoded = NutritionJsonCodec.encodeList(capped)
      if (encoded.length > 15_800) {
        capped.removeAt(capped.lastIndex)
        return NutritionJsonCodec.encodeList(capped)
      }
    }
    return NutritionJsonCodec.encodeList(capped)
  }

  fun addRestaurant(
    name: String,
    cuisine: String,
    favoriteOrder: String?,
    onSaved: ((String) -> Unit)? = null,
  ) {
    if (_isRestaurantLoading.value) return
    val cleanName = name.trim()
    val cleanCuisine = cuisine.trim().ifBlank { "Restaurant" }
    if (cleanName.isEmpty()) return

    val existing = (restaurantsState.value as? UiState.Success)?.data
      ?.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
    if (existing != null) {
      _snackbarEvents.tryEmit("$cleanName is already in your restaurants.")
      onSaved?.invoke(existing.id)
      return
    }

    _isRestaurantLoading.value = true
    _restaurantError.value = null
    viewModelScope.launch {
      val menuResult = aiService.generateRestaurantMenuItems(
        restaurantName = cleanName,
        cuisine = cleanCuisine,
        wellnessContext = buildWellnessContextSummary(),
      )
      val cacheJson = menuResult.getOrNull()?.let { safeEncodeMenuCache(it) }
      repository.addRestaurant(
        userId = currentUserId,
        name = cleanName,
        cuisine = cleanCuisine,
        favoriteOrder = favoriteOrder,
        menuCacheJson = cacheJson,
      ).onSuccess { newId ->
        val msg = if (menuResult.isSuccess) {
          "Added $cleanName with auto-filled menu items!"
        } else {
          "Added $cleanName. Tap it to generate or add menu items."
        }
        _snackbarEvents.tryEmit(msg)
        onSaved?.invoke(newId)
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save restaurant.")
      }
      _isRestaurantLoading.value = false
    }
  }

  fun refreshRestaurantMenu(restaurant: SavedRestaurant) {
    if (_isRestaurantLoading.value) return
    _isRestaurantLoading.value = true
    _restaurantError.value = null
    viewModelScope.launch {
      aiService.generateRestaurantMenuItems(
        restaurantName = restaurant.name,
        cuisine = restaurant.cuisine,
        wellnessContext = buildWellnessContextSummary(),
      ).onSuccess { items ->
        val encoded = safeEncodeMenuCache(items)
        repository.updateRestaurantMenuCache(
          userId = currentUserId,
          restaurantId = restaurant.id,
          menuCacheJson = encoded,
        )
        _snackbarEvents.tryEmit("Updated ${restaurant.name} menu (${items.size} items)")
      }.onFailure { err ->
        _restaurantError.value = err.localizedMessage ?: "Unable to refresh menu right now."
      }
      _isRestaurantLoading.value = false
    }
  }

  fun loadMoreMenuItems(restaurant: SavedRestaurant) {
    if (_isRestaurantLoading.value) return
    val existing = NutritionJsonCodec.decodeList(restaurant.menuCacheJson)
    _isRestaurantLoading.value = true
    _restaurantError.value = null
    viewModelScope.launch {
      aiService.generateRestaurantMenuItems(
        restaurantName = restaurant.name,
        cuisine = restaurant.cuisine,
        wellnessContext = buildWellnessContextSummary(),
        excludeNames = existing.map { it.name },
      ).onSuccess { newItems ->
        val existingNames = existing.map { it.name.lowercase() }.toSet()
        val merged = existing + newItems.filterNot { existingNames.contains(it.name.lowercase()) }
        val encoded = safeEncodeMenuCache(merged)
        repository.updateRestaurantMenuCache(
          userId = currentUserId,
          restaurantId = restaurant.id,
          menuCacheJson = encoded,
        )
        val addedCount = NutritionJsonCodec.decodeList(encoded).size - existing.size
        _snackbarEvents.tryEmit(
          if (addedCount > 0) "Added $addedCount more items to ${restaurant.name} menu"
          else "${restaurant.name} menu cache is full"
        )
      }.onFailure { err ->
        _restaurantError.value = err.localizedMessage ?: "Unable to load more menu items."
      }
      _isRestaurantLoading.value = false
    }
  }

  fun saveDishToRestaurantMenu(restaurant: SavedRestaurant, item: NutritionLookupResult) {
    val existing = NutritionJsonCodec.decodeList(restaurant.menuCacheJson)
    val tagged = item.copy(
      restaurantName = restaurant.name,
      sourceType = FoodSourceType.RESTAURANT,
    )
    if (existing.any { it.name.equals(tagged.name, ignoreCase = true) }) {
      _snackbarEvents.tryEmit("${tagged.name} is already on ${restaurant.name}'s menu.")
      return
    }
    val updated = listOf(tagged) + existing
    val encoded = safeEncodeMenuCache(updated)
    viewModelScope.launch {
      repository.updateRestaurantMenuCache(
        userId = currentUserId,
        restaurantId = restaurant.id,
        menuCacheJson = encoded,
      ).onSuccess {
        _snackbarEvents.tryEmit("Saved ${tagged.name} to ${restaurant.name} menu")
      }.onFailure { err ->
        _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save item to menu.")
      }
    }
  }

  fun autoFillRestaurantDish(restaurant: SavedRestaurant, dishDescription: String) {
    if (_isRestaurantLoading.value || dishDescription.isBlank()) return
    _isRestaurantLoading.value = true
    _restaurantError.value = null
    viewModelScope.launch {
      aiService.autoFillRestaurantDish(
        restaurantName = restaurant.name,
        dishDescription = dishDescription,
        wellnessContext = buildWellnessContextSummary(),
      ).onSuccess { item ->
        _autoFilledDish.value = item
      }.onFailure { err ->
        _restaurantError.value = err.localizedMessage ?: "Could not auto-fill dish nutrition."
      }
      _isRestaurantLoading.value = false
    }
  }

  fun clearAutoFilledDish() {
    _autoFilledDish.value = null
    _restaurantError.value = null
  }

  fun deleteRestaurant(restaurantId: String) {
    viewModelScope.launch {
      repository.deleteRestaurant(currentUserId, restaurantId)
        .onFailure { err ->
          _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to remove restaurant.")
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
        val wroteWeight = syncService.writeWeightToHealthConnect(weightKg, nowMs).getOrDefault(false)
        val wroteBf = if (bodyFatPercent != null) {
          syncService.writeBodyFatToHealthConnect(bodyFatPercent, nowMs).getOrDefault(false)
        } else {
          false
        }
        val suffix = when {
          wroteWeight && wroteBf -> " & body fat synced to Health Connect"
          wroteWeight -> " & synced to Health Connect"
          wroteBf -> " (body fat synced to Health Connect)"
          else -> ""
        }
        val weightUnit = (goalsState.value as? UiState.Success)?.data?.weightUnitEnum() ?: WeightUnit.LB
        _snackbarEvents.tryEmit("Recorded ${weightUnit.formatValue(weightKg)}$suffix")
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
    waterUnit: WaterUnit,
    weightUnit: WeightUnit,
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
        waterUnit = waterUnit,
        weightUnit = weightUnit,
        targetWeightKg = targetWeightKg,
        goalFocus = goalFocus,
      ).onSuccess {
        _snackbarEvents.tryEmit("Fitness, nutrition & unit settings updated")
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

  fun generateTrainingSession(
    focus: TrainingFocus,
    durationMinutes: Long,
    equipment: TrainingEquipment,
    customGoal: String,
  ) {
    if (_trainingState.value is TrainingSessionState.Loading) return
    _trainingState.value = TrainingSessionState.Loading
    _exerciseVisuals.value = emptyMap()
    val contextSummary = buildWellnessContextSummary()

    viewModelScope.launch {
      val result = aiService.generateTrainingSession(
        focus = focus,
        durationMinutes = durationMinutes,
        equipment = equipment,
        customGoal = customGoal,
        wellnessContext = contextSummary,
      )
      _trainingState.value = result.fold(
        onSuccess = { TrainingSessionState.Success(it) },
        onFailure = { err ->
          TrainingSessionState.Error(err.localizedMessage ?: "Unable to build training session right now.")
        },
      )
    }
  }

  fun generateExerciseVisual(exerciseIndex: Int) {
    val session = (_trainingState.value as? TrainingSessionState.Success)?.session ?: return
    val exercise = session.exercises.firstOrNull { it.index == exerciseIndex } ?: return
    if (_exerciseVisuals.value[exerciseIndex] is ExerciseVisualState.Loading) return

    _exerciseVisuals.update { it + (exerciseIndex to ExerciseVisualState.Loading) }
    viewModelScope.launch {
      val result = aiService.generateExerciseVisualFrame(
        exerciseName = exercise.name,
        targetMuscles = exercise.targetMuscles,
        visualPrompt = exercise.visualPrompt,
      )
      val nextState = result.fold(
        onSuccess = { ExerciseVisualState.Success(it) },
        onFailure = { err ->
          ExerciseVisualState.Error(err.localizedMessage ?: "Could not generate exercise visual.")
        },
      )
      _exerciseVisuals.update { it + (exerciseIndex to nextState) }
    }
  }

  fun logTrainingSession(session: GeneratedTrainingSession) {
    addManualWorkout(
      title = session.title.take(100),
      activityType = session.focus.workoutType,
      durationMinutes = session.totalDurationMinutes.coerceIn(1L, 1_440L),
      caloriesBurned = session.estimatedCalories.coerceIn(0L, 10_000L),
      avgHeartRateBpm = 0L,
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
    val waterUnit = goals.waterUnitEnum()
    val weightUnit = goals.weightUnitEnum()
    val weightPart = latestWeight?.let { weightUnit.formatValue(it.weightKg) } ?: "none logged"
    val targetWeightPart = goals.targetWeightKg?.let { weightUnit.formatValue(it) } ?: "not set"

    return """
      Date: ${_selectedDateKey.value}, Goal Focus: ${goals.focusEnum().label}
      Calories: $eatenCal / ${goals.calorieTarget} kcal eaten (Protein ${protein}g/${goals.proteinTargetG}g, Carbs ${carbs}g/${goals.carbsTargetG}g, Fat ${fat}g/${goals.fatTargetG}g)
      Watch Activity: ${activity.steps} / ${goals.stepsTarget} steps, ${activity.activeCaloriesBurned} active kcal burned, ${activity.activeMinutes} active min, water ${waterUnit.formatValue(activity.waterMl, false)} / ${waterUnit.formatValue(goals.waterTargetMl)}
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
    const val AUTO_SYNC_THROTTLE_MS = 4000L
  }
}
