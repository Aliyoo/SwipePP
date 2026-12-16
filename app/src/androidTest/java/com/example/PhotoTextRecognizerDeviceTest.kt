package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.textindex.MlKitPhotoTextRecognizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoTextRecognizerDeviceTest {

    @Test
    fun hardwareBitmapIsConvertedBeforeMlKitRecognition() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceBitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        Canvas(sourceBitmap).drawColor(Color.WHITE)
        val file = java.io.File(context.cacheDir, "ocr-hardware-source.png")
        file.outputStream().use { sourceBitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_HARDWARE
        }
        assertTrue(bitmap.config == Bitmap.Config.HARDWARE)
        val recognizer = MlKitPhotoTextRecognizer()
        try {
            assertNotNull(recognizer.recognize(bitmap))
        } finally {
            recognizer.close()
        }
    }

    @Test
    fun tinyBitmapCompletesAsEmptyText() = runBlocking {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val recognizer = MlKitPhotoTextRecognizer()
        try {
            assertEquals("", recognizer.recognize(bitmap))
        } finally {
            recognizer.close()
        }
    }
}
