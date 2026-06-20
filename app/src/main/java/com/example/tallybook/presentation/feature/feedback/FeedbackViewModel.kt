package com.example.tallybook.presentation.feature.feedback

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.remote.SupabaseFeedbackService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedbackUiState(
    val submitting: Boolean = false,
    val hintText: String = "最多上传 5 张图片。"
)

sealed class FeedbackUiEffect {
    data class ValidationError(val message: String) : FeedbackUiEffect()
    data object SubmitSuccess : FeedbackUiEffect()
    data class SubmitFailed(val message: String) : FeedbackUiEffect()
}

class FeedbackViewModel(
    private val feedbackService: SupabaseFeedbackService,
    private val ownerUsername: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedbackUiState())
    val uiState: StateFlow<FeedbackUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<FeedbackUiEffect>(extraBufferCapacity = 2)
    val effects: SharedFlow<FeedbackUiEffect> = _effects.asSharedFlow()

    fun submit(
        content: String,
        rating: Int,
        contact: String?,
        imageUris: List<Uri>
    ) {
        if (ownerUsername.isBlank()) {
            viewModelScope.launch {
                _effects.emit(FeedbackUiEffect.ValidationError("请先登录"))
            }
            return
        }
        if (content.isBlank()) {
            viewModelScope.launch {
                _effects.emit(FeedbackUiEffect.ValidationError("请输入反馈内容"))
            }
            return
        }
        val contactNullable = contact?.trim()?.takeIf { it.isNotEmpty() }

        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true, hintText = "正在提交，请稍候...") }
            val result = feedbackService.submitFeedback(
                ownerUsername = ownerUsername,
                content = content.trim(),
                rating = rating,
                contact = contactNullable,
                imageUris = imageUris
            )
            _uiState.update { it.copy(submitting = false, hintText = "最多上传 5 张图片。") }
            result.onSuccess {
                _effects.emit(FeedbackUiEffect.SubmitSuccess)
            }.onFailure { e ->
                _effects.emit(
                    FeedbackUiEffect.SubmitFailed(e.message ?: "未知错误")
                )
            }
        }
    }
}

class FeedbackViewModelFactory(
    private val feedbackService: SupabaseFeedbackService,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(FeedbackViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return FeedbackViewModel(feedbackService, ownerUsername) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
