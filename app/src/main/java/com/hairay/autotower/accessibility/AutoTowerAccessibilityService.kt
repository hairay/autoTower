package com.hairay.autotower.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.hairay.autotower.R
import com.hairay.autotower.logic.Solver
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Accessibility service that:
 *  1. shows a draggable floating button (TYPE_ACCESSIBILITY_OVERLAY, no extra permission);
 *  2. on long-press opens a calibration overlay to frame the board;
 *  3. on tap captures the screen (via AccessibilityService.takeScreenshot), classifies runes,
 *     solves the best path, and replays it with dispatchGesture.
 */
class AutoTowerAccessibilityService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private var fab: View? = null
    private var calib: View? = null
    @Volatile private var running = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        showFab()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        removeFab()
        removeCalib()
        super.onDestroy()
    }

    private fun wm() = getSystemService(Context.WINDOW_SERVICE) as WindowManager

    // ---------------- Floating button ----------------
    private fun showFab() {
        val wm = wm()
        val tv = TextView(this).apply {
            text = "轉"
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_fab)
            val pad = dp(16); setPadding(pad, pad, pad, pad)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12); y = dp(180)
        }

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f; var downY = 0f
        var initX = 0; var initY = 0
        var downTime = 0L; var moved = false

        tv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    initX = params.x; initY = params.y
                    downTime = System.currentTimeMillis(); moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) {
                        moved = true
                        params.x = initX + dx.toInt()
                        params.y = initY + dy.toInt()
                        try { wm.updateViewLayout(tv, params) } catch (_: Throwable) {}
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val dur = System.currentTimeMillis() - downTime
                    android.util.Log.i("AutoTower", "fab UP: moved=$moved dur=$dur running=$running")
                    when {
                        dur >= 500 -> showMenu()          // long-press -> menu (even if slightly moved)
                        moved -> { /* quick drag: repositioned, ignore */ }
                        else -> runAuto()
                    }
                }
            }
            true
        }

        try {
            wm.addView(tv, params)
            fab = tv
        } catch (t: Throwable) {
            toast("無法顯示懸浮按鈕：${t.message}")
        }
    }

    private fun removeFab() {
        val f = fab ?: return
        try { wm().removeView(f) } catch (_: Throwable) {}
        fab = null
    }

    // ---------------- Calibration ----------------
    private fun startCalibration() {
        if (calib != null) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        val initialRect = Prefs.boardRect(this)
        val v = CalibrationView(
            context = this,
            initialRect = initialRect,
            onSelected = { rect ->
                Prefs.setBoardRect(this, rect)
                removeCalib()
                toast("盤面已儲存，校正珠色中…")
                main.postDelayed({ calibrateColors(rect) }, 300)
            },
            onCancel = {
                removeCalib()
            }
        )
        try { wm().addView(v, params); calib = v } catch (t: Throwable) {
            toast("校正失敗：${t.message}")
        }
    }

    private fun removeCalib() {
        val c = calib ?: return
        try { wm().removeView(c) } catch (_: Throwable) {}
        calib = null
    }

    // ---------------- Long-press menu ----------------
    private var menu: View? = null

    private fun showMenu() {
        if (menu != null) return
        val panel = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(0xF0222838.toInt())
            val pad = dp(12); setPadding(pad, pad, pad, pad)
        }
        fun item(text: String, action: () -> Unit) {
            val b = android.widget.Button(this).apply {
                setText(text)
                setOnClickListener { removeMenu(); action() }
                val pad = dp(8); setPadding(pad, pad, pad, pad)
                textSize = 15f
            }
            val lp = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54)
            )
            if (panel.childCount > 0) lp.topMargin = dp(6)
            panel.addView(b, lp)
        }
        item("① 框選盤面範圍") { startCalibration() }
        item("② 建立珠子圖庫（推薦）") { startTemplateCapture() }
        item("③ 測試辨識結果") { testRecognition() }
        item("④ 用錄影路徑轉珠") { playRecordedPath() }
        item("⑤ 清除所有校正") {
            TemplateStore.clear(applicationContext)
            Prefs.clearRefs(applicationContext)
            toast("已清除珠子圖庫與珠色校正")
        }
        item("關閉選單") { }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12); y = dp(120)
        }
        try {
            wm().addView(panel, params); menu = panel
            android.util.Log.i("AutoTower", "showMenu: panel added")
        } catch (t: Throwable) {
            android.util.Log.e("AutoTower", "showMenu: addView failed", t)
            toast("無法顯示選單：${t.message}")
        }
    }

    private fun removeMenu() {
        val m = menu ?: return
        try { wm().removeView(m) } catch (_: Throwable) {}
        menu = null
    }


    // ---------------- Template database capture ----------------
    private var templateView: TemplateCaptureView? = null
    private var tcLabel = 0

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun startTemplateCapture() {
        val ctx: Context = applicationContext
        val rect = Prefs.boardRect(ctx)
        if (rect == null) {
            toast("請先『① 框選盤面範圍』")
            startCalibration()
            return
        }

        // Hide the FAB first so it isn't in the snapshot, then take ONE screenshot.
        removeFab()
        android.util.Log.i("AutoTower", "startTemplateCapture: FAB hidden, scheduling screenshot")
        toast("截取盤面中…")
        main.postDelayed({
            android.util.Log.i("AutoTower", "startTemplateCapture: requesting screenshot")
            capture { board ->
                android.util.Log.i("AutoTower", "startTemplateCapture: capture result board=${board != null} ${board?.width}x${board?.height}")
                if (board == null) {
                    toast("截圖失敗，請重試")
                    android.util.Log.i("AutoTower", "startTemplateCapture: screenshot failed, restoring FAB")
                    showFab()
                    return@capture
                }
                // View creation + addView must happen on the main thread.
                main.post {
                    tcLabel = 0
                    val view = TemplateCaptureView(
                        this,
                        board,
                        onPick = { bx, by ->
                            val idx = RuneClassifier.cellIndex(rect, bx, by)
                            val thumb = RuneClassifier.cropCellThumbnail(board, rect, idx)
                            val k = TemplateStore.save(ctx, tcLabel, thumb)
                            android.util.Log.i("AutoTower", "template saved label=$tcLabel idx=$idx count=$k")
                            templateView?.update(tcLabel, k)
                        },
                        onNext = {
                            android.util.Log.i("AutoTower", "capture-next: label $tcLabel -> ${tcLabel + 1}")
                            tcLabel++
                            if (tcLabel >= com.hairay.autotower.model.Rune.NAMES.size) {
                                removeTemplateCapture()
                                toast("珠子圖庫建立完成（共 ${TemplateStore.totalCount(ctx)} 張）")
                                showFab()
                            } else {
                                templateView?.update(tcLabel, TemplateStore.count(ctx, tcLabel))
                            }
                        }
                    )
                    view.update(0, TemplateStore.count(ctx, 0))

                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    )
                    try {
                        wm().addView(view, params)
                        templateView = view
                        android.util.Log.i("AutoTower", "startTemplateCapture: view added")
                    } catch (t: Throwable) {
                        android.util.Log.e("AutoTower", "startTemplateCapture: addView failed", t)
                        toast("無法顯示圖庫建立畫面：${t.message}")
                        showFab()
                    }
                }
            }
        }, 350)
    }

    private fun removeTemplateCapture() {
        val v = templateView ?: return
        try { wm().removeView(v) } catch (_: Throwable) {}
        templateView = null
    }

    // ---------------- Recognition test ----------------
    private var recognizeView: View? = null

    /** Capture the board, classify it with the current DB/refs, and overlay the result for review. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun testRecognition() {
        val ctx: Context = applicationContext
        val rect = Prefs.boardRect(ctx)
        if (rect == null) {
            toast("請先『① 框選盤面範圍』")
            startCalibration()
            return
        }
        removeFab()
        toast("截取盤面辨識中…")
        main.postDelayed({
            capture { board ->
                if (board == null) {
                    toast("截圖失敗，請重試")
                    showFab()
                    return@capture
                }
                Thread {
                    val templates = TemplateStore.loadAll(ctx)
                    val cells = if (templates.isNotEmpty()) {
                        RuneClassifier.classifyByTemplate(board, rect, templates)
                    } else {
                        val refs = Prefs.refs(ctx)
                            ?: RuneClassifier.calibrate(board, rect).also { Prefs.setRefs(ctx, it) }
                        RuneClassifier.classify(board, rect, refs)
                    }
                    android.util.Log.i("AutoTower", "testRecognition cells=${cells.toList()} usingDB=${templates.isNotEmpty()}")
                    main.post {
                        val view = RecognizeResultView(
                            this, board, cells, rect,
                            onPractice = {
                                com.hairay.autotower.storage.BoardStore.save(ctx, com.hairay.autotower.storage.BoardStore.RECOGNIZED, cells)
                                removeRecognizeView()
                                showFab()
                                toast("已傳送到模擬器，請開啟 App 練習")
                                try {
                                    val intent = android.content.Intent(ctx, com.hairay.autotower.MainActivity::class.java)
                                        .addFlags(
                                            android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                                android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                                        )
                                    startActivity(intent)
                                    android.util.Log.i("AutoTower", "practice: startActivity OK")
                                } catch (t: Throwable) {
                                    android.util.Log.e("AutoTower", "practice: startActivity failed", t)
                                }
                            },
                            onDismiss = { removeRecognizeView(); showFab() }
                        )
                        val params = WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                            PixelFormat.TRANSLUCENT
                        )
                        try {
                            wm().addView(view, params)
                            recognizeView = view
                        } catch (t: Throwable) {
                            toast("無法顯示辨識結果：${t.message}")
                            showFab()
                        }
                    }
                }.start()
            }
        }, 350)
    }

    private fun removeRecognizeView() {
        val v = recognizeView ?: return
        try { wm().removeView(v) } catch (_: Throwable) {}
        recognizeView = null
    }

    /** Replay the most recently saved manual drag path (recorded in the simulator) on the live board. */
    private fun playRecordedPath() {
        if (running) { toast("執行中，請稍候"); return }
        val ctx: Context = applicationContext
        val rect = Prefs.boardRect(ctx)
        if (rect == null) { toast("請先『① 框選盤面範圍』"); return }
        val name = com.hairay.autotower.storage.BoardStore.newestWithPath(ctx)
        val path = name?.let { com.hairay.autotower.storage.BoardStore.loadPath(ctx, it) }
        if (path == null || path.size < 2) {
            toast("沒有錄影路徑：請先在模擬器手動轉珠後『存檔』")
            return
        }
        running = true
        toast("重播錄影路徑「$name」（${path.size - 1} 步）")
        android.util.Log.i("AutoTower", "playRecordedPath: $name path=$path")
        main.post {
            GesturePlayer.play(this, path, rect) { ok ->
                toast(if (ok) "錄影路徑完成" else "手勢已取消")
                running = false
            }
        }
    }

    private val executor by lazy { Executors.newSingleThreadExecutor() }

    /**
     * Take a screenshot with retry: MIUI (and some other OEMs) intermittently return
     * ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR (1) right after the service is (re)bound.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun capture(attempts: Int = 14, onResult: (Bitmap?) -> Unit) {
        var remaining = attempts
        fun attempt() {
            takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                executor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val hb = result.hardwareBuffer
                        try {
                            val cs = result.colorSpace
                                ?: ColorSpace.get(ColorSpace.Named.SRGB)
                            val hwBitmap = Bitmap.wrapHardwareBuffer(hb, cs)
                            val bmp = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap?.recycle()
                            onResult(bmp)
                        } catch (t: Throwable) {
                            android.util.Log.e("AutoTower", "screenshot convert failed", t)
                            onResult(null)
                        } finally {
                            hb.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        android.util.Log.i("AutoTower", "takeScreenshot fail code=$errorCode remaining=$remaining")
                        if ((errorCode == 1 || errorCode == 3) && remaining > 1) {
                            remaining--
                            main.postDelayed({ attempt() }, 250)
                        } else {
                            onResult(null)
                        }
                    }
                }
            )
        }
        attempt()
    }

    // ---------------- Orchestration ----------------
    private fun runAuto() {
        if (running) { toast("執行中，請稍候"); return }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            toast("需要 Android 14 以上才能擷取螢幕")
            return
        }
        val ctx: Context = applicationContext
        val rect = Prefs.boardRect(ctx)
        if (rect == null) {
            toast("第一次使用請『長按』懸浮鈕校正盤面")
            startCalibration()
            return
        }

        running = true
        toast("截圖分析中…")
        android.util.Log.i("AutoTower", "runAuto: requesting screenshot, rect=$rect")
        capture { bmp ->
            if (bmp == null) {
                toast("截圖失敗，請確認無障礙已啟用後再試")
                running = false
                return@capture
            }
            val templates = TemplateStore.loadAll(ctx)
            val cells = if (templates.isNotEmpty()) {
                RuneClassifier.classifyByTemplate(bmp, rect, templates).also {
                    android.util.Log.i("AutoTower", "classified by template DB (${templates.size} imgs)")
                }
            } else {
                val refs = Prefs.refs(ctx)
                    ?: RuneClassifier.calibrate(bmp, rect).also { Prefs.setRefs(ctx, it) }
                RuneClassifier.classify(bmp, rect, refs).also {
                    android.util.Log.i("AutoTower", "classified by colour (no template DB)")
                }
            }
            val solver = Solver(
                width = Prefs.beam(ctx),
                maxSteps = Prefs.steps(ctx),
                diagonal = Prefs.diagonal(ctx)
            )
            val res = solver.solve(cells)
            android.util.Log.i("AutoTower", "cells=${cells.toList()} solved combos=${res.combos} steps=${res.steps}")
            toast("播放：預測 ${res.combos} combo / ${res.steps} 步")
            main.post {
                GesturePlayer.play(this@AutoTowerAccessibilityService, res.path, rect) { ok ->
                    toast(if (ok) "自動轉珠完成" else "手勢已取消")
                    running = false
                }
            }
        }
    }

    /** Capture the current board and derive/store the 6 reference colours from it. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun calibrateColors(rect: RectF) {
        val ctx: Context = applicationContext
        capture { bmp ->
            if (bmp == null) { toast("珠色校正失敗（截圖失敗）"); return@capture }
            try {
                val refs = RuneClassifier.calibrate(bmp, rect)
                Prefs.setRefs(ctx, refs)
                android.util.Log.i("AutoTower", "calibrated refs: " +
                    refs.indices.joinToString { "${it}=#${Integer.toHexString(refs[it])}" })
                toast("珠色校正完成（已儲存 ${refs.size} 色）")
            } catch (t: Throwable) {
                toast("珠色校正失敗：${t.message}")
            }
        }
    }

    private fun toast(msg: String) {
        main.post { Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
