package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BookCoverAiAnalyzer
import com.example.ai.ExtractedBookInfo
import com.example.data.Book
import com.example.data.BookCategory
import com.example.data.BookOrder
import com.example.data.CartItem
import com.example.data.CoverPalette
import com.example.data.DeliveryType
import com.example.data.IqroRepository
import com.example.data.OrderStatus
import com.example.data.PaymentMethod
import com.example.data.PaymentSettings
import com.example.data.StoreConfig
import com.example.data.UiState
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BookSortOption(val label: String) {
    FEATURED("Tavsiya etilgan"),
    PRICE_LOW("Arzonroq avval"),
    PRICE_HIGH("Qimmatroq avval"),
    TITLE_AZ("Alifbo tartibida")
}

class IqroViewModel(
    private val repository: IqroRepository,
    private val currentUserId: String,
    val isAdmin: Boolean,
    private val bundledCsvBooks: List<Book>,
    private val aiAnalyzer: BookCoverAiAnalyzer = BookCoverAiAnalyzer()
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow(BookCategory.ALL)
    val selectedCategory: StateFlow<BookCategory> = _selectedCategory.asStateFlow()

    private val _sortOption = MutableStateFlow(BookSortOption.FEATURED)
    val sortOption: StateFlow<BookSortOption> = _sortOption.asStateFlow()

    private val _onlyInStock = MutableStateFlow(false)
    val onlyInStock: StateFlow<Boolean> = _onlyInStock.asStateFlow()

    private val _isActionBusy = MutableStateFlow(false)
    val isActionBusy: StateFlow<Boolean> = _isActionBusy.asStateFlow()

    private val _aiExtractionState = MutableStateFlow<UiState<ExtractedBookInfo>?>(null)
    val aiExtractionState: StateFlow<UiState<ExtractedBookInfo>?> = _aiExtractionState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val storeConfig: StateFlow<StoreConfig> = repository.observeStoreConfig()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = StoreConfig()
        )

    val paymentSettings: StateFlow<PaymentSettings> = repository.observePaymentSettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = PaymentSettings()
        )

    private val firestoreBooksFlow = repository.observeBooks(isAdmin = isAdmin)
        .map<List<Book>, UiState<List<Book>>> { cloudBooks ->
            if (cloudBooks.isNotEmpty()) {
                UiState.Success(cloudBooks)
            } else {
                UiState.Success(bundledCsvBooks)
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing books, using bundled CSV fallback", rootError)
            if (bundledCsvBooks.isNotEmpty()) {
                emit(UiState.Success(bundledCsvBooks))
            } else {
                emit(UiState.Error(rootError.localizedMessage ?: "Kitoblar bazasini yuklashda xatolik"))
            }
        }

    val booksState: StateFlow<UiState<List<Book>>> = firestoreBooksFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = if (bundledCsvBooks.isNotEmpty()) UiState.Success(bundledCsvBooks) else UiState.Loading
    )

    val cloudBookCount: StateFlow<Int> = repository.observeBooks(isAdmin = isAdmin)
        .map { it.size }
        .catch { emit(0) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val filteredBooks: StateFlow<List<Book>> = combine(
        booksState,
        _searchQuery,
        _selectedCategory,
        _sortOption,
        _onlyInStock
    ) { state, query, category, sort, inStockOnly ->
        val allBooks = (state as? UiState.Success)?.data ?: emptyList()
        val q = query.trim().lowercase()
        val filtered = allBooks.filter { book ->
            val matchesVisible = isAdmin || book.active
            val matchesCategory = category == BookCategory.ALL || book.category == category.key
            val matchesStock = !inStockOnly || book.isAvailable
            val matchesQuery = q.isEmpty() ||
                book.title.lowercase().contains(q) ||
                book.author.lowercase().contains(q) ||
                book.publisher.lowercase().contains(q) ||
                book.isbn.lowercase().contains(q) ||
                book.categoryEnum().label.lowercase().contains(q)
            matchesVisible && matchesCategory && matchesStock && matchesQuery
        }
        when (sort) {
            BookSortOption.FEATURED -> filtered.sortedWith(
                compareByDescending<Book> { it.featured }.thenBy { it.title }
            )
            BookSortOption.PRICE_LOW -> filtered.sortedBy { it.priceUzs }
            BookSortOption.PRICE_HIGH -> filtered.sortedByDescending { it.priceUzs }
            BookSortOption.TITLE_AZ -> filtered.sortedBy { it.title.lowercase() }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = bundledCsvBooks
    )

    val cartState: StateFlow<UiState<List<CartItem>>> = repository.observeCart(currentUserId)
        .map<List<CartItem>, UiState<List<CartItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cart", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Savatni yuklashda xatolik"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val ordersState: StateFlow<UiState<List<BookOrder>>> = repository.observeOrders(currentUserId, asAdmin = false)
        .map<List<BookOrder>, UiState<List<BookOrder>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user orders", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Buyurtmalarni yuklashda xatolik"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val adminOrdersState: StateFlow<UiState<List<BookOrder>>> = if (isAdmin) {
        repository.observeOrders(currentUserId, asAdmin = true)
            .map<List<BookOrder>, UiState<List<BookOrder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing admin orders", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Barcha buyurtmalarni yuklashda xatolik"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )
    } else {
        MutableStateFlow<UiState<List<BookOrder>>>(UiState.Success(emptyList())).asStateFlow()
    }

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    init {
        if (isAdmin && bundledCsvBooks.isNotEmpty()) {
            viewModelScope.launch {
                repository.syncBooksToFirestore(bundledCsvBooks, onlyIfSmall = true)
                    .onSuccess { added ->
                        if (added > 0) {
                            _events.tryEmit("Baza avtomatik sinxronlandi: $added ta kitob yuklandi")
                        }
                    }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: BookCategory) {
        _selectedCategory.value = category
    }

    fun setSortOption(option: BookSortOption) {
        _sortOption.value = option
    }

    fun toggleInStockOnly() {
        _onlyInStock.value = !_onlyInStock.value
    }

    fun addToCart(book: Book, quantity: Long = 1L) {
        if (!book.isAvailable) {
            _events.tryEmit("Uzr, ushbu kitob vaqtincha tugagan")
            return
        }
        viewModelScope.launch {
            repository.addToCart(currentUserId, book, quantity)
                .onSuccess {
                    _events.tryEmit("«${book.title}» savatga qoʻshildi")
                }
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Savatga qoʻshishda xatolik")
                }
        }
    }

    fun reorderFromOrder(order: BookOrder, onGoToCart: () -> Unit) {
        val currentBooks = (booksState.value as? UiState.Success)?.data ?: bundledCsvBooks
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.addLineItemsToCart(currentUserId, order.decodedItems(), currentBooks)
                .onSuccess { count ->
                    _isActionBusy.value = false
                    if (count > 0) {
                        _events.tryEmit("$count ta kitob savatga qoʻshildi")
                        onGoToCart()
                    } else {
                        _events.tryEmit("Kitoblarni savatga qaytarib boʻlmadi")
                    }
                }
                .onFailure { err ->
                    _isActionBusy.value = false
                    _events.tryEmit(err.localizedMessage ?: "Qayta buyurtmada xatolik")
                }
        }
    }

    fun updateCartQuantity(bookId: String, newQty: Long) {
        viewModelScope.launch {
            repository.updateCartQuantity(currentUserId, bookId, newQty)
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Savatni yangilashda xatolik")
                }
        }
    }

    fun removeFromCart(bookId: String) {
        viewModelScope.launch {
            repository.removeFromCart(currentUserId, bookId)
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Oʻchirishda xatolik")
                }
        }
    }

    fun placeOrder(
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
        onOrderPlaced: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.placeOrder(
                userId = currentUserId,
                cartItems = cartItems,
                recipientName = recipientName,
                phone = phone,
                deliveryType = deliveryType,
                region = region,
                district = district,
                address = address,
                paymentMethod = paymentMethod,
                receiptBytes = receiptBytes,
                notes = notes
            ).onSuccess { orderCode ->
                _isActionBusy.value = false
                _events.tryEmit("Buyurtma $orderCode muvaffaqiyatli yuborildi!")
                onOrderPlaced(orderCode)
            }.onFailure { err ->
                _isActionBusy.value = false
                _events.tryEmit(err.localizedMessage ?: "Buyurtma berishda xatolik")
            }
        }
    }

    fun createPendingCheckoutForTelegram(
        cartItems: List<CartItem>,
        recipientName: String,
        phone: String,
        region: String,
        district: String,
        address: String,
        onReady: (deepLink: String) -> Unit
    ) {
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.createPendingCheckout(
                userId = currentUserId,
                cartItems = cartItems,
                recipientName = recipientName,
                phone = phone,
                region = region,
                district = district,
                address = address
            ).onSuccess { checkoutId ->
                _isActionBusy.value = false
                onReady(storeConfig.value.botCheckoutDeepLink(checkoutId))
            }.onFailure { err ->
                _isActionBusy.value = false
                _events.tryEmit(err.localizedMessage ?: "Telegram botga yuborishda xatolik")
            }
        }
    }

    fun reuploadRejectedReceipt(
        order: BookOrder,
        receiptBytes: ByteArray,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.reuploadRejectedReceipt(currentUserId, order, receiptBytes)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("Yangi chek yuklandi, admin koʻrib chiqmoqda")
                    onSuccess()
                }
                .onFailure { err ->
                    _isActionBusy.value = false
                    _events.tryEmit(err.localizedMessage ?: "Chekni yuklashda xatolik")
                }
        }
    }

    fun cancelOrder(order: BookOrder) {
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.cancelOrder(currentUserId, order)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("Buyurtma ${order.orderCode} bekor qilindi")
                }
                .onFailure {
                    _isActionBusy.value = false
                    _events.tryEmit(it.localizedMessage ?: "Bekor qilishda xatolik")
                }
        }
    }

    fun saveUserProfile(
        fullName: String,
        phone: String,
        region: String,
        district: String,
        address: String
    ) {
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.saveUserProfile(
                userId = currentUserId,
                fullName = fullName,
                phone = phone,
                region = region,
                district = district,
                address = address
            ).onSuccess {
                _isActionBusy.value = false
                _events.tryEmit("Profil maʻlumotlari saqlandi")
            }.onFailure {
                _isActionBusy.value = false
                _events.tryEmit(it.localizedMessage ?: "Saqlashda xatolik")
            }
        }
    }

    // --- Admin Actions ---

    fun syncBundledCsvCatalog() {
        importBooksList(bundledCsvBooks)
    }

    fun importBooksList(books: List<Book>) {
        if (!isAdmin) return
        if (books.isEmpty()) {
            _events.tryEmit("CSV fayl boʻsh yoki formati mos emas")
            return
        }
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.syncBooksToFirestore(books, onlyIfSmall = false)
                .onSuccess { count ->
                    _isActionBusy.value = false
                    _events.tryEmit("$count ta kitob bulutli bazaga sinxronlandi")
                }
                .onFailure {
                    _isActionBusy.value = false
                    _events.tryEmit(it.localizedMessage ?: "Sinxronlashda xatolik")
                }
        }
    }

    fun analyzeBookCoverWithAi(bitmap: Bitmap) {
        if (!isAdmin) return
        viewModelScope.launch {
            _aiExtractionState.value = UiState.Loading
            aiAnalyzer.extractBookInfo(bitmap)
                .onSuccess { info ->
                    _aiExtractionState.value = UiState.Success(info)
                    if (info.title.isBlank()) {
                        _events.tryEmit("Muqovadan matn topilmadi, iltimos qoʻlda kiriting")
                    } else {
                        _events.tryEmit("AI muqovadan maʻlumotlarni oʻqidi")
                    }
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "AI tahlilida xatolik"
                    _aiExtractionState.value = UiState.Error(msg)
                    _events.tryEmit(msg)
                }
        }
    }

    fun clearAiExtraction() {
        _aiExtractionState.value = null
    }

    fun uploadCoverForExistingBook(book: Book, imageBytes: ByteArray) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.uploadBookCover(book.id, imageBytes)
                .onSuccess { url ->
                    repository.updateBookCoverUrl(book.id, url)
                        .onSuccess {
                            _isActionBusy.value = false
                            _events.tryEmit("«${book.title}» muqovasi yuklandi")
                        }
                        .onFailure { err ->
                            _isActionBusy.value = false
                            _events.tryEmit(err.localizedMessage ?: "Rasm havolasini saqlashda xatolik")
                        }
                }
                .onFailure { err ->
                    _isActionBusy.value = false
                    _events.tryEmit(err.localizedMessage ?: "Rasmni yuklashda xatolik")
                }
        }
    }

    fun addBookToCatalog(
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
    ) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.addBookToCatalog(
                title = title,
                author = author,
                publisher = publisher,
                category = category,
                description = description,
                priceUzs = priceUzs,
                pages = pages,
                publishYear = publishYear,
                language = language,
                isbn = isbn,
                stockCount = stockCount,
                coverPalette = coverPalette,
                featured = featured,
                imageBytes = imageBytes
            ).onSuccess {
                _isActionBusy.value = false
                _events.tryEmit("Yangi kitob bazaga qoʻshildi")
                onDone()
            }.onFailure {
                _isActionBusy.value = false
                _events.tryEmit(it.localizedMessage ?: "Kitob qoʻshishda xatolik")
            }
        }
    }

    fun updateBookInCatalog(book: Book, newImageBytes: ByteArray?, onDone: () -> Unit) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.updateBook(book, newImageBytes)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("«${book.title}» yangilandi")
                    onDone()
                }
                .onFailure {
                    _isActionBusy.value = false
                    _events.tryEmit(it.localizedMessage ?: "Yangilashda xatolik")
                }
        }
    }

    fun toggleBookActive(book: Book) {
        if (!isAdmin) return
        viewModelScope.launch {
            repository.toggleBookActive(book)
                .onSuccess {
                    _events.tryEmit(
                        if (!book.active) "«${book.title}» sotuvga chiqarildi"
                        else "«${book.title}» vaqtincha yashirildi"
                    )
                }
                .onFailure {
                    _events.tryEmit(it.localizedMessage ?: "Holatni oʻzgartirishda xatolik")
                }
        }
    }

    fun deleteBookFromCatalog(book: Book) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.deleteBook(book.id)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("«${book.title}» oʻchirildi")
                }
                .onFailure {
                    _isActionBusy.value = false
                    _events.tryEmit(it.localizedMessage ?: "Oʻchirishda xatolik")
                }
        }
    }

    fun confirmPaymentAndDecrementStock(order: BookOrder, onDone: () -> Unit) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.confirmPaymentAndDecrementStock(order)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("${order.orderCode} toʻlovi tasdiqlandi va zaxira yangilandi")
                    onDone()
                }
                .onFailure { err ->
                    _isActionBusy.value = false
                    _events.tryEmit(err.localizedMessage ?: "Tasdiqlashda xatolik")
                }
        }
    }

    fun rejectOrderReceipt(order: BookOrder, reason: String, onDone: () -> Unit) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.rejectOrderReceipt(order, reason)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("${order.orderCode} cheki rad etildi")
                    onDone()
                }
                .onFailure { err ->
                    _isActionBusy.value = false
                    _events.tryEmit(err.localizedMessage ?: "Rad etishda xatolik")
                }
        }
    }

    fun updateOrderByAdmin(
        order: BookOrder,
        nextStatus: OrderStatus,
        trekCode: String,
        postalFeeUzs: Long,
        courierName: String,
        courierPhone: String,
        estimatedDelivery: String,
        note: String,
        onDone: () -> Unit
    ) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.updateOrderByAdmin(
                order = order,
                nextStatus = nextStatus,
                trekCode = trekCode,
                postalFeeUzs = postalFeeUzs,
                courierName = courierName,
                courierPhone = courierPhone,
                estimatedDelivery = estimatedDelivery,
                note = note
            ).onSuccess {
                _isActionBusy.value = false
                _events.tryEmit("Buyurtma ${order.orderCode} holati yangilandi")
                onDone()
            }.onFailure {
                _isActionBusy.value = false
                _events.tryEmit(it.localizedMessage ?: "Buyurtmani yangilashda xatolik")
            }
        }
    }

    fun saveStoreConfig(config: StoreConfig) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.saveStoreConfig(config)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("Doʻkon sozlamalari saqlandi")
                }
                .onFailure {
                    _isActionBusy.value = false
                    _events.tryEmit(it.localizedMessage ?: "Sozlamalarni saqlashda xatolik")
                }
        }
    }

    fun savePaymentSettings(cardNumber: String, cardHolder: String) {
        if (!isAdmin) return
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.savePaymentSettings(cardNumber, cardHolder)
                .onSuccess {
                    _isActionBusy.value = false
                    _events.tryEmit("Toʻlov karta sozlamalari saqlandi")
                }
                .onFailure {
                    _isActionBusy.value = false
                    _events.tryEmit(it.localizedMessage ?: "Karta sozlamalarini saqlashda xatolik")
                }
        }
    }

    private companion object {
        const val TAG = "IqroVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
