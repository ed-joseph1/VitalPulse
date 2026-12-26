package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FoodLogEntry
import com.example.model.FoodPresetsCatalog
import com.example.model.FoodSourceType
import com.example.model.MealType
import com.example.model.NearbyRestaurant
import com.example.model.NutritionLookupResult
import com.example.model.SavedRestaurant
import com.example.model.UiState
import com.example.model.UserGoals
import com.example.ui.components.DateSwitcherBar

@Composable
fun FoodTrackerScreen(
  dateKey: String,
  goalsState: UiState<UserGoals>,
  foodLogsState: UiState<List<FoodLogEntry>>,
  restaurantsState: UiState<List<SavedRestaurant>>,
  isRestaurantLoading: Boolean,
  nearbyRestaurants: List<NearbyRestaurant>,
  isNearbyLoading: Boolean,
  nearbyError: String?,
  nearbyPullProgress: String?,
  onShiftDate: (Long) -> Unit,
  onOpenAddFood: () -> Unit,
  onOpenRestaurantPicker: () -> Unit,
  onOpenScanner: () -> Unit,
  onDeleteFood: (String) -> Unit,
  onOpenAddRestaurant: () -> Unit,
  onQuickAddRestaurant: (name: String, cuisine: String) -> Unit,
  onFindNearbyFromGps: () -> Unit,
  onSaveNearbyRestaurant: (NearbyRestaurant) -> Unit,
  onPullTopNearby: () -> Unit,
  onSelectRestaurant: (SavedRestaurant) -> Unit,
  onDeleteRestaurant: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val goals = (goalsState as? UiState.Success)?.data ?: UserGoals()
  var selectedMealFilter by remember { mutableStateOf<MealType?>(null) }
  var foodSubTab by remember { mutableIntStateOf(0) } // 0 = Journal, 1 = Restaurants

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 720.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Food & Dining",
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .weight(1f)
              .padding(end = 8.dp),
          )
          Button(
            onClick = onOpenAddFood,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.testTag("food_screen_add_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add", maxLines = 1)
          }
        }
      }

      item {
        Card(
          onClick = onOpenScanner,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("food_screen_scan_button"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.secondary,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.size(44.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.QrCodeScanner,
                  contentDescription = "Scan food QR code or barcode",
                  tint = MaterialTheme.colorScheme.onSecondary,
                  modifier = Modifier.size(24.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Scan Food QR / Barcode",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
                Text(
                  text = "Pull calories, sugars, fats, fiber & sodium instantly",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
              }
            }
          }
        }

      item {
        Card(
          onClick = onOpenRestaurantPicker,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("food_screen_restaurant_menu_button"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primary,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.size(44.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Storefront,
                  contentDescription = "Select restaurant menu",
                  tint = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.size(24.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Choose from Restaurant Menu",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = "Pick a restaurant & check off multiple dishes or drinks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = foodSubTab == 0,
            onClick = { foodSubTab = 0 },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            modifier = Modifier.testTag("food_segment_journal"),
          ) {
            Text("Journal")
          }
          SegmentedButton(
            selected = foodSubTab == 1,
            onClick = { foodSubTab = 1 },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            modifier = Modifier.testTag("food_segment_restaurants"),
          ) {
            Text("Restaurants")
          }
        }
      }

      if (foodSubTab == 1) {
        item {
          RestaurantsListContent(
            restaurantsState = restaurantsState,
            isRestaurantLoading = isRestaurantLoading,
            nearbyRestaurants = nearbyRestaurants,
            isNearbyLoading = isNearbyLoading,
            nearbyError = nearbyError,
            nearbyPullProgress = nearbyPullProgress,
            onOpenAddRestaurant = onOpenAddRestaurant,
            onQuickAddPreset = onQuickAddRestaurant,
            onFindNearbyFromGps = onFindNearbyFromGps,
            onSaveNearbyRestaurant = onSaveNearbyRestaurant,
            onPullTopNearby = onPullTopNearby,
            onSelectRestaurant = onSelectRestaurant,
            onDeleteRestaurant = onDeleteRestaurant,
          )
        }
        item { Spacer(modifier = Modifier.height(120.dp)) }
      } else {
        item {
          DateSwitcherBar(
            dateKey = dateKey,
            onPreviousDay = { onShiftDate(-1) },
            onNextDay = { onShiftDate(1) },
          )
        }

        when (foodLogsState) {
          is UiState.Loading -> {
            item {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator()
              }
            }
          }
          is UiState.Error -> {
            item {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = foodLogsState.message,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          }
          is UiState.Success -> {
            val allItems = foodLogsState.data
            val totalCalories = allItems.sumOf { it.calories }
            val totalP = allItems.sumOf { it.proteinG }
            val totalC = allItems.sumOf { it.carbsG }
            val totalF = allItems.sumOf { it.fatG }
            val totalSugars = allItems.sumOf { it.sugarsG ?: 0L }
            val totalFiber = allItems.sumOf { it.fiberG ?: 0L }
            val totalSatFat = allItems.sumOf { it.saturatedFatG ?: 0L }
            val totalSodium = allItems.sumOf { it.sodiumMg ?: 0L }

            item {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    text = "$totalCalories / ${goals.calorieTarget} kcal consumed",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Text(
                    text = "Protein ${totalP}g · Carbs ${totalC}g · Fat ${totalF}g",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                  )
                  if (totalSugars > 0L || totalSodium > 0L || totalFiber > 0L || totalSatFat > 0L) {
                    Text(
                      text = "Sugars ${totalSugars}g · Sat. Fat ${totalSatFat}g · Fiber ${totalFiber}g · Sodium ${totalSodium} mg",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                  }
                }
              }
            }

          item {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = selectedMealFilter == null,
                onClick = { selectedMealFilter = null },
                label = { Text("All (${allItems.size})") },
              )
              MealType.entries.forEach { mealType ->
                val count = allItems.count { it.mealTypeEnum() == mealType }
                FilterChip(
                  selected = selectedMealFilter == mealType,
                  onClick = {
                    selectedMealFilter = if (selectedMealFilter == mealType) null else mealType
                  },
                  label = { Text("${mealType.label} ($count)") },
                )
              }
            }
          }

          val filtered = if (selectedMealFilter == null) {
            allItems
          } else {
            allItems.filter { it.mealTypeEnum() == selectedMealFilter }
          }

          if (filtered.isEmpty()) {
            item {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.RestaurantMenu,
                    contentDescription = "No meals logged",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(42.dp),
                  )
                  Text("No meals logged yet", style = MaterialTheme.typography.titleMedium)
                  Text(
                    text = "Tap Add Meal to pick from whole foods or log a custom nutrition entry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  FilledTonalButton(onClick = onOpenAddFood) {
                    Text("Log First Meal")
                  }
                }
              }
            }
          } else {
            items(filtered, key = { it.id }) { entry ->
              FoodLogCard(
                entry = entry,
                onDelete = { onDeleteFood(entry.id) },
              )
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(120.dp)) }
      }
    }
  }
}

@Composable
private fun FoodLogCard(
  entry: FoodLogEntry,
  onDelete: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("food_item_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = entry.mealTypeEnum().label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          Text(
            text = entry.servingLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = entry.name,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${entry.calories} kcal · P ${entry.proteinG}g · C ${entry.carbsG}g · F ${entry.fatG}g",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        val microsLine = buildList {
          entry.sugarsG?.let { add("Sugar ${it}g") }
          entry.saturatedFatG?.let { add("Sat Fat ${it}g") }
          entry.fiberG?.let { add("Fiber ${it}g") }
          entry.sodiumMg?.let { add("Sodium ${it}mg") }
        }.joinToString(" · ")
        if (microsLine.isNotEmpty()) {
          Text(
            text = microsLine,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        val originText = buildList {
          entry.restaurantName?.let { add(it) } ?: entry.brand?.let { add(it) }
          if (!entry.sourceType.isNullOrBlank() && entry.sourceEnum() != FoodSourceType.MANUAL) {
            add(entry.sourceEnum().label)
          }
        }.joinToString(" · ")
        if (originText.isNotEmpty()) {
          Text(
            text = originText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
        if (!entry.notes.isNullOrBlank()) {
          Text(
            text = entry.notes,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("delete_food_${entry.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Delete ${entry.name}",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodBottomSheet(
  initialTabIndex: Int = 0,
  restaurantsState: UiState<List<SavedRestaurant>>,
  isRestaurantLoading: Boolean,
  onDismiss: () -> Unit,
  onOpenScanner: () -> Unit,
  onOpenAddRestaurant: () -> Unit,
  onQuickAddAndSelectRestaurant: (name: String, cuisine: String, onSelected: (String) -> Unit) -> Unit,
  onOpenFullRestaurantMenu: (SavedRestaurant) -> Unit,
  onRefreshRestaurantMenu: (SavedRestaurant) -> Unit,
  onLogNutritionItem: (NutritionLookupResult, MealType) -> Unit,
  onLogMultipleNutritionItems: (List<Pair<NutritionLookupResult, Int>>, MealType) -> Unit,
  onAddFood: (
    name: String,
    mealType: MealType,
    calories: Long,
    proteinG: Long,
    carbsG: Long,
    fatG: Long,
    servingLabel: String,
    notes: String?,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var tabIndex by remember(initialTabIndex) { mutableIntStateOf(initialTabIndex.coerceIn(0, 2)) }
  var selectedMeal by remember { mutableStateOf(MealType.LUNCH) }
  var searchQuery by remember { mutableStateOf("") }

  // Custom entry state
  var customName by remember { mutableStateOf("") }
  var customCalories by remember { mutableStateOf("") }
  var customProtein by remember { mutableStateOf("") }
  var customCarbs by remember { mutableStateOf("") }
  var customFat by remember { mutableStateOf("") }
  var customServing by remember { mutableStateOf("1 serving") }
  var customNotes by remember { mutableStateOf("") }
  var validationError by remember { mutableStateOf<String?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Log Food", style = MaterialTheme.typography.headlineSmall)
        FilledTonalButton(
          onClick = {
            onDismiss()
            onOpenScanner()
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("add_food_sheet_scan_button"),
        ) {
          Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Scan QR")
        }
      }

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = tabIndex == 0,
          onClick = { tabIndex = 0 },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
          modifier = Modifier.testTag("add_food_tab_quick"),
        ) {
          Text("Quick", maxLines = 1)
        }
        SegmentedButton(
          selected = tabIndex == 1,
          onClick = { tabIndex = 1 },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
          modifier = Modifier.testTag("add_food_tab_restaurant"),
        ) {
          Text("Restaurant", maxLines = 1)
        }
        SegmentedButton(
          selected = tabIndex == 2,
          onClick = { tabIndex = 2 },
          shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
          modifier = Modifier.testTag("add_food_tab_custom"),
        ) {
          Text("Custom", maxLines = 1)
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MealType.entries.forEach { meal ->
          FilterChip(
            selected = selectedMeal == meal,
            onClick = { selectedMeal = meal },
            label = { Text(meal.label) },
          )
        }
      }

      if (tabIndex == 1) {
        RestaurantOrderTabContent(
          restaurantsState = restaurantsState,
          isRestaurantLoading = isRestaurantLoading,
          selectedMeal = selectedMeal,
          onQuickAddAndSelectRestaurant = onQuickAddAndSelectRestaurant,
          onOpenAddRestaurant = onOpenAddRestaurant,
          onOpenFullMenu = onOpenFullRestaurantMenu,
          onRefreshMenu = onRefreshRestaurantMenu,
          onLogItem = onLogNutritionItem,
          onLogMultipleItems = onLogMultipleNutritionItems,
          onDismissSheet = onDismiss,
        )
      } else if (tabIndex == 0) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search foods (e.g., salmon, yogurt, shake)") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("food_search_input"),
        )

        val matches = remember(searchQuery) {
          val q = searchQuery.trim()
          if (q.isEmpty()) FoodPresetsCatalog.items
          else FoodPresetsCatalog.items.filter { it.name.contains(q, ignoreCase = true) }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(310.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(matches, key = { it.name }) { preset ->
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(preset.name, style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = "${preset.calories} kcal · P ${preset.proteinG}g · C ${preset.carbsG}g · F ${preset.fatG}g · ${preset.servingLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                  onClick = {
                    onAddFood(
                      preset.name,
                      selectedMeal,
                      preset.calories,
                      preset.proteinG,
                      preset.carbsG,
                      preset.fatG,
                      preset.servingLabel,
                      null,
                    )
                    onDismiss()
                  },
                ) {
                  Text("Add")
                }
              }
            }
          }
        }
      } else {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = customName,
            onValueChange = { customName = it; validationError = null },
            label = { Text("Food / Meal Name") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("custom_food_name_input"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = customCalories,
              onValueChange = { customCalories = it.filter { ch -> ch.isDigit() } },
              label = { Text("Calories") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("custom_food_calories_input"),
            )
            OutlinedTextField(
              value = customServing,
              onValueChange = { customServing = it },
              label = { Text("Serving") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = customProtein,
              onValueChange = { customProtein = it.filter { ch -> ch.isDigit() } },
              label = { Text("Protein (g)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = customCarbs,
              onValueChange = { customCarbs = it.filter { ch -> ch.isDigit() } },
              label = { Text("Carbs (g)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = customFat,
              onValueChange = { customFat = it.filter { ch -> ch.isDigit() } },
              label = { Text("Fat (g)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          OutlinedTextField(
            value = customNotes,
            onValueChange = { customNotes = it },
            label = { Text("Notes (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          if (validationError != null) {
            Text(
              text = validationError.orEmpty(),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }

          Button(
            onClick = {
              val cleanName = customName.trim()
              if (cleanName.isEmpty()) {
                validationError = "Please enter a food name."
                return@Button
              }
              val cals = customCalories.toLongOrNull() ?: 0L
              if (cals > 10_000L) {
                validationError = "Calories must be 10,000 kcal or less."
                return@Button
              }
              onAddFood(
                cleanName,
                selectedMeal,
                cals,
                (customProtein.toLongOrNull() ?: 0L).coerceIn(0L, 1000L),
                (customCarbs.toLongOrNull() ?: 0L).coerceIn(0L, 1000L),
                (customFat.toLongOrNull() ?: 0L).coerceIn(0L, 1000L),
                customServing.trim().ifBlank { "1 serving" }.take(60),
                customNotes.trim().takeIf { it.isNotEmpty() },
              )
              onDismiss()
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("save_custom_food_button"),
          ) {
            Text("Save Food Entry")
          }
        }
      }
    }
  }
}
