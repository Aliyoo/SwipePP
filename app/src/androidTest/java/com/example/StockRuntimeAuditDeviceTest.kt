package com.example

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.PhotoItemEntity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.FlipYearDatabase
import com.example.data.LocalMediaScanner
import com.example.data.MediaAccessLevel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Physical Android input without installing a Compose test frame clock or dispatcher. */
@RunWith(AndroidJUnit4::class)
class StockRuntimeAuditDeviceTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = inst.targetContext
    private val dao get() = FlipYearDatabase.getInstance(context).flipYearDao()
    private val dir get() = File(context.filesDir, "full-ui-audit").apply { mkdirs() }

    @Test fun physicalGalleryScopedCleanerAndResume() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val font = InstrumentationRegistry.getArguments().getString("expectedFontScale")!!.toFloat()
                assertEquals(font, activity.resources.configuration.fontScale, 0.01f)
            }
            tap(context.getString(R.string.action_load_demo_first))
            tap(context.getString(R.string.nav_gallery))
            tap(context.getString(R.string.timeline_filter_label))
            tap("2026年")
            tap("京都 · 祇园", prefix = true)
            tap("应用筛选", prefix = true)
            tap(context.getString(R.string.gallery_tools))
            tap(context.getString(R.string.gallery_cleanup_current), prefix = true)
            shot("91-stock-cleanup-confirm")
            tap(context.getString(R.string.gallery_cleanup_start_scope), prefix = true)
            val session = await("saved scoped session") { runBlocking { dao.getActiveCleanupSession() } }
            val cards = await("at least two queued cards") {
                runBlocking { dao.getCleanupSessionCards(session.sessionId) }.takeIf { it.count { p -> !p.processed } >= 2 }
            }
            val expected = runBlocking { dao.getPhotosForMonth(2026, 10) }
                .filter { it.isSample && it.locationName == "京都 · 祇园" }.map { it.id }.toSet()
            assertEquals(expected, session.customPhotoIds)
            val keep = listOf(context.getString(R.string.action_keep), context.getString(R.string.cleaner_keep_all))
            await("on-screen cleaner keep action") { cleanerKeep(keep) }
            shot("92-stock-cleaner")
            // A parent card and its action label can both expose "保留".
            // Tap the actual bottom action, not the center of the card's merged node.
            val hit = await("bottom keep action") { cleanerKeep(keep) }
            touch(hit.bounds)
            val left = await("one card persisted") {
                runBlocking { dao.getCleanupSessionCards(session.sessionId) }
                    .takeIf { it.count { c -> c.decisionRecorded } == 1 }?.filterNot { it.processed }?.map { it.cardKey }
            }
            assertEquals(cards.count { !it.processed } - 1, left.size)
            // Use UI's back control if exposed, otherwise hardware back.
            val back = find(context.getString(R.string.cd_back))
            if (back != null) touch(back.bounds) else shell("input keyevent KEYCODE_BACK")
            tap(context.getString(R.string.gallery_tools))
            shot("93-stock-gallery-resume")
            tap(context.getString(R.string.cleanup_resume_action), prefix = true)
            await("the resumed cleaner is displayed") { cleanerKeep(keep) }
            assertEquals(session.sessionId, runBlocking { dao.getActiveCleanupSession() }?.sessionId)
            assertEquals(left, runBlocking { dao.getCleanupSessionCards(session.sessionId) }.filterNot { it.processed }.map { it.cardKey })
            shot("94-stock-cleaner-resumed")
        }
    }

    @Test fun permissionPromptDenialAndDemoFallback() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tap(context.getString(R.string.action_grant_media))
            val deny = await("Android media permission dialog denial button") {
                nodes().firstOrNull { n -> n.resource?.endsWith("/permission_deny_button") == true }
            }
            shot("95-stock-media-permission")
            touch(deny.bounds)
            check(LocalMediaScanner(context).checkMediaAccess() == MediaAccessLevel.NONE)
            val primary = context.getString(R.string.action_load_demo_first)
            val standard = context.getString(R.string.action_load_demo)
            val fallback = await("demo fallback in app after denying access") {
                find(primary) ?: find(standard)
            }
            shot("96-stock-permission-denied")
            touch(fallback.bounds)
            await("bundled sample loads without media permissions") {
                runBlocking { dao.getSamplePhotoIds() }.takeIf { it.isNotEmpty() }
            }
            check(LocalMediaScanner(context).checkMediaAccess() == MediaAccessLevel.NONE)
        }
    }

    @Test fun physicalAnnualSampleVideoPlayback() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tap(context.getString(R.string.action_load_demo_first))
            // Seed a saved round with one actual demo video from that year. Random
            // queue ordering and neighbor animations must not select our tap target.
            val video = await("2026 bundled video") {
                runBlocking { dao.getPhotosByIds(dao.getSamplePhotoIds()) }
                    .firstOrNull { it.year == 2026 && it.isVideo }
            }
            verifyReviewVideo(video, "97-stock-review")
        }
    }

    @Test fun fullMediaPermissionAndPhysicalLocalVideoPlayback() {
        requireDisposableAuditAvd()
        val resolver = context.contentResolver
        val videoDate = java.time.Instant.parse("2026-10-21T12:00:00Z").toEpochMilli()
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "SwipePP-QA-${java.util.UUID.randomUUID()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/SwipePPAudit/")
            put(MediaStore.Video.Media.DATE_TAKEN, videoDate)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        try {
            inst.context.assets.open("ui_audit_motion.mp4").use { input ->
                requireNotNull(resolver.openOutputStream(uri)).use { input.copyTo(it) }
            }
            assertEquals(1, resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null))
            ActivityScenario.launch(MainActivity::class.java).use {
                tap(context.getString(R.string.action_grant_media))
                val allow = await("system dialog allows the full library") {
                    nodes().firstOrNull { n ->
                        n.resource?.substringAfterLast('/') in setOf("permission_allow_all_button", "permission_allow_button") ||
                            n.labels.any { it.equals("Allow all", ignoreCase = true) }
                    }
                }
                shot("104-stock-full-media-permission")
                touch(allow.bounds)
                await("app has full access") {
                    true.takeIf { LocalMediaScanner(context).checkMediaAccess() == MediaAccessLevel.FULL }
                }
                // Some MediaStore providers replace DATE_TAKEN when scanning MP4s without a creation tag.
                // Locate the exact disposable URI in the resulting index, independently of its indexed month.
                val video = await("real indexed MP4 with the exact test URI") {
                    runBlocking { dao.observeAllActivePhotos().first() }.firstOrNull { row ->
                        row.isVideo && !row.isSample &&
                            row.contentUri?.substringAfterLast('/') == uri.lastPathSegment
                    }
                }
                val metadata = android.media.MediaMetadataRetriever()
                try {
                    metadata.setDataSource(context, uri)
                    check(metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.let { it >= 10_000 } == true)
                } finally {
                    metadata.release()
                }
                println("AUDIT_LOCAL_VIDEO date=${video.year}-${video.month} indexedDurationMs=${video.durationMs}")
                verifyReviewVideo(video, "105-stock-local")
            }
        } finally {
            // Never remove any other file, even if the scanner imported extra test media.
            resolver.delete(uri, null, null)
        }
    }

    @Test fun embeddedMotionPhotoPlaysFromItsCard() {
        requireDisposableAuditAvd()
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val displayName = "SwipePP-QA-${java.util.UUID.randomUUID()}_motionphoto.jpg"
        val uri = requireNotNull(resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/SwipePPAudit/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }))
        try {
            val posterBytes = java.io.ByteArrayOutputStream().let { output ->
                val poster = Bitmap.createBitmap(240, 136, Bitmap.Config.ARGB_8888)
                try {
                    poster.eraseColor(android.graphics.Color.rgb(33, 92, 73))
                    check(poster.compress(Bitmap.CompressFormat.JPEG, 90, output))
                    output.toByteArray()
                } finally { poster.recycle() }
            }
            check(posterBytes[0] == 0xff.toByte() && posterBytes[1] == 0xd8.toByte())
            val video = inst.context.assets.open("ui_audit_motion.mp4").use { it.readBytes() }
            // Standards-shaped JPEG APP1 XMP segment + a real H.264 trailer.
            // A flat 240x136 test JPEG alone can be shorter than the detector's 1 KiB floor.
            val xmp = ("http://ns.adobe.com/xap/1.0/\u0000" +
                "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">" +
                "<rdf:Description xmlns:GCamera=\"http://ns.google.com/photos/1.0/camera/\" GCamera:MotionPhoto=\"1\"/>" +
                "</rdf:RDF></x:xmpmeta>" + " ".repeat(2300)).toByteArray()
            val app1Size = xmp.size + 2
            val videoOffset = posterBytes.size + xmp.size + 4
            requireNotNull(resolver.openOutputStream(uri)).use { output ->
                output.write(posterBytes, 0, 2)
                output.write(byteArrayOf(0xff.toByte(), 0xe1.toByte(), (app1Size shr 8).toByte(), app1Size.toByte()))
                output.write(xmp)
                output.write(posterBytes, 2, posterBytes.size - 2)
                output.write(video)
            }
            assertEquals(1, resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null))
            val detected = com.example.data.EmbeddedMotionPhotoDetector(context).detect(
                uri.toString(), "image/jpeg", displayName, videoOffset.toLong() + video.size
            )
            check(detected != null && detected.videoOffset == videoOffset.toLong() && detected.videoLength == video.size.toLong()) {
                "Invalid disposable motion fixture; expected offset=$videoOffset, length=${video.size}, detected=$detected"
            }
            println("AUDIT_MOTION_FIXTURE detected offset=$videoOffset length=${video.size}")
            ActivityScenario.launch(MainActivity::class.java).use {
                tap(context.getString(R.string.action_grant_media))
                val allow = await("system allows full library for motion fixture") {
                    nodes().firstOrNull { n ->
                        n.resource?.substringAfterLast('/') in setOf("permission_allow_all_button", "permission_allow_button") ||
                            n.labels.any { it.equals("Allow all", ignoreCase = true) }
                    }
                }
                touch(allow.bounds)
                val motion = await("embedded JPEG/MP4 probe publishes the exact motion photo", timeoutMs = 45_000L) {
                    runBlocking { dao.observeAllActivePhotos().first() }.firstOrNull { row ->
                        !row.isSample && row.isLivePhoto &&
                            row.motionPhotoKind == com.example.data.MotionPhotoType.EMBEDDED &&
                            row.contentUri?.substringAfterLast('/') == uri.lastPathSegment
                    }
                }
                verifyReviewVideo(motion, "119-stock-embedded-motion")
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }


    private fun requireDisposableAuditAvd() {
        org.junit.Assume.assumeTrue(
            "Only the isolated GitHub Actions audit emulator may run this case",
            InstrumentationRegistry.getArguments().getString("disposableAuditEmulator") == "true" &&
                (shellResult("getprop ro.kernel.qemu").trim() == "1" ||
                    shellResult("getprop ro.boot.qemu").trim() == "1")
        )
    }

    private fun verifyReviewVideo(video: PhotoItemEntity, prefix: String) {
        check(context.getSharedPreferences("memory_review_year_${video.year}", Context.MODE_PRIVATE)
            .edit().putString("mode", "random").putString("ids", video.id.toString())
            .putLong("current_id", video.id).putString("round_id", "ui-audit-single-video")
            .commit())
        tap(context.getString(R.string.action_browse_calendar))
        tap(context.getString(R.string.flipbook_start_memory_review))
        val play = context.getString(if (video.isLivePhoto) R.string.memory_review_play_motion_photo else R.string.cd_play_video)
        val pause = context.getString(if (video.isLivePhoto) R.string.memory_review_pause_motion_photo else R.string.video_pause)
        val card = await("enabled poster playback target for ${video.caption}") { videoTarget(play) }
        shot("$prefix-video-poster")
        checkNotNull(videoTarget(play))
        touch(card.bounds)
        await("video button switches to pause") { videoTarget(pause) }
        val first = await("video time advances") { playbackSeconds()?.takeIf { it > 0 } }
        touch(await("video pause target") { videoTarget(pause) }.bounds)
        await("paused video offers play") { videoTarget(play) }
        shot("$prefix-video-paused")
        val paused = await("paused time displayed") { playbackSeconds() }
        check(paused >= first) { "Playback returned to start before pause" }
        SystemClock.sleep(1_200)
        assertEquals(paused, playbackSeconds())
        touch(await("video resume target") { videoTarget(play) }.bounds)
        await("restarted playback advances beyond paused time") {
            playbackSeconds()?.takeIf { it > paused }
        }
        println("AUDIT_STOCK_VIDEO pause and resume changed actual elapsed time")
    }

    private fun playbackSeconds(): Int? {
        val time = Regex("""(\d{1,2}):(\d{2})\s*/\s*\d{1,2}:\d{2}""")
        return nodes().asSequence().flatMap { it.labels.asSequence() }.mapNotNull { text ->
            time.find(text)?.destructured?.let { (mins, secs) -> mins.toInt() * 60 + secs.toInt() }
        }.firstOrNull()
    }

    private fun cleanerKeep(labels: List<String>): Target? {
        val targets = nodes()
        return targets.firstOrNull { it.resource?.substringAfterLast('/') in
            setOf("arc_keep_button", "keep_all_burst_button") }
            ?: targets.filter { node -> node.bounds.centerY() > 1600 &&
                node.bounds.height() in 40..350 && node.bounds.centerX() < 410 &&
                node.labels.any { it in labels }
            }.maxByOrNull { it.bounds.width() }
    }

    private fun videoTarget(label: String) =
        nodes().filter { node ->
            node.bounds.height() > 800 && node.bounds.width() > 550 && node.labels.contains(label)
        }.minByOrNull { it.bounds.width().toLong() * it.bounds.height() }

    private data class Target(val labels: List<String>, val resource: String?, val bounds: Rect, val editable: Boolean)
    private fun nodes(): List<Target> {
        val result = mutableListOf<Target>()
        fun collect(current: AccessibilityNodeInfo) {
            for (i in 0 until current.childCount) current.getChild(i)?.let(::collect)
            if (current.isVisibleToUser && current.isEnabled) {
                val b = Rect().also(current::getBoundsInScreen)
                if (!b.isEmpty) result += Target((listOfNotNull(current.text?.toString(), current.contentDescription?.toString()) + current.actionList.mapNotNull { it.label?.toString() })
                    .map { it.replace(Regex("\\s+"), " ").trim() }, current.viewIdResourceName, b, current.isEditable)
            }
        }
        inst.uiAutomation.rootInActiveWindow?.let(::collect)
        return result
    }
    private fun find(label: String, prefix: Boolean = false) = nodes().firstOrNull { n ->
        n.labels.any { if (prefix) it.startsWith(label) else it == label }
    }
    private fun tap(label: String, prefix: Boolean = false) = touch(await(label) { find(label, prefix) }.bounds)
    private fun touch(rect: Rect) = shell("input tap ${rect.centerX()} ${rect.centerY()}")
    private fun shell(command: String) {
        shellResult(command)
        SystemClock.sleep(450)
    }
    private fun shellResult(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }
    private fun <T : Any> await(label: String, timeoutMs: Long = 20_000L, block: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            block()?.let { return it }
            SystemClock.sleep(200)
        }
        error("Not found: $label; visible=" + nodes().flatMap { it.labels }.take(28))
    }
    private fun shot(stem: String) {
        repeat(5) {
            val a = requireNotNull(inst.uiAutomation.takeScreenshot())
            SystemClock.sleep(300)
            val b = requireNotNull(inst.uiAutomation.takeScreenshot())
            try {
                check(b.width == 1080 && b.height == 2340)
                if (a.sameAs(b)) {
                    File(dir, "$stem.png").outputStream().use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    return
                }
            } finally { a.recycle(); b.recycle() }
            SystemClock.sleep(250)
        }
        error("No stable frame: $stem")
    }
}
