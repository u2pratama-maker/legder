package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AllocationSlice
import com.example.data.model.AssetType
import com.example.data.model.CurrencyOption
import com.example.data.model.DateUtils
import com.example.data.model.InvestmentHolding
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.data.model.PortfolioSummary
import com.example.data.model.TransactionType
import com.example.data.model.UserSettings
import com.example.data.model.YearMonthKey
import com.example.data.repository.AiChatRepository
import com.example.data.repository.ChatMessage
import com.example.data.repository.ChatRole
import com.example.data.repository.DailyInvestmentInsight
import com.example.data.repository.FinancialChatContext
import com.example.data.repository.InvestmentSuggestionRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.MarketDataRepository
import com.example.data.repository.MarketSnapshot
import com.example.data.repository.MonthlyCashflowContext
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface SuggestionUiState {
    data object Idle : SuggestionUiState
    data object Loading : SuggestionUiState
    data class Success(val data: DailyInvestmentInsight) : SuggestionUiState
    data class Error(val message: String) : SuggestionUiState
}

enum class TypeFilter(val label: String) {
    ALL("All"),
    INCOME("Income"),
    EXPENSE("Expense"),
}

data class CategoryTotal(
    val category: LedgerCategory,
    val amountCents: Long,
    val share: Float,
    val count: Int,
)

data class MonthlyCashflowPoint(
    val yearMonth: YearMonthKey,
    val incomeCents: Long,
    val expenseCents: Long,
)

data class LedgerSummary(
    val selectedMonth: YearMonthKey,
    val monthTransactions: List<LedgerTransaction>,
    val filteredTransactions: List<LedgerTransaction>,
    val incomeCents: Long,
    val expenseCents: Long,
    val netBalanceCents: Long,
    val savingsRatePercent: Int?,
    val expenseBreakdown: List<CategoryTotal>,
    val incomeBreakdown: List<CategoryTotal>,
    val sixMonthCashflow: List<MonthlyCashflowPoint>,
    val allTimeBalanceCents: Long,
)

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val currentUserId: String,
    private val marketRepository: MarketDataRepository = MarketDataRepository(),
    private val suggestionRepository: InvestmentSuggestionRepository = InvestmentSuggestionRepository(),
    private val aiChatRepository: AiChatRepository = AiChatRepository(),
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(YearMonthKey.current())
    val selectedMonth: StateFlow<YearMonthKey> = _selectedMonth.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _typeFilter = MutableStateFlow(TypeFilter.ALL)
    val typeFilter: StateFlow<TypeFilter> = _typeFilter.asStateFlow()

    private val _categoryFilter = MutableStateFlow<LedgerCategory?>(null)
    val categoryFilter: StateFlow<LedgerCategory?> = _categoryFilter.asStateFlow()

    private val _assetTypeFilter = MutableStateFlow<AssetType?>(null)
    val assetTypeFilter: StateFlow<AssetType?> = _assetTypeFilter.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _marketState = MutableStateFlow<UiState<MarketSnapshot>>(UiState.Loading)
    val marketState: StateFlow<UiState<MarketSnapshot>> = _marketState.asStateFlow()

    private val _isRefreshingMarket = MutableStateFlow(false)
    val isRefreshingMarket: StateFlow<Boolean> = _isRefreshingMarket.asStateFlow()

    private val _suggestionState = MutableStateFlow<SuggestionUiState>(SuggestionUiState.Idle)
    val suggestionState: StateFlow<SuggestionUiState> = _suggestionState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private var lastSuggestionKey: String? = null
    private var suggestionJob: Job? = null
    private var chatJob: Job? = null

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val transactionsState: StateFlow<UiState<List<LedgerTransaction>>> =
        repository.observeTransactions(currentUserId)
            .map<List<LedgerTransaction>, UiState<List<LedgerTransaction>>> { list ->
                UiState.Success(
                    list.sortedWith(
                        compareByDescending<LedgerTransaction> { it.dateEpochDay }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing transactions", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to sync your transactions."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val settingsState: StateFlow<UserSettings> =
        repository.observeSettings(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing settings", firestoreError ?: error)
                emit(UserSettings(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UserSettings(userId = currentUserId),
            )

    val summaryState: StateFlow<UiState<LedgerSummary>> = combine(
        transactionsState,
        _selectedMonth,
        _searchQuery,
        _typeFilter,
        _categoryFilter,
    ) { txState, month, query, typeFilter, catFilter ->
        when (txState) {
            UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(txState.message)
            is UiState.Success -> UiState.Success(
                computeSummary(
                    all = txState.data,
                    selectedMonth = month,
                    query = query,
                    typeFilter = typeFilter,
                    categoryFilter = catFilter,
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
    )

    val investmentsState: StateFlow<UiState<List<InvestmentHolding>>> =
        repository.observeInvestments(currentUserId)
            .map<List<InvestmentHolding>, UiState<List<InvestmentHolding>>> { list ->
                UiState.Success(list.sortedByDescending { it.currentValueCents })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing investments", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to sync your investments."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val portfolioState: StateFlow<UiState<PortfolioSummary>> = combine(
        investmentsState,
        _assetTypeFilter,
    ) { invState, filter ->
        when (invState) {
            UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(invState.message)
            is UiState.Success -> UiState.Success(computePortfolio(invState.data, filter))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
    )

    fun shiftMonth(delta: Int) {
        _selectedMonth.value = _selectedMonth.value.plusMonths(delta)
    }

    fun selectMonth(month: YearMonthKey) {
        _selectedMonth.value = month
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateTypeFilter(filter: TypeFilter) {
        _typeFilter.value = filter
        // Clear category filter if it conflicts with the newly chosen type filter
        val currentCat = _categoryFilter.value
        if (currentCat != null) {
            val matches = when (filter) {
                TypeFilter.ALL -> true
                TypeFilter.INCOME -> currentCat.type == TransactionType.INCOME
                TypeFilter.EXPENSE -> currentCat.type == TransactionType.EXPENSE
            }
            if (!matches) _categoryFilter.value = null
        }
    }

    fun toggleCategoryFilter(category: LedgerCategory?) {
        _categoryFilter.value = if (_categoryFilter.value == category) null else category
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _typeFilter.value = TypeFilter.ALL
        _categoryFilter.value = null
    }

    fun saveTransaction(
        existingId: String?,
        type: TransactionType,
        amountCents: Long,
        title: String,
        category: LedgerCategory,
        note: String?,
        dateEpochDay: Long,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (existingId == null) {
                repository.addTransaction(
                    userId = currentUserId,
                    type = type,
                    amountCents = amountCents,
                    title = title,
                    category = category,
                    note = note,
                    dateEpochDay = dateEpochDay,
                )
            } else {
                repository.updateTransaction(
                    userId = currentUserId,
                    transactionId = existingId,
                    type = type,
                    amountCents = amountCents,
                    title = title,
                    category = category,
                    note = note,
                    dateEpochDay = dateEpochDay,
                )
            }
            _isSaving.value = false
            result.onSuccess {
                _selectedMonth.value = DateUtils.epochDayToYearMonth(dateEpochDay)
                _snackbarEvents.tryEmit(
                    if (existingId == null) "Transaction saved" else "Transaction updated"
                )
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Couldn't save transaction.")
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val result = repository.deleteTransaction(currentUserId, transactionId)
            result.onSuccess {
                _snackbarEvents.tryEmit("Transaction deleted")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't delete transaction.")
            }
        }
    }

    fun saveSettings(currency: CurrencyOption, monthlyBudgetCents: Long, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.saveSettings(
                userId = currentUserId,
                currency = currency,
                monthlyBudgetCents = monthlyBudgetCents,
            )
            result.onSuccess {
                _snackbarEvents.tryEmit("Preferences updated")
                onDone()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't save preferences.")
            }
        }
    }

    fun selectAssetTypeFilter(assetType: AssetType?) {
        _assetTypeFilter.value = if (_assetTypeFilter.value == assetType) null else assetType
    }

    fun ensureMarketLoaded(currency: CurrencyOption) {
        val current = _marketState.value
        val needsReload = current !is UiState.Success || current.data.quoteCurrency != currency
        if (needsReload && !_isRefreshingMarket.value) {
            refreshMarketData(currency)
        }
    }

    fun refreshMarketData(currency: CurrencyOption) {
        if (_isRefreshingMarket.value) return
        viewModelScope.launch {
            _isRefreshingMarket.value = true
            if (_marketState.value !is UiState.Success) {
                _marketState.value = UiState.Loading
            }
            val result = marketRepository.fetchDailyMarket(currency)
            result.onSuccess { snapshot ->
                _marketState.value = UiState.Success(snapshot)
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Couldn't load live market prices."
                if (_marketState.value !is UiState.Success) {
                    _marketState.value = UiState.Error(message)
                } else {
                    _snackbarEvents.tryEmit(message)
                }
            }
            _isRefreshingMarket.value = false
        }
    }

    fun ensureDailySuggestions(currency: CurrencyOption) {
        val market = (_marketState.value as? UiState.Success)?.data ?: return
        if (market.quoteCurrency != currency) return
        val todayKey = "${DateUtils.todayEpochDay()}_${currency.code}"
        if (lastSuggestionKey == todayKey && _suggestionState.value !is SuggestionUiState.Idle) {
            return
        }
        generateDailySuggestions(market, currency, todayKey)
    }

    fun refreshDailySuggestions(currency: CurrencyOption) {
        val market = (_marketState.value as? UiState.Success)?.data ?: return
        val todayKey = "${DateUtils.todayEpochDay()}_${currency.code}"
        generateDailySuggestions(market, currency, todayKey)
    }

    private fun generateDailySuggestions(
        market: MarketSnapshot,
        currency: CurrencyOption,
        todayKey: String,
    ) {
        suggestionJob?.cancel()
        lastSuggestionKey = todayKey
        val portfolio = (portfolioState.value as? UiState.Success)?.data
        val cashflow = (summaryState.value as? UiState.Success)?.data?.let { s ->
            MonthlyCashflowContext(
                incomeCents = s.incomeCents,
                expenseCents = s.expenseCents,
                netBalanceCents = s.netBalanceCents,
                savingsRatePercent = s.savingsRatePercent,
            )
        }

        suggestionJob = viewModelScope.launch {
            _suggestionState.value = SuggestionUiState.Loading
            val result = suggestionRepository.generateDailySuggestions(
                market = market,
                portfolio = portfolio,
                cashflow = cashflow,
                currency = currency,
            )
            result.onSuccess { insight ->
                _suggestionState.value = SuggestionUiState.Success(insight)
            }.onFailure { err ->
                _suggestionState.value = SuggestionUiState.Error(
                    err.localizedMessage ?: "Couldn't generate daily investment suggestions."
                )
            }
        }
    }

    fun sendChatMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || _isChatSending.value) return

        val historySnapshot = _chatMessages.value
        val userMsg = ChatMessage(
            id = "u_${UUID.randomUUID()}",
            role = ChatRole.USER,
            text = trimmed,
        )
        val assistantId = "a_${UUID.randomUUID()}"
        val placeholderMsg = ChatMessage(
            id = assistantId,
            role = ChatRole.ASSISTANT,
            text = "",
            isStreaming = true,
        )

        _chatMessages.value = historySnapshot + userMsg + placeholderMsg
        _isChatSending.value = true

        val contextSnapshot = buildChatContext()

        chatJob = viewModelScope.launch {
            val result = aiChatRepository.streamReply(
                history = historySnapshot,
                userMessage = trimmed,
                context = contextSnapshot,
                onPartialText = { partial ->
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantId) msg.copy(text = partial, isStreaming = true) else msg
                    }
                },
            )
            result.onSuccess { fullText ->
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == assistantId) msg.copy(text = fullText, isStreaming = false, isError = false) else msg
                }
            }.onFailure { err ->
                val errorText = err.localizedMessage ?: "Couldn't get a reply from Ledgerly AI."
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == assistantId) {
                        msg.copy(text = errorText, isStreaming = false, isError = true)
                    } else {
                        msg
                    }
                }
            }
            _isChatSending.value = false
        }
    }

    fun stopChatStreaming() {
        chatJob?.cancel()
        chatJob = null
        _chatMessages.value = _chatMessages.value.mapNotNull { msg ->
            if (msg.isStreaming) {
                if (msg.text.isBlank()) null else msg.copy(isStreaming = false)
            } else {
                msg
            }
        }
        _isChatSending.value = false
    }

    fun retryLastChatMessage() {
        if (_isChatSending.value) return
        val current = _chatMessages.value
        val lastUserIdx = current.indexOfLast { it.role == ChatRole.USER }
        if (lastUserIdx == -1) return
        val prompt = current[lastUserIdx].text
        _chatMessages.value = current.take(lastUserIdx)
        sendChatMessage(prompt)
    }

    fun clearChat() {
        chatJob?.cancel()
        chatJob = null
        _isChatSending.value = false
        _chatMessages.value = emptyList()
    }

    private fun buildChatContext(): FinancialChatContext {
        val settings = settingsState.value
        val currency = settings.resolvedCurrency()
        val summary = (summaryState.value as? UiState.Success)?.data
        val portfolio = (portfolioState.value as? UiState.Success)?.data
        val market = (marketState.value as? UiState.Success)?.data

        return FinancialChatContext(
            currency = currency,
            monthLabel = (summary?.selectedMonth ?: _selectedMonth.value).formatFull(),
            monthlyIncomeCents = summary?.incomeCents ?: 0L,
            monthlyExpenseCents = summary?.expenseCents ?: 0L,
            netBalanceCents = summary?.netBalanceCents ?: 0L,
            savingsRatePercent = summary?.savingsRatePercent,
            monthlyBudgetCents = settings.monthlyBudgetCents,
            topExpenses = summary?.expenseBreakdown?.map { it.category.label to it.amountCents }.orEmpty(),
            portfolio = portfolio,
            market = market,
        )
    }

    fun saveInvestment(
        existingId: String?,
        name: String,
        assetType: AssetType,
        unitsMilli: Long,
        costBasisCents: Long,
        currentValueCents: Long,
        note: String?,
        purchaseEpochDay: Long,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (existingId == null) {
                repository.addInvestment(
                    userId = currentUserId,
                    name = name,
                    assetType = assetType,
                    unitsMilli = unitsMilli,
                    costBasisCents = costBasisCents,
                    currentValueCents = currentValueCents,
                    note = note,
                    purchaseEpochDay = purchaseEpochDay,
                )
            } else {
                repository.updateInvestment(
                    userId = currentUserId,
                    investmentId = existingId,
                    name = name,
                    assetType = assetType,
                    unitsMilli = unitsMilli,
                    costBasisCents = costBasisCents,
                    currentValueCents = currentValueCents,
                    note = note,
                    purchaseEpochDay = purchaseEpochDay,
                )
            }
            _isSaving.value = false
            result.onSuccess {
                _snackbarEvents.tryEmit(
                    if (existingId == null) "Investment added" else "Investment updated"
                )
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Couldn't save investment.")
            }
        }
    }

    fun deleteInvestment(investmentId: String) {
        viewModelScope.launch {
            val result = repository.deleteInvestment(currentUserId, investmentId)
            result.onSuccess {
                _snackbarEvents.tryEmit("Investment removed")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Couldn't delete investment.")
            }
        }
    }

    private fun computePortfolio(
        holdings: List<InvestmentHolding>,
        filter: AssetType?,
    ): PortfolioSummary {
        val totalValue = holdings.sumOf { it.currentValueCents }
        val totalCost = holdings.sumOf { it.costBasisCents }
        val totalGainLoss = totalValue - totalCost
        val totalReturn = if (totalCost > 0L) {
            (totalGainLoss.toDouble() / totalCost.toDouble()) * 100.0
        } else {
            null
        }
        val denom = totalValue.coerceAtLeast(1L)
        val allocation = holdings
            .groupBy { it.resolvedAssetType() }
            .map { (type, list) ->
                val value = list.sumOf { it.currentValueCents }
                AllocationSlice(
                    assetType = type,
                    valueCents = value,
                    costBasisCents = list.sumOf { it.costBasisCents },
                    share = if (totalValue > 0L) (value.toFloat() / denom.toFloat()).coerceIn(0f, 1f) else 0f,
                    count = list.size,
                )
            }
            .sortedByDescending { it.valueCents }

        val activeTypes = allocation.map { it.assetType }
        val filtered = if (filter == null) holdings else holdings.filter { it.resolvedAssetType() == filter }

        return PortfolioSummary(
            holdings = holdings,
            filteredHoldings = filtered,
            totalValueCents = totalValue,
            totalCostBasisCents = totalCost,
            totalGainLossCents = totalGainLoss,
            totalReturnPercent = totalReturn,
            allocation = allocation,
            activeAssetTypes = activeTypes,
        )
    }

    private fun computeSummary(
        all: List<LedgerTransaction>,
        selectedMonth: YearMonthKey,
        query: String,
        typeFilter: TypeFilter,
        categoryFilter: LedgerCategory?,
    ): LedgerSummary {
        var allTimeBalance = 0L
        val monthTotals = mutableMapOf<YearMonthKey, Pair<Long, Long>>()
        val monthTxs = mutableListOf<LedgerTransaction>()

        for (tx in all) {
            val ym = DateUtils.epochDayToYearMonth(tx.dateEpochDay)
            val prev = monthTotals[ym] ?: (0L to 0L)
            if (tx.resolvedType() == TransactionType.INCOME) {
                allTimeBalance += tx.amountCents
                monthTotals[ym] = (prev.first + tx.amountCents) to prev.second
            } else {
                allTimeBalance -= tx.amountCents
                monthTotals[ym] = prev.first to (prev.second + tx.amountCents)
            }
            if (ym == selectedMonth) {
                monthTxs.add(tx)
            }
        }

        val currentMonthPair = monthTotals[selectedMonth] ?: (0L to 0L)
        val incomeCents = currentMonthPair.first
        val expenseCents = currentMonthPair.second
        val netBalanceCents = incomeCents - expenseCents
        val savingsRate = if (incomeCents > 0L) {
            (((incomeCents - expenseCents).toDouble() / incomeCents.toDouble()) * 100.0).toInt()
        } else {
            null
        }

        val normalizedQuery = query.trim().lowercase()
        val filtered = monthTxs.filter { tx ->
            val matchesType = when (typeFilter) {
                TypeFilter.ALL -> true
                TypeFilter.INCOME -> tx.resolvedType() == TransactionType.INCOME
                TypeFilter.EXPENSE -> tx.resolvedType() == TransactionType.EXPENSE
            }
            val matchesCat = categoryFilter == null || tx.resolvedCategory() == categoryFilter
            val matchesQuery = normalizedQuery.isEmpty() ||
                tx.title.lowercase().contains(normalizedQuery) ||
                tx.resolvedCategory().label.lowercase().contains(normalizedQuery) ||
                (tx.note?.lowercase()?.contains(normalizedQuery) == true)
            matchesType && matchesCat && matchesQuery
        }

        val expenseBreakdown = buildBreakdown(monthTxs, TransactionType.EXPENSE, expenseCents)
        val incomeBreakdown = buildBreakdown(monthTxs, TransactionType.INCOME, incomeCents)

        val sixMonths = (-5..0).map { offset ->
            val ym = selectedMonth.plusMonths(offset)
            val pair = monthTotals[ym] ?: (0L to 0L)
            MonthlyCashflowPoint(
                yearMonth = ym,
                incomeCents = pair.first,
                expenseCents = pair.second,
            )
        }

        return LedgerSummary(
            selectedMonth = selectedMonth,
            monthTransactions = monthTxs,
            filteredTransactions = filtered,
            incomeCents = incomeCents,
            expenseCents = expenseCents,
            netBalanceCents = netBalanceCents,
            savingsRatePercent = savingsRate,
            expenseBreakdown = expenseBreakdown,
            incomeBreakdown = incomeBreakdown,
            sixMonthCashflow = sixMonths,
            allTimeBalanceCents = allTimeBalance,
        )
    }

    private fun buildBreakdown(
        txs: List<LedgerTransaction>,
        type: TransactionType,
        totalCents: Long,
    ): List<CategoryTotal> {
        if (totalCents <= 0L) return emptyList()
        return txs
            .filter { it.resolvedType() == type }
            .groupBy { it.resolvedCategory() }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amountCents }
                CategoryTotal(
                    category = cat,
                    amountCents = sum,
                    share = (sum.toFloat() / totalCents.toFloat()).coerceIn(0f, 1f),
                    count = list.size,
                )
            }
            .sortedByDescending { it.amountCents }
    }

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
