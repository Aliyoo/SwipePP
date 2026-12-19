package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.core.graphics.drawable.toBitmap
import androidx.exifinterface.media.ExifInterface
import com.example.data.PhotoItemEntity

internal object WidgetArtworkDecoder {
    fun decode(context: Context, photo: PhotoItemEntity, targetMaxDim: Int): Bitmap? = runCatching {
        if (photo.isVideo) {
            decodeVideoFrame(context, photo) ?: decodeDrawable(context, photo, targetMaxDim)
        } else if (!photo.contentUri.isNullOrBlank()) {
            decodeImage(context, photo.contentUri, targetMaxDim)
        } else {
            decodeDrawable(context, photo, targetMaxDim)
        }
    }.getOrNull()

    /**
     * Decodes and center-crops the photo to the exact aspect ratio of the widget slot using
     * RGB_565 (2 bytes/px) so high-resolution magazine posters stay crisp and well under
     * Android's RemoteViews Binder transaction budget. Rounded corners are clipped by the
     * XML outline container (clipToOutline="true").
     */
    fun decodeCropped(
        context: Context,
        photo: PhotoItemEntity,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Bitmap? {
        val maxDim = maxOf(targetWidthPx, targetHeightPx).coerceIn(160, 720)
        val source = decode(context, photo, maxDim) ?: return null
        return centerCropRgb565(source, targetWidthPx, targetHeightPx)
    }

    fun centerCropRgb565(source: Bitmap, targetWidthPx: Int, targetHeightPx: Int): Bitmap {
        val w = targetWidthPx.coerceAtLeast(1)
        val h = targetHeightPx.coerceAtLeast(1)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val scale = maxOf(w.toFloat() / source.width, h.toFloat() / source.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                (w - source.width * scale) / 2f,
                (h - source.height * scale) / 2f
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        Canvas(output).drawBitmap(source, matrix, paint)
        return output
    }

    fun roundedSquare(source: Bitmap, sizePx: Int): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf(sizePx.toFloat() / source.width, sizePx.toFloat() / source.height)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(
                (sizePx - source.width * scale) / 2f,
                (sizePx - source.height * scale) / 2f
            )
        }
        shader.setLocalMatrix(matrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        Canvas(output).drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            sizePx * 0.08f,
            sizePx * 0.08f,
            paint
        )
        return output
    }

    private fun decodeVideoFrame(context: Context, photo: PhotoItemEntity): Bitmap? {
        val uriStr = photo.contentUri?.takeIf { it.startsWith("content://") } ?: return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uriStr))
            retriever.getFrameAtTime(
                (photo.durationMs.coerceAtLeast(1_000L) / 2) * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeDrawable(context: Context, photo: PhotoItemEntity, targetMaxDim: Int): Bitmap? {
        if (photo.drawableName.isNullOrBlank()) return null
        val resId = context.resources.getIdentifier(photo.drawableName, "drawable", context.packageName)
        if (resId == 0) return null
        val drawable = context.resources.getDrawable(resId, null)
        return if (drawable is BitmapDrawable) drawable.bitmap else drawable.toBitmap(
            width = targetMaxDim,
            height = targetMaxDim
        )
    }

    private fun decodeImage(context: Context, uriStr: String, targetMaxDim: Int): Bitmap? {
        val uri = Uri.parse(uriStr)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                return context.contentResolver.loadThumbnail(uri, Size(targetMaxDim, targetMaxDim), null)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val maxDim = maxOf(width, height)
                    if (maxDim > targetMaxDim) {
                        val scale = targetMaxDim.toFloat() / maxDim
                        decoder.setTargetSize(
                            (width * scale).toInt().coerceAtLeast(1),
                            (height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }
        }
        return decodeLegacy(context, uri, targetMaxDim)
    }

    private fun decodeLegacy(context: Context, uri: Uri, targetMaxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / (sample * 2) >= targetMaxDim) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val rotation = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (rotation == 0f) return decoded
        val matrix = Matrix().apply { postRotate(rotation) }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }
}
