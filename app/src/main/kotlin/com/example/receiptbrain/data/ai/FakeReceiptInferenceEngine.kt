package com.example.receiptbrain.data.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.text.NumberFormat
import java.util.Locale

enum class FakeExtractionScenario(val label: String) {
    CLEAN_IDR("Clean IDR Receipt"),
    MATH_MISMATCH("Math Mismatch Receipt"),
    MALFORMED_JSON("Malformed JSON Fallback")
}

/**
 * Deterministic inference engine for apksim.dev instrumented tests and offline debug mode
 * when the 2.58 GB gemma-4-E2B-it.litertlm bundle is not installed.
 */
class FakeReceiptInferenceEngine(
    private val extractionDelayMs: Long = 120L,
    private val tokenDelayMs: Long = 25L
) : ReceiptInferenceGateway {

    @Volatile
    var scenario: FakeExtractionScenario = FakeExtractionScenario.CLEAN_IDR

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Ready(BackendType.SIMULATED))
    override val status: StateFlow<EngineStatus> = _status.asStateFlow()

    override suspend fun initialize(preferGpu: Boolean): BackendType {
        _status.value = EngineStatus.Ready(BackendType.SIMULATED)
        return BackendType.SIMULATED
    }

    override suspend fun extractReceiptJson(jpegBytes: ByteArray): String {
        if (extractionDelayMs > 0) delay(extractionDelayMs)
        return when (scenario) {
            FakeExtractionScenario.CLEAN_IDR -> CLEAN_IDR_FIXTURE
            FakeExtractionScenario.MATH_MISMATCH -> MATH_MISMATCH_FIXTURE
            FakeExtractionScenario.MALFORMED_JSON -> MALFORMED_JSON_FIXTURE
        }
    }

    override fun askExpenses(summaryContext: String, question: String): Flow<String> = flow {
        val response = buildGroundedAnswer(summaryContext, question)
        val tokens = response.split(" ")
        for ((index, word) in tokens.withIndex()) {
            if (tokenDelayMs > 0) delay(tokenDelayMs)
            emit(if (index == 0) word else " $word")
        }
    }

    override fun close() {
        // No native resources to release.
    }

    private fun buildGroundedAnswer(summaryContext: String, question: String): String {
        val rows = summaryContext.lines()
            .drop(1)
            .filter { it.isNotBlank() && !it.startsWith("(") }
            .mapNotNull { parseCsvLine(it) }

        if (rows.isEmpty()) {
            return "You have no recorded expenses for this period yet. Scan a receipt to get started."
        }

        val lowerQ = question.lowercase(Locale.US)
        val formatter = NumberFormat.getIntegerInstance(Locale.US)

        // Check if question targets a specific category
        val matchedCategory = rows.map { it.category }.distinct().firstOrNull { cat ->
            val lowerCat = cat.lowercase(Locale.US)
            lowerCat in lowerQ || lowerCat.split(" ", "&").filter { it.length > 2 }.any { it in lowerQ }
        }

        if (matchedCategory != null) {
            val filtered = rows.filter { it.category.equals(matchedCategory, ignoreCase = true) }
            val sum = filtered.sumOf { it.total }
            val currency = filtered.first().currency
            val merchants = filtered.joinToString(", ") { it.merchant }
            return "You spent $currency ${formatter.format(sum)} on $matchedCategory across ${filtered.size} receipt(s) ($merchants)."
        }

        val totalSum = rows.sumOf { it.total }
        val currency = rows.first().currency
        val byCategory = rows.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.total } }
            .entries
            .sortedByDescending { it.value }
            .joinToString("; ") { "${it.key}: $currency ${formatter.format(it.value)}" }

        return "Total spending is $currency ${formatter.format(totalSum)} across ${rows.size} receipt(s). Breakdown: $byCategory."
    }

    private data class CsvRow(
        val date: String,
        val merchant: String,
        val category: String,
        val currency: String,
        val total: Long
    )

    private fun parseCsvLine(line: String): CsvRow? {
        val cols = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    cols += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        cols += current.toString()
        if (cols.size < 5) return null
        val total = cols[4].trim().toLongOrNull() ?: 0L
        return CsvRow(
            date = cols[0].trim(),
            merchant = cols[1].trim(),
            category = cols[2].trim(),
            currency = cols[3].trim(),
            total = total
        )
    }

    companion object {
        val CLEAN_IDR_FIXTURE = """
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

        val MATH_MISMATCH_FIXTURE = """
            {
              "merchant": "Indomaret Fresh",
              "date": "2026-12-24",
              "currency": "IDR",
              "category": "Groceries",
              "items": [
                { "name": "Susu UHT 1L", "qty": 1, "price": "Rp 19.500" },
                { "name": "Roti Tawar", "qty": 1, "price": "Rp 15.000" }
              ],
              "tax": 3450,
              "total": 42000
            }
        """.trimIndent()

        val MALFORMED_JSON_FIXTURE =
            "Receipt faded — Merchant: Warung Nusantara, Total approx Rp 45.000 (could not form JSON)"
    }
}
