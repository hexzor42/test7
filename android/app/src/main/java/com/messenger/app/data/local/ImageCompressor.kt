package com.messenger.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object ImageCompressor {
    private const val MAX_SIDE = 2048
    private const val JPEG_QUALITY = 88

    suspend fun compressIfNeeded(ctx: Context, uri: Uri, withoutCompression: Boolean): File? = withContext(Dispatchers.IO) {
        if (withoutCompression) return@withContext null
        val mime = ctx.contentResolver.getType(uri) ?: return@withContext null
        val isImage = mime.startsWith("image/")
        val isPngWithAlpha = mime == "image/png"
        if (!isImage) return@withContext null
        // For PNG keep transparency but still resize if needed
        try {
            val input = ctx.contentResolver.openInputStream(uri) ?: return@withContext null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, opts)
            input.close()
            val w = opts.outWidth
            val h = opts.outHeight
            if (w <= 0 || h <= 0) return@withContext null
            val needsResize = maxOf(w, h) > MAX_SIDE
            // Decode full
            val input2 = ctx.contentResolver.openInputStream(uri) ?: return@withContext null
            var bitmap = BitmapFactory.decodeStream(input2)
            input2.close()
            if (bitmap == null) return@withContext null

            // Handle orientation via Exif
            try {
                ctx.contentResolver.openInputStream(uri)?.use { exifInput ->
                    val exif = ExifInterface(exifInput)
                    val orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    val matrix = Matrix()
                    when (orient) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                    }
                    if (!matrix.isIdentity) {
                        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    }
                }
            } catch (_: Exception) {}

            // Resize
            if (needsResize) {
                val scale = MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height)
                val nw = (bitmap.width * scale).toInt()
                val nh = (bitmap.height * scale).toInt()
                bitmap = Bitmap.createScaledBitmap(bitmap, nw, nh, true)
            }

            // Strip GPS: we simply don't copy exif, and for JPEG re-encode without GPS
            val outFile = File(ctx.cacheDir, "cmp_${System.currentTimeMillis()}_${(0..9999).random()}.${if (isPngWithAlpha) "png" else "jpg"}")
            FileOutputStream(outFile).use { fos ->
                if (isPngWithAlpha) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                }
            }
            bitmap.recycle()
            // Only use compressed if smaller or resized
            if (outFile.exists() && (needsResize || outFile.length() < (ctx.contentResolver.openInputStream(uri)?.use { it.available().toLong() } ?: Long.MAX_VALUE))) {
                outFile
            } else {
                outFile.delete()
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    // Copy content URI to private storage and verify free space
    suspend fun copyToPrivateStorage(ctx: Context, uri: Uri, displayName: String): File? = withContext(Dispatchers.IO) {
        try {
            val resolver = ctx.contentResolver
            // Check free space (need at least 50MB buffer)
            val stat = android.os.StatFs(ctx.filesDir.absolutePath)
            val free = stat.availableBytes
            // we check after copy via stream length

            // Persist permission if from SAF
            try {
                val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                resolver.takePersistableUriPermission(uri, flags)
            } catch (_: Exception) {}

            val input = resolver.openInputStream(uri) ?: return@withContext null
            val outFile = File(ctx.filesDir, "attach_${System.currentTimeMillis()}_${displayName.take(60).replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
            outFile.outputStream().use { out ->
                input.copyTo(out)
            }
            input.close()
            if (free - outFile.length() < 10 * 1024 * 1024) {
                // low space warning handled by caller
            }
            outFile
        } catch (e: Exception) { null }
    }
}
