package com.example.tallybook.presentation.feature.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.CategoryTypes
import com.example.tallybook.data.repository.CategoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryManageViewModel(
    private val repository: CategoryRepository
) : ViewModel() {

    private val _type = MutableStateFlow(CategoryTypes.EXPENSE)
    val type: StateFlow<Int> = _type

    val categories = _type.flatMapLatest { t ->
        repository.getAllCategories(t)
    }

    fun setType(newType: Int) {
        _type.value = newType
    }

    fun setVisible(categoryId: Int, visible: Int) {
        viewModelScope.launch {
            repository.setCategoryVisibility(categoryId, visible)
            // 手动触发类型更新，确保Flow重新获取数据
            val currentType = _type.value
            _type.value = currentType
        }
    }
}

class CategoryManageViewModelFactory(
    private val repository: CategoryRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CategoryManageViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return CategoryManageViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

