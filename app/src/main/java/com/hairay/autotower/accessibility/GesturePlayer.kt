package com.hairay.autotower.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import com.hairay.autotower.model.BoardDef

/**
 * Replays a solved drag path on the live screen using AccessibilityService.dispatchGesture.
 * The whole path is dispatched as a single continuous stroke with interpolated points so the
 * game registers a continuous finger drag across each cell centre.
 */
object GesturePlayer {

    private val cols = BoardDef.COLS
    private val rows = BoardDef.ROWS
    private const val INTERP = 3      // intermediate points between two cell centres
    private const val MS_PER_POINT = 40L

    fun play(
        service: AccessibilityService,
        path: List<Int>,
        rect: RectF,
        onDone: (completed: Boolean) -> Unit
    ) {
        if (path.isEmpty()) {
            onDone(true)
            return
        }
        val cw = rect.width() / cols
        val ch = rect.height() / rows
        fun center(i: Int): PointF {
            val c = i % cols
            val r = i / cols
            return PointF(
                rect.left + (c + 0.5f) * cw,
                rect.top + (r + 0.5f) * ch
            )
        }

        val points = ArrayList<PointF>(path.size * (INTERP + 1))
        for (k in path.indices) {
            val p = center(path[k])
            if (k > 0 && points.isNotEmpty()) {
                val prev = points.last()
                for (s in 1..INTERP) {
                    val f = s / (INTERP + 1f)
                    points.add(PointF(prev.x + (p.x - prev.x) * f, prev.y + (p.y - prev.y) * f))
                }
            }
            points.add(p)
        }

        val totalMs = (points.size * MS_PER_POINT).coerceIn(150L, 4000L)
        val gesturePath = Path()
        gesturePath.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) gesturePath.lineTo(points[i].x, points[i].y)
        val stroke = GestureDescription.StrokeDescription(gesturePath, 0L, totalMs, false)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val handler = Handler(Looper.getMainLooper())
        service.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gesture: GestureDescription?) = onDone(true)
            override fun onCancelled(gesture: GestureDescription?) = onDone(false)
        }, handler)
    }
}
