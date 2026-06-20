package com.example.tallybook.presentation.feature.autobook

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AutoBookUiState(
    val enabled: Boolean = false
)

sealed class AutoBookUiEffect {
    data class Toast(val message: String, val longDuration: Boolean = false) : AutoBookUiEffect()
    data object RequestTestNotification : AutoBookUiEffect()
}

class AutoBookViewModel(
    private val appContext: Context,
    private val categoryRepository: CategoryRepository,
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val ownerUsername: String
) : ViewModel() {

    private val pref = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(AutoBookUiState(enabled = pref.getBoolean(KEY_ENABLED, false)))
    val uiState: StateFlow<AutoBookUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<AutoBookUiEffect>(extraBufferCapacity = 2)
    val effects: SharedFlow<AutoBookUiEffect> = _effects.asSharedFlow()

    fun setEnabled(enabled: Boolean) {
        pref.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _uiState.update { it.copy(enabled = enabled) }
    }

    fun onTestNotificationClicked() {
        if (!_uiState.value.enabled) {
            viewModelScope.launch {
                _effects.emit(AutoBookUiEffect.Toast("请先开启“启用自动记账”开关"))
            }
            return
        }
        viewModelScope.launch {
            _effects.emit(AutoBookUiEffect.RequestTestNotification)
        }
    }

    fun onTestNotificationSent(simulationText: String = DEFAULT_TEST_TEXT) {
        viewModelScope.launch {
            val ok = simulateAutoBookInsert(simulationText)
            val message = if (ok) {
                "测试通知已发送，并已模拟自动入账成功"
            } else {
                "测试通知已发送，但模拟入账失败（请检查“其他”分类）"
            }
            _effects.emit(AutoBookUiEffect.Toast(message, longDuration = true))
        }
    }

    private suspend fun simulateAutoBookInsert(text: String): Boolean {
        val amount = parseAmount(text) ?: return false
        if (amount <= 0.0) return false
        if (ownerUsername.isBlank()) return false
        val expenseCategories = categoryRepository.getCategoriesSync(1)
        val categoryId = expenseCategories.firstOrNull { it.name == "其他" }?.id
            ?: expenseCategories.firstOrNull()?.id
            ?: return false
        expenseRecordRepository.insertExpenseRecord(
            ExpenseRecord(
                ownerUsername = ownerUsername,
                categoryId = categoryId,
                amountFen = (amount * 100).toLong(),
                timeMillis = System.currentTimeMillis(),
                note = "测试自动记账：$text"
            )
        )
        return true
    }

    private fun parseAmount(text: String): Double? {
        val regex = Regex("(\\d+(?:\\.\\d+)?)\\s*(元|块|rmb|RMB|￥)?")
        return regex.find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    companion object {
        const val PREF_NAME = "auto_book"
        const val KEY_ENABLED = "enabled"
        const val DEFAULT_TEST_TEXT = "今天购物花费100块"
    }
}

class AutoBookViewModelFactory(
    private val appContext: Context,
    private val categoryRepository: CategoryRepository,
    private val expenseRecordRepository: ExpenseRecordRepository,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AutoBookViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AutoBookViewModel(
                appContext.applicationContext,
                categoryRepository,
                expenseRecordRepository,
                ownerUsername
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
