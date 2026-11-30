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


/** Lingkaran singkat yang menunjukkan titik sentuhan (umpan balik saat menekan OK). */
class TapFlashView(context: Context) : View(context) {
    private var fx = 0f
    private var fy = 0f
    private var start = 0L
    private val density = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f * density; color = 0xFFFFFFFF.toInt()
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x662563EB }

    init { isClickable = false; isFocusable = false }

    fun flash(x: Float, y: Float) {
        fx = x; fy = y; start = android.os.SystemClock.uptimeMillis()
        bringToFront()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val t = android.os.SystemClock.uptimeMillis() - start
        if (start == 0L || t > 450) return
        val k = t / 450f
        val r = (14f + 26f * k) * density
        val a = ((1f - k) * 255).toInt()
        fill.alpha = (a * 0.4f).toInt(); ring.alpha = a
        canvas.drawCircle(fx, fy, r, fill)
        canvas.drawCircle(fx, fy, r, ring)
        postInvalidateOnAnimation()
    }
}
