package com.hairay.autotower.accessibility

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen accessibility overlay used for one-time calibration: the user drags a rectangle
 * that exactly covers the in-game 6x5 board; the resulting RectF (in real screen px) is saved
 * and reused for both pixel sampling and gesture coordinates.
 */
class CalibrationView(
    context: Context,
    private val onSelected: (RectF) -> Unit
) : View(context) {

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF3498DB.toInt()
        strokeWidth = 4f
    }
    private val fillPaint = Paint().apply { color = 0x33FFFFFF }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 42f
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }

    private var sx = -1f
    private var sy = -1f
    private var ex = -1f
    private var ey = -1f
    // raw (screen) coordinates, kept in sync so the stored rect matches the screenshot bitmap
    private var rsx = -1f
    private var rsy = -1f
    private var rex = -1f
    private var rey = -1f
    private var drawing = false

    init { setBackgroundColor(0x99000000.toInt()) }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sx = e.x; sy = e.y; ex = e.x; ey = e.y
                rsx = e.rawX; rsy = e.rawY; rex = e.rawX; rey = e.rawY
                drawing = true; invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                ex = e.x; ey = e.y; rex = e.rawX; rey = e.rawY; invalidate()
            }
            MotionEvent.ACTION_UP -> {
                drawing = false
                val l = min(rsx, rex); val t = min(rsy, rey)
                val r = max(rsx, rex); val b = max(rsy, rey)
                if (r - l > dp(40) && b - t > dp(30)) {
                    onSelected(RectF(l, t, r, b))
                }
                invalidate()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (ex >= 0) {
            val l = min(sx, ex); val t = min(sy, ey)
            val r = max(sx, ex); val b = max(sy, ey)
            canvas.drawRect(l, t, r, b, fillPaint)
            canvas.drawRect(l, t, r, b, boxPaint)
        }
        canvas.drawText("拖曳框選神魔之塔 5×6 盤面範圍", width / 2f, height / 2f, textPaint)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
