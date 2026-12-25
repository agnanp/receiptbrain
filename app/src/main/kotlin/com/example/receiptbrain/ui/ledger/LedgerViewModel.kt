package com.example.receiptbrain.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.receiptbrain.data.local.ReceiptRepository
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.Receipt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LedgerUiState(
    val selectedMonth: String? = null,
    val availableMonths: List<String> = emptyList(),
    val selectedCategory: ExpenseCategory? = null,
    val allReceiptsInPeriod: List<Receipt> = emptyList(),
    val filteredReceipts: List<Receipt> = emptyList(),
    val periodTotal: Long = 0L,
    val primaryCurrency: String = "IDR",
    val categoryTotals: Map<ExpenseCategory, Long> = emptyMap()
)

class LedgerViewModel(
    private val repository: ReceiptRepository
) : ViewModel() {

    private val selectedMonth = MutableStateFlow<String?>(null)
    private val selectedCategory = MutableStateFlow<ExpenseCategory?>(null)

    val uiState: StateFlow<LedgerUiState> = combine(
        repository.observeAllReceipts(),
        selectedMonth,
        selectedCategory
    ) { allReceipts, monthFilter, categoryFilter ->
        val months = allReceipts
            .mapNotNull { it.receiptDate.takeIf { d -> d.length >= 7 }?.substring(0, 7) }
            .distinct()
            .sortedDescending()

        val periodReceipts = if (monthFilter == null) {
            allReceipts
        } else {
            allReceipts.filter { it.receiptDate.startsWith(monthFilter) }
        }

        val categoryTotals = periodReceipts
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.totalAmount } }

        val filtered = if (categoryFilter == null) {
            periodReceipts
        } else {
            periodReceipts.filter { it.category == categoryFilter }
        }

        LedgerUiState(
            selectedMonth = monthFilter,
            availableMonths = months,
            selectedCategory = categoryFilter,
            allReceiptsInPeriod = periodReceipts,
            filteredReceipts = filtered,
            periodTotal = filtered.sumOf { it.totalAmount },
            primaryCurrency = filtered.firstOrNull()?.currency
                ?: periodReceipts.firstOrNull()?.currency
                ?: "IDR",
            categoryTotals = categoryTotals
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LedgerUiState()
    )

    fun selectMonth(yearMonth: String?) {
        selectedMonth.value = yearMonth
    }

    fun selectCategory(category: ExpenseCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun deleteReceipt(receiptId: String) {
        viewModelScope.launch {
            repository.deleteReceipt(receiptId)
        }
    }

    fun exportFilteredCsv(onExportReady: (File) -> Unit) {
        val current = uiState.value
        val suffix = current.selectedMonth ?: SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        viewModelScope.launch {
            val file = repository.exportReceiptsToCsv(
                receipts = current.filteredReceipts,
                filename = "receiptbrain-$suffix.csv"
            )
            onExportReady(file)
        }
    }

    class Factory(private val repository: ReceiptRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LedgerViewModel(repository) as T
        }
    }
}
