package com.example.receiptbrain.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.LineItem
import com.example.receiptbrain.domain.model.Receipt

@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey
    val id: String,
    val merchant: String,
    val receiptDate: String,
    @ColumnInfo(defaultValue = "IDR")
    val currency: String = "IDR",
    val category: String,
    val taxAmount: Long,
    val totalAmount: Long,
    val mathMismatch: Boolean,
    val imagePath: String?,
    val rawJson: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "line_items",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receiptId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["receiptId"])]
)
data class LineItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val receiptId: String,
    val name: String,
    val quantity: Int,
    val priceAmount: Long
)

data class ReceiptWithItems(
    @Embedded
    val receipt: ReceiptEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "receiptId"
    )
    val items: List<LineItemEntity>
) {
    fun toDomain(): Receipt = Receipt(
        id = receipt.id,
        merchant = receipt.merchant,
        receiptDate = receipt.receiptDate,
        currency = receipt.currency,
        category = ExpenseCategory.fromLabel(receipt.category),
        items = items.map {
            LineItem(
                id = it.id,
                name = it.name,
                quantity = it.quantity,
                priceAmount = it.priceAmount
            )
        },
        taxAmount = receipt.taxAmount,
        totalAmount = receipt.totalAmount,
        mathMismatch = receipt.mathMismatch,
        imagePath = receipt.imagePath,
        rawJson = receipt.rawJson,
        createdAtEpochMs = receipt.createdAtEpochMs
    )
}

fun Receipt.toEntity(): ReceiptEntity = ReceiptEntity(
    id = id,
    merchant = merchant,
    receiptDate = receiptDate,
    currency = currency,
    category = category.displayName,
    taxAmount = taxAmount,
    totalAmount = totalAmount,
    mathMismatch = mathMismatch,
    imagePath = imagePath,
    rawJson = rawJson,
    createdAtEpochMs = createdAtEpochMs
)

fun LineItem.toEntity(receiptId: String): LineItemEntity = LineItemEntity(
    id = 0L,
    receiptId = receiptId,
    name = name,
    quantity = quantity.coerceAtLeast(1),
    priceAmount = priceAmount
)
