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
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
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
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage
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

    // --- Document Mappers (Bot + Android field compatibility) ---

    private fun DocumentSnapshot.toBookCompat(): Book? {
        if (!exists()) return null
        val base = toObject(Book::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return null
        val altImage = getString("image_url").orEmpty()
        val altInStock = getBoolean("in_stock")
        val altPrice = (get("price") as? Number)?.toLong()
        return base.copy(
            imageUrl = base.imageUrl.ifBlank { altImage },
            inStock = if (contains("inStock")) base.inStock else (altInStock ?: (base.stockCount > 0L)),
            priceUzs = if (base.priceUzs > 0L) base.priceUzs else (altPrice ?: 0L)
        )
    }

    private fun DocumentSnapshot.toOrderCompat(): BookOrder? {
        if (!exists()) return null
        val base = toObject(BookOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return null
        val altTracking = getString("tracking_code").orEmpty()
        val altReceipt = getString("receipt_url").orEmpty()
        val altReject = getString("reject_reason").orEmpty()
        val altPhone = getString("user_phone").orEmpty()
        return base.copy(
            trackingCode = base.trackingCode.ifBlank { altTracking.ifBlank { base.trekCode } },
            receiptUrl = base.receiptUrl.ifBlank { altReceipt },
            rejectReason = base.rejectReason.ifBlank { altReject },
            userPhone = base.userPhone.ifBlank { altPhone.ifBlank { base.phone } }
        )
    }

    // --- 1. Store Config (/config/store) & Payment Settings (/settings/payment) ---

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
            val cleanBot = config.botUsername.trim().ifBlank { "iqroquvakitoblarbot" }.take(80)
            val cleanPhone = config.phone.trim().ifBlank { "+998 90 000 00 00" }.take(40)
            val cleanAddress = config.pickupAddress.trim().ifBlank { "Quva tumani, Diydor toʻyxonasi yonida" }.take(200)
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

    fun observePaymentSettings(): Flow<PaymentSettings> = flow {
        val uid = requireUserId()
        val path = "settings/payment"
        emitAll(
            db.collection("settings").document("payment")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        val base = snapshot.toObject(PaymentSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: PaymentSettings()
                        val altCard = snapshot.getString("card_number").orEmpty()
                        val altHolder = snapshot.getString("card_holder").orEmpty()
                        base.copy(
                            cardNumber = base.cardNumber.ifBlank { altCard },
                            cardHolder = base.cardHolder.ifBlank { altHolder }
                        )
                    } else {
                        PaymentSettings()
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
                    emit(PaymentSettings())
                }
        )
    }

    suspend fun savePaymentSettings(cardNumber: String, cardHolder: String): Result<Unit> {
        val path = "settings/payment"
        return try {
            requireUserId()
            val cleanCard = cardNumber.trim().take(32)
            val cleanHolder = cardHolder.trim().take(80)
            require(cleanCard.filter { it.isDigit() }.length >= 16) { "Karta raqami 16 ta raqamdan iborat boʻlishi kerak" }
            require(cleanHolder.length >= 2) { "Karta egasining ismini kiriting" }
            db.collection("settings").document("payment")
                .set(
                    mapOf(
                        "cardNumber" to cleanCard,
                        "cardHolder" to cleanHolder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- 2. Book Catalog, Storage Covers & CSV Synchronization (/books/{bookId}) ---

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
                    snapshot.documents.mapNotNull { it.toBookCompat() }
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

    suspend fun uploadBookCover(bookId: String, imageBytes: ByteArray): Result<String> {
        val docPath = "books/$bookId"
        return try {
            requireUserId()
            require(bookId.isNotBlank()) { "Kitob identifikatori boʻsh" }
            val ref = storage.reference.child("books/$bookId.jpg")
            ref.putBytes(imageBytes).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBookCoverUrl(bookId: String, imageUrl: String): Result<Unit> {
        val docPath = "books/$bookId"
        return try {
            requireUserId()
            db.collection("books").document(bookId)
                .update(
                    mapOf(
                        "imageUrl" to imageUrl.take(1000),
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
                    val stock = book.stockCount.coerceIn(0L, 10000L)
                    batch.set(
                        docRef,
                        mapOf(
                            "title" to book.title.trim().take(180),
                            "author" to book.author.trim().take(160),
                            "publisher" to book.publisher.trim().take(120),
                            "category" to book.category,
                            "description" to book.description.trim().take(1500),
                            "priceUzs" to book.priceUzs.coerceIn(1000L, 50000000L),
                            "pages" to book.pages.coerceIn(0L, 5000L),
                            "publishYear" to book.publishYear.coerceIn(1900L, 2030L),
                            "language" to book.language.trim().ifBlank { "Oʻzbekcha" }.take(40),
                            "isbn" to book.isbn.trim().take(40),
                            "stockCount" to stock,
                            "inStock" to (stock > 0L),
                            "imageUrl" to book.imageUrl.trim().take(1000),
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
        imageBytes: ByteArray? = null
    ): Result<String> {
        val path = "books"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanAuthor = author.trim()
            val cleanPublisher = publisher.trim()
            val cleanDesc = description.trim()
            val cleanLang = language.trim().ifBlank { "Oʻzbekcha" }
            val cleanIsbn = isbn.trim()

            require(cleanTitle.length in 2..180) { "Kitob nomi 2 dan 180 belgigacha boʻlishi kerak" }
            require(cleanAuthor.length <= 160) { "Muallif ismi 160 belgidan oshmasligi kerak" }
            require(cleanPublisher.length <= 120) { "Nashriyot nomi 120 belgidan oshmasligi kerak" }
            require(cleanDesc.length <= 1500) { "Tavsif 1500 belgidan oshmasligi kerak" }
            require(priceUzs in 1000L..50000000L) { "Narx 1 000 dan 50 000 000 soʻmgacha boʻlishi kerak" }
            require(pages in 0L..5000L) { "Sahifalar soni 0 dan 5000 gacha boʻlishi kerak" }
            require(publishYear in 1900L..2030L) { "Nashr yili 1900–2030 oraligʻida boʻlishi kerak" }
            require(stockCount in 0L..10000L) { "Zaxira soni 0–10000 oraligʻida boʻlishi kerak" }

            val docRef = db.collection(path).document()
            val uploadedUrl = if (imageBytes != null) {
                uploadBookCover(docRef.id, imageBytes).getOrThrow()
            } else {
                ""
            }

            val payload = mapOf(
                "title" to cleanTitle,
                "author" to cleanAuthor,
                "publisher" to cleanPublisher,
                "category" to category.key,
                "description" to cleanDesc,
                "priceUzs" to priceUzs,
                "pages" to pages,
                "publishYear" to publishYear,
                "language" to cleanLang.take(40),
                "isbn" to cleanIsbn.take(40),
                "stockCount" to stockCount,
                "inStock" to (stockCount > 0L),
                "imageUrl" to uploadedUrl.take(1000),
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

    suspend fun updateBook(book: Book, newImageBytes: ByteArray? = null): Result<Unit> {
        val docPath = "books/${book.id}"
        return try {
            requireUserId()
            require(book.id.isNotBlank()) { "Kitob identifikatori boʻsh" }
            val cleanTitle = book.title.trim()
            require(cleanTitle.length in 2..180) { "Kitob nomi 2–180 belgi boʻlishi kerak" }
            require(book.priceUzs in 1000L..50000000L) { "Narx notoʻgʻri" }

            val finalImageUrl = if (newImageBytes != null) {
                uploadBookCover(book.id, newImageBytes).getOrThrow()
            } else {
                book.imageUrl
            }
            val stock = book.stockCount.coerceIn(0L, 10000L)

            db.collection("books").document(book.id)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "author" to book.author.trim().take(160),
                        "publisher" to book.publisher.trim().take(120),
                        "category" to book.category,
                        "description" to book.description.trim().take(1500),
                        "priceUzs" to book.priceUzs,
                        "pages" to book.pages.coerceIn(0L, 5000L),
                        "publishYear" to book.publishYear.coerceIn(1900L, 2030L),
                        "language" to book.language.trim().ifBlank { "Oʻzbekcha" }.take(40),
                        "isbn" to book.isbn.trim().take(40),
                        "stockCount" to stock,
                        "inStock" to (stock > 0L),
                        "imageUrl" to finalImageUrl.take(1000),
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

    // --- 3. User Profile (UID + Phone-keyed Mirror for Bot Unification) ---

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
        region: String,
        district: String,
        address: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            val cleanName = fullName.trim().ifBlank { auth.currentUser?.displayName ?: "Kitobxon" }.take(60)
            val normalizedPhone = normalizeUzPhone(phone).take(24)
            val cleanRegion = region.trim().take(60)
            val cleanDistrict = district.trim().take(60)
            val cleanAddress = address.trim().take(200)
            val combinedCity = listOf(cleanRegion, cleanDistrict).filter { it.isNotBlank() }.joinToString(", ").take(80)
            val roleValue = if (AdminConfig.isAdminEmail(auth.currentUser?.email, auth.currentUser?.isEmailVerified == true)) {
                "admin"
            } else {
                "customer"
            }

            suspend fun upsertProfileDoc(docId: String) {
                val docRef = db.collection("users").document(docId)
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    docRef.update(
                        mapOf(
                            "fullName" to cleanName,
                            "phone" to normalizedPhone,
                            "region" to cleanRegion,
                            "district" to cleanDistrict,
                            "address" to cleanAddress,
                            "defaultCity" to combinedCity,
                            "defaultAddress" to cleanAddress,
                            "role" to roleValue,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "fullName" to cleanName,
                            "phone" to normalizedPhone,
                            "region" to cleanRegion,
                            "district" to cleanDistrict,
                            "address" to cleanAddress,
                            "defaultCity" to combinedCity,
                            "defaultAddress" to cleanAddress,
                            "role" to roleValue,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            upsertProfileDoc(userId)
            if (isValidUzPhoneId(normalizedPhone)) {
                try {
                    upsertProfileDoc(normalizedPhone)
                } catch (_: Exception) {
                    // Phone doc may already belong to another UID or bot stub; primary UID profile still succeeded
                }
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
                        "imageUrl" to book.imageUrl.take(1000),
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
                    "imageUrl" to book.imageUrl.take(1000),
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

    suspend fun addLineItemsToCart(userId: String, lineItems: List<OrderLineItem>, catalogBooks: List<Book>): Result<Int> {
        return try {
            val bookById = catalogBooks.associateBy { it.id }
            val bookByTitle = catalogBooks.associateBy { it.title.trim().lowercase() }
            var addedCount = 0
            lineItems.forEach { item ->
                val resolvedBook = bookById[item.bookId]
                    ?: bookByTitle[item.title.trim().lowercase()]
                    ?: if (item.bookId.isNotBlank() && item.priceUzs >= 1000L) {
                        Book(
                            id = item.bookId,
                            title = item.title,
                            author = item.author,
                            priceUzs = item.priceUzs,
                            stockCount = 10L
                        )
                    } else null
                if (resolvedBook != null) {
                    addToCart(userId, resolvedBook, item.quantity.coerceIn(1L, 20L))
                    addedCount++
                }
            }
            Result.success(addedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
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

    // --- 5. Pending Checkouts for Telegram Bot Hand-off (/pending_checkouts/{id}) ---

    suspend fun createPendingCheckout(
        userId: String,
        cartItems: List<CartItem>,
        recipientName: String,
        phone: String,
        region: String,
        district: String,
        address: String
    ): Result<String> {
        val path = "pending_checkouts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            require(cartItems.isNotEmpty()) { "Savat boʻsh" }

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
            val total = cartItems.sumOf { it.lineTotalUzs() }.coerceAtLeast(1000L)
            val docRef = db.collection(path).document()

            val raw = mutableMapOf<String, Any?>(
                "userId" to uid,
                "items" to encodedItems,
                "itemCount" to itemCount,
                "totalUzs" to total,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val cleanPhone = normalizeUzPhone(phone).take(24)
            if (cleanPhone.isNotEmpty()) raw["userPhone"] = cleanPhone
            val cleanName = recipientName.trim().take(60)
            if (cleanName.isNotEmpty()) raw["recipientName"] = cleanName
            val cleanRegion = region.trim().take(60)
            if (cleanRegion.isNotEmpty()) raw["region"] = cleanRegion
            val cleanDistrict = district.trim().take(60)
            if (cleanDistrict.isNotEmpty()) raw["district"] = cleanDistrict
            val cleanAddress = address.trim().take(200)
            if (cleanAddress.isNotEmpty()) raw["address"] = cleanAddress

            @Suppress("UNCHECKED_CAST")
            val payload = raw.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- 6. Top-Level Orders, Receipt Uploads & Stock Transactions (/orders/{orderId}) ---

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
                    snapshot.documents.mapNotNull { it.toOrderCompat() }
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

    private suspend fun uploadOrderReceipt(userId: String, orderId: String, receiptBytes: ByteArray): String {
        val ref = storage.reference.child("receipts/$userId/$orderId.jpg")
        ref.putBytes(receiptBytes).await()
        return ref.downloadUrl.await().toString()
    }

    suspend fun placeOrder(
        userId: String,
        cartItems: List<CartItem>,
        recipientName: String,
        phone: String,
        deliveryType: DeliveryType,
        region: String,
        district: String,
        address: String,
        paymentMethod: PaymentMethod,
        receiptBytes: ByteArray?,
        notes: String
    ): Result<String> {
        val ordersPath = "orders"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            require(cartItems.isNotEmpty()) { "Savat boʻsh" }

            val cleanName = recipientName.trim()
            val cleanPhone = normalizeUzPhone(phone)
            val cleanRegion = region.trim()
            val cleanDistrict = district.trim()
            val effectiveAddress = if (deliveryType == DeliveryType.PICKUP) {
                "Doʻkondan olib ketish (Quva tumani, Diydor toʻyxonasi yonida)"
            } else {
                address.trim()
            }
            val effectiveCity = listOf(cleanRegion, cleanDistrict)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .ifBlank { cleanRegion }
                .take(80)

            require(cleanName.length in 2..60) { "Qabul qiluvchi ismi 2–60 belgidan iborat boʻlishi kerak" }
            require(cleanPhone.length in 7..24) { "Telefon raqamini toʻgʻri kiriting" }
            require(effectiveCity.length in 2..80) { "Viloyat va tumanni tanlang" }
            require(effectiveAddress.length in 4..200) { "Yetkazib berish manzilini toʻliq kiriting" }

            if (deliveryType != DeliveryType.PICKUP) {
                require(paymentMethod == PaymentMethod.CARD_TRANSFER) {
                    "Ushbu yetkazib berish usulida 100% oldindan karta orqali toʻlov talab qilinadi"
                }
                require(receiptBytes != null && receiptBytes.isNotEmpty()) {
                    "Buyurtma berishdan oldin toʻlov chekini yuklang"
                }
            } else {
                require(paymentMethod == PaymentMethod.CASH) {
                    "Doʻkondan olib ketishda naqd toʻlov tanlanadi"
                }
            }

            val orderDoc = db.collection(ordersPath).document()
            val uploadedReceiptUrl = if (receiptBytes != null && receiptBytes.isNotEmpty()) {
                uploadOrderReceipt(uid, orderDoc.id, receiptBytes)
            } else ""

            val initialStatus = if (paymentMethod == PaymentMethod.CARD_TRANSFER) {
                OrderStatus.PAYMENT_REVIEW
            } else {
                OrderStatus.PENDING
            }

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
                    statusKey = initialStatus.key,
                    note = if (initialStatus == OrderStatus.PAYMENT_REVIEW) {
                        "Chek yuklandi, admin tekshirmoqda (${deliveryType.label})"
                    } else {
                        "Doʻkondan olib ketish buyurtmasi qabul qilindi"
                    }
                ).encode()
            )

            val rawPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "orderCode" to orderCode,
                "recipientName" to cleanName,
                "phone" to cleanPhone,
                "userPhone" to cleanPhone,
                "deliveryType" to deliveryType.key,
                "region" to cleanRegion.take(60),
                "district" to cleanDistrict.take(60),
                "city" to effectiveCity,
                "address" to effectiveAddress,
                "paymentMethod" to paymentMethod.key,
                "status" to initialStatus.key,
                "estimatedDelivery" to deliveryType.etaLabel,
                "source" to "app",
                "items" to encodedItems,
                "statusHistory" to initialHistory,
                "itemCount" to itemCount,
                "subtotalUzs" to subtotal,
                "deliveryFeeUzs" to deliveryFee,
                "totalUzs" to total,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (uploadedReceiptUrl.isNotEmpty()) {
                rawPayload["receiptUrl"] = uploadedReceiptUrl.take(1000)
            }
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

            // Auto-save customer's profile so next checkout is pre-filled
            saveUserProfile(
                userId = userId,
                fullName = cleanName,
                phone = cleanPhone,
                region = cleanRegion,
                district = cleanDistrict,
                address = if (deliveryType == DeliveryType.PICKUP) "" else effectiveAddress
            )

            Result.success(orderCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ordersPath)
            Result.failure(e)
        }
    }

    suspend fun reuploadRejectedReceipt(
        userId: String,
        order: BookOrder,
        receiptBytes: ByteArray
    ): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            require(order.statusEnum() == OrderStatus.REJECTED) {
                "Faqat rad etilgan chekni qayta yuklash mumkin"
            }
            val url = uploadOrderReceipt(uid, "${order.id}_${System.currentTimeMillis()}", receiptBytes)
            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                OrderStatus.PAYMENT_REVIEW.key,
                "Yangi toʻlov cheki qayta yuklandi"
            ).encode()).takeLast(18)

            db.collection("orders").document(order.id)
                .update(
                    mapOf(
                        "receiptUrl" to url.take(1000),
                        "status" to OrderStatus.PAYMENT_REVIEW.key,
                        "rejectReason" to "",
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

    suspend fun cancelOrder(userId: String, order: BookOrder): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Foydalanuvchi mos emas." }
            val current = order.statusEnum()
            require(
                current == OrderStatus.PENDING ||
                    current == OrderStatus.PAYMENT_REVIEW ||
                    current == OrderStatus.REJECTED ||
                    current == OrderStatus.CONFIRMED
            ) {
                "Ushbu bosqichdagi buyurtmani bekor qilish mumkin emas."
            }
            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                OrderStatus.CANCELLED.key,
                "Buyurtma mijoz tomonidan bekor qilindi"
            ).encode()).takeLast(18)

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

    suspend fun confirmPaymentAndDecrementStock(order: BookOrder): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            requireUserId()
            val current = order.statusEnum()
            require(current == OrderStatus.PENDING || current == OrderStatus.PAYMENT_REVIEW) {
                "Buyurtma allaqachon tasdiqlangan yoki yakunlangan"
            }
            val lineItems = order.decodedItems()
            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                OrderStatus.CONFIRMED.key,
                "Toʻlov admin tomonidan tasdiqlandi va zaxira yangilandi"
            ).encode()).takeLast(18)

            db.runTransaction { tx ->
                val orderRef = db.collection("orders").document(order.id)
                val orderSnap = tx.get(orderRef)
                if (!orderSnap.exists()) {
                    throw IllegalStateException("Buyurtma topilmadi")
                }

                val bookUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Long>>()
                lineItems.forEach { item ->
                    if (item.bookId.isNotBlank()) {
                        val bookRef = db.collection("books").document(item.bookId)
                        val bookSnap = tx.get(bookRef)
                        if (bookSnap.exists()) {
                            val currentStock = (bookSnap.get("stockCount") as? Number)?.toLong() ?: 10L
                            val nextStock = (currentStock - item.quantity).coerceAtLeast(0L)
                            bookUpdates.add(bookRef to nextStock)
                        }
                    }
                }

                bookUpdates.forEach { (bookRef, nextStock) ->
                    tx.update(
                        bookRef,
                        mapOf(
                            "stockCount" to nextStock,
                            "inStock" to (nextStock > 0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    orderRef,
                    mapOf(
                        "status" to OrderStatus.CONFIRMED.key,
                        "statusHistory" to updatedHistory,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectOrderReceipt(order: BookOrder, reason: String): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            requireUserId()
            val cleanReason = reason.trim().ifBlank { "Toʻlov cheki aniq emas yoki summa mos kelmadi" }.take(300)
            require(order.statusEnum() == OrderStatus.PAYMENT_REVIEW) {
                "Faqat tekshirilayotgan chekni rad etish mumkin"
            }
            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                OrderStatus.REJECTED.key,
                "Chek rad etildi: $cleanReason"
            ).encode()).takeLast(18)

            db.collection("orders").document(order.id)
                .update(
                    mapOf(
                        "status" to OrderStatus.REJECTED.key,
                        "rejectReason" to cleanReason,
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
            require(!current.isTerminal()) {
                "Yakunlangan buyurtmani oʻzgartirib boʻlmaydi"
            }

            val cleanTrack = trekCode.trim().take(60)
            val finalNote = note.trim().ifBlank {
                when (nextStatus) {
                    OrderStatus.CONFIRMED -> "Admin tomonidan tasdiqlandi"
                    OrderStatus.PREPARING -> "Kitoblar qadoqlanmoqda"
                    OrderStatus.ON_THE_WAY -> if (cleanTrack.isNotBlank()) {
                        "${order.deliveryEnum().label}ga topshirildi (Trek: $cleanTrack)"
                    } else {
                        "${order.deliveryEnum().label} orqali yoʻlga chiqdi"
                    }
                    OrderStatus.DELIVERED -> "Buyurtma egasiga topshirildi"
                    OrderStatus.CANCELLED -> "Buyurtma admin tomonidan bekor qilindi"
                    OrderStatus.REJECTED -> "Toʻlov cheki rad etildi"
                    OrderStatus.PENDING, OrderStatus.PAYMENT_REVIEW -> nextStatus.description
                }
            }

            val updatedHistory = (order.statusHistory + StatusHistoryEntry(
                nextStatus.key,
                finalNote
            ).encode()).takeLast(18)

            val cleanEta = estimatedDelivery.trim().ifBlank {
                if (nextStatus == OrderStatus.DELIVERED) "Yetkazib berildi" else order.estimatedDelivery
            }.take(80)

            val updates = mutableMapOf<String, Any>(
                "status" to nextStatus.key,
                "statusHistory" to updatedHistory,
                "trekCode" to cleanTrack,
                "trackingCode" to cleanTrack,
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
