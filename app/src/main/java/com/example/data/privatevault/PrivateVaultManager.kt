package com.example.data.privatevault

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.data.FlipYearDao
import com.example.data.LocalMediaScanner
import com.example.data.MediaVisibility
import com.example.data.MotionPhotoType
import com.example.data.PhotoItemEntity
import com.example.data.PhotoStatus
import com.example.data.PrivateVaultItemEntity
import com.example.data.PrivateVaultOperationState
import com.example.data.SystemMediaState
import com.example.data.subjectcluster.SubjectClusteringConcurrency
import com.example.data.privateVaultContentUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

class PrivateVaultFileStore(
    context: Context,
    private val crypto: PrivateVaultCrypto = PrivateVaultCrypto(AndroidKeystorePrivateVaultKeyProvider())
) {
    private val vaultDir = File(context.filesDir, "private_vault")

    fun fileFor(fileName: String): File = File(vaultDir, fileName)

    fun newFile(operationId: String): File {
        vaultDir.mkdirs()
        return File(vaultDir, "$operationId.spv")
    }

    fun openInputStream(fileName: String): InputStream =
        crypto.openDecryptingInputStream(fileFor(fileName))

    fun openRandomAccess(fileName: String): PrivateVaultCrypto.PrivateVaultRandomAccess =
        crypto.openRandomAccess(fileFor(fileName))

    fun decryptToFile(fileName: String, target: File) {
        crypto.decryptToFile(fileFor(fileName), target)
    }

    fun encryptedSize(fileName: String, plainBytes: Long): Long =
        PrivateVaultCrypto.encryptedBytesForPlainBytes(plainBytes)

    suspend fun encrypt(input: InputStream, target: File, plainBytes: Long): String = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        target.outputStream().use { output ->
            crypto.encrypt(input, output, plainBytes)
        }
    }

    fun delete(fileName: String): Boolean = fileFor(fileName).delete()

    fun sweepOrphans(referencedNames: Set<String>) {
        vaultDir.listFiles()?.forEach { file ->
            if (file.isFile && file.extension == "spv" && file.name !in referencedNames) {
                file.delete()
            }
        }
    }
}

sealed interface PrivateVaultSecureOutcome {
    data object Secured : PrivateVaultSecureOutcome
    data class NeedsUserConsent(val pendingIntent: PendingIntent) : PrivateVaultSecureOutcome
    data class Failed(val reason: PrivateVaultFailure) : PrivateVaultSecureOutcome
}

sealed interface PrivateVaultRestoreOutcome {
    data object Restored : PrivateVaultRestoreOutcome
    data class Failed(val reason: PrivateVaultFailure) : PrivateVaultRestoreOutcome
}

enum class PrivateVaultFailure {
    UNSUPPORTED_MEDIA,
    SOURCE_UNVERIFIED,
    ENCRYPTION_FAILED,
    SOURCE_REMOVAL_INCOMPLETE,
    NOT_SECURED,
    DECRYPTION_FAILED,
    MEDIASTORE_PUBLISH_FAILED
}

class PrivateVaultManager(
    private val context: Context,
    private val dao: FlipYearDao,
    private val scanner: LocalMediaScanner,
    private val store: PrivateVaultFileStore = PrivateVaultFileStore(context)
) {
    val fileStore: PrivateVaultFileStore get() = store

    suspend fun securePhoto(photo: PhotoItemEntity): PrivateVaultSecureOutcome = withContext(Dispatchers.IO) {
        val failure = validateSecureEligible(photo)
        if (failure != null) return@withContext PrivateVaultSecureOutcome.Failed(failure)
        val originalUri = requireNotNull(photo.contentUri)
        if (scanner.querySystemMediaState(photo, reportQueryFailure = false) != SystemMediaState.ACTIVE) {
            return@withContext PrivateVaultSecureOutcome.Failed(PrivateVaultFailure.SOURCE_UNVERIFIED)
        }

        val now = System.currentTimeMillis()
        val existing = dao.getPrivateVaultItem(photo.id)
        var item = if (existing != null && existing.state in setOf(
                PrivateVaultOperationState.ENCRYPTED_VERIFIED.name,
                PrivateVaultOperationState.AWAITING_SOURCE_REMOVAL.name
            ) && existing.originalContentUri == originalUri &&
            existing.originalMediaStoreKey == photo.mediaStoreKey &&
            store.fileFor(existing.encryptedFileName).isFile &&
            verifySourceAndEncryptedContent(originalUri, existing)
        ) {
            existing
        } else {
            val operationId = UUID.randomUUID().toString()
            val target = store.newFile(operationId)
            val displayName = queryDisplayName(Uri.parse(originalUri)) ?: defaultDisplayName(photo)
            val fresh = PrivateVaultItemEntity(
                photoId = photo.id,
                operationId = operationId,
                state = PrivateVaultOperationState.ENCRYPTING.name,
                originalContentUri = originalUri,
                originalMediaStoreKey = photo.mediaStoreKey,
                originalDisplayName = displayName,
                encryptedFileName = target.name,
                plainSha256 = "",
                plainBytes = photo.fileSizeBytes,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsertPrivateVaultItem(fresh)
            val encryptedHash = try {
                context.contentResolver.openInputStream(Uri.parse(originalUri))?.use { input ->
                    store.encrypt(input, target, photo.fileSizeBytes)
                } ?: throw IOException("Could not open source media")
            } catch (error: Exception) {
                store.delete(target.name)
                dao.upsertPrivateVaultItem(
                    fresh.copy(
                        state = PrivateVaultOperationState.FAILED.name,
                        updatedAtMillis = System.currentTimeMillis(),
                        lastError = error.javaClass.simpleName
                    )
                )
                return@withContext PrivateVaultSecureOutcome.Failed(PrivateVaultFailure.ENCRYPTION_FAILED)
            }
            val verified = try {
                sha256(store.openInputStream(target.name)) == encryptedHash
            } catch (_: Exception) {
                false
            }
            if (!verified) {
                store.delete(target.name)
                dao.upsertPrivateVaultItem(
                    fresh.copy(
                        state = PrivateVaultOperationState.FAILED.name,
                        updatedAtMillis = System.currentTimeMillis(),
                        lastError = "encrypted verification failed"
                    )
                )
                return@withContext PrivateVaultSecureOutcome.Failed(PrivateVaultFailure.ENCRYPTION_FAILED)
            }
            fresh.copy(
                state = PrivateVaultOperationState.ENCRYPTED_VERIFIED.name,
                plainSha256 = encryptedHash,
                updatedAtMillis = System.currentTimeMillis()
            ).also { dao.upsertPrivateVaultItem(it) }
        }

        // The source may have changed while encryption was running or consent was pending.
        // Never delete a newer source merely because its URI and row id are unchanged.
        if (!verifySourceAndEncryptedContent(originalUri, item)) {
            return@withContext PrivateVaultSecureOutcome.Failed(PrivateVaultFailure.SOURCE_UNVERIFIED)
        }
        when (val removal = removeOriginalAfterVerification(photo, item)) {
            is OriginalRemovalOutcome.Removed -> {
                if (!finalizeSecuredPhoto(photo.id, sourceDeletionProven = true)) {
                    PrivateVaultSecureOutcome.Failed(PrivateVaultFailure.SOURCE_REMOVAL_INCOMPLETE)
                } else {
                    PrivateVaultSecureOutcome.Secured
                }
            }
            is OriginalRemovalOutcome.NeedsConsent -> {
                item = item.copy(
                    state = PrivateVaultOperationState.AWAITING_SOURCE_REMOVAL.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
                dao.upsertPrivateVaultItem(item)
                PrivateVaultSecureOutcome.NeedsUserConsent(removal.pendingIntent)
            }
            OriginalRemovalOutcome.Failed -> PrivateVaultSecureOutcome.Failed(PrivateVaultFailure.SOURCE_REMOVAL_INCOMPLETE)
        }
    }

    suspend fun finalizeSecuredPhoto(
        photoId: Long,
        sourceDeletionProven: Boolean = false,
        retrySourceRemoval: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val item = dao.getPrivateVaultItem(photoId) ?: return@withContext false
        if (item.state == PrivateVaultOperationState.SECURED.name) return@withContext true
        if (item.state !in setOf(
                PrivateVaultOperationState.ENCRYPTED_VERIFIED.name,
                PrivateVaultOperationState.AWAITING_SOURCE_REMOVAL.name
            )
        ) return@withContext false
        val photos = dao.getPhotosByIds(listOf(photoId))
        val photo = photos.singleOrNull() ?: return@withContext false
        if (photo.isPrivate) {
            dao.upsertPrivateVaultItem(
                item.copy(state = PrivateVaultOperationState.SECURED.name, updatedAtMillis = System.currentTimeMillis())
            )
            return@withContext true
        }
        val statePhoto = photo.copy(
            contentUri = item.originalContentUri,
            mediaStoreKey = item.originalMediaStoreKey
        )
        var deletionProven = sourceDeletionProven
        if (retrySourceRemoval && !sourceDeletionProven) {
            // On Android 10 the user approves a recoverable delete request, then the
            // app retries the deletion. Re-check the exact bytes here because the URI
            // may have been replaced while the system confirmation was on screen.
            if (!verifySourceAndEncryptedContent(item.originalContentUri, item)) {
                return@withContext false
            }
            deletionProven = runCatching {
                context.contentResolver.delete(Uri.parse(item.originalContentUri), null, null) > 0
            }.getOrDefault(false)
        }
        val state = scanner.querySystemMediaState(statePhoto, reportQueryFailure = false)
        when {
            state == SystemMediaState.TRASHED || state == SystemMediaState.ABSENT ||
                (state == SystemMediaState.UNKNOWN && deletionProven) -> {
                SubjectClusteringConcurrency.mutationLock.withLock {
                    dao.commitPrivateSecuredPhoto(photoId, item.originalContentUri, privateVaultContentUri(photoId))
                }
                dao.upsertPrivateVaultItem(
                    item.copy(state = PrivateVaultOperationState.SECURED.name, updatedAtMillis = System.currentTimeMillis())
                )
                true
            }
            else -> false
        }
    }

    suspend fun cancelPendingSecuring(photoId: Long): Boolean = withContext(Dispatchers.IO) {
        val item = dao.getPrivateVaultItem(photoId) ?: return@withContext true
        if (item.state !in setOf(
                PrivateVaultOperationState.ENCRYPTED_VERIFIED.name,
                PrivateVaultOperationState.AWAITING_SOURCE_REMOVAL.name
            )
        ) return@withContext false
        if (finalizeSecuredPhoto(photoId)) return@withContext true
        val photo = dao.getPhotosByIds(listOf(photoId)).singleOrNull() ?: return@withContext false
        val statePhoto = photo.copy(
            contentUri = item.originalContentUri,
            mediaStoreKey = item.originalMediaStoreKey
        )
        if (scanner.querySystemMediaState(statePhoto, reportQueryFailure = false) != SystemMediaState.ACTIVE) {
            return@withContext false
        }
        store.delete(item.encryptedFileName)
        dao.deletePrivateVaultItem(photoId)
        true
    }

    suspend fun restorePhoto(photo: PhotoItemEntity): PrivateVaultRestoreOutcome = withContext(Dispatchers.IO) {
        val item = dao.getPrivateVaultItem(photo.id)
            ?: return@withContext PrivateVaultRestoreOutcome.Failed(PrivateVaultFailure.NOT_SECURED)
        if (!photo.isPrivate || item.state != PrivateVaultOperationState.SECURED.name) {
            return@withContext PrivateVaultRestoreOutcome.Failed(PrivateVaultFailure.NOT_SECURED)
        }
        val operationId = UUID.randomUUID().toString()
        val extension = item.originalDisplayName.substringAfterLast('.', extensionForMime(photo.mimeType, photo.isVideo))
        val restoreDisplayName = restoreDisplayName(item.originalDisplayName, extension, operationId)
        dao.upsertPrivateVaultItem(
            item.copy(
                state = PrivateVaultOperationState.RESTORING.name,
                restoreTargetUri = null,
                restoreDisplayName = restoreDisplayName,
                updatedAtMillis = System.currentTimeMillis(),
                lastError = null
            )
        )
        var temp: File? = null
        var targetUri: Uri? = null
        try {
            temp = File.createTempFile("private_restore_", ".bin", context.cacheDir)
            store.decryptToFile(item.encryptedFileName, temp!!)
            if (sha256(temp!!.inputStream()) != item.plainSha256) throw IOException("Restore plaintext hash mismatch")
            targetUri = insertRestoredMedia(photo, restoreDisplayName)
                ?: throw IOException("MediaStore insert failed")
            dao.upsertPrivateVaultItem(
                item.copy(
                    state = PrivateVaultOperationState.RESTORING.name,
                    restoreTargetUri = targetUri.toString(),
                    restoreDisplayName = restoreDisplayName,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            val written = context.contentResolver.openOutputStream(targetUri, "w")?.use { output ->
                temp!!.inputStream().use { input -> input.copyTo(output, 128 * 1024) }
                true
            } == true
            if (!written) throw IOException("MediaStore write failed")
            publishRestoredMedia(targetUri, photo.isVideo)
            val targetHash = context.contentResolver.openInputStream(targetUri)?.use { sha256(it) }
            if (targetHash != item.plainSha256) throw IOException("Restored media hash mismatch")
            val mediaKey = (if (photo.isVideo) scanner.publishedVideoKey(targetUri) else scanner.publishedImageKey(targetUri))
                ?: throw IOException("Restored media key unavailable")
            dao.commitPrivateRestoredPhoto(photo.id, targetUri.toString(), mediaKey, System.currentTimeMillis())
            store.delete(item.encryptedFileName)
            PrivateVaultRestoreOutcome.Restored
        } catch (error: Exception) {
            targetUri?.let { uri -> runCatching { context.contentResolver.delete(uri, null, null) } }
            if (dao.getPrivateVaultItem(photo.id) != null) {
                dao.upsertPrivateVaultItem(
                    item.copy(
                        state = PrivateVaultOperationState.SECURED.name,
                        restoreTargetUri = null,
                        restoreDisplayName = null,
                        updatedAtMillis = System.currentTimeMillis(),
                        lastError = error.javaClass.simpleName
                    )
                )
            }
            PrivateVaultRestoreOutcome.Failed(
                if (targetUri == null) PrivateVaultFailure.DECRYPTION_FAILED else PrivateVaultFailure.MEDIASTORE_PUBLISH_FAILED
            )
        } finally {
            temp?.delete()
        }
    }

    suspend fun reconcileInterruptedOperations() = withContext(Dispatchers.IO) {
        val activeStates = listOf(
            PrivateVaultOperationState.ENCRYPTING.name,
            PrivateVaultOperationState.ENCRYPTED_VERIFIED.name,
            PrivateVaultOperationState.AWAITING_SOURCE_REMOVAL.name,
            PrivateVaultOperationState.RESTORING.name
        )
        val rows = dao.getPrivateVaultItemsInStates(activeStates)
        for (item in rows) {
            when (item.state) {
                PrivateVaultOperationState.ENCRYPTING.name -> {
                    store.delete(item.encryptedFileName)
                    dao.upsertPrivateVaultItem(
                        item.copy(
                            state = PrivateVaultOperationState.CANCELLED.name,
                            updatedAtMillis = System.currentTimeMillis(),
                            lastError = "interrupted before source removal"
                        )
                    )
                }
                PrivateVaultOperationState.ENCRYPTED_VERIFIED.name,
                PrivateVaultOperationState.AWAITING_SOURCE_REMOVAL.name -> finalizeSecuredPhoto(item.photoId)
                PrivateVaultOperationState.RESTORING.name -> reconcileRestoring(item)
            }
        }
        val referenced = dao.getPrivateVaultItemsInStates(
            PrivateVaultOperationState.entries.map { it.name }
        ).mapTo(HashSet()) { it.encryptedFileName }
        store.sweepOrphans(referenced)
        rows.size
    }

    private suspend fun reconcileRestoring(item: PrivateVaultItemEntity) {
        val photo = dao.getPhotosByIds(listOf(item.photoId)).singleOrNull() ?: return
        if (!photo.isPrivate) {
            dao.deletePrivateVaultItem(item.photoId)
            return
        }
        val target = item.restoreTargetUri
        if (!target.isNullOrBlank()) {
            val targetHash = runCatching {
                context.contentResolver.openInputStream(Uri.parse(target))?.use { sha256(it) }
            }.getOrNull()
            if (targetHash == item.plainSha256) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isPendingMedia(Uri.parse(target))) {
                    runCatching { publishRestoredMedia(Uri.parse(target), photo.isVideo) }
                }
                val key = if (photo.isVideo) scanner.publishedVideoKey(Uri.parse(target)) else scanner.publishedImageKey(Uri.parse(target))
                if (key != null) {
                    dao.commitPrivateRestoredPhoto(item.photoId, target, key, System.currentTimeMillis())
                    store.delete(item.encryptedFileName)
                    return
                }
            }
            runCatching { context.contentResolver.delete(Uri.parse(target), null, null) }
        }
        if (store.fileFor(item.encryptedFileName).isFile) {
            dao.upsertPrivateVaultItem(
                item.copy(
                    state = PrivateVaultOperationState.SECURED.name,
                    restoreTargetUri = null,
                    restoreDisplayName = null,
                    updatedAtMillis = System.currentTimeMillis(),
                    lastError = "restore interrupted"
                )
            )
        } else {
            dao.upsertPrivateVaultItem(
                item.copy(
                    state = PrivateVaultOperationState.FAILED.name,
                    updatedAtMillis = System.currentTimeMillis(),
                    lastError = "encrypted source missing"
                )
            )
        }
    }

    private fun validateSecureEligible(photo: PhotoItemEntity): PrivateVaultFailure? {
        if (photo.isSample || photo.isPrivate || photo.photoStatus !in setOf(PhotoStatus.UNREVIEWED, PhotoStatus.KEPT) ||
            photo.mediaVisibilityKind != MediaVisibility.VISIBLE || photo.contentUri?.startsWith("content://") != true ||
            photo.mediaStoreKey.isNullOrBlank() || photo.fileSizeBytes <= 0L ||
            photo.motionPhotoKind == MotionPhotoType.PAIRED
        ) return PrivateVaultFailure.UNSUPPORTED_MEDIA
        return null
    }

    private sealed interface OriginalRemovalOutcome {
        data object Removed : OriginalRemovalOutcome
        data class NeedsConsent(val pendingIntent: PendingIntent) : OriginalRemovalOutcome
        data object Failed : OriginalRemovalOutcome
    }

    private fun removeOriginalAfterVerification(
        photo: PhotoItemEntity,
        item: PrivateVaultItemEntity
    ): OriginalRemovalOutcome {
        val sourceUri = item.originalContentUri
        if (photo.contentUri != sourceUri || !verifySourceAndEncryptedContent(sourceUri, item)) {
            return OriginalRemovalOutcome.Failed
        }
        val uri = Uri.parse(sourceUri)
        return try {
            val removed = context.contentResolver.delete(uri, null, null)
            if (removed > 0) OriginalRemovalOutcome.Removed else OriginalRemovalOutcome.Failed
        } catch (security: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                }.getOrNull()?.let { return OriginalRemovalOutcome.NeedsConsent(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && security is RecoverableSecurityException) {
                return OriginalRemovalOutcome.NeedsConsent(security.userAction.actionIntent)
            }
            OriginalRemovalOutcome.Failed
        } catch (_: Exception) {
            OriginalRemovalOutcome.Failed
        }
    }

    /** `plainSha256` is the SHA-256 of decrypted plaintext, never encrypted file bytes. */
    private fun verifySourceAndEncryptedContent(
        sourceUri: String,
        item: PrivateVaultItemEntity
    ): Boolean {
        if (item.plainSha256.isBlank() || item.plainBytes <= 0L) return false
        return runCatching {
            val sourceHash = context.contentResolver.openInputStream(Uri.parse(sourceUri))
                ?.use(::sha256) ?: return@runCatching false
            val encryptedHash = store.openInputStream(item.encryptedFileName).use(::sha256)
            sourceHash == item.plainSha256 && encryptedHash == item.plainSha256
        }.getOrDefault(false)
    }

    private fun insertRestoredMedia(photo: PhotoItemEntity, displayName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, photo.mimeType ?: if (photo.isVideo) "video/mp4" else "image/jpeg")
            put(MediaStore.MediaColumns.DATE_TAKEN, photo.takenAtMillis)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && photo.isFavorite) {
                put(MediaStore.MediaColumns.IS_FAVORITE, 1)
            }
            if (photo.widthPx > 0) put(MediaStore.MediaColumns.WIDTH, photo.widthPx)
            if (photo.heightPx > 0) put(MediaStore.MediaColumns.HEIGHT, photo.heightPx)
            if (photo.isVideo && photo.durationMs > 0) put(MediaStore.MediaColumns.DURATION, photo.durationMs)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val base = if (photo.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                val bucket = photo.bucketName?.takeIf { it.isNotBlank() } ?: "SwipePP"
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$base/$bucket")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val collection = if (photo.isVideo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        return runCatching { context.contentResolver.insert(collection, values) }.getOrNull()
    }

    private fun publishRestoredMedia(uri: Uri, isVideo: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        val updated = context.contentResolver.update(uri, values, null, null)
        if (updated <= 0) throw IOException(if (isVideo) "Video publication failed" else "Image publication failed")
    }

    private fun isPendingMedia(uri: Uri): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING), null, null, null)?.use { cursor ->
                cursor.moveToFirst() && cursor.getInt(0) == 1
            } == true
        }.getOrDefault(false)
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun defaultDisplayName(photo: PhotoItemEntity): String {
        val extension = extensionForMime(photo.mimeType, photo.isVideo)
        return "media_${photo.id}.$extension"
    }

    private fun extensionForMime(mimeType: String?, isVideo: Boolean): String =
        MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: if (isVideo) "mp4" else "jpg"

    private fun restoreDisplayName(originalDisplayName: String, extension: String, operationId: String): String {
        val base = originalDisplayName.substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9_\\-\\u4e00-\\u9fa5]"), "_")
            .take(32)
            .ifBlank { "private_media" }
        return "${base}_pv_${operationId.take(8)}.$extension"
    }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
