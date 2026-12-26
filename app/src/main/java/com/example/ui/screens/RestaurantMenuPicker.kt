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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FoodSourceType
import com.example.model.MealType
import com.example.model.NutritionLookupResult
import com.example.model.PopularRestaurantsCatalog
import com.example.model.SavedRestaurant
import com.example.model.UiState
import com.example.nutrition.NutritionJsonCodec

@Composable
fun RestaurantMenuSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  restaurantName: String,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    placeholder = { Text("Search $restaurantName menu…") },
    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
    singleLine = true,
    modifier = modifier
      .fillMaxWidth()
      .testTag("restaurant_menu_search_input"),
  )
}

@Composable
fun SelectableMenuItemRow(
  item: NutritionLookupResult,
  quantity: Int,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onInspect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selected = quantity > 0
  Surface(
    onClick = onInspect,
    color = if (selected) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    },
    shape = RoundedCornerShape(14.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(
        checked = selected,
        onCheckedChange = { checked ->
          if (checked && quantity == 0) onIncrement()
          else if (!checked && quantity > 0) {
            repeat(quantity) { onDecrement() }
          }
        },
        modifier = Modifier.testTag("menu_item_checkbox_${item.name.take(16)}"),
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${item.calories} kcal · P ${item.proteinG}g · C ${item.carbsG}g · F ${item.fatG}g",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val details = buildList {
          add(item.servingLabel)
          item.sugarsG?.let { add("Sugar ${it}g") }
          item.sodiumMg?.let { add("Na ${it}mg") }
        }.joinToString(" · ")
        Text(
          text = details,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (selected) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onDecrement,
            modifier = Modifier.testTag("menu_item_dec"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Remove,
              contentDescription = "Remove one ${item.name}",
              modifier = Modifier.size(18.dp),
            )
          }
          Text(
            text = "$quantity",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          IconButton(
            onClick = onIncrement,
            modifier = Modifier.testTag("menu_item_inc"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = "Add one more ${item.name}",
              modifier = Modifier.size(18.dp),
            )
          }
        }
      } else {
        IconButton(
          onClick = onIncrement,
          modifier = Modifier.testTag("menu_item_add"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Select ${item.name}",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

@Composable
fun SelectedMenuOrderBar(
  totalItemCount: Int,
  totalCalories: Long,
  totalProteinG: Long,
  mealLabel: String,
  onLogSelected: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer,
    shape = RoundedCornerShape(16.dp),
    shadowElevation = 2.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "$totalItemCount item${if (totalItemCount == 1) "" else "s"} selected · $totalCalories kcal",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Protein ${totalProteinG}g · Logging to $mealLabel",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Button(
        onClick = onLogSelected,
        modifier = Modifier
          .height(48.dp)
          .testTag("log_selected_menu_items_button"),
      ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Log Meal")
      }
    }
  }
}

@Composable
fun AddCustomMenuItemDialog(
  restaurantName: String,
  onDismiss: () -> Unit,
  onSaveToMenu: (NutritionLookupResult) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var serving by remember { mutableStateOf("1 serving") }
  var calories by remember { mutableStateOf("") }
  var protein by remember { mutableStateOf("") }
  var carbs by remember { mutableStateOf("") }
  var fat by remember { mutableStateOf("") }
  var sugars by remember { mutableStateOf("") }
  var sodium by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Item to $restaurantName") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Save a dish or drink to this restaurant's menu so you can pick it again anytime.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it; error = null },
          label = { Text("Menu Item Name") },
          placeholder = { Text("e.g., Grilled Chicken Salad") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_menu_item_name_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = calories,
            onValueChange = { calories = it.filter { ch -> ch.isDigit() } },
            label = { Text("Calories") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = serving,
            onValueChange = { serving = it },
            label = { Text("Serving") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = protein,
            onValueChange = { protein = it.filter { ch -> ch.isDigit() } },
            label = { Text("Protein (g)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = carbs,
            onValueChange = { carbs = it.filter { ch -> ch.isDigit() } },
            label = { Text("Carbs (g)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = fat,
            onValueChange = { fat = it.filter { ch -> ch.isDigit() } },
            label = { Text("Fat (g)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = sugars,
            onValueChange = { sugars = it.filter { ch -> ch.isDigit() } },
            label = { Text("Sugar (g)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = sodium,
            onValueChange = { sodium = it.filter { ch -> ch.isDigit() } },
            label = { Text("Sodium (mg)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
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
          val cleanName = name.trim()
          if (cleanName.isEmpty()) {
            error = "Please enter an item name."
            return@Button
          }
          val item = NutritionLookupResult(
            name = cleanName.take(100),
            restaurantName = restaurantName,
            sourceType = FoodSourceType.RESTAURANT,
            servingLabel = serving.trim().ifBlank { "1 serving" }.take(60),
            calories = (calories.toLongOrNull() ?: 0L).coerceIn(0L, 10_000L),
            proteinG = (protein.toLongOrNull() ?: 0L).coerceIn(0L, 1_000L),
            carbsG = (carbs.toLongOrNull() ?: 0L).coerceIn(0L, 1_000L),
            fatG = (fat.toLongOrNull() ?: 0L).coerceIn(0L, 1_000L),
            sugarsG = sugars.toLongOrNull()?.coerceIn(0L, 1_000L),
            sodiumMg = sodium.toLongOrNull()?.coerceIn(0L, 20_000L),
            isAiEstimate = false,
          )
          onSaveToMenu(item)
          onDismiss()
        },
        modifier = Modifier.testTag("save_custom_menu_item_button"),
      ) {
        Text("Save to Menu")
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
fun RestaurantOrderTabContent(
  restaurantsState: UiState<List<SavedRestaurant>>,
  isRestaurantLoading: Boolean,
  selectedMeal: MealType,
  onQuickAddAndSelectRestaurant: (name: String, cuisine: String, onSelected: (String) -> Unit) -> Unit,
  onOpenAddRestaurant: () -> Unit,
  onOpenFullMenu: (SavedRestaurant) -> Unit,
  onRefreshMenu: (SavedRestaurant) -> Unit,
  onLogItem: (NutritionLookupResult, MealType) -> Unit,
  onLogMultipleItems: (List<Pair<NutritionLookupResult, Int>>, MealType) -> Unit,
  onDismissSheet: () -> Unit,
) {
  val savedRestaurants = (restaurantsState as? UiState.Success)?.data.orEmpty()
  var selectedRestaurantId by remember { mutableStateOf<String?>(null) }
  var dropdownExpanded by remember { mutableStateOf(false) }
  var searchQuery by remember(selectedRestaurantId) { mutableStateOf("") }
  var previewItem by remember(selectedRestaurantId) { mutableStateOf<NutritionLookupResult?>(null) }
  val selectedQuantities = remember(selectedRestaurantId) { mutableStateMapOf<String, Int>() }

  // Default to the first saved restaurant when available
  val activeRestaurant: SavedRestaurant? = remember(savedRestaurants, selectedRestaurantId) {
    val byId = selectedRestaurantId?.let { id -> savedRestaurants.firstOrNull { it.id == id } }
    byId ?: savedRestaurants.firstOrNull()
  }

  val menuItems = remember(activeRestaurant?.menuCacheJson) {
    NutritionJsonCodec.decodeList(activeRestaurant?.menuCacheJson)
  }

  val filteredItems = remember(menuItems, searchQuery) {
    val q = searchQuery.trim()
    if (q.isEmpty()) menuItems
    else menuItems.filter {
      it.name.contains(q, ignoreCase = true) ||
        (it.ingredientsSummary?.contains(q, ignoreCase = true) == true)
    }
  }

  val selectedPairs = menuItems.mapNotNull { item ->
    val qty = selectedQuantities[item.name] ?: 0
    if (qty > 0) item to qty else null
  }
  val totalSelectedCount = selectedPairs.sumOf { it.second }
  val totalSelectedCalories = selectedPairs.sumOf { it.first.calories * it.second }
  val totalSelectedProtein = selectedPairs.sumOf { it.first.proteinG * it.second }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val activePreview = previewItem
    if (activePreview != null && activeRestaurant != null) {
      NutritionFactsPreviewCard(
        item = activePreview,
        initialMealType = selectedMeal,
        logButtonLabel = "Log from ${activeRestaurant.name}",
        onLog = { scaled, meal ->
          onLogItem(scaled, meal)
          previewItem = null
          onDismissSheet()
        },
      )
      TextButton(
        onClick = { previewItem = null },
        modifier = Modifier.align(Alignment.CenterHorizontally),
      ) {
        Text("Back to ${activeRestaurant.name} menu")
      }
      return@Column
    }

    // Restaurant dropdown selector
    if (savedRestaurants.isNotEmpty()) {
      ExposedDropdownMenuBox(
        expanded = dropdownExpanded,
        onExpandedChange = { dropdownExpanded = it },
      ) {
        OutlinedTextField(
          value = activeRestaurant?.name ?: "Select a restaurant",
          onValueChange = {},
          readOnly = true,
          label = { Text("Select Restaurant") },
          leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
          trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
          singleLine = true,
          modifier = Modifier
            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
            .fillMaxWidth()
            .testTag("food_logger_restaurant_dropdown"),
        )
        ExposedDropdownMenu(
          expanded = dropdownExpanded,
          onDismissRequest = { dropdownExpanded = false },
        ) {
          savedRestaurants.forEach { spot ->
            val count = NutritionJsonCodec.decodeList(spot.menuCacheJson).size
            DropdownMenuItem(
              text = {
                Column {
                  Text(spot.name, style = MaterialTheme.typography.bodyLarge)
                  Text(
                    text = "${spot.cuisine} · ${if (count > 0) "$count menu items" else "Tap to load menu"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              },
              onClick = {
                selectedRestaurantId = spot.id
                dropdownExpanded = false
              },
            )
          }
        }
      }
    }

    // Quick add / switch popular restaurant chips
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PopularRestaurantsCatalog.items.forEach { preset ->
        val existingMatch = savedRestaurants.firstOrNull { it.name.equals(preset.name, ignoreCase = true) }
        SuggestionChip(
          onClick = {
            if (existingMatch != null) {
              selectedRestaurantId = existingMatch.id
            } else {
              onQuickAddAndSelectRestaurant(preset.name, preset.cuisine) { newId ->
                selectedRestaurantId = newId
              }
            }
          },
          enabled = !isRestaurantLoading,
          label = {
            Text(
              text = preset.name,
              fontWeight = if (activeRestaurant?.name.equals(preset.name, ignoreCase = true)) {
                FontWeight.Bold
              } else {
                FontWeight.Normal
              },
            )
          },
        )
      }
    }

    // Secondary actions row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
        onClick = onOpenAddRestaurant,
        enabled = !isRestaurantLoading,
        modifier = Modifier
          .weight(1f)
          .testTag("food_logger_add_restaurant_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("New Spot", maxLines = 1)
      }
      if (activeRestaurant != null) {
        FilledTonalButton(
          onClick = {
            onDismissSheet()
            onOpenFullMenu(activeRestaurant)
          },
          modifier = Modifier
            .weight(1f)
            .testTag("food_logger_full_menu_button"),
        ) {
          Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Full Menu", maxLines = 1)
        }
      }
    }

    if (isRestaurantLoading) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text("Loading restaurant menu…", style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    if (totalSelectedCount > 0) {
      SelectedMenuOrderBar(
        totalItemCount = totalSelectedCount,
        totalCalories = totalSelectedCalories,
        totalProteinG = totalSelectedProtein,
        mealLabel = selectedMeal.label,
        onLogSelected = {
          onLogMultipleItems(selectedPairs, selectedMeal)
          selectedQuantities.clear()
          onDismissSheet()
        },
      )
    }

    if (activeRestaurant == null) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            imageVector = Icons.Rounded.Storefront,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text("Pick a restaurant above", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "Tap a popular spot or add your favorite restaurant to choose dishes from its menu.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else if (menuItems.isEmpty()) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text("No menu loaded yet for ${activeRestaurant.name}", style = MaterialTheme.typography.titleSmall)
          Button(
            onClick = { onRefreshMenu(activeRestaurant) },
            enabled = !isRestaurantLoading,
          ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Generate Menu Items")
          }
        }
      }
    } else {
      RestaurantMenuSearchField(
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        restaurantName = activeRestaurant.name,
      )

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .height(250.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filteredItems, key = { "${activeRestaurant.id}_${it.name}" }) { item ->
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
    }
  }
}

