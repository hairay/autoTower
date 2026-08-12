package com.hairay.autotower.accessibility

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.hairay.autotower.model.BoardDef
import com.hairay.autotower.model.Rune

/**
 * Recognition report shown ON TOP of the captured board snapshot. Each cell gets a small badge with
 * the detected rune name, so the user can compare each badge against the actual rune underneath.
 * The badges are deliberately small so the runes stay visible.
 */
class RecognizeResultView(
    context: Context,
    private val board: Bitmap,
    private val cells: IntArray,
    private val rect: RectF,
    private val onPractice: () -> Unit,
    private val onDismiss: () -> Unit
) : View(context) {

    private val cols = BoardDef.COLS
    private val rows = BoardDef.ROWS

    private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC111519.toInt() }
    private val badgeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val bannerPaint = Paint().apply { color = 0xEE000000.toInt() }
    private val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 34f; setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF27AE60.toInt() }
    private val practicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3498DB.toInt() }
    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 34f
    }
    private val btnRect = RectF()
    private val practiceRect = RectF()
    private var sx = 1f
    private var sy = 1f
    private var inited = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        sx = w.toFloat() / board.width.toFloat()
        sy = h.toFloat() / board.height.toFloat()
        val margin = dp(16); val gap = dp(16); val bh = dp(80)
        val bw = (w - margin * 2 - gap) / 2
        val right = w - margin
        val top = h - bh - dp(24)
        val bottom = h - dp(24)
        btnRect.set((right - bw).toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
        practiceRect.set((right - bw * 2 - gap).toFloat(), top.toFloat(),
            (right - bw - gap).toFloat(), bottom.toFloat())
        inited = true
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && inited) {
            when {
                btnRect.contains(e.x, e.y) -> onDismiss()
                practiceRect.contains(e.x, e.y) -> onPractice()
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        // the actual board snapshot, so runes stay visible for comparison
        canvas.drawBitmap(board, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null)

        val cw = rect.width() / cols
        val ch = rect.height() / rows
        val counts = IntArray(Rune.NAMES.size)
        val radius = (Math.min(cw, ch) * 0.20f) * Math.min(sx, sy) // badge radius in view px

        cellText.textSize = radius * 1.5f

        for (i in cells.indices) {
            val r = i / cols
            val c = i % cols
            val vx = (rect.left + (c + 0.5f) * cw) * sx
            val vy = (rect.top + (r + 0.5f) * ch) * sy
            val type = cells[i]
            counts[type]++

            // small badge at the cell centre: dark disc + coloured ring + rune name
            badgeRing.color = Rune.color(type)
            canvas.drawCircle(vx, vy, radius, badgeBg)
            canvas.drawCircle(vx, vy, radius, badgeRing)
            cellText.color = Color.WHITE
            canvas.drawText(
                Rune.NAMES[type], vx, vy - (cellText.descent() + cellText.ascent()) / 2f, cellText
            )
        }

        // header banner (distribution)
        val bannerH = dp(104)
        canvas.drawRect(0f, 0f, width.toFloat(), bannerH.toFloat(), bannerPaint)
        headerText.textAlign = Paint.Align.LEFT
        val dist = counts.indices.joinToString("  ") { "${Rune.NAMES[it]}:${counts[it]}" }
        val warn = if (counts.count { it > 0 } < 5) "   ⚠少於5色" else ""
        canvas.drawText("辨識分佈：$dist$warn", dp(20).toFloat(),
            bannerH / 2f - (headerText.descent() + headerText.ascent()) / 2f, headerText)

        if (inited) {
            canvas.drawRoundRect(practiceRect, dp(14).toFloat(), dp(14).toFloat(), practicePaint)
            canvas.drawText("→ 模擬器練習", practiceRect.centerX(),
                practiceRect.centerY() - (btnTextPaint.descent() + btnTextPaint.ascent()) / 2f, btnTextPaint)
            canvas.drawRoundRect(btnRect, dp(14).toFloat(), dp(14).toFloat(), btnPaint)
            canvas.drawText("✓ 關閉", btnRect.centerX(),
                btnRect.centerY() - (btnTextPaint.descent() + btnTextPaint.ascent()) / 2f, btnTextPaint)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
