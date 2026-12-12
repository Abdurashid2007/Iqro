package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CartItem
import com.example.data.DeliveryType
import com.example.data.PaymentMethod
import com.example.data.StoreConfig
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.formatUzs
import com.example.ui.components.BookCoverArt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartAndCheckoutScreen(
    cartState: UiState<List<CartItem>>,
    userProfile: UserProfile?,
    storeConfig: StoreConfig,
    defaultDisplayName: String,
    isActionBusy: Boolean,
    onUpdateQuantity: (bookId: String, newQty: Long) -> Unit,
    onRemoveItem: (bookId: String) -> Unit,
    onBrowseCatalog: () -> Unit,
    onPlaceOrder: (
        cartItems: List<CartItem>,
        recipientName: String,
        phone: String,
        deliveryType: DeliveryType,
        city: String,
        address: String,
        telegramHandle: String,
        paymentMethod: PaymentMethod,
        notes: String,
        onSuccess: (String) -> Unit
    ) -> Unit
) {
    var showCheckoutSheet by remember { mutableStateOf(false) }

    when (cartState) {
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
                    text = cartState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        is UiState.Success -> {
            val items = cartState.data
            if (items.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_cart),
                        contentDescription = "Savat boʻsh",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(190.dp)
                            .clip(RoundedCornerShape(28.dp))
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "Savatingiz hozircha boʻsh",
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Katalogdan yoqtirgan kitoblaringizni tanlang va Quva shafyori yoki pochta orqali buyurtma bering.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 360.dp)
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onBrowseCatalog,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_cart_browse_button")
                    ) {
                        Text("Katalogga oʻtish")
                    }
                }
            } else {
                val subtotal = items.sumOf { it.lineTotalUzs() }
                val totalQty = items.sumOf { it.quantity }

                Column(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                text = "Savatingiz ($totalQty ta kitob)",
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                        items(items, key = { it.id }) { cartItem ->
                            CartItemRow(
                                item = cartItem,
                                onDecrement = { onUpdateQuantity(cartItem.id, cartItem.quantity - 1L) },
                                onIncrement = { onUpdateQuantity(cartItem.id, cartItem.quantity + 1L) },
                                onRemove = { onRemoveItem(cartItem.id) }
                            )
                        }
                    }

                    // Bottom Checkout Summary Bar
                    Surface(
                        tonalElevation = 3.dp,
                        shadowElevation = 6.dp,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                                .widthIn(max = 600.dp)
                                .align(Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Kitoblar qiymati",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatUzs(subtotal),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Button(
                                    onClick = { showCheckoutSheet = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("open_checkout_button")
                                ) {
                                    Icon(Icons.Filled.LocalShipping, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Rasmiylashtirish")
                                }
                            }
                        }
                    }
                }

                if (showCheckoutSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { showCheckoutSheet = false },
                        sheetState = sheetState
                    ) {
                        CheckoutSheet(
                            items = items,
                            subtotal = subtotal,
                            userProfile = userProfile,
                            storeConfig = storeConfig,
                            defaultDisplayName = defaultDisplayName,
                            isBusy = isActionBusy,
                            onConfirmOrder = { name, phone, delivery, city, address, tg, payment, notes ->
                                onPlaceOrder(
                                    items, name, phone, delivery, city, address, tg, payment, notes
                                ) {
                                    showCheckoutSheet = false
                                }
                            },
                            onCancel = { showCheckoutSheet = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartItemRow(
    item: CartItem,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cart_item_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverArt(
                title = item.title,
                author = item.author.ifBlank { "Iqro doʻkoni" },
                palette = item.paletteEnum(),
                compact = true,
                modifier = Modifier
                    .width(60.dp)
                    .height(86.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.author.ifBlank { "Muallif koʻrsatilmagan" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatUzs(item.lineTotalUzs()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Savatdan oʻchirish",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDecrement,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Kamaytirish")
                    }
                    Text(
                        text = "${item.quantity}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = onIncrement,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Koʻpaytirish")
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckoutSheet(
    items: List<CartItem>,
    subtotal: Long,
    userProfile: UserProfile?,
    storeConfig: StoreConfig,
    defaultDisplayName: String,
    isBusy: Boolean,
    onConfirmOrder: (
        name: String,
        phone: String,
        deliveryType: DeliveryType,
        city: String,
        address: String,
        telegramHandle: String,
        paymentMethod: PaymentMethod,
        notes: String
    ) -> Unit,
    onCancel: () -> Unit
) {
    val cities = remember {
        listOf("Fargʻona (Quva)", "Toshkent", "Andijon", "Namangan", "Samarqand", "Buxoro", "Xorazm")
    }
    var recipientName by remember {
        mutableStateOf(userProfile?.fullName?.ifBlank { defaultDisplayName } ?: defaultDisplayName)
    }
    var phone by remember { mutableStateOf(userProfile?.phone ?: "+998 ") }
    var city by remember {
        mutableStateOf(userProfile?.defaultCity?.ifBlank { "Fargʻona (Quva)" } ?: "Fargʻona (Quva)")
    }
    var address by remember { mutableStateOf(userProfile?.defaultAddress ?: "") }
    var telegramHandle by remember { mutableStateOf(userProfile?.telegramHandle ?: "") }
    var deliveryType by remember { mutableStateOf(DeliveryType.SHAFYOR) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val total = subtotal + deliveryType.feeUzs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.checkout_title),
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = recipientName,
            onValueChange = { recipientName = it },
            label = { Text("Qabul qiluvchi ism-familiyasi *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_name_input")
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Telefon raqami *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_phone_input")
        )
        OutlinedTextField(
            value = telegramHandle,
            onValueChange = { telegramHandle = it },
            label = { Text("Telegram @username (Iqro bot bilan bogʻlash)") },
            placeholder = { Text("@username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Viloyat / Tuman", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cities) { item ->
                FilterChip(
                    selected = city == item,
                    onClick = { city = item },
                    label = { Text(item) }
                )
            }
        }
        OutlinedTextField(
            value = city,
            onValueChange = { city = it },
            label = { Text("Shahar yoki tuman nomi *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = {
                Text(
                    if (deliveryType == DeliveryType.SHAFYOR) "Quva tumani manzili yoki moʻljal *"
                    else "Pochta boʻlimi yoki toʻliq manzil *"
                )
            },
            placeholder = { Text("Masalan: tuman, mahalla/koʻcha yoki BTS boʻlimi") },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_address_input")
        )

        Text("Yetkazib berish usuli", style = MaterialTheme.typography.titleSmall)
        DeliveryType.entries.forEach { option ->
            Card(
                onClick = { deliveryType = option },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (deliveryType == option) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = deliveryType == option,
                        onClick = { deliveryType = option }
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            option.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (option.feeUzs == 0L) "Alohida" else formatUzs(option.feeUzs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Text("Toʻlov usuli", style = MaterialTheme.typography.titleSmall)
        PaymentMethod.entries.forEach { method ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = paymentMethod == method,
                    onClick = { paymentMethod = method }
                )
                Spacer(Modifier.width(6.dp))
                Text(method.label, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (paymentMethod == PaymentMethod.CARD_ON_DELIVERY && storeConfig.cardInfo.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Doʻkon kartasi: ${storeConfig.cardInfo}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Qoʻshimcha izoh (ixtiyoriy)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SummaryLine("Kitoblar (${items.sumOf { it.quantity }} ta)", formatUzs(subtotal))
                SummaryLine(
                    "Yetkazish (${deliveryType.label})",
                    "Shafyor/pochtaning oʻziga"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Kitoblar summasi", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = formatUzs(total),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (validationError != null) {
            Text(
                text = validationError ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("Orqaga")
            }
            Button(
                onClick = {
                    val cleanName = recipientName.trim()
                    val cleanPhone = phone.trim()
                    val cleanCity = city.trim()
                    val cleanAddr = address.trim()
                    when {
                        cleanName.length < 2 -> validationError = "Qabul qiluvchi ismini kiriting"
                        cleanPhone.count { it.isDigit() } < 7 -> validationError = "Telefon raqamini toʻgʻri kiriting"
                        cleanCity.length < 2 -> validationError = "Shahar/tumanni kiriting"
                        cleanAddr.length < 4 -> validationError = "Yetkazib berish manzilini toʻliq kiriting"
                        else -> {
                            validationError = null
                            onConfirmOrder(
                                cleanName,
                                cleanPhone,
                                deliveryType,
                                cleanCity,
                                cleanAddr,
                                telegramHandle,
                                paymentMethod,
                                notes
                            )
                        }
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.6f)
                    .height(50.dp)
                    .testTag("submit_order_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.ShoppingBag, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.place_order_cta))
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
