package com.example

import com.example.data.smarttag.firstDecodable
import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SmartTagDecodeFallbackTest {
    @Test fun usesThumbnailIfOriginalDecodersFail() {
        val attempts = mutableListOf<String>()
        val result = firstDecodable(
            { attempts += "platform"; throw IOException("unreadable") },
            { attempts += "legacy"; null },
            { attempts += "thumbnail"; "image" }
        )
        assertEquals("image", result)
        assertEquals(listOf("platform", "legacy", "thumbnail"), attempts)
    }

    @Test fun originalSuccessDoesNotUseThumbnail() {
        val result = firstDecodable({ "original" }, { error("must not run") })
        assertEquals("original", result)
    }

    @Test fun noUsableSourceStaysFailed() {
        assertNull(firstDecodable<String>({ null }, { throw IOException() }, { null }))
    }

    @Test fun cancellationDoesNotTryAnotherDecoder() {
        assertThrows(CancellationException::class.java) {
            firstDecodable<String>({ throw CancellationException() }, { error("must not run") })
        }
    }
}
