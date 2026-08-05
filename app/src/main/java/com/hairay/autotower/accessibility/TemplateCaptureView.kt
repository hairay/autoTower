package com.hairay.autotower.accessibility

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.hairay.autotower.model.Rune

/**
 * Full-screen overlay that shows a previously captured board snapshot and lets the user tap runes
 * ON that snapshot to build the template database.
 *
 * Because the user taps our own rendered image (not through to the game), every touch is received
 * reliably — working around OEMs (e.g. MIUI) that pass subsequent touches through accessibility
 * overlays. Only one screenshot is needed (taken before this view is shown), so there are no
 * per-tap screenshot failures.
 */
class TemplateCaptureView(
    context: Context,
    private val board: Bitmap,
    private val onPick: (bitmapX: Float, bitmapY: Float) -> Unit,
    private val onNext: () -> Unit
) : View(context) {

    private var label = 0
    private var count = 0
    private var taps = 0
    private var error = false

    private val bannerPaint = Paint().apply { color = 0xEE000000.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 40f; setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF27AE60.toInt() }
    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 34f
    }
    private val btnRect = RectF()
    private var sx = 1f
    private var sy = 1f
    private var inited = false

    fun update(label: Int, count: Int) { this.label = label; this.count = count; error = false; invalidate() }
    fun showError() { error = true; invalidate() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        sx = board.width.toFloat() / w.toFloat()
        sy = board.height.toFloat() / h.toFloat()
        val bw = dp(150); val bh = dp(80)
        btnRect.set((w - bw - dp(16)).toFloat(), dp(16).toFloat(), (w - dp(16)).toFloat(), (dp(16) + bh).toFloat())
        inited = true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            taps++; invalidate()
            if (inited && btnRect.contains(e.x, e.y)) {
                onNext()
            } else {
                // map view coords -> captured bitmap coords
                onPick(e.x * sx, e.y * sy)
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        // draw the captured board snapshot filling the view
        canvas.drawBitmap(board, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)

        val bannerH = dp(112)
        bannerPaint.color = if (error) 0xEEB00020.toInt() else 0xEE000000.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), bannerH.toFloat(), bannerPaint)
        val status = if (error) " (✗ 取色失敗，再點一次)" else ""
        textPaint.textAlign = Paint.Align.LEFT
        val msg = "點【${Rune.NAMES[label]}】珠  已存 $count / 點擊 $taps$status"
        canvas.drawText(msg, dp(20).toFloat(), bannerH / 2f - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)

        canvas.drawRoundRect(btnRect, dp(14).toFloat(), dp(14).toFloat(), btnPaint)
        val txt = if (label >= Rune.NAMES.size - 1) "✓ 完成" else "✓ 下一色"
        canvas.drawText(
            txt, btnRect.centerX(),
            btnRect.centerY() - (btnTextPaint.descent() + btnTextPaint.ascent()) / 2f, btnTextPaint
        )
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
