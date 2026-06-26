package com.example.tallybook.presentation.feature.autobook

import android.app.TimePickerDialog
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import com.example.tallybook.R

data class TimingBookScheduleInput(
    val triggerHour: Int = 8,
    val triggerMinute: Int = 0,
    val dayOfWeek: Int = 1,
    val dayOfMonth: Int = 1
)

class TimingBookScheduleFieldBinder(
    private val activity: AppCompatActivity,
    root: View
) {
    private val btnPickTriggerTime: Button = root.findViewById(R.id.btnPickTriggerTime)
    private val layoutWeeklyDay: LinearLayout = root.findViewById(R.id.layoutWeeklyDay)
    private val layoutMonthlyDay: LinearLayout = root.findViewById(R.id.layoutMonthlyDay)
    private val spDayOfWeek: Spinner = root.findViewById(R.id.spDayOfWeek)
    private val spDayOfMonth: Spinner = root.findViewById(R.id.spDayOfMonth)

    private var triggerHour = 8
    private var triggerMinute = 0

    private val weekLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val monthLabels = (1..28).map { "每月${it}日" }

    init {
        setupWeekSpinner()
        setupMonthSpinner()
        updateTimeButton()
        btnPickTriggerTime.setOnClickListener { showTimePicker() }
    }

    fun updatePeriodTypeIndex(periodTypeIndex: Int) {
        layoutWeeklyDay.visibility = if (periodTypeIndex == 1) View.VISIBLE else View.GONE
        layoutMonthlyDay.visibility = if (periodTypeIndex == 2) View.VISIBLE else View.GONE
    }

    fun currentInput(): TimingBookScheduleInput {
        val dayOfWeek = spDayOfWeek.selectedItemPosition.coerceIn(0, 6) + 1
        val dayOfMonth = spDayOfMonth.selectedItemPosition.coerceIn(0, 27) + 1
        return TimingBookScheduleInput(
            triggerHour = triggerHour,
            triggerMinute = triggerMinute,
            dayOfWeek = dayOfWeek,
            dayOfMonth = dayOfMonth
        )
    }

    fun resetToDefault() {
        triggerHour = 8
        triggerMinute = 0
        updateTimeButton()
        spDayOfWeek.setSelection(0)
        spDayOfMonth.setSelection(0)
    }

    private fun setupWeekSpinner() {
        val adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_item, weekLabels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spDayOfWeek.adapter = adapter
    }

    private fun setupMonthSpinner() {
        val adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_item, monthLabels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spDayOfMonth.adapter = adapter
    }

    private fun showTimePicker() {
        TimePickerDialog(
            activity,
            { _, hour, minute ->
                triggerHour = hour
                triggerMinute = minute
                updateTimeButton()
            },
            triggerHour,
            triggerMinute,
            true
        ).show()
    }

    private fun updateTimeButton() {
        btnPickTriggerTime.text = TimingBookScheduleFormatter.formatTime(triggerHour, triggerMinute)
    }
}
