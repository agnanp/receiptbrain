package com.example.receiptbrain.domain.parser

import com.example.receiptbrain.domain.model.LineItem
import com.example.receiptbrain.domain.model.MathValidationResult

object MathValidator {

    fun validate(
        items: List<LineItem>,
        taxAmount: Long,
        totalAmount: Long
    ): MathValidationResult {
        val itemsSubtotal = items.sumOf { it.lineSubtotal }
        val computedTotal = itemsSubtotal + taxAmount
        val discrepancy = totalAmount - computedTotal
        val isMismatch = items.isNotEmpty() && computedTotal != totalAmount
        return MathValidationResult(
            itemsSubtotal = itemsSubtotal,
            taxAmount = taxAmount,
            computedTotal = computedTotal,
            receiptTotal = totalAmount,
            isMismatch = isMismatch,
            discrepancy = discrepancy
        )
    }
}
