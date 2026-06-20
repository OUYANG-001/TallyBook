package com.example.tallybook.presentation.feature.budget

import android.content.Intent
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
import androidx.recyclerview.widget.GridLayoutManager
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.databinding.ActivitySelectExpenseCategoryBinding
import kotlinx.coroutines.launch

/**
 * 选择支出分类：仅展示数据库中 isVisible=1 的支出分类。
 */
class SelectExpenseCategoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySelectExpenseCategoryBinding

    private val viewModel: SelectCategoryViewModel by viewModels {
        SelectCategoryViewModelFactory(CategoryRepository(AppDatabase.getInstance(applicationContext)))
    }

    private val adapter = SelectExpenseCategoryAdapter { category ->
        setResult(
            RESULT_OK,
            Intent().apply {
                putExtra(EXTRA_CATEGORY_ID, category.id)
                putExtra(EXTRA_CATEGORY_NAME, category.name)
            }
        )
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySelectExpenseCategoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, 0)
            insets
        }

        binding.back.setOnClickListener { finish() }

        binding.recyclerCategories.layoutManager = GridLayoutManager(this, 5)
        binding.recyclerCategories.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> renderState(state) }
            }
        }
    }

    private fun renderState(state: SelectCategoryUiState) {
        if (state.isEmpty) {
            binding.tvEmpty.visibility = View.VISIBLE
            binding.recyclerCategories.visibility = View.GONE
        } else {
            binding.tvEmpty.visibility = View.GONE
            binding.recyclerCategories.visibility = View.VISIBLE
            adapter.submitList(state.categories)
        }
    }

    companion object {
        const val EXTRA_CATEGORY_ID = "extra_category_id"
        const val EXTRA_CATEGORY_NAME = "extra_category_name"
    }
}
