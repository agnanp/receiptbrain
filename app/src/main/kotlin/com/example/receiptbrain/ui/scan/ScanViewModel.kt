package com.example.receiptbrain.ui.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.receiptbrain.data.ai.EngineStatus
import com.example.receiptbrain.data.ai.FakeExtractionScenario
import com.example.receiptbrain.data.ai.SwitchableReceiptInferenceGateway
import com.example.receiptbrain.data.image.ReceiptImagePreprocessor
import com.example.receiptbrain.data.local.ReceiptRepository
import com.example.receiptbrain.domain.model.ExpenseCategory
import com.example.receiptbrain.domain.model.ExtractionResult
import com.example.receiptbrain.domain.model.LineItem
import com.example.receiptbrain.domain.model.MathValidationResult
import com.example.receiptbrain.domain.model.Receipt
import com.example.receiptbrain.domain.model.ReceiptDraft
import com.example.receiptbrain.domain.parser.MathValidator
import com.example.receiptbrain.domain.parser.ReceiptJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

data class ScanUiState(
    val previewJpegBytes: ByteArray? = null,
    val isExtracting: Boolean = false,
    val errorMessage: String? = null,
    val activeDraft: ReceiptDraft? = null,
    val mathValidation: MathValidationResult? = null,
    val rawOutputText: String? = null,
    val fakeScenario: FakeExtractionScenario = FakeExtractionScenario.CLEAN_IDR,
    val lastSavedReceiptId: String? = null
)

class ScanViewModel(
    private val inferenceGateway: SwitchableReceiptInferenceGateway,
    private val imagePreprocessor: ReceiptImagePreprocessor,
    private val repository: ReceiptRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    val engineStatus: StateFlow<EngineStatus> = inferenceGateway.status
    val useSimulated: StateFlow<Boolean> = inferenceGateway.useSimulated
    val preferGpu: StateFlow<Boolean> = inferenceGateway.preferGpu

    fun setFakeScenario(scenario: FakeExtractionScenario) {
        inferenceGateway.fakeEngine.scenario = scenario
        _uiState.update { it.copy(fakeScenario = scenario) }
    }

    fun onImagePicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            runCatching {
                imagePreprocessor.preprocessUri(uri)
            }.onSuccess { bytes ->
                _uiState.update { it.copy(previewJpegBytes = bytes, errorMessage = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "Could not load image: ${err.message ?: "unknown error"}")
                }
            }
        }
    }

    fun onCameraFileCaptured(file: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            runCatching {
                imagePreprocessor.preprocessFile(file)
            }.onSuccess { bytes ->
                runCatching { file.delete() }
                _uiState.update { it.copy(previewJpegBytes = bytes, errorMessage = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "Could not process photo: ${err.message ?: "unknown error"}")
                }
            }
        }
    }

    fun loadSampleReceiptImage() {
        viewModelScope.launch {
            val sampleBytes = withContext(Dispatchers.Default) {
                createSampleReceiptJpeg()
            }
            _uiState.update { it.copy(previewJpegBytes = sampleBytes, errorMessage = null) }
        }
    }

    fun extractCurrentReceipt() {
        val bytes = _uiState.value.previewJpegBytes ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExtracting = true, errorMessage = null) }
            runCatching {
                if (inferenceGateway.status.value !is EngineStatus.Ready) {
                    inferenceGateway.initialize(preferGpu.value)
                }
                val raw = inferenceGateway.extractReceiptJson(bytes)
                ReceiptJsonParser.parse(raw)
            }.onSuccess { result ->
                when (result) {
                    is ExtractionResult.Parsed -> {
                        _uiState.update {
                            it.copy(
                                isExtracting = false,
                                activeDraft = result.draft,
                                mathValidation = result.mathValidation,
                                rawOutputText = result.rawText,
                                errorMessage = null
                            )
                        }
                    }
                    is ExtractionResult.Fallback -> {
                        _uiState.update {
                            it.copy(
                                isExtracting = false,
                                activeDraft = result.draft,
                                mathValidation = MathValidator.validate(emptyList(), 0L, 0L),
                                rawOutputText = result.rawText,
                                errorMessage = null
                            )
                        }
                    }
                }
            }.onFailure { err ->
                val reason = err.message ?: "Inference failed"
                // Never silently discard a receipt: fall back to manual entry with error visible.
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        activeDraft = ReceiptDraft(
                            receiptDate = ReceiptJsonParser.currentIsoDate(),
                            currency = "IDR",
                            category = ExpenseCategory.OTHER,
                            parseWarning = "Inference error: $reason. Enter details manually."
                        ),
                        mathValidation = MathValidator.validate(emptyList(), 0L, 0L),
                        rawOutputText = reason,
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun openForEditing(receipt: Receipt) {
        val draft = ReceiptDraft(
            id = receipt.id,
            merchant = receipt.merchant,
            receiptDate = receipt.receiptDate,
            currency = receipt.currency,
            category = receipt.category,
            items = receipt.items,
            taxAmount = receipt.taxAmount,
            totalAmount = receipt.totalAmount,
            rawJson = receipt.rawJson,
            imagePath = receipt.imagePath
        )
        _uiState.update {
            it.copy(
                activeDraft = draft,
                mathValidation = MathValidator.validate(draft.items, draft.taxAmount, draft.totalAmount),
                rawOutputText = receipt.rawJson.ifBlank { null },
                errorMessage = null
            )
        }
    }

    fun openManualEntry() {
        val draft = ReceiptDraft(
            receiptDate = ReceiptJsonParser.currentIsoDate(),
            currency = "IDR",
            category = ExpenseCategory.OTHER
        )
        _uiState.update {
            it.copy(
                activeDraft = draft,
                mathValidation = MathValidator.validate(emptyList(), 0L, 0L),
                rawOutputText = null,
                errorMessage = null
            )
        }
    }

    fun updateDraft(transform: (ReceiptDraft) -> ReceiptDraft) {
        _uiState.update { current ->
            val draft = current.activeDraft ?: return@update current
            val updated = transform(draft)
            current.copy(
                activeDraft = updated,
                mathValidation = MathValidator.validate(
                    items = updated.items,
                    taxAmount = updated.taxAmount,
                    totalAmount = updated.totalAmount
                )
            )
        }
    }

    fun addEmptyLineItem() {
        updateDraft { draft ->
            draft.copy(items = draft.items + LineItem(name = "", quantity = 1, priceAmount = 0L))
        }
    }

    fun removeLineItem(index: Int) {
        updateDraft { draft ->
            if (index !in draft.items.indices) draft
            else draft.copy(items = draft.items.filterIndexed { i, _ -> i != index })
        }
    }

    fun applyComputedTotal() {
        val validation = _uiState.value.mathValidation ?: return
        updateDraft { it.copy(totalAmount = validation.computedTotal) }
    }

    fun dismissDraft() {
        _uiState.update {
            it.copy(
                activeDraft = null,
                mathValidation = null,
                rawOutputText = null
            )
        }
    }

    fun saveActiveDraft(onSaved: () -> Unit) {
        val state = _uiState.value
        val draft = state.activeDraft ?: return
        viewModelScope.launch {
            val receiptId = draft.id ?: UUID.randomUUID().toString()
            val savedImagePath = draft.imagePath ?: state.previewJpegBytes?.let { bytes ->
                runCatching { imagePreprocessor.saveReceiptThumbnail(receiptId, bytes) }.getOrNull()
            }
            val cleanedItems = draft.items.filter { it.name.isNotBlank() || it.priceAmount > 0L }
            val validation = MathValidator.validate(cleanedItems, draft.taxAmount, draft.totalAmount)
            val receipt = Receipt(
                id = receiptId,
                merchant = draft.merchant.trim().ifEmpty { "Unknown Merchant" },
                receiptDate = draft.receiptDate.trim().ifEmpty { ReceiptJsonParser.currentIsoDate() },
                currency = draft.currency.trim().uppercase().ifEmpty { "IDR" },
                category = draft.category,
                items = cleanedItems,
                taxAmount = draft.taxAmount,
                totalAmount = draft.totalAmount,
                mathMismatch = validation.isMismatch,
                imagePath = savedImagePath,
                rawJson = draft.rawJson
            )
            repository.saveReceipt(receipt)
            _uiState.update {
                it.copy(
                    previewJpegBytes = null,
                    activeDraft = null,
                    mathValidation = null,
                    rawOutputText = null,
                    lastSavedReceiptId = receiptId
                )
            }
            onSaved()
        }
    }

    fun clearPreview() {
        _uiState.update { it.copy(previewJpegBytes = null, errorMessage = null) }
    }

    private fun createSampleReceiptJpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(640, 840, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(252, 250, 245))
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 36f
            isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 26f
        }
        canvas.drawText("KOPI KENANGAN", 170f, 110f, titlePaint)
        canvas.drawText("Date: 2026-12-25", 70f, 190f, bodyPaint)
        canvas.drawText("------------------------------------", 70f, 240f, bodyPaint)
        canvas.drawText("1x Kopi Kenangan Mantan   Rp 22.000", 70f, 300f, bodyPaint)
        canvas.drawText("1x Roti Coklat            Rp 12.000", 70f, 360f, bodyPaint)
        canvas.drawText("------------------------------------", 70f, 420f, bodyPaint)
        canvas.drawText("Tax (10%)                 Rp  3.400", 70f, 480f, bodyPaint)
        canvas.drawText("TOTAL                     Rp 37.400", 70f, 550f, titlePaint)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    class Factory(
        private val inferenceGateway: SwitchableReceiptInferenceGateway,
        private val imagePreprocessor: ReceiptImagePreprocessor,
        private val repository: ReceiptRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScanViewModel(inferenceGateway, imagePreprocessor, repository) as T
        }
    }
}
