package com.example.data.privatevault

import android.content.Context
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import com.example.data.FlipYearDatabase
import okio.buffer
import okio.source

class PrivateVaultImageFetcher(
    private val context: Context,
    private val uri: Uri
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val photoId = uri.pathSegments.lastOrNull()?.toLongOrNull()
            ?: throw IllegalArgumentException("Invalid private vault media URI")
        val item = FlipYearDatabase.getInstance(context).flipYearDao().getPrivateVaultItem(photoId)
            ?: throw IllegalArgumentException("Private vault media metadata missing")
        val stream = PrivateVaultFileStore(context).openInputStream(item.encryptedFileName)
        return SourceResult(
            source = ImageSource(stream.source().buffer(), context),
            mimeType = null,
            dataSource = DataSource.DISK
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.scheme == "privatevault") PrivateVaultImageFetcher(context, data) else null
    }
}
