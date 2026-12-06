package com.example.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.MerchantCategoryRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserPreferencesState
import com.example.data.repository.LedgerRepository
import com.example.domain.analytics.ChartTimeRange
import com.example.domain.analytics.DashboardAnalyticsState
import com.example.domain.analytics.LedgerAnalyticsCalculator
import com.example.domain.analytics.LineChartMode
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.ThemeMode
import com.example.domain.model.TransactionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class MerchantMemoryPromptState(
    val merchantDisplayName: String,
    val normalizedMerchantKey: String,
    val newCategory: ExpenseCategory,
    val matchingHistoricalCount: Int
)

data class FilterState(
    val searchQuery: String = "",
    val selectedCategory: ExpenseCategory? = null,
    val selectedPaymentMode: PaymentMode? = null,
    val selectedTransactionType: TransactionType? = null,
    val chartTimeRange: ChartTimeRange = ChartTimeRange.THIS_MONTH,
    val lineChartMode: LineChartMode = LineChartMode.DAILY_TREND
)

class LedgerViewModel(
    private val ledgerRepository: LedgerRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val preferencesState: StateFlow<UserPreferencesState> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferencesState()
        )

    val allTransactions: StateFlow<List<TransactionEntity>> = ledgerRepository.allTransactions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val merchantRules: StateFlow<List<MerchantCategoryRuleEntity>> = ledgerRepository.merchantRules
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState.asStateFlow()

    private val _merchantMemoryPrompt = MutableStateFlow<MerchantMemoryPromptState?>(null)
    val merchantMemoryPrompt: StateFlow<MerchantMemoryPromptState?> = _merchantMemoryPrompt.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    val filteredTransactions: StateFlow<List<TransactionEntity>> = combine(
        allTransactions,
        _filterState
    ) { transactions, filter ->
        transactions.filter { tx ->
            val matchesQuery = filter.searchQuery.isBlank() ||
                tx.merchantName.contains(filter.searchQuery, ignoreCase = true) ||
                tx.category.displayName.contains(filter.searchQuery, ignoreCase = true) ||
                tx.sourceAppLabel.contains(filter.searchQuery, ignoreCase = true) ||
                (tx.accountLast4?.contains(filter.searchQuery) == true)

            val matchesCategory = filter.selectedCategory == null || tx.category == filter.selectedCategory
            val matchesMode = filter.selectedPaymentMode == null || tx.paymentMode == filter.selectedPaymentMode
            val matchesType = filter.selectedTransactionType == null || tx.type == filter.selectedTransactionType

            matchesQuery && matchesCategory && matchesMode && matchesType
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val dashboardAnalytics: StateFlow<DashboardAnalyticsState> = combine(
        allTransactions,
        ledgerRepository.budgets,
        _filterState
    ) { transactions, budgets, filter ->
        LedgerAnalyticsCalculator.compute(
            allTransactions = transactions,
            budgets = budgets,
            timeRange = filter.chartTimeRange,
            selectedCategoryFilter = filter.selectedCategory,
            selectedPaymentModeFilter = filter.selectedPaymentMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardAnalyticsState()
    )

    init {
        viewModelScope.launch {
            ledgerRepository.ensureInitialSeedIfNeeded()
        }
    }

    // Onboarding & Preferences
    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun setBankSmsBannerMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBankSmsBannerModeEnabled(enabled)
            showBanner(
                if (enabled) "Bank SMS Banner Mode enabled"
                else "Bank SMS Banner Mode disabled"
            )
        }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBiometricLockEnabled(enabled)
            showBanner(if (enabled) "Biometric App Lock enabled" else "Biometric App Lock disabled")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    // Filters
    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun selectCategoryFilter(category: ExpenseCategory?) {
        val current = _filterState.value.selectedCategory
        _filterState.value = _filterState.value.copy(
            selectedCategory = if (current == category) null else category
        )
    }

    fun selectPaymentModeFilter(mode: PaymentMode?) {
        val current = _filterState.value.selectedPaymentMode
        _filterState.value = _filterState.value.copy(
            selectedPaymentMode = if (current == mode) null else mode
        )
    }

    fun selectTransactionTypeFilter(type: TransactionType?) {
        val current = _filterState.value.selectedTransactionType
        _filterState.value = _filterState.value.copy(
            selectedTransactionType = if (current == type) null else type
        )
    }

    fun selectChartTimeRange(range: ChartTimeRange) {
        _filterState.value = _filterState.value.copy(chartTimeRange = range)
    }

    fun selectLineChartMode(mode: LineChartMode) {
        _filterState.value = _filterState.value.copy(lineChartMode = mode)
    }

    fun clearAllFilters() {
        _filterState.value = FilterState(
            chartTimeRange = _filterState.value.chartTimeRange,
            lineChartMode = _filterState.value.lineChartMode
        )
    }

    // Manual Entry & Editing
    fun addManualTransaction(
        amountInrString: String,
        type: TransactionType,
        merchantName: String,
        category: ExpenseCategory,
        paymentMode: PaymentMode,
        accountLast4: String?,
        notes: String
    ) {
        val amountDouble = amountInrString.replace(",", "").trim().toDoubleOrNull() ?: return
        if (amountDouble <= 0.0) return
        val amountPaise = (amountDouble * 100.0).roundToLong()

        viewModelScope.launch {
            ledgerRepository.addManualTransaction(
                amountPaise = amountPaise,
                type = type,
                merchantName = merchantName,
                category = category,
                paymentMode = paymentMode,
                accountLast4 = accountLast4,
                notes = notes
            )
            showBanner("Saved: ${merchantName.ifBlank { "Manual Entry" }}")
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            ledgerRepository.deleteTransaction(id)
            showBanner("Transaction removed")
        }
    }

    fun recategorizeSingleTransaction(
        transaction: TransactionEntity,
        newCategory: ExpenseCategory
    ) {
        if (transaction.category == newCategory) return
        viewModelScope.launch {
            ledgerRepository.recategorizeTransaction(
                transaction = transaction,
                newCategory = newCategory,
                applyToAllFromMerchant = false
            )
            val matchingCount = allTransactions.value.count {
                it.normalizedMerchantKey == transaction.normalizedMerchantKey
            }
            _merchantMemoryPrompt.value = MerchantMemoryPromptState(
                merchantDisplayName = transaction.merchantName,
                normalizedMerchantKey = transaction.normalizedMerchantKey,
                newCategory = newCategory,
                matchingHistoricalCount = matchingCount.coerceAtLeast(1)
            )
        }
    }

    fun confirmMerchantMemoryPrompt() {
        val prompt = _merchantMemoryPrompt.value ?: return
        viewModelScope.launch {
            val updatedCount = ledgerRepository.applyMerchantMemoryRule(
                merchantDisplayName = prompt.merchantDisplayName,
                normalizedKey = prompt.normalizedMerchantKey,
                category = prompt.newCategory
            )
            _merchantMemoryPrompt.value = null
            showBanner(
                "Updated $updatedCount transactions for ${prompt.merchantDisplayName}"
            )
        }
    }

    fun dismissMerchantMemoryPrompt() {
        _merchantMemoryPrompt.value = null
    }

    fun deleteMerchantRule(normalizedKey: String) {
        viewModelScope.launch {
            ledgerRepository.deleteMerchantRule(normalizedKey)
            showBanner("Rule removed")
        }
    }

    // Budgets
    fun saveBudgetLimit(categoryKey: String, amountInrString: String) {
        val amountDouble = amountInrString.replace(",", "").trim().toDoubleOrNull() ?: 0.0
        if (amountDouble < 0.0) return
        val limitPaise = (amountDouble * 100.0).roundToLong()
        viewModelScope.launch {
            ledgerRepository.saveBudget(categoryKey = categoryKey, monthlyLimitPaise = limitPaise)
            showBanner("Updated budget limit")
        }
    }

    fun clearAllTransactions() {
        viewModelScope.launch {
            ledgerRepository.clearAllLedgerData()
            showBanner("Cleared all transactions")
        }
    }

    fun exportLedger(asJson: Boolean, onIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            val result = ledgerRepository.exportAndShareLedger(asJson = asJson)
            result.onSuccess { chooserIntent ->
                onIntentReady(chooserIntent)
            }.onFailure { err ->
                showBanner("Export failed: ${err.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun clearBanner() {
        _statusBannerMessage.value = null
    }

    private fun showBanner(message: String) {
        _statusBannerMessage.value = message
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LedgerViewModel(
                        ledgerRepository = container.ledgerRepository,
                        preferencesRepository = container.preferencesRepository
                    ) as T
                }
            }
    }
}
