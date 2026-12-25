package com.example.receiptbrain.data.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class BackendType(val label: String) {
    GPU("GPU"),
    CPU("CPU"),
    SIMULATED("Simulated"),
    NONE("None")
}

sealed interface EngineStatus {
    data object Missing : EngineStatus
    data class Loading(val message: String = "Loading model…") : EngineStatus
    data class Ready(val backend: BackendType) : EngineStatus
    data class Error(val message: String) : EngineStatus
}

interface ReceiptInferenceGateway {
    val status: StateFlow<EngineStatus>
    suspend fun initialize(preferGpu: Boolean = true): BackendType
    suspend fun extractReceiptJson(jpegBytes: ByteArray): String
    fun askExpenses(summaryContext: String, question: String): Flow<String>
    fun close()
}

object ReceiptPrompts {
    const val EXTRACTION_SYSTEM_PROMPT = """You are a precise offline receipt OCR and expense extraction assistant.
Extract fields from the receipt image and respond with ONLY a single valid JSON object—no prose, no markdown fences.
Rules:
1. Never invent items, prices, dates, or merchants that are not visible on the receipt.
2. All monetary amounts (price, tax, total) must be plain integer numbers in the receipt's smallest display unit (e.g. 28000 for Rp 28.000).
3. Date must be ISO YYYY-MM-DD. If unreadable, omit or leave empty.
4. Category MUST be one of: Food & Drink, Groceries, Transport, Utilities, Shopping, Health, Other.
JSON schema:
{"merchant":"string","date":"YYYY-MM-DD","currency":"IDR","category":"Food & Drink","items":[{"name":"string","qty":1,"price":0}],"tax":0,"total":0}"""

    const val EXTRACTION_USER_PROMPT =
        "Extract the receipt details into the required JSON object. Output JSON only."

    const val QA_SYSTEM_PROMPT = """You are ReceiptBrain, an offline personal expense assistant.
Answer the user's question strictly using the provided CSV expense table.
Be concise, show exact totals and currency, and never fabricate receipts not present in the table.
If the table has no matching expenses, say so clearly."""
}
