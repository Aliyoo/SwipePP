package com.example.data.subjectcluster

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Apache-2.0 MobileFaceNet pipeline exported by Qualcomm AI Hub.
 * RetinaFace detects five landmarks; a similarity warp aligns each face before embedding.
 */
class MobileFaceEmbedder(private val context: Context) {
    data class FaceEmbedding(
        val embedding: FloatArray,
        val score: Float,
        val bounds: RectF
    )

    internal data class Detection(
        val box: FloatArray,
        val landmarks: FloatArray,
        val score: Float
    )

    private val lock = Any()
    private var environment: OrtEnvironment? = null
    private var detector: OrtSession? = null
    private var recognizer: OrtSession? = null
    private var priors: FloatArray? = null

    fun embedFaces(source: Bitmap): List<FaceEmbedding> = synchronized(lock) {
        val detections = detect(source)
        detections.mapNotNull { detection ->
            val aligned = alignFace(source, detection.landmarks)
            val embedding = embedAlignedFace(aligned) ?: return@mapNotNull null
            FaceEmbedding(
                embedding = embedding,
                score = detection.score,
                bounds = RectF(detection.box[0], detection.box[1], detection.box[2], detection.box[3])
            )
        }
    }

    private fun detect(source: Bitmap): List<Detection> {
        val input = bitmapTensor(source, DETECTOR_SIZE, DETECTOR_SIZE)
        val env = getEnv()
        val outputs = input.use { tensor ->
            ensureDetector(env).run(mapOf(DETECTOR_INPUT to tensor)).use { result ->
                Triple(output3(result[0].value), output3(result[1].value), output3(result[2].value))
            }
        }
        return postprocess(outputs.first, outputs.second, outputs.third, source.width, source.height)
    }

    private fun embedAlignedFace(face: Bitmap): FloatArray? {
        val input = bitmapTensor(face, RECOGNIZER_SIZE, RECOGNIZER_SIZE)
        val env = getEnv()
        return input.use { first ->
            ensureRecognizer().run(mapOf(RECOGNIZER_INPUT_1 to first, RECOGNIZER_INPUT_2 to first)).use { result ->
                val rows = result[0].value as? Array<*> ?: return null
                val embedding = (rows[0] as? FloatArray)?.copyOf() ?: return null
                normalize(embedding)
                embedding
            }
        }
    }

    private fun bitmapTensor(bitmap: Bitmap, width: Int, height: Int): OnnxTensor {
        val scaled = if (bitmap.width == width && bitmap.height == height) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true)
        val argb = if (scaled.config == Bitmap.Config.ARGB_8888) scaled else scaled.copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(width * height)
        argb.getPixels(pixels, 0, width, 0, 0, width, height)
        val direct = ByteBuffer.allocateDirect(3 * width * height * 4).order(ByteOrder.nativeOrder())
        val out = direct.asFloatBuffer()
        val plane = width * height
        for (i in pixels.indices) {
            val pixel = pixels[i]
            out.put(i, (((pixel shr 16) and 0xFF) / 255f))
            out.put(plane + i, (((pixel shr 8) and 0xFF) / 255f))
            out.put(2 * plane + i, ((pixel and 0xFF) / 255f))
        }
        out.rewind()
        return OnnxTensor.createTensor(getEnv(), direct.asFloatBuffer(), longArrayOf(1, 3, width.toLong(), height.toLong()))
    }

    @Suppress("UNCHECKED_CAST")
    private fun output3(value: Any): Array<FloatArray> = (value as Array<Array<FloatArray>>)[0]

    internal fun postprocess(
        locations: Array<FloatArray>,
        classifications: Array<FloatArray>,
        landmarkRegressions: Array<FloatArray>,
        sourceWidth: Int,
        sourceHeight: Int
    ): List<Detection> {
        val prior = ensurePriors()
        val count = locations.size
        val scored = ArrayList<Pair<Int, Float>>(count)
        for (i in 0 until count) {
            val score = classifications[i][1]
            if (score >= PRE_NMS_CONFIDENCE) scored += i to score
        }
        scored.sortByDescending { it.second }
        val limit = min(scored.size, TOP_K)
        val boxes = Array(limit) { FloatArray(4) }
        val landmarks = Array(limit) { FloatArray(10) }
        val scores = FloatArray(limit)
        for (outIndex in 0 until limit) {
            val index = scored[outIndex].first
            scores[outIndex] = scored[outIndex].second
            val p = index * 4
            val cx = prior[p] + locations[index][0] * VAR_XY * prior[p + 2]
            val cy = prior[p + 1] + locations[index][1] * VAR_XY * prior[p + 3]
            val width = prior[p + 2] * exp(locations[index][2] * VAR_WH)
            val height = prior[p + 3] * exp(locations[index][3] * VAR_WH)
            boxes[outIndex][0] = (cx - width / 2f) * DETECTOR_SIZE
            boxes[outIndex][1] = (cy - height / 2f) * DETECTOR_SIZE
            boxes[outIndex][2] = (cx + width / 2f) * DETECTOR_SIZE
            boxes[outIndex][3] = (cy + height / 2f) * DETECTOR_SIZE
            for (point in 0 until 5) {
                landmarks[outIndex][point * 2] = (prior[p] + landmarkRegressions[index][point * 2] * VAR_XY * prior[p + 2]) * DETECTOR_SIZE
                landmarks[outIndex][point * 2 + 1] = (prior[p + 1] + landmarkRegressions[index][point * 2 + 1] * VAR_XY * prior[p + 3]) * DETECTOR_SIZE
            }
        }
        val kept = ArrayList<Int>()
        for (i in 0 until limit) {
            if (scores[i] < PRE_NMS_CONFIDENCE) break
            var overlaps = false
            for (existing in kept) {
                if (iou(boxes[i], boxes[existing]) > NMS_THRESHOLD) {
                    overlaps = true
                    break
                }
            }
            if (!overlaps) kept += i
            if (kept.size >= KEEP_TOP_K) break
        }
        val scaleX = sourceWidth / DETECTOR_SIZE.toFloat()
        val scaleY = sourceHeight / DETECTOR_SIZE.toFloat()
        return kept.mapNotNull { index ->
            val score = scores[index]
            if (score < SCORE_THRESHOLD) return@mapNotNull null
            val box = boxes[index]
            val scaledBox = floatArrayOf(box[0] * scaleX, box[1] * scaleY, box[2] * scaleX, box[3] * scaleY)
            val scaledLandmarks = FloatArray(10) { i -> landmarks[index][i] * if (i % 2 == 0) scaleX else scaleY }
            Detection(scaledBox, scaledLandmarks, score)
        }.sortedByDescending { it.score * max(0f, it.box[2] - it.box[0]) * max(0f, it.box[3] - it.box[1]) }
    }

    private fun alignFace(source: Bitmap, landmarks: FloatArray): Bitmap {
        val srcX = FloatArray(5); val srcY = FloatArray(5)
        for (i in 0 until 5) {
            srcX[i] = landmarks[i * 2]
            srcY[i] = landmarks[i * 2 + 1]
        }
        val meanSx = srcX.average().toFloat(); val meanSy = srcY.average().toFloat()
        val meanDx = REFERENCE_POINTS.map { it[0] }.average().toFloat()
        val meanDy = REFERENCE_POINTS.map { it[1] }.average().toFloat()
        var denominator = 0f; var aNumerator = 0f; var bNumerator = 0f
        for (i in 0 until 5) {
            val sx = srcX[i] - meanSx; val sy = srcY[i] - meanSy
            val dx = REFERENCE_POINTS[i][0] - meanDx; val dy = REFERENCE_POINTS[i][1] - meanDy
            denominator += sx * sx + sy * sy
            aNumerator += dx * sx + dy * sy
            bNumerator += dy * sx - dx * sy
        }
        val a = if (denominator > 0f) aNumerator / denominator else 1f
        val b = if (denominator > 0f) bNumerator / denominator else 0f
        val tx = meanDx - a * meanSx + b * meanSy
        val ty = meanDy - b * meanSx - a * meanSy
        val matrix = Matrix()
        matrix.setValues(floatArrayOf(a, -b, tx, b, a, ty, 0f, 0f, 1f))
        val output = Bitmap.createBitmap(RECOGNIZER_SIZE, RECOGNIZER_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return output
    }


    private fun normalize(value: FloatArray) {
        var norm = 0f
        for (item in value) norm += item * item
        norm = sqrt(norm)
        if (norm <= 0f) return
        for (i in value.indices) value[i] /= norm
    }

    private fun iou(first: FloatArray, second: FloatArray): Float {
        val left = max(first[0], second[0])
        val top = max(first[1], second[1])
        val right = min(first[2], second[2])
        val bottom = min(first[3], second[3])
        val intersection = max(0f, right - left) * max(0f, bottom - top)
        val firstArea = max(0f, first[2] - first[0]) * max(0f, first[3] - first[1])
        val secondArea = max(0f, second[2] - second[0]) * max(0f, second[3] - second[1])
        return intersection / max(1e-6f, firstArea + secondArea - intersection)
    }

    private fun ensurePriors(): FloatArray {
        priors?.let { return it }
        val values = ArrayList<Float>(16800 * 4)
        for (level in STEPS.indices) {
            val step = STEPS[level]
            val rows = ceil(DETECTOR_SIZE.toFloat() / step).toInt()
            val columns = ceil(DETECTOR_SIZE.toFloat() / step).toInt()
            for (row in 0 until rows) {
                for (column in 0 until columns) {
                    for (size in MIN_SIZES[level]) {
                        values += (column + 0.5f) * step / DETECTOR_SIZE
                        values += (row + 0.5f) * step / DETECTOR_SIZE
                        values += size.toFloat() / DETECTOR_SIZE
                        values += size.toFloat() / DETECTOR_SIZE
                    }
                }
            }
        }
        return FloatArray(values.size) { values[it] }.also { priors = it }
    }

    private fun getEnv(): OrtEnvironment {
        environment?.let { return it }
        return OrtEnvironment.getEnvironment().also { environment = it }
    }

    private fun ensureDetector(env: OrtEnvironment): OrtSession {
        detector?.let { return it }
        publishModelFiles()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        return options.use { env.createSession(modelFile(DETECTOR_ONNX).absolutePath, it) }.also { detector = it }
    }

    private fun ensureRecognizer(): OrtSession {
        recognizer?.let { return it }
        publishModelFiles()
        val actualEnv = getEnv()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        return options.use { actualEnv.createSession(modelFile(RECOGNIZER_ONNX).absolutePath, it) }.also { recognizer = it }
    }

    private fun modelDirectory() = java.io.File(context.noBackupFilesDir, "mobilefacenet").apply { mkdirs() }
    private fun modelFile(name: String) = java.io.File(modelDirectory(), name)

    private fun publishModelFiles() {
        for (asset in MODEL_ASSETS) {
            val out = modelFile(asset)
            val expected = context.assets.open("mobilefacenet/$asset").use { sha256(it) }
            if (out.isFile && runCatching { out.inputStream().use { sha256(it) }.contentEquals(expected) }.getOrDefault(false)) continue
            val tmp = java.io.File.createTempFile(asset, ".tmp", modelDirectory())
            try {
                context.assets.open("mobilefacenet/$asset").use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output, bufferSize = 256 * 1024) }
                }
                check(tmp.inputStream().use { sha256(it) }.contentEquals(expected)) { "MobileFaceNet asset checksum mismatch: $asset" }
                check(tmp.renameTo(out)) { "Unable to publish MobileFaceNet asset: $asset" }
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }
    }

    private fun sha256(input: java.io.InputStream): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(256 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
        return digest.digest()
    }

    fun close() {
        synchronized(lock) {
            runCatching { detector?.close() }
            runCatching { recognizer?.close() }
            detector = null
            recognizer = null
        }
    }

    companion object {
        const val EMBEDDING_DIM = 128
        private const val DETECTOR_SIZE = 640
        private const val RECOGNIZER_SIZE = 112
        private const val DETECTOR_INPUT = "image"
        private const val RECOGNIZER_INPUT_1 = "img1"
        private const val RECOGNIZER_INPUT_2 = "img2"
        private const val DETECTOR_ONNX = "face_detector.onnx"
        private const val RECOGNIZER_ONNX = "face_recognizer.onnx"
        private const val SCORE_THRESHOLD = 0.9f
        private const val PRE_NMS_CONFIDENCE = 0.02f
        private const val NMS_THRESHOLD = 0.4f
        private const val TOP_K = 5000
        private const val KEEP_TOP_K = 20
        private const val VAR_XY = 0.1f
        private const val VAR_WH = 0.2f
        private val STEPS = intArrayOf(8, 16, 32)
        private val MIN_SIZES = arrayOf(intArrayOf(16, 32), intArrayOf(64, 128), intArrayOf(256, 512))
        private val MODEL_ASSETS = listOf(DETECTOR_ONNX, "face_detector.data", RECOGNIZER_ONNX, "face_recognizer.data")
        private val REFERENCE_POINTS = arrayOf(
            floatArrayOf(44.1964f, 53.1309f),
            floatArrayOf(67.6879f, 53.0009f),
            floatArrayOf(56.0168f, 66.4911f),
            floatArrayOf(46.3662f, 80.2437f),
            floatArrayOf(65.8199f, 80.1361f)
        )
    }
}
