package com.hairay.autotower.accessibility

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen accessibility overlay used for board calibration:
 * Shows the existing calibrated rectangle if present, allowing the user to:
 * 1. Drag inside the box to move its position.
 * 2. Drag 4 corner handles or 4 edge handles to resize the box.
 * 3. Drag anywhere outside (or click Redraw) to draw a new rectangle.
 * 4. Shows a 5x6 grid overlay inside the box for easy alignment verification.
 * 5. Provides explicit "Save / Confirm", "Redraw", and "Cancel" buttons.
 */
class CalibrationView(
    context: Context,
    initialRect: RectF? = null,
    private val onSelected: (RectF) -> Unit,
    private val onCancel: () -> Unit = {}
) : View(context) {

    private var currentRect: RectF? = initialRect?.let { RectF(it) }

    // Paints
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF00E5FF.toInt() // Vibrant cyan
        strokeWidth = 5f
    }
    private val fillPaint = Paint().apply { color = 0x2200E5FF.toInt() }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x80FFFFFF.toInt()
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
    }

    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val handleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF00E5FF.toInt()
        strokeWidth = 4f
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = dp(16).toFloat()
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }

    private val buttonTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = dp(16).toFloat()
        isFakeBoldText = true
    }

    private val btnConfirmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF27AE60.toInt() // Green
    }
    private val btnRedrawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE67E22.toInt() // Orange
    }
    private val btnCancelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF7F8C8D.toInt() // Gray
    }

    private enum class TouchMode {
        NONE, DRAW, MOVE,
        RESIZE_TL, RESIZE_TR, RESIZE_BL, RESIZE_BR,
        RESIZE_L, RESIZE_T, RESIZE_R, RESIZE_B
    }

    private var touchMode = TouchMode.NONE
    private var downRawX = 0f
    private var downRawY = 0f
    private var initRect = RectF()

    private val viewLocation = IntArray(2)

    // Button Rects (in view space)
    private val btnConfirmRect = RectF()
    private val btnRedrawRect = RectF()
    private val btnCancelRect = RectF()

    init {
        setBackgroundColor(0x99000000.toInt())
    }

    private fun getWindowOffset(): Pair<Float, Float> {
        getLocationOnScreen(viewLocation)
        return Pair(viewLocation[0].toFloat(), viewLocation[1].toFloat())
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateButtonRects()
    }

    private fun updateButtonRects() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        val btnH = dp(46).toFloat()
        val bottomMargin = dp(36).toFloat()
        val btnTop = h - bottomMargin - btnH
        val btnBottom = h - bottomMargin

        val gap = dp(12).toFloat()
        val sideMargin = dp(16).toFloat()
        val totalWidth = w - sideMargin * 2 - gap * 2
        val btnW = totalWidth / 3f

        btnCancelRect.set(sideMargin, btnTop, sideMargin + btnW, btnBottom)
        btnRedrawRect.set(btnCancelRect.right + gap, btnTop, btnCancelRect.right + gap + btnW, btnBottom)
        btnConfirmRect.set(btnRedrawRect.right + gap, btnTop, btnRedrawRect.right + gap + btnW, btnBottom)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val rx = e.rawX
        val ry = e.rawY
        val vx = e.x
        val vy = e.y

        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = rx
                downRawY = ry

                // Check button clicks first
                if (btnConfirmRect.contains(vx, vy)) {
                    val r = currentRect
                    if (r != null && r.width() > dp(40) && r.height() > dp(30)) {
                        onSelected(RectF(r))
                    }
                    return true
                }
                if (btnRedrawRect.contains(vx, vy)) {
                    currentRect = null
                    touchMode = TouchMode.NONE
                    invalidate()
                    return true
                }
                if (btnCancelRect.contains(vx, vy)) {
                    onCancel()
                    return true
                }

                val rect = currentRect
                if (rect != null && rect.width() > dp(20) && rect.height() > dp(20)) {
                    initRect.set(rect)
                    val mode = hitTest(rx, ry, rect)
                    touchMode = mode
                } else {
                    touchMode = TouchMode.DRAW
                    downRawX = rx
                    downRawY = ry
                    currentRect = RectF(rx, ry, rx, ry)
                }
                invalidate()
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = rx - downRawX
                val dy = ry - downRawY
                val minW = dp(40).toFloat()
                val minH = dp(30).toFloat()

                val r = currentRect ?: return true

                when (touchMode) {
                    TouchMode.MOVE -> {
                        r.left = initRect.left + dx
                        r.top = initRect.top + dy
                        r.right = initRect.right + dx
                        r.bottom = initRect.bottom + dy
                    }
                    TouchMode.RESIZE_TL -> {
                        r.left = min(rx, initRect.right - minW)
                        r.top = min(ry, initRect.bottom - minH)
                    }
                    TouchMode.RESIZE_TR -> {
                        r.right = max(rx, initRect.left + minW)
                        r.top = min(ry, initRect.bottom - minH)
                    }
                    TouchMode.RESIZE_BL -> {
                        r.left = min(rx, initRect.right - minW)
                        r.bottom = max(ry, initRect.top + minH)
                    }
                    TouchMode.RESIZE_BR -> {
                        r.right = max(rx, initRect.left + minW)
                        r.bottom = max(ry, initRect.top + minH)
                    }
                    TouchMode.RESIZE_L -> {
                        r.left = min(rx, initRect.right - minW)
                    }
                    TouchMode.RESIZE_T -> {
                        r.top = min(ry, initRect.bottom - minH)
                    }
                    TouchMode.RESIZE_R -> {
                        r.right = max(rx, initRect.left + minW)
                    }
                    TouchMode.RESIZE_B -> {
                        r.bottom = max(ry, initRect.top + minH)
                    }
                    TouchMode.DRAW -> {
                        r.left = min(downRawX, rx)
                        r.top = min(downRawY, ry)
                        r.right = max(downRawX, rx)
                        r.bottom = max(downRawY, ry)
                    }
                    TouchMode.NONE -> {}
                }
                invalidate()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val r = currentRect
                if (r != null) {
                    val l = min(r.left, r.right)
                    val t = min(r.top, r.bottom)
                    val right = max(r.left, r.right)
                    val b = max(r.top, r.bottom)
                    if (right - l < dp(40) || b - t < dp(30)) {
                        if (touchMode == TouchMode.DRAW) {
                            currentRect = if (initRect.width() > 0) RectF(initRect) else null
                        }
                    } else {
                        r.set(l, t, right, b)
                    }
                }
                touchMode = TouchMode.NONE
                invalidate()
            }
        }
        return true
    }

    private fun hitTest(rx: Float, ry: Float, r: RectF): TouchMode {
        val radius = dp(28).toFloat()

        // Corner handles
        if (hypot((rx - r.left).toDouble(), (ry - r.top).toDouble()) <= radius) return TouchMode.RESIZE_TL
        if (hypot((rx - r.right).toDouble(), (ry - r.top).toDouble()) <= radius) return TouchMode.RESIZE_TR
        if (hypot((rx - r.left).toDouble(), (ry - r.bottom).toDouble()) <= radius) return TouchMode.RESIZE_BL
        if (hypot((rx - r.right).toDouble(), (ry - r.bottom).toDouble()) <= radius) return TouchMode.RESIZE_BR

        val cx = r.centerX()
        val cy = r.centerY()

        // Edge handles
        if (hypot((rx - r.left).toDouble(), (ry - cy).toDouble()) <= radius) return TouchMode.RESIZE_L
        if (hypot((rx - cx).toDouble(), (ry - r.top).toDouble()) <= radius) return TouchMode.RESIZE_T
        if (hypot((rx - r.right).toDouble(), (ry - cy).toDouble()) <= radius) return TouchMode.RESIZE_R
        if (hypot((rx - cx).toDouble(), (ry - r.bottom).toDouble()) <= radius) return TouchMode.RESIZE_B

        // Inside box -> MOVE
        if (r.contains(rx, ry)) return TouchMode.MOVE

        // Outside box -> DRAW
        return TouchMode.DRAW
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val (offX, offY) = getWindowOffset()

        // Convert currentRect (in screen raw px) to view coordinates for drawing
        val r = currentRect
        val viewRect = if (r != null) {
            RectF(r.left - offX, r.top - offY, r.right - offX, r.bottom - offY)
        } else null

        // 1. Draw instructions text
        val textY = dp(60).toFloat()
        if (viewRect == null) {
            canvas.drawText("在螢幕上記拖曳框選神魔之塔 5×6 盤面範圍", width / 2f, textY, textPaint)
        } else {
            canvas.drawText("拖曳內部可平移｜拖曳控制點可調整大小", width / 2f, textY, textPaint)
            val dimText = "${viewRect.width().toInt()} × ${viewRect.height().toInt()} px (5×6 盤面)"
            canvas.drawText(dimText, width / 2f, textY + dp(28), textPaint)
        }

        // 2. Draw box, grid lines, and handles
        if (viewRect != null && viewRect.width() > 0 && viewRect.height() > 0) {
            // Fill & border
            canvas.drawRect(viewRect, fillPaint)
            canvas.drawRect(viewRect, boxPaint)

            // Draw 5x6 grid lines (4 horizontal lines, 5 vertical lines)
            val cellW = viewRect.width() / 6f
            val cellH = viewRect.height() / 5f
            for (col in 1..5) {
                val x = viewRect.left + col * cellW
                canvas.drawLine(x, viewRect.top, x, viewRect.bottom, gridPaint)
            }
            for (row in 1..4) {
                val y = viewRect.top + row * cellH
                canvas.drawLine(viewRect.left, y, viewRect.right, y, gridPaint)
            }

            // Draw handles (4 corners + 4 edge centers)
            val handleR = dp(7).toFloat()
            fun drawHandle(hx: Float, hy: Float) {
                canvas.drawCircle(hx, hy, handleR, handleFillPaint)
                canvas.drawCircle(hx, hy, handleR, handleStrokePaint)
            }

            val cx = viewRect.centerX()
            val cy = viewRect.centerY()

            drawHandle(viewRect.left, viewRect.top)
            drawHandle(viewRect.right, viewRect.top)
            drawHandle(viewRect.left, viewRect.bottom)
            drawHandle(viewRect.right, viewRect.bottom)

            drawHandle(viewRect.left, cy)
            drawHandle(viewRect.right, cy)
            drawHandle(cx, viewRect.top)
            drawHandle(cx, viewRect.bottom)
        }

        // 3. Draw buttons at the bottom
        updateButtonRects()

        val cornerR = dp(10).toFloat()

        // Cancel Button
        canvas.drawRoundRect(btnCancelRect, cornerR, cornerR, btnCancelPaint)
        drawButtonText(canvas, "✕ 取消", btnCancelRect)

        // Redraw Button
        canvas.drawRoundRect(btnRedrawRect, cornerR, cornerR, btnRedrawPaint)
        drawButtonText(canvas, "🔄 重拉", btnRedrawRect)

        // Confirm Button
        val validRect = viewRect != null && viewRect.width() > dp(40) && viewRect.height() > dp(30)
        btnConfirmPaint.alpha = if (validRect) 255 else 100
        canvas.drawRoundRect(btnConfirmRect, cornerR, cornerR, btnConfirmPaint)
        drawButtonText(canvas, "✓ 確定儲存", btnConfirmRect)
    }

    private fun drawButtonText(canvas: Canvas, text: String, rect: RectF) {
        val fontMetrics = buttonTextPaint.fontMetrics
        val baseLine = rect.centerY() - (fontMetrics.bottom + fontMetrics.top) / 2f
        canvas.drawText(text, rect.centerX(), baseLine, buttonTextPaint)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
