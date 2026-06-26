package com.example.tallybook.presentation.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.tallybook.utils.AbnormalExpensePrefs
import com.example.tallybook.utils.TodayDashboardController
import com.example.tallybook.utils.TodayDashboardPrefs

data class MoreSettingsUiState(
    val abnormalAlertEnabled: Boolean = false,
    val robustMedianMadEnabled: Boolean = false,
    val budgetThresholdPercentText: String = "10",
    val todayDashboardEnabled: Boolean = false
)

class MoreSettingsViewModel(
    private val appContext: Context
) : ViewModel() {

    fun loadState(): MoreSettingsUiState {
        val enabled = AbnormalExpensePrefs.isEnabled(appContext)
        return MoreSettingsUiState(
            abnormalAlertEnabled = enabled,
            robustMedianMadEnabled = if (enabled) {
                AbnormalExpensePrefs.isRobustMedianMadEnabled(appContext)
            } else {
                false
            },
            budgetThresholdPercentText = AbnormalExpensePrefs.getBudgetThresholdPercent(appContext).toString(),
            todayDashboardEnabled = TodayDashboardPrefs.isEnabled(appContext)
        )
    }

    fun setAbnormalAlertEnabled(enabled: Boolean): MoreSettingsUiState {
        AbnormalExpensePrefs.setEnabled(appContext, enabled)
        return loadState()
    }

    fun setRobustMedianMadEnabled(enabled: Boolean): MoreSettingsUiState {
        if (!AbnormalExpensePrefs.isEnabled(appContext)) return loadState()
        AbnormalExpensePrefs.setRobustMedianMadEnabled(appContext, enabled)
        return loadState()
    }

    fun setBudgetThresholdPercent(input: String): MoreSettingsUiState? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val parsed = trimmed.toIntOrNull() ?: return null
        AbnormalExpensePrefs.setBudgetThresholdPercent(appContext, parsed)
        return loadState()
    }

    fun setTodayDashboardEnabled(enabled: Boolean): MoreSettingsUiState {
        TodayDashboardController.setEnabled(appContext, enabled)
        return loadState()
    }
}

class MoreSettingsViewModelFactory(
    private val appContext: Context
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MoreSettingsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MoreSettingsViewModel(appContext.applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
