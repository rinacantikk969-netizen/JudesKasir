package com.example.kasir.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun MenuManagerScreen(
    menuItems: List<CloudMenuItem>,
    isLoading: Boolean,
    isSeeding: Boolean,
    hasOwnerPin: Boolean,
    onOpenSetPin: () -> Unit,
    onRequireOwnerPin: (actionLabel: String, onAuthorized: () -> Unit) -> Unit,
    onQuickUpdatePrice: (CloudMenuItem, Long) -> Unit,
    onToggleAvailable: (CloudMenuItem) -> Unit,
    onToggleHidden: (CloudMenuItem) -> Unit,
    onSaveMenuItem: (
        existingId: String?,
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ) -> Unit,
    onDeleteMenuItem: (CloudMenuItem) -> Unit,
    onLoadStarterCatalog: () -> Unit
) {
    val addMenuLabel = stringResource(R.string.pin_action_add_menu)
    val editMenuLabel = stringResource(R.string.pin_action_edit_menu)
    val updatePriceLabel = stringResource(R.string.pin_action_update_price)
    val toggleMenuLabel = stringResource(R.string.pin_action_toggle_menu)
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var editingItem by remember { mutableStateOf<CloudMenuItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<CloudMenuItem?>(null) }

    val categories = remember(menuItems) {
        val dynamic = menuItems.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct()
        listOf("Semua") + (DefaultBakmieJudesCatalog.CATEGORIES + dynamic).distinct()
    }
    val filteredItems = remember(menuItems, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        menuItems.filter { item ->
            val matchCat = selectedCategory == "Semua" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchQ = q.isEmpty() || item.name.lowercase().contains(q) || item.category.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = if (hasOwnerPin) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hasOwnerPin) Icons.Rounded.Lock else Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = if (hasOwnerPin) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasOwnerPin) {
                            stringResource(R.string.menu_mgr_pin_active_banner)
                        } else {
                            stringResource(R.string.menu_mgr_pin_unset_banner)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (hasOwnerPin) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (!hasOwnerPin) {
                        TextButton(
                            onClick = onOpenSetPin,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.menu_mgr_set_pin_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.menu_mgr_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.cd_close_sheet))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(categories) { cat ->
                    FilterChip(
                        selected = cat == selectedCategory,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            when {
                isLoading && menuItems.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                filteredItems.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestaurantMenu,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.menu_mgr_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (menuItems.isEmpty()) {
                            Button(
                                onClick = onLoadStarterCatalog,
                                enabled = !isSeeding,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.menu_mgr_seed_btn))
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 4.dp,
                            bottom = 88.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredItems, key = { it.id }) { item ->
                            MenuManagerRowCard(
                                item = item,
                                onQuickSavePrice = { newPrice ->
                                    onRequireOwnerPin(updatePriceLabel) {
                                        onQuickUpdatePrice(item, newPrice)
                                    }
                                },
                                onToggleAvailable = {
                                    onRequireOwnerPin(toggleMenuLabel) {
                                        onToggleAvailable(item)
                                    }
                                },
                                onToggleHidden = {
                                    onRequireOwnerPin(toggleMenuLabel) {
                                        onToggleHidden(item)
                                    }
                                },
                                onEditClick = {
                                    onRequireOwnerPin(editMenuLabel) {
                                        editingItem = item
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                onRequireOwnerPin(addMenuLabel) {
                    showAddDialog = true
                }
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("menu_add_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.menu_mgr_add_btn))
        }
    }

    if (showAddDialog) {
        MenuEditorDialog(
            initialItem = null,
            suggestedCategories = DefaultBakmieJudesCatalog.CATEGORIES,
            nextSortOrder = (menuItems.maxOfOrNull { it.sortOrder } ?: 0L) + 1L,
            onSave = { name, cat, price, origPrice, avail, hidden, sortOrder ->
                showAddDialog = false
                onSaveMenuItem(null, name, cat, price, origPrice, avail, hidden, sortOrder)
            },
            onDelete = null,
            onDismiss = { showAddDialog = false }
        )
    }

    editingItem?.let { current ->
        MenuEditorDialog(
            initialItem = current,
            suggestedCategories = DefaultBakmieJudesCatalog.CATEGORIES,
            nextSortOrder = current.sortOrder,
            onSave = { name, cat, price, origPrice, avail, hidden, sortOrder ->
                editingItem = null
                onSaveMenuItem(current.id, name, cat, price, origPrice, avail, hidden, sortOrder)
            },
            onDelete = {
                editingItem = null
                itemToDelete = current
            },
            onDismiss = { editingItem = null }
        )
    }

    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text(stringResource(R.string.menu_mgr_confirm_delete_title)) },
            text = { Text(stringResource(R.string.menu_mgr_confirm_delete_msg, target.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        itemToDelete = null
                        onDeleteMenuItem(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.menu_mgr_delete_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun MenuManagerRowCard(
    item: CloudMenuItem,
    onQuickSavePrice: (Long) -> Unit,
    onToggleAvailable: () -> Unit,
    onToggleHidden: () -> Unit,
    onEditClick: () -> Unit
) {
    var priceDraft by remember(item.id, item.price) { mutableStateOf(item.price.toString()) }
    val draftNumeric = priceDraft.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val isPriceDirty = draftNumeric > 0L && draftNumeric != item.price

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPriceDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Line 1: Full-width menu title + status badges (never cramped vertically!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (!item.available) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (item.available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!item.available) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = stringResource(R.string.pos_sold_out),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Line 2: Category + original price compare + hidden badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.category,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.originalPrice > 0L && item.originalPrice != item.price) {
                    Text(
                        text = "· Awal ${CloudPosViewModel.formatRupiah(item.originalPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.hidden) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = stringResource(R.string.menu_mgr_hidden_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Line 3: Quick controls (Visibility, Available toggle, Edit)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleHidden) {
                    Icon(
                        imageVector = if (item.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = stringResource(R.string.cd_toggle_hide_menu),
                        tint = if (item.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                }
                FilterChip(
                    selected = item.available,
                    onClick = onToggleAvailable,
                    label = {
                        Text(
                            if (item.available) stringResource(R.string.menu_mgr_available)
                            else stringResource(R.string.menu_mgr_sold_out)
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                OutlinedButton(
                    onClick = onEditClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("menu_edit_${item.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.menu_mgr_edit_btn))
                }
            }

            // Line 4: Spacious full-width inline price editor + Save button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = priceDraft,
                    onValueChange = { raw -> priceDraft = raw.filter { it.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.menu_mgr_price_label)) },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onQuickSavePrice(draftNumeric) },
                    enabled = isPriceDirty,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("menu_save_price_${item.id}")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.menu_mgr_save_price))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Simpan")
                }
            }
        }
    }
}

@Composable
private fun MenuEditorDialog(
    initialItem: CloudMenuItem?,
    suggestedCategories: List<String>,
    nextSortOrder: Long,
    onSave: (
        name: String,
        category: String,
        price: Long,
        originalPrice: Long,
        available: Boolean,
        hidden: Boolean,
        sortOrder: Long
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember(initialItem) { mutableStateOf(initialItem?.name.orEmpty()) }
    var category by remember(initialItem) { mutableStateOf(initialItem?.category ?: "Bakmie") }
    var priceText by remember(initialItem) { mutableStateOf(initialItem?.price?.takeIf { it > 0L }?.toString().orEmpty()) }
    var available by remember(initialItem) { mutableStateOf(initialItem?.available ?: true) }
    var hidden by remember(initialItem) { mutableStateOf(initialItem?.hidden ?: false) }

    val parsedPrice = priceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val canSave = name.trim().isNotEmpty() && parsedPrice > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialItem == null) stringResource(R.string.menu_mgr_dialog_add_title)
                else stringResource(R.string.menu_mgr_dialog_edit_title)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    label = { Text(stringResource(R.string.menu_mgr_name_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(40) },
                    label = { Text(stringResource(R.string.menu_mgr_category_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(suggestedCategories) { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { raw -> priceText = raw.filter { it.isDigit() }.take(8) },
                    label = { Text(stringResource(R.string.menu_mgr_price_field)) },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.menu_mgr_available_switch), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = available, onCheckedChange = { available = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.menu_mgr_hidden_switch), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = hidden, onCheckedChange = { hidden = it })
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.menu_mgr_delete_btn))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val orig = initialItem?.originalPrice?.takeIf { it > 0L } ?: parsedPrice
                    onSave(name.trim(), category.trim().ifEmpty { "Bakmie" }, parsedPrice, orig, available, hidden, nextSortOrder)
                },
                enabled = canSave
            ) {
                Text(stringResource(R.string.kiosk_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
