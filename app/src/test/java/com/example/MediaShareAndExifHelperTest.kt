package com.example

import androidx.exifinterface.media.ExifInterface
import com.example.data.MediaShareAndExifHelper
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.awt.image.BufferedImage
import java.io.IOException
import javax.imageio.ImageIO

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaShareAndExifHelperTest {

    @Test
    fun stripAndVerifyPrivacyExifRemovesLocationAndDeviceIdentity() {
        val file = java.io.File.createTempFile("privacy-strip", ".jpg")
        try {
            val image = BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB)
            ImageIO.write(image, "jpg", file)
            val seed = ExifInterface(file)
            seed.setAttribute(ExifInterface.TAG_MAKE, "ACME")
            seed.setAttribute(ExifInterface.TAG_MODEL, "Camera One")
            seed.setLatLong(39.9042, 116.4074)
            seed.saveAttributes()

            MediaShareAndExifHelper.stripAndVerifyPrivacyExif(file)

            val verified = ExifInterface(file)
            assertNull(verified.getAttribute(ExifInterface.TAG_MAKE))
            assertNull(verified.getAttribute(ExifInterface.TAG_MODEL))
            assertNull(verified.latLong)
        } finally {
            file.delete()
        }
    }

    @Test
    fun stripAndVerifyPrivacyExifRejectsUnreadableImage() {
        val file = java.io.File.createTempFile("privacy-strip", ".jpg")
        try {
            file.writeText("not a jpeg")
            assertThrows(IOException::class.java) {
                MediaShareAndExifHelper.stripAndVerifyPrivacyExif(file)
            }
        } finally {
            file.delete()
        }
    }
}
