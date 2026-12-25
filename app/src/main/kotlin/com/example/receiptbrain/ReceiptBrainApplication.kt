package com.example.receiptbrain

import android.app.Application
import com.example.receiptbrain.data.ai.FakeReceiptInferenceEngine
import com.example.receiptbrain.data.ai.LiteRtReceiptEngine
import com.example.receiptbrain.data.ai.ModelFileLocator
import com.example.receiptbrain.data.ai.SwitchableReceiptInferenceGateway
import com.example.receiptbrain.data.image.ReceiptImagePreprocessor
import com.example.receiptbrain.data.local.AppDatabase
import com.example.receiptbrain.data.local.ReceiptRepository

/**
 * Manual Dependency Injection container for ReceiptBrain.
 * Intentionally avoids Hilt/Dagger so litertlm-android:0.20.0 (Kotlin 2.4 metadata) compiles
 * cleanly and instrumented tests can swap dependencies deterministically.
 */
class ReceiptBrainApplication : Application() {

    lateinit var database: AppDatabase
        internal set

    lateinit var repository: ReceiptRepository
        internal set

    lateinit var imagePreprocessor: ReceiptImagePreprocessor
        internal set

    lateinit var modelFileLocator: ModelFileLocator
        internal set

    lateinit var inferenceGateway: SwitchableReceiptInferenceGateway
        internal set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        repository = ReceiptRepository(database.receiptDao(), this)
        imagePreprocessor = ReceiptImagePreprocessor(this)
        modelFileLocator = ModelFileLocator(this)
        val realEngine = LiteRtReceiptEngine(this, modelFileLocator)
        val fakeEngine = FakeReceiptInferenceEngine()
        inferenceGateway = SwitchableReceiptInferenceGateway(
            realEngine = realEngine,
            fakeEngine = fakeEngine,
            modelFileLocator = modelFileLocator,
            initialSimulated = false
        )
    }

    override fun onTerminate() {
        super.onTerminate()
        inferenceGateway.close()
    }
}
