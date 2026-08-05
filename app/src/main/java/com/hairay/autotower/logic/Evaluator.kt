package com.hairay.autotower.logic

import com.hairay.autotower.model.BoardDef
import com.hairay.autotower.model.BoardDef.EMPTY

/**
 * Detects combos (connected groups of >=3 same-type runes), removes them, applies gravity,
 * and cascades until stable. Uses deterministic resolution (no random skyfall), which is what
 * a solver can reliably optimize.
 */
object Evaluator {

    private const val COLS = BoardDef.COLS
    private const val ROWS = BoardDef.ROWS
    private const val SIZE = BoardDef.SIZE

    /**
     * Resolve [cells] in place: repeatedly remove matches and apply gravity.
     * Returns total combo count across all cascades.
     */
    fun resolve(cells: IntArray): Int {
        val matched = BooleanArray(SIZE)
        var combos = 0
        while (findMatched(cells, matched)) {
            combos += countGroups(cells, matched)
            for (i in 0 until SIZE) {
                if (matched[i]) cells[i] = EMPTY
                matched[i] = false
            }
            applyGravity(cells)
        }
        return combos
    }

    /** Score a board without mutating it: total combos from full cascade resolution. */
    fun score(cells: IntArray): Int = resolve(cells.copyOf())

    /** A single resolution layer: how many groups and which cells matched. */
    data class MatchLayer(val groups: Int, val matched: BooleanArray)

    /** Compute the first (top) match layer without mutating [cells]. Null if no matches. */
    fun matchLayer(cells: IntArray): MatchLayer? {
        val matched = BooleanArray(SIZE)
        if (!findMatched(cells, matched)) return null
        return MatchLayer(countGroups(cells, matched), matched)
    }

    /** Remove matched cells (set EMPTY). */
    fun clearMatched(cells: IntArray, matched: BooleanArray) {
        for (i in cells.indices) if (matched[i]) cells[i] = EMPTY
    }

    /** Compact non-empty cells downward per column. Public for animation use. */
    fun gravity(cells: IntArray) = applyGravity(cells)

    /** Mark cells that belong to any horizontal/vertical run of length >= 3. */
    private fun findMatched(cells: IntArray, matched: BooleanArray): Boolean {
        var any = false
        for (r in 0 until ROWS) {
            var c = 0
            while (c < COLS) {
                val t = cells[r * COLS + c]
                if (t == EMPTY) { c++; continue }
                var k = c + 1
                while (k < COLS && cells[r * COLS + k] == t) k++
                if (k - c >= 3) {
                    any = true
                    for (cc in c until k) matched[r * COLS + cc] = true
                }
                c = k
            }
        }
        for (c in 0 until COLS) {
            var r = 0
            while (r < ROWS) {
                val t = cells[r * COLS + c]
                if (t == EMPTY) { r++; continue }
                var k = r + 1
                while (k < ROWS && cells[k * COLS + c] == t) k++
                if (k - r >= 3) {
                    any = true
                    for (rr in r until k) matched[rr * COLS + c] = true
                }
                r = k
            }
        }
        return any
    }

    /** Count distinct connected (4-neighbour, same type) groups among matched cells. */
    private fun countGroups(cells: IntArray, matched: BooleanArray): Int {
        val visited = BooleanArray(SIZE)
        val stack = IntArray(SIZE)
        var groups = 0
        for (i in 0 until SIZE) {
            if (!matched[i] || visited[i]) continue
            groups++
            val type = cells[i]
            var sp = 0
            stack[sp++] = i
            visited[i] = true
            while (sp > 0) {
                val cur = stack[--sp]
                val r = cur / COLS
                val c = cur % COLS
                var n: Int
                if (c > 0) {
                    n = cur - 1
                    if (matched[n] && !visited[n] && cells[n] == type) { visited[n] = true; stack[sp++] = n }
                }
                if (c < COLS - 1) {
                    n = cur + 1
                    if (matched[n] && !visited[n] && cells[n] == type) { visited[n] = true; stack[sp++] = n }
                }
                if (r > 0) {
                    n = cur - COLS
                    if (matched[n] && !visited[n] && cells[n] == type) { visited[n] = true; stack[sp++] = n }
                }
                if (r < ROWS - 1) {
                    n = cur + COLS
                    if (matched[n] && !visited[n] && cells[n] == type) { visited[n] = true; stack[sp++] = n }
                }
            }
        }
        return groups
    }

    /** Compact non-empty cells downward per column; empty cells end up on top. */
    private fun applyGravity(cells: IntArray) {
        for (c in 0 until COLS) {
            var write = ROWS - 1
            for (r in ROWS - 1 downTo 0) {
                val v = cells[r * COLS + c]
                if (v != EMPTY) {
                    cells[write * COLS + c] = v
                    if (write != r) cells[r * COLS + c] = EMPTY
                    write--
                }
            }
            for (r in write downTo 0) cells[r * COLS + c] = EMPTY
        }
    }
}
