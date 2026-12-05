package com.skripsi.deteksisampah

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var info: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private var detector: Detector? = null
    private var lastTime = 0L

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startCamera() else info.text = "Izin kamera ditolak. Aktifkan lewat Pengaturan."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
        overlay = OverlayView(this)
        info = TextView(this).apply {
            setTextColor(Color.WHITE); setBackgroundColor(0x99000000.toInt())
            textSize = 16f; setPadding(32, 32, 32, 32); text = "Memuat..."
        }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(preview)
        root.addView(overlay)
        root.addView(info, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)

        try {
            detector = Detector(this)
        } catch (e: Exception) {
            info.text = "Gagal memuat model: ${e.message}"
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            startCamera() else permission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val view = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).build()
            view.setSurfaceProvider(preview.surfaceProvider)
            val analysis = ImageAnalysis.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { analyze(it) }
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, view, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(image: ImageProxy) {
        try {
            val matrix = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
            val raw = image.toBitmap()
            val frame = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            val (result, ms) = detector!!.detect(frame)
            val now = System.currentTimeMillis()
            val fps = if (lastTime == 0L) 0f else 1000f / (now - lastTime)
            lastTime = now
            runOnUiThread {
                overlay.show(result, frame.width.toFloat() / frame.height)
                info.text = "Inferensi: $ms ms | FPS: %.1f | Objek: ${result.size}".format(fps)
            }
        } catch (e: Exception) {
            runOnUiThread { info.text = "Error: ${e.message}" }
        } finally {
            image.close()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }
}
