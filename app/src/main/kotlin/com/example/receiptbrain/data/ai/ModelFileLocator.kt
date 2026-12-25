package com.example.receiptbrain.data.ai

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ModelFileLocator(private val appContext: Context) {

    val modelsDir: File
        get() = File(appContext.filesDir, MODELS_DIR_NAME)

    val modelFile: File
        get() = File(modelsDir, MODEL_FILE_NAME)

    fun isModelPresent(): Boolean = modelFile.exists() && modelFile.length() > 0L

    fun adbPushInstructions(): String = buildString {
        appendLine("adb push ./models/$MODEL_FILE_NAME /data/local/tmp/$MODEL_FILE_NAME")
        appendLine("adb shell run-as ${appContext.packageName} mkdir -p files/$MODELS_DIR_NAME")
        appendLine("adb shell run-as ${appContext.packageName} cp /data/local/tmp/$MODEL_FILE_NAME files/$MODELS_DIR_NAME/")
        append("adb shell rm /data/local/tmp/$MODEL_FILE_NAME")
    }

    suspend fun importModelFromUri(uri: Uri): File = withContext(Dispatchers.IO) {
        modelsDir.mkdirs()
        val tempFile = File(modelsDir, "$MODEL_FILE_NAME.tmp")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalArgumentException("Could not open selected model file.")

        if (modelFile.exists()) {
            modelFile.delete()
        }
        if (!tempFile.renameTo(modelFile)) {
            tempFile.copyTo(modelFile, overwrite = true)
            tempFile.delete()
        }
        modelFile
    }

    companion object {
        const val MODELS_DIR_NAME = "models"
        const val MODEL_FILE_NAME = "gemma-4-E2B-it.litertlm"
    }
}
