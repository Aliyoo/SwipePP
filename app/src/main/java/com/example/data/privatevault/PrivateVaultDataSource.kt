package com.example.data.privatevault

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.example.data.FlipYearDatabase
import java.io.IOException

@OptIn(markerClass = [UnstableApi::class])
class PrivateVaultDataSource(private val context: Context) : BaseDataSource(false) {
    private var access: PrivateVaultCrypto.PrivateVaultRandomAccess? = null
    private var uri: Uri? = null
    private var position = 0L

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val mediaUri = dataSpec.uri
        val photoId = mediaUri.pathSegments.lastOrNull()?.toLongOrNull()
            ?: throw IOException("Invalid private vault media URI")
        val item = FlipYearDatabase.getInstance(context).flipYearDao().getPrivateVaultItemBlocking(photoId)
            ?: throw IOException("Private vault media metadata missing")
        val opened = PrivateVaultFileStore(context).openRandomAccess(item.encryptedFileName)
        access = opened
        uri = mediaUri
        position = dataSpec.position.coerceIn(0L, opened.length)
        transferStarted(dataSpec)
        return opened.length - position
    }

    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        if (readLength == 0) return 0
        val opened = access ?: throw IOException("Private vault data source is not open")
        val count = opened.readAt(position, buffer, offset, readLength)
        if (count < 0) return C.RESULT_END_OF_INPUT
        position += count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        access?.close()
        access = null
        uri = null
        position = 0L
        transferEnded()
    }

    class Factory(private val context: Context) : DataSource.Factory {
        override fun createDataSource(): DataSource = PrivateVaultDataSource(context.applicationContext)
    }
}
