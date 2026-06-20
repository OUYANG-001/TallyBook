package com.example.tallybook.presentation.feature.category

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.databinding.ActivityFenleiguanliBinding
import kotlinx.coroutines.launch

class CategoryManageActivity : AppCompatActivity() {
    private lateinit var binding: ActivityFenleiguanliBinding

    private val viewModel: CategoryManageViewModel by viewModels {
        val db = AppDatabase.getInstance(applicationContext)
        CategoryManageViewModelFactory(CategoryRepository(db))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityFenleiguanliBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // 顶部由 topBar 自己“吃掉”状态栏高度，这里只处理左右/底部
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, systemBars.top, 0, 0)
            insets
        }

        binding.topBar.title.text = "分类管理"
        binding.topBar.back.setOnClickListener { finish() }

        binding.tabType.addTab(binding.tabType.newTab().setText("支出").setTag(CategoryTypes.EXPENSE))
        binding.tabType.addTab(binding.tabType.newTab().setText("收入").setTag(CategoryTypes.INCOME))

        val adapter = CategoryManageAdapter(emptyList()) { id, visible ->
            viewModel.setVisible(id, visible)
        }
        binding.recyclerCategories.adapter = adapter

        binding.tabType.addOnTabSelectedListener(object :
            com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                val type = tab.tag as? Int ?: CategoryTypes.EXPENSE
                viewModel.setType(type)
            }

            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) = Unit
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) = Unit
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.categories.collect { list ->
                    adapter.submitList(list)
                }
            }
        }
    }
}