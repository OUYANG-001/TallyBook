package com.example.tallybook.presentation.feature.settings

import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tallybook.data.remote.SupabaseAiSummaryService
import com.example.tallybook.data.remote.SupabaseAppUserService
import com.example.tallybook.databinding.ActivityAiZongjieBinding
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.launch

class AiSummaryActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAiZongjieBinding

    private val viewModel: AiSummaryViewModel by viewModels {
        AiSummaryViewModelFactory(
            appContext = applicationContext,
            aiService = SupabaseAiSummaryService(),
            appUserService = SupabaseAppUserService(),
            ownerUsername = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAiZongjieBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, 0)
            insets
        }

        binding.topBar.title.text = "AI总结"
        binding.topBar.back.setOnClickListener { finish() }
        binding.btnReload.setOnClickListener { viewModel.loadSummary() }

        observeViewModel()
        viewModel.loadSummary()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> renderState(state) }
            }
        }
    }

    private fun renderState(state: AiSummaryUiState) {
        binding.progressBar.visibility = if (state.loading) View.VISIBLE else View.GONE
        binding.btnReload.isEnabled = !state.loading
        binding.layoutContent.visibility = if (state.showContent) View.VISIBLE else View.GONE
        binding.layoutEmpty.visibility = if (state.showEmpty) View.VISIBLE else View.GONE
        if (state.showContent) {
            binding.tvSummaryMonth.text = state.summaryMonth
            binding.tvSummaryTime.text = state.summaryTime
            binding.tvSummaryContent.text = state.summaryContent
        }
        if (state.showEmpty) {
            binding.tvEmpty.text = state.emptyMessage
        }
    }
}
