package com.hairay.autotower.accessibility

import android.content.Context
import android.graphics.RectF

/** Stores the calibrated board rectangle (in real screen px) and solver options. */
object Prefs {
    private const val FILE = "autotower"
    private const val K_L = "rect_left"
    private const val K_T = "rect_top"
    private const val K_R = "rect_right"
    private const val K_B = "rect_bottom"
    private const val K_HAS = "rect_has"
    private const val K_STEPS = "steps"
    private const val K_BEAM = "beam"
    private const val K_DIAG = "diag"
    private const val K_PKG = "tos_pkg"
    private const val K_REFS = "refs_has"
    private const val K_REF = "ref_"

    var defaultTosPackage: String = "com.madhead.tos.zh"

    private fun sp(ctx: Context) =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun setBoardRect(ctx: Context, rect: RectF) {
        sp(ctx).edit()
            .putFloat(K_L, rect.left)
            .putFloat(K_T, rect.top)
            .putFloat(K_R, rect.right)
            .putFloat(K_B, rect.bottom)
            .putBoolean(K_HAS, true)
            .apply()
    }

    fun boardRect(ctx: Context): RectF? {
        val p = sp(ctx)
        if (!p.getBoolean(K_HAS, false)) return null
        return RectF(
            p.getFloat(K_L, 0f),
            p.getFloat(K_T, 0f),
            p.getFloat(K_R, 0f),
            p.getFloat(K_B, 0f)
        )
    }

    fun steps(ctx: Context): Int = sp(ctx).getInt(K_STEPS, 25)
    fun setSteps(ctx: Context, v: Int) = sp(ctx).edit().putInt(K_STEPS, v).apply()

    fun beam(ctx: Context): Int = sp(ctx).getInt(K_BEAM, 600)
    fun setBeam(ctx: Context, v: Int) = sp(ctx).edit().putInt(K_BEAM, v).apply()

    fun diagonal(ctx: Context): Boolean = sp(ctx).getBoolean(K_DIAG, true)
    fun setDiagonal(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean(K_DIAG, v).apply()

    fun tosPackage(ctx: Context): String = sp(ctx).getString(K_PKG, defaultTosPackage) ?: defaultTosPackage
    fun setTosPackage(ctx: Context, v: String) = sp(ctx).edit().putString(K_PKG, v).apply()

    /** Store the 6 calibrated reference colours (packed RGB), one per rune type. */
    fun setRefs(ctx: Context, refs: IntArray) {
        val e = sp(ctx).edit()
        for (i in refs.indices) e.putInt(K_REF + i, refs[i])
        e.putBoolean(K_REFS, true)
        e.apply()
    }

    fun refs(ctx: Context): IntArray? {
        val p = sp(ctx)
        if (!p.getBoolean(K_REFS, false)) return null
        return IntArray(6) { p.getInt(K_REF + it, 0) }
    }

    fun clearRefs(ctx: Context) {
        val e = sp(ctx).edit()
        for (i in 0 until 6) e.remove(K_REF + i)
        e.putBoolean(K_REFS, false)
        e.apply()
    }
}
