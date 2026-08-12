package com.hairay.autotower.accessibility

import android.graphics.Bitmap
import android.graphics.RectF
import com.hairay.autotower.model.BoardDef
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Classifies rune colours on a captured board.
 *
 * Colour identification uses reference colours that are **calibrated from the real board**
 * (see [calibrate]) rather than hard-coded values, so it adapts to the game's actual palette,
 * gradients and the device's screen. Sampling is done on a ring around each cell centre to
 * avoid the rune glyph drawn in the middle.
 */
object RuneClassifier {

    private val cols = BoardDef.COLS
    private val rows = BoardDef.ROWS

    /** Target hue (degrees) per rune type, used to label clusters. */
    private val TYPE_HUE = intArrayOf(225, 0, 120, 45, 285, 340) // water, fire, wood, light, dark, heart

    private const val HEX = 0xFF

    private fun pack(r: Int, g: Int, b: Int): Int = (r shl 16) or (g shl 8) or b
    private fun R(c: Int) = (c shr 16) and HEX
    private fun G(c: Int) = (c shr 8) and HEX
    private fun B(c: Int) = c and HEX

    /** Classify each cell by nearest calibrated reference colour. Returns index = row*COLS+col. */
    fun classify(bitmap: Bitmap, rect: RectF, refs: IntArray): IntArray {
        val out = IntArray(cols * rows)
        for (i in out.indices) {
            val color = sampleCell(bitmap, rect, i)
            out[i] = nearestRef(color, refs)
        }
        return out
    }

    // ---------------- Template-based classification ----------------
    private const val THUMB = TemplateStore.THUMB

    /** Map a screen point to the cell index it falls into. */
    fun cellIndex(rect: RectF, x: Float, y: Float): Int {
        val cw = rect.width() / cols
        val ch = rect.height() / rows
        val c = ((x - rect.left) / cw).toInt().coerceIn(0, cols - 1)
        val r = ((y - rect.top) / ch).toInt().coerceIn(0, rows - 1)
        return r * cols + c
    }

    /** Crop a square thumbnail around cell [index]'s centre, resized to THUMB x THUMB. */
    fun cropCellThumbnail(bitmap: Bitmap, rect: RectF, index: Int): Bitmap {
        val r = index / cols
        val c = index % cols
        val cw = rect.width() / cols
        val ch = rect.height() / rows
        val cx = (rect.left + (c + 0.5f) * cw).toInt()
        val cy = (rect.top + (r + 0.5f) * ch).toInt()
        val half = (min(cw, ch) * 0.35f).toInt().coerceAtLeast(4)
        val x0 = clamp(cx - half, 0, bitmap.width - 1)
        val y0 = clamp(cy - half, 0, bitmap.height - 1)
        val x1 = clamp(cx + half, 1, bitmap.width)
        val y1 = clamp(cy + half, 1, bitmap.height)
        val region = Bitmap.createBitmap(bitmap, x0, y0, x1 - x0, y1 - y0)
        return Bitmap.createScaledBitmap(region, THUMB, THUMB, true)
    }

    /** Assign each cell the label of the best-matching template using DUAL comparison:
     *  hue (colour) + glyph-shape (the rune symbol). Hue separates most types; the glyph mask
     *  separates same-hue pairs like heart(心)/dark(暗) whose symbols differ. Final score is
     *  0.5*hueDistance + 0.5*shapeMismatch, both normalised to [0,1]. */
    fun classifyByTemplate(bitmap: Bitmap, rect: RectF, templates: List<TemplateStore.Template>): IntArray {
        val out = IntArray(cols * rows)
        if (templates.isEmpty()) return out
        val tHues = IntArray(templates.size) { hue(meanColor(templates[it].bmp)) }
        val tMasks = Array(templates.size) { glyphMask(templates[it].bmp) }
        for (i in out.indices) {
            val cell = cropCellThumbnail(bitmap, rect, i)
            val cellHue = hue(meanColor(cell))
            val cellMask = glyphMask(cell)
            var best = 0
            var bestScore = Double.MAX_VALUE
            for (j in templates.indices) {
                val hueScore = hueDist(cellHue, tHues[j]) / 180.0
                val shapeScore = maskMismatch(cellMask, tMasks[j])
                val score = 0.5 * hueScore + 0.5 * shapeScore
                if (score < bestScore) { bestScore = score; best = j }
            }
            out[i] = templates[best].label
        }
        return out
    }

    private fun luminance(p: Int): Int {
        val r = (p shr 16) and HEX
        val g = (p shr 8) and HEX
        val b = p and HEX
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    /** Binary mask of the darkest ~35% pixels (the rune glyph strokes), adaptive per thumbnail. */
    private fun glyphMask(bmp: Bitmap): BooleanArray {
        val n = bmp.width * bmp.height
        val lums = IntArray(n)
        var k = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                lums[k++] = luminance(bmp.getPixel(x, y))
            }
        }
        val sorted = lums.sortedArray()
        val threshold = sorted[(n * 0.35).toInt().coerceIn(0, n - 1)]
        return BooleanArray(n) { lums[it] <= threshold }
    }

    private fun maskMismatch(a: BooleanArray, b: BooleanArray): Double {
        val n = minOf(a.size, b.size)
        if (n == 0) return 1.0
        var diff = 0
        for (i in 0 until n) if (a[i] != b[i]) diff++
        return diff.toDouble() / n
    }

    /**
     * Dominant colour of a thumbnail: average of the saturated, mid-brightness pixels only
     * (the rune body), excluding near-black glyph strokes and near-white highlights. This is far
     * more stable across gradients/glow than a plain mean or per-pixel MSE.
     */
    private fun meanColor(bmp: Bitmap): Int {
        var rs = 0L; var gs = 0L; var bs = 0L; var n = 0
        var frs = 0L; var fgs = 0L; var fbs = 0L; var fn = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and HEX
                val g = (p shr 8) and HEX
                val b = p and HEX
                frs += r; fgs += g; fbs += b; fn++
                val mx = maxOf(r, g, b)
                val mn = minOf(r, g, b)
                if (mx < 60) continue                       // dark glyph stroke
                if (mx > 235 && mn > 200) continue          // white highlight
                val sat = if (mx == 0) 0f else (mx - mn) / mx.toFloat()
                if (sat < 0.30f) continue                   // grey/low-chroma
                rs += r; gs += g; bs += b; n++
            }
        }
        val (cr, cg, cb) = if (n >= 20) Triple(rs / n, gs / n, bs / n) else Triple(frs / fn, fgs / fn, fbs / fn)
        return (cr.toInt() shl 16) or (cg.toInt() shl 8) or cb.toInt()
    }

    /**
     * Derive 6 reference colours (indexed by rune type) from a real board by k-means clustering
     * the per-cell colours into 6 groups, then labelling each group by its hue.
     */
    fun calibrate(bitmap: Bitmap, rect: RectF): IntArray {
        val samples = IntArray(cols * rows) { sampleCell(bitmap, rect, it) }
        val centers = kmeans(samples, 6)
        return labelByHue(centers)
    }

    private fun sampleCell(bitmap: Bitmap, rect: RectF, index: Int): Int {
        val r = index / cols
        val c = index % cols
        val cw = rect.width() / cols
        val ch = rect.height() / rows
        val cx = (rect.left + (c + 0.5f) * cw).toInt()
        val cy = (rect.top + (r + 0.5f) * ch).toInt()
        val rad = min(cw, ch)
        val rIn = (rad * 0.18f).toInt().coerceAtLeast(2)
        val rOut = (rad * 0.34f).toInt().coerceAtLeast(rIn + 2)

        var rs = 0; var gs = 0; var bs = 0; var n = 0
        // Sample 16 points on a ring (8 angles x 2 radii) around the centre.
        for (a in 0 until 8) {
            val ang = (a * 45) * Math.PI / 180.0
            val cax = cos(ang).toFloat()
            val say = sin(ang).toFloat()
            for (radPx in intArrayOf(rIn, rOut)) {
                val px = clamp(cx + (cax * radPx).toInt(), 0, bitmap.width - 1)
                val py = clamp(cy + (say * radPx).toInt(), 0, bitmap.height - 1)
                val p = bitmap.getPixel(px, py)
                rs += R(p); gs += G(p); bs += B(p); n++
            }
        }
        return if (n == 0) 0 else pack(rs / n, gs / n, bs / n)
    }

    private fun nearestRef(color: Int, refs: IntArray): Int {
        var best = 0
        var bestD = Int.MAX_VALUE
        for (i in refs.indices) {
            val d = dist2(color, refs[i])
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    private fun dist2(a: Int, b: Int): Int {
        val dr = R(a) - R(b); val dg = G(a) - G(b); val db = B(a) - B(b)
        return dr * dr + dg * dg + db * db
    }

    private fun kmeans(points: IntArray, k: Int): IntArray {
        val distinct = points.distinct()
        val centers = IntArray(k)
        for (i in 0 until k) centers[i] = distinct[i % distinct.size]

        val sumR = LongArray(k); val sumG = LongArray(k); val sumB = LongArray(k); val cnt = IntArray(k)
        repeat(20) {
            for (j in 0 until k) { sumR[j] = 0; sumG[j] = 0; sumB[j] = 0; cnt[j] = 0 }
            for (p in points) {
                val ci = nearestCenter(p, centers)
                sumR[ci] += R(p).toLong(); sumG[ci] += G(p).toLong(); sumB[ci] += B(p).toLong(); cnt[ci]++
            }
            for (j in 0 until k) {
                if (cnt[j] > 0) {
                    centers[j] = pack((sumR[j] / cnt[j]).toInt(), (sumG[j] / cnt[j]).toInt(), (sumB[j] / cnt[j]).toInt())
                }
            }
        }
        return centers
    }

    private fun nearestCenter(color: Int, centers: IntArray): Int {
        var best = 0
        var bestD = Int.MAX_VALUE
        for (i in centers.indices) {
            val d = dist2(color, centers[i])
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    private fun hue(c: Int): Int {
        val r = R(c) / 255f; val g = G(c) / 255f; val b = B(c) / 255f
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
        val d = mx - mn
        if (d < 0.01f) return 0
        val h = when (mx) {
            r -> ((g - b) / d) % 6f
            g -> ((b - r) / d) + 2f
            else -> ((r - g) / d) + 4f
        }
        return ((h * 60f + 360f) % 360f).toInt()
    }

    private fun hueDist(a: Int, b: Int): Int {
        val d = kotlin.math.abs(a - b) % 360
        return min(d, 360 - d)
    }

    /** Map each rune type to the cluster centre whose hue is closest to that type's target hue. */
    private fun labelByHue(centers: IntArray): IntArray {
        val refs = IntArray(6)
        val used = BooleanArray(centers.size)
        for (type in refs.indices) {
            val target = TYPE_HUE[type]
            var best = type % centers.size
            var bestD = Int.MAX_VALUE
            for (ci in centers.indices) {
                if (used[ci]) continue
                val d = hueDist(hue(centers[ci]), target)
                if (d < bestD) { bestD = d; best = ci }
            }
            used[best] = true
            refs[type] = centers[best]
        }
        return refs
    }

    private fun clamp(v: Int, lo: Int, hi: Int): Int = if (v < lo) lo else if (v > hi) hi else v
}
