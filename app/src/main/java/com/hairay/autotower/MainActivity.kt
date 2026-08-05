package com.hairay.autotower

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.hairay.autotower.accessibility.Prefs
import com.hairay.autotower.databinding.ActivityMainBinding
import com.hairay.autotower.logic.Solver
import com.hairay.autotower.ui.BoardView

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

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
            binding.tvStatus.text = "已洗牌，可手動轉珠或模擬自動"
        }
        binding.btnAuto.setOnClickListener { runSimSolver() }

        // --- live automation ---
        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // init saved solver params into the simulator UI
        binding.sbSteps.progress = Prefs.steps(this).coerceIn(1, 50)
        binding.cbDiag.isChecked = Prefs.diagonal(this)

        updateButtons()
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
