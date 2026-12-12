package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class IqroRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Davom etish uchun Google hisobingiz bilan kiring.")
    }

    // --- 1. Store Config (/config/store) ---

    fun observeStoreConfig(): Flow<StoreConfig> = flow {
        val uid = requireUserId()
        val path = "config/store"
        emitAll(
            db.collection("config").document("store")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(StoreConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: StoreConfig()
                    } else {
                        StoreConfig()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    emit(StoreConfig())
                }
        )
    }

    suspend fun saveStoreConfig(config: StoreConfig): Result<Unit> {
        val path = "config/store"
        return try {
            requireUserId()
            val cleanName = config.storeName.trim().ifBlank { "Iqro kitoblar doʻkoni" }.take(80)
            val cleanBot = config.botUsername.trim().ifBlank { "iqrokitoblar_bot" }.take(80)
            val cleanPhone = config.phone.trim().ifBlank { "+998 90 000 00 00" }.take(40)
            val cleanAddress = config.pickupAddress.trim().ifBlank { "Quva tumani" }.take(200)
            val payload = mutableMapOf<String, Any>(
                "storeName" to cleanName,
                "botUsername" to cleanBot,
                "phone" to cleanPhone,
                "pickupAddress" to cleanAddress,
                "announcement" to config.announcement.trim().take(300),
                "cardInfo" to config.cardInfo.trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("config").document("store").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 2. Book Catalog & CSV Synchronization (/books/{bookId}) ---

    fun observeBooks(isAdmin: Boolean): Flow<List<Book>> = flow {
        val uid = requireUserId()
        val path = "books"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Book::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Book> { it.featured }
                                .thenBy { it.title }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncBooksToFirestore(
        books: List<Book>,
        onlyIfSmall: Boolean = false
    ): Result<Int> {
        val path = "books"
        return try {
            val uid = requireUserId()
            if (books.isEmpty()) return Result.success(0)

            val existingSnap = db.collection(path).get().await()
            val existingIds = existingSnap.documents.map { it.id }.toSet()
            if (onlyIfSmall && existingIds.size >= 10) {
                return Result.success(0)
            }

            var syncedCount = 0
            val toInsert = books.filter { it.id.isNotBlank() && it.id !in existingIds }
            val toUpdate = if (onlyIfSmall) emptyList() else books.filter { it.id in existingIds }

            toInsert.chunked(250).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { book ->
                    val docRef = db.collection(path).document(book.id)
                    batch.set(
                        docRef,
                        mapOf(
                            "title" to book.title.trim().take(180),
                            "author" to book.author.trim().take(160),
                            "category" to book.category,
                            "description" to book.description.trim().take(1500),
                            "priceUzs" to book.priceUzs.coerceIn(1000L, 50000000L),
                            "pages" to book.pages.coerceIn(0L, 5000L),
                            "publishYear" to book.publishYear.coerceIn(1900L, 2030L),
                            "language" to book.language.trim().ifBlank { "Oʻzbekcha" }.take(40),
                            "isbn" to book.isbn.trim().take(40),
                            "stockCount" to book.stockCount.coerceIn(0L, 10000L),
                            "rating" to book.rating.coerceIn(0.0, 5.0),
                            "coverPalette" to book.coverPalette,
                            "active" to book.active,
                            "featured" to book.featured,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                syncedCount += chunk.size
            }

            toUpdate.chunked(250).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { book ->
                    val docRef = db.collection(path).document(book.id)
                    batch.update(
                        docRef,
                        mapOf(
                            "title" to book.title.trim().take(180),
                            "author" to book.author.trim().take(160),
                            "category" to book.category,
                            "priceUzs" to book.priceUzs.coerceIn(1000L, 50000000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                syncedCount += chunk.size
            }

            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addBookToCatalog(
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
    ): Result<String> {
        val path = "books"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanAuthor = author.trim()
            val cleanDesc = description.trim()
            val cleanLang = language.trim().ifBlank { "Oʻzbekcha" }
            val cleanIsbn = isbn.trim()

            require(cleanTitle.length in 2..180) { "Kitob nomi 2 dan 180 belgigacha boʻlishi kerak" }
            require(cleanAuthor.length <= 160) { "Muallif ismi 160 belgidan oshmasligi kerak" }
            require(cleanDesc.length <= 1500) { "Tavsif 1500 belgidan oshmasligi kerak" }
            require(priceUzs in 1000L..50000000L) { "Narx 1 000 dan 50 000 000 soʻmgacha boʻlishi kerak" }
            require(pages in 0L..5000L) { "Sahifalar soni 0 dan 5000 gacha boʻlishi kerak" }
            require(publishYear in 1900L..2030L) { "Nashr yili 1900–2030 oraligʻida boʻlishi kerak" }
            require(stockCount in 0L..10000L) { "Zaxira soni 0–10000 oraligʻida boʻlishi kerak" }

            val docRef = db.collection(path).document()
            val payload = mapOf(
                "title" to cleanTitle,
                "author" to cleanAuthor,
                "category" to category.key,
                "description" to cleanDesc,
                "priceUzs" to priceUzs,
                "pages" to pages,
                "publishYear" to publishYear,
                "language" to cleanLang.take(40),
                "isbn" to cleanIsbn.take(40),
                "stockCount" to stockCount,
                "rating" to 4.9,
                "coverPalette" to coverPalette.key,
                "active" to true,
                "featured" to featured,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBook(book: Book): Result<Unit> {
        val docPath = "books/${book.id}"
        return try {
            requireUserId()
            require(book.id.isNotBlank()) { "Kitob identifikatori boʻsh" }
            val cleanTitle = book.title.trim()
            require(cleanTitle.length in 2..180) { "Kitob nomi 2–180 belgi boʻlishi kerak" }
            require(book.priceUzs in 1000L..50000000L) { "Narx notoʻgʻri" }

            db.collection("books").document(book.id)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "author" to book.author.trim().take(160),
                        "category" to book.category,
                        "description" to book.description.trim().take(1500),
                        "priceUzs" to book.priceUzs,
                        "pages" to book.pages.coerceIn(0L, 5000L),
                        "publishYear" to book.publishYear.coerceIn(1900L, 2030L),
                        "language" to book.language.trim().ifBlank { "Oʻzbekcha" }.take(40),
                        "isbn" to book.isbn.trim().take(40),
                        "stockCount" to book.stockCount.coerceIn(0L, 10000L),
                        "coverPalette" to book.coverPalette,
                        "active" to book.active,
                        "featured" to book.featured,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleBookActive(book: Book): Result<Unit> {
        val docPath = "books/${book.id}"
        return try {
            requireUserId()
            db.collection("books").document(book.id)
                .update(
                    mapOf(
                        "active" to !book.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBook(bookId: String): Result<Unit> {
        val docPath = "books/$bookId"
        return try {
            requireUserId()
            db.collection("books").document(bookId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- 3. User Profile ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Foydalanuvchi oʻzgardi." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        userId: String,
        fullName: String,
        phone: String,
        defaultCity: String,
        defaultAddress: String,
        telegramHandle: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            val cleanName = fullName.trim().ifBlank { auth.currentUser?.displayName ?: "Kitobxon" }.take(60)
            val cleanPhone = phone.trim().take(24)
            val cleanCity = defaultCity.trim().take(40)
            val cleanAddress = defaultAddress.trim().take(200)
            val cleanTelegram = telegramHandle.trim().take(40)

            val docRef = db.collection("users").document(userId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "fullName" to cleanName,
                        "phone" to cleanPhone,
                        "defaultCity" to cleanCity,
                        "defaultAddress" to cleanAddress,
                        "telegramHandle" to cleanTelegram,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "fullName" to cleanName,
                        "phone" to cleanPhone,
                        "defaultCity" to cleanCity,
                        "defaultAddress" to cleanAddress,
                        "telegramHandle" to cleanTelegram,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 4. Shopping Cart (/users/{userId}/cart/{bookId}) ---

    fun observeCart(userId: String): Flow<List<CartItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Foydalanuvchi oʻzgardi." }
        val path = "users/$userId/cart"
        emitAll(
            db.collection("users").document(userId).collection("cart")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.title }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addToCart(userId: String, book: Book, quantityDelta: Long = 1L): Result<Unit> {
        val docPath = "users/$userId/cart/${book.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            require(book.id.isNotBlank()) { "Kitob identifikatori boʻsh" }

            val docRef = db.collection("users").document(userId).collection("cart").document(book.id)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val currentQty = snap.getLong("quantity") ?: 1L
                val nextQty = (currentQty + quantityDelta).coerceIn(1L, 50L)
                docRef.update(
                    mapOf(
                        "quantity" to nextQty,
                        "priceUzs" to book.priceUzs,
                        "title" to book.title.take(180),
                        "author" to book.author.take(160),
                        "coverPalette" to book.coverPalette,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "bookId" to book.id,
                    "title" to book.title.take(180),
                    "author" to book.author.take(160),
                    "priceUzs" to book.priceUzs,
                    "quantity" to quantityDelta.coerceIn(1L, 50L),
                    "coverPalette" to book.coverPalette,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCartQuantity(userId: String, bookId: String, newQuantity: Long): Result<Unit> {
        val docPath = "users/$userId/cart/$bookId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            val docRef = db.collection("users").document(userId).collection("cart").document(bookId)
            if (newQuantity <= 0L) {
                docRef.delete().await()
            } else {
                docRef.update(
                    mapOf(
                        "quantity" to newQuantity.coerceIn(1L, 50L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromCart(userId: String, bookId: String): Result<Unit> {
        val docPath = "users/$userId/cart/$bookId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            db.collection("users").document(userId).collection("cart").document(bookId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- 5. Top-Level Orders & Delivery Tracking (/orders/{orderId}) ---

    fun observeOrders(userId: String, asAdmin: Boolean = false): Flow<List<BookOrder>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Foydalanuvchi oʻzgardi." }
        val path = "orders"
        val query = if (asAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BookOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun placeOrder(
        userId: String,
        cartItems: List<CartItem>,
        recipientName: String,
        phone: String,
        deliveryType: DeliveryType,
        city: String,
        address: String,
        telegramHandle: String,
        paymentMethod: PaymentMethod,
        notes: String
    ): Result<String> {
        val ordersPath = "orders"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            require(cartItems.isNotEmpty()) { "Savat boʻsh" }

            val cleanName = recipientName.trim()
            val cleanPhone = phone.trim()
            val cleanCity = city.trim()
            val cleanAddress = address.trim()
            require(cleanName.length in 2..60) { "Qabul qiluvchi ismi 2–60 belgidan iborat boʻlishi kerak" }
            require(cleanPhone.length in 7..24) { "Telefon raqamini toʻgʻri kiriting" }
            require(cleanCity.length in 2..40) { "Hududni kiriting" }
            require(cleanAddress.length in 4..200) { "Yetkazib berish manzilini toʻliq kiriting" }

            val encodedItems = cartItems.take(30).map { item ->
                OrderLineItem(
                    bookId = item.bookId,
                    title = item.title,
                    author = item.author,
                    quantity = item.quantity,
                    priceUzs = item.priceUzs
                ).encode()
            }
            val itemCount = cartItems.sumOf { it.quantity }.coerceIn(1L, 200L)
            val subtotal = cartItems.sumOf { it.lineTotalUzs() }.coerceAtLeast(1000L)
            val deliveryFee = deliveryType.feeUzs
            val total = subtotal + deliveryFee
            val orderCode = "IQR-${Random.nextInt(1000, 9999)}"
            val initialHistory = listOf(
                StatusHistoryEntry(
                    statusKey = OrderStatus.PENDING.key,
                    note = "Buyurtma ilova orqali rasmiylashtirildi (${deliveryType.label})"
                ).encode()
            )

            val orderDoc = db.collection(ordersPath).document()
            val rawPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "orderCode" to orderCode,
                "recipientName" to cleanName,
                "phone" to cleanPhone,
                "deliveryType" to deliveryType.key,
                "city" to cleanCity,
                "address" to cleanAddress,
                "paymentMethod" to paymentMethod.key,
                "status" to OrderStatus.PENDING.key,
                "estimatedDelivery" to deliveryType.etaLabel,
                "items" to encodedItems,
                "statusHistory" to initialHistory,
                "itemCount" to itemCount,
                "subtotalUzs" to subtotal,
                "deliveryFeeUzs" to deliveryFee,
                "totalUzs" to total,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanTg = telegramHandle.trim().take(40)
            if (cleanTg.isNotEmpty()) rawPayload["telegramHandle"] = cleanTg
            val cleanNotes = notes.trim().take(300)
            if (cleanNotes.isNotEmpty()) rawPayload["notes"] = cleanNotes

            @Suppress("UNCHECKED_CAST")
            val payload = rawPayload.filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(orderDoc, payload)
            cartItems.forEach { cartItem ->
                val cartRef = db.collection("users").document(userId).collection("cart").document(cartItem.id)
                batch.delete(cartRef)
            }
            batch.commit().await()

            Result.success(orderCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ordersPath)
            Result.failure(e)
        }
    }

    suspend fun cancelOrder(userId: String, order: BookOrder): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            val current = order.statusEnum()
            require(current == OrderStatus.PENDING || current == OrderStatus.CONFIRMED) {
                "Faqat qabul qilingan yoki tasdiqlangan buyurtmani bekor qilish mumkin."
            }
            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                OrderStatus.CANCELLED.key,
                "Buyurtma mijoz tomonidan bekor qilindi"
            ).encode()).takeLast(16)

            db.collection("orders").document(order.id)
                .update(
                    mapOf(
                        "status" to OrderStatus.CANCELLED.key,
                        "statusHistory" to updatedHistory,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOrderByAdmin(
        order: BookOrder,
        nextStatus: OrderStatus,
        trekCode: String,
        postalFeeUzs: Long,
        courierName: String,
        courierPhone: String,
        estimatedDelivery: String,
        note: String
    ): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            requireUserId()
            val current = order.statusEnum()
            require(current != OrderStatus.DELIVERED && current != OrderStatus.CANCELLED) {
                "Yakunlangan buyurtmani oʻzgartirib boʻlmaydi"
            }

            val finalNote = note.trim().ifBlank {
                when (nextStatus) {
                    OrderStatus.CONFIRMED -> "Admin tomonidan tasdiqlandi"
                    OrderStatus.PREPARING -> "Kitoblar qadoqlanmoqda"
                    OrderStatus.ON_THE_WAY -> if (trekCode.isNotBlank()) {
                        "${order.deliveryEnum().label}ga topshirildi (Trek: ${trekCode.trim()})"
                    } else {
                        "${order.deliveryEnum().label} orqali yoʻlga chiqdi"
                    }
                    OrderStatus.DELIVERED -> "Buyurtma egasiga topshirildi"
                    OrderStatus.CANCELLED -> "Buyurtma admin tomonidan bekor qilindi"
                    OrderStatus.PENDING -> nextStatus.description
                }
            }

            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                nextStatus.key,
                finalNote
            ).encode()).takeLast(16)

            val cleanEta = estimatedDelivery.trim().ifBlank {
                if (nextStatus == OrderStatus.DELIVERED) "Yetkazib berildi" else order.estimatedDelivery
            }.take(80)

            val updates = mutableMapOf<String, Any>(
                "status" to nextStatus.key,
                "statusHistory" to updatedHistory,
                "trekCode" to trekCode.trim().take(60),
                "postalFeeUzs" to postalFeeUzs.coerceIn(0L, 2000000L),
                "courierName" to courierName.trim().take(60),
                "courierPhone" to courierPhone.trim().take(24),
                "estimatedDelivery" to cleanEta,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("orders").document(order.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
