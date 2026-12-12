package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.ai.BookImageUtils
import com.example.ai.ExtractedBookInfo
import com.example.data.Book
import com.example.data.BookCategory
import com.example.data.BookOrder
import com.example.data.CoverPalette
import com.example.data.OrderStatus
import com.example.data.UiState
import com.example.data.formatUzs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun createCameraCaptureUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@Composable
fun AdminOrderActionSheet(
    order: BookOrder,
    isBusy: Boolean,
    onConfirmPayment: () -> Unit,
    onRejectReceipt: (reason: String) -> Unit,
    onApply: (
        nextStatus: OrderStatus,
        trekCode: String,
        postalFeeUzs: Long,
        courierName: String,
        courierPhone: String,
        estimatedDelivery: String,
        note: String
    ) -> Unit,
    onClose: () -> Unit
) {
    val currentStatus = order.statusEnum()
    val allowedNextStatuses = remember(currentStatus) {
        when (currentStatus) {
            OrderStatus.PENDING, OrderStatus.PAYMENT_REVIEW -> listOf(
                OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.ON_THE_WAY, OrderStatus.CANCELLED
            )
            OrderStatus.REJECTED -> listOf(
                OrderStatus.CANCELLED
            )
            OrderStatus.CONFIRMED -> listOf(
                OrderStatus.PREPARING, OrderStatus.ON_THE_WAY, OrderStatus.DELIVERED, OrderStatus.CANCELLED
            )
            OrderStatus.PREPARING -> listOf(
                OrderStatus.ON_THE_WAY, OrderStatus.DELIVERED, OrderStatus.CANCELLED
            )
            OrderStatus.ON_THE_WAY -> listOf(
                OrderStatus.DELIVERED, OrderStatus.CANCELLED
            )
            OrderStatus.DELIVERED, OrderStatus.CANCELLED -> emptyList()
        }
    }

    var selectedStatus by remember(order) {
        mutableStateOf(allowedNextStatuses.firstOrNull() ?: currentStatus)
    }
    var trekCode by remember(order) { mutableStateOf(order.effectiveTrackingCode()) }
    var postalFeeText by remember(order) {
        mutableStateOf(if (order.postalFeeUzs > 0L) order.postalFeeUzs.toString() else "")
    }
    var courierName by remember(order) { mutableStateOf(order.courierName) }
    var courierPhone by remember(order) { mutableStateOf(order.courierPhone) }
    var eta by remember(order) { mutableStateOf(order.estimatedDelivery) }
    var note by remember { mutableStateOf("") }

    var showZoomReceipt by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectReason by remember { mutableStateOf("Chekda summa yoki sana koʻrinmayapti") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Buyurtma ${order.orderCode}",
            style = MaterialTheme.typography.headlineSmall
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${order.recipientName} • ${order.phone}", style = MaterialTheme.typography.titleSmall)
                Text("${order.deliveryEnum().label} • ${order.effectiveLocationLabel()}, ${order.address}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                order.decodedItems().forEach { line ->
                    Text("• ${line.title} × ${line.quantity} (${formatUzs(line.priceUzs * line.quantity)})", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "Jami: ${formatUzs(order.totalUzs)} (${order.paymentEnum().label})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Receipt Preview + Zoom + Payment Approve / Reject Controls
        if (order.receiptUrl.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Yuklangan toʻlov cheki", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showZoomReceipt = true }) {
                            Icon(Icons.Filled.ZoomIn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Kattalashtirish")
                        }
                    }
                    val receiptModel = remember(order.receiptUrl) { BookImageUtils.decodeImageModel(order.receiptUrl) }
                    AsyncImage(
                        model = receiptModel,
                        contentDescription = "Toʻlov cheki",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showZoomReceipt = true }
                    )

                    if (currentStatus == OrderStatus.PAYMENT_REVIEW || currentStatus == OrderStatus.PENDING) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onConfirmPayment,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_confirm_payment_button")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tasdiqlash")
                            }
                            OutlinedButton(
                                onClick = { showRejectDialog = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_reject_receipt_button")
                            ) {
                                Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Rad etish")
                            }
                        }
                    }
                }
            }
        } else if (currentStatus == OrderStatus.PENDING) {
            Button(
                onClick = onConfirmPayment,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Buyurtmani tasdiqlash va zaxirani kamaytirish")
            }
        }

        if (allowedNextStatuses.isEmpty()) {
            Text(
                text = "Ushbu buyurtma yakuniy holatda (${currentStatus.label}).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text("Keyingi holatni tanlang", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(allowedNextStatuses) { status ->
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { selectedStatus = status },
                        label = { Text(status.label) }
                    )
                }
            }

            OutlinedTextField(
                value = trekCode,
                onValueChange = { trekCode = it },
                label = { Text("Pochta trek-kodi (BTS / EMU / UzPost)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = postalFeeText,
                onValueChange = { postalFeeText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Pochta / shafyor xizmat haqi (soʻm)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = courierName,
                    onValueChange = { courierName = it },
                    label = { Text("Shafyor / Pochta") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = courierPhone,
                    onValueChange = { courierPhone = it },
                    label = { Text("Tel raqami") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = eta,
                onValueChange = { eta = it },
                label = { Text("Yetkazish muddati") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Mijozga izoh (ixtiyoriy)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val postalFee = postalFeeText.toLongOrNull() ?: 0L
                    onApply(selectedStatus, trekCode, postalFee, courierName, courierPhone, eta, note)
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text("Holatni saqlash (${selectedStatus.label})")
                }
            }
        }

        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Yopish")
        }
    }

    if (showZoomReceipt && order.receiptUrl.isNotBlank()) {
        var scale by remember { mutableFloatStateOf(1f) }
        Dialog(
            onDismissRequest = { showZoomReceipt = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
            ) {
                val zoomModel = remember(order.receiptUrl) { BookImageUtils.decodeImageModel(order.receiptUrl) }
                AsyncImage(
                    model = zoomModel,
                    contentDescription = "Kattalashtirilgan chek",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 4f)
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale
                        )
                )
                IconButton(
                    onClick = { showZoomReceipt = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Yopish", tint = Color.White)
                }
            }
        }
    }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Chekni rad etish sababi") },
            text = {
                OutlinedTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    label = { Text("Sababini yozing") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRejectDialog = false
                        onRejectReceipt(rejectReason)
                    }
                ) {
                    Text("Rad etish")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) {
                    Text("Bekor qilish")
                }
            }
        )
    }
}

@Composable
fun AdminBookFormSheet(
    initialBook: Book?,
    isBusy: Boolean,
    aiExtractionState: UiState<ExtractedBookInfo>?,
    onAnalyzeCoverWithAi: (Bitmap) -> Unit,
    onClearAiState: () -> Unit,
    onSaveNew: (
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
        imageBytes: ByteArray?
    ) -> Unit,
    onUpdateExisting: (Book, ByteArray?) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(initialBook) { mutableStateOf(initialBook?.title ?: "") }
    var author by remember(initialBook) { mutableStateOf(initialBook?.author ?: "") }
    var publisher by remember(initialBook) { mutableStateOf(initialBook?.publisher ?: "") }
    var category by remember(initialBook) { mutableStateOf(initialBook?.categoryEnum() ?: BookCategory.DINIY) }
    var priceText by remember(initialBook) { mutableStateOf((initialBook?.priceUzs ?: 50000L).toString()) }
    var stockText by remember(initialBook) { mutableStateOf((initialBook?.stockCount ?: 10L).toString()) }
    var pagesText by remember(initialBook) { mutableStateOf((initialBook?.pages ?: 0L).toString()) }
    var yearText by remember(initialBook) { mutableStateOf((initialBook?.publishYear ?: 2024L).toString()) }
    var language by remember(initialBook) { mutableStateOf(initialBook?.language ?: "Oʻzbekcha") }
    var isbn by remember(initialBook) { mutableStateOf(initialBook?.isbn ?: "") }
    var description by remember(initialBook) { mutableStateOf(initialBook?.description ?: "") }
    var palette by remember(initialBook) { mutableStateOf(initialBook?.paletteEnum() ?: CoverPalette.ORANGE) }
    var active by remember(initialBook) { mutableStateOf(initialBook?.active ?: true) }
    var featured by remember(initialBook) { mutableStateOf(initialBook?.featured ?: false) }
    var pickedCoverUri by remember(initialBook) { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isProcessingImage by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(aiExtractionState) {
        if (aiExtractionState is UiState.Success) {
            val info = aiExtractionState.data
            if (info.title.isNotBlank()) title = info.title
            if (info.author.isNotBlank()) author = info.author
            if (info.publisher.isNotBlank()) publisher = info.publisher
            if (info.priceUzs != null && info.priceUzs >= 1000L) {
                priceText = info.priceUzs.toString()
            }
            onClearAiState()
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedCoverUri = uri
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraUri != null) {
            pickedCoverUri = pendingCameraUri
        }
    }

    val previewModel: Any? = pickedCoverUri ?: remember(initialBook?.imageUrl) {
        BookImageUtils.decodeImageModel(initialBook?.imageUrl)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (initialBook == null) "Yangi kitob qoʻshish" else "Kitobni tahrirlash",
            style = MaterialTheme.typography.headlineSmall
        )

        // Cover Photo Upload + AI OCR Block
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Kitob muqovasi va AI kiritish", style = MaterialTheme.typography.titleSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (previewModel != null) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = "Muqova",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 72.dp, height = 100.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(width = 72.dp, height = 100.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Rasmsiz", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    val uri = createCameraCaptureUri(context)
                                    pendingCameraUri = uri
                                    cameraLauncher.launch(uri)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Kamera", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    galleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Galereya", maxLines = 1)
                            }
                        }

                        if (pickedCoverUri != null) {
                            val aiBusy = aiExtractionState is UiState.Loading
                            Button(
                                onClick = {
                                    val uri = pickedCoverUri ?: return@Button
                                    scope.launch {
                                        val bmp = withContext(Dispatchers.IO) {
                                            BookImageUtils.decodeScaledBitmap(context, uri, maxDim = 1024)
                                        }
                                        if (bmp != null) {
                                            onAnalyzeCoverWithAi(bmp)
                                        } else {
                                            validationError = "Rasmni oʻqib boʻlmadi"
                                        }
                                    }
                                },
                                enabled = !aiBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_fill_from_cover_button")
                            ) {
                                if (aiBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("AI tahlil qilmoqda…")
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("AI bilan muqovadan toʻldirish")
                                }
                            }
                        }
                    }
                }
                if (aiExtractionState is UiState.Error) {
                    Text(
                        text = aiExtractionState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Kitob nomi *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = author,
            onValueChange = { author = it },
            label = { Text("Muallif (ixtiyoriy)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = publisher,
            onValueChange = { publisher = it },
            label = { Text("Nashriyot (ixtiyoriy)") },
            placeholder = { Text("Masalan: Hilol-Nashr, Asaxiy Books") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Boʻlim", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BookCategory.catalogCategories) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Narxi (soʻm) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = stockText,
                onValueChange = { stockText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Zaxira") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = pagesText,
                onValueChange = { pagesText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Sahifa") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = yearText,
                onValueChange = { yearText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Yil") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = language,
                onValueChange = { language = it },
                label = { Text("Til") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = isbn,
                onValueChange = { isbn = it },
                label = { Text("ISBN") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Tavsif") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Sotuvda koʻrsatish (Faol)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = active, onCheckedChange = { active = it })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tavsiya etilgan (Tanlangan)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = featured, onCheckedChange = { featured = it })
        }

        if (validationError != null) {
            Text(validationError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("Bekor qilish")
            }
            Button(
                onClick = {
                    val price = priceText.toLongOrNull() ?: 0L
                    val stock = stockText.toLongOrNull() ?: 10L
                    val pages = pagesText.toLongOrNull() ?: 0L
                    val year = (yearText.toLongOrNull() ?: 2024L).coerceIn(1900L, 2030L)
                    when {
                        title.trim().length < 2 -> validationError = "Kitob nomini kiriting (kamida 2 belgi)"
                        price < 1000L -> validationError = "Narx kamida 1 000 soʻm boʻlishi kerak"
                        else -> {
                            validationError = null
                            val uriToUpload = pickedCoverUri
                            if (uriToUpload != null) {
                                isProcessingImage = true
                                scope.launch {
                                    val bytes = withContext(Dispatchers.IO) {
                                        BookImageUtils.compressJpegBytes(context, uriToUpload, maxDim = 1280, quality = 82)
                                    }
                                    isProcessingImage = false
                                    if (initialBook == null) {
                                        onSaveNew(title, author, publisher, category, description, price, pages, year, language, isbn, stock, palette, featured, bytes)
                                    } else {
                                        onUpdateExisting(
                                            initialBook.copy(
                                                title = title.trim(),
                                                author = author.trim(),
                                                publisher = publisher.trim(),
                                                category = category.key,
                                                description = description.trim(),
                                                priceUzs = price,
                                                pages = pages,
                                                publishYear = year,
                                                language = language.trim().ifBlank { "Oʻzbekcha" },
                                                isbn = isbn.trim(),
                                                stockCount = stock,
                                                inStock = stock > 0L,
                                                coverPalette = palette.key,
                                                active = active,
                                                featured = featured
                                            ),
                                            bytes
                                        )
                                    }
                                }
                            } else {
                                if (initialBook == null) {
                                    onSaveNew(title, author, publisher, category, description, price, pages, year, language, isbn, stock, palette, featured, null)
                                } else {
                                    onUpdateExisting(
                                        initialBook.copy(
                                            title = title.trim(),
                                            author = author.trim(),
                                            publisher = publisher.trim(),
                                            category = category.key,
                                            description = description.trim(),
                                            priceUzs = price,
                                            pages = pages,
                                            publishYear = year,
                                            language = language.trim().ifBlank { "Oʻzbekcha" },
                                            isbn = isbn.trim(),
                                            stockCount = stock,
                                            inStock = stock > 0L,
                                            coverPalette = palette.key,
                                            active = active,
                                            featured = featured
                                        ),
                                        null
                                    )
                                }
                            }
                        }
                    }
                },
                enabled = !isBusy && !isProcessingImage,
                modifier = Modifier.weight(1.5f).height(48.dp)
            ) {
                if (isBusy || isProcessingImage) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text(if (initialBook == null) "Saqlash" else "Yangilash")
                }
            }
        }
    }
}
