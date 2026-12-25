package com.example.receiptbrain.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.LineItem
import com.example.receiptbrain.domain.model.Receipt
import com.example.receiptbrain.ui.common.CurrencyFormat
import com.example.receiptbrain.ui.theme.ReceiptBrainTheme

@Composable
fun ExpenseListScreen(
    uiState: LedgerUiState,
    onSelectMonth: (String?) -> Unit,
    onSelectCategory: (ExpenseCategory?) -> Unit,
    onReceiptClick: (Receipt) -> Unit,
    onExportCsvClick: () -> Unit,
    onScanFirstReceiptClick: () -> Unit,
    headerContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("ledger_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            headerContent()
        }

        item {
            SpendingSummaryCard(
                uiState = uiState,
                onExportCsvClick = onExportCsvClick
            )
        }

        if (uiState.availableMonths.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = uiState.selectedMonth == null,
                            onClick = { onSelectMonth(null) },
                            label = { Text("All Months") }
                        )
                    }
                    items(uiState.availableMonths) { month ->
                        FilterChip(
                            selected = uiState.selectedMonth == month,
                            onClick = { onSelectMonth(month) },
                            label = { Text(month) }
                        )
                    }
                }
            }
        }

        item {
            LazyRow(
                modifier = Modifier.testTag("category_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = uiState.selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All (${uiState.allReceiptsInPeriod.size})") },
                        modifier = Modifier.testTag("category_chip_all")
                    )
                }
                items(ExpenseCategory.entries) { category ->
                    val amount = uiState.categoryTotals[category] ?: 0L
                    FilterChip(
                        selected = uiState.selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = {
                            val suffix = if (amount > 0L) " • ${CurrencyFormat.format(uiState.primaryCurrency, amount)}" else ""
                            Text("${category.displayName}$suffix")
                        },
                        modifier = Modifier.testTag("category_chip_${category.name}")
                    )
                }
            }
        }

        if (uiState.filteredReceipts.isEmpty()) {
            item {
                EmptyLedgerCard(
                    hasAnyReceipts = uiState.allReceiptsInPeriod.isNotEmpty(),
                    onScanClick = onScanFirstReceiptClick
                )
            }
        } else {
            items(uiState.filteredReceipts, key = { it.id }) { receipt ->
                ReceiptRowCard(
                    receipt = receipt,
                    onClick = { onReceiptClick(receipt) }
                )
            }
        }
    }
}

@Composable
private fun SpendingSummaryCard(
    uiState: LedgerUiState,
    onExportCsvClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spending_summary_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = uiState.selectedMonth?.let { "Spending • $it" } ?: "Total Spending",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (uiState.filteredReceipts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onExportCsvClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("export_csv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = CurrencyFormat.format(uiState.primaryCurrency, uiState.periodTotal),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("ledger_total_amount")
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${uiState.filteredReceipts.size} receipt(s) stored 100% offline",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun ReceiptRowCard(
    receipt: Receipt,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("receipt_card_${receipt.id}")
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = receipt.merchant,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (receipt.mathMismatch) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Math mismatch warning",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = receipt.receiptDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = receipt.category.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = CurrencyFormat.format(receipt.currency, receipt.totalAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (receipt.mathMismatch) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = "${receipt.items.size} item(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyLedgerCard(
    hasAnyReceipts: Boolean,
    onScanClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_ledger_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.ReceiptLong,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (hasAnyReceipts) "No receipts match this filter" else "No receipts saved yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (hasAnyReceipts) {
                    "Try clearing the category or month filter."
                } else {
                    "Scan a receipt photo on-device to start tracking expenses privately."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hasAnyReceipts) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onScanClick) {
                    Text("Scan Receipt")
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ExpenseListScreenPreview() {
    val sample = Receipt(
        id = "preview-1",
        merchant = "Kopi Kenangan",
        receiptDate = "2026-12-25",
        currency = "IDR",
        category = ExpenseCategory.FOOD_AND_DRINK,
        items = listOf(
            LineItem(1, "Kopi Kenangan Mantan Regular", 1, 22000),
            LineItem(2, "Roti Coklat", 1, 12000)
        ),
        taxAmount = 3400,
        totalAmount = 37400,
        mathMismatch = false
    )
    ReceiptBrainTheme {
        ExpenseListScreen(
            uiState = LedgerUiState(
                availableMonths = listOf("2026-12"),
                allReceiptsInPeriod = listOf(sample),
                filteredReceipts = listOf(sample),
                periodTotal = 37400,
                categoryTotals = mapOf(ExpenseCategory.FOOD_AND_DRINK to 37400)
            ),
            onSelectMonth = {},
            onSelectCategory = {},
            onReceiptClick = {},
            onExportCsvClick = {},
            onScanFirstReceiptClick = {}
        )
    }
}
