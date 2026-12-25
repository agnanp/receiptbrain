package com.example.receiptbrain.domain.parser

import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.ExtractionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptJsonParserTest {

    @Test
    fun parsesCleanMarkdownFencedIdrReceipt() {
        val raw = """
            Here is your extracted receipt:
            ```json
            {
              "merchant": "Kopi Kenangan",
              "date": "2026-12-25",
              "currency": "IDR",
              "category": "Food & Drink",
              "items": [
                { "name": "Kopi Kenangan Mantan Regular", "qty": 1, "price": 22000 },
                { "name": "Roti Coklat", "qty": 1, "price": 12000 }
              ],
              "tax": 3400,
              "total": 37400
            }
            ```
        """.trimIndent()

        val result = ReceiptJsonParser.parse(raw, fallbackDate = "2026-12-25")
        assertTrue(result is ExtractionResult.Parsed)
        val parsed = result as ExtractionResult.Parsed

        assertEquals("Kopi Kenangan", parsed.draft.merchant)
        assertEquals("2026-12-25", parsed.draft.receiptDate)
        assertEquals("IDR", parsed.draft.currency)
        assertEquals(ExpenseCategory.FOOD_AND_DRINK, parsed.draft.category)
        assertEquals(2, parsed.draft.items.size)
        assertEquals(3400L, parsed.draft.taxAmount)
        assertEquals(37400L, parsed.draft.totalAmount)
        assertFalse(parsed.mathValidation.isMismatch)
        assertEquals(37400L, parsed.mathValidation.computedTotal)
    }

    @Test
    fun normalizesIndonesianCurrencyStringsAndFlagsMathMismatch() {
        val raw = """
            {
              "merchant": "Indomaret Fresh",
              "date": "24/12/2026",
              "currency": "Rp",
              "category": "Supermarket",
              "items": [
                { "name": "Susu UHT", "qty": 1, "price": "Rp 19.500" },
                { "name": "Roti Tawar", "qty": 1, "price": "Rp 15.000" }
              ],
              "tax": "Rp 3.450",
              "total": "Rp 42.000"
            }
        """.trimIndent()

        val result = ReceiptJsonParser.parse(raw, fallbackDate = "2026-12-25")
        assertTrue(result is ExtractionResult.Parsed)
        val parsed = result as ExtractionResult.Parsed

        assertEquals("2026-12-24", parsed.draft.receiptDate)
        assertEquals("IDR", parsed.draft.currency)
        assertEquals(ExpenseCategory.GROCERIES, parsed.draft.category)
        assertEquals(19500L, parsed.draft.items[0].priceAmount)
        assertEquals(15000L, parsed.draft.items[1].priceAmount)
        assertEquals(3450L, parsed.draft.taxAmount)
        assertEquals(42000L, parsed.draft.totalAmount)
        assertTrue(parsed.mathValidation.isMismatch)
        assertEquals(37950L, parsed.mathValidation.computedTotal)
        assertEquals(4050L, parsed.mathValidation.discrepancy)
    }

    @Test
    fun parsesLargeMultiSeparatorAmounts() {
        assertEquals(28000L, ReceiptJsonParser.parseCurrencyString("Rp 28.000"))
        assertEquals(1250000L, ReceiptJsonParser.parseCurrencyString("Rp 1.250.000"))
        assertEquals(28000L, ReceiptJsonParser.parseCurrencyString("IDR 28,000"))
        assertEquals(28000L, ReceiptJsonParser.parseCurrencyString("Rp 28.000,00"))
        assertEquals(1250L, ReceiptJsonParser.parseCurrencyString("$1,250.00"))
    }

    @Test
    fun fallsBackGracefullyOnTruncatedOrMalformedJson() {
        val truncated = """{"merchant": "Warung Padang", "items": [{"name": "Rendang", "price": 25000"""
        val result = ReceiptJsonParser.parse(truncated, fallbackDate = "2026-12-25")

        assertTrue(result is ExtractionResult.Fallback)
        val fallback = result as ExtractionResult.Fallback
        assertEquals(truncated, fallback.rawText)
        assertEquals("2026-12-25", fallback.draft.receiptDate)
        assertTrue(fallback.reason.isNotBlank())
    }

    @Test
    fun extractsFirstBalancedObjectIgnoringBracesInsideStrings() {
        val raw = """
            Note: extracted below.
            {"merchant":"Cafe {Central}","date":"2026-12-20","currency":"IDR","category":"Food & Drink","items":[{"name":"Latte","qty":2,"price":25000}],"tax":0,"total":50000}
            Trailing text {not json}
        """.trimIndent()

        val result = ReceiptJsonParser.parse(raw, fallbackDate = "2026-12-25")
        assertTrue(result is ExtractionResult.Parsed)
        val parsed = result as ExtractionResult.Parsed
        assertEquals("Cafe {Central}", parsed.draft.merchant)
        assertEquals(50000L, parsed.draft.totalAmount)
        assertFalse(parsed.mathValidation.isMismatch)
    }
}
