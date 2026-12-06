package com.example.data.privatevault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface PrivateVaultKeyProvider {
    fun key(): SecretKey
}

class AndroidKeystorePrivateVaultKeyProvider(
    private val alias: String = "swipepp_private_vault_master_v2"
) : PrivateVaultKeyProvider {
    override fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(false)
                .build()
        )
        return generator.generateKey()
    }
}

class PrivateVaultCrypto(private val keyProvider: PrivateVaultKeyProvider) {

    data class Header(val plainBytes: Long, val chunkCount: Int)

    fun encrypt(input: InputStream, output: OutputStream, plainBytes: Long): String {
        require(plainBytes > 0L) { "Private vault media must not be empty" }
        val chunkCount = chunkCountFor(plainBytes)
        val header = headerBytes(plainBytes, chunkCount)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        output.write(header)
        var remaining = plainBytes
        var chunkIndex = 0
        while (remaining > 0) {
            val plainLength = minOf(remaining, CHUNK_SIZE_BYTES.toLong()).toInt()
            readExactly(input, buffer, plainLength)
            digest.update(buffer, 0, plainLength)
            val iv = randomBytes(GCM_IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keyProvider.key(), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad(header, chunkIndex))
            val ciphertext = cipher.doFinal(buffer, 0, plainLength)
            output.write(iv)
            output.write(ciphertext)
            remaining -= plainLength
            chunkIndex++
        }
        if (input.read() >= 0 || chunkIndex != chunkCount) {
            throw IOException("Source media size changed during encryption")
        }
        output.flush()
        return digest.digest().toHex()
    }

    fun openDecryptingInputStream(file: File): InputStream =
        ChunkedDecryptingInputStream(file, keyProvider)

    fun openRandomAccess(file: File): PrivateVaultRandomAccess =
        PrivateVaultRandomAccess(file, keyProvider)

    fun decryptToFile(file: File, target: File) {
        openDecryptingInputStream(file).use { input ->
            target.outputStream().use { output ->
                input.copyTo(output, bufferSize = 128 * 1024)
                output.flush()
            }
        }
    }

    private inner class ChunkedDecryptingInputStream(
        file: File,
        private val keyProvider: PrivateVaultKeyProvider
    ) : InputStream() {
        private val input = FileInputStream(file)
        private val headerBytes: ByteArray
        private val header: Header
        private var chunkIndex = 0
        private var plaintext = ByteArray(0)
        private var plaintextOffset = 0
        private var closed = false

        init {
            val raw = ByteArray(HEADER_BYTES)
            readExactly(input, raw, raw.size)
            header = parseHeader(raw)
            headerBytes = raw
        }

        val length: Long get() = header.plainBytes

        override fun read(): Int {
            val one = ByteArray(1)
            val count = read(one, 0, 1)
            return if (count < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            if (closed) throw IOException("Stream closed")
            if (length == 0) return 0
            var written = 0
            while (written < length) {
                if (!ensurePlaintext()) return if (written == 0) -1 else written
                val count = minOf(length - written, plaintext.size - plaintextOffset)
                System.arraycopy(plaintext, plaintextOffset, target, offset + written, count)
                plaintextOffset += count
                written += count
            }
            return written
        }

        private fun ensurePlaintext(): Boolean {
            if (plaintextOffset < plaintext.size) return true
            if (chunkIndex >= header.chunkCount) return false
            plaintext = decryptNextChunk(input, headerBytes, header, chunkIndex, keyProvider.key())
            plaintextOffset = 0
            chunkIndex++
            return true
        }

        override fun close() {
            closed = true
            input.close()
        }
    }

    class PrivateVaultRandomAccess internal constructor(
        file: File,
        keyProvider: PrivateVaultKeyProvider
    ) : Closeable {
        private val randomAccess = RandomAccessFile(file, "r")
        private val key = keyProvider.key()
        private val headerBytes = ByteArray(HEADER_BYTES).also {
            randomAccess.readFully(it)
        }
        private val header = parseHeader(headerBytes)
        private var closed = false

        val length: Long get() = header.plainBytes

        @Synchronized
        fun readAt(position: Long, target: ByteArray, offset: Int, length: Int): Int {
            if (closed) throw IOException("Random access closed")
            if (position < 0 || position >= header.plainBytes) return -1
            var written = 0
            var cursor = position
            while (written < length && cursor < header.plainBytes) {
                val chunkIndex = (cursor / CHUNK_SIZE_BYTES).toInt()
                val plain = decryptChunkAt(randomAccess, headerBytes, header, chunkIndex, key)
                val chunkOffset = (cursor % CHUNK_SIZE_BYTES).toInt()
                val count = minOf(length - written, plain.size - chunkOffset)
                System.arraycopy(plain, chunkOffset, target, offset + written, count)
                cursor += count
                written += count
            }
            return if (written == 0) -1 else written
        }

        @Synchronized
        override fun close() {
            closed = true
            randomAccess.close()
        }
    }

    companion object {
        const val CHUNK_SIZE_BYTES = 1024 * 1024
        const val HEADER_BYTES = 20
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BYTES = 16
        private const val GCM_TAG_BITS = 128
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private val MAGIC = byteArrayOf('S'.code.toByte(), 'P'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())

        fun encryptedBytesForPlainBytes(plainBytes: Long): Long {
            val chunks = chunkCountFor(plainBytes)
            return HEADER_BYTES + plainBytes + chunks.toLong() * (GCM_IV_BYTES + GCM_TAG_BYTES)
        }

        internal fun chunkCountFor(plainBytes: Long): Int {
            require(plainBytes > 0L) { "Private vault media must not be empty" }
            val count = (plainBytes + CHUNK_SIZE_BYTES - 1L) / CHUNK_SIZE_BYTES
            require(count <= Int.MAX_VALUE) { "Private vault media is too large" }
            return count.toInt()
        }

        private fun headerBytes(plainBytes: Long, chunkCount: Int): ByteArray =
            ByteBuffer.allocate(HEADER_BYTES)
                .order(ByteOrder.BIG_ENDIAN)
                .put(MAGIC)
                .putInt(CHUNK_SIZE_BYTES)
                .putLong(plainBytes)
                .putInt(chunkCount)
                .array()

        internal fun parseHeader(raw: ByteArray): Header {
            if (raw.size != HEADER_BYTES) throw IOException("Invalid private vault header")
            val buffer = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN)
            val magic = ByteArray(4)
            buffer.get(magic)
            if (!magic.contentEquals(MAGIC)) throw IOException("Unsupported private vault format")
            val chunkSize = buffer.int
            val plainBytes = buffer.long
            val chunkCount = buffer.int
            if (chunkSize != CHUNK_SIZE_BYTES || plainBytes <= 0L || chunkCount != chunkCountFor(plainBytes)) {
                throw IOException("Corrupt private vault header")
            }
            return Header(plainBytes, chunkCount)
        }

        private fun aad(header: ByteArray, chunkIndex: Int): ByteArray =
            ByteBuffer.allocate(header.size + 4)
                .order(ByteOrder.BIG_ENDIAN)
                .put(header)
                .putInt(chunkIndex)
                .array()

        private fun randomBytes(count: Int): ByteArray {
            val bytes = ByteArray(count)
            java.security.SecureRandom().nextBytes(bytes)
            return bytes
        }

        private fun readExactly(input: InputStream, target: ByteArray, count: Int) {
            var offset = 0
            while (offset < count) {
                val read = input.read(target, offset, count - offset)
                if (read < 0) throw EOFException("Unexpected end of media stream")
                offset += read
            }
        }

        private fun decryptNextChunk(
            input: InputStream,
            header: ByteArray,
            parsed: Header,
            chunkIndex: Int,
            key: SecretKey
        ): ByteArray {
            val plainLength = plainLength(parsed, chunkIndex)
            val sealed = ByteArray(GCM_IV_BYTES + plainLength + GCM_TAG_BYTES)
            readExactly(input, sealed, sealed.size)
            return unsealChunk(sealed, header, chunkIndex, key)
        }

        private fun decryptChunkAt(
            file: RandomAccessFile,
            header: ByteArray,
            parsed: Header,
            chunkIndex: Int,
            key: SecretKey
        ): ByteArray {
            val plainLength = plainLength(parsed, chunkIndex)
            val sealed = ByteArray(GCM_IV_BYTES + plainLength + GCM_TAG_BYTES)
            file.seek(chunkOffset(chunkIndex))
            file.readFully(sealed)
            return unsealChunk(sealed, header, chunkIndex, key)
        }

        private fun unsealChunk(sealed: ByteArray, header: ByteArray, chunkIndex: Int, key: SecretKey): ByteArray {
            val iv = sealed.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = sealed.copyOfRange(GCM_IV_BYTES, sealed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad(header, chunkIndex))
            return try {
                cipher.doFinal(ciphertext)
            } catch (error: Exception) {
                throw IOException("Private vault chunk authentication failed", error)
            }
        }

        private fun plainLength(header: Header, chunkIndex: Int): Int {
            if (chunkIndex < 0 || chunkIndex >= header.chunkCount) throw IOException("Private vault chunk out of range")
            val remaining = header.plainBytes - chunkIndex.toLong() * CHUNK_SIZE_BYTES
            return minOf(remaining, CHUNK_SIZE_BYTES.toLong()).toInt()
        }

        private fun chunkOffset(chunkIndex: Int): Long =
            HEADER_BYTES + chunkIndex.toLong() * (CHUNK_SIZE_BYTES + GCM_IV_BYTES + GCM_TAG_BYTES)

        fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}
