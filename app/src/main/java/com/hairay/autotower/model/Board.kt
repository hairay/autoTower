package com.hairay.autotower.model

import kotlin.random.Random

/** Immutable-ish board backed by an IntArray. Mutating helpers return new copies where useful. */
class Board(val cells: IntArray = randomCells()) {

    val size: Int get() = cells.size

    operator fun get(index: Int): Int = cells[index]

    fun row(index: Int): Int = index / BoardDef.COLS
    fun col(index: Int): Int = index % BoardDef.COLS

    fun index(row: Int, col: Int): Int = row * BoardDef.COLS + col

    fun copy(): Board = Board(cells.copyOf())

    /** Swap two cells in place. */
    fun swap(a: Int, b: Int) {
        val t = cells[a]
        cells[a] = cells[b]
        cells[b] = t
    }

    fun fillRandom() {
        for (i in cells.indices) cells[i] = Random.nextInt(BoardDef.TYPE_COUNT)
    }

    companion object {
        fun randomCells(): IntArray =
            IntArray(BoardDef.SIZE) { Random.nextInt(BoardDef.TYPE_COUNT) }
    }
}
