package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.BookImageUtils
import com.example.ai.ExtractedBookInfo
import com.example.data.Book
import com.example.data.BookCategory
import com.example.data.BookOrder
import com.example.data.CoverPalette
import com.example.data.CsvCatalogLoader
import com.example.data.OrderStatus
import com.example.data.PaymentSettings
import com.example.data.StoreConfig
import com.example.data.UiState
import com.example.data.formatUzs
import com.example.ui.components.BookCoverArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AdminTab(val label: String) {
    ORDERS("Buyurtmalar"),
    BOOKS("Kitoblar"),
    STORE("Sozlamalar")
}

private enum class AdminOrderFilter(val label: String) {
    ALL("Barchasi"),
    NEW("Chek / Yangi"),
    ACTIVE("Jarayonda"),
    DONE("Yakunlangan")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    adminOrdersState: UiState<List<BookOrder>>,
    booksState: UiState<List<Book>>,
    cloudBookCount: Int,
    storeConfig: StoreConfig,
    paymentSettings: PaymentSettings,
    isActionBusy: Boolean,
    aiExtractionState: UiState<ExtractedBookInfo>?,
    onAnalyzeCoverWithAi: (Bitmap) -> Unit,
    onClearAiState: () -> Unit,
    onSyncBundledCsv: () -> Unit,
    onImportCustomCsv: (List<Book>) -> Unit,
    onUploadBookCover: (Book, ByteArray) -> Unit,
    onAddBook: (
        title: String,
        author: String,
        publisher: String,
        category: BookCategory,
        description: String,
        priceUzs: Long,
        pages: Long,
        publishYear: Long,
        language: String,
        isbn: String,
        stockCount: Long,
        coverPalette: CoverPalette,
        featured: Boolean,
        imageBytes: ByteArray?,
        onDone: () -> Unit
    ) -> Unit,
    onUpdateBook: (Book, ByteArray?, () -> Unit) -> Unit,
    onToggleBookActive: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onConfirmPayment: (BookOrder, () -> Unit) -> Unit,
    onRejectReceipt: (BookOrder, String, () -> Unit) -> Unit,
    onUpdateOrder: (
        order: BookOrder,
        nextStatus: OrderStatus,
        trekCode: String,
        postalFeeUzs: Long,
        courierName: String,
        courierPhone: String,
        estimatedDelivery: String,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    onSaveStoreConfig: (StoreConfig) -> Unit,
    onSavePaymentSettings: (cardNumber: String, cardHolder: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(AdminTab.ORDERS) }
    var editingOrder by remember { mutableStateOf<BookOrder?>(null) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var showCreateBookSheet by remember { mutableStateOf(false) }
    var bookToDelete by remember { mutableStateOf<Book?>(null) }
    var quickCoverTargetBook by remember { mutableStateOf<Book?>(null) }
    var showQuickCoverSourceDialog by remember { mutableStateOf<Book?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val parsed = CsvCatalogLoader.loadFromUri(context, uri)
            onImportCustomCsv(parsed)
        }
    }

    val quickGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = quickCoverTargetBook
        if (uri != null && target != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    BookImageUtils.compressJpegBytes(context, uri, maxDim = 1280, quality = 82)
                }
                if (bytes != null) {
                    onUploadBookCover(target, bytes)
                }
                quickCoverTargetBook = null
            }
        }
    }

    val quickCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val target = quickCoverTargetBook
        val camUri = pendingCameraUri
        if (success && target != null && camUri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    BookImageUtils.compressJpegBytes(context, camUri, maxDim = 1280, quality = 82)
                }
                if (bytes != null) {
                    onUploadBookCover(target, bytes)
                }
                quickCoverTargetBook = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            AdminTab.entries.forEachIndexed { index, tab ->
                SegmentedButton(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = AdminTab.entries.size),
                    modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                ) {
                    Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        when (selectedTab) {
            AdminTab.ORDERS -> AdminOrdersSection(
                ordersState = adminOrdersState,
                onSelectOrder = { editingOrder = it }
            )
            AdminTab.BOOKS -> AdminBooksSection(
                booksState = booksState,
                cloudBookCount = cloudBookCount,
                isBusy = isActionBusy,
                onSyncBundledCsv = onSyncBundledCsv,
                onPickCsvClick = {
                    csvPickerLauncher.launch(arrayOf("text/*", "text/csv", "application/csv"))
                },
                onAddClick = {
                    onClearAiState()
                    showCreateBookSheet = true
                },
                onQuickCoverClick = { book -> showQuickCoverSourceDialog = book },
                onEditClick = { book ->
                    onClearAiState()
                    editingBook = book
                },
                onToggleActive = onToggleBookActive,
                onDeleteClick = { bookToDelete = it }
            )
            AdminTab.STORE -> AdminStoreAndPaymentSection(
                storeConfig = storeConfig,
                paymentSettings = paymentSettings,
                isBusy = isActionBusy,
                onSaveStoreConfig = onSaveStoreConfig,
                onSavePaymentSettings = onSavePaymentSettings
            )
        }
    }

    editingOrder?.let { order ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingOrder = null },
            sheetState = sheetState
        ) {
            AdminOrderActionSheet(
                order = order,
                isBusy = isActionBusy,
                onConfirmPayment = {
                    onConfirmPayment(order) { editingOrder = null }
                },
                onRejectReceipt = { reason ->
                    onRejectReceipt(order, reason) { editingOrder = null }
                },
                onApply = { nextStatus, trek, fee, courier, phone, eta, note ->
                    onUpdateOrder(order, nextStatus, trek, fee, courier, phone, eta, note) {
                        editingOrder = null
                    }
                },
                onClose = { editingOrder = null }
            )
        }
    }

    if (showCreateBookSheet || editingBook != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showCreateBookSheet = false
                editingBook = null
            },
            sheetState = sheetState
        ) {
            AdminBookFormSheet(
                initialBook = editingBook,
                isBusy = isActionBusy,
                aiExtractionState = aiExtractionState,
                onAnalyzeCoverWithAi = onAnalyzeCoverWithAi,
                onClearAiState = onClearAiState,
                onSaveNew = { title, author, publisher, cat, desc, price, pages, year, lang, isbn, stock, palette, featured, imageBytes ->
                    onAddBook(title, author, publisher, cat, desc, price, pages, year, lang, isbn, stock, palette, featured, imageBytes) {
                        showCreateBookSheet = false
                    }
                },
                onUpdateExisting = { updated, imageBytes ->
                    onUpdateBook(updated, imageBytes) {
                        editingBook = null
                    }
                },
                onCancel = {
                    showCreateBookSheet = false
                    editingBook = null
                }
            )
        }
    }

    showQuickCoverSourceDialog?.let { targetBook ->
        AlertDialog(
            onDismissRequest = { showQuickCoverSourceDialog = null },
            title = { Text("Muqova rasmini yuklash") },
            text = { Text("«${targetBook.title}» uchun kamera yoki galereyadan rasm tanlang.") },
            confirmButton = {
                Button(
                    onClick = {
                        quickCoverTargetBook = targetBook
                        showQuickCoverSourceDialog = null
                        val uri = createCameraCaptureUri(context)
                        pendingCameraUri = uri
                        quickCameraLauncher.launch(uri)
                    }
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Kamera")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showQuickCoverSourceDialog = null }) {
                        Text("Yopish")
                    }
                    FilledTonalButton(
                        onClick = {
                            quickCoverTargetBook = targetBook
                            showQuickCoverSourceDialog = null
                            quickGalleryPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galereya")
                    }
                }
            }
        )
    }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("Kitobni oʻchirish") },
            text = { Text("«${book.title}» katalogdan butunlay oʻchirilsinmi?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBook(book)
                        bookToDelete = null
                    }
                ) {
                    Text("Oʻchirish")
                }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) {
                    Text("Bekor qilish")
                }
            }
        )
    }
}

@Composable
private fun AdminOrdersSection(
    ordersState: UiState<List<BookOrder>>,
    onSelectOrder: (BookOrder) -> Unit
) {
    var filter by remember { mutableStateOf(AdminOrderFilter.ALL) }

    when (ordersState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(ordersState.message, color = MaterialTheme.colorScheme.error)
        }
        is UiState.Success -> {
            val orders = ordersState.data
            val newCount = orders.count {
                it.statusEnum() == OrderStatus.PENDING || it.statusEnum() == OrderStatus.PAYMENT_REVIEW
            }
            val activeCount = orders.count {
                it.statusEnum() in listOf(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.ON_THE_WAY)
            }
            val doneCount = orders.count {
                it.statusEnum().isTerminal() || it.statusEnum() == OrderStatus.REJECTED
            }

            val filtered = remember(orders, filter) {
                orders.filter { order ->
                    when (filter) {
                        AdminOrderFilter.ALL -> true
                        AdminOrderFilter.NEW -> order.statusEnum() in listOf(OrderStatus.PENDING, OrderStatus.PAYMENT_REVIEW)
                        AdminOrderFilter.ACTIVE -> order.statusEnum() in listOf(
                            OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.ON_THE_WAY
                        )
                        AdminOrderFilter.DONE -> order.statusEnum().isTerminal() || order.statusEnum() == OrderStatus.REJECTED
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiCard("Tekshiruvda", "$newCount", Modifier.weight(1f))
                        AdminKpiCard("Jarayonda", "$activeCount", Modifier.weight(1f))
                        AdminKpiCard("Yakunlangan", "$doneCount", Modifier.weight(1f))
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AdminOrderFilter.entries) { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text(f.label) }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(8.dp))
                                Text("Ushbu boʻlimda buyurtmalar yoʻq", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { order ->
                        Card(
                            onClick = { onSelectOrder(order) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${order.orderCode} • ${order.recipientName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = order.statusEnum().label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${order.phone} • ${order.deliveryEnum().label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${order.effectiveLocationLabel()}, ${order.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (order.receiptUrl.isNotBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Chek mavjud",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    val trackCode = order.effectiveTrackingCode()
                                    if (trackCode.isNotBlank()) {
                                        Text(
                                            text = "Trek: $trackCode",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${order.itemCount} ta kitob • ${order.source}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatUzs(order.totalUzs),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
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
private fun AdminKpiCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AdminBooksSection(
    booksState: UiState<List<Book>>,
    cloudBookCount: Int,
    isBusy: Boolean,
    onSyncBundledCsv: () -> Unit,
    onPickCsvClick: () -> Unit,
    onAddClick: () -> Unit,
    onQuickCoverClick: (Book) -> Unit,
    onEditClick: (Book) -> Unit,
    onToggleActive: (Book) -> Unit,
    onDeleteClick: (Book) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var onlyMissingCovers by remember { mutableStateOf(false) }

    val allBooks = (booksState as? UiState.Success)?.data ?: emptyList()
    val missingCoversCount = remember(allBooks) { allBooks.count { it.imageUrl.isBlank() } }

    val filtered = remember(allBooks, query, onlyMissingCovers) {
        val q = query.trim().lowercase()
        allBooks.filter { book ->
            val matchesCover = !onlyMissingCovers || book.imageUrl.isBlank()
            val matchesQuery = q.isEmpty() ||
                book.title.lowercase().contains(q) ||
                book.author.lowercase().contains(q) ||
                book.publisher.lowercase().contains(q) ||
                book.categoryEnum().label.lowercase().contains(q)
            matchesCover && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Raqamli kitoblar bazasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Bulutli: $cloudBookCount ta • Rasmsiz: $missingCoversCount ta",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncBundledCsv,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("admin_sync_csv_button")
                        ) {
                            Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV sinxronlash", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onPickCsvClick,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("admin_upload_csv_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV yuklash", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(
                        onClick = onAddClick,
                        modifier = Modifier.fillMaxWidth().testTag("admin_add_book_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Yangi kitob qoʻshish (AI + Kamera)")
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Ombor ichidan qidirish…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                FilterChip(
                    selected = onlyMissingCovers,
                    onClick = { onlyMissingCovers = !onlyMissingCovers },
                    label = { Text("Rasmsiz kitoblar ($missingCoversCount)") },
                    leadingIcon = {
                        Icon(Icons.Filled.ImageNotSupported, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("admin_filter_missing_covers")
                )
            }
        }

        items(filtered, key = { it.id }) { book ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BookCoverArt(
                        title = book.title,
                        author = book.displayAuthor(),
                        palette = book.paletteEnum(),
                        compact = true,
                        imageUrl = book.imageUrl,
                        publisher = book.publisher,
                        categoryLabel = book.categoryEnum().label,
                        modifier = Modifier.size(width = 48.dp, height = 68.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${book.displayAuthor()} • ${book.displayBadgeLabel()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatUzs(book.priceUzs)} • Zaxira: ${book.stockCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { onQuickCoverClick(book) }) {
                        Icon(
                            Icons.Filled.AddAPhoto,
                            contentDescription = "Rasm yuklash",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Switch(
                        checked = book.active,
                        onCheckedChange = { onToggleActive(book) }
                    )
                    IconButton(onClick = { onEditClick(book) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Tahrirlash")
                    }
                    IconButton(onClick = { onDeleteClick(book) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Oʻchirish", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStoreAndPaymentSection(
    storeConfig: StoreConfig,
    paymentSettings: PaymentSettings,
    isBusy: Boolean,
    onSaveStoreConfig: (StoreConfig) -> Unit,
    onSavePaymentSettings: (cardNumber: String, cardHolder: String) -> Unit
) {
    var cardNumber by remember(paymentSettings) { mutableStateOf(paymentSettings.cardNumber) }
    var cardHolder by remember(paymentSettings) { mutableStateOf(paymentSettings.cardHolder) }

    var storeName by remember(storeConfig) { mutableStateOf(storeConfig.storeName) }
    var botUsername by remember(storeConfig) { mutableStateOf(storeConfig.botUsername) }
    var phone by remember(storeConfig) { mutableStateOf(storeConfig.phone) }
    var pickupAddress by remember(storeConfig) { mutableStateOf(storeConfig.pickupAddress) }
    var announcement by remember(storeConfig) { mutableStateOf(storeConfig.announcement) }

    LaunchedEffect(paymentSettings) {
        if (paymentSettings.cardNumber.isNotBlank()) cardNumber = paymentSettings.cardNumber
        if (paymentSettings.cardHolder.isNotBlank()) cardHolder = paymentSettings.cardHolder
    }
    LaunchedEffect(storeConfig) {
        storeName = storeConfig.storeName
        botUsername = storeConfig.botUsername
        phone = storeConfig.phone
        pickupAddress = storeConfig.pickupAddress
        announcement = storeConfig.announcement
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Payment Settings Card (settings/payment)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Toʻlov sozlamalari (settings/payment)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Mijozlar oldindan toʻlov qilganda koʻrinadigan karta raqami va egasini shu yerdan kodga tegmasdan almashtiring.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = cardNumber,
                    onValueChange = { cardNumber = it },
                    label = { Text("Karta raqami *") },
                    placeholder = { Text("8600 0000 0000 0000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_card_number_input")
                )
                OutlinedTextField(
                    value = cardHolder,
                    onValueChange = { cardHolder = it },
                    label = { Text("Karta egasi *") },
                    placeholder = { Text("Abdurashid Baxtiyorov") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_card_holder_input")
                )
                Button(
                    onClick = { onSavePaymentSettings(cardNumber, cardHolder) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_payment_button")
                ) {
                    Text("Karta sozlamalarini saqlash")
                }
            }
        }

        HorizontalDivider()

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Doʻkon va Telegram bot sozlamalari", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        OutlinedTextField(
            value = storeName,
            onValueChange = { storeName = it },
            label = { Text("Doʻkon nomi") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = botUsername,
            onValueChange = { botUsername = it },
            label = { Text("Telegram bot @username") },
            placeholder = { Text("@iqroquvakitoblarbot") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Bogʻlanish telefoni") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pickupAddress,
            onValueChange = { pickupAddress = it },
            label = { Text("Doʻkon manzili") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = announcement,
            onValueChange = { announcement = it },
            label = { Text("Katalog eʼloni (ixtiyoriy)") },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                onSaveStoreConfig(
                    storeConfig.copy(
                        storeName = storeName,
                        botUsername = botUsername,
                        phone = phone,
                        pickupAddress = pickupAddress,
                        announcement = announcement
                    )
                )
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_config_button")
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            } else {
                Text("Doʻkon sozlamalarini saqlash")
            }
        }
    }
}
