package com.hairay.autotower.accessibility

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Persistent database of rune thumbnail templates. Stored under filesDir/templates/<label>/<n>.png.
 * Each rune type may have multiple templates (variants, e.g. enhanced runes), which makes matching
 * far more robust than colour-only classification. Thumbnails are normalised to [THUMB]x[THUMB].
 */
object TemplateStore {

    private const val DIR = "templates"
    const val THUMB = 64

    data class Template(val label: Int, val bmp: Bitmap)

    private fun root(ctx: Context): File = File(ctx.filesDir, DIR)

    fun hasTemplates(ctx: Context): Boolean {
        val d = root(ctx)
        if (!d.exists()) return false
        return d.listFiles()?.any { sub ->
            sub.isDirectory && (sub.listFiles()?.isNotEmpty() == true)
        } == true
    }

    fun count(ctx: Context, label: Int): Int =
        File(root(ctx), label.toString()).listFiles()?.size ?: 0

    fun totalCount(ctx: Context): Int =
        root(ctx).listFiles()?.sumOf { it.listFiles()?.size ?: 0 } ?: 0

    /** Save [bmp] as a new template for [label]; returns the new count for that label. */
    fun save(ctx: Context, label: Int, bmp: Bitmap): Int {
        val sub = File(root(ctx), label.toString()).apply { mkdirs() }
        val existing = sub.listFiles()?.size ?: 0
        val out = File(sub, "$existing.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        return existing + 1
    }

    fun loadAll(ctx: Context): MutableList<Template> {
        val list = mutableListOf<Template>()
        val d = root(ctx)
        if (!d.exists()) return list
        d.listFiles()?.forEach { sub ->
            val label = sub.name.toIntOrNull() ?: return@forEach
            sub.listFiles()?.forEach { f ->
                try {
                    var bmp = BitmapFactory.decodeFile(f.absolutePath)
                    if (bmp != null) {
                        if (bmp.width != THUMB || bmp.height != THUMB) {
                            val scaled = Bitmap.createScaledBitmap(bmp, THUMB, THUMB, true)
                            if (scaled !== bmp) bmp.recycle()
                            bmp = scaled
                        }
                        list.add(Template(label, bmp))
                    }
                } catch (_: Throwable) { /* skip corrupt file */ }
            }
        }
        return list
    }

    fun clear(ctx: Context) {
        root(ctx).deleteRecursively()
    }
}
