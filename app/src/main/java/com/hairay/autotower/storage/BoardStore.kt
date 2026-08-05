package com.hairay.autotower.storage

import android.content.Context
import com.hairay.autotower.model.BoardDef
import java.io.File

/** Persists rune boards (IntArray of 30 rune types) to filesDir/boards/<name>.board (CSV). */
object BoardStore {

    private const val DIR = "boards"
    const val RECOGNIZED = "__recognized__" // one-shot board transferred from recognition

    private fun dir(ctx: Context): File = File(ctx.filesDir, DIR).apply { mkdirs() }

    private fun file(ctx: Context, name: String): File = File(dir(ctx), "$name.board")

    fun save(ctx: Context, name: String, cells: IntArray, path: List<Int>? = null): Boolean {
        return try {
            val text = buildString {
                append(cells.joinToString(","))
                if (!path.isNullOrEmpty()) {
                    append("\n")
                    append(path.joinToString(","))
                }
            }
            file(ctx, name).writeText(text)
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun load(ctx: Context, name: String): IntArray? {
        val f = file(ctx, name)
        if (!f.exists()) return null
        return try {
            val parts = f.readText().trim().split("\n").first().trim().split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            if (parts.size == BoardDef.SIZE) parts.toIntArray() else null
        } catch (t: Throwable) {
            null
        }
    }

    /** Load the recorded drag path stored alongside a board (line 2), if any. */
    fun loadPath(ctx: Context, name: String): List<Int>? {
        val f = file(ctx, name)
        if (!f.exists()) return null
        return try {
            val lines = f.readText().trim().split("\n")
            if (lines.size < 2) return null
            val path = lines[1].trim().split(",").mapNotNull { it.trim().toIntOrNull() }
            if (path.size >= 2) path else null
        } catch (t: Throwable) {
            null
        }
    }

    /** Name of the newest saved board that also has a recorded path (for replay in the game). */
    fun newestWithPath(ctx: Context): String? {
        val files = dir(ctx).listFiles { f -> f.isFile && f.name.endsWith(".board") } ?: return null
        return files
            .filterNot { it.nameWithoutExtension == RECOGNIZED }
            .sortedByDescending { it.lastModified() }
            .firstOrNull { loadPath(ctx, it.nameWithoutExtension) != null }
            ?.nameWithoutExtension
    }

    /** Saved board names (excludes the one-shot recognized transfer), sorted by newest first. */
    fun list(ctx: Context): List<String> {
        val files = dir(ctx).listFiles { f -> f.isFile && f.name.endsWith(".board") } ?: return emptyList()
        return files
            .filterNot { it.nameWithoutExtension == RECOGNIZED }
            .sortedByDescending { it.lastModified() }
            .map { it.nameWithoutExtension }
    }

    fun delete(ctx: Context, name: String): Boolean = file(ctx, name).delete()

    /** Pop and return the one-shot recognized board (transferred from the recognition test). */
    fun consumeRecognized(ctx: Context): IntArray? {
        val cells = load(ctx, RECOGNIZED)
        if (cells != null) delete(ctx, RECOGNIZED)
        return cells
    }
}
