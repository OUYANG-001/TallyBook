package com.example.tallybook.presentation.feature.settings



import android.Manifest

import android.content.pm.PackageManager

import android.os.Build

import android.os.Bundle

import androidx.activity.enableEdgeToEdge

import androidx.activity.result.contract.ActivityResultContracts

import androidx.activity.viewModels

import androidx.appcompat.app.AppCompatActivity

import androidx.core.content.ContextCompat

import androidx.core.view.ViewCompat

import androidx.core.view.WindowInsetsCompat

import androidx.core.widget.doAfterTextChanged

import com.example.tallybook.databinding.ActivityGengduoshezhiBinding



class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGengduoshezhiBinding



    private val viewModel: MoreSettingsViewModel by viewModels {

        MoreSettingsViewModelFactory(applicationContext)

    }



    private var suppressTodayDashboardSwitchCallback = false

    private var pendingEnableTodayDashboard = false



    private val notificationPermissionLauncher = registerForActivityResult(

        ActivityResultContracts.RequestPermission()

    ) { granted ->

        if (granted && pendingEnableTodayDashboard) {

            pendingEnableTodayDashboard = false

            renderState(viewModel.setTodayDashboardEnabled(true))

        } else {

            pendingEnableTodayDashboard = false

            updateTodayDashboardSwitch(false)

        }

    }



    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        binding = ActivityGengduoshezhiBinding.inflate(layoutInflater)

        setContentView(binding.root)



        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->

            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)

            insets

        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar.root) { v, insets ->

            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            v.setPadding(0, bars.top, 0, 0)

            insets

        }



        binding.topBar.title.text = "更多设置"

        binding.topBar.back.setOnClickListener { finish() }



        renderState(viewModel.loadState())



        binding.switchAbnormalAlert.setOnCheckedChangeListener { _, checked ->

            renderState(viewModel.setAbnormalAlertEnabled(checked))

        }



        binding.switchRobustMedianMad.setOnCheckedChangeListener { _, checked ->

            renderState(viewModel.setRobustMedianMadEnabled(checked))

        }



        binding.etBudgetThresholdPercent.doAfterTextChanged { editable ->

            viewModel.setBudgetThresholdPercent(editable?.toString().orEmpty())?.let { renderState(it) }

        }



        binding.switchTodayDashboard.setOnCheckedChangeListener { _, checked ->

            if (suppressTodayDashboardSwitchCallback) return@setOnCheckedChangeListener

            if (checked) {

                if (!hasNotificationPermission()) {

                    pendingEnableTodayDashboard = true

                    updateTodayDashboardSwitch(false)

                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)

                    return@setOnCheckedChangeListener

                }

            }

            renderState(viewModel.setTodayDashboardEnabled(checked))

        }

    }



    private fun renderState(state: MoreSettingsUiState) {

        if (binding.switchAbnormalAlert.isChecked != state.abnormalAlertEnabled) {

            binding.switchAbnormalAlert.isChecked = state.abnormalAlertEnabled

        }

        binding.switchRobustMedianMad.isEnabled = state.abnormalAlertEnabled

        if (binding.switchRobustMedianMad.isChecked != state.robustMedianMadEnabled) {

            binding.switchRobustMedianMad.isChecked = state.robustMedianMadEnabled

        }

        val currentText = binding.etBudgetThresholdPercent.text?.toString().orEmpty()

        if (currentText != state.budgetThresholdPercentText) {

            binding.etBudgetThresholdPercent.setText(state.budgetThresholdPercentText)

        }

        updateTodayDashboardSwitch(state.todayDashboardEnabled)

    }



    private fun updateTodayDashboardSwitch(checked: Boolean) {

        if (binding.switchTodayDashboard.isChecked == checked) return

        suppressTodayDashboardSwitchCallback = true

        binding.switchTodayDashboard.isChecked = checked

        suppressTodayDashboardSwitchCallback = false

    }



    private fun hasNotificationPermission(): Boolean {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true

        return ContextCompat.checkSelfPermission(

            this,

            Manifest.permission.POST_NOTIFICATIONS

        ) == PackageManager.PERMISSION_GRANTED

    }

}

