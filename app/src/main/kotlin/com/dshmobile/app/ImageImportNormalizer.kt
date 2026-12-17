package com.dshmobile.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

data class NormalizedImport(
    val uris: List<Uri>,
    val converted: Int,
    val failed: Int,
)

/**
 * DSH accepts only PNG, JPEG, WebP and GIF for image attachments. Phone cameras
 * often produce HEIC/HEIF (or other odd formats), so convert those locally at
 * import time before handing the URIs to the WebView's file input.
 *
 * This is Android-only preprocessing and does not depend on whether the DSH
 * host runs on macOS, Windows or Linux.
 */
object ImageImportNormalizer {
    private val dshImageTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")
    private const val MAX_SIDE = 4096

    fun normalize(context: Context, input: List<Uri>): NormalizedImport {
        if (input.isEmpty()) return NormalizedImport(emptyList(), 0, 0)
        val dir = File(context.cacheDir, "imported_images").apply { mkdirs() }
        val out = ArrayList<Uri>()
        var converted = 0
        var failed = 0

        for (uri in input) {
            val mime = context.contentResolver.getType(uri)?.lowercase(Locale.US)
            if (mime == null || !mime.startsWith("image/") || mime in dshImageTypes) {
                out.add(uri)
                continue
            }
            val source = decode(context, uri)
            if (source == null) {
                failed++
                continue
            }
            var scaled: Bitmap? = null
            try {
                scaled = limitSize(source)
                val ext = if (scaled.hasAlpha()) "png" else "jpg"
                val rawName = displayName(context, uri)?.substringBeforeLast('.') ?: "image"
                val safe = rawName.replace(Regex("[^A-Za-z0-9_\\-\\u4e00-\\u9fff]"), "_")
                    .take(40).ifBlank { "image" }
                val file = File(dir, "${System.currentTimeMillis()}_${out.size}_$safe.$ext")
                val format = if (scaled.hasAlpha()) {
                    Bitmap.CompressFormat.PNG
                } else {
                    Bitmap.CompressFormat.JPEG
                }
                FileOutputStream(file).use { stream ->
                    if (!scaled.compress(format, 92, stream)) throw IOException("compress failed")
                }
                out.add(
                    FileProvider.getUriForFile(
                        context,
                        context.packageName + ".fileprovider",
                        file,
                    ),
                )
                converted++
            } catch (_: Exception) {
                failed++
            } finally {
                if (scaled != null && scaled !== source) scaled.recycle()
                source.recycle()
            }
        }
        return NormalizedImport(out, converted, failed)
    }

    private fun decode(context: Context, uri: Uri): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longer = maxOf(info.size.width, info.size.height)
                if (longer > MAX_SIDE) {
                    val ratio = MAX_SIDE.toFloat() / longer
                    decoder.setTargetSize(
                        (info.size.width * ratio).toInt().coerceAtLeast(1),
                        (info.size.height * ratio).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val original = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return null
            rotateFromExif(context, uri, original)
        }
    } catch (_: Exception) {
        null
    }

    private fun rotateFromExif(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { if (it !== bitmap) bitmap.recycle() }
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun limitSize(bitmap: Bitmap): Bitmap {
        val longer = maxOf(bitmap.width, bitmap.height)
        if (longer <= MAX_SIDE) return bitmap
        val ratio = MAX_SIDE.toFloat() / longer
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun displayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        null
    }
}
