package com.example.tallybook.presentation.feature.billmanage

import android.app.DatePickerDialog
import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.BillExcelIo
import kotlinx.coroutines.launch

class BillManageActivity : AppCompatActivity() {
    private lateinit var ivBack: ImageView
    private lateinit var tvStartDate: TextView
    private lateinit var tvEndDate: TextView
    private lateinit var spTypeFilter: Spinner

    private val viewModel: BillManageViewModel by viewModels {
        val db = AppDatabase.getInstance(applicationContext)
        BillManageViewModelFactory(
            expenseRecordRepository = ExpenseRecordRepository(db),
            categoryRepository = CategoryRepository(db),
            ownerUsername = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        )
    }

    private var pendingExportFilename: String? = null

    private val createDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument(BillExcelIo.MIME_XLSX)
    ) { uri ->
        if (uri != null) writeExportToUri(uri)
    }

    private val openDocLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readAndImport(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_zhangdanguanli)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            findViewById<View>(R.id.topBar).setPadding(0, bars.top, 0, 0)
            insets
        }

        initViews()
        setupTypeSpinner()
        setupListeners()
        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        tvStartDate.text = state.startDateText
                        tvEndDate.text = state.endDateText
                        if (spTypeFilter.selectedItemPosition != state.typeFilterIndex) {
                            spTypeFilter.setSelection(state.typeFilterIndex)
                        }
                    }
                }
                launch {
                    viewModel.effects.collect { effect -> handleEffect(effect) }
                }
            }
        }
    }

    private fun handleEffect(effect: BillManageUiEffect) {
        when (effect) {
            is BillManageUiEffect.Toast -> {
                Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
            }
            is BillManageUiEffect.RequestExportConfirm -> {
                AlertDialog.Builder(this)
                    .setTitle("确认导出")
                    .setMessage("预计导出 ${effect.count} 条账单，是否继续？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("继续") { _, _ ->
                        pendingExportFilename = effect.suggestedFilename
                        viewModel.onExportConfirmed()
                    }
                    .show()
            }
            is BillManageUiEffect.ExportReady -> {
                val filename = pendingExportFilename
                    ?: "${BillExcelIo.EXPORT_FILE_PREFIX}${System.currentTimeMillis()}${BillExcelIo.EXPORT_FILE_EXT}"
                pendingExportContext = effect.context
                createDocLauncher.launch(filename)
            }
            is BillManageUiEffect.ImportFinished -> {
                val summary = "导入完成：成功 ${effect.result.imported} 条，失败 ${effect.result.failures.size} 条"
                val failed = effect.result.failures
                if (failed.isEmpty()) {
                    Toast.makeText(this, summary, Toast.LENGTH_SHORT).show()
                } else {
                    val detailText = failed.take(10).joinToString("\n")
                    val suffix = if (failed.size > 10) "\n\n仅显示前10条，请检查源文件。" else ""
                    AlertDialog.Builder(this)
                        .setTitle("导入结果")
                        .setMessage("$summary\n\n失败明细：\n$detailText$suffix")
                        .setPositiveButton("知道了", null)
                        .show()
                }
            }
        }
    }

    private var pendingExportContext: BillExportContext? = null

    private fun initViews() {
        ivBack = findViewById(R.id.ivBack)
        tvStartDate = findViewById(R.id.tvStartDate)
        tvEndDate = findViewById(R.id.tvEndDate)
        spTypeFilter = findViewById(R.id.spTypeFilter)
    }

    private fun setupTypeSpinner() {
        val options = listOf("全部账单", "仅收入", "仅支出")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, options)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spTypeFilter.adapter = adapter
        spTypeFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                viewModel.setTypeFilterIndex(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupListeners() {
        ivBack.setOnClickListener { finish() }
        tvStartDate.setOnClickListener { pickDate(true) }
        tvEndDate.setOnClickListener { pickDate(false) }
        findViewById<View>(R.id.btnExport).setOnClickListener {
            viewModel.onExportClicked()
        }
        findViewById<View>(R.id.btnImport).setOnClickListener {
            openDocLauncher.launch(
                arrayOf(
                    BillExcelIo.MIME_XLSX,
                    "application/vnd.ms-excel",
                    "text/html",
                    "text/plain",
                    "application/octet-stream"
                )
            )
        }
    }

    private fun pickDate(isStart: Boolean) {
        val (year, month, day) = viewModel.pickerDate(isStart)
        DatePickerDialog(
            this,
            { _, y, m, d ->
                if (isStart) viewModel.setStartDate(y, m, d) else viewModel.setEndDate(y, m, d)
            },
            year, month, day
        ).show()
    }

    private fun writeExportToUri(uri: Uri) {
        val ctx = pendingExportContext
        if (ctx == null) {
            viewModel.onExportWriteFailed("导出数据未就绪")
            return
        }
        lifecycleScope.launch {
            runCatching {
                contentResolver.openOutputStream(uri)?.use { output ->
                    BillExcelIo.writeXlsx(
                        output,
                        ctx.records,
                        ctx.categoryNameById,
                        ctx.categoryTypeById
                    )
                    output.flush()
                } ?: error("无法写入文件")
                ctx.records.size
            }.onSuccess { count ->
                pendingExportContext = null
                viewModel.onExportWritten(count)
            }.onFailure {
                pendingExportContext = null
                viewModel.onExportWriteFailed(it.message ?: "未知错误")
            }
        }
    }

    private fun readAndImport(uri: Uri) {
        lifecycleScope.launch {
            runCatching {
                contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("无法读取文件")
            }.onSuccess { bytes ->
                viewModel.importFromBytes(bytes)
            }.onFailure {
                Toast.makeText(this@BillManageActivity, "导入失败：${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
