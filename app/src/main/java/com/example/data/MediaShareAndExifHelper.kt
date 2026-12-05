package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt

data class PhotoExifSummary(
    val cameraLabel: String? = null,
    val lensModel: String? = null,
    val focalLengthLabel: String? = null,
    val apertureLabel: String? = null,
    val shutterSpeedLabel: String? = null,
    val isoLabel: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val hasStrippableExif: Boolean = false
) {
    val exposureSummary: String?
        get() = listOfNotNull(focalLengthLabel, apertureLabel, shutterSpeedLabel, isoLabel)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" · ")
}

object MediaShareAndExifHelper {

    private const val TAG = "MediaShareAndExif"
    private const val PRIVACY_SHARE_DIR = "privacy_share"
    private const val MAX_CACHE_AGE_MS = 60L * 60L * 1000L

    private val PRIVACY_EXIF_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_UNIQUE_ID
    )

    suspend fun readExifSummary(context: Context, photo: PhotoItemEntity): PhotoExifSummary =
        withContext(Dispatchers.IO) {
            val uriStr = photo.contentUri
            if (photo.isSample || photo.isVideo || uriStr.isNullOrBlank() || !uriStr.startsWith("content://")) {
                return@withContext PhotoExifSummary(
                    latitude = photo.latitude,
                    longitude = photo.longitude,
                    hasStrippableExif = false
                )
            }
            val uri = Uri.parse(uriStr)
            val originalUri = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    MediaStore.setRequireOriginal(uri)
                } else {
                    uri
                }
            }.getOrDefault(uri)

            val stream = runCatching { context.contentResolver.openInputStream(originalUri) }.getOrNull()
                ?: runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                ?: return@withContext PhotoExifSummary(
                    latitude = photo.latitude,
                    longitude = photo.longitude,
                    hasStrippableExif = false
                )

            stream.use { input ->
                val exif = runCatching { ExifInterface(input) }.getOrNull()
                    ?: return@withContext PhotoExifSummary(
                        latitude = photo.latitude,
                        longitude = photo.longitude,
                        hasStrippableExif = false
                    )

                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                val cameraLabel = formatCameraLabel(make, model)
                val lensModel = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                val focalLength = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                    .takeIf { it > 0.0 }
                    ?.let { formatFocalLength(it) }
                val aperture = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
                    .takeIf { it > 0.0 }
                    ?.let { formatAperture(it) }
                val exposureTime = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
                    .takeIf { it > 0.0 }
                    ?.let { formatShutterSpeed(it) }
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { "ISO $it" }

                val latLong = exif.latLong
                val lat = latLong?.getOrNull(0) ?: photo.latitude
                val lon = latLong?.getOrNull(1) ?: photo.longitude
                val hasStrippable = latLong != null || PRIVACY_EXIF_TAGS.any { tag ->
                    !exif.getAttribute(tag).isNullOrBlank()
                }

                PhotoExifSummary(
                    cameraLabel = cameraLabel,
                    lensModel = lensModel,
                    focalLengthLabel = focalLength,
                    apertureLabel = aperture,
                    shutterSpeedLabel = exposureTime,
                    isoLabel = iso,
                    latitude = lat,
                    longitude = lon,
                    hasStrippableExif = hasStrippable
                )
            }
        }

    /**
     * Copies a device image into app cache, strips GPS and device-identifying EXIF tags,
     * and returns a FileProvider URI safe for external sharing. Never modifies the original.
     */
    suspend fun preparePrivacyShareUri(context: Context, photo: PhotoItemEntity): Uri? =
        withContext(Dispatchers.IO) {
            val uriStr = photo.contentUri ?: return@withContext null
            if (photo.isSample || photo.isVideo || !uriStr.startsWith("content://")) return@withContext null

            val shareDir = File(context.cacheDir, PRIVACY_SHARE_DIR).apply { mkdirs() }
            cleanupOldCacheFiles(shareDir)

            val ext = extensionForMime(photo.mimeType)
            val tempFile = File(shareDir, "swipepp_clean_${photo.id}_${System.currentTimeMillis()}.$ext")
            val copied = runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                    true
                } ?: false
            }.getOrDefault(false)

            if (!copied || !tempFile.exists() || tempFile.length() == 0L) {
                tempFile.delete()
                return@withContext null
            }

            val stripped = runCatching { stripAndVerifyPrivacyExif(tempFile) }
                .onFailure { Log.w(TAG, "Privacy EXIF strip failed for format ${photo.mimeType}", it) }
                .isSuccess
            if (!stripped) {
                tempFile.delete()
                return@withContext null
            }

            runCatching {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    tempFile
                )
            }.getOrNull()
        }

    internal fun stripAndVerifyPrivacyExif(file: File) {
        val exif = ExifInterface(file)
        PRIVACY_EXIF_TAGS.forEach { tag -> exif.setAttribute(tag, null) }
        exif.saveAttributes()

        val verified = ExifInterface(file)
        val remaining = PRIVACY_EXIF_TAGS.filter { tag -> !verified.getAttribute(tag).isNullOrBlank() }
        if (remaining.isNotEmpty()) {
            throw IOException("Sensitive EXIF remained after strip: ${remaining.joinToString()}")
        }
    }

    fun launchShareIntent(
        context: Context,
        uri: Uri,
        mimeType: String,
        chooserTitle: String
    ): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun launchEditIntent(
        context: Context,
        uri: Uri,
        mimeType: String,
        chooserTitle: String,
        grantWritePermission: Boolean
    ): Boolean {
        val intent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(uri, mimeType)
            var flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            if (grantWritePermission) flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            addFlags(flags)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    internal fun formatCameraLabel(make: String, model: String): String? {
        if (make.isBlank() && model.isBlank()) return null
        if (make.isBlank()) return model
        if (model.isBlank()) return make
        return if (model.startsWith(make, ignoreCase = true)) model else "$make $model"
    }

    internal fun formatFocalLength(mm: Double): String {
        val rounded = (mm * 10.0).roundToInt() / 10.0
        return if (rounded == rounded.toInt().toDouble()) {
            "${rounded.toInt()}mm"
        } else {
            String.format(Locale.US, "%.1fmm", rounded)
        }
    }

    internal fun formatAperture(fNumber: Double): String {
        val rounded = (fNumber * 10.0).roundToInt() / 10.0
        return if (rounded == rounded.toInt().toDouble()) {
            "f/${rounded.toInt()}"
        } else {
            String.format(Locale.US, "f/%.1f", rounded)
        }
    }

    internal fun formatShutterSpeed(seconds: Double): String {
        if (seconds <= 0.0) return ""
        return if (seconds >= 1.0) {
            val rounded = (seconds * 10.0).roundToInt() / 10.0
            if (rounded == rounded.toInt().toDouble()) "${rounded.toInt()}s"
            else String.format(Locale.US, "%.1fs", rounded)
        } else {
            val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }

    private fun extensionForMime(mimeType: String?): String = when (mimeType?.lowercase(Locale.US)) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heic", "image/heif" -> "heic"
        else -> "jpg"
    }

    private fun cleanupOldCacheFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - MAX_CACHE_AGE_MS
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }
}
