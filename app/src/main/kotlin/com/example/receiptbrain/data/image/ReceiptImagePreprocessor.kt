package com.example.receiptbrain.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Normalizes EXIF orientation and downscales receipt images to a bounded long edge
 * (1024-1280 px, JPEG quality 85) before passing bytes to LiteRT-LM or persisting thumbnails.
 */
class ReceiptImagePreprocessor(
    private val appContext: Context,
    private val maxLongEdgePx: Int = DEFAULT_MAX_LONG_EDGE_PX,
    private val jpegQuality: Int = DEFAULT_JPEG_QUALITY
) {
    suspend fun preprocessUri(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Unable to read image from URI: $uri")
        preprocessBytes(rawBytes)
    }

    suspend fun preprocessFile(file: File): ByteArray = withContext(Dispatchers.IO) {
        preprocessBytes(file.readBytes())
    }

    suspend fun preprocessBytes(rawBytes: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxLongEdgePx)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Unable to decode image bytes")

        val oriented = applyExifOrientation(decoded, orientation)
        val resized = resizeToMaxLongEdge(oriented, maxLongEdgePx)

        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)

        if (resized !== oriented) resized.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()

        output.toByteArray()
    }

    suspend fun saveReceiptThumbnail(receiptId: String, jpegBytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val dir = File(appContext.filesDir, "receipts").apply { mkdirs() }
            val target = File(dir, "$receiptId.jpg")
            target.writeBytes(jpegBytes)
            target.absolutePath
        }

    private fun computeInSampleSize(width: Int, height: Int, targetMaxEdge: Int): Int {
        var inSampleSize = 1
        val longEdge = max(width, height)
        if (longEdge > targetMaxEdge) {
            val halfLongEdge = longEdge / 2
            while (halfLongEdge / inSampleSize >= targetMaxEdge) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun resizeToMaxLongEdge(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longEdge = max(bitmap.width, bitmap.height)
        if (longEdge <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / longEdge.toFloat()
        val newW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    companion object {
        const val DEFAULT_MAX_LONG_EDGE_PX = 1200
        const val DEFAULT_JPEG_QUALITY = 85
    }
}
