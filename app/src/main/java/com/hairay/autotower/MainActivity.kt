package com.hairay.autotower

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hairay.autotower.accessibility.Prefs
import com.hairay.autotower.databinding.ActivityMainBinding
import com.hairay.autotower.logic.Solver
import com.hairay.autotower.storage.BoardStore
import com.hairay.autotower.ui.BoardView

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentPath: List<Int> = emptyList()
    private var recordedBoard: IntArray = IntArray(0) // the board the currentPath applies to

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // --- simulator ---
        binding.board.listener = object : BoardView.Listener {
            override fun onCombo(totalCombos: Int, stillBusy: Boolean) {
                binding.tvStatus.text = "本次消除了 $totalCombos Combo"
            }
            override fun onBusyChanged(busy: Boolean) = updateButtons()
        }
        binding.board.onManualPath = { preDragBoard, path ->
            recordedBoard = preDragBoard
            currentPath = path
            // auto-persist as the latest recording so the live game can replay it without a manual save
            BoardStore.save(this, BoardStore.LATEST, preDragBoard, path)
            binding.tvStatus.text = "已錄下手動路徑（${path.size - 1} 步），可直接用「④用錄影路徑轉珠」重播"
        }

        binding.sbSteps.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val v = progress.coerceAtLeast(1)
                binding.tvSteps.text = v.toString()
                Prefs.setSteps(this@MainActivity, v)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.cbDiag.setOnCheckedChangeListener { _, isChecked ->
            Prefs.setDiagonal(this, isChecked)
        }

        binding.btnShuffle.setOnClickListener {
            binding.board.shuffle()
            recordedBoard = binding.board.getCells()
            currentPath = emptyList()
            binding.tvStatus.text = "已洗牌，可手動轉珠或模擬自動"
        }
        binding.btnAuto.setOnClickListener { runSimSolver() }

        binding.btnSave.setOnClickListener { saveBoardDialog() }
        binding.btnLoad.setOnClickListener { loadBoardDialog() }
        binding.btnRestore.setOnClickListener {
            if (recordedBoard.size == com.hairay.autotower.model.BoardDef.SIZE) {
                binding.board.setBoard(recordedBoard.copyOf())
                binding.tvStatus.text = "已恢復原盤面（拖曳前狀態），可重新練習"
            } else {
                toast("尚無可恢復的盤面")
            }
        }

        // --- live automation ---
        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // init saved solver params into the simulator UI
        binding.sbSteps.progress = Prefs.steps(this).coerceIn(1, 50)
        binding.cbDiag.isChecked = Prefs.diagonal(this)
        recordedBoard = binding.board.getCells()

        updateButtons()
    }

    override fun onResume() {
        super.onResume()
        // pick up a board transferred from the recognition test
        BoardStore.consumeRecognized(this)?.let { cells ->
            binding.board.setBoard(cells)
            recordedBoard = cells
            currentPath = emptyList()
            binding.tvStatus.text = "已載入辨識盤面，手動轉珠即開始錄影（會自動配對此盤面）"
        }
    }

    private fun saveBoardDialog() {
        val edit = android.widget.EditText(this).apply { hint = "盤面名稱（例：關卡1）" }
        MaterialAlertDialogBuilder(this)
            .setTitle("儲存目前盤面")
            .setView(edit)
            .setPositiveButton("儲存") { _, _ ->
                val name = edit.text.toString().trim().ifEmpty { "board" }
                val ok = BoardStore.save(this, name, recordedBoard, currentPath)
                toast(if (ok) "已儲存「$name」（盤面+路徑為一組配對）${if (currentPath.size >= 2) "，路徑 ${currentPath.size - 1} 步" else ""}" else "儲存失敗")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun loadBoardDialog() {
        val names = BoardStore.list(this)
        if (names.isEmpty()) {
            toast("尚無已儲存的盤面")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("載入盤面")
            .setItems(names.toTypedArray()) { _, which ->
                val name = names[which]
                BoardStore.load(this, name)?.let { cells ->
                    binding.board.setBoard(cells)
                    recordedBoard = cells
                    currentPath = BoardStore.loadPath(this, name) ?: emptyList()
                    binding.tvStatus.text = if (currentPath.size >= 2)
                        "已載入「$name」（盤面+路徑 ${currentPath.size - 1} 步，為一組配對）" else "已載入「$name」（無路徑）"
                } ?: toast("載入失敗")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun runSimSolver() {
        binding.btnAuto.isEnabled = false
        binding.tvStatus.text = "計算最佳轉珠路徑中…"
        val snapshot = binding.board.getCells()
        val steps = binding.sbSteps.progress.coerceAtLeast(1)
        val diagonal = binding.cbDiag.isChecked
        Thread {
            val result = Solver(width = 600, maxSteps = steps, diagonal = diagonal).solve(snapshot)
            runOnUiThread {
                binding.tvStatus.text = "預測 ${result.combos} Combo / ${result.steps} 步，播放中…"
                binding.board.playPath(result.path) {
                    runOnUiThread {
                        binding.tvStatus.append("（完成）")
                        updateButtons()
                    }
                }
            }
        }.start()
    }

    private fun updateButtons() {
        binding.btnAuto.isEnabled = true
        binding.btnShuffle.isEnabled = true
    }
}
