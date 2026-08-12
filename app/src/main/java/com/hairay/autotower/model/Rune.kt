package com.hairay.autotower.model

object BoardDef {
    const val COLS = 6
    const val ROWS = 5
    const val SIZE = COLS * ROWS
    const val TYPE_COUNT = 6
    const val EMPTY = -1
}

object Rune {
    const val WATER = 0
    const val FIRE = 1
    const val WOOD = 2
    const val LIGHT = 3
    const val DARK = 4
    const val HEART = 5

    val NAMES = arrayOf("水", "火", "木", "光", "暗", "心")

    private val COLORS = intArrayOf(
        0xFF3498DB.toInt(), // 水 water
        0xFFE74C3C.toInt(), // 火 fire
        0xFF27AE60.toInt(), // 木 wood
        0xFFF1C40F.toInt(), // 光 light
        0xFF8E44AD.toInt(), // 暗 dark
        0xFFEC407A.toInt()  // 心 heart
    )

    fun color(type: Int): Int = COLORS[type]
    fun name(type: Int): String = NAMES[type]
}
