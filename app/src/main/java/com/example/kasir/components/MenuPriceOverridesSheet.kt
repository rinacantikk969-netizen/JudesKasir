package com.example.kasir.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.MenuPriceOverride
import com.example.kasir.MenuPriceOverrideCodec
import com.example.kasir.ScrapedWebMenuItem
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuPriceOverridesSheet(
    overrides: List<MenuPriceOverride>,
    scrapedWebItems: List<ScrapedWebMenuItem>,
    onPullFromWeb: () -> Unit,
    onSaveOverride: (
        originalName: String,
        displayName: String,
        customPrice: Long,
        originalPrice: Long,
        category: String
    ) -> Unit,
    onDeleteOverride: (MenuPriceOverride) -> Unit,
    onClearAll: () -> Unit,
    onInvalidInput: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nf = remember { NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")) }
    fun rp(amount: Long): String = "Rp${nf.format(amount)}"

    var searchQuery by remember { mutableStateOf("") }
    var editingOriginalName by remember { mutableStateOf("") }
    var editingDisplayName by remember { mutableStateOf("") }
    var editingPriceInput by remember { mutableStateOf("") }
    var editingOriginalPrice by remember { mutableLongStateOf(0L) }
    var editingCategory by remember { mutableStateOf("") }
    var isEditingExisting by remember { mutableStateOf(false) }

    var pendingDelete by remember { mutableStateOf<MenuPriceOverride?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    val filteredOverrides = remember(overrides, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) overrides else overrides.filter {
            it.effectiveName.lowercase().contains(q) ||
                it.originalName.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    val filteredScraped = remember(scrapedWebItems, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) scrapedWebItems else scrapedWebItems.filter {
            it.originalName.lowercase().contains(q) || it.category.lowercase().contains(q)
        }
    }

    fun resetForm() {
        editingOriginalName = ""
        editingDisplayName = ""
        editingPriceInput = ""
        editingOriginalPrice = 0L
        editingCategory = ""
        isEditingExisting = false
    }

    fun startEditFromOverride(item: MenuPriceOverride) {
        editingOriginalName = item.originalName
        editingDisplayName = if (item.displayName == item.originalName) "" else item.displayName
        editingPriceInput = item.customPrice.toString()
        editingOriginalPrice = item.originalPrice
        editingCategory = item.category
        isEditingExisting = true
    }

    fun startEditFromScraped(item: ScrapedWebMenuItem) {
        val existing = overrides.firstOrNull {
            MenuPriceOverrideCodec.normalizeKey(it.originalName) ==
                MenuPriceOverrideCodec.normalizeKey(item.originalName)
        }
        editingOriginalName = existing?.originalName ?: item.originalName
        editingDisplayName = if (existing != null && existing.displayName != existing.originalName) {
            existing.displayName
        } else ""
        val prefillPrice = existing?.customPrice ?: item.currentPrice.takeIf { it > 0L } ?: item.originalPrice
        editingPriceInput = if (prefillPrice > 0L) prefillPrice.toString() else ""
        editingOriginalPrice = item.originalPrice.takeIf { it > 0L } ?: (existing?.originalPrice ?: 0L)
        editingCategory = item.category.ifBlank { existing?.category.orEmpty() }
        isEditingExisting = existing != null
    }

    pendingDelete?.let { target ->
        KasirConfirmDialog(
            title = stringResource(R.string.confirm_delete_menu_price_title),
            message = stringResource(R.string.confirm_delete_menu_price_msg, target.effectiveName),
            confirmLabel = stringResource(R.string.confirm_delete_button),
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                onDeleteOverride(target)
            },
            onDismiss = { pendingDelete = null }
        )
    }

    if (showClearAllConfirm) {
        KasirConfirmDialog(
            title = stringResource(R.string.confirm_clear_menu_prices_title),
            message = stringResource(R.string.confirm_clear_menu_prices_msg),
            confirmLabel = stringResource(R.string.confirm_reset_button),
            isDestructive = true,
            onConfirm = {
                showClearAllConfirm = false
                onClearAll()
            },
            onDismiss = { showClearAllConfirm = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sell,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.menu_price_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.menu_price_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("menu_price_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Pull menu items directly from open web page
                FilledTonalButton(
                    onClick = onPullFromWeb,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("menu_price_pull_web_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.menu_price_pull_web))
                }

                // Add / Edit form card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (isEditingExisting) {
                                        R.string.menu_price_form_edit_title
                                    } else {
                                        R.string.menu_price_form_add_title
                                    }
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isEditingExisting || editingOriginalName.isNotBlank() || editingPriceInput.isNotBlank()) {
                                TextButton(
                                    onClick = { resetForm() },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.menu_price_cancel_edit))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = editingOriginalName,
                            onValueChange = { editingOriginalName = it },
                            label = { Text(stringResource(R.string.menu_price_orig_name_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("menu_price_name_input")
                        )

                        OutlinedTextField(
                            value = editingDisplayName,
                            onValueChange = { editingDisplayName = it },
                            label = { Text(stringResource(R.string.menu_price_display_name_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("menu_price_display_name_input")
                        )

                        OutlinedTextField(
                            value = editingPriceInput,
                            onValueChange = { v -> editingPriceInput = v.filter { it.isDigit() } },
                            label = { Text(stringResource(R.string.menu_price_value_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            prefix = { Text("Rp ") },
                            supportingText = if (editingOriginalPrice > 0L) {
                                { Text(stringResource(R.string.menu_price_orig_compare, rp(editingOriginalPrice))) }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("menu_price_value_input")
                        )

                        Button(
                            onClick = {
                                val origName = editingOriginalName.trim()
                                val price = editingPriceInput.toLongOrNull() ?: 0L
                                if (origName.isEmpty() || price <= 0L) {
                                    onInvalidInput()
                                    return@Button
                                }
                                val displayName = editingDisplayName.trim().ifEmpty { origName }
                                onSaveOverride(
                                    origName,
                                    displayName,
                                    price,
                                    editingOriginalPrice,
                                    editingCategory
                                )
                                resetForm()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("menu_price_save_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.menu_price_save_btn))
                        }
                    }
                }

                if (overrides.size >= 4 || scrapedWebItems.size >= 4) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.menu_price_search_hint)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.dialog_cancel),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("menu_price_search_input")
                    )
                }

                // Discovered items from the web page for fast 1-tap selection
                if (filteredScraped.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.menu_price_scraped_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        filteredScraped.forEach { webItem ->
                            val hasOverride = overrides.any {
                                MenuPriceOverrideCodec.normalizeKey(it.originalName) ==
                                    MenuPriceOverrideCodec.normalizeKey(webItem.originalName)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (hasOverride) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { startEditFromScraped(webItem) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = webItem.originalName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val metaParts = buildList {
                                            if (webItem.category.isNotBlank()) add(webItem.category)
                                            if (webItem.originalPrice > 0L) add(rp(webItem.originalPrice))
                                        }
                                        if (metaParts.isNotEmpty()) {
                                            Text(
                                                text = metaParts.joinToString(" · "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = rp(
                                            if (webItem.currentPrice > 0L) webItem.currentPrice else webItem.originalPrice
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else if (overrides.isEmpty()) {
                    Text(
                        text = stringResource(R.string.menu_price_pull_web_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Saved permanent overrides section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.menu_price_saved_section, overrides.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (overrides.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showClearAllConfirm = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("menu_price_reset_all_btn")
                        ) {
                            Text(stringResource(R.string.menu_price_reset_all))
                        }
                    }
                }

                if (filteredOverrides.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.menu_price_empty_saved),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredOverrides.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("menu_price_item_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = item.effectiveName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (item.displayName.isNotBlank() &&
                                            !item.displayName.equals(item.originalName, ignoreCase = true)
                                        ) {
                                            Text(
                                                text = item.originalName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val priceMeta = buildString {
                                            if (item.category.isNotBlank()) {
                                                append(item.category)
                                                append(" · ")
                                            }
                                            if (item.originalPrice > 0L && item.originalPrice != item.customPrice) {
                                                append(rp(item.originalPrice))
                                                append(" → ")
                                            }
                                            append(rp(item.customPrice))
                                        }
                                        Text(
                                            text = priceMeta,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = { startEditFromOverride(item) },
                                        modifier = Modifier.testTag("menu_price_edit_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = stringResource(R.string.cd_edit_menu_price),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = item },
                                        modifier = Modifier.testTag("menu_price_delete_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_menu_price),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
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
}
