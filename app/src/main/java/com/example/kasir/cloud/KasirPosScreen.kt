package com.example.kasir.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.local.OrderType
import com.example.kasir.local.PaymentMethod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasirPosScreen(
    menuItems: List<CloudMenuItem>,
    isLoadingMenu: Boolean,
    cart: CloudCartState,
    hasActivePrinter: Boolean,
    onAddItem: (CloudMenuItem) -> Unit,
    onAddItemWithNote: (CloudMenuItem, String, Int) -> Unit,
    onUpdateQty: (String, Int) -> Unit,
    onUpdateItemNote: (String, String) -> Unit,
    onOrderTypeChange: (OrderType) -> Unit,
    onPaymentMethodChange: (PaymentMethod) -> Unit,
    onOpenBillChange: (Boolean) -> Unit,
    onDiscountModeChange: (DiscountMode) -> Unit,
    onDiscountInputChange: (String) -> Unit,
    onTableChange: (String) -> Unit,
    onOrderNoteChange: (String) -> Unit,
    onPaidAmountChange: (String) -> Unit,
    onExactCash: () -> Unit,
    onClearCart: () -> Unit,
    onSubmitOrder: (printAfterSave: Boolean) -> Unit,
    onGoToMenuTab: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var showCartSheet by remember { mutableStateOf(false) }
    var variantItem by remember { mutableStateOf<CloudMenuItem?>(null) }

    val visibleMenu = remember(menuItems) { menuItems.filter { !it.hidden } }
    val categories = remember(visibleMenu) {
        val dynamic = visibleMenu.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct()
        listOf("Semua") + dynamic
    }
    val filteredMenu = remember(visibleMenu, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        visibleMenu.filter { item ->
            val matchCat = selectedCategory == "Semua" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchQ = q.isEmpty() || item.name.lowercase().contains(q) || item.category.lowercase().contains(q)
            matchCat && matchQ
        }
    }
    val qtyByMenuId = remember(cart.entries) {
        cart.entries.groupBy { it.menuItemId }.mapValues { (_, list) -> list.sumOf { it.qty } }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                MenuCatalogPane(
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    items = filteredMenu,
                    isLoading = isLoadingMenu,
                    qtyByMenuId = qtyByMenuId,
                    onAddItem = onAddItem,
                    onOpenVariant = { variantItem = it },
                    onGoToMenuTab = onGoToMenuTab,
                    bottomPadding = 16.dp,
                    modifier = Modifier.weight(1.3f)
                )
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier
                        .weight(0.9f)
                        .widthIn(min = 320.dp, max = 420.dp)
                        .fillMaxHeight()
                ) {
                    CartPanelContent(
                        cart = cart,
                        hasActivePrinter = hasActivePrinter,
                        onUpdateQty = onUpdateQty,
                        onUpdateItemNote = onUpdateItemNote,
                        onOrderTypeChange = onOrderTypeChange,
                        onPaymentMethodChange = onPaymentMethodChange,
                        onOpenBillChange = onOpenBillChange,
                        onDiscountModeChange = onDiscountModeChange,
                        onDiscountInputChange = onDiscountInputChange,
                        onTableChange = onTableChange,
                        onOrderNoteChange = onOrderNoteChange,
                        onPaidAmountChange = onPaidAmountChange,
                        onExactCash = onExactCash,
                        onClearCart = onClearCart,
                        onSubmitOrder = onSubmitOrder
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                MenuCatalogPane(
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    items = filteredMenu,
                    isLoading = isLoadingMenu,
                    qtyByMenuId = qtyByMenuId,
                    onAddItem = onAddItem,
                    onOpenVariant = { variantItem = it },
                    onGoToMenuTab = onGoToMenuTab,
                    bottomPadding = if (cart.totalQty > 0) 92.dp else 16.dp,
                    modifier = Modifier.fillMaxSize()
                )

                if (cart.totalQty > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .heightIn(min = 58.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { showCartSheet = true }
                            .testTag("pos_open_cart_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                                Text(
                                    text = stringResource(R.string.pos_cart_view_btn, cart.totalQty),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Text(
                                text = CloudPosViewModel.formatRupiah(cart.totalAmount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCartSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCartSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 660.dp)
            ) {
                CartPanelContent(
                    cart = cart,
                    hasActivePrinter = hasActivePrinter,
                    onUpdateQty = onUpdateQty,
                    onUpdateItemNote = onUpdateItemNote,
                    onOrderTypeChange = onOrderTypeChange,
                    onPaymentMethodChange = onPaymentMethodChange,
                    onOpenBillChange = onOpenBillChange,
                    onDiscountModeChange = onDiscountModeChange,
                    onDiscountInputChange = onDiscountInputChange,
                    onTableChange = onTableChange,
                    onOrderNoteChange = onOrderNoteChange,
                    onPaidAmountChange = onPaidAmountChange,
                    onExactCash = onExactCash,
                    onClearCart = {
                        onClearCart()
                        showCartSheet = false
                    },
                    onSubmitOrder = { printAfter ->
                        onSubmitOrder(printAfter)
                        showCartSheet = false
                    }
                )
            }
        }
    }

    variantItem?.let { target ->
        QuickVariantDialog(
            item = target,
            onAdd = { note, qty ->
                onAddItemWithNote(target, note, qty)
                variantItem = null
            },
            onDismiss = { variantItem = null }
        )
    }
}

@Composable
private fun MenuCatalogPane(
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    items: List<CloudMenuItem>,
    isLoading: Boolean,
    qtyByMenuId: Map<String, Int>,
    onAddItem: (CloudMenuItem) -> Unit,
    onOpenVariant: (CloudMenuItem) -> Unit,
    onGoToMenuTab: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxHeight()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(R.string.pos_search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.cd_close_sheet))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("pos_search_input")
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(categories) { category ->
                FilterChip(
                    selected = category == selectedCategory,
                    onClick = { onSelectCategory(category) },
                    label = { Text(category, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            isLoading && items.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            items.isEmpty() -> {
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
                        text = stringResource(R.string.pos_empty_menu),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onGoToMenuTab,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.nav_menu))
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 4.dp,
                        bottom = bottomPadding
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { item ->
                        MenuPosCard(
                            item = item,
                            qtyInCart = qtyByMenuId[item.id] ?: 0,
                            onClick = { onAddItem(item) },
                            onOpenVariant = { onOpenVariant(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuPosCard(
    item: CloudMenuItem,
    qtyInCart: Int,
    onClick: () -> Unit,
    onOpenVariant: () -> Unit
) {
    val active = item.available
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (qtyInCart > 0) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (qtyInCart > 0) 1.5.dp else 1.dp,
            color = if (qtyInCart > 0) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        shadowElevation = if (active) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 114.dp)
            .alpha(if (active) 1f else 0.58f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = active, onClick = onClick)
            .testTag("pos_menu_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (qtyInCart > 0) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = qtyInCart.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                } else if (!active) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = stringResource(R.string.pos_sold_out),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 6.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = CloudPosViewModel.formatRupiah(item.price),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = onOpenVariant,
                    enabled = active,
                    modifier = Modifier.testTag("pos_variant_btn_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.cd_open_variant_picker),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CartPanelContent(
    cart: CloudCartState,
    hasActivePrinter: Boolean,
    onUpdateQty: (String, Int) -> Unit,
    onUpdateItemNote: (String, String) -> Unit,
    onOrderTypeChange: (OrderType) -> Unit,
    onPaymentMethodChange: (PaymentMethod) -> Unit,
    onOpenBillChange: (Boolean) -> Unit,
    onDiscountModeChange: (DiscountMode) -> Unit,
    onDiscountInputChange: (String) -> Unit,
    onTableChange: (String) -> Unit,
    onOrderNoteChange: (String) -> Unit,
    onPaidAmountChange: (String) -> Unit,
    onExactCash: () -> Unit,
    onClearCart: () -> Unit,
    onSubmitOrder: (printAfterSave: Boolean) -> Unit
) {
    var editingNoteForKey by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.pos_cart_title, cart.totalQty),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (cart.entries.isNotEmpty()) {
                TextButton(
                    onClick = onClearCart,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.pos_cart_clear))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (cart.entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.pos_cart_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(cart.entries, key = { it.entryKey }) { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${CloudPosViewModel.formatRupiah(entry.price)} × ${entry.qty} = ${CloudPosViewModel.formatRupiah(entry.subtotal)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingNoteForKey = if (editingNoteForKey == entry.entryKey) null else entry.entryKey
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = stringResource(R.string.pos_item_note_hint),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onUpdateQty(entry.entryKey, -1) }) {
                                Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_decrease_qty))
                            }
                            Text(
                                text = entry.qty.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            IconButton(onClick = { onUpdateQty(entry.entryKey, 1) }) {
                                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_increase_qty))
                            }
                        }

                        if (editingNoteForKey == entry.entryKey || entry.note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = entry.note,
                                onValueChange = { onUpdateItemNote(entry.entryKey, it) },
                                placeholder = { Text(stringResource(R.string.pos_item_note_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item("order_meta") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(OrderType.entries) { type ->
                                FilterChip(
                                    selected = cart.orderType == type,
                                    onClick = { onOrderTypeChange(type) },
                                    label = { Text(type.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = cart.tableOrCustomer,
                            onValueChange = onTableChange,
                            label = { Text(stringResource(R.string.pos_table_or_customer_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Discount section
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalOffer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.pos_discount_label),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(DiscountMode.entries) { mode ->
                                FilterChip(
                                    selected = cart.discountMode == mode,
                                    onClick = { onDiscountModeChange(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (cart.discountMode != DiscountMode.NONE) {
                            OutlinedTextField(
                                value = cart.discountInput,
                                onValueChange = onDiscountInputChange,
                                label = {
                                    Text(
                                        if (cart.discountMode == DiscountMode.PERCENT) {
                                            stringResource(R.string.pos_discount_percent_hint)
                                        } else {
                                            stringResource(R.string.pos_discount_nominal_hint)
                                        }
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pos_discount_input")
                            )
                        }

                        // Payment methods + Open Bill toggle
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PaymentMethod.entries) { method ->
                                FilterChip(
                                    selected = !cart.saveAsOpenBill && cart.paymentMethod == method,
                                    onClick = { onPaymentMethodChange(method) },
                                    label = { Text(method.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                            item("open_bill") {
                                FilterChip(
                                    selected = cart.saveAsOpenBill,
                                    onClick = { onOpenBillChange(!cart.saveAsOpenBill) },
                                    label = { Text(stringResource(R.string.pos_open_bill_chip)) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("pos_open_bill_chip")
                                )
                            }
                        }

                        if (!cart.saveAsOpenBill && cart.paymentMethod == PaymentMethod.TUNAI) {
                            OutlinedTextField(
                                value = cart.paidAmountInput,
                                onValueChange = onPaidAmountChange,
                                label = { Text(stringResource(R.string.pos_paid_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    OutlinedButton(
                                        onClick = onExactCash,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(stringResource(R.string.pos_exact_cash))
                                    }
                                }
                                listOf(20_000L to "20rb", 50_000L to "50rb", 100_000L to "100rb").forEach { (amt, label) ->
                                    item(label) {
                                        OutlinedButton(
                                            onClick = { onPaidAmountChange(amt.toString()) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(label)
                                        }
                                    }
                                }
                            }
                            if (cart.paidAmountNumeric > 0L) {
                                val diff = cart.paidAmountNumeric - cart.totalAmount
                                Text(
                                    text = if (diff >= 0L) {
                                        "${stringResource(R.string.pos_change_label)}: ${CloudPosViewModel.formatRupiah(diff)}"
                                    } else {
                                        "${stringResource(R.string.pos_short_label)}: ${CloudPosViewModel.formatRupiah(-diff)}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (diff >= 0L) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        OutlinedTextField(
                            value = cart.orderNote,
                            onValueChange = onOrderNoteChange,
                            label = { Text(stringResource(R.string.pos_order_note_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (cart.discountAmount > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.pos_subtotal_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = CloudPosViewModel.formatRupiah(cart.subtotalAmount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.pos_discount_label)} (${cart.discountLabel.orEmpty()})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "-${CloudPosViewModel.formatRupiah(cart.discountAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (cart.saveAsOpenBill) {
                        "${stringResource(R.string.pos_total_label)} (Open Bill)"
                    } else {
                        stringResource(R.string.pos_total_label)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CloudPosViewModel.formatRupiah(cart.totalAmount),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onSubmitOrder(false) },
                    enabled = cart.entries.isNotEmpty() && !cart.isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("pos_save_only_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (cart.saveAsOpenBill) {
                            stringResource(R.string.pos_save_open_bill_btn)
                        } else {
                            stringResource(R.string.pos_save_only_btn)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { onSubmitOrder(true) },
                    enabled = cart.entries.isNotEmpty() && !cart.isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .heightIn(min = 50.dp)
                        .testTag("pos_save_print_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            cart.isSubmitting -> stringResource(R.string.pos_saving)
                            cart.saveAsOpenBill -> stringResource(R.string.pos_save_open_bill_kitchen_btn)
                            hasActivePrinter -> stringResource(R.string.pos_save_print_btn)
                            else -> stringResource(R.string.pos_save_only_btn)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
