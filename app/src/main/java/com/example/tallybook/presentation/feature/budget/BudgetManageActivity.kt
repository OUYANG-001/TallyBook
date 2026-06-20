package com.example.tallybook.presentation.feature.budget

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.BudgetPeriodTypes
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.databinding.ActivityYusuanguanliBinding
import com.example.tallybook.databinding.DialogAddCategoryBudgetBinding
import kotlinx.coroutines.launch

class BudgetManageActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYusuanguanliBinding

    private val viewModel: BudgetManageViewModel by viewModels {
        val db = AppDatabase.getInstance(applicationContext)
        val owner = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        BudgetManageViewModelFactory(BudgetRepository(db), owner)
    }

    private val listAdapter = CategoryBudgetAdapter()

    private var addBudgetDialogBinding: DialogAddCategoryBudgetBinding? = null
    private var pendingCategoryId: Int? = null

    private val pickCategoryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val id = data.getIntExtra(SelectExpenseCategoryActivity.EXTRA_CATEGORY_ID, -1)
        val name = data.getStringExtra(SelectExpenseCategoryActivity.EXTRA_CATEGORY_NAME).orEmpty()
        if (id > 0) {
            pendingCategoryId = id
            addBudgetDialogBinding?.tvSelectedCategoryName?.text = name
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityYusuanguanliBinding.inflate(layoutInflater)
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

        val spinnerAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            arrayOf("月预算", "周预算")
        )
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.periodSpinner.adapter = spinnerAdapter

        binding.periodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                val type = if (position == 0) BudgetPeriodTypes.MONTH else BudgetPeriodTypes.WEEK
                viewModel.setPeriodType(type)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.tvReset.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("重置预算")
                .setMessage("将清除当前周期下所有已设置的分类预算，确定继续？")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定") { _, _ ->
                    viewModel.resetBudgetsForCurrentPeriod()
                }
                .show()
        }

        binding.recyclerCategoryBudget.adapter = listAdapter

        binding.btnAddCategoryBudget.setOnClickListener {
            showAddBudgetDialog()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.tvRemainingLabel.text = state.remainingLabel
                    binding.tvBudgetLabel.text = state.budgetLabel
                    binding.tvExpenseLabel.text = state.expenseLabel
                    binding.tvRemainingValue.text = state.remainingYuan
                    binding.tvBudgetValue.text = state.totalBudgetYuan
                    binding.tvExpenseValue.text = state.expenseYuan
                    binding.tvRingPercent.text = state.ringPercentText
                    binding.ringRemaining.setRemainingFraction(
                        state.remainingFraction.first,
                        state.remainingFraction.second
                    )
                    listAdapter.submitList(state.rows)
                }
            }
        }
    }

    private fun showAddBudgetDialog() {
        lifecycleScope.launch {
            val visible = viewModel.getVisibleExpenseCategoriesSync()
            if (visible.isEmpty()) {
                Toast.makeText(
                    this@BudgetManageActivity,
                    "暂无可见的支出分类，请在「分类管理」中开启显示",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            pendingCategoryId = null
            val dialogBinding = DialogAddCategoryBudgetBinding.inflate(layoutInflater)
            addBudgetDialogBinding = dialogBinding
            dialogBinding.tvSelectedCategoryName.text = "未选择"

            dialogBinding.btnPickCategory.setOnClickListener {
                pickCategoryLauncher.launch(
                    Intent(this@BudgetManageActivity, SelectExpenseCategoryActivity::class.java)
                )
            }

            val dialog = AlertDialog.Builder(this@BudgetManageActivity)
                .setView(dialogBinding.root)
                .setNegativeButton("取消") { _, _ ->
                    addBudgetDialogBinding = null
                }
                .setPositiveButton("保存", null)
                .create()

            dialog.setOnShowListener {
                val btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                btn.setOnClickListener {
                    val id = pendingCategoryId
                    if (id == null || id <= 0) {
                        Toast.makeText(
                            this@BudgetManageActivity,
                            "请先点击「选择支出分类」",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@setOnClickListener
                    }
                    val yuan = dialogBinding.etAmount.text?.toString().orEmpty()
                    if (yuan.isBlank()) {
                        Toast.makeText(
                            this@BudgetManageActivity,
                            "请输入预算金额",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@setOnClickListener
                    }
                    viewModel.addOrUpdateCategoryBudget(id, yuan)
                    addBudgetDialogBinding = null
                    dialog.dismiss()
                }
            }

            dialog.setOnDismissListener {
                addBudgetDialogBinding = null
            }

            dialog.show()
            dialog.window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.92f).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }
}
