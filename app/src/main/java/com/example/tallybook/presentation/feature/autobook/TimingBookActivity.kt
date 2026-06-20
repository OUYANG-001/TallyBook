package com.example.tallybook.presentation.feature.autobook

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.repository.AutoBookRuleRepository
import com.example.tallybook.data.repository.CategoryRepository
import kotlinx.coroutines.launch

class TimingBookActivity : AppCompatActivity() {
    private lateinit var btnIncomeType: Button
    private lateinit var btnExpenseType: Button
    private lateinit var spPeriod: Spinner
    private lateinit var spCategory: Spinner
    private lateinit var etAmount: EditText
    private lateinit var etNote: EditText
    private lateinit var btnAddRule: Button
    private lateinit var recyclerRules: RecyclerView
    private lateinit var ivBack: ImageView

    private val viewModel: TimingBookViewModel by viewModels {
        val db = AppDatabase.getInstance(applicationContext)
        TimingBookViewModelFactory(CategoryRepository(db), AutoBookRuleRepository(db))
    }

    private val ruleAdapter = AutoBookRuleAdapter { rule -> viewModel.deleteRule(rule.id) }
    private var suppressPeriodSelection = false
    private var suppressCategorySelection = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_timingjizhang)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            findViewById<View>(R.id.topBar).setPadding(0, systemBars.top, 0, 0)
            insets
        }

        initViews()
        setupPeriodSpinner()
        setupRecyclerView()
        setupListeners()
        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state -> renderState(state) }
                }
                launch {
                    viewModel.effects.collect { effect -> handleEffect(effect) }
                }
            }
        }
    }

    private fun renderState(state: TimingBookUiState) {
        updateTypeButtons(state.recordType)
        if (spPeriod.selectedItemPosition != state.periodTypeIndex) {
            suppressPeriodSelection = true
            spPeriod.setSelection(state.periodTypeIndex)
            suppressPeriodSelection = false
        }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, state.categoryLabels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spCategory.adapter = adapter
        if (spCategory.selectedItemPosition != state.selectedCategoryIndex) {
            suppressCategorySelection = true
            spCategory.setSelection(state.selectedCategoryIndex)
            suppressCategorySelection = false
        }
        ruleAdapter.submit(state.rules)
    }

    private fun handleEffect(effect: TimingBookUiEffect) {
        when (effect) {
            is TimingBookUiEffect.Toast -> {
                Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
            }
            TimingBookUiEffect.ClearForm -> {
                etAmount.text?.clear()
                etNote.text?.clear()
            }
        }
    }

    private fun initViews() {
        btnIncomeType = findViewById(R.id.btnIncomeType)
        btnExpenseType = findViewById(R.id.btnExpenseType)
        spPeriod = findViewById(R.id.spPeriod)
        spCategory = findViewById(R.id.spCategory)
        etAmount = findViewById(R.id.etAmount)
        etNote = findViewById(R.id.etNote)
        btnAddRule = findViewById(R.id.btnAddRule)
        recyclerRules = findViewById(R.id.recyclerRules)
        ivBack = findViewById(R.id.ivBack)
    }

    private fun setupPeriodSpinner() {
        val periodLabels = listOf("每天定时记账", "每周定时记账", "每月定时记账")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, periodLabels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spPeriod.adapter = adapter
        spPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressPeriodSelection) return
                viewModel.setPeriodTypeIndex(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        spCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressCategorySelection) return
                viewModel.selectCategoryIndex(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupRecyclerView() {
        recyclerRules.layoutManager = LinearLayoutManager(this)
        recyclerRules.adapter = ruleAdapter
    }

    private fun setupListeners() {
        ivBack.setOnClickListener { finish() }
        btnIncomeType.setOnClickListener { viewModel.setRecordType(0) }
        btnExpenseType.setOnClickListener { viewModel.setRecordType(1) }
        btnAddRule.setOnClickListener {
            viewModel.addRule(
                amountStr = etAmount.text?.toString().orEmpty(),
                note = etNote.text?.toString().orEmpty()
            )
        }
    }

    private fun updateTypeButtons(currentType: Int) {
        val unselectedTextColor = Color.parseColor("#142025")
        btnIncomeType.backgroundTintList = null
        btnExpenseType.backgroundTintList = null
        if (currentType == 0) {
            btnIncomeType.setBackgroundResource(R.drawable.bg_auto_type_selected)
            btnIncomeType.setTextColor(Color.WHITE)
            btnExpenseType.setBackgroundResource(R.drawable.bg_auto_type_unselected)
            btnExpenseType.setTextColor(unselectedTextColor)
        } else {
            btnExpenseType.setBackgroundResource(R.drawable.bg_auto_type_selected)
            btnExpenseType.setTextColor(Color.WHITE)
            btnIncomeType.setBackgroundResource(R.drawable.bg_auto_type_unselected)
            btnIncomeType.setTextColor(unselectedTextColor)
        }
    }
}
