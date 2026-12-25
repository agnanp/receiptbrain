package com.example.receiptbrain.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.LineItem
import com.example.receiptbrain.domain.model.Receipt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: ReceiptDao
    private lateinit var repository: ReceiptRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.createInMemory(context)
        dao = db.receiptDao()
        repository = ReceiptRepository(dao, context)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun insertObserveAndCascadeDeleteLineItems() = runTest {
        val receipt = Receipt(
            id = "rec-1",
            merchant = "Kopi Kenangan",
            receiptDate = "2026-12-25",
            currency = "IDR",
            category = ExpenseCategory.FOOD_AND_DRINK,
            items = listOf(
                LineItem(name = "Kopi Mantan", quantity = 1, priceAmount = 22000),
                LineItem(name = "Roti Coklat", quantity = 1, priceAmount = 12000)
            ),
            taxAmount = 3400,
            totalAmount = 37400,
            mathMismatch = false
        )

        repository.saveReceipt(receipt)

        val stored = repository.observeAllReceipts().first()
        assertEquals(1, stored.size)
        assertEquals("Kopi Kenangan", stored[0].merchant)
        assertEquals(2, stored[0].items.size)
        assertEquals(2, dao.countLineItemsForReceipt("rec-1"))

        repository.deleteReceipt("rec-1")

        assertTrue(repository.observeAllReceipts().first().isEmpty())
        // Verify ON DELETE CASCADE removed child line items
        assertEquals(0, dao.countLineItemsForReceipt("rec-1"))
    }

    @Test
    fun filtersByMonthAndBuildsCompactCsvSummary() = runTest {
        repository.saveReceipt(
            Receipt(
                id = "dec-1",
                merchant = "Kopi Kenangan",
                receiptDate = "2026-12-25",
                currency = "IDR",
                category = ExpenseCategory.FOOD_AND_DRINK,
                totalAmount = 37400
            )
        )
        repository.saveReceipt(
            Receipt(
                id = "nov-1",
                merchant = "Bluebird Taxi",
                receiptDate = "2026-11-10",
                currency = "IDR",
                category = ExpenseCategory.TRANSPORT,
                totalAmount = 55000
            )
        )

        val decReceipts = repository.observeReceiptsByMonth("2026-12").first()
        assertEquals(1, decReceipts.size)
        assertEquals("Kopi Kenangan", decReceipts[0].merchant)

        val csv = repository.buildMonthlySummaryContext("2026-12")
        assertTrue(csv.contains("date,merchant,category,currency,total"))
        assertTrue(csv.contains("2026-12-25,Kopi Kenangan,Food & Drink,IDR,37400"))
        assertTrue(!csv.contains("Bluebird Taxi"))
    }
}
