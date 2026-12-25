package com.example.receiptbrain.data.ai

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates between the real LiteRtReceiptEngine and FakeReceiptInferenceEngine so users can
 * switch to Simulated mode in debug builds or apksim.dev tests, or force CPU fallback on device.
 */
class SwitchableReceiptInferenceGateway(
    private val realEngine: LiteRtReceiptEngine,
    val fakeEngine: FakeReceiptInferenceEngine,
    private val modelFileLocator: ModelFileLocator,
    initialSimulated: Boolean = false
) : ReceiptInferenceGateway {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _useSimulated = MutableStateFlow(initialSimulated)
    val useSimulated: StateFlow<Boolean> = _useSimulated.asStateFlow()

    private val _preferGpu = MutableStateFlow(true)
    val preferGpu: StateFlow<Boolean> = _preferGpu.asStateFlow()

    private val _status = MutableStateFlow<EngineStatus>(
        if (initialSimulated) EngineStatus.Ready(BackendType.SIMULATED)
        else if (modelFileLocator.isModelPresent()) EngineStatus.Loading("Model detected")
        else EngineStatus.Missing
    )
    override val status: StateFlow<EngineStatus> = _status.asStateFlow()

    init {
        scope.launch {
            realEngine.status.collect { realStatus ->
                if (!_useSimulated.value) {
                    _status.value = realStatus
                }
            }
        }
    }

    private val activeGateway: ReceiptInferenceGateway
        get() = if (_useSimulated.value) fakeEngine else realEngine

    suspend fun setSimulatedMode(enabled: Boolean): BackendType {
        _useSimulated.value = enabled
        return if (enabled) {
            fakeEngine.initialize(_preferGpu.value).also {
                _status.value = EngineStatus.Ready(BackendType.SIMULATED)
            }
        } else {
            initialize(_preferGpu.value)
        }
    }

    suspend fun setPreferGpu(preferGpu: Boolean): BackendType {
        _preferGpu.value = preferGpu
        return initialize(preferGpu)
    }

    override suspend fun initialize(preferGpu: Boolean): BackendType {
        _preferGpu.value = preferGpu
        if (_useSimulated.value) {
            _status.value = EngineStatus.Ready(BackendType.SIMULATED)
            return fakeEngine.initialize(preferGpu)
        }
        return realEngine.initialize(preferGpu)
    }

    override suspend fun extractReceiptJson(jpegBytes: ByteArray): String {
        return activeGateway.extractReceiptJson(jpegBytes)
    }

    override fun askExpenses(summaryContext: String, question: String): Flow<String> {
        return activeGateway.askExpenses(summaryContext, question)
    }

    override fun close() {
        realEngine.close()
        fakeEngine.close()
    }
}
