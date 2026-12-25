package com.example.receiptbrain.data.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * Real on-device multimodal engine backed by LiteRT-LM (litertlm-android:0.20.0).
 *
 * Guardrails:
 * - All Engine and Conversation calls run strictly on a single dedicated background thread.
 * - Tries Backend.GPU() first (when preferGpu = true) and falls back cleanly to Backend.CPU().
 * - Never calls close() on an Engine whose initialize() threw an exception.
 * - Creates a fresh Conversation per receipt / Q&A turn to keep KV cache bounded.
 */
class LiteRtReceiptEngine(
    private val appContext: Context,
    private val modelFileLocator: ModelFileLocator
) : ReceiptInferenceGateway {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ReceiptBrain-LiteRT").apply { isDaemon = true }
    }
    private val engineDispatcher: CoroutineDispatcher = executor.asCoroutineDispatcher()

    private var engine: Engine? = null
    private var activeBackend: BackendType = BackendType.NONE

    private val _status = MutableStateFlow<EngineStatus>(
        if (modelFileLocator.isModelPresent()) EngineStatus.Loading("Model ready to initialize")
        else EngineStatus.Missing
    )
    override val status: StateFlow<EngineStatus> = _status.asStateFlow()

    override suspend fun initialize(preferGpu: Boolean): BackendType = withContext(engineDispatcher) {
        val modelFile = modelFileLocator.modelFile
        if (!modelFile.exists() || modelFile.length() == 0L) {
            closeCurrentEngineInternal()
            _status.value = EngineStatus.Missing
            return@withContext BackendType.NONE
        }

        // Reuse existing initialized engine if backend preference already matches
        val desiredBackend = if (preferGpu) BackendType.GPU else BackendType.CPU
        if (engine != null && (activeBackend == desiredBackend || (!preferGpu && activeBackend == BackendType.CPU))) {
            _status.value = EngineStatus.Ready(activeBackend)
            return@withContext activeBackend
        }

        closeCurrentEngineInternal()
        _status.value = EngineStatus.Loading(
            if (preferGpu) "Initializing Gemma 4 E2B (GPU)…" else "Initializing Gemma 4 E2B (CPU)…"
        )

        val cacheDir = File(appContext.cacheDir, "litert_cache").apply { mkdirs() }.absolutePath

        if (preferGpu) {
            val gpuEngine = tryInitializeEngine(
                modelPath = modelFile.absolutePath,
                backend = Backend.GPU(),
                visionBackend = Backend.GPU(),
                cacheDir = cacheDir
            )
            if (gpuEngine != null) {
                engine = gpuEngine
                activeBackend = BackendType.GPU
                _status.value = EngineStatus.Ready(BackendType.GPU)
                return@withContext BackendType.GPU
            }
            _status.value = EngineStatus.Loading("GPU unavailable, falling back to CPU…")
        }

        val cpuEngine = tryInitializeEngine(
            modelPath = modelFile.absolutePath,
            backend = Backend.CPU(),
            visionBackend = Backend.CPU(),
            cacheDir = cacheDir
        )

        if (cpuEngine != null) {
            engine = cpuEngine
            activeBackend = BackendType.CPU
            _status.value = EngineStatus.Ready(BackendType.CPU)
            return@withContext BackendType.CPU
        }

        activeBackend = BackendType.NONE
        _status.value = EngineStatus.Error("Failed to initialize LiteRT-LM on GPU or CPU.")
        BackendType.NONE
    }

    private fun tryInitializeEngine(
        modelPath: String,
        backend: Backend,
        visionBackend: Backend,
        cacheDir: String
    ): Engine? {
        return try {
            val config = EngineConfig(
                modelPath = modelPath,
                backend = backend,
                visionBackend = visionBackend,
                cacheDir = cacheDir
            )
            val candidate = Engine(config)
            candidate.initialize()
            // Store/return only after initialize() succeeds; never close a failed Engine.
            candidate
        } catch (_: Throwable) {
            null
        }
    }

    override suspend fun extractReceiptJson(jpegBytes: ByteArray): String =
        withContext(engineDispatcher) {
            val activeEngine = engine
                ?: throw IllegalStateException("LiteRT-LM engine is not initialized.")

            val conversationConfig = ConversationConfig(
                systemInstruction = Contents.of(ReceiptPrompts.EXTRACTION_SYSTEM_PROMPT),
                samplerConfig = SamplerConfig(
                    topK = 20,
                    topP = 0.9,
                    temperature = 0.1
                )
            )

            activeEngine.createConversation(conversationConfig).use { conversation ->
                val message = conversation.sendMessage(
                    Contents.of(
                        Content.ImageBytes(jpegBytes),
                        Content.Text(ReceiptPrompts.EXTRACTION_USER_PROMPT)
                    )
                )
                message.toString()
            }
        }

    override fun askExpenses(summaryContext: String, question: String): Flow<String> = flow {
        val activeEngine = engine
            ?: throw IllegalStateException("LiteRT-LM engine is not initialized.")

        val conversationConfig = ConversationConfig(
            systemInstruction = Contents.of(ReceiptPrompts.QA_SYSTEM_PROMPT),
            samplerConfig = SamplerConfig(
                topK = 40,
                topP = 0.95,
                temperature = 0.3
            )
        )

        val prompt = buildString {
            appendLine("Expense table (CSV):")
            appendLine(summaryContext)
            appendLine()
            append("Question: ")
            append(question.trim())
        }

        activeEngine.createConversation(conversationConfig).use { conversation ->
            conversation.sendMessageAsync(prompt).collect { chunk ->
                val text = chunk.toString()
                if (text.isNotEmpty()) {
                    emit(text)
                }
            }
        }
    }.flowOn(engineDispatcher)

    override fun close() {
        executor.execute {
            closeCurrentEngineInternal()
        }
        executor.shutdown()
    }

    private fun closeCurrentEngineInternal() {
        val current = engine
        engine = null
        activeBackend = BackendType.NONE
        if (current != null) {
            runCatching { current.close() }
        }
    }
}
