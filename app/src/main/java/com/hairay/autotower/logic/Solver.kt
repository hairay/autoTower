package com.hairay.autotower.logic

import com.hairay.autotower.model.BoardDef
import java.util.Arrays

/**
 * Beam-search based puzzle solver. Simulates dragging a single rune across the board
 * (swapping with each cell it enters) to maximize the deterministic combo score.
 *
 * @param width      beam width (number of surviving states per step)
 * @param maxSteps   maximum drag length
 * @param diagonal   allow 8-directional moves (斜轉) when true, else 4-directional
 */
class Solver(
    private val width: Int = 500,
    private val maxSteps: Int = 30,
    private val diagonal: Boolean = true
) {

    data class Result(
        val path: List<Int>,
        val combos: Int,
        val steps: Int
    ) {
        companion object {
            fun worseThan(a: Result, b: Result): Boolean =
                a.combos < b.combos || (a.combos == b.combos && a.steps > b.steps)
        }
    }

    private class State(
        val cells: IntArray,
        val pos: Int,
        val path: IntArray,
        val score: Int,
        val steps: Int
    )

    private val dr8 = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
    private val dc8 = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
    private val dr4 = intArrayOf(-1, 1, 0, 0)
    private val dc4 = intArrayOf(0, 0, -1, 1)

    fun solve(initial: IntArray): Result {
        val cols = BoardDef.COLS
        val rows = BoardDef.ROWS
        val size = BoardDef.SIZE
        val dirs = if (diagonal) 8 else 4

        var best = Result(emptyList(), Evaluator.score(initial), 0)

        // Seed beam with one state per starting cell.
        var beam = ArrayList<State>(size)
        for (s in 0 until size) {
            beam.add(State(initial.copyOf(), s, intArrayOf(s), best.combos, 0))
        }

        for (step in 1..maxSteps) {
            val dedup = HashMap<Long, State>(beam.size * dirs)
            for (st in beam) {
                val r = st.pos / cols
                val c = st.pos % cols
                val prev = if (st.path.size >= 2) st.path[st.path.size - 2] else -1
                for (d in 0 until dirs) {
                    val nr = r + (if (diagonal) dr8[d] else dr4[d])
                    val nc = c + (if (diagonal) dc8[d] else dc4[d])
                    if (nr < 0 || nr >= rows || nc < 0 || nc >= cols) continue
                    val np = nr * cols + nc
                    if (np == prev) continue
                    val nb = st.cells.copyOf()
                    val tmp = nb[st.pos]; nb[st.pos] = nb[np]; nb[np] = tmp
                    val sc = Evaluator.score(nb)
                    val npPath = st.path.copyOf(st.path.size + 1)
                    npPath[npPath.size - 1] = np
                    val candidate = State(nb, np, npPath, sc, step)

                    if (Result.worseThan(best, Result(emptyList(), sc, step))) {
                        best = Result(npPath.toList(), sc, step)
                    }
                    val key = key(nb, np)
                    val existing = dedup[key]
                    if (existing == null || sc > existing.score ||
                        (sc == existing.score && step < existing.steps)) {
                        dedup[key] = candidate
                    }
                }
            }

            if (dedup.isEmpty()) break
            val sorted = dedup.values.sortedWith(
                compareByDescending<State> { it.score }.thenBy { it.steps }
            )
            beam = ArrayList(sorted.subList(0, minOf(width, sorted.size)))
        }

        return best
    }

    private fun key(cells: IntArray, pos: Int): Long {
        val h = Arrays.hashCode(cells).toLong() and 0xFFFFFFFFFFFFL
        return (h shl 8) or (pos.toLong() and 0xFF)
    }
}
