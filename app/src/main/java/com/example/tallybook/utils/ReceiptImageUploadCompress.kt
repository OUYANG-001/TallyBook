package com.example.tallybook.utils

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlin.math.max

/**
 * 仅用于小票图上传压缩；OCR 仍使用原图，避免识别率下降。
 */
object ReceiptImageUploadCompress {
    private const val UPLOAD_MAX_LONG_EDGE = 1920
    private const val JPEG_QUALITY = 82
    private const val SKIP_COMPRESS_BELOW_BYTES = 400 * 1024

    data class Prepared(val bytes: ByteArray, val mime: String, val fileExt: String)

    fun prepare(resolver: ContentResolver, uri: Uri): Prepared {
        val rawMime = resolver.getType(uri).orEmpty().ifBlank { "image/jpeg" }
        val raw = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot open image: $uri")

        val isPng = rawMime.contains("png", ignoreCase = true)
        if (!isPng && raw.size <= SKIP_COMPRESS_BELOW_BYTES) {
            return Prepared(raw, rawMime, "jpg")
        }

        val bitmap = decodeSampled(resolver, uri, UPLOAD_MAX_LONG_EDGE)
            ?: return Prepared(raw, rawMime, if (isPng) "png" else "jpg")

        return try {
            val out = java.io.ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            Prepared(out.toByteArray(), "image/jpeg", "jpg")
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun decodeSampled(resolver: ContentResolver, uri: Uri, maxLongEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        val longEdge = max(bounds.outWidth, bounds.outHeight)
        while (longEdge / sampleSize > maxLongEdge) sampleSize *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }
}
