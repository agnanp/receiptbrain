package com.example.receiptbrain.ui

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.receiptbrain.MainActivity
import com.example.receiptbrain.ReceiptBrainApplication
import com.example.receiptbrain.data.ai.FakeExtractionScenario
import com.example.receiptbrain.data.local.AppDatabase
import com.example.receiptbrain.data.local.ReceiptRepository
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.Receipt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptBrainEndToEndTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var app: ReceiptBrainApplication
    private lateinit var testDb: AppDatabase
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        testDb = AppDatabase.createInMemory(app)
        app.database = testDb
        app.repository = ReceiptRepository(testDb.receiptDao(), app)
        app.inferenceGateway.fakeEngine.scenario = FakeExtractionScenario.CLEAN_IDR
    }

    @After
    fun teardown() {
        scenario?.close()
        testDb.close()
    }

    private fun launchInSimulatedMode() {
        val intent = Intent(app, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_INFERENCE_MODE, "fake")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        scenario = ActivityScenario.launch(intent)
        composeRule.waitForIdle()
    }

    @Test
    fun fullScanExtractEditSaveAndFilterFlow() {
        launchInSimulatedMode()

        // Navigate to Scan tab
        composeRule.onNodeWithTag("nav_tab_scan").performClick()
        composeRule.onNodeWithTag("load_sample_receipt_button").performClick()
        composeRule.onNodeWithTag("extract_receipt_button").performClick()

        // Wait for Review sheet to appear with parsed Kopi Kenangan receipt
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("review_merchant_input").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Edit merchant name and save
        composeRule.onNodeWithTag("review_merchant_input").performTextClearance()
        composeRule.onNodeWithTag("review_merchant_input").performTextInput("Kopi Kenangan Mall")
        composeRule.onNodeWithTag("review_save_button").performScrollTo().performClick()

        // Verify Ledger shows saved receipt
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithText("Kopi Kenangan Mall").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Filter by Transport -> should show empty state
        composeRule.onNodeWithTag("category_filter_row")
            .performScrollToNode(hasTestTag("category_chip_TRANSPORT"))
        composeRule.onNodeWithTag("category_chip_TRANSPORT").performClick()
        composeRule.onNodeWithTag("empty_ledger_card").assertIsDisplayed()

        // Filter back to Food & Drink -> receipt reappears
        composeRule.onNodeWithTag("category_filter_row")
            .performScrollToNode(hasTestTag("category_chip_FOOD_AND_DRINK"))
        composeRule.onNodeWithTag("category_chip_FOOD_AND_DRINK").performClick()
        composeRule.onNodeWithText("Kopi Kenangan Mall").assertIsDisplayed()
    }

    @Test
    fun mathMismatchFixtureHighlightsWarningAndAllowsOneTapFix() {
        launchInSimulatedMode()

        composeRule.onNodeWithTag("nav_tab_scan").performClick()
        composeRule.onNodeWithTag("fixture_chip_MATH_MISMATCH").performClick()
        composeRule.onNodeWithTag("load_sample_receipt_button").performClick()
        composeRule.onNodeWithTag("extract_receipt_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("review_math_warning").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Apply computed total (37950) and save
        composeRule.onNodeWithTag("use_computed_total_button").performClick()
        composeRule.onNodeWithTag("review_save_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithText("Indomaret Fresh").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun malformedJsonFallsBackToManualEntryWithRawTextVisible() {
        launchInSimulatedMode()

        composeRule.onNodeWithTag("nav_tab_scan").performClick()
        composeRule.onNodeWithTag("fixture_chip_MALFORMED_JSON").performScrollTo().performClick()
        composeRule.onNodeWithTag("load_sample_receipt_button").performClick()
        composeRule.onNodeWithTag("extract_receipt_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("review_parse_warning").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("review_raw_output").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun askTabStreamsGroundedAnswerFromLocalRoomData() {
        runBlocking {
            app.repository.saveReceipt(
                Receipt(
                    id = "seed-1",
                    merchant = "Kopi Kenangan",
                    receiptDate = "2026-12-25",
                    currency = "IDR",
                    category = ExpenseCategory.FOOD_AND_DRINK,
                    totalAmount = 37400
                )
            )
        }

        launchInSimulatedMode()

        composeRule.onNodeWithTag("nav_tab_ask").performClick()
        composeRule.onNodeWithTag("ask_question_input")
            .performTextInput("How much did I spend on Food & Drink?")
        composeRule.onNodeWithTag("ask_submit_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("ask_answer_text")
                    .assertTextContains("37,400", substring = true)
                true
            }.getOrDefault(false)
        }
    }
}
