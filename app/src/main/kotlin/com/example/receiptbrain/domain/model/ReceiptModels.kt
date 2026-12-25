package com.example.receiptbrain.domain.model

import java.util.UUID

enum class ExpenseCategory(val displayName: String) {
    FOOD_AND_DRINK("Food & Drink"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    UTILITIES("Utilities"),
    SHOPPING("Shopping"),
    HEALTH("Health"),
    OTHER("Other");

    companion object {
        fun fromLabel(raw: String?): ExpenseCategory {
            if (raw.isNullOrBlank()) return OTHER
            val normalized = raw.trim().lowercase()
            return entries.firstOrNull { it.displayName.lowercase() == normalized }
                ?: when {
                    "food" in normalized || "drink" in normalized || "cafe" in normalized ||
                        "coffee" in normalized || "restaurant" in normalized || "dining" in normalized -> FOOD_AND_DRINK
                    "grocer" in normalized || "mart" in normalized || "supermarket" in normalized -> GROCERIES
                    "transport" in normalized || "taxi" in normalized || "fuel" in normalized ||
                        "parking" in normalized || "ride" in normalized || "grab" in normalized ||
                        "gojek" in normalized -> TRANSPORT
                    "utilit" in normalized || "electric" in normalized || "water" in normalized ||
                        "internet" in normalized || "bill" in normalized -> UTILITIES
                    "shop" in normalized || "retail" in normalized || "cloth" in normalized -> SHOPPING
                    "health" in normalized || "pharm" in normalized || "clinic" in normalized ||
                        "medic" in normalized || "hospital" in normalized -> HEALTH
                    else -> OTHER
                }
        }
    }
}

data class LineItem(
    val id: Long = 0L,
    val name: String,
    val quantity: Int = 1,
    val priceAmount: Long
) {
    val lineSubtotal: Long
        get() = priceAmount * quantity.coerceAtLeast(1)
}

data class Receipt(
    val id: String = UUID.randomUUID().toString(),
    val merchant: String,
    val receiptDate: String,
    val currency: String = "IDR",
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val items: List<LineItem> = emptyList(),
    val taxAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val mathMismatch: Boolean = false,
    val imagePath: String? = null,
    val rawJson: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class ReceiptDraft(
    val id: String? = null,
    val merchant: String = "",
    val receiptDate: String = "",
    val currency: String = "IDR",
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val items: List<LineItem> = emptyList(),
    val taxAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val rawJson: String = "",
    val imagePath: String? = null,
    val parseWarning: String? = null
)

data class MathValidationResult(
    val itemsSubtotal: Long,
    val taxAmount: Long,
    val computedTotal: Long,
    val receiptTotal: Long,
    val isMismatch: Boolean,
    val discrepancy: Long
)

sealed interface ExtractionResult {
    data class Parsed(
        val draft: ReceiptDraft,
        val mathValidation: MathValidationResult,
        val rawText: String
    ) : ExtractionResult

    data class Fallback(
        val draft: ReceiptDraft,
        val rawText: String,
        val reason: String
    ) : ExtractionResult
}
