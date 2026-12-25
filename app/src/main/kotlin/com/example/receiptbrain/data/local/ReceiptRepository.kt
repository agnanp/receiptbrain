package com.example.receiptbrain.data.local

import android.content.Context
import com.example.receiptbrain.domain.model.Receipt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class ReceiptRepository(
    private val dao: ReceiptDao,
    private val appContext: Context
) {
    fun observeAllReceipts(): Flow<List<Receipt>> {
        return dao.observeAllReceipts().map { list -> list.map { it.toDomain() } }
    }

    fun observeReceiptsByMonth(yearMonth: String): Flow<List<Receipt>> {
        return dao.observeReceiptsByMonth(yearMonth).map { list -> list.map { it.toDomain() } }
    }

    fun observeReceiptById(receiptId: String): Flow<Receipt?> {
        return dao.observeReceiptById(receiptId).map { it?.toDomain() }
    }

    suspend fun saveReceipt(receipt: Receipt) {
        val entity = receipt.toEntity()
        val itemEntities = receipt.items.map { it.toEntity(receipt.id) }
        dao.upsertReceiptWithItems(entity, itemEntities)
    }

    suspend fun deleteReceipt(receiptId: String) {
        val existing = dao.getReceiptById(receiptId)
        dao.deleteReceiptById(receiptId)
        existing?.receipt?.imagePath?.let { path ->
            withContext(Dispatchers.IO) {
                runCatching { File(path).delete() }
            }
        }
    }

    suspend fun buildMonthlySummaryContext(yearMonth: String?): String {
        val rows = if (yearMonth.isNullOrBlank()) {
            dao.getAllReceiptsOnce()
        } else {
            dao.getReceiptsByMonthOnce(yearMonth)
        }
        if (rows.isEmpty()) {
            return "date,merchant,category,currency,total\n(no receipts recorded)"
        }
        val sb = StringBuilder()
        sb.appendLine("date,merchant,category,currency,total")
        rows.forEach { item ->
            val r = item.receipt
            sb.appendLine(
                listOf(
                    r.receiptDate,
                    csvEscape(r.merchant),
                    csvEscape(r.category),
                    r.currency,
                    r.totalAmount.toString()
                ).joinToString(",")
            )
        }
        return sb.toString().trimEnd()
    }

    suspend fun exportReceiptsToCsv(receipts: List<Receipt>, filename: String): File =
        withContext(Dispatchers.IO) {
            val exportDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, filename)
            val sb = StringBuilder()
            sb.appendLine("id,date,merchant,category,currency,tax,total,math_mismatch,items_count")
            receipts.forEach { r ->
                sb.appendLine(
                    listOf(
                        r.id,
                        r.receiptDate,
                        csvEscape(r.merchant),
                        csvEscape(r.category.displayName),
                        r.currency,
                        r.taxAmount.toString(),
                        r.totalAmount.toString(),
                        r.mathMismatch.toString(),
                        r.items.size.toString()
                    ).joinToString(",")
                )
            }
            outFile.writeText(sb.toString())
            outFile
        }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\n", " ").replace("\r", " ")
        return if (clean.contains(',') || clean.contains('"')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
