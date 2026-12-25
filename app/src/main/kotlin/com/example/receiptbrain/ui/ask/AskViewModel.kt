package com.example.receiptbrain.ui.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.receiptbrain.data.ai.EngineStatus
import com.example.receiptbrain.data.ai.SwitchableReceiptInferenceGateway
import com.example.receiptbrain.data.local.ReceiptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AskUiState(
    val question: String = "",
    val selectedMonth: String? = null,
    val answer: String = "",
    val lastContextCsv: String = "",
    val isStreaming: Boolean = false,
    val wasCancelled: Boolean = false,
    val errorMessage: String? = null
)

class AskViewModel(
    private val repository: ReceiptRepository,
    private val inferenceGateway: SwitchableReceiptInferenceGateway
) : ViewModel() {

    private val _uiState = MutableStateFlow(AskUiState())
    val uiState: StateFlow<AskUiState> = _uiState.asStateFlow()

    val engineStatus: StateFlow<EngineStatus> = inferenceGateway.status

    private var activeJob: Job? = null

    fun onQuestionChange(text: String) {
        _uiState.update { it.copy(question = text, errorMessage = null) }
    }

    fun selectMonth(yearMonth: String?) {
        _uiState.update { it.copy(selectedMonth = yearMonth) }
    }

    fun ask(overrideQuestion: String? = null) {
        val q = (overrideQuestion ?: _uiState.value.question).trim()
        if (q.isEmpty()) return

        activeJob?.cancel()
        _uiState.update {
            it.copy(
                question = q,
                answer = "",
                isStreaming = true,
                wasCancelled = false,
                errorMessage = null
            )
        }

        activeJob = viewModelScope.launch {
            try {
                if (inferenceGateway.status.value !is EngineStatus.Ready) {
                    inferenceGateway.initialize(inferenceGateway.preferGpu.value)
                }
                val contextCsv = repository.buildMonthlySummaryContext(_uiState.value.selectedMonth)
                _uiState.update { it.copy(lastContextCsv = contextCsv) }

                inferenceGateway.askExpenses(contextCsv, q).collect { chunk ->
                    _uiState.update { current ->
                        current.copy(answer = current.answer + chunk)
                    }
                }
                _uiState.update { it.copy(isStreaming = false) }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isStreaming = false, wasCancelled = true) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isStreaming = false,
                        errorMessage = e.message ?: "Unable to answer right now."
                    )
                }
            }
        }
    }

    fun stopStreaming() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isStreaming = false, wasCancelled = true) }
    }

    override fun onCleared() {
        super.onCleared()
        activeJob?.cancel()
    }

    class Factory(
        private val repository: ReceiptRepository,
        private val inferenceGateway: SwitchableReceiptInferenceGateway
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AskViewModel(repository, inferenceGateway) as T
        }
    }
}
