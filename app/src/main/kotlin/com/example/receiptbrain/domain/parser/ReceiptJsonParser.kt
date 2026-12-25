package com.example.receiptbrain.domain.parser

import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.ExtractionResult
import com.example.receiptbrain.domain.model.LineItem
import com.example.receiptbrain.domain.model.ReceiptDraft
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Serializable
internal data class RawReceiptPayload(
    val merchant: String? = null,
    val date: String? = null,
    val currency: String? = null,
    val category: String? = null,
    val items: List<RawLineItemPayload>? = null,
    val tax: JsonElement? = null,
    val total: JsonElement? = null
)

@Serializable
internal data class RawLineItemPayload(
    val name: String? = null,
    val qty: JsonElement? = null,
    val quantity: JsonElement? = null,
    val price: JsonElement? = null
)

object ReceiptJsonParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val isoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun parse(
        rawOutput: String,
        fallbackDate: String = currentIsoDate()
    ): ExtractionResult {
        val trimmed = rawOutput.trim()
        if (trimmed.isEmpty()) {
            return fallback(rawOutput, fallbackDate, "Model returned an empty response.")
        }

        val cleaned = stripMarkdownFences(trimmed)
        val jsonObjectString = extractFirstBalancedJsonObject(cleaned)
            ?: return fallback(rawOutput, fallbackDate, "No valid JSON object found in model output.")

        val payload = try {
            json.decodeFromString<RawReceiptPayload>(jsonObjectString)
        } catch (e: Exception) {
            return fallback(
                rawOutput,
                fallbackDate,
                "Could not parse JSON (${e.message ?: "malformed structure"})."
            )
        }

        val items = payload.items.orEmpty().mapNotNull { rawItem ->
            val name = rawItem.name?.trim().orEmpty()
            val price = parseCurrencyAmount(rawItem.price)
            val qty = (parseIntAmount(rawItem.qty) ?: parseIntAmount(rawItem.quantity) ?: 1)
                .coerceAtLeast(1)
            if (name.isEmpty() && price == 0L) null
            else LineItem(
                name = name.ifEmpty { "Item" },
                quantity = qty,
                priceAmount = price
            )
        }

        val tax = parseCurrencyAmount(payload.tax)
        val total = parseCurrencyAmount(payload.total)
        val merchant = payload.merchant?.trim().orEmpty()
        val date = normalizeDate(payload.date, fallbackDate)
        val currency = normalizeCurrency(payload.currency)
        val category = ExpenseCategory.fromLabel(payload.category)

        val validation = MathValidator.validate(
            items = items,
            taxAmount = tax,
            totalAmount = total
        )

        val draft = ReceiptDraft(
            merchant = merchant,
            receiptDate = date,
            currency = currency,
            category = category,
            items = items,
            taxAmount = tax,
            totalAmount = total,
            rawJson = jsonObjectString
        )

        return ExtractionResult.Parsed(
            draft = draft,
            mathValidation = validation,
            rawText = rawOutput
        )
    }

    internal fun stripMarkdownFences(input: String): String {
        val fenceRegex = Regex("""```(?:json|JSON)?\s*([\s\S]*?)```""")
        val match = fenceRegex.find(input)
        return if (match != null) {
            match.groupValues[1].trim()
        } else {
            input
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }
    }

    internal fun extractFirstBalancedJsonObject(input: String): String? {
        var start = -1
        var depth = 0
        var inString = false
        var escaped = false

        for (i in input.indices) {
            val ch = input[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') {
                    if (depth == 0) start = i
                    depth++
                } else if (ch == '}') {
                    if (depth > 0) {
                        depth--
                        if (depth == 0 && start != -1) {
                            return input.substring(start, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    internal fun parseCurrencyAmount(element: JsonElement?): Long {
        if (element !is JsonPrimitive) return 0L
        if (!element.isString) {
            element.longOrNull?.let { return it }
            element.doubleOrNull?.let { return it.roundToLong() }
            return 0L
        }
        return parseCurrencyString(element.content)
    }

    internal fun parseCurrencyString(raw: String): Long {
        val cleaned = raw.trim()
            .replace(Regex("""(?i)^(rp\.?|idr|usd|sgd|eur|gbp|jpy|myr|\$|€|£|¥)\s*"""), "")
            .replace(Regex("""\s+"""), "")
        if (cleaned.isEmpty()) return 0L

        val isNegative = cleaned.startsWith("-")
        val unsigned = cleaned.removePrefix("-").removePrefix("+")
            .replace(Regex("""[^0-9.,]"""), "")
        if (unsigned.isEmpty()) return 0L

        val value: Long = when {
            // Multiple dots like 1.250.000 -> thousand separators
            unsigned.count { it == '.' } > 1 -> {
                unsigned.replace(".", "").substringBefore(",").toLongOrNull() ?: 0L
            }
            // Multiple commas like 1,250,000 -> thousand separators
            unsigned.count { it == ',' } > 1 -> {
                unsigned.replace(",", "").substringBefore(".").toLongOrNull() ?: 0L
            }
            // Both dot and comma present: whichever comes last is decimal separator
            '.' in unsigned && ',' in unsigned -> {
                val lastDot = unsigned.lastIndexOf('.')
                val lastComma = unsigned.lastIndexOf(',')
                if (lastComma > lastDot) {
                    // e.g. 28.000,00
                    unsigned.replace(".", "").replace(",", ".").toDoubleOrNull()?.roundToLong() ?: 0L
                } else {
                    // e.g. 28,000.00
                    unsigned.replace(",", "").toDoubleOrNull()?.roundToLong() ?: 0L
                }
            }
            // Single dot: if followed by exactly 3 digits (e.g. 28.000), treat as thousand separator
            '.' in unsigned -> {
                val afterDot = unsigned.substringAfter('.')
                if (afterDot.length == 3) {
                    unsigned.replace(".", "").toLongOrNull() ?: 0L
                } else {
                    unsigned.toDoubleOrNull()?.roundToLong() ?: 0L
                }
            }
            // Single comma: if followed by exactly 3 digits (e.g. 28,000), treat as thousand separator
            ',' in unsigned -> {
                val afterComma = unsigned.substringAfter(',')
                if (afterComma.length == 3) {
                    unsigned.replace(",", "").toLongOrNull() ?: 0L
                } else {
                    unsigned.replace(",", ".").toDoubleOrNull()?.roundToLong() ?: 0L
                }
            }
            else -> unsigned.toLongOrNull() ?: 0L
        }

        return if (isNegative) -value else value
    }

    private fun parseIntAmount(element: JsonElement?): Int? {
        if (element !is JsonPrimitive) return null
        if (!element.isString) {
            element.longOrNull?.let { return it.toInt() }
            element.doubleOrNull?.let { return it.roundToLong().toInt() }
            return null
        }
        return element.content.trim().toDoubleOrNull()?.roundToLong()?.toInt()
    }

    private fun normalizeDate(raw: String?, fallbackDate: String): String {
        val candidate = raw?.trim().orEmpty()
        if (isoDateRegex.matches(candidate)) return candidate
        // Handle DD/MM/YYYY or DD-MM-YYYY
        val dmyMatch = Regex("""^(\d{2})[/-](\d{2})[/-](\d{4})$""").find(candidate)
        if (dmyMatch != null) {
            val (dd, mm, yyyy) = dmyMatch.destructured
            return "$yyyy-$mm-$dd"
        }
        return fallbackDate
    }

    private fun normalizeCurrency(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return when {
            cleaned.isEmpty() || cleaned == "RP" || cleaned == "RP." -> "IDR"
            cleaned == "$" -> "USD"
            cleaned.length in 3..4 -> cleaned
            else -> "IDR"
        }
    }

    private fun fallback(
        rawOutput: String,
        fallbackDate: String,
        reason: String
    ): ExtractionResult.Fallback {
        return ExtractionResult.Fallback(
            draft = ReceiptDraft(
                receiptDate = fallbackDate,
                currency = "IDR",
                category = ExpenseCategory.OTHER,
                rawJson = rawOutput,
                parseWarning = reason
            ),
            rawText = rawOutput,
            reason = reason
        )
    }

    fun currentIsoDate(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
