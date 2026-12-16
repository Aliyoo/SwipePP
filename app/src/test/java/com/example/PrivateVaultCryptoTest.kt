package com.example

import com.example.data.privatevault.PrivateVaultCrypto
import com.example.data.privatevault.PrivateVaultKeyProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class PrivateVaultCryptoTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val crypto = PrivateVaultCrypto(object : PrivateVaultKeyProvider {
        override fun key(): SecretKey = key
    })

    @Test
    fun roundTripsMultiChunkStreamAndRandomAccess() {
        val plain = ByteArray(PrivateVaultCrypto.CHUNK_SIZE_BYTES + 123_456)
        SecureRandom(byteArrayOf(7, 8, 9)).nextBytes(plain)
        val encrypted = ByteArrayOutputStream()
        val sha = crypto.encrypt(ByteArrayInputStream(plain), encrypted, plain.size.toLong())
        assertTrue(sha.matches(Regex("[0-9a-f]{64}")))
        assertEquals(
            PrivateVaultCrypto.encryptedBytesForPlainBytes(plain.size.toLong()),
            encrypted.size().toLong()
        )

        val file = kotlin.io.path.createTempFile().toFile()
        try {
            file.writeBytes(encrypted.toByteArray())
            val decoded = crypto.openDecryptingInputStream(file).use { it.readBytes() }
            assertArrayEquals(plain, decoded)

            crypto.openRandomAccess(file).use { random ->
                assertEquals(plain.size.toLong(), random.length)
                val target = ByteArray(200_000)
                val read = random.readAt(PrivateVaultCrypto.CHUNK_SIZE_BYTES - 100_000L, target, 0, target.size)
                assertEquals(target.size, read)
                assertArrayEquals(
                    plain.copyOfRange(PrivateVaultCrypto.CHUNK_SIZE_BYTES - 100_000, PrivateVaultCrypto.CHUNK_SIZE_BYTES + 100_000),
                    target
                )
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun authenticationFailsForTamperedChunk() {
        val plain = ByteArray(2048) { (it % 251).toByte() }
        val encrypted = ByteArrayOutputStream()
        crypto.encrypt(ByteArrayInputStream(plain), encrypted, plain.size.toLong())
        val bytes = encrypted.toByteArray()
        bytes[bytes.size - 20] = (bytes[bytes.size - 20] + 1).toByte()
        val file = kotlin.io.path.createTempFile().toFile()
        try {
            file.writeBytes(bytes)
            assertThrows(IOException::class.java) {
                crypto.openDecryptingInputStream(file).use { it.readBytes() }
            }
        } finally {
            file.delete()
        }
    }
}
