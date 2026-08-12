package com.hairay.autotower.ui

import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import com.hairay.autotower.logic.Evaluator
import com.hairay.autotower.model.BoardDef
import com.hairay.autotower.model.Rune
import kotlin.math.min
import kotlin.random.Random

/**
 * Renders the 6x5 rune board, handles manual drag-to-swap input, plays an auto-solved path
 * as an animation, and animates combo resolution with cascades + skyfall refill.
 */
class BoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        /** Called when a resolution (manual drop or auto-play) finishes. */
        fun onCombo(totalCombos: Int, stillBusy: Boolean)
        fun onBusyChanged(busy: Boolean)
    }

    var listener: Listener? = null

    private val cols = BoardDef.COLS
    private val rows = BoardDef.ROWS
    private val size = BoardDef.SIZE

    private var cells: IntArray = IntArray(size) { Random.nextInt(BoardDef.TYPE_COUNT) }

    private var cell: Float = 0f
    private var ox: Float = 0f
    private var oy: Float = 0f

    private var dragPos: Int = -1
    private var dragX: Float = 0f
    private var dragY: Float = 0f

    /** Records the cell sequence of the most recent MANUAL drag, plus the board as it was BEFORE
     *  the drag started (so the path and board are a matching pair for later replay). */
    private val manualPath = mutableListOf<Int>()
    private var manualStartCells: IntArray? = null
    var onManualPath: ((preDragBoard: IntArray, path: List<Int>) -> Unit)? = null
    fun lastManual(): Pair<IntArray, List<Int>>? =
        manualStartCells?.let { it to manualPath.toList() }

    private var inputEnabled: Boolean = true
    private var busy: Boolean = false

    // auto-play state
    private var autoPath: List<Int> = emptyList()

    // settle animation state
    private var flash: BooleanArray? = null
    private val handler = Handler(Looper.getMainLooper())

    private val runePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 255, 255, 255)
    }
    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(26, 0, 0, 0)
    }
    private val rect = RectF()

    fun setBoard(newCells: IntArray) {
        require(newCells.size == size)
        cells = newCells.copyOf()
        flash = null
        invalidate()
    }

    fun getCells(): IntArray = cells.copyOf()

    fun shuffle() {
        cancelAnims()
        for (i in cells.indices) cells[i] = Random.nextInt(BoardDef.TYPE_COUNT)
        dragPos = -1
        flash = null
        busy = false
        inputEnabled = true
        listener?.onBusyChanged(false)
        invalidate()
    }

    private fun cancelAnims() {
        handler.removeCallbacksAndMessages(null)
        animator?.cancel()
        animator = null
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val desiredH = (w * rows / cols.toFloat()).toInt()
        setMeasuredDimension(w, desiredH)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cell = min(w / cols.toFloat(), h / rows.toFloat())
        ox = (w - cell * cols) / 2f
        oy = (h - cell * rows) / 2f
        textPaint.textSize = cell * 0.42f
    }

    private fun indexAt(x: Float, y: Float): Int {
        val c = ((x - ox) / cell).toInt()
        val r = ((y - oy) / cell).toInt()
        if (r < 0 || r >= rows || c < 0 || c >= cols) return -1
        return r * cols + c
    }

    private fun centerX(i: Int): Float = ox + (i % cols + 0.5f) * cell
    private fun centerY(i: Int): Float = oy + (i / cols + 0.5f) * cell

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // board background
        rect.set(ox, oy, ox + cell * cols, oy + cell * rows)
        canvas.drawRoundRect(rect, cell * 0.08f, cell * 0.08f, bgPaint)

        // auto-play trace
        if (autoPath.isNotEmpty() && dragPos >= 0) {
            val visited = autoPath
            for (k in visited.indices) {
                val cx = centerX(visited[k]); val cy = centerY(visited[k])
                canvas.drawCircle(cx, cy, cell * 0.10f, pathPaint)
            }
        }

        val pad = cell * 0.06f
        val radius = cell * 0.18f
        for (i in 0 until size) {
            val cx = centerX(i); val cy = centerY(i)
            rect.set(cx - cell / 2 + pad, cy - cell / 2 + pad,
                cx + cell / 2 - pad, cy + cell / 2 - pad)
            // skip the dragged cell (drawn on top at finger)
            if (i == dragPos) {
                canvas.drawRoundRect(rect, radius, radius, holePaint)
                continue
            }
            val t = cells[i]
            if (t == BoardDef.EMPTY) continue
            runePaint.color = Rune.color(t)
            canvas.drawRoundRect(rect, radius, radius, runePaint)
            canvas.drawText(Rune.name(t), cx, cy - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
        }

        // flash overlay on matched cells
        flash?.let { m ->
            for (i in 0 until size) {
                if (m[i]) {
                    val cx = centerX(i); val cy = centerY(i)
                    rect.set(cx - cell / 2 + pad, cy - cell / 2 + pad,
                        cx + cell / 2 - pad, cy + cell / 2 - pad)
                    canvas.drawRoundRect(rect, radius, radius, flashPaint)
                }
            }
        }

        // dragged rune on top, following finger
        if (dragPos >= 0 && dragPos < size) {
            val t = cells[dragPos]
            if (t != BoardDef.EMPTY) {
                rect.set(dragX - cell / 2 + pad, dragY - cell / 2 + pad,
                    dragX + cell / 2 - pad, dragY + cell / 2 - pad)
                runePaint.color = Rune.color(t)
                canvas.drawRoundRect(rect, radius, radius, runePaint)
                canvas.drawText(Rune.name(t), dragX, dragY - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!inputEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val idx = indexAt(event.x, event.y)
                if (idx >= 0) {
                    dragPos = idx
                    dragX = event.x
                    dragY = event.y
                    manualStartCells = cells.copyOf() // board state BEFORE this drag
                    manualPath.clear()
                    manualPath.add(idx)
                    invalidate()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragPos >= 0) {
                    dragX = event.x
                    dragY = event.y
                    val target = indexAt(event.x, event.y)
                    if (target >= 0 && target != dragPos && isNeighbor(dragPos, target)) {
                        swap(dragPos, target)
                        dragPos = target
                        manualPath.add(target)
                    }
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragPos >= 0) {
                    dragPos = -1
                    invalidate()
                    val startCells = manualStartCells
                    if (startCells != null && manualPath.size >= 2) {
                        onManualPath?.invoke(startCells, manualPath.toList())
                    }
                    settle()
                    return true
                }
            }
        }
        return false
    }

    private fun isNeighbor(a: Int, b: Int): Boolean {
        val ra = a / cols; val ca = a % cols
        val rb = b / cols; val cb = b % cols
        val dr = kotlin.math.abs(ra - rb)
        val dc = kotlin.math.abs(ca - cb)
        return (dr <= 1 && dc <= 1) // includes diagonal
    }

    private fun swap(a: Int, b: Int) {
        val t = cells[a]; cells[a] = cells[b]; cells[b] = t
    }

    /** Begin animated cascade resolution of the current board (manual drop). */
    fun settle() {
        if (busy) return
        beginBusy()
        runCascade(0, null)
    }

    private fun beginBusy() {
        busy = true
        inputEnabled = false
        listener?.onBusyChanged(true)
    }

    private fun endBusy(total: Int, onDone: (() -> Unit)?) {
        flash = null
        busy = false
        inputEnabled = true
        listener?.onBusyChanged(false)
        listener?.onCombo(total, false)
        invalidate()
        onDone?.invoke()
    }

    private fun runCascade(total: Int, onDone: (() -> Unit)?) {
        val layer = Evaluator.matchLayer(cells)
        if (layer == null) {
            endBusy(total, onDone)
            return
        }
        flash = layer.matched
        invalidate()
        handler.postDelayed({
            Evaluator.clearMatched(cells, layer.matched)
            Evaluator.gravity(cells)
            refillTopRandom()
            flash = null
            invalidate()
            handler.postDelayed({ runCascade(total + layer.groups, onDone) }, 110)
        }, 170)
    }

    private fun refillTopRandom() {
        for (c in 0 until cols) {
            for (r in 0 until rows) {
                val i = r * cols + c
                if (cells[i] == BoardDef.EMPTY) cells[i] = Random.nextInt(BoardDef.TYPE_COUNT)
            }
        }
    }

    private var animator: ValueAnimator? = null

    /** Animate dragging a rune along [path], then auto-settle. Calls [onDone] at the very end. */
    fun playPath(path: List<Int>, onDone: () -> Unit) {
        cancelAnims()
        beginBusy()
        if (path.size < 2) {
            runCascade(0, onDone)
            return
        }
        autoPath = path
        dragPos = path.first()
        dragX = centerX(dragPos)
        dragY = centerY(dragPos)
        invalidate()
        animateSegment(path, 0, onDone)
    }

    private fun animateSegment(path: List<Int>, seg: Int, onDone: () -> Unit) {
        val from = path[seg]
        val to = path[seg + 1]
        // perform the swap now; the dragged rune content follows the finger
        swap(from, to)
        dragPos = to
        val sx = centerX(from); val sy = centerY(from)
        val ex = centerX(to); val ey = centerY(to)
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 85
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                dragX = sx + (ex - sx) * t
                dragY = sy + (ey - sy) * t
                invalidate()
            }
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                val next = seg + 1
                if (next + 1 < path.size) {
                    animateSegment(path, next, onDone)
                } else {
                    dragPos = -1
                    autoPath = emptyList()
                    invalidate()
                    runCascade(0, onDone)
                }
            }
        })
        animator = anim
        anim.start()
    }
}
