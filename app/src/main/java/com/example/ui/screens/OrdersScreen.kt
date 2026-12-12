package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BookOrder
import com.example.data.OrderStatus
import com.example.data.UiState
import com.example.data.formatUzs
import java.text.SimpleDateFormat
import java.util.Locale

private enum class OrderFilter(val label: String) {
    ALL("Barchasi"),
    ACTIVE("Faol buyurtmalar"),
    COMPLETED("Yakunlangan")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(
    ordersState: UiState<List<BookOrder>>,
    isActionBusy: Boolean,
    onCancelOrder: (BookOrder) -> Unit,
    onBrowseCatalog: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(OrderFilter.ALL) }
    var trackingQuery by remember { mutableStateOf("") }
    var selectedOrderId by remember { mutableStateOf<String?>(null) }

    when (ordersState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ordersState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        is UiState.Success -> {
            val allOrders = ordersState.data
            val filteredOrders = remember(allOrders, selectedFilter, trackingQuery) {
                val q = trackingQuery.trim().lowercase()
                allOrders.filter { order ->
                    val status = order.statusEnum()
                    val matchesFilter = when (selectedFilter) {
                        OrderFilter.ALL -> true
                        OrderFilter.ACTIVE -> status != OrderStatus.DELIVERED && status != OrderStatus.CANCELLED
                        OrderFilter.COMPLETED -> status == OrderStatus.DELIVERED || status == OrderStatus.CANCELLED
                    }
                    val matchesQuery = q.isEmpty() ||
                        order.orderCode.lowercase().contains(q) ||
                        order.trekCode.lowercase().contains(q) ||
                        order.recipientName.lowercase().contains(q) ||
                        order.city.lowercase().contains(q)
                    matchesFilter && matchesQuery
                }
            }
            val selectedOrder = selectedOrderId?.let { id ->
                allOrders.firstOrNull { it.id == id }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Delivery Tracking Hero Banner
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_delivery_banner),
                            contentDescription = "Yetkazib berish kuzatuvi",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFF141413).copy(alpha = 0.88f),
                                            Color(0xFFE05308).copy(alpha = 0.42f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "JONLI KUZATUV",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Buyurtmalar holati",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = "Har bir buyurtma bosqichini real vaqtda kuzating",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }
                }

                // Order Code Search & Filter Chips
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = trackingQuery,
                            onValueChange = { trackingQuery = it },
                            placeholder = { Text("Buyurtma kodi (masalan, IQR-...) boʻyicha qidirish") },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = "Buyurtma qidirish")
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("order_tracking_search_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OrderFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = selectedFilter == filter,
                                    onClick = { selectedFilter = filter },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.testTag("order_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (filteredOrders.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (allOrders.isEmpty()) {
                                        "Hali buyurtmalar mavjud emas"
                                    } else {
                                        "Mos buyurtma topilmadi"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Katalogdan kitob tanlab buyurtma bersangiz, shu yerda kuzatishingiz mumkin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (allOrders.isEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Button(onClick = onBrowseCatalog) {
                                        Text("Kitoblarni koʻrish")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(filteredOrders, key = { it.id }) { order ->
                        OrderSummaryCard(
                            order = order,
                            onClick = { selectedOrderId = order.id }
                        )
                    }
                }
            }

            selectedOrder?.let { order ->
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { selectedOrderId = null },
                    sheetState = sheetState
                ) {
                    OrderTrackingSheet(
                        order = order,
                        isBusy = isActionBusy,
                        onCancelOrder = { onCancelOrder(order) },
                        onClose = { selectedOrderId = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderSummaryCard(
    order: BookOrder,
    onClick: () -> Unit
) {
    val status = order.statusEnum()
    val dateLabel = remember(order.createdAt) {
        val ts = order.createdAt
        if (ts != null) {
            SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(ts.toDate())
        } else {
            "Hozirgina"
        }
    }
    val progress = when (status) {
        OrderStatus.PENDING -> 0.2f
        OrderStatus.CONFIRMED -> 0.4f
        OrderStatus.PREPARING -> 0.65f
        OrderStatus.ON_THE_WAY -> 0.85f
        OrderStatus.DELIVERED -> 1.0f
        OrderStatus.CANCELLED -> 0f
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.orderCode}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Buyurtma ${order.orderCode}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$dateLabel • ${order.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OrderStatusBadge(status = status)
            }

            val itemsPreview = order.decodedItems().joinToString(", ") { "${it.title} ×${it.quantity}" }
            Text(
                text = itemsPreview,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (status != OrderStatus.CANCELLED) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            if (order.trekCode.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Trek kodi: ${order.trekCode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${order.deliveryEnum().label} • ${order.estimatedDelivery}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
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

@Composable
private fun OrderStatusBadge(status: OrderStatus) {
    val (bg, fg) = when (status) {
        OrderStatus.DELIVERED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        OrderStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        OrderStatus.ON_THE_WAY -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(10.dp)) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun OrderTrackingSheet(
    order: BookOrder,
    isBusy: Boolean,
    onCancelOrder: () -> Unit,
    onClose: () -> Unit
) {
    val currentStatus = order.statusEnum()
    val canCancel = currentStatus == OrderStatus.PENDING || currentStatus == OrderStatus.CONFIRMED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Buyurtma ${order.orderCode}",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${order.deliveryEnum().label} • ${order.estimatedDelivery}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OrderStatusBadge(currentStatus)
        }

        // Delivery Stepper Timeline
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Yetkazib berish bosqichlari",
                    style = MaterialTheme.typography.titleSmall
                )
                if (currentStatus == OrderStatus.CANCELLED) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cancel,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Ushbu buyurtma bekor qilingan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    OrderStatus.activeSteps.forEachIndexed { idx, step ->
                        val reached = currentStatus.stepIndex >= step.stepIndex
                        val isCurrent = currentStatus == step
                        val stepIcon = when (step) {
                            OrderStatus.PENDING -> Icons.Filled.Schedule
                            OrderStatus.CONFIRMED -> Icons.Filled.CheckCircle
                            OrderStatus.PREPARING -> Icons.Filled.Inventory2
                            OrderStatus.ON_THE_WAY -> Icons.Filled.DeliveryDining
                            OrderStatus.DELIVERED -> Icons.Filled.Storefront
                            OrderStatus.CANCELLED -> Icons.Filled.Cancel
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = if (reached) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = CircleShape,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (reached && !isCurrent) Icons.Filled.Check else stepIcon,
                                        contentDescription = null,
                                        tint = if (reached) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (reached) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = step.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (idx < OrderStatus.activeSteps.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 16.dp)
                                    .width(2.dp)
                                    .height(10.dp)
                                    .background(
                                        if (currentStatus.stepIndex > step.stepIndex) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Courier / Postal Tracking Details when assigned
        if (order.courierName.isNotBlank() || order.trekCode.isNotBlank() || order.postalFeeUzs > 0L) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalShipping,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (order.trekCode.isNotBlank()) {
                            Text(
                                text = "Pochta trek kodi: ${order.trekCode}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (order.postalFeeUzs > 0L) {
                            Text(
                                text = "Pochta / shafyor xizmati: ${formatUzs(order.postalFeeUzs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (order.courierName.isNotBlank()) {
                            Text(
                                text = "Masʻul: ${order.courierName}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (order.courierPhone.isNotBlank()) {
                            Text(
                                text = "Telefon: ${order.courierPhone}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Address & Items Breakdown
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Manzil va qabul qiluvchi", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${order.recipientName} • ${order.phone}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "${order.city}, ${order.address}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (order.telegramHandle.isNotBlank()) {
                    Text(
                        text = "Telegram: ${order.telegramHandle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Kitoblar tarkibi", style = MaterialTheme.typography.titleSmall)
                order.decodedItems().forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${line.title} × ${line.quantity}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatUzs(line.priceUzs * line.quantity),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Jami (${order.paymentEnum().label})", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = formatUzs(order.totalUzs),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (canCancel) {
            OutlinedButton(
                onClick = onCancelOrder,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cancel_order_button")
            ) {
                Text(
                    text = "Buyurtmani bekor qilish",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        TextButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Yopish")
        }
    }
}
