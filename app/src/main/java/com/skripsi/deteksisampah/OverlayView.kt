package com.skripsi.deteksisampah

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class OverlayView(context: Context) : View(context) {
    private var items: List<Detection> = emptyList()
    private var ratio = 0.75f // lebar / tinggi frame kamera
    private val boxPaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 6f }
    private val textPaint = Paint().apply { textSize = 42f; isAntiAlias = true }

    fun show(list: List<Detection>, frameRatio: Float) {
        items = list
        ratio = frameRatio
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        var w = width.toFloat()
        var h = w / ratio
        if (h > height) { h = height.toFloat(); w = h * ratio }
        val x = (width - w) / 2
        val y = (height - h) / 2
        for (d in items) {
            val color = if (d.classId == 1) Color.GREEN else Color.YELLOW
            boxPaint.color = color
            textPaint.color = color
            val left = x + d.box.left * w
            val top = y + d.box.top * h
            canvas.drawRect(left, top, x + d.box.right * w, y + d.box.bottom * h, boxPaint)
            canvas.drawText("%s %.0f%%".format(d.label, d.score * 100), left, maxOf(top - 10, 40f), textPaint)
        }
    }
}
