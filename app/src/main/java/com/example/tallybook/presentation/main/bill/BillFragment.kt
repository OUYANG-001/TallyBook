package com.example.tallybook.presentation.main.bill

import android.app.DatePickerDialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.launch
import java.util.Locale

class BillFragment : Fragment() {

    private val viewModel: BillViewModel by viewModels {
        val ctx = requireContext().applicationContext
        val db = AppDatabase.getInstance(ctx)
        val owner = AuthPrefs.getSavedUsername(requireContext()).orEmpty()
        BillViewModelFactory(
            ExpenseRecordRepository(db),
            CategoryRepository(db),
            owner
        )
    }

    private lateinit var btnExpense: Button
    private lateinit var btnIncome: Button
    private lateinit var btnWeek: Button
    private lateinit var btnMonth: Button
    private lateinit var layoutMonthPicker: View
    private lateinit var btnPrevMonth: ImageView
    private lateinit var btnNextMonth: ImageView
    private lateinit var btnPickMonth: ImageView
    private lateinit var tvSelectedMonth: TextView
    private lateinit var tvChartTitle: TextView
    private lateinit var tvExpenseSummaryLabel: TextView
    private lateinit var tvExpenseSummaryTotal: TextView
    private lateinit var tvExpenseSummaryAvgDay: TextView
    private lateinit var tvPieTitle: TextView
    private lateinit var tvPieHint: TextView
    private lateinit var tvMonthBarHint: TextView
    private lateinit var lineChart: LineTrendChartView
    private lateinit var pieCategoryChart: PieCategoryChartView
    private lateinit var monthCompareBarChart: MonthCompareBarChartView
    private lateinit var recyclerExpenseRank: RecyclerView
    private lateinit var recyclerIncomeRank: RecyclerView

    private val expenseRankAdapter = RankAdapter()
    private val incomeRankAdapter = RankAdapter()

    private val piePalette = listOf(
        0xFF46DCCA.toInt(),
        0xFF397C6D.toInt(),
        0xFFF3C66A.toInt(),
        0xFF7BC6FF.toInt(),
        0xFFC58BFF.toInt(),
        0xFFFF8F8F.toInt(),
        0xFF8ED081.toInt()
    )

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_bill, container, false)
        initViews(view)
        setupRecyclerView()
        setupListeners()
        applyTopInset(view)
        observeViewModel()
        return view
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_SELECTED_MONTH_MILLIS, viewModel.selectedMonthMillisForSave())
        outState.putString(KEY_SELECTED_PERIOD, viewModel.selectedPeriodForSave().name)
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        savedInstanceState ?: return
        val monthMillis = savedInstanceState.getLong(
            KEY_SELECTED_MONTH_MILLIS,
            viewModel.selectedMonthMillisForSave()
        )
        val period = savedInstanceState.getString(KEY_SELECTED_PERIOD)?.let { name ->
            runCatching { BillPeriod.valueOf(name) }.getOrDefault(BillPeriod.MONTH)
        } ?: BillPeriod.MONTH
        viewModel.restoreState(monthMillis, period)
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> renderState(state) }
            }
        }
    }

    private fun renderState(state: BillUiState) {
        styleButton(btnExpense, state.selectedType == BillRecordType.EXPENSE)
        styleButton(btnIncome, state.selectedType == BillRecordType.INCOME)
        styleButton(btnWeek, state.selectedPeriod == BillPeriod.WEEK)
        styleButton(btnMonth, state.selectedPeriod == BillPeriod.MONTH)

        layoutMonthPicker.visibility = if (state.showMonthPicker) View.VISIBLE else View.GONE
        if (state.showMonthPicker) {
            tvSelectedMonth.text = state.selectedMonthLabel
            btnNextMonth.isEnabled = state.nextMonthEnabled
            btnNextMonth.alpha = if (state.nextMonthEnabled) 1f else 0.35f
        }

        tvChartTitle.text = state.chartTitle
        tvPieTitle.text = state.pieTitle

        tvExpenseSummaryLabel.text = state.expenseSummary.label
        tvExpenseSummaryTotal.text = state.expenseSummary.totalText
        tvExpenseSummaryAvgDay.text = state.expenseSummary.avgPerDayText

        lineChart.setData(state.activeChart.labels, state.activeChart.valuesYuan)

        if (state.activePie.isEmpty) {
            pieCategoryChart.setData(emptyList())
            tvPieHint.visibility = View.VISIBLE
            tvPieHint.text = state.activePie.hintText
        } else {
            val slices = state.activePie.slices.map { slice ->
                PieCategoryChartView.Slice(
                    label = slice.label,
                    value = slice.valueFen.toFloat(),
                    color = piePalette[slice.colorIndex % piePalette.size]
                )
            }
            pieCategoryChart.setData(slices)
            tvPieHint.visibility = View.VISIBLE
            tvPieHint.text = state.activePie.hintText
        }

        expenseRankAdapter.submit(state.expenseRankRows)
        incomeRankAdapter.submit(state.incomeRankRows)

        monthCompareBarChart.setData(
            state.monthCompare.items.map { item ->
                MonthCompareBarChartView.Item(
                    label = item.label,
                    incomeYuan = item.incomeYuan,
                    expenseYuan = item.expenseYuan
                )
            }
        )
        tvMonthBarHint.text = state.monthCompare.hintText
    }

    private fun applyTopInset(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val topInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = topInset + dp(8))
            insets
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun initViews(view: View) {
        btnExpense = view.findViewById(R.id.btnExpense)
        btnIncome = view.findViewById(R.id.btnIncome)
        btnWeek = view.findViewById(R.id.btnWeek)
        btnMonth = view.findViewById(R.id.btnMonth)
        layoutMonthPicker = view.findViewById(R.id.layoutMonthPicker)
        btnPrevMonth = view.findViewById(R.id.btnPrevMonth)
        btnNextMonth = view.findViewById(R.id.btnNextMonth)
        btnPickMonth = view.findViewById(R.id.btnPickMonth)
        tvSelectedMonth = view.findViewById(R.id.tvSelectedMonth)
        tvChartTitle = view.findViewById(R.id.tvChartTitle)
        tvExpenseSummaryLabel = view.findViewById(R.id.tvExpenseSummaryLabel)
        tvExpenseSummaryTotal = view.findViewById(R.id.tvExpenseSummaryTotal)
        tvExpenseSummaryAvgDay = view.findViewById(R.id.tvExpenseSummaryAvgDay)
        tvPieTitle = view.findViewById(R.id.tvPieTitle)
        tvPieHint = view.findViewById(R.id.tvPieHint)
        tvMonthBarHint = view.findViewById(R.id.tvMonthBarHint)
        lineChart = view.findViewById(R.id.lineChart)
        pieCategoryChart = view.findViewById(R.id.pieCategoryChart)
        monthCompareBarChart = view.findViewById(R.id.monthCompareBarChart)
        recyclerExpenseRank = view.findViewById(R.id.recyclerExpenseRank)
        recyclerIncomeRank = view.findViewById(R.id.recyclerIncomeRank)

        pieCategoryChart.setOnSliceSelectedListener { selected ->
            if (selected == null) return@setOnSliceSelectedListener
            val type = viewModel.uiState.value.selectedType
            tvPieHint.text = viewModel.pieSelectionHint(
                type = type,
                label = selected.label,
                percent = selected.percent,
                amountYuan = selected.value / 100f
            )
        }
    }

    private fun setupRecyclerView() {
        recyclerExpenseRank.layoutManager = LinearLayoutManager(requireContext())
        recyclerExpenseRank.adapter = expenseRankAdapter
        recyclerIncomeRank.layoutManager = LinearLayoutManager(requireContext())
        recyclerIncomeRank.adapter = incomeRankAdapter
    }

    private fun setupListeners() {
        btnExpense.setOnClickListener { viewModel.onSelectType(BillRecordType.EXPENSE) }
        btnIncome.setOnClickListener { viewModel.onSelectType(BillRecordType.INCOME) }
        btnWeek.setOnClickListener { viewModel.onSelectPeriod(BillPeriod.WEEK) }
        btnMonth.setOnClickListener { viewModel.onSelectPeriod(BillPeriod.MONTH) }
        btnPrevMonth.setOnClickListener { viewModel.onPrevMonth() }
        btnNextMonth.setOnClickListener { viewModel.onNextMonth() }
        tvSelectedMonth.setOnClickListener { showMonthPickerDialog() }
        btnPickMonth.setOnClickListener { showMonthPickerDialog() }
    }

    private fun showMonthPickerDialog() {
        val (year, month) = viewModel.pickerYearMonth()
        DatePickerDialog(
            requireContext(),
            { _, y, m, _ -> viewModel.onMonthPicked(y, m) },
            year,
            month,
            1
        ).show()
    }

    private fun styleButton(button: Button, selected: Boolean) {
        button.backgroundTintList = null
        if (selected) {
            button.setBackgroundResource(R.drawable.toggle_selected_bg)
            button.setTextColor(Color.WHITE)
        } else {
            button.setBackgroundResource(R.drawable.toggle_unselected_bg)
            button.setTextColor(Color.parseColor("#142025"))
        }
    }

    private class RankAdapter : RecyclerView.Adapter<RankAdapter.RankViewHolder>() {
        private var rows: List<BillRankRow> = emptyList()

        fun submit(newRows: List<BillRankRow>) {
            rows = newRows
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RankViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_rank_row, parent, false)
            return RankViewHolder(view)
        }

        override fun onBindViewHolder(holder: RankViewHolder, position: Int) {
            holder.bind(position + 1, rows[position])
        }

        override fun getItemCount(): Int = rows.size

        class RankViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvRankIndex: TextView = itemView.findViewById(R.id.tvRankIndex)
            private val tvCategoryName: TextView = itemView.findViewById(R.id.tvCategoryName)
            private val tvAmount: TextView = itemView.findViewById(R.id.tvAmount)

            fun bind(index: Int, row: BillRankRow) {
                tvRankIndex.text = index.toString()
                tvCategoryName.text = row.categoryName
                tvAmount.text = "¥${String.format(Locale.getDefault(), "%.2f", row.amountFen / 100.0)}"
            }
        }
    }

    companion object {
        private const val KEY_SELECTED_MONTH_MILLIS = "bill_selected_month_millis"
        private const val KEY_SELECTED_PERIOD = "bill_selected_period"
    }
}
