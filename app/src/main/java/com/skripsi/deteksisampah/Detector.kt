package com.skripsi.deteksisampah

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

data class Detection(val box: RectF, val label: String, val classId: Int, val score: Float)

// Input model: [1,3,512,512] float32, output: [1,6,5376] (cx, cy, w, h, skor kelas 0, skor kelas 1)
class Detector(context: Context) {
    private val size = 512
    private val labels = context.assets.open("labels.txt").bufferedReader().readLines().filter { it.isNotBlank() }
    private val interpreter: Interpreter
    private val input = ByteBuffer.allocateDirect(4 * 3 * size * size).order(ByteOrder.nativeOrder())
    private val output = Array(1) { Array(6) { FloatArray(5376) } }
    private val pixels = IntArray(size * size)
    private val values = FloatArray(3 * size * size)

    init {
        val fd = context.assets.openFd("best.tflite")
        val model = FileInputStream(fd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        interpreter = Interpreter(model, Interpreter.Options().apply { setNumThreads(4) })
    }

    /** Mengembalikan daftar deteksi (koordinat 0..1) dan waktu inferensi dalam ms. */
    fun detect(bitmap: Bitmap, threshold: Float = 0.4f): Pair<List<Detection>, Long> {
        val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)
        val n = size * size
        for (i in 0 until n) {
            val p = pixels[i]
            values[i] = ((p shr 16) and 255) / 255f
            values[n + i] = ((p shr 8) and 255) / 255f
            values[2 * n + i] = (p and 255) / 255f
        }
        input.rewind()
        input.asFloatBuffer().put(values)

        val start = System.nanoTime()
        interpreter.run(input, output)
        val ms = (System.nanoTime() - start) / 1_000_000

        val o = output[0]
        // Koordinat bisa berskala 0..1 atau piksel, tergantung versi ekspor
        val scale = if (o[2].maxOrNull()!! > 2f) size.toFloat() else 1f
        val found = ArrayList<Detection>()
        for (i in 0 until 5376) {
            val c = if (o[4][i] >= o[5][i]) 0 else 1
            val score = o[4 + c][i]
            if (score < threshold) continue
            val cx = o[0][i] / scale
            val cy = o[1][i] / scale
            val w = o[2][i] / scale
            val h = o[3][i] / scale
            found.add(Detection(RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), labels[c], c, score))
        }
        return Pair(nms(found), ms)
    }

    private fun nms(list: List<Detection>): List<Detection> {
        val keep = ArrayList<Detection>()
        for (d in list.sortedByDescending { it.score }) {
            if (keep.none { it.classId == d.classId && iou(it.box, d.box) > 0.45f }) keep.add(d)
        }
        return keep
    }

    private fun iou(a: RectF, b: RectF): Float {
        val w = maxOf(0f, minOf(a.right, b.right) - maxOf(a.left, b.left))
        val h = maxOf(0f, minOf(a.bottom, b.bottom) - maxOf(a.top, b.top))
        val inter = w * h
        return inter / (a.width() * a.height() + b.width() * b.height() - inter + 1e-6f)
    }
}
