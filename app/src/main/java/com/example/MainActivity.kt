package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.AdminConfig
import com.example.data.CsvCatalogLoader
import com.example.data.IqroRepository
import com.example.data.OrderStatus
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.ui.IqroViewModel
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CartAndCheckoutScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.IqroTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class IqroDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CATALOG("catalog", R.string.nav_catalog, Icons.Filled.MenuBook, Icons.Outlined.MenuBook, "nav_catalog"),
    CART("cart", R.string.nav_cart, Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart, "nav_cart"),
    ORDERS("orders", R.string.nav_orders, Icons.Filled.LocalShipping, Icons.Outlined.LocalShipping, "nav_orders"),
    ADMIN("admin", R.string.nav_admin, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin"),
    PROFILE("profile", R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val themePrefs = remember(context) { ThemePreferences(context) }
            val isDarkMode by themePrefs.darkModeFlow.collectAsStateWithLifecycle(initialValue = false)

            IqroTheme(darkTheme = isDarkMode) {
                AppNavigation(
                    isDarkMode = isDarkMode,
                    onToggleDarkMode = { enabled ->
                        scope.launch { themePrefs.setDarkMode(enabled) }
                    }
                )
            }
        }
    }
}

@Composable
fun AppNavigation(
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = { },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val isAdmin = AdminConfig.isAdminEmail(user.email, user.isEmailVerified)
        key(user.uid, isAdmin) {
            IqroMainShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "",
                userEmail = user.email ?: "",
                isAdmin = isAdmin,
                isDarkMode = isDarkMode,
                onToggleDarkMode = onToggleDarkMode,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IqroMainShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    isAdmin: Boolean,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val viewModel: IqroViewModel = viewModel(
        key = "${currentUserId}_$isAdmin",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val csvBooks = CsvCatalogLoader.loadBundledCatalog(app)
                IqroViewModel(
                    repository = IqroRepository(db),
                    currentUserId = currentUserId,
                    isAdmin = isAdmin,
                    bundledCsvBooks = csvBooks
                )
            }
        }
    )

    val booksState by viewModel.booksState.collectAsStateWithLifecycle()
    val filteredBooks by viewModel.filteredBooks.collectAsStateWithLifecycle()
    val cloudBookCount by viewModel.cloudBookCount.collectAsStateWithLifecycle()
    val storeConfig by viewModel.storeConfig.collectAsStateWithLifecycle()
    val paymentSettings by viewModel.paymentSettings.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val onlyInStock by viewModel.onlyInStock.collectAsStateWithLifecycle()
    val cartState by viewModel.cartState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminOrdersState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isActionBusy by viewModel.isActionBusy.collectAsStateWithLifecycle()
    val aiExtractionState by viewModel.aiExtractionState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var currentDestination by rememberSaveable { mutableStateOf(IqroDestination.CATALOG) }

    val visibleDestinations = remember(isAdmin) {
        if (isAdmin) {
            IqroDestination.entries.toList()
        } else {
            IqroDestination.entries.filter { it != IqroDestination.ADMIN }
        }
    }

    LaunchedEffect(isAdmin) {
        if (!isAdmin && currentDestination == IqroDestination.ADMIN) {
            currentDestination = IqroDestination.CATALOG
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = currentDestination != IqroDestination.CATALOG) {
        currentDestination = IqroDestination.CATALOG
    }

    val cartBadgeCount = (cartState as? UiState.Success)?.data?.sumOf { it.quantity }?.toInt() ?: 0
    val activeOrdersCount = (ordersState as? UiState.Success)?.data?.count {
        !it.statusEnum().isTerminal()
    } ?: 0
    val pendingAdminOrdersCount = if (isAdmin) {
        (adminOrdersState as? UiState.Success)?.data?.count {
            val status = it.statusEnum()
            status == OrderStatus.PENDING || status == OrderStatus.PAYMENT_REVIEW
        } ?: 0
    } else 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (currentDestination) {
                                IqroDestination.CATALOG -> storeConfig.storeName
                                IqroDestination.CART -> stringResource(R.string.nav_cart)
                                IqroDestination.ORDERS -> stringResource(R.string.nav_orders)
                                IqroDestination.ADMIN -> "Admin Panel"
                                IqroDestination.PROFILE -> stringResource(R.string.nav_profile)
                            },
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        visibleDestinations.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    DestinationIcon(
                                        destination = dest,
                                        selected = selected,
                                        cartBadgeCount = cartBadgeCount,
                                        activeOrdersCount = activeOrdersCount,
                                        pendingAdminCount = pendingAdminOrdersCount
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        visibleDestinations.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    DestinationIcon(
                                        destination = dest,
                                        selected = selected,
                                        cartBadgeCount = cartBadgeCount,
                                        activeOrdersCount = activeOrdersCount,
                                        pendingAdminCount = pendingAdminOrdersCount
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentDestination) {
                        IqroDestination.CATALOG -> CatalogScreen(
                            booksState = booksState,
                            filteredBooks = filteredBooks,
                            storeConfig = storeConfig,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            sortOption = sortOption,
                            onlyInStock = onlyInStock,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onCategorySelected = viewModel::selectCategory,
                            onSortSelected = viewModel::setSortOption,
                            onToggleInStock = viewModel::toggleInStockOnly,
                            onAddToCart = viewModel::addToCart
                        )
                        IqroDestination.CART -> CartAndCheckoutScreen(
                            cartState = cartState,
                            userProfile = userProfile,
                            storeConfig = storeConfig,
                            paymentSettings = paymentSettings,
                            defaultDisplayName = userDisplayName,
                            isActionBusy = isActionBusy,
                            onUpdateQuantity = viewModel::updateCartQuantity,
                            onRemoveItem = viewModel::removeFromCart,
                            onBrowseCatalog = { currentDestination = IqroDestination.CATALOG },
                            onPlaceOrder = { items, name, phone, delivery, region, district, addr, pay, receiptBytes, notes, onSuccess ->
                                viewModel.placeOrder(
                                    cartItems = items,
                                    recipientName = name,
                                    phone = phone,
                                    deliveryType = delivery,
                                    region = region,
                                    district = district,
                                    address = addr,
                                    paymentMethod = pay,
                                    receiptBytes = receiptBytes,
                                    notes = notes
                                ) { orderCode ->
                                    onSuccess(orderCode)
                                    currentDestination = IqroDestination.ORDERS
                                }
                            },
                            onCreatePendingCheckout = viewModel::createPendingCheckoutForTelegram,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                        IqroDestination.ORDERS -> OrdersScreen(
                            ordersState = ordersState,
                            isActionBusy = isActionBusy,
                            onCancelOrder = viewModel::cancelOrder,
                            onReuploadReceipt = { order, bytes ->
                                viewModel.reuploadRejectedReceipt(order, bytes)
                            },
                            onReorder = { order ->
                                viewModel.reorderFromOrder(order) {
                                    currentDestination = IqroDestination.CART
                                }
                            },
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            },
                            onBrowseCatalog = { currentDestination = IqroDestination.CATALOG }
                        )
                        IqroDestination.ADMIN -> if (isAdmin) {
                            AdminScreen(
                                adminOrdersState = adminOrdersState,
                                booksState = booksState,
                                cloudBookCount = cloudBookCount,
                                storeConfig = storeConfig,
                                paymentSettings = paymentSettings,
                                isActionBusy = isActionBusy,
                                aiExtractionState = aiExtractionState,
                                onAnalyzeCoverWithAi = viewModel::analyzeBookCoverWithAi,
                                onClearAiState = viewModel::clearAiExtraction,
                                onSyncBundledCsv = viewModel::syncBundledCsvCatalog,
                                onImportCustomCsv = viewModel::importBooksList,
                                onUploadBookCover = viewModel::uploadCoverForExistingBook,
                                onAddBook = viewModel::addBookToCatalog,
                                onUpdateBook = viewModel::updateBookInCatalog,
                                onToggleBookActive = viewModel::toggleBookActive,
                                onDeleteBook = viewModel::deleteBookFromCatalog,
                                onConfirmPayment = viewModel::confirmPaymentAndDecrementStock,
                                onRejectReceipt = viewModel::rejectOrderReceipt,
                                onUpdateOrder = viewModel::updateOrderByAdmin,
                                onSaveStoreConfig = viewModel::saveStoreConfig,
                                onSavePaymentSettings = viewModel::savePaymentSettings
                            )
                        }
                        IqroDestination.PROFILE -> ProfileScreen(
                            displayName = userDisplayName,
                            email = userEmail,
                            isAdmin = isAdmin,
                            isDarkMode = isDarkMode,
                            onToggleDarkMode = onToggleDarkMode,
                            storeConfig = storeConfig,
                            userProfile = userProfile,
                            isActionBusy = isActionBusy,
                            onSaveProfile = viewModel::saveUserProfile,
                            onOpenAdminTab = {
                                if (isAdmin) currentDestination = IqroDestination.ADMIN
                            },
                            onOpenTelegramError = { msg ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            onSignOutClick = onSignOut
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(
    destination: IqroDestination,
    selected: Boolean,
    cartBadgeCount: Int,
    activeOrdersCount: Int,
    pendingAdminCount: Int
) {
    val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
    val badgeCount = when (destination) {
        IqroDestination.CART -> cartBadgeCount
        IqroDestination.ORDERS -> activeOrdersCount
        IqroDestination.ADMIN -> pendingAdminCount
        else -> 0
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(if (badgeCount > 99) "99+" else "$badgeCount") }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(destination.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(destination.labelRes))
    }
}
