package id.ransapos.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import id.ransapos.pos.CartItem
import id.ransapos.pos.PosProduct
import id.ransapos.pos.PosUiKit
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun PosTopNavigationBar(
    state: PosUiStateHolder,
    actions: PosUiActions
) {
    val outletLabel = state.catalog?.outlet?.name ?: state.currentUser?.outletName ?: "Ganxie POS"
    val session = state.catalog?.activeSession
    val shiftText = if (session != null) {
        "${state.currentUser?.name ?: "Kasir"} • ${session.sessionNumber}"
    } else {
        "${state.currentUser?.name ?: "Kasir"} • Belum Buka Shift"
    }
    val hasCust = !state.customerPrinterName.isNullOrBlank()

    Surface(
        color = PosColors.Navy,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Brand + Cashier Info
            Column(modifier = Modifier.widthIn(max = 185.dp).padding(end = 10.dp)) {
                Text(
                    outletLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = PosColors.OnNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    shiftText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (session != null) Color(0xFF86EFAC) else PosColors.Gold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Scrollable Nav Tabs + Hardware + Logout
            val navTabs = listOf(
                0 to "Kasir",
                2 to "Riwayat",
                3 to "Shift & Kas",
                PACKAGING_TAB to "Packaging",
                4 to "Absensi"
            )
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(navTabs) { (tabId, label) ->
                    val selected = state.activeTab == tabId
                    Surface(
                        color = if (selected) PosColors.Brand else PosColors.NavyCard,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) PosColors.Gold else PosColors.OnNavy.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable { actions.onSwitchTab(tabId) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else PosColors.OnNavy,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Status printer struk
                item {
                    Surface(
                        color = PosColors.NavyCard,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, PosColors.OnNavy.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable(onClick = actions::onOpenPrinterSettings)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = PosColors.OnNavy,
                                modifier = Modifier.size(15.dp)
                            )
                            StatusDot(active = hasCust)
                            Text("Struk", style = MaterialTheme.typography.labelSmall, color = PosColors.OnNavy)
                        }
                    }
                }

                // Logout Pill
                item {
                    Surface(
                        color = Color(0xFF7F1D1D),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable(onClick = actions::onLogout)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ExitToApp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text("Keluar", style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusDot(active: Boolean) {
    Box(
        modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (active) Color(0xFF4ADE80) else PosColors.Amber)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierComposeScreen(
    state: PosUiStateHolder,
    actions: PosUiActions
) {
    val catData = state.catalog ?: return
    var showOptionsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PosColors.Canvas)
    ) {
        // Shift warning banner (compact single line)
        if (catData.activeSession == null) {
            Surface(color = PosColors.AmberSoft, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Shift kasir belum dibuka. Buka shift dahulu sebelum transaksi.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF92400E),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { actions.onSwitchTab(3) },
                        colors = ButtonDefaults.buttonColors(containerColor = PosColors.Amber, contentColor = Color.White),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Buka Shift", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 700.dp

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    CatalogPane(
                        state = state,
                        actions = actions,
                        modifier = Modifier.weight(0.58f).fillMaxHeight()
                    )
                    VerticalDivider(thickness = 1.dp, color = PosColors.Line)
                    CartPane(
                        state = state,
                        actions = actions,
                        onOpenOptions = { showOptionsSheet = true },
                        modifier = Modifier.weight(0.42f).fillMaxHeight()
                    )
                }
            } else {
                // Phone / Narrow Portrait: Swipeable HorizontalPager (Katalog <-> Keranjang)
                val pagerState = rememberPagerState(pageCount = { 2 })
                val scope = rememberCoroutineScope()
                val totalQty = state.cartItems.sumOf { it.quantity }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Segmented Switcher
                    Surface(color = PosColors.SurfaceSoft, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PosColors.Track)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MobilePagerTab(
                                label = "Katalog Menu",
                                selected = pagerState.currentPage == 0,
                                activeColor = PosColors.Navy,
                                modifier = Modifier.weight(1f)
                            ) { scope.launch { pagerState.animateScrollToPage(0) } }

                            MobilePagerTab(
                                label = "Keranjang (${PosUiKit.formatQty(totalQty)})",
                                selected = pagerState.currentPage == 1,
                                activeColor = PosColors.Brand,
                                modifier = Modifier.weight(1f)
                            ) { scope.launch { pagerState.animateScrollToPage(1) } }
                        }
                    }
                    HorizontalDivider(color = PosColors.Line)

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { page ->
                        if (page == 0) {
                            CatalogPane(state = state, actions = actions, modifier = Modifier.fillMaxSize())
                        } else {
                            CartPane(
                                state = state,
                                actions = actions,
                                onOpenOptions = { showOptionsSheet = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Sticky Floating Bar when on Catalog page
                    if (pagerState.currentPage == 0) {
                        Surface(
                            color = PosColors.Navy,
                            shadowElevation = 8.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { scope.launch { pagerState.animateScrollToPage(1) } }
                                ) {
                                    Text(
                                        if (state.cartItems.isEmpty()) "Keranjang kosong"
                                        else "${PosUiKit.formatQty(totalQty)} Item • ${PosUiKit.formatRupiah(state.cartCalc.grandTotal)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PosColors.OnNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Geser kiri atau ketuk untuk keranjang",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PosColors.OnNavy.copy(alpha = 0.7f)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = actions::onOpenCheckout,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PosColors.Gold,
                                        contentColor = PosColors.Navy
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Text("Bayar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Collapsible Order Options & Discounts Modal Bottom Sheet (keeps Cart clean & airy!)
    if (showOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PosColors.SurfaceSoft
        ) {
            OrderOptionsSheetContent(
                state = state,
                actions = actions,
                onDismiss = { showOptionsSheet = false }
            )
        }
    }
}

@Composable
private fun MobilePagerTab(
    label: String,
    selected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) activeColor else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier
            .height(38.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else PosColors.TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CatalogPane(
    state: PosUiStateHolder,
    actions: PosUiActions,
    modifier: Modifier = Modifier
) {
    val catData = state.catalog ?: return
    val q = state.productSearchQuery.trim().lowercase(Locale.US)
    val filtered = remember(catData.products, state.selectedCategoryId, q) {
        catData.products.filter { p ->
            (state.selectedCategoryId == null || p.categoryId == state.selectedCategoryId) &&
                (q.isEmpty() || p.name.lowercase(Locale.US).contains(q) || p.sku.lowercase(Locale.US).contains(q))
        }
    }
    val qtyByProductId = state.cartItems.groupBy { it.product.id }.mapValues { e -> e.value.sumOf { it.quantity } }
    var detailProduct by remember { mutableStateOf<PosProduct?>(null) }

    Column(
        modifier = modifier
            .background(PosColors.Canvas)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Search Bar
        OutlinedTextField(
            value = state.productSearchQuery,
            onValueChange = actions::onSearchProduct,
            placeholder = { Text("Cari menu atau SKU...", color = PosColors.TextSubtle, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PosColors.TextMuted, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (state.productSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { actions.onSearchProduct("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = PosColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = PosColors.PureWhite,
                unfocusedContainerColor = PosColors.SurfaceSoft,
                focusedBorderColor = PosColors.Brand,
                unfocusedBorderColor = PosColors.Line,
                focusedTextColor = PosColors.TextPrimary,
                unfocusedTextColor = PosColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        // Sales Type Pills
        if (catData.priceLevels.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(catData.priceLevels, key = { it.key }) { level ->
                    val active = state.selectedSalesType == level.key
                    Surface(
                        color = if (active) PosColors.Navy else PosColors.SurfaceSoft,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (active) PosColors.Navy else PosColors.Line),
                        modifier = Modifier
                            .height(32.dp)
                            .clickable { actions.onSelectSalesType(level.key) }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(
                                level.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = if (active) PosColors.OnNavy else PosColors.TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Category Filter Pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                CategoryChip("Semua", state.selectedCategoryId == null) { actions.onSelectCategory(null) }
            }
            items(catData.categories, key = { it.id }) { cat ->
                CategoryChip(cat.name, state.selectedCategoryId == cat.id) { actions.onSelectCategory(cat.id) }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Tidak ada menu yang cocok.", color = PosColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { product ->
                    val inCartQty = qtyByProductId[product.id] ?: 0.0
                    ProductTileCard(
                        product = product,
                        price = product.priceFor(state.selectedSalesType),
                        inCartQty = inCartQty,
                        onShowDetails = { detailProduct = product },
                        onClick = { actions.onAddProduct(product.id) }
                    )
                }
            }
        }
    }
    detailProduct?.let { product ->
        ProductDetailDialog(product, product.priceFor(state.selectedSalesType)) {
            detailProduct = null
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) PosColors.Brand else PosColors.PureWhite,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (selected) PosColors.Brand else PosColors.Line),
        modifier = Modifier
            .height(34.dp)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = if (selected) Color.White else PosColors.TextPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProductTileCard(
    product: PosProduct,
    price: Double,
    inCartQty: Double,
    onShowDetails: () -> Unit,
    onClick: () -> Unit
) {
    val active = inCartQty > 0
    Surface(
        color = if (active) Color(0xFFF3F9FD) else PosColors.PureWhite,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) PosColors.Brand else PosColors.Line
        ),
        shadowElevation = if (active) 2.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            product.imageUrl?.let { imageUrl ->
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PosColors.Line)
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    product.sku.ifBlank { "-" },
                    style = MaterialTheme.typography.labelSmall,
                    color = PosColors.TextSubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (active) {
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        color = PosColors.Brand,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            "x${PosUiKit.formatQty(inCartQty)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                product.name,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                color = PosColors.TextPrimary,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!product.description.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    product.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PosColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                PosUiKit.formatRupiah(price),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = PosColors.Brand
            )
            if (!product.description.isNullOrBlank() || !product.imageUrl.isNullOrBlank()) {
                TextButton(onClick = onShowDetails) {
                    Text("Lihat detail")
                }
            }
        }
    }
}

@Composable
private fun ProductDetailDialog(product: PosProduct, price: Double, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            color = PosColors.PureWhite,
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        product.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        color = PosColors.TextPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup detail")
                    }
                }
                Text(
                    PosUiKit.formatRupiah(price),
                    style = MaterialTheme.typography.titleMedium,
                    color = PosColors.Brand
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    product.imageUrl?.let { imageUrl ->
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = product.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(184.dp)
                        )
                    }
                    if (!product.description.isNullOrBlank()) {
                        Text(
                            product.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = PosColors.TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartPane(
    state: PosUiStateHolder,
    actions: PosUiActions,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val catData = state.catalog
    val isOnlineSalesType = catData?.onlineSalesTypes?.contains(state.selectedSalesType) == true
    val salesTypeLabel = catData?.priceLevels?.firstOrNull { it.key == state.selectedSalesType }?.label
        ?: state.selectedSalesType
    val lockedMethodName = if (isOnlineSalesType) {
        val mappedId = catData?.salesTypePaymentMap?.get(state.selectedSalesType)
        mappedId?.let { id -> catData?.paymentMethods?.firstOrNull { it.id == id }?.name }
    } else null

    val activeOptionCount = listOfNotNull(
        state.customerName.ifBlank { null },
        state.selectedCustomer,
        state.selectedPromotion,
        state.appliedVoucher,
        if (state.manualDiscountType != "none" && state.manualDiscountValue > 0) "dpos" else null
    ).size

    val summaryChipText = buildString {
        if (isOnlineSalesType) {
            append("Online Food • $salesTypeLabel")
        } else {
            append(salesTypeLabel)
        }
        append(" • ")
        append(
            state.customerName.ifBlank { "Tanpa nama" }
        )
        state.selectedCustomer?.let { append(" • ${it.name}") }
    }

    Column(
        modifier = modifier
            .background(PosColors.SurfaceSoft)
            .padding(12.dp)
    ) {
        // Ringkasan opsi: nama, member, promo, voucher, dPOS
        Surface(
            color = PosColors.PureWhite,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, PosColors.Line),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenOptions)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        summaryChipText,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = PosColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val promoHints = buildList {
                        lockedMethodName?.let { add("Bayar dikunci: $it") }
                        state.selectedPromotion?.let { add("Promo: ${it.name}") }
                        state.appliedVoucher?.let { add("Voucher: ${it.code}") }
                        if (state.manualDiscountType != "none" && state.manualDiscountValue > 0) add("Diskon dPOS")
                    }
                    Text(
                        if (promoHints.isNotEmpty()) promoHints.joinToString(" • ")
                        else "Ketuk untuk ubah Nama, Member, Promo & Voucher",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (promoHints.isNotEmpty()) PosColors.JadeGreen else PosColors.TextSubtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeOptionCount > 0) {
                    Surface(color = PosColors.BrandSoft, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            "$activeOptionCount aktif",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF003B5C),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Opsi", tint = PosColors.TextMuted)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Spacious Cart Items List (takes majority of panel!)
        if (state.cartItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.ShoppingCart,
                        contentDescription = null,
                        tint = PosColors.Line,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Keranjang kosong",
                        style = MaterialTheme.typography.titleMedium,
                        color = PosColors.TextMuted
                    )
                    Text(
                        "Pilih menu di katalog untuk mulai order",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PosColors.TextSubtle
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(state.cartItems) { idx, item ->
                    CartItemRowCard(
                        item = item,
                        onDecrement = { actions.onDecrementCart(idx) },
                        onIncrement = { actions.onIncrementCart(idx) },
                        onDetail = { actions.onOpenCartItemDetail(idx) }
                    )
                }
            }
        }

        HorizontalDivider(color = PosColors.Line, modifier = Modifier.padding(vertical = 8.dp))

        // Compact Totals Summary
        val calc = state.cartCalc
        SummaryLine("Subtotal", PosUiKit.formatRupiah(calc.subtotal), PosColors.TextMuted, false)
        if (calc.globalDiscount > 0) {
            SummaryLine("Diskon", "-${PosUiKit.formatRupiah(calc.globalDiscount)}", PosColors.JadeGreen, false)
        }
        if (calc.serviceCharge > 0) {
            SummaryLine("Service", PosUiKit.formatRupiah(calc.serviceCharge), PosColors.TextMuted, false)
        }
        if (calc.taxAmount > 0) {
            SummaryLine("Pajak / PB1", PosUiKit.formatRupiah(calc.taxAmount), PosColors.TextMuted, false)
        }
        Spacer(Modifier.height(4.dp))
        SummaryLine("TOTAL", PosUiKit.formatRupiah(calc.grandTotal), PosColors.Brand, true)

        Spacer(Modifier.height(10.dp))

        // Primary Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = actions::onOpenCheckout,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PosColors.Navy,
                    contentColor = PosColors.OnNavy
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Text(
                    if (state.cartItems.isEmpty()) "Bayar"
                    else "Bayar • ${PosUiKit.formatRupiah(calc.grandTotal)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CartItemRowCard(
    item: CartItem,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onDetail: () -> Unit
) {
    Surface(
        color = PosColors.PureWhite,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PosColors.Line),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.product.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = PosColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        PosUiKit.formatRupiah(item.unitPrice) + " / item",
                        style = MaterialTheme.typography.labelSmall,
                        color = PosColors.TextSubtle
                    )
                    if (item.notes.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.notes,
                            style = MaterialTheme.typography.labelSmall,
                            color = PosColors.Brand,
                            maxLines = 2
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    PosUiKit.formatRupiah(item.lineTotal),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = PosColors.TextPrimary
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Stepper - / qty / +
                Surface(
                    color = PosColors.Track,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(34.dp).clickable(onClick = onDecrement)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("-", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PosColors.TextPrimary)
                    }
                }
                Text(
                    PosUiKit.formatQty(item.quantity),
                    style = MaterialTheme.typography.labelLarge,
                    color = PosColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
                Surface(
                    color = PosColors.Brand,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(34.dp).clickable(onClick = onIncrement)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(Modifier.weight(1f))

                Surface(
                    color = PosColors.SurfaceSoft,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, PosColors.Line),
                    modifier = Modifier.height(34.dp).clickable(onClick = onDetail)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = PosColors.TextMuted, modifier = Modifier.size(14.dp))
                        Text("Catatan", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, color: Color, isGrandTotal: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = if (isGrandTotal) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (isGrandTotal) FontWeight.Bold else FontWeight.Normal,
            color = color
        )
        Text(
            value,
            style = if (isGrandTotal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun OrderOptionsSheetContent(
    state: PosUiStateHolder,
    actions: PosUiActions,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Opsi Order, Member & Potongan", style = MaterialTheme.typography.titleLarge, color = PosColors.TextPrimary)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = PosColors.TextMuted)
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("NAMA PELANGGAN", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = state.customerName,
            onValueChange = actions::onCustomerNameChange,
            label = { Text("Nama Pelanggan (Opsional)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(14.dp))
        Text("MEMBER & LOYALTY", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = actions::onPickMember,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Text(
                    state.selectedCustomer?.let { "Member: ${it.name} (${it.loyaltyPoints} pts)" } ?: "Pilih Member / Loyalty",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (state.selectedCustomer != null) {
                OutlinedButton(
                    onClick = actions::onClearMember,
                    border = BorderStroke(1.dp, PosColors.Crimson),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PosColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(46.dp)
                ) { Text("Hapus") }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("PROMO, VOUCHER & DISKON", style = MaterialTheme.typography.labelSmall, color = PosColors.TextMuted)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = actions::onPickPromotion,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(44.dp)
            ) { Text("Promo", fontSize = 12.sp, maxLines = 1) }

            OutlinedButton(
                onClick = actions::onPickVoucher,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(44.dp)
            ) { Text("Voucher", fontSize = 12.sp, maxLines = 1) }

            OutlinedButton(
                onClick = actions::onOpenManualDiscount,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(44.dp)
            ) { Text("Diskon dPOS", fontSize = 12.sp, maxLines = 1) }
        }

        // Active discount chips with quick remove
        Spacer(Modifier.height(8.dp))
        state.selectedPromotion?.let { pr ->
            ActiveFilterChip("Promo: ${pr.name}", PosColors.JadeSoft, Color(0xFF065F46), actions::onClearPromotion)
        }
        state.appliedVoucher?.let { v ->
            ActiveFilterChip("Voucher: ${v.code}", PosColors.AmberSoft, Color(0xFF92400E), actions::onClearVoucher)
        }
        if (state.manualDiscountType != "none" && state.manualDiscountValue > 0.0) {
            val dLabel = if (state.manualDiscountType == "percentage") "${state.manualDiscountValue}%" else PosUiKit.formatRupiah(state.manualDiscountValue)
            ActiveFilterChip("Diskon dPOS: $dLabel (${state.manualDiscountReason})", PosColors.CrimsonSoft, Color(0xFF991B1B), actions::onClearManualDiscount)
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = PosColors.Navy, contentColor = PosColors.OnNavy),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Selesai", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ActiveFilterChip(label: String, bg: Color, fg: Color, onRemove: () -> Unit) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.padding(bottom = 6.dp).clickable(onClick = onRemove)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), color = fg)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = fg, modifier = Modifier.size(14.dp))
        }
    }
}
