package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PickedResumePayload(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val summaryText: String,
    val contentBase64: String?
)

object MediaFileHelper {
    suspend fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 512,
        maxBase64Length: Int = 140_000
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected image."))

            val largestDim = max(boundsOptions.outWidth, boundsOptions.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (largestDim / sampleSize > maxDimensionPx * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext Result.failure(IllegalStateException("Could not decode image."))

            val scale = minOf(
                1f,
                maxDimensionPx.toFloat() / max(decoded.width, decoded.height).coerceAtLeast(1)
            )
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }

            var quality = 80
            var encoded: String
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                quality -= 15
            } while (encoded.length > maxBase64Length && quality >= 20)

            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()

            if (encoded.length > maxBase64Length) {
                Result.failure(IllegalStateException("Image is too large even after compression."))
            } else {
                Result.success(encoded)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun readResumeFromUri(
        context: Context,
        uri: Uri
    ): Result<PickedResumePayload> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = "Resume.pdf"
            var reportedSize = -1L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            val mimeType = resolver.getType(uri) ?: "application/pdf"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to open selected resume file."))

            val actualSize = if (reportedSize > 0L) reportedSize else bytes.size.toLong()
            if (actualSize > 10_485_760L) {
                return@withContext Result.failure(IllegalStateException("Please pick a resume under 10 MB."))
            }

            val contentBase64 = if (bytes.size <= 350_000) {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else {
                null
            }

            val summaryText = if (mimeType.startsWith("text/") || displayName.endsWith(".txt", ignoreCase = true)) {
                bytes.decodeToString().trim().take(1500)
            } else {
                if (contentBase64 != null) {
                    "Cloud-synced resume (${formatFileSize(actualSize)}) ready for instant $0 applications."
                } else {
                    "Attached resume (${formatFileSize(actualSize)}) stored on device for applications."
                }
            }

            Result.success(
                PickedResumePayload(
                    fileName = displayName.take(150),
                    mimeType = mimeType.take(100),
                    sizeBytes = actualSize,
                    summaryText = summaryText,
                    contentBase64 = contentBase64
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024.0).roundToInt()} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
