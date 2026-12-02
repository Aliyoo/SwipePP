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

internal data class MediaStoreImageRef(val volume: String, val id: Long) {
    fun mayBeSameImage(other: MediaStoreImageRef): Boolean =
        id == other.id && (volume == other.volume || volume == "external" || other.volume == "external")

    companion object {
        fun parse(rawUri: String): MediaStoreImageRef? {
            val uri = Uri.parse(rawUri)
            val path = uri.pathSegments
            if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY ||
                uri.query != null || uri.fragment != null || path.size != 4 ||
                path[1] != "images" || path[2] != "media"
            ) return null
            val id = path[3].toLongOrNull()?.takeIf { it > 0 } ?: return null
            return MediaStoreImageRef(path[0], id)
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
        if (entry.operationType != "COMPRESSION") return CompressionRecoveryOutcome.UNVERIFIED
        val operationId = runCatching { UUID.fromString(entry.operationId).toString() }.getOrNull()
        if (operationId != entry.operationId || !entry.targetDisplayName.endsWith("_cmp_${operationId}.jpg")) {
            return CompressionRecoveryOutcome.UNVERIFIED
        }
        val original = MediaStoreImageRef.parse(entry.sourceContentUri) ?: return CompressionRecoveryOutcome.UNVERIFIED
        val recordedTarget = entry.targetContentUri?.let {
            MediaStoreImageRef.parse(it) ?: return CompressionRecoveryOutcome.UNVERIFIED
        }
        if (recordedTarget != null && original.mayBeSameImage(recordedTarget)) return CompressionRecoveryOutcome.UNVERIFIED

        val found = artifacts.find(entry)
        if (found.isEmpty()) return CompressionRecoveryOutcome.MISSING
        val artifact = found.singleOrNull()?.takeIf { it.isOwnedOutput } ?: return CompressionRecoveryOutcome.UNVERIFIED
        val target = MediaStoreImageRef.parse(artifact.uri) ?: return CompressionRecoveryOutcome.UNVERIFIED
        if (original.mayBeSameImage(target) || (recordedTarget != null && !recordedTarget.mayBeSameImage(target))) {
            return CompressionRecoveryOutcome.UNVERIFIED
        }
        if (dao.isCompressionArtifactIndexed(artifact.uri, "img_${target.id}")) return CompressionRecoveryOutcome.INDEXED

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
        val uri = entry.targetContentUri?.let(Uri::parse) ?: MediaStore.Images.Media.EXTERNAL_CONTENT_URI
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
                        ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volume), it.getLong(0)).toString()
                    }
                    add(CompressionArtifact(
                        uri = artifactUri,
                        isOwnedOutput = it.getString(2) == entry.targetDisplayName &&
                            it.getString(3) == context.packageName &&
                            it.getString(4) == "image/jpeg" &&
                            it.getString(5)?.startsWith("${Environment.DIRECTORY_PICTURES}/") == true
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
        val args = arrayOf(displayName, context.packageName, "image/jpeg")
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
