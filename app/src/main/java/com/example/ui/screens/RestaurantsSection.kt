package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MealType
import com.example.model.NearbyRestaurant
import com.example.model.NutritionLookupResult
import com.example.model.PopularRestaurantsCatalog
import com.example.model.SavedRestaurant
import com.example.model.UiState
import com.example.nutrition.NutritionJsonCodec

@Composable
fun RestaurantsListContent(
  restaurantsState: UiState<List<SavedRestaurant>>,
  isRestaurantLoading: Boolean,
  nearbyRestaurants: List<NearbyRestaurant>,
  isNearbyLoading: Boolean,
  nearbyError: String?,
  nearbyPullProgress: String?,
  onOpenAddRestaurant: () -> Unit,
  onQuickAddPreset: (name: String, cuisine: String) -> Unit,
  onFindNearbyFromGps: () -> Unit,
  onSaveNearbyRestaurant: (NearbyRestaurant) -> Unit,
  onPullTopNearby: () -> Unit,
  onSelectRestaurant: (SavedRestaurant) -> Unit,
  onDeleteRestaurant: (String) -> Unit,
) {
  val locationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
    onResult = { result ->
      val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
        result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      if (granted) onFindNearbyFromGps()
    },
  )

  val savedNamesLower = remember(restaurantsState) {
    (restaurantsState as? UiState.Success)?.data
      ?.map { it.name.lowercase() }
      ?.toSet()
      .orEmpty()
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
      shape = MaterialTheme.shapes.large,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("My Restaurants & Auto-Fill", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Pull nearby spots from GPS or add places manually to save their menus & nutrition into your database.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onOpenAddRestaurant,
            shape = RoundedCornerShape(14.dp),
            enabled = !isRestaurantLoading,
            modifier = Modifier
              .weight(1f)
              .testTag("add_restaurant_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Spot")
          }
          FilledTonalButton(
            onClick = {
              locationLauncher.launch(
                arrayOf(
                  Manifest.permission.ACCESS_FINE_LOCATION,
                  Manifest.permission.ACCESS_COARSE_LOCATION,
                )
              )
            },
            shape = RoundedCornerShape(14.dp),
            enabled = !isNearbyLoading && !isRestaurantLoading,
            modifier = Modifier
              .weight(1f)
              .testTag("find_nearby_restaurants_button"),
          ) {
            if (isNearbyLoading) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("Near Me (GPS)")
          }
        }
      }
    }

    if (!nearbyError.isNullOrBlank()) {
      Text(
        text = nearbyError,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
      )
    }

    if (!nearbyPullProgress.isNullOrBlank()) {
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text(nearbyPullProgress, style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    if (nearbyRestaurants.isNotEmpty()) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("nearby_restaurants_card"),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Nearby from GPS (${nearbyRestaurants.size})", style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(
              onClick = onPullTopNearby,
              enabled = !isRestaurantLoading,
              modifier = Modifier.testTag("pull_all_nearby_button"),
            ) {
              Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Save Top 5")
            }
          }
          nearbyRestaurants.take(10).forEach { spot ->
            val alreadySaved = savedNamesLower.contains(spot.name.lowercase())
            val distLabel = if (spot.distanceMeters >= 1000) {
              "${"%.1f".format(spot.distanceMeters / 1000.0)} km"
            } else {
              "${spot.distanceMeters} m"
            }
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(spot.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    text = "${spot.cuisine} · $distLabel away${spot.address?.let { " · $it" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                  onClick = { onSaveNearbyRestaurant(spot) },
                  enabled = !alreadySaved && !isRestaurantLoading,
                ) {
                  Text(if (alreadySaved) "Saved" else "Pull Foods")
                }
              }
            }
          }
        }
      }
    }

    // Quick add popular restaurants row
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = "Quick Add Popular Spots",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PopularRestaurantsCatalog.items.forEach { preset ->
          SuggestionChip(
            onClick = { onQuickAddPreset(preset.name, preset.cuisine) },
            enabled = !isRestaurantLoading,
            label = { Text(preset.name) },
          )
        }
      }
    }

    if (isRestaurantLoading) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          Text(
            text = "Auto-filling menu nutrition facts…",
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }

    when (restaurantsState) {
      is UiState.Loading -> {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
      }
      is UiState.Error -> {
        Text(
          text = restaurantsState.message,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
        )
      }
      is UiState.Success -> {
        val list = restaurantsState.data
        if (list.isEmpty()) {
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
                imageVector = Icons.Rounded.Storefront,
                contentDescription = "No saved restaurants",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp),
              )
              Text("No restaurants saved yet", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Tap a popular restaurant above or add any local spot to auto-fill its meals.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        } else {
          list.forEach { restaurant ->
            val cachedItems = remember(restaurant.menuCacheJson) {
              NutritionJsonCodec.decodeList(restaurant.menuCacheJson)
            }
            Card(
              onClick = { onSelectRestaurant(restaurant) },
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              shape = MaterialTheme.shapes.medium,
              elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("restaurant_card_${restaurant.id}"),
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
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Storefront,
                      contentDescription = restaurant.name,
                      tint = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.padding(10.dp),
                    )
                  }
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = restaurant.name,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${restaurant.cuisine} · ${if (cachedItems.isNotEmpty()) "${cachedItems.size} auto-filled items" else "Tap to auto-fill menu"}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!restaurant.favoriteOrder.isNullOrBlank()) {
                      Text(
                        text = "Favorite: ${restaurant.favoriteOrder}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
                IconButton(onClick = { onDeleteRestaurant(restaurant.id) }) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${restaurant.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
fun AddRestaurantDialog(
  onDismiss: () -> Unit,
  onSave: (name: String, cuisine: String, favoriteOrder: String?) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var cuisine by remember { mutableStateOf("") }
  var favoriteOrder by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Restaurant") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "VitalPulse will automatically generate popular menu items and full nutrition facts for this restaurant.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it; error = null },
          label = { Text("Restaurant Name") },
          placeholder = { Text("e.g., Chipotle, Sweetgreen, Joe's Diner") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("restaurant_name_input"),
        )
        OutlinedTextField(
          value = cuisine,
          onValueChange = { cuisine = it },
          label = { Text("Cuisine / Type (optional)") },
          placeholder = { Text("e.g., Mexican Grill, Cafe, Thai") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = favoriteOrder,
          onValueChange = { favoriteOrder = it },
          label = { Text("Usual order (optional)") },
          placeholder = { Text("e.g., Chicken bowl, brown rice, guac") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
          Text(
            text = error.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val clean = name.trim()
          if (clean.isEmpty()) {
            error = "Please enter a restaurant name."
            return@Button
          }
          onSave(clean, cuisine.trim().ifBlank { "Restaurant" }, favoriteOrder.trim().ifBlank { null })
        },
        modifier = Modifier.testTag("save_restaurant_button"),
      ) {
        Text("Save & Auto-Fill")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestaurantMenuSheet(
  restaurant: SavedRestaurant,
  autoFilledDish: NutritionLookupResult?,
  isLoading: Boolean,
  errorMessage: String?,
  onRefreshMenu: (SavedRestaurant) -> Unit,
  onLoadMoreMenu: (SavedRestaurant) -> Unit,
  onSaveDishToMenu: (SavedRestaurant, NutritionLookupResult) -> Unit,
  onAutoFillDish: (restaurant: SavedRestaurant, dishDescription: String) -> Unit,
  onClearAutoFilledDish: () -> Unit,
  onLogItem: (NutritionLookupResult, MealType) -> Unit,
  onLogMultipleItems: (List<Pair<NutritionLookupResult, Int>>, MealType) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var customDishText by remember(restaurant.id) { mutableStateOf(restaurant.favoriteOrder.orEmpty()) }
  var menuSearchQuery by remember(restaurant.id) { mutableStateOf("") }
  var selectedMeal by remember { mutableStateOf(MealType.LUNCH) }
  var previewItem by remember { mutableStateOf<NutritionLookupResult?>(null) }
  var showAddCustomItemDialog by remember { mutableStateOf(false) }
  val selectedQuantities = remember(restaurant.id) { mutableStateMapOf<String, Int>() }

  val cachedMenu = remember(restaurant.menuCacheJson) {
    NutritionJsonCodec.decodeList(restaurant.menuCacheJson)
  }

  val filteredMenu = remember(cachedMenu, menuSearchQuery) {
    val q = menuSearchQuery.trim()
    if (q.isEmpty()) cachedMenu
    else cachedMenu.filter {
      it.name.contains(q, ignoreCase = true) ||
        (it.ingredientsSummary?.contains(q, ignoreCase = true) == true)
    }
  }

  val selectedPairs = cachedMenu.mapNotNull { item ->
    val qty = selectedQuantities[item.name] ?: 0
    if (qty > 0) item to qty else null
  }
  val totalSelectedCount = selectedPairs.sumOf { it.second }
  val totalSelectedCalories = selectedPairs.sumOf { it.first.calories * it.second }
  val totalSelectedProtein = selectedPairs.sumOf { it.first.proteinG * it.second }

  val activePreview = autoFilledDish ?: previewItem

  if (showAddCustomItemDialog) {
    AddCustomMenuItemDialog(
      restaurantName = restaurant.name,
      onDismiss = { showAddCustomItemDialog = false },
      onSaveToMenu = { newItem -> onSaveDishToMenu(restaurant, newItem) },
    )
  }

  ModalBottomSheet(
    onDismissRequest = {
      onClearAutoFilledDish()
      onDismiss()
    },
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(restaurant.name, style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "${restaurant.cuisine} · Pick one or more items from the menu",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = { onRefreshMenu(restaurant) },
          enabled = !isLoading,
          modifier = Modifier.testTag("refresh_restaurant_menu_button"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Refresh auto-filled menu")
        }
      }

      if (activePreview != null) {
        NutritionFactsPreviewCard(
          item = activePreview,
          initialMealType = selectedMeal,
          logButtonLabel = "Log Meal from ${restaurant.name}",
          onLog = { scaled, meal ->
            onLogItem(scaled, meal)
            onClearAutoFilledDish()
            previewItem = null
            onDismiss()
          },
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
          if (autoFilledDish != null) {
            FilledTonalButton(
              onClick = { onSaveDishToMenu(restaurant, autoFilledDish) },
              modifier = Modifier.testTag("save_autofilled_dish_button"),
            ) {
              Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Save to Menu")
            }
          }
          TextButton(
            onClick = {
              onClearAutoFilledDish()
              previewItem = null
            },
          ) {
            Text("Back to menu")
          }
        }
      } else {
        // Meal selector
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

        // Order summary bar when user has picked 1+ items
        if (totalSelectedCount > 0) {
          SelectedMenuOrderBar(
            totalItemCount = totalSelectedCount,
            totalCalories = totalSelectedCalories,
            totalProteinG = totalSelectedProtein,
            mealLabel = selectedMeal.label,
            onLogSelected = {
              onLogMultipleItems(selectedPairs, selectedMeal)
              selectedQuantities.clear()
              onClearAutoFilledDish()
              onDismiss()
            },
          )
        }

        // Menu section header & actions
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Menu Items (${cachedMenu.size})",
            style = MaterialTheme.typography.titleMedium,
          )
          TextButton(
            onClick = { showAddCustomItemDialog = true },
            modifier = Modifier.testTag("add_custom_menu_item_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Item")
          }
        }

        if (cachedMenu.isNotEmpty()) {
          RestaurantMenuSearchField(
            query = menuSearchQuery,
            onQueryChange = { menuSearchQuery = it },
            restaurantName = restaurant.name,
          )
        }

        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }

        if (cachedMenu.isEmpty()) {
          if (isLoading) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
            ) {
              CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
          } else {
            FilledTonalButton(
              onClick = { onRefreshMenu(restaurant) },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Generate Menu Items")
            }
          }
        } else {
          if (filteredMenu.isEmpty()) {
            Text(
              text = "No menu items match \"$menuSearchQuery\". Try Auto-Fill below or tap Add Item.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 8.dp),
            )
          } else {
            filteredMenu.forEach { item ->
              val qty = selectedQuantities[item.name] ?: 0
              SelectableMenuItemRow(
                item = item,
                quantity = qty,
                onIncrement = { selectedQuantities[item.name] = (qty + 1).coerceAtMost(20) },
                onDecrement = {
                  if (qty <= 1) selectedQuantities.remove(item.name)
                  else selectedQuantities[item.name] = qty - 1
                },
                onInspect = { previewItem = item },
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = { onLoadMoreMenu(restaurant) },
              enabled = !isLoading,
              modifier = Modifier
                .weight(1f)
                .testTag("load_more_menu_button"),
            ) {
              if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("Load More")
            }
            if (totalSelectedCount > 0) {
              TextButton(onClick = { selectedQuantities.clear() }) {
                Text("Clear ($totalSelectedCount)")
              }
            }
          }
        }

        // Custom Order Auto-Fill box
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text("Custom Order / Not Listed?", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
              value = customDishText,
              onValueChange = { customDishText = it },
              placeholder = { Text("e.g., Chicken burrito bowl, brown rice, guac") },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("restaurant_dish_input"),
            )
            Button(
              onClick = { onAutoFillDish(restaurant, customDishText.trim()) },
              enabled = customDishText.isNotBlank() && !isLoading,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("autofill_dish_button"),
            ) {
              if (isLoading) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  color = MaterialTheme.colorScheme.onPrimary,
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text("Auto-Fill Nutrition")
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}
