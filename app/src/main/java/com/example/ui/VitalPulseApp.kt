package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ai.WellnessAiService
import com.example.auth.signOutUser
import com.example.data.WellnessRepository
import com.example.health.SmartwatchSyncService
import com.example.ui.screens.AddFoodBottomSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CoachScreen
import com.example.ui.screens.ErrorReporterSheet
import com.example.ui.screens.FoodTrackerScreen
import com.example.ui.screens.GoalsPlannerScreen
import com.example.ui.screens.SmartwatchSyncScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.VitalsScreen
import com.example.viewmodel.VitalPulseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_TODAY = "today"
const val ROUTE_FOOD = "food"
const val ROUTE_VITALS = "vitals"
const val ROUTE_COACH = "coach"
const val ROUTE_GOALS = "goals"

private data class NavDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val destinations = listOf(
  NavDestination(ROUTE_TODAY, "Today", Icons.Rounded.Home, Icons.Outlined.Home, "nav_today"),
  NavDestination(ROUTE_FOOD, "Food", Icons.Rounded.Restaurant, Icons.Outlined.Restaurant, "nav_food"),
  NavDestination(ROUTE_VITALS, "Vitals", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder, "nav_vitals"),
  NavDestination(ROUTE_COACH, "Coach", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_coach"),
  NavDestination(ROUTE_GOALS, "Goals", Icons.Rounded.Flag, Icons.Outlined.Flag, "nav_goals"),
)

@Composable
fun VitalPulseApp() {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
  } else {
    val uid = user.uid
    key(uid) {
      AuthenticatedVitalPulseShell(
        currentUserId = uid,
        defaultDisplayName = user.displayName?.takeIf { it.isNotBlank() } ?: "VitalPulse Member",
        userEmail = user.email,
      )
    }
  }
}

@Composable
private fun AuthenticatedVitalPulseShell(
  currentUserId: String,
  defaultDisplayName: String,
  userEmail: String?,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val syncService = remember(context) { SmartwatchSyncService(context) }

  val viewModel: VitalPulseViewModel = viewModel(
    key = currentUserId,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
        VitalPulseViewModel(
          repository = WellnessRepository(db),
          syncService = SmartwatchSyncService(app),
          aiService = WellnessAiService(),
          currentUserId = currentUserId,
          defaultDisplayName = defaultDisplayName,
        )
      }
    },
  )

  val dateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
  val goalsState by viewModel.goalsState.collectAsStateWithLifecycle()
  val foodLogsState by viewModel.foodLogsState.collectAsStateWithLifecycle()
  val activityState by viewModel.dailyActivityState.collectAsStateWithLifecycle()
  val recentActivitiesState by viewModel.recentActivitiesState.collectAsStateWithLifecycle()
  val workoutsState by viewModel.workoutsState.collectAsStateWithLifecycle()
  val heartRateLogsState by viewModel.heartRateLogsState.collectAsStateWithLifecycle()
  val weightLogsState by viewModel.weightLogsState.collectAsStateWithLifecycle()
  val errorReportsState by viewModel.errorReportsState.collectAsStateWithLifecycle()
  val diagnosticEvents by viewModel.diagnosticEvents.collectAsStateWithLifecycle()
  val availability by viewModel.healthConnectAvailability.collectAsStateWithLifecycle()
  val grantedPermissions by viewModel.grantedHealthPermissions.collectAsStateWithLifecycle()
  val connectedSources by viewModel.connectedWatchSources.collectAsStateWithLifecycle()
  val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

  val coachMessages by viewModel.coachMessages.collectAsStateWithLifecycle()
  val coachStreamingText by viewModel.coachStreamingText.collectAsStateWithLifecycle()
  val isCoachLoading by viewModel.isCoachLoading.collectAsStateWithLifecycle()
  val coachError by viewModel.coachError.collectAsStateWithLifecycle()
  val recipeState by viewModel.recipeState.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(viewModel) {
    viewModel.snackbarEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TODAY

  var showAddFoodSheet by remember { mutableStateOf(false) }
  var showErrorReporterSheet by remember { mutableStateOf(false) }
  var vitalsSubTab by remember { mutableIntStateOf(0) } // 0 = Watch Sync, 1 = Heart Rate & Weight

  val navigateToTab: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  if (showAddFoodSheet) {
    AddFoodBottomSheet(
      onDismiss = { showAddFoodSheet = false },
      onAddFood = viewModel::addFoodLog,
    )
  }

  if (showErrorReporterSheet) {
    ErrorReporterSheet(
      diagnosticEvents = diagnosticEvents,
      errorReportsState = errorReportsState,
      onDismiss = { showErrorReporterSheet = false },
      onClearDiagnostics = viewModel::clearDiagnosticEvents,
      onSubmitReport = viewModel::submitErrorReport,
      onDeleteReport = viewModel::deleteErrorReport,
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 840.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useNavigationRail) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surface,
        ) {
          destinations.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationRailItem(
              selected = selected,
              onClick = { navigateToTab(dest.route) },
              icon = {
                Icon(
                  imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                  contentDescription = dest.label,
                )
              },
              label = { Text(dest.label) },
              modifier = Modifier.testTag(dest.testTag),
            )
          }
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
          if (currentRoute == ROUTE_TODAY || currentRoute == ROUTE_FOOD) {
            FloatingActionButton(
              onClick = { showAddFoodSheet = true },
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
              modifier = Modifier.testTag("fab_add_food"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = "Add food entry")
            }
          }
        },
        bottomBar = {
          if (!useNavigationRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              windowInsets = WindowInsets.navigationBars,
            ) {
              destinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTab(dest.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.label,
                    )
                  },
                  label = { Text(dest.label) },
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        NavHost(
          navController = navController,
          startDestination = ROUTE_TODAY,
          modifier = Modifier.padding(innerPadding),
        ) {
          composable(ROUTE_TODAY) {
            TodayScreen(
              dateKey = dateKey,
              goalsState = goalsState,
              foodLogsState = foodLogsState,
              activityState = activityState,
              workoutsState = workoutsState,
              heartRateLogsState = heartRateLogsState,
              weightLogsState = weightLogsState,
              isSyncing = isSyncing,
              onShiftDate = viewModel::shiftDate,
              onSyncWatch = {
                if (grantedPermissions.containsAll(viewModel.requiredHealthPermissions)) {
                  viewModel.syncSmartwatchNow()
                } else {
                  vitalsSubTab = 0
                  navigateToTab(ROUTE_VITALS)
                }
              },
              onAddWater = viewModel::addWater,
              onSetWater = viewModel::setWaterTotal,
              onOpenAddFood = { showAddFoodSheet = true },
              onOpenWatchTab = {
                vitalsSubTab = 0
                navigateToTab(ROUTE_VITALS)
              },
              onOpenVitalsTab = {
                vitalsSubTab = 1
                navigateToTab(ROUTE_VITALS)
              },
              onOpenCoachTab = { navigateToTab(ROUTE_COACH) },
              onOpenFoodTab = { navigateToTab(ROUTE_FOOD) },
            )
          }

          composable(ROUTE_FOOD) {
            FoodTrackerScreen(
              dateKey = dateKey,
              goalsState = goalsState,
              foodLogsState = foodLogsState,
              onShiftDate = viewModel::shiftDate,
              onOpenAddFood = { showAddFoodSheet = true },
              onDeleteFood = viewModel::deleteFoodLog,
            )
          }

          composable(ROUTE_VITALS) {
            Column(modifier = Modifier.fillMaxSize()) {
              SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 20.dp, vertical = 8.dp),
              ) {
                SegmentedButton(
                  selected = vitalsSubTab == 0,
                  onClick = { vitalsSubTab = 0 },
                  shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                  modifier = Modifier.testTag("vitals_segment_watch"),
                ) {
                  Text("Watch Sync")
                }
                SegmentedButton(
                  selected = vitalsSubTab == 1,
                  onClick = { vitalsSubTab = 1 },
                  shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                  modifier = Modifier.testTag("vitals_segment_hr_weight"),
                ) {
                  Text("Heart & Weight")
                }
              }

              if (vitalsSubTab == 0) {
                SmartwatchSyncScreen(
                  dateKey = dateKey,
                  goalsState = goalsState,
                  activityState = activityState,
                  recentActivitiesState = recentActivitiesState,
                  workoutsState = workoutsState,
                  availability = availability,
                  grantedPermissions = grantedPermissions,
                  requiredPermissions = viewModel.requiredHealthPermissions,
                  connectedSources = connectedSources,
                  hasPhoneStepSensor = viewModel.hasPhoneStepSensor,
                  isSyncing = isSyncing,
                  syncService = syncService,
                  onShiftDate = viewModel::shiftDate,
                  onHealthPermissionsResult = viewModel::onHealthPermissionsResult,
                  onSyncWatchNow = { viewModel.syncSmartwatchNow(silent = false) },
                  onSyncPhoneSensor = viewModel::syncFromPhoneStepSensor,
                  onAddManualWorkout = viewModel::addManualWorkout,
                  onDeleteWorkout = viewModel::deleteWorkout,
                  modifier = Modifier.weight(1f),
                )
              } else {
                VitalsScreen(
                  dateKey = dateKey,
                  goalsState = goalsState,
                  activityState = activityState,
                  recentActivitiesState = recentActivitiesState,
                  heartRateLogsState = heartRateLogsState,
                  weightLogsState = weightLogsState,
                  isSyncing = isSyncing,
                  onSyncWatchNow = { viewModel.syncSmartwatchNow(silent = false) },
                  onAddWater = viewModel::addWater,
                  onSetWater = viewModel::setWaterTotal,
                  onLogHeartRate = viewModel::logHeartRate,
                  onDeleteHeartRate = viewModel::deleteHeartRateLog,
                  onLogWeight = viewModel::logWeight,
                  onDeleteWeight = viewModel::deleteWeightLog,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          composable(ROUTE_COACH) {
            CoachScreen(
              messages = coachMessages,
              streamingText = coachStreamingText,
              isCoachLoading = isCoachLoading,
              coachError = coachError,
              recipeState = recipeState,
              onSendCoachMessage = viewModel::sendCoachMessage,
              onDismissCoachError = viewModel::dismissCoachError,
              onGenerateRecipe = viewModel::generateHealthyRecipe,
              onLogRecipe = viewModel::logGeneratedRecipe,
              onOpenErrorReporter = { showErrorReporterSheet = true },
            )
          }

          composable(ROUTE_GOALS) {
            GoalsPlannerScreen(
              goalsState = goalsState,
              userEmail = userEmail,
              diagnosticCount = diagnosticEvents.size,
              onSaveGoals = viewModel::saveGoals,
              onOpenErrorReporter = { showErrorReporterSheet = true },
              onSignOut = {
                signOutUser(
                  credentialManager = credentialManager,
                  scope = scope,
                )
              },
            )
          }
        }
      }
    }
  }
}
