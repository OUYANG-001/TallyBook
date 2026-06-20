package com.example.tallybook.presentation.feature.autobook

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.Switch
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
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
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.launch

class SmartBookActivity : AppCompatActivity() {
    private lateinit var btnGoTiming: View
    private lateinit var btnGoAuto: View
    private lateinit var timingContent: View
    private lateinit var autoContent: View
    private lateinit var ivBack: ImageView

    private lateinit var btnIncomeType: Button
    private lateinit var btnExpenseType: Button
    private lateinit var spPeriod: Spinner
    private lateinit var spCategory: Spinner
    private lateinit var etAmount: EditText
    private lateinit var etNote: EditText
    private lateinit var btnAddRule: Button
    private lateinit var recyclerRules: RecyclerView

    private lateinit var switchAutoBook: Switch
    private lateinit var btnOpenPermission: View
    private lateinit var btnSendTestNotification: View

    private val db by lazy { AppDatabase.getInstance(applicationContext) }
    private val timingViewModel: TimingBookViewModel by viewModels {
        TimingBookViewModelFactory(CategoryRepository(db), AutoBookRuleRepository(db))
    }
    private val autoBookViewModel: AutoBookViewModel by viewModels {
        AutoBookViewModelFactory(
            appContext = applicationContext,
            categoryRepository = CategoryRepository(db),
            expenseRecordRepository = ExpenseRecordRepository(db),
            ownerUsername = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        )
    }

    private val ruleAdapter = AutoBookRuleAdapter { rule -> timingViewModel.deleteRule(rule.id) }
    private var suppressPeriodSelection = false
    private var suppressCategorySelection = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_dingshijizhang)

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
        observeViewModels()
        showTiming()
    }

    private fun observeViewModels() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    timingViewModel.uiState.collect { state -> renderTimingState(state) }
                }
                launch {
                    timingViewModel.effects.collect { effect -> handleTimingEffect(effect) }
                }
                launch {
                    autoBookViewModel.uiState.collect { state ->
                        if (switchAutoBook.isChecked != state.enabled) {
                            switchAutoBook.isChecked = state.enabled
                        }
                    }
                }
                launch {
                    autoBookViewModel.effects.collect { effect -> handleAutoBookEffect(effect) }
                }
            }
        }
    }

    private fun renderTimingState(state: TimingBookUiState) {
        updateTypeButtons(state.recordType)
        if (spPeriod.selectedItemPosition != state.periodTypeIndex) {
            suppressPeriodSelection = true
            spPeriod.setSelection(state.periodTypeIndex)
            suppressPeriodSelection = false
        }
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            state.categoryLabels
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spCategory.adapter = adapter
        if (spCategory.selectedItemPosition != state.selectedCategoryIndex) {
            suppressCategorySelection = true
            spCategory.setSelection(state.selectedCategoryIndex)
            suppressCategorySelection = false
        }
        ruleAdapter.submit(state.rules)
    }

    private fun handleTimingEffect(effect: TimingBookUiEffect) {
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

    private fun handleAutoBookEffect(effect: AutoBookUiEffect) {
        when (effect) {
            is AutoBookUiEffect.Toast -> {
                Toast.makeText(
                    this,
                    effect.message,
                    if (effect.longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                ).show()
            }
            AutoBookUiEffect.RequestTestNotification -> {
                sendAutoBookTestNotification()
            }
        }
    }

    private fun initViews() {
        btnGoTiming = findViewById(R.id.btnGoTiming)
        btnGoAuto = findViewById(R.id.btnGoAuto)
        timingContent = findViewById(R.id.timingContent)
        autoContent = findViewById(R.id.autoContent)
        ivBack = findViewById(R.id.ivBack)

        btnIncomeType = findViewById(R.id.btnIncomeType)
        btnExpenseType = findViewById(R.id.btnExpenseType)
        spPeriod = findViewById(R.id.spPeriod)
        spCategory = findViewById(R.id.spCategory)
        etAmount = findViewById(R.id.etAmount)
        etNote = findViewById(R.id.etNote)
        btnAddRule = findViewById(R.id.btnAddRule)
        recyclerRules = findViewById(R.id.recyclerRules)

        switchAutoBook = findViewById(R.id.switchAutoBook)
        btnOpenPermission = findViewById(R.id.btnOpenPermission)
        btnSendTestNotification = findViewById(R.id.btnSendTestNotification)
    }

    private fun setupListeners() {
        ivBack.setOnClickListener { finish() }
        btnGoTiming.setOnClickListener { showTiming() }
        btnGoAuto.setOnClickListener { showAuto() }
        btnIncomeType.setOnClickListener { timingViewModel.setRecordType(0) }
        btnExpenseType.setOnClickListener { timingViewModel.setRecordType(1) }
        btnAddRule.setOnClickListener {
            timingViewModel.addRule(
                amountStr = etAmount.text?.toString().orEmpty(),
                note = etNote.text?.toString().orEmpty()
            )
        }
        switchAutoBook.setOnCheckedChangeListener { _, checked ->
            autoBookViewModel.setEnabled(checked)
        }
        btnOpenPermission.setOnClickListener {
            startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btnSendTestNotification.setOnClickListener {
            autoBookViewModel.onTestNotificationClicked()
        }
    }

    private fun showTiming() {
        timingContent.visibility = View.VISIBLE
        autoContent.visibility = View.GONE
        (btnGoTiming as Button).setTextColor(Color.WHITE)
        (btnGoAuto as Button).setTextColor(Color.parseColor("#142025"))
        (btnGoTiming as Button).backgroundTintList = null
        (btnGoAuto as Button).backgroundTintList = null
        (btnGoTiming as Button).setBackgroundResource(R.drawable.bg_auto_type_selected)
        (btnGoAuto as Button).setBackgroundResource(R.drawable.bg_auto_type_unselected)
    }

    private fun showAuto() {
        timingContent.visibility = View.GONE
        autoContent.visibility = View.VISIBLE
        (btnGoAuto as Button).setTextColor(Color.WHITE)
        (btnGoTiming as Button).setTextColor(Color.parseColor("#142025"))
        (btnGoTiming as Button).backgroundTintList = null
        (btnGoAuto as Button).backgroundTintList = null
        (btnGoAuto as Button).setBackgroundResource(R.drawable.bg_auto_type_selected)
        (btnGoTiming as Button).setBackgroundResource(R.drawable.bg_auto_type_unselected)
    }

    private fun setupPeriodSpinner() {
        val periodLabels = listOf("每天定时记账", "每周定时记账", "每月定时记账")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, periodLabels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spPeriod.adapter = adapter
        spPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressPeriodSelection) return
                timingViewModel.setPeriodTypeIndex(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        spCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressCategorySelection) return
                timingViewModel.selectCategoryIndex(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupRecyclerView() {
        recyclerRules.layoutManager = LinearLayoutManager(this)
        recyclerRules.adapter = ruleAdapter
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

    private fun sendAutoBookTestNotification() {
        val channelId = "auto_book_test_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId,
                "自动记账测试通知",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val text = AutoBookViewModel.DEFAULT_TEST_TEXT
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("测试通知")
            .setContentText(text)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(this).notify(10086, notification)
        autoBookViewModel.onTestNotificationSent(text)
    }
}
