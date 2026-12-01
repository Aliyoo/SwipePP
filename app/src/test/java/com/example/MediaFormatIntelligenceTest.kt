package com.example

import com.example.data.ImageFormat
import com.example.data.MediaSubtype
import com.example.data.MediaType
import com.example.data.MotionPhotoType
import com.example.data.PhotoItemEntity
import com.example.data.ScannedMediaItem
import com.example.data.classifyMediaSubtype
import com.example.data.isPotentiallyAnimatedImage
import com.example.data.isSafelyCompressibleImage
import com.example.data.pairLivePhotoItems
import com.example.data.resolveImageFormat
import com.example.data.scanEmbeddedVideoOffset
import com.example.data.scanSamsungFooterInfo
import com.example.data.scanSamsungMotionPhotoInfo
import com.example.data.xmpDeclaresVideoItem
import com.example.data.xmpIndicatesMotionPhoto
import com.example.ui.DescriptiveTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFormatIntelligenceTest {

    private fun photo(
        key: String,
        mediaType: MediaType = MediaType.IMAGE,
        displayBase: String = key,
        takenAt: Long = 1_700_000_000_000L,
        durationMs: Long = 0L,
        format: ImageFormat = ImageFormat.UNKNOWN,
        subtype: MediaSubtype = MediaSubtype.STANDARD,
        isAnimated: Boolean = false,
        motionType: MotionPhotoType = MotionPhotoType.NONE,
        motionVideoUri: String? = null
    ): PhotoItemEntity {
        return PhotoItemEntity(
            mediaStoreKey = key,
            mediaType = mediaType.name,
            durationMs = durationMs,
            mimeType = if (mediaType == MediaType.VIDEO) "video/quicktime" else null,
            imageFormat = format.name,
            mediaSubtype = subtype.name,
            isAnimated = isAnimated,
            motionPhotoType = motionType.name,
            motionVideoUri = motionVideoUri,
            motionVideoDurationMs = durationMs.takeIf { motionType != MotionPhotoType.NONE } ?: 0L,
            year = 2024,
            month = 5,
            day = 1,
            takenAtMillis = takenAt,
            fileSizeBytes = 2_000_000L,
            widthPx = 1200,
            heightPx = 900,
            contentUri = "content://media/$key",
            caption = displayBase,
            bucketName = "Camera",
            isSample = false,
            mediaProbeVersion = com.example.data.MEDIA_PROBE_VERSION
        )
    }

    @Test
    fun resolveImageFormat_usesMimeAndExtensions() {
        assertEquals(ImageFormat.JPEG, resolveImageFormat("image/jpeg", "a.bin"))
        assertEquals(ImageFormat.PNG, resolveImageFormat(null, "a.PNG"))
        assertEquals(ImageFormat.GIF, resolveImageFormat("image/gif", null))
        assertEquals(ImageFormat.WEBP, resolveImageFormat(null, "a.webp"))
        assertEquals(ImageFormat.HEIC, resolveImageFormat("image/heif", "a.heic"))
        assertEquals(ImageFormat.AVIF, resolveImageFormat(null, "a.avif"))
        assertEquals(ImageFormat.RAW, resolveImageFormat(null, "a.dng"))
        assertEquals(ImageFormat.UNKNOWN, resolveImageFormat(null, "a.bin"))
    }

    @Test
    fun animatedWebp_detectionRequiresAnimChunk() {
        val animated = ByteArray(128)
        "ANIM".encodeToByteArray().copyInto(animated, destinationOffset = 40)
        assertTrue(isPotentiallyAnimatedImage(ImageFormat.WEBP, animated))
        assertFalse(isPotentiallyAnimatedImage(ImageFormat.WEBP, ByteArray(128)))
        assertTrue(isPotentiallyAnimatedImage(ImageFormat.GIF, null))
    }

    @Test
    fun classifyMediaSubtype_detectsDeterministicTypeBuckets() {
        assertEquals(
            MediaSubtype.SCREENSHOT,
            classifyMediaSubtype("Screenshots", "Screenshot_2024.png", 1080, 2400, false)
        )
        assertEquals(
            MediaSubtype.LONG_SCREENSHOT,
            classifyMediaSubtype("Screenshots", "Screenshot_long.png", 900, 5000, false)
        )
        assertEquals(
            MediaSubtype.SCREEN_RECORD,
            classifyMediaSubtype("screen_record", "record.mp4", 1080, 2400, true)
        )
        assertEquals(
            MediaSubtype.DOCUMENT,
            classifyMediaSubtype("Scanner", "invoice_scan.jpg", 1200, 900, false)
        )
        assertEquals(
            MediaSubtype.CHAT_SAVE,
            classifyMediaSubtype("WeiXin", "mmexport.jpg", 1200, 900, false)
        )
        assertEquals(
            MediaSubtype.CAMERA,
            classifyMediaSubtype("Camera", "IMG_0001.jpg", 1200, 900, false)
        )
        assertEquals(
            MediaSubtype.STANDARD,
            classifyMediaSubtype("Tuscany", "IMG_0002.jpg", 1200, 900, false)
        )
        assertEquals(
            MediaSubtype.DOCUMENT,
            classifyMediaSubtype("Camera", "scan_0003.jpg", 1200, 900, false)
        )
        assertEquals(
            MediaSubtype.DOCUMENT,
            classifyMediaSubtype("Scans", "IMG_0004.jpg", 1200, 900, false)
        )
        assertEquals(
            MediaSubtype.STANDARD,
            classifyMediaSubtype("Tuscans", "IMG_0005.jpg", 1200, 900, false)
        )
    }

    @Test
    fun xmpAndEmbeddedMotionScanner_detectsTrailingMp4Box() {
        val xmp = """
            <x:xmpmeta>
              <rdf:Description GCamera:MotionPhoto="1">
                <Container:Item Mime="video/mp4"/>
              </rdf:Description>
            </x:xmpmeta>
        """.trimIndent()
        assertTrue(xmpIndicatesMotionPhoto(xmp))
        assertTrue(xmpDeclaresVideoItem(xmp))

        val bytes = ByteArray(2_500)
        val boxStart = 1_800
        val declaredSize = bytes.size - boxStart
        bytes[boxStart] = (declaredSize ushr 24).toByte()
        bytes[boxStart + 1] = (declaredSize ushr 16).toByte()
        bytes[boxStart + 2] = (declaredSize ushr 8).toByte()
        bytes[boxStart + 3] = declaredSize.toByte()
        "ftyp".encodeToByteArray().copyInto(bytes, destinationOffset = boxStart + 4)
        assertEquals(boxStart.toLong(), scanEmbeddedVideoOffset(bytes))
        assertNull(scanEmbeddedVideoOffset(ByteArray(1_200)))
    }

    @Test
    fun livePhotoPairing_pairsSameBasenameStillAndShortVideo() {
        val image = photo("img_1", displayBase = "IMG_0001", format = ImageFormat.HEIC)
        val video = photo(
            "vid_1",
            mediaType = MediaType.VIDEO,
            displayBase = "IMG_0001",
            takenAt = image.takenAtMillis + 800L,
            durationMs = 2_700L
        )
        val result = pairLivePhotoItems(
            images = listOf(ScannedMediaItem(image, "IMG_0001.HEIC")),
            videos = listOf(ScannedMediaItem(video, "IMG_0001.MOV"))
        )

        assertEquals(setOf("vid_1"), result.consumedVideoKeys)
        val paired = result.images.single()
        assertEquals(MotionPhotoType.PAIRED, paired.motionPhotoKind)
        assertTrue(paired.isLivePhoto)
        assertEquals(video.contentUri, paired.motionVideoUri)
        assertEquals(listOf(image.contentUri, video.contentUri), paired.physicalMediaUris)
    }

    @Test
    fun livePhotoPairing_rejectsAmbiguousCandidatesAndMissingBuckets() {
        val image = photo("img_1", format = ImageFormat.HEIC)
        val video = photo("vid_1", mediaType = MediaType.VIDEO, durationMs = 2_000L)
        val second = video.copy(mediaStoreKey = "vid_2", contentUri = "content://media/vid_2")
        val still = ScannedMediaItem(image, "IMG_0001.HEIC")
        val motion = ScannedMediaItem(video, "IMG_0001.MOV")
        assertTrue(pairLivePhotoItems(listOf(still), listOf(
            motion, ScannedMediaItem(second, "IMG_0001.MOV")
        )).consumedVideoKeys.isEmpty())
        assertTrue(pairLivePhotoItems(listOf(
            still, ScannedMediaItem(image.copy(mediaStoreKey = "img_2"), "IMG_0001.JPG")
        ), listOf(motion)).consumedVideoKeys.isEmpty())
        assertTrue(pairLivePhotoItems(listOf(
            ScannedMediaItem(image.copy(bucketName = null), "IMG_0001.HEIC")
        ), listOf(motion)).consumedVideoKeys.isEmpty())
    }

    @Test
    fun livePhotoPairing_rejectsLongOrFarVideos() {
        val image = photo("img_1", displayBase = "IMG_0001", format = ImageFormat.HEIC)
        val longVideo = photo(
            "vid_long",
            mediaType = MediaType.VIDEO,
            displayBase = "IMG_0001",
            takenAt = image.takenAtMillis,
            durationMs = 9_000L
        )
        val farVideo = photo(
            "vid_far",
            mediaType = MediaType.VIDEO,
            displayBase = "IMG_0001",
            takenAt = image.takenAtMillis + 30_000L,
            durationMs = 2_000L
        )
        val result = pairLivePhotoItems(
            images = listOf(ScannedMediaItem(image, "IMG_0001.HEIC")),
            videos = listOf(
                ScannedMediaItem(longVideo, "IMG_0001.MOV"),
                ScannedMediaItem(farVideo, "IMG_0001.MOV")
            )
        )

        assertTrue(result.consumedVideoKeys.isEmpty())
        assertEquals(MotionPhotoType.NONE, result.images.single().motionPhotoKind)
    }

    @Test
    fun samsungFooterParser_detectsOneUiMotionPhotoWithoutFilenameHint() {
        fun putLe(bytes: ByteArray, offset: Int, value: Int) {
            bytes[offset] = value.toByte()
            bytes[offset + 1] = (value ushr 8).toByte()
            bytes[offset + 2] = (value ushr 16).toByte()
            bytes[offset + 3] = (value ushr 24).toByte()
        }

        val fileSize = 10_000_000L
        val tail = ByteArray(8_192)
        val tailAbsoluteStart = fileSize - tail.size
        val footerLength = 36
        val footerStart = fileSize - footerLength - 8
        val footerIndex = (footerStart - tailAbsoluteStart).toInt()
        val blockStart = 5_000_000L
        val dataBlockLength = 2_000_024L
        val versionBlockLength = 35L
        val offsetBack = (footerStart - blockStart).toInt()

        "SEFH".encodeToByteArray().copyInto(tail, destinationOffset = footerIndex)
        putLe(tail, footerIndex + 4, 107)
        putLe(tail, footerIndex + 8, 2)
        tail[footerIndex + 12] = 0x00
        tail[footerIndex + 13] = 0x00
        tail[footerIndex + 14] = 0x30
        tail[footerIndex + 15] = 0x0a
        putLe(tail, footerIndex + 16, offsetBack)
        putLe(tail, footerIndex + 20, dataBlockLength.toInt())
        tail[footerIndex + 24] = 0x00
        tail[footerIndex + 25] = 0x00
        tail[footerIndex + 26] = 0x31
        tail[footerIndex + 27] = 0x0a
        putLe(tail, footerIndex + 28, versionBlockLength.toInt())
        putLe(tail, footerIndex + 32, versionBlockLength.toInt())
        putLe(tail, tail.size - 8, footerLength)
        "SEFT".encodeToByteArray().copyInto(tail, destinationOffset = tail.size - 4)

        val info = scanSamsungFooterInfo(tail, fileSize)
        assertEquals(blockStart + 24L, info?.videoOffset)
        assertEquals(dataBlockLength - 24L, info?.videoLength)
    }

    @Test
    fun samsungMotionPhotoScanner_extractsProprietaryTrailer() {
        val tail = ByteArray(3_200)
        val marker = "MotionPhoto_Data".encodeToByteArray()
        marker.copyInto(tail, destinationOffset = 100)
        val videoStart = 100 + marker.size
        val sefStart = 3_000
        val videoLength = sefStart - videoStart
        val declaredSize = videoLength
        tail[videoStart] = (declaredSize ushr 24).toByte()
        tail[videoStart + 1] = (declaredSize ushr 16).toByte()
        tail[videoStart + 2] = (declaredSize ushr 8).toByte()
        tail[videoStart + 3] = declaredSize.toByte()
        "ftyp".encodeToByteArray().copyInto(tail, destinationOffset = videoStart + 4)
        "SEFH".encodeToByteArray().copyInto(tail, destinationOffset = sefStart)

        val fileSize = 10_000_000L
        val info = scanSamsungMotionPhotoInfo(tail, fileSize)
        assertEquals(fileSize - tail.size + videoStart, info?.videoOffset)
        assertEquals(videoLength.toLong(), info?.videoLength)
    }

    @Test
    fun samsungFooterParser_resolvesHeicMpv2Pointer() {
        fun putLe(bytes: ByteArray, offset: Int, value: Int) {
            bytes[offset] = value.toByte()
            bytes[offset + 1] = (value ushr 8).toByte()
            bytes[offset + 2] = (value ushr 16).toByte()
            bytes[offset + 3] = (value ushr 24).toByte()
        }
        fun putBe(bytes: ByteArray, offset: Int, value: Int) {
            bytes[offset] = (value ushr 24).toByte()
            bytes[offset + 1] = (value ushr 16).toByte()
            bytes[offset + 2] = (value ushr 8).toByte()
            bytes[offset + 3] = value.toByte()
        }

        val fileSize = 10_000_000L
        val tail = ByteArray(8_192)
        val tailAbsoluteStart = fileSize - tail.size
        val footerLength = 36
        val footerStart = fileSize - footerLength - 8
        val footerIndex = (footerStart - tailAbsoluteStart).toInt()
        val dataBlockLength = 36L
        val versionBlockLength = 28L
        val blockStart = footerStart - versionBlockLength - dataBlockLength
        val blockIndex = (blockStart - tailAbsoluteStart).toInt()
        val videoOffset = 5_000_008
        val videoLength = 100_000

        tail[blockIndex] = 0x00
        tail[blockIndex + 1] = 0x00
        tail[blockIndex + 2] = 0x30
        tail[blockIndex + 3] = 0x0a
        putLe(tail, blockIndex + 4, 16)
        "MotionPhoto_Data".encodeToByteArray().copyInto(tail, destinationOffset = blockIndex + 8)
        val pointerIndex = blockIndex + 24
        "mpv2".encodeToByteArray().copyInto(tail, destinationOffset = pointerIndex)
        putBe(tail, pointerIndex + 4, videoOffset)
        putBe(tail, pointerIndex + 8, videoLength)

        "SEFH".encodeToByteArray().copyInto(tail, destinationOffset = footerIndex)
        putLe(tail, footerIndex + 4, 107)
        putLe(tail, footerIndex + 8, 2)
        tail[footerIndex + 12] = 0x00
        tail[footerIndex + 13] = 0x00
        tail[footerIndex + 14] = 0x30
        tail[footerIndex + 15] = 0x0a
        putLe(tail, footerIndex + 16, 64)
        putLe(tail, footerIndex + 20, dataBlockLength.toInt())
        tail[footerIndex + 24] = 0x00
        tail[footerIndex + 25] = 0x00
        tail[footerIndex + 26] = 0x31
        tail[footerIndex + 27] = 0x0a
        putLe(tail, footerIndex + 28, versionBlockLength.toInt())
        putLe(tail, footerIndex + 32, versionBlockLength.toInt())
        putLe(tail, tail.size - 8, footerLength)
        "SEFT".encodeToByteArray().copyInto(tail, destinationOffset = tail.size - 4)

        val info = scanSamsungFooterInfo(tail, fileSize)
        assertEquals(videoOffset.toLong(), info?.videoOffset)
        assertEquals(videoLength.toLong(), info?.videoLength)
    }

    @Test
    fun samsungFooterParser_readsMpv2PointerOutsideTailWindow() {
        fun putLe(bytes: ByteArray, offset: Int, value: Int) {
            bytes[offset] = value.toByte()
            bytes[offset + 1] = (value ushr 8).toByte()
            bytes[offset + 2] = (value ushr 16).toByte()
            bytes[offset + 3] = (value ushr 24).toByte()
        }
        fun putBe(bytes: ByteArray, offset: Int, value: Int) {
            bytes[offset] = (value ushr 24).toByte()
            bytes[offset + 1] = (value ushr 16).toByte()
            bytes[offset + 2] = (value ushr 8).toByte()
            bytes[offset + 3] = value.toByte()
        }

        val fileSize = 100_000L
        val tail = ByteArray(8_192)
        val footerLength = 24
        val footerIndex = tail.size - footerLength - 8
        "SEFH".encodeToByteArray().copyInto(tail, destinationOffset = footerIndex)
        putLe(tail, footerIndex + 4, 107)
        putLe(tail, footerIndex + 8, 1)
        tail[footerIndex + 12] = 0x00
        tail[footerIndex + 13] = 0x00
        tail[footerIndex + 14] = 0x30
        tail[footerIndex + 15] = 0x0a
        putLe(tail, footerIndex + 16, 20_100)
        putLe(tail, footerIndex + 20, 36)
        putLe(tail, tail.size - 8, footerLength)
        "SEFT".encodeToByteArray().copyInto(tail, destinationOffset = tail.size - 4)

        val videoOffset = 50_000
        val videoLength = 20_000
        val info = scanSamsungFooterInfo(tail, fileSize) { offset, length ->
            assertEquals(79_892L, offset)
            assertEquals(12, length)
            ByteArray(12).also { pointer ->
                "mpv2".encodeToByteArray().copyInto(pointer)
                putBe(pointer, 4, videoOffset)
                putBe(pointer, 8, videoLength)
            }
        }

        assertEquals(videoOffset.toLong(), info?.videoOffset)
        assertEquals(videoLength.toLong(), info?.videoLength)
    }

    @Test
    fun xmpMicroVideo_isAcceptedAsMotionEvidence() {
        val xmp = "<rdf:Description GCamera:MicroVideo=\"1\" GCamera:MicroVideoVersion=\"1\"/>"
        assertTrue(xmpIndicatesMotionPhoto(xmp))
    }

    @Test
    fun descriptiveTags_matchLiveTypeAndResolutionFacts() {
        val live = photo(
            "live",
            format = ImageFormat.HEIC,
            motionType = MotionPhotoType.PAIRED,
            motionVideoUri = "content://media/vid_live"
        )
        val screenshot = photo("shot", format = ImageFormat.PNG, subtype = MediaSubtype.SCREENSHOT)
        val uhd = photo(
            "video",
            mediaType = MediaType.VIDEO,
            durationMs = 4_000L
        ).copy(widthPx = 3840, heightPx = 2160)

        assertTrue(DescriptiveTag.LIVE_PHOTO.matches(live))
        assertTrue(DescriptiveTag.SCREENSHOT.matches(screenshot))
        assertTrue(DescriptiveTag.UHD_VIDEO.matches(uhd))
        assertFalse(DescriptiveTag.UHD_VIDEO.matches(uhd.copy(heightPx = 1080)))
    }

    @Test
    fun compressionProtection_skipsLiveAnimatedAndSpecialFormats() {
        val jpeg = photo("jpeg", format = ImageFormat.JPEG)
        val gif = photo("gif", format = ImageFormat.GIF, isAnimated = true)
        val heic = photo("heic", format = ImageFormat.HEIC)
        val live = photo(
            "live",
            format = ImageFormat.JPEG,
            motionType = MotionPhotoType.PAIRED,
            motionVideoUri = "content://media/vid_live"
        )

        assertTrue(isSafelyCompressibleImage(jpeg))
        assertFalse(isSafelyCompressibleImage(gif))
        assertFalse(isSafelyCompressibleImage(heic))
        assertFalse(isSafelyCompressibleImage(live))
    }

    @Test
    fun compressionProtection_skipsUnprobedPhotos() {
        // Unprobed files may be undetected embedded-motion photos; in-place rewrites would
        // destroy the appended video, so they stay protected until the probe completes.
        val unprobed = photo("unprobed", format = ImageFormat.JPEG).copy(mediaProbeVersion = 0)
        assertFalse(isSafelyCompressibleImage(unprobed))
    }
}
