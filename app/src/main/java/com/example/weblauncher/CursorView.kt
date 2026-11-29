package com.example.weblauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** Kursor bulat yang digerakkan dengan tombol arah remote. */
class CursorView(context: Context) : View(context) {
    var cx = -1f
    var cy = -1f
    private val density = resources.displayMetrics.density
    val radius = 12f * density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDDFFFFFF.toInt() }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.5f * density
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (cx < 0) { cx = w / 2f; cy = h / 2f }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawCircle(cx, cy, radius, fill)
        canvas.drawCircle(cx, cy, radius, stroke)
    }
}
