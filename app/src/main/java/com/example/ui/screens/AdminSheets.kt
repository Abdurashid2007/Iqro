package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Book
import com.example.data.BookCategory
import com.example.data.BookOrder
import com.example.data.CoverPalette
import com.example.data.OrderStatus
import com.example.data.formatUzs

@Composable
fun AdminOrderActionSheet(
    order: BookOrder,
    isBusy: Boolean,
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
            OrderStatus.PENDING -> listOf(
                OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.ON_THE_WAY, OrderStatus.CANCELLED
            )
            OrderStatus.CONFIRMED -> listOf(
                OrderStatus.PREPARING, OrderStatus.ON_THE_WAY, OrderStatus.CANCELLED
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
    var trekCode by remember(order) { mutableStateOf(order.trekCode) }
    var postalFeeText by remember(order) {
        mutableStateOf(if (order.postalFeeUzs > 0L) order.postalFeeUzs.toString() else "")
    }
    var courierName by remember(order) { mutableStateOf(order.courierName) }
    var courierPhone by remember(order) { mutableStateOf(order.courierPhone) }
    var eta by remember(order) { mutableStateOf(order.estimatedDelivery) }
    var note by remember { mutableStateOf("") }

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
                Text("${order.deliveryEnum().label} • ${order.city}, ${order.address}", style = MaterialTheme.typography.bodySmall)
                if (order.telegramHandle.isNotBlank()) {
                    Text("Telegram: ${order.telegramHandle}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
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
                label = { Text("Pochta trek kodi (BTS / EMU / UzPost)") },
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
}

@Composable
fun AdminBookFormSheet(
    initialBook: Book?,
    isBusy: Boolean,
    onSaveNew: (
        title: String,
        author: String,
        category: BookCategory,
        description: String,
        priceUzs: Long,
        pages: Long,
        publishYear: Long,
        language: String,
        isbn: String,
        stockCount: Long,
        coverPalette: CoverPalette,
        featured: Boolean
    ) -> Unit,
    onUpdateExisting: (Book) -> Unit,
    onCancel: () -> Unit
) {
    var title by remember(initialBook) { mutableStateOf(initialBook?.title ?: "") }
    var author by remember(initialBook) { mutableStateOf(initialBook?.author ?: "") }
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
    var validationError by remember { mutableStateOf<String?>(null) }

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

        Text("Muqova rangi", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CoverPalette.entries) { p ->
                FilterChip(
                    selected = palette == p,
                    onClick = { palette = p },
                    label = { Text(p.label) }
                )
            }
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
                            if (initialBook == null) {
                                onSaveNew(title, author, category, description, price, pages, year, language, isbn, stock, palette, featured)
                            } else {
                                onUpdateExisting(
                                    initialBook.copy(
                                        title = title.trim(),
                                        author = author.trim(),
                                        category = category.key,
                                        description = description.trim(),
                                        priceUzs = price,
                                        pages = pages,
                                        publishYear = year,
                                        language = language.trim().ifBlank { "Oʻzbekcha" },
                                        isbn = isbn.trim(),
                                        stockCount = stock,
                                        coverPalette = palette.key,
                                        active = active,
                                        featured = featured
                                    )
                                )
                            }
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1.5f).height(48.dp)
            ) {
                Text(if (initialBook == null) "Saqlash" else "Yangilash")
            }
        }
    }
}
