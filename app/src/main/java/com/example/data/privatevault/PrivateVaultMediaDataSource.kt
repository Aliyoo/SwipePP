package com.example.data.privatevault

import android.media.MediaDataSource
import java.io.IOException

class PrivateVaultMediaDataSource(
    private val access: PrivateVaultCrypto.PrivateVaultRandomAccess
) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
        access.readAt(position, buffer, offset, size)

    override fun getSize(): Long = access.length

    override fun close() {
        access.close()
    }
}
