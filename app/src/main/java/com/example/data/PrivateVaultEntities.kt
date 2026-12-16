package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PrivateVaultOperationState {
    ENCRYPTING,
    ENCRYPTED_VERIFIED,
    AWAITING_SOURCE_REMOVAL,
    SECURED,
    RESTORING,
    FAILED,
    CANCELLED
}

@Entity(tableName = "private_vault_items")
data class PrivateVaultItemEntity(
    @PrimaryKey val photoId: Long,
    val operationId: String,
    val state: String,
    val originalContentUri: String,
    val originalMediaStoreKey: String?,
    val originalDisplayName: String,
    val encryptedFileName: String,
    val plainSha256: String,
    val plainBytes: Long,
    val restoreTargetUri: String? = null,
    val restoreDisplayName: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val lastError: String? = null
)

fun privateVaultContentUri(photoId: Long): String = "privatevault://media/$photoId"

fun isPrivateVaultContentUri(uri: String?): Boolean =
    uri?.startsWith("privatevault://media/") == true
