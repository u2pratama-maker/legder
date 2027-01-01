package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.performSignOut
import com.example.data.model.AssetType
import com.example.data.model.InvestmentHolding
import com.example.data.model.LedgerTransaction
import com.example.data.model.TransactionType
import com.example.data.repository.LedgerRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InvestmentEditorSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.InvestmentsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.OverviewScreen
import com.example.viewmodel.LedgerViewModel
import com.example.viewmodel.TypeFilter
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class LedgerTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    OVERVIEW("Overview", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    LEDGER("Ledger", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    INVESTMENTS("Invest", Icons.Rounded.ShowChart, Icons.Outlined.ShowChart),
    ANALYTICS("Analytics", Icons.Rounded.PieChart, Icons.Outlined.PieChart),
    CHAT("AI Chat", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
}

@Composable
fun LedgerApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedLedgerShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedLedgerShell(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: LedgerViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LedgerViewModel(LedgerRepository(db), currentUserId)
            }
        },
    )

    val summaryState by viewModel.summaryState.collectAsStateWithLifecycle()
    val portfolioState by viewModel.portfolioState.collectAsStateWithLifecycle()
    val marketState by viewModel.marketState.collectAsStateWithLifecycle()
    val isRefreshingMarket by viewModel.isRefreshingMarket.collectAsStateWithLifecycle()
    val suggestionState by viewModel.suggestionState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatSending by viewModel.isChatSending.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val typeFilter by viewModel.typeFilter.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val assetTypeFilter by viewModel.assetTypeFilter.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(LedgerTab.OVERVIEW) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var editorInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var editingTransaction by remember { mutableStateOf<LedgerTransaction?>(null) }
    var showInvestmentSheet by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<InvestmentHolding?>(null) }
    var prefillInvestName by remember { mutableStateOf("") }
    var prefillInvestType by remember { mutableStateOf(AssetType.STOCK) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    // Return to Overview tab on system back from secondary tabs
    BackHandler(enabled = currentTab != LedgerTab.OVERVIEW) {
        currentTab = LedgerTab.OVERVIEW
    }

    val openNewEditor: (TransactionType) -> Unit = { type ->
        editingTransaction = null
        editorInitialType = type
        showEditorSheet = true
    }

    val openEditEditor: (LedgerTransaction) -> Unit = { tx ->
        editingTransaction = tx
        editorInitialType = tx.resolvedType()
        showEditorSheet = true
    }

    val currency = settings.resolvedCurrency()

    LaunchedEffect(currentTab, currency) {
        if (currentTab == LedgerTab.INVESTMENTS || currentTab == LedgerTab.CHAT) {
            viewModel.ensureMarketLoaded(currency)
        }
    }

    LaunchedEffect(currentTab, marketState, currency) {
        if (currentTab == LedgerTab.INVESTMENTS && marketState is UiState.Success) {
            viewModel.ensureDailySuggestions(currency)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = when (currentTab) {
                                    LedgerTab.OVERVIEW -> stringResource(R.string.app_name)
                                    LedgerTab.LEDGER -> "Ledger"
                                    LedgerTab.INVESTMENTS -> "Investments"
                                    LedgerTab.ANALYTICS -> "Analytics"
                                    LedgerTab.CHAT -> "Ledgerly AI"
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    },
                    actions = {
                        if (currentTab == LedgerTab.CHAT && chatMessages.isNotEmpty()) {
                            IconButton(
                                onClick = viewModel::clearChat,
                                modifier = Modifier.testTag("clear_chat_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = "Clear chat",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("profile_settings_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                val initial = (userDisplayName?.firstOrNull() ?: userEmail?.firstOrNull() ?: 'U').uppercaseChar()
                                Text(
                                    text = initial.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        LedgerTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentTab != LedgerTab.CHAT) {
                    FloatingActionButton(
                        onClick = {
                            if (currentTab == LedgerTab.INVESTMENTS) {
                                editingInvestment = null
                                showInvestmentSheet = true
                            } else {
                                openNewEditor(TransactionType.EXPENSE)
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("fab_add_transaction"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (currentTab == LedgerTab.INVESTMENTS) {
                                "Add Investment"
                            } else {
                                stringResource(R.string.add_transaction)
                            },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LedgerTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)

                    when (val state = summaryState) {
                        UiState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Syncing your ledger…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        is UiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                EmptyStateCard(
                                    title = "Couldn't load your ledger",
                                    subtitle = state.message,
                                )
                            }
                        }

                        is UiState.Success -> {
                            val summary = state.data
                            when (currentTab) {
                                LedgerTab.OVERVIEW -> OverviewScreen(
                                    summary = summary,
                                    currency = currency,
                                    monthlyBudgetCents = settings.monthlyBudgetCents,
                                    onPreviousMonth = { viewModel.shiftMonth(-1) },
                                    onNextMonth = { viewModel.shiftMonth(1) },
                                    onSelectMonth = viewModel::selectMonth,
                                    onQuickAdd = openNewEditor,
                                    onEditTransaction = openEditEditor,
                                    onEditBudget = { showSettingsSheet = true },
                                    onSeeAllTransactions = { currentTab = LedgerTab.LEDGER },
                                    modifier = contentModifier,
                                )

                                LedgerTab.LEDGER -> LedgerScreen(
                                    summary = summary,
                                    currency = currency,
                                    searchQuery = searchQuery,
                                    typeFilter = typeFilter,
                                    categoryFilter = categoryFilter,
                                    onPreviousMonth = { viewModel.shiftMonth(-1) },
                                    onNextMonth = { viewModel.shiftMonth(1) },
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onTypeFilterChange = viewModel::updateTypeFilter,
                                    onClearCategoryFilter = { viewModel.toggleCategoryFilter(null) },
                                    onClearAllFilters = viewModel::clearFilters,
                                    onEditTransaction = openEditEditor,
                                    onAddNew = { openNewEditor(TransactionType.EXPENSE) },
                                    modifier = contentModifier,
                                )

                                LedgerTab.INVESTMENTS -> {
                                    when (val pState = portfolioState) {
                                        UiState.Loading -> Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = "Loading portfolio…",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }

                                        is UiState.Error -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(24.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            EmptyStateCard(
                                                title = "Couldn't load investments",
                                                subtitle = pState.message,
                                            )
                                        }

                                        is UiState.Success -> InvestmentsScreen(
                                            portfolio = pState.data,
                                            currency = currency,
                                            selectedFilter = assetTypeFilter,
                                            marketState = marketState,
                                            isRefreshingMarket = isRefreshingMarket,
                                            suggestionState = suggestionState,
                                            onRefreshMarket = { viewModel.refreshMarketData(currency) },
                                            onTrackMarketQuote = { quote ->
                                                editingInvestment = null
                                                prefillInvestName = if (quote.id == "bitcoin") "Bitcoin (BTC)" else "Gold"
                                                prefillInvestType = if (quote.id == "bitcoin") AssetType.CRYPTO else AssetType.GOLD
                                                showInvestmentSheet = true
                                            },
                                            onGenerateSuggestions = { viewModel.refreshDailySuggestions(currency) },
                                            onTrackSuggestionAsset = { assetLabel ->
                                                val lower = assetLabel.lowercase()
                                                editingInvestment = null
                                                when {
                                                    "bitcoin" in lower || "btc" in lower -> {
                                                        prefillInvestName = "Bitcoin (BTC)"
                                                        prefillInvestType = AssetType.CRYPTO
                                                        showInvestmentSheet = true
                                                    }
                                                    "gold" in lower || "xau" in lower -> {
                                                        prefillInvestName = "Gold"
                                                        prefillInvestType = AssetType.GOLD
                                                        showInvestmentSheet = true
                                                    }
                                                }
                                            },
                                            onFilterSelected = viewModel::selectAssetTypeFilter,
                                            onAddInvestment = {
                                                editingInvestment = null
                                                prefillInvestName = ""
                                                prefillInvestType = AssetType.STOCK
                                                showInvestmentSheet = true
                                            },
                                            onEditInvestment = { holding ->
                                                editingInvestment = holding
                                                showInvestmentSheet = true
                                            },
                                            modifier = contentModifier,
                                        )
                                    }
                                }

                                LedgerTab.ANALYTICS -> AnalyticsScreen(
                                    summary = summary,
                                    currency = currency,
                                    monthlyBudgetCents = settings.monthlyBudgetCents,
                                    onPreviousMonth = { viewModel.shiftMonth(-1) },
                                    onNextMonth = { viewModel.shiftMonth(1) },
                                    onEditBudget = { showSettingsSheet = true },
                                    onCategorySelected = { cat ->
                                        viewModel.updateTypeFilter(
                                            if (cat.type == TransactionType.INCOME) TypeFilter.INCOME
                                            else TypeFilter.EXPENSE
                                        )
                                        viewModel.toggleCategoryFilter(cat)
                                        currentTab = LedgerTab.LEDGER
                                    },
                                    modifier = contentModifier,
                                )

                                LedgerTab.CHAT -> AiChatScreen(
                                    messages = chatMessages,
                                    isSending = isChatSending,
                                    onSendMessage = viewModel::sendChatMessage,
                                    onStopStreaming = viewModel::stopChatStreaming,
                                    onRetryLast = viewModel::retryLastChatMessage,
                                    modifier = contentModifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        TransactionEditorSheet(
            initialType = editorInitialType,
            existing = editingTransaction,
            currency = currency,
            isSaving = isSaving,
            onDismiss = { showEditorSheet = false },
            onSave = { existingId, type, amountCents, title, category, note, dateEpochDay, onError ->
                viewModel.saveTransaction(
                    existingId = existingId,
                    type = type,
                    amountCents = amountCents,
                    title = title,
                    category = category,
                    note = note,
                    dateEpochDay = dateEpochDay,
                    onSuccess = { showEditorSheet = false },
                    onError = onError,
                )
            },
            onDelete = { id ->
                showEditorSheet = false
                viewModel.deleteTransaction(id)
            },
        )
    }

    if (showInvestmentSheet) {
        InvestmentEditorSheet(
            existing = editingInvestment,
            currency = currency,
            isSaving = isSaving,
            prefillName = prefillInvestName,
            prefillAssetType = prefillInvestType,
            onDismiss = { showInvestmentSheet = false },
            onSave = { existingId, name, assetType, unitsMilli, costBasisCents, currentValueCents, note, purchaseEpochDay, onError ->
                viewModel.saveInvestment(
                    existingId = existingId,
                    name = name,
                    assetType = assetType,
                    unitsMilli = unitsMilli,
                    costBasisCents = costBasisCents,
                    currentValueCents = currentValueCents,
                    note = note,
                    purchaseEpochDay = purchaseEpochDay,
                    onSuccess = { showInvestmentSheet = false },
                    onError = onError,
                )
            },
            onDelete = { id ->
                showInvestmentSheet = false
                viewModel.deleteInvestment(id)
            },
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            userName = userDisplayName,
            userEmail = userEmail,
            currentCurrency = currency,
            currentBudgetCents = settings.monthlyBudgetCents,
            onDismiss = { showSettingsSheet = false },
            onSavePreferences = { newCurrency, newBudgetCents ->
                viewModel.saveSettings(newCurrency, newBudgetCents) {
                    showSettingsSheet = false
                }
            },
            onSignOut = {
                showSettingsSheet = false
                performSignOut(credentialManager = credentialManager, scope = scope)
            },
        )
    }
}
