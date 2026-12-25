package com.example.receiptbrain.ui.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.MathValidationResult
import com.example.receiptbrain.domain.model.ReceiptDraft
import com.example.receiptbrain.ui.common.CurrencyFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewReceiptSheet(
    draft: ReceiptDraft,
    mathValidation: MathValidationResult?,
    rawOutputText: String?,
    onUpdateDraft: ((ReceiptDraft) -> ReceiptDraft) -> Unit,
    onAddLineItem: () -> Unit,
    onRemoveLineItem: (Int) -> Unit,
    onUseComputedTotal: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var showRawText by remember(draft.parseWarning) { mutableStateOf(draft.parseWarning != null) }
    val isMismatch = mathValidation?.isMismatch == true

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("review_receipt_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (draft.id == null) "Review Extracted Receipt" else "Edit Receipt",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (draft.parseWarning != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("review_parse_warning"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Manual Review Needed",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = draft.parseWarning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (isMismatch && mathValidation != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("review_math_warning"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Math Mismatch Detected",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Items + Tax = ${CurrencyFormat.format(draft.currency, mathValidation.computedTotal)}, but receipt total is ${CurrencyFormat.format(draft.currency, mathValidation.receiptTotal)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onUseComputedTotal,
                            modifier = Modifier.testTag("use_computed_total_button")
                        ) {
                            Text("Use Computed Total (${CurrencyFormat.format(draft.currency, mathValidation.computedTotal)})")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = draft.merchant,
                onValueChange = { value -> onUpdateDraft { it.copy(merchant = value) } },
                label = { Text("Merchant") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("review_merchant_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.receiptDate,
                    onValueChange = { value -> onUpdateDraft { it.copy(receiptDate = value) } },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("review_date_input")
                )
                OutlinedTextField(
                    value = draft.currency,
                    onValueChange = { value -> onUpdateDraft { it.copy(currency = value.uppercase()) } },
                    label = { Text("Currency") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.8f)
                        .testTag("review_currency_input")
                )
            }

            ExposedDropdownMenuBox(
                expanded = categoryMenuExpanded,
                onExpandedChange = { categoryMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = draft.category.displayName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Category") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("review_category_dropdown")
                )
                ExposedDropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false }
                ) {
                    ExpenseCategory.entries.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(category.displayName) },
                            onClick = {
                                onUpdateDraft { it.copy(category = category) }
                                categoryMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Line Items (${draft.items.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = onAddLineItem,
                    modifier = Modifier.testTag("review_add_item_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Item")
                }
            }

            draft.items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = item.name,
                        onValueChange = { newName ->
                            onUpdateDraft { current ->
                                val mutable = current.items.toMutableList()
                                mutable[index] = mutable[index].copy(name = newName)
                                current.copy(items = mutable)
                            }
                        },
                        label = { Text("Item") },
                        singleLine = true,
                        modifier = Modifier.weight(1.7f)
                    )
                    OutlinedTextField(
                        value = item.quantity.toString(),
                        onValueChange = { rawQty ->
                            val parsed = rawQty.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            onUpdateDraft { current ->
                                val mutable = current.items.toMutableList()
                                mutable[index] = mutable[index].copy(quantity = parsed)
                                current.copy(items = mutable)
                            }
                        },
                        label = { Text("Qty") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.65f)
                    )
                    OutlinedTextField(
                        value = item.priceAmount.toString(),
                        onValueChange = { rawPrice ->
                            val parsed = rawPrice.filter { it.isDigit() }.toLongOrNull() ?: 0L
                            onUpdateDraft { current ->
                                val mutable = current.items.toMutableList()
                                mutable[index] = mutable[index].copy(priceAmount = parsed)
                                current.copy(items = mutable)
                            }
                        },
                        label = { Text("Price") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1.1f)
                    )
                    IconButton(onClick = { onRemoveLineItem(index) }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Remove item",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.taxAmount.toString(),
                    onValueChange = { raw ->
                        val parsed = raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
                        onUpdateDraft { it.copy(taxAmount = parsed) }
                    },
                    label = { Text("Tax") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("review_tax_input")
                )
                OutlinedTextField(
                    value = draft.totalAmount.toString(),
                    onValueChange = { raw ->
                        val parsed = raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
                        onUpdateDraft { it.copy(totalAmount = parsed) }
                    },
                    label = { Text(if (isMismatch) "Total (Check!)" else "Total") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = if (isMismatch) {
                        OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.tertiary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.tertiary,
                            focusedLabelColor = MaterialTheme.colorScheme.tertiary,
                            unfocusedLabelColor = MaterialTheme.colorScheme.tertiary
                        )
                    } else {
                        OutlinedTextFieldDefaults.colors()
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("review_total_input")
                )
            }

            if (!rawOutputText.isNullOrBlank()) {
                TextButton(onClick = { showRawText = !showRawText }) {
                    Text(if (showRawText) "Hide Raw Model Output" else "Show Raw Model Output")
                }
                if (showRawText) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_raw_output"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = rawOutputText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("review_save_button")
                ) {
                    Text("Save Receipt")
                }
            }
        }
    }
}
