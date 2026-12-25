package com.example.receiptbrain.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceiptDao {

    @Transaction
    @Query("SELECT * FROM receipts ORDER BY receiptDate DESC, createdAtEpochMs DESC")
    fun observeAllReceipts(): Flow<List<ReceiptWithItems>>

    @Transaction
    @Query(
        "SELECT * FROM receipts WHERE receiptDate LIKE :yearMonthPrefix || '%' " +
            "ORDER BY receiptDate DESC, createdAtEpochMs DESC"
    )
    fun observeReceiptsByMonth(yearMonthPrefix: String): Flow<List<ReceiptWithItems>>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :receiptId LIMIT 1")
    fun observeReceiptById(receiptId: String): Flow<ReceiptWithItems?>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :receiptId LIMIT 1")
    suspend fun getReceiptById(receiptId: String): ReceiptWithItems?

    @Transaction
    @Query(
        "SELECT * FROM receipts WHERE receiptDate LIKE :yearMonthPrefix || '%' " +
            "ORDER BY receiptDate DESC, createdAtEpochMs DESC"
    )
    suspend fun getReceiptsByMonthOnce(yearMonthPrefix: String): List<ReceiptWithItems>

    @Transaction
    @Query("SELECT * FROM receipts ORDER BY receiptDate DESC, createdAtEpochMs DESC")
    suspend fun getAllReceiptsOnce(): List<ReceiptWithItems>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReceipt(receipt: ReceiptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLineItems(items: List<LineItemEntity>)

    @Query("DELETE FROM line_items WHERE receiptId = :receiptId")
    suspend fun deleteLineItemsForReceipt(receiptId: String)

    @Transaction
    suspend fun upsertReceiptWithItems(receipt: ReceiptEntity, items: List<LineItemEntity>) {
        upsertReceipt(receipt)
        deleteLineItemsForReceipt(receipt.id)
        if (items.isNotEmpty()) {
            insertLineItems(items)
        }
    }

    @Query("DELETE FROM receipts WHERE id = :receiptId")
    suspend fun deleteReceiptById(receiptId: String)

    @Query("SELECT COUNT(*) FROM line_items WHERE receiptId = :receiptId")
    suspend fun countLineItemsForReceipt(receiptId: String): Int
}
