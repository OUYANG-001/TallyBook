package com.example.tallybook.presentation.main.home

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.remote.SupabaseCloudRecordService
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.presentation.feature.budget.BudgetRingView
import com.example.tallybook.presentation.main.MainActivity
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HomeFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels {
        val ctx = requireContext().applicationContext
        val db = AppDatabase.getInstance(ctx)
        val owner = AuthPrefs.getSavedUsername(requireContext()).orEmpty()
        HomeViewModelFactory(
            ExpenseRecordRepository(db),
            CategoryRepository(db),
            BudgetRepository(db),
            SupabaseCloudRecordService(ctx),
            owner
        )
    }

    private lateinit var welcomeText: TextView
    private lateinit var dateText: TextView
    private lateinit var budgetBalance: TextView
    private lateinit var budgetRing: BudgetRingView
    private lateinit var budgetRingPercent: TextView
    private lateinit var monthlyIncome: TextView
    private lateinit var monthlyExpense: TextView
    private lateinit var currentMonth: TextView
    private lateinit var billRecyclerView: RecyclerView

    private val headerDateFormat = SimpleDateFormat("yyyy年MM月dd日", Locale.getDefault())
    private var billAdapter: BillAdapter? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_home, container, false)
        welcomeText = view.findViewById(R.id.welcomeText)
        dateText = view.findViewById(R.id.dateText)
        budgetBalance = view.findViewById(R.id.budgetBalance)
        budgetRing = view.findViewById(R.id.budgetRing)
        budgetRingPercent = view.findViewById(R.id.budgetRingPercent)
        monthlyIncome = view.findViewById(R.id.monthlyIncome)
        monthlyExpense = view.findViewById(R.id.monthlyExpense)
        currentMonth = view.findViewById(R.id.currentMonth)
        billRecyclerView = view.findViewById(R.id.billRecyclerView)

        dateText.text = headerDateFormat.format(Date())
        setupRecyclerView()
        setupListeners(view)
        observeViewModel()
        return view
    }

    override fun onResume() {
        super.onResume()
        (activity as? MainActivity)?.requestCloudSyncNow {
            viewModel.refreshStatistics()
        }
    }

    private fun setupRecyclerView() {
        billRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        billAdapter = BillAdapter(
            groupedBills = emptyMap(),
            categoryMap = emptyMap(),
            onEditBill = { showEditBillDialog(it) },
            onDeleteBill = { viewModel.deleteBill(it) }
        )
        billRecyclerView.adapter = billAdapter
        billRecyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    billAdapter?.collapseExpanded()
                }
                return false
            }
        })
    }

    private fun setupListeners(view: View) {
        view.findViewById<ImageView>(R.id.prevMonth).setOnClickListener { viewModel.onPrevMonth() }
        view.findViewById<ImageView>(R.id.nextMonth).setOnClickListener { viewModel.onNextMonth() }
        view.findViewById<ImageView>(R.id.calendarIcon).setOnClickListener { showDatePicker() }
        view.findViewById<View>(R.id.btnCloudSync).setOnClickListener {
            (activity as? MainActivity)?.requestCloudSyncNow {
                viewModel.refreshStatistics()
            }
        }
    }

    private fun showDatePicker() {
        val cal = viewModel.pickerInitCalendar()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day -> viewModel.onDatePicked(year, month, day) },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> renderState(state) }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.requestCloudSync.collect { event ->
                    event?.getContentIfNotHandled()?.let {
                        (activity as? MainActivity)?.requestCloudSync()
                    }
                }
            }
        }
    }

    private fun renderState(state: HomeUiState) {
        currentMonth.text = state.monthOrDayLabel
        budgetBalance.text = state.stats.balanceText
        monthlyIncome.text = state.stats.incomeText
        monthlyExpense.text = state.stats.expenseText
        budgetRing.setRemainingFraction(state.stats.ringRemaining, state.stats.ringBudget)
        budgetRingPercent.text = state.stats.ringPercentText
        billAdapter?.updateData(state.groupedBills, state.categoryMap)
    }

    private fun showEditBillDialog(bill: ExpenseRecord) {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_edit_bill, null, false)
        val inputAmount = dialogView.findViewById<EditText>(R.id.etEditAmount)
        val noteInput = dialogView.findViewById<EditText>(R.id.etEditNote)
        inputAmount.setText(String.format(Locale.getDefault(), "%.2f", bill.amountFen / 100.0))
        noteInput.setText(bill.note)

        AlertDialog.Builder(requireContext())
            .setTitle("修改账单")
            .setView(dialogView)
            .setPositiveButton("保存") { _, _ ->
                val amountYuan = inputAmount.text?.toString()?.toDoubleOrNull() ?: 0.0
                val note = noteInput.text?.toString().orEmpty()
                viewModel.updateBill(bill, amountYuan, note)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private class BillAdapter(
        private var groupedBills: Map<Long, List<ExpenseRecord>>,
        private var categoryMap: Map<Int, Category>,
        private val onEditBill: (ExpenseRecord) -> Unit,
        private val onDeleteBill: (ExpenseRecord) -> Unit
    ) : RecyclerView.Adapter<BillAdapter.DayViewHolder>() {

        private val dayFormat = SimpleDateFormat("yyyy年MM月dd日", Locale.getDefault())

        private var expandedHolder: DayViewHolder? = null
        private var expandedBillView: View? = null
        private var sortedDayKeys: List<Long> = emptyList()

        fun updateData(newGrouped: Map<Long, List<ExpenseRecord>>, newCategoryMap: Map<Int, Category>) {
            groupedBills = newGrouped
            categoryMap = newCategoryMap
            sortedDayKeys = newGrouped.keys.sortedDescending()
            collapseExpanded()
            notifyDataSetChanged()
        }

        fun collapseExpanded() {
            expandedBillView?.let { view ->
                view.findViewById<View>(R.id.contentContainer)?.translationX = 0f
            }
            expandedHolder = null
            expandedBillView = null
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DayViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_bill, parent, false)
            return DayViewHolder(view)
        }

        override fun getItemCount(): Int = sortedDayKeys.size

        override fun onBindViewHolder(holder: DayViewHolder, position: Int) {
            val dayKey = sortedDayKeys[position]
            val bills = groupedBills[dayKey].orEmpty()
            holder.bind(dayKey, bills)
        }

        inner class DayViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val dateTitle: TextView = itemView.findViewById(R.id.dateTitle)
            private val billList: LinearLayout = itemView.findViewById(R.id.billList)

            fun bind(dayKey: Long, bills: List<ExpenseRecord>) {
                dateTitle.text = dayFormat.format(Date(dayKey))
                billList.removeAllViews()
                bills.forEach { bill -> billList.addView(buildBillItemView(bill)) }
            }

            private fun buildBillItemView(bill: ExpenseRecord): View {
                val billItemView = LayoutInflater.from(itemView.context)
                    .inflate(R.layout.item_bill_item, billList, false)
                val category = categoryMap[bill.categoryId]
                val categoryIcon = billItemView.findViewById<TextView>(R.id.categoryIcon)
                val categoryName = billItemView.findViewById<TextView>(R.id.categoryName)
                val billNote = billItemView.findViewById<TextView>(R.id.billNote)
                val billAmount = billItemView.findViewById<TextView>(R.id.billAmount)
                val contentContainer = billItemView.findViewById<View>(R.id.contentContainer)
                val btnEdit = billItemView.findViewById<TextView>(R.id.btnEdit)
                val btnDelete = billItemView.findViewById<TextView>(R.id.btnDelete)

                categoryIcon.text = category?.icon.orEmpty()
                categoryName.text = category?.name ?: "未知分类"
                billNote.text = bill.note.ifBlank { "无备注" }
                val prefix = if (category?.type == 0) "+" else "-"
                billAmount.text = "$prefix¥${String.format(Locale.getDefault(), "%.2f", bill.amountFen / 100.0)}"

                val actionWidth = 96f * billItemView.resources.displayMetrics.density
                btnEdit.setOnClickListener {
                    collapseExpanded()
                    onEditBill(bill)
                }
                btnDelete.setOnClickListener {
                    collapseExpanded()
                    onDeleteBill(bill)
                }

                contentContainer.setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            if (expandedBillView != null && expandedBillView != billItemView) {
                                collapseExpanded()
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val tx = event.rawX - event.x - contentContainer.left
                            val clamped = tx.coerceIn(-actionWidth, 0f)
                            contentContainer.translationX = clamped
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            val open = contentContainer.translationX < -actionWidth / 2f
                            contentContainer.translationX = if (open) -actionWidth else 0f
                            if (open) {
                                expandedHolder = this
                                expandedBillView = billItemView
                            } else if (expandedBillView == billItemView) {
                                expandedHolder = null
                                expandedBillView = null
                            }
                            true
                        }
                        else -> false
                    }
                }
                return billItemView
            }
        }
    }
}
