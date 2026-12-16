package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.util.UUID

internal data class MediaStoreMediaRef(val volume: String, val id: Long, val mediaPath: String) {
    fun mayBeSameMedia(other: MediaStoreMediaRef): Boolean =
        id == other.id && mediaPath == other.mediaPath &&
            (volume == other.volume || volume == "external" || other.volume == "external")

    companion object {
        fun parse(rawUri: String): MediaStoreMediaRef? {
            val uri = Uri.parse(rawUri)
            val path = uri.pathSegments
            if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY ||
                uri.query != null || uri.fragment != null || path.size != 4 ||
                path[1] !in setOf("images", "video") || path[2] != "media"
            ) return null
            val id = path[3].toLongOrNull()?.takeIf { it > 0 } ?: return null
            return MediaStoreMediaRef(path[0], id, path[1])
        }
    }
}

internal data class CompressionArtifact(val uri: String, val isOwnedOutput: Boolean)

internal interface CompressionArtifactStore {
    fun find(entry: MediaOperationJournalEntity): List<CompressionArtifact>
    fun deleteOwned(uri: String, displayName: String): Boolean
}

internal enum class CompressionRecoveryOutcome {
    REMOVED, MISSING, UNVERIFIED, INDEXED, CHECK_FAILED
}

internal data class CompressionRecoveryReport(val unresolvedCount: Int, val failedChecks: Int)

internal class CompressionRecovery(private val dao: FlipYearDao, private val artifacts: CompressionArtifactStore) {
    suspend fun inspect(entry: MediaOperationJournalEntity): CompressionRecoveryOutcome {
        val isVideo = entry.operationType == "VIDEO_COMPRESSION"
        if (entry.operationType != "COMPRESSION" && !isVideo) return CompressionRecoveryOutcome.UNVERIFIED
        val operationId = runCatching { UUID.fromString(entry.operationId).toString() }.getOrNull()
        if (operationId != entry.operationId || !entry.targetDisplayName.endsWith(if (isVideo) "_vcmp_${operationId}.mp4" else "_cmp_${operationId}.jpg")) {
            return CompressionRecoveryOutcome.UNVERIFIED
        }
        val original = MediaStoreMediaRef.parse(entry.sourceContentUri) ?: return CompressionRecoveryOutcome.UNVERIFIED
        val recordedTarget = entry.targetContentUri?.let {
            MediaStoreMediaRef.parse(it) ?: return CompressionRecoveryOutcome.UNVERIFIED
        }
        if (recordedTarget != null && original.mayBeSameMedia(recordedTarget)) return CompressionRecoveryOutcome.UNVERIFIED

        val found = artifacts.find(entry)
        if (found.isEmpty()) return CompressionRecoveryOutcome.MISSING
        val artifact = found.singleOrNull()?.takeIf { it.isOwnedOutput } ?: return CompressionRecoveryOutcome.UNVERIFIED
        val target = MediaStoreMediaRef.parse(artifact.uri) ?: return CompressionRecoveryOutcome.UNVERIFIED
        if (original.mayBeSameMedia(target) || (recordedTarget != null && !recordedTarget.mayBeSameMedia(target))) {
            return CompressionRecoveryOutcome.UNVERIFIED
        }
        if (dao.isCompressionArtifactIndexed(artifact.uri, if (isVideo) "vid_${target.id}" else "img_${target.id}")) return CompressionRecoveryOutcome.INDEXED

        if (!artifacts.deleteOwned(artifact.uri, entry.targetDisplayName)) return CompressionRecoveryOutcome.CHECK_FAILED
        return CompressionRecoveryOutcome.REMOVED
    }
}

/** Ownership is available from Android 10. Older releases leave the recovery record for review. */
internal class MediaStoreCompressionArtifacts(private val context: Context) : CompressionArtifactStore {
    private val resolver get() = context.contentResolver

    override fun find(entry: MediaOperationJournalEntity): List<CompressionArtifact> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return listOf(CompressionArtifact(entry.targetContentUri.orEmpty(), isOwnedOutput = false))
        }
        val videoArtifact = entry.operationType == "VIDEO_COMPRESSION"
        val uri = entry.targetContentUri?.let(Uri::parse) ?: if (videoArtifact) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val selection = if (entry.targetContentUri == null) "${MediaStore.MediaColumns.DISPLAY_NAME} = ?" else null
        val args = if (selection != null) arrayOf(entry.targetDisplayName) else null
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.VOLUME_NAME,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            resolver.query(uri, projection, matchingArguments(selection, args), null)
        } else {
            @Suppress("DEPRECATION")
            resolver.query(MediaStore.setIncludePending(uri), projection, selection, args, null)
        } ?: throw IOException("Compression artifact query returned no cursor")

        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val volume = it.getString(1)
                    val artifactUri = if (volume.isNullOrBlank()) {
                        ""
                    } else {
                        ContentUris.withAppendedId(if (videoArtifact) MediaStore.Video.Media.getContentUri(volume) else MediaStore.Images.Media.getContentUri(volume), it.getLong(0)).toString()
                    }
                    add(CompressionArtifact(
                        uri = artifactUri,
                        isOwnedOutput = it.getString(2) == entry.targetDisplayName &&
                            it.getString(3) == context.packageName &&
                            (it.getString(4) == if (videoArtifact) "video/mp4" else "image/jpeg") &&
                            it.getString(5)?.startsWith(if (videoArtifact) "${Environment.DIRECTORY_MOVIES}/" else "${Environment.DIRECTORY_PICTURES}/") == true
                    ))
                    if (size > 1) break
                }
            }
        }
    }

    override fun deleteOwned(uri: String, displayName: String): Boolean {
        // Older releases cannot verify ownership; keep the recovery record for review.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false

        val target = Uri.parse(uri)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?"
        val videoArtifact = displayName.endsWith(".mp4")
        val args = arrayOf(displayName, context.packageName, if (videoArtifact) "video/mp4" else "image/jpeg")
        val removed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            resolver.delete(target, matchingArguments(selection, args))
        } else {
            @Suppress("DEPRECATION")
            resolver.delete(MediaStore.setIncludePending(target), selection, args)
        }
        return removed == 1
    }

    private fun matchingArguments(selection: String?, args: Array<String>?) = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
        if (selection != null) {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
        }
    }
}
