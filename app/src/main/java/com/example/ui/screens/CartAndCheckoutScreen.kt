package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.BookImageUtils
import com.example.data.CartItem
import com.example.data.DeliveryType
import com.example.data.PaymentMethod
import com.example.data.PaymentSettings
import com.example.data.StoreConfig
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UzbekistanRegions
import com.example.data.formatUzs
import com.example.ui.components.BookCoverArt
import com.example.ui.components.RegionDistrictSelector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartAndCheckoutScreen(
    cartState: UiState<List<CartItem>>,
    userProfile: UserProfile?,
    storeConfig: StoreConfig,
    paymentSettings: PaymentSettings,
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
        region: String,
        district: String,
        address: String,
        paymentMethod: PaymentMethod,
        receiptBytes: ByteArray?,
        notes: String,
        onSuccess: (String) -> Unit
    ) -> Unit,
    onCreatePendingCheckout: (
        cartItems: List<CartItem>,
        recipientName: String,
        phone: String,
        region: String,
        district: String,
        address: String,
        onReady: (String) -> Unit
    ) -> Unit,
    onShowMessage: (String) -> Unit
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
                            paymentSettings = paymentSettings,
                            defaultDisplayName = defaultDisplayName,
                            isBusy = isActionBusy,
                            onConfirmOrder = { name, phone, delivery, region, district, address, payment, receiptBytes, notes ->
                                onPlaceOrder(
                                    items, name, phone, delivery, region, district, address, payment, receiptBytes, notes
                                ) {
                                    showCheckoutSheet = false
                                }
                            },
                            onTelegramCheckout = { name, phone, region, district, address, onDeepLinkReady ->
                                onCreatePendingCheckout(
                                    items, name, phone, region, district, address, onDeepLinkReady
                                )
                            },
                            onShowMessage = onShowMessage,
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
                imageUrl = item.imageUrl,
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
    paymentSettings: PaymentSettings,
    defaultDisplayName: String,
    isBusy: Boolean,
    onConfirmOrder: (
        name: String,
        phone: String,
        deliveryType: DeliveryType,
        region: String,
        district: String,
        address: String,
        paymentMethod: PaymentMethod,
        receiptBytes: ByteArray?,
        notes: String
    ) -> Unit,
    onTelegramCheckout: (
        name: String,
        phone: String,
        region: String,
        district: String,
        address: String,
        onDeepLinkReady: (String) -> Unit
    ) -> Unit,
    onShowMessage: (String) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var recipientName by remember {
        mutableStateOf(userProfile?.fullName?.ifBlank { defaultDisplayName } ?: defaultDisplayName)
    }
    var phone by remember { mutableStateOf(userProfile?.phone?.ifBlank { "+998" } ?: "+998") }
    var region by remember {
        mutableStateOf(userProfile?.effectiveRegion() ?: UzbekistanRegions.FERGANA_REGION)
    }
    var district by remember {
        mutableStateOf(userProfile?.effectiveDistrict() ?: UzbekistanRegions.QUVA_DISTRICT)
    }
    var address by remember { mutableStateOf(userProfile?.effectiveAddress() ?: "") }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val availableDeliveries = remember(region, district) {
        DeliveryType.availableForLocation(region, district)
    }
    var deliveryType by remember {
        mutableStateOf(availableDeliveries.first())
    }
    var receiptUri by remember { mutableStateOf<Uri?>(null) }
    var isCompressingReceipt by remember { mutableStateOf(false) }

    LaunchedEffect(availableDeliveries) {
        if (deliveryType !in availableDeliveries) {
            deliveryType = availableDeliveries.first()
        }
    }

    val requiredPaymentMethod = remember(deliveryType) {
        if (deliveryType == DeliveryType.PICKUP) PaymentMethod.CASH else PaymentMethod.CARD_TRANSFER
    }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            receiptUri = uri
            validationError = null
        }
    }

    val displayCardNumber = paymentSettings.cardNumber.ifBlank { storeConfig.cardInfo }
    val displayCardHolder = paymentSettings.cardHolder
    val requiresReceipt = requiredPaymentMethod == PaymentMethod.CARD_TRANSFER
    val canSubmitOrder = !isBusy && !isCompressingReceipt && (!requiresReceipt || receiptUri != null)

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
            label = { Text("Telefon raqami (+998...) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_phone_input")
        )

        RegionDistrictSelector(
            selectedRegion = region,
            selectedDistrict = district,
            onRegionDistrictChanged = { nextRegion, nextDistrict ->
                region = nextRegion
                district = nextDistrict
            }
        )

        // Delivery options strictly filtered by Region + District
        Text("Yetkazib berish usuli", style = MaterialTheme.typography.titleSmall)
        availableDeliveries.forEach { option ->
            val selected = deliveryType == option
            Card(
                onClick = { deliveryType = option },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ),
                border = if (selected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { deliveryType = option }
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = option.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = option.rightBadgeLabel(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Hide detailed street address input when customer chooses Store Pickup
        if (deliveryType == DeliveryType.PICKUP) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Doʻkondan olib ketish manzili",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Quva tumani, Diydor toʻyxonasi yonida • Bepul",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = {
                    Text(
                        if (deliveryType == DeliveryType.SHAFYOR) "Quva tumani manzili yoki moʻljal *"
                        else "Pochta boʻlimi yoki toʻliq manzil *"
                    )
                },
                placeholder = { Text("Masalan: mahalla, koʻcha yoki pochta boʻlimi nomi") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkout_address_input")
            )
        }

        // Payment section strictly aligned with DeliveryType
        Text("Toʻlov usuli", style = MaterialTheme.typography.titleSmall)
        if (requiredPaymentMethod == PaymentMethod.CASH) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Payments,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = PaymentMethod.CASH.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Kitoblarni doʻkondan olib ketayotganda naqd koʻrinishida toʻlaysiz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CreditCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "100% oldindan karta orqali toʻlov",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (displayCardNumber.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayCardNumber,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (displayCardHolder.isNotBlank()) {
                                        Text(
                                            text = "Karta egasi: $displayCardHolder",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val cleanCopy = displayCardNumber.filter { it.isDigit() }
                                            .ifBlank { displayCardNumber }
                                        clipboard.setText(AnnotatedString(cleanCopy))
                                        onShowMessage("Karta raqami nusxalandi")
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ContentCopy,
                                        contentDescription = "Nusxalash",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nusxalash", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Karta raqami admin tomonidan sozlanmoqda. Yoki Telegram bot orqali rasmiylashtiring.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        text = "Yuqoridagi kartaga ${formatUzs(subtotal)} oʻtkazing va toʻlov cheki skrinshotini yuklang:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (receiptUri != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AsyncImage(
                                model = receiptUri,
                                contentDescription = "Yuklangan chek",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Chek tanlandi",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Boshqa rasm tanlash uchun tugmani bosing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            receiptPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("upload_receipt_button")
                    ) {
                        Icon(
                            imageVector = if (receiptUri == null) Icons.Filled.Receipt else Icons.Filled.Image,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (receiptUri == null) "Toʻlov chekini yuklash *" else "Boshqa chek tanlash")
                    }
                }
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
                    if (deliveryType == DeliveryType.PICKUP) "Bepul" else "Shafyor/pochtaning oʻziga"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Kitoblar summasi", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = formatUzs(subtotal),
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
        } else if (requiresReceipt && receiptUri == null) {
            Text(
                text = "Davom etish uchun avval toʻlov chekini yuklang.",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium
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
                    val cleanAddr = address.trim()
                    when {
                        cleanName.length < 2 -> validationError = "Qabul qiluvchi ismini kiriting"
                        cleanPhone.count { it.isDigit() } < 9 -> validationError = "Telefon raqamini toʻgʻri kiriting (+998...)"
                        region.isBlank() || district.isBlank() -> validationError = "Viloyat va tumanni tanlang"
                        deliveryType != DeliveryType.PICKUP && cleanAddr.length < 4 ->
                            validationError = "Yetkazib berish manzilini toʻliq kiriting"
                        requiresReceipt && receiptUri == null ->
                            validationError = "Toʻlov chekini yuklang"
                        else -> {
                            validationError = null
                            val selectedReceipt = receiptUri
                            if (selectedReceipt != null) {
                                isCompressingReceipt = true
                                scope.launch {
                                    val bytes = withContext(Dispatchers.IO) {
                                        BookImageUtils.compressJpegBytes(context, selectedReceipt, maxDim = 1400, quality = 85)
                                    }
                                    isCompressingReceipt = false
                                    if (bytes == null || bytes.isEmpty()) {
                                        validationError = "Chek rasmini oʻqib boʻlmadi, boshqa rasm tanlang"
                                    } else {
                                        onConfirmOrder(
                                            cleanName, cleanPhone, deliveryType, region, district,
                                            cleanAddr, requiredPaymentMethod, bytes, notes
                                        )
                                    }
                                }
                            } else {
                                onConfirmOrder(
                                    cleanName, cleanPhone, deliveryType, region, district,
                                    cleanAddr, requiredPaymentMethod, null, notes
                                )
                            }
                        }
                    }
                },
                enabled = canSubmitOrder,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.7f)
                    .height(50.dp)
                    .testTag("submit_order_button")
            ) {
                if (isBusy || isCompressingReceipt) {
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

        // Telegram Bot Deep-Link Checkout Button
        OutlinedButton(
            onClick = {
                onTelegramCheckout(
                    recipientName.trim(),
                    phone.trim(),
                    region,
                    district,
                    address.trim()
                ) { deepLink ->
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink))
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        onShowMessage("Telegram ilovasi topilmadi")
                    }
                }
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("telegram_checkout_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Telegram botda rasmiylashtirish")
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
