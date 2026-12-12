package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

object AdminConfig {
    const val ADMIN_EMAIL = "abdurashidbakhtiyarov316@gmail.com"

    fun isAdminEmail(email: String?, isEmailVerified: Boolean): Boolean {
        if (!isEmailVerified) return false
        return email?.trim()?.equals(ADMIN_EMAIL, ignoreCase = true) == true
    }
}

enum class BookCategory(val key: String, val label: String) {
    ALL("all", "Barchasi"),
    DINIY("diniy", "Diniy"),
    BOLALAR("bolalar", "Bolalar"),
    BADIIY("badiiy", "Badiiy"),
    TARIXIY("tarixiy", "Tarixiy"),
    OQUV("oquv", "Oʻquv va test"),
    PSIXOLOGIYA("psixologiya", "Psixologiya"),
    LUGAT("lugat", "Lugʻat va ensiklopediya"),
    BOSHQA("boshqa", "Boshqa");

    companion object {
        fun fromKey(raw: String): BookCategory =
            entries.firstOrNull { it.key == raw } ?: BOSHQA

        fun fromCsvBolim(raw: String): BookCategory {
            val normalized = raw.trim().lowercase()
                .replace("ʻ", "'")
                .replace("‘", "'")
                .replace("’", "'")
                .replace("`", "'")
            return when {
                normalized.contains("diniy") -> DINIY
                normalized.contains("bolalar") -> BOLALAR
                normalized.contains("badiiy") -> BADIIY
                normalized.contains("tarix") -> TARIXIY
                normalized.contains("o'quv") || normalized.contains("oquv") || normalized.contains("test") -> OQUV
                normalized.contains("psixolog") -> PSIXOLOGIYA
                normalized.contains("lug'at") || normalized.contains("lugat") || normalized.contains("ensiklopediya") -> LUGAT
                else -> BOSHQA
            }
        }

        val catalogCategories: List<BookCategory>
            get() = entries.filter { it != ALL }
    }
}

enum class CoverPalette(val key: String, val label: String) {
    ORANGE("orange", "Iqro olovrang"),
    EVERGREEN("evergreen", "Qaragʻay yashil"),
    EMERALD("emerald", "Zumrad"),
    SAFFRON("saffron", "Zaʻfaron"),
    TERRACOTTA("terracotta", "Sopol"),
    NAVY("navy", "Moviy"),
    PLUM("plum", "Binafsha"),
    WALNUT("walnut", "Yongʻoq");

    companion object {
        fun fromKey(raw: String): CoverPalette =
            entries.firstOrNull { it.key == raw } ?: ORANGE
    }
}

enum class DeliveryType(
    val key: String,
    val label: String,
    val subtitle: String,
    val feeUzs: Long,
    val etaLabel: String
) {
    SHAFYOR(
        "shafyor",
        "Quva tumani (shafyor)",
        "Shafyor xizmati haqi yetkazganda shafyorga toʻlanadi",
        0L,
        "1–2 kun ichida"
    ),
    BTS(
        "bts",
        "BTS pochta",
        "Viloyat/tuman BTS boʻlimigacha (pochta haqi olganda toʻlanadi)",
        0L,
        "2–4 ish kuni"
    ),
    EMU(
        "emu",
        "EMU pochta",
        "EMU tezkor pochta orqali (pochta haqi olganda toʻlanadi)",
        0L,
        "2–4 ish kuni"
    ),
    UZPOST(
        "uzpost",
        "UzPost pochta",
        "Oʻzbekiston pochtasi boʻlimigacha (pochta haqi alohida)",
        0L,
        "3–6 ish kuni"
    );

    companion object {
        fun fromKey(raw: String): DeliveryType =
            entries.firstOrNull { it.key == raw } ?: SHAFYOR
    }
}

enum class PaymentMethod(val key: String, val label: String) {
    CASH("cash", "Naqd pul (yetkazganda)"),
    CARD_ON_DELIVERY("card_on_delivery", "Karta orqali oʻtkazma"),
    PAYME_COURIER("payme_courier", "Payme / Click");

    companion object {
        fun fromKey(raw: String): PaymentMethod =
            entries.firstOrNull { it.key == raw } ?: CASH
    }
}

enum class OrderStatus(val key: String, val label: String, val description: String, val stepIndex: Int) {
    PENDING("pending", "Qabul qilindi", "Buyurtmangiz tizimga tushdi", 0),
    CONFIRMED("confirmed", "Tasdiqlandi", "Doʻkon administratori buyurtmani tasdiqladi", 1),
    PREPARING("preparing", "Tayyorlanmoqda", "Kitoblar tekshirilib qadoqlanmoqda", 2),
    ON_THE_WAY("on_the_way", "Yoʻlda", "Pochta yoki shafyor orqali yoʻlga chiqarildi", 3),
    DELIVERED("delivered", "Yetkazib berildi", "Buyurtma muvaffaqiyatli topshirildi", 4),
    CANCELLED("cancelled", "Bekor qilindi", "Buyurtma bekor qilingan", -1);

    companion object {
        fun fromKey(raw: String): OrderStatus =
            entries.firstOrNull { it.key == raw } ?: PENDING

        val activeSteps: List<OrderStatus>
            get() = listOf(PENDING, CONFIRMED, PREPARING, ON_THE_WAY, DELIVERED)
    }

    fun nextStep(): OrderStatus? = when (this) {
        PENDING -> CONFIRMED
        CONFIRMED -> PREPARING
        PREPARING -> ON_THE_WAY
        ON_THE_WAY -> DELIVERED
        DELIVERED, CANCELLED -> null
    }
}

@Keep
@IgnoreExtraProperties
data class Book(
    @DocumentId val id: String = "",
    val title: String = "",
    val author: String = "",
    val category: String = BookCategory.BOSHQA.key,
    val description: String = "",
    val priceUzs: Long = 0L,
    val pages: Long = 0L,
    val publishYear: Long = 2024L,
    val language: String = "Oʻzbekcha",
    val isbn: String = "",
    val stockCount: Long = 10L,
    val rating: Double = 4.9,
    val coverPalette: String = CoverPalette.ORANGE.key,
    val active: Boolean = true,
    val featured: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): BookCategory = BookCategory.fromKey(category)
    fun paletteEnum(): CoverPalette = CoverPalette.fromKey(coverPalette)
    fun displayAuthor(): String = author.ifBlank { "Muallif koʻrsatilmagan" }
}

@Keep
@IgnoreExtraProperties
data class StoreConfig(
    @DocumentId val id: String = "store",
    val storeName: String = "Iqro kitoblar doʻkoni",
    val botUsername: String = "iqrokitoblar_bot",
    val phone: String = "+998 90 000 00 00",
    val pickupAddress: String = "Fargʻona viloyati, Quva tumani",
    val announcement: String = "",
    val cardInfo: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun botUrl(): String {
        val clean = botUsername.trim()
            .removePrefix("https://t.me/")
            .removePrefix("http://t.me/")
            .removePrefix("@")
            .trimEnd('/')
        return if (clean.isBlank()) "https://t.me/iqrokitoblar_bot" else "https://t.me/$clean"
    }

    fun botHandleLabel(): String {
        val clean = botUsername.trim()
            .removePrefix("https://t.me/")
            .removePrefix("http://t.me/")
            .removePrefix("@")
            .trimEnd('/')
        return if (clean.isBlank()) "@iqrokitoblar_bot" else "@$clean"
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val defaultCity: String = "Quva / Fargʻona",
    val defaultAddress: String = "",
    val telegramHandle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val priceUzs: Long = 0L,
    val quantity: Long = 1L,
    val coverPalette: String = CoverPalette.ORANGE.key,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun paletteEnum(): CoverPalette = CoverPalette.fromKey(coverPalette)
    fun lineTotalUzs(): Long = priceUzs * quantity
}

data class OrderLineItem(
    val bookId: String,
    val title: String,
    val author: String,
    val quantity: Long,
    val priceUzs: Long
) {
    fun encode(): String = listOf(
        bookId.replace("||", " "),
        title.replace("||", " "),
        author.replace("||", " "),
        quantity.toString(),
        priceUzs.toString()
    ).joinToString("||")

    companion object {
        fun decode(raw: String): OrderLineItem {
            val parts = raw.split("||")
            return if (parts.size >= 5) {
                OrderLineItem(
                    bookId = parts[0],
                    title = parts[1],
                    author = parts[2],
                    quantity = parts[3].toLongOrNull() ?: 1L,
                    priceUzs = parts[4].toLongOrNull() ?: 0L
                )
            } else {
                OrderLineItem("", raw, "", 1L, 0L)
            }
        }
    }
}

data class StatusHistoryEntry(
    val statusKey: String,
    val note: String
) {
    fun encode(): String = "${statusKey.replace("||", " ")}||${note.replace("||", " ")}"

    companion object {
        fun decode(raw: String): StatusHistoryEntry {
            val parts = raw.split("||")
            return if (parts.size >= 2) {
                StatusHistoryEntry(parts[0], parts[1])
            } else {
                StatusHistoryEntry(OrderStatus.PENDING.key, raw)
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class BookOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderCode: String = "",
    val recipientName: String = "",
    val phone: String = "",
    val deliveryType: String = DeliveryType.SHAFYOR.key,
    val city: String = "Fargʻona",
    val address: String = "",
    val telegramHandle: String = "",
    val paymentMethod: String = PaymentMethod.CASH.key,
    val status: String = OrderStatus.PENDING.key,
    val courierName: String = "",
    val courierPhone: String = "",
    val trekCode: String = "",
    val postalFeeUzs: Long = 0L,
    val estimatedDelivery: String = "",
    val notes: String = "",
    val items: List<String> = emptyList(),
    val statusHistory: List<String> = emptyList(),
    val itemCount: Long = 0L,
    val subtotalUzs: Long = 0L,
    val deliveryFeeUzs: Long = 0L,
    val totalUzs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): OrderStatus = OrderStatus.fromKey(status)
    fun deliveryEnum(): DeliveryType = DeliveryType.fromKey(deliveryType)
    fun paymentEnum(): PaymentMethod = PaymentMethod.fromKey(paymentMethod)
    fun decodedItems(): List<OrderLineItem> = items.map { OrderLineItem.decode(it) }
    fun decodedHistory(): List<StatusHistoryEntry> = statusHistory.map { StatusHistoryEntry.decode(it) }
}

fun formatUzs(amount: Long): String {
    val nf = NumberFormat.getIntegerInstance(Locale.US)
    val formatted = nf.format(amount).replace(',', ' ')
    return "$formatted soʻm"
}
