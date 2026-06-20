package com.example.tallybook.presentation.feature.settings

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.example.tallybook.databinding.ActivityGengduoshezhiBinding

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGengduoshezhiBinding

    private val viewModel: MoreSettingsViewModel by viewModels {
        MoreSettingsViewModelFactory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGengduoshezhiBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, 0)
            insets
        }

        binding.topBar.title.text = "更多设置"
        binding.topBar.back.setOnClickListener { finish() }
        binding.btnGoAiSummary.setOnClickListener {
            startActivity(Intent(this, AiSummaryActivity::class.java))
        }

        renderState(viewModel.loadState())

        binding.switchAbnormalAlert.setOnCheckedChangeListener { _, checked ->
            renderState(viewModel.setAbnormalAlertEnabled(checked))
        }

        binding.switchRobustMedianMad.setOnCheckedChangeListener { _, checked ->
            renderState(viewModel.setRobustMedianMadEnabled(checked))
        }

        binding.etBudgetThresholdPercent.doAfterTextChanged { editable ->
            viewModel.setBudgetThresholdPercent(editable?.toString().orEmpty())?.let { renderState(it) }
        }
    }

    private fun renderState(state: MoreSettingsUiState) {
        if (binding.switchAbnormalAlert.isChecked != state.abnormalAlertEnabled) {
            binding.switchAbnormalAlert.isChecked = state.abnormalAlertEnabled
        }
        binding.switchRobustMedianMad.isEnabled = state.abnormalAlertEnabled
        if (binding.switchRobustMedianMad.isChecked != state.robustMedianMadEnabled) {
            binding.switchRobustMedianMad.isChecked = state.robustMedianMadEnabled
        }
        val currentText = binding.etBudgetThresholdPercent.text?.toString().orEmpty()
        if (currentText != state.budgetThresholdPercentText) {
            binding.etBudgetThresholdPercent.setText(state.budgetThresholdPercentText)
        }
    }
}
