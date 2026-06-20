package com.example.tallybook.presentation.feature.profile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.DatabaseHelper
import com.example.tallybook.data.remote.SupabaseConfig
import com.example.tallybook.data.remote.SupabaseUserPublicInfoService
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.UserProfilePrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProfileUiState(
    val nickname: String = "",
    val loadingRemote: Boolean = false
)

sealed class ProfileUiEffect {
    data class Toast(val message: String) : ProfileUiEffect()
    data object NavigateToLogin : ProfileUiEffect()
    data object AvatarUpdated : ProfileUiEffect()
}

class ProfileViewModel(
    private val appContext: Context,
    private val userPublicInfoService: SupabaseUserPublicInfoService,
    private val ownerUsername: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ProfileUiEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<ProfileUiEffect> = _effects.asSharedFlow()

    fun loadProfile() {
        _uiState.update {
            it.copy(nickname = UserProfilePrefs.getNickname(appContext))
        }
        if (!SupabaseConfig.isConfigured() || ownerUsername.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(loadingRemote = true) }
            userPublicInfoService.fetchUserPublicInfo(ownerUsername).onSuccess { remote ->
                if (remote != null) {
                    UserProfilePrefs.setNickname(appContext, remote.nickname)
                    UserProfilePrefs.setCloudAvatarUrl(appContext, remote.avatarUrl)
                    _uiState.update { it.copy(nickname = remote.nickname) }
                }
            }
            _uiState.update { it.copy(loadingRemote = false) }
        }
    }

    fun saveNickname(nickname: String) {
        UserProfilePrefs.setNickname(appContext, nickname.trim())
        syncProfileToCloud(nickname.trim())
    }

    fun logout() {
        AuthPrefs.clear(appContext)
        viewModelScope.launch {
            _effects.emit(ProfileUiEffect.NavigateToLogin)
        }
    }

    fun unregisterAccount() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    AppDatabase.getInstance(appContext).clearAllTables()
                    DatabaseHelper(appContext).clearAllUsers()
                }
                AuthPrefs.clear(appContext)
                appContext.getSharedPreferences("auto_book", Context.MODE_PRIVATE).edit().clear().apply()
            }.onSuccess {
                _effects.emit(ProfileUiEffect.Toast("已注销并清空所有数据"))
                _effects.emit(ProfileUiEffect.NavigateToLogin)
            }.onFailure {
                _effects.emit(ProfileUiEffect.Toast("注销失败：${it.message}"))
            }
        }
    }

    fun onAvatarPicked(uri: Uri) {
        UserProfilePrefs.setAvatarUri(appContext, uri)
        viewModelScope.launch {
            _effects.emit(ProfileUiEffect.AvatarUpdated)
            _effects.emit(ProfileUiEffect.Toast("头像已更新"))
            uploadAvatarToCloud(uri)
        }
    }

    private fun uploadAvatarToCloud(uri: Uri) {
        if (!SupabaseConfig.isConfigured() || ownerUsername.isBlank()) return
        viewModelScope.launch {
            userPublicInfoService.uploadAvatar(ownerUsername, uri)
                .onSuccess { avatarUrl ->
                    UserProfilePrefs.setCloudAvatarUrl(appContext, avatarUrl)
                    syncProfileToCloud(UserProfilePrefs.getNickname(appContext))
                }
                .onFailure {
                    _effects.emit(
                        ProfileUiEffect.Toast("头像云端同步失败：${friendlyCloudError(it)}")
                    )
                }
        }
    }

    private fun syncProfileToCloud(nickname: String) {
        if (!SupabaseConfig.isConfigured() || ownerUsername.isBlank()) return
        val avatarUrl = UserProfilePrefs.getCloudAvatarUrl(appContext)
        viewModelScope.launch {
            userPublicInfoService.upsertUserPublicInfo(
                ownerUsername = ownerUsername,
                nickname = nickname,
                avatarUrl = avatarUrl
            ).onFailure {
                _effects.emit(
                    ProfileUiEffect.Toast("资料云端同步失败：${friendlyCloudError(it)}")
                )
            }
        }
    }

    private fun friendlyCloudError(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            "http=404" in msg || "http=42P01" in msg || "relation" in msg ->
                "后端表不存在，请创建 cloud_user_public_info"
            "http=401" in msg || "http=403" in msg || "permission denied" in msg ->
                "权限不足，请检查 RLS/Storage 策略"
            "timeout" in msg.lowercase() || "failed to connect" in msg.lowercase() ->
                "网络超时，请检查网络或代理"
            else -> msg.take(120).ifBlank { "未知错误，请看 Logcat: TallyCloudUpload" }
        }
    }
}

class ProfileViewModelFactory(
    private val appContext: Context,
    private val userPublicInfoService: SupabaseUserPublicInfoService,
    private val ownerUsername: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ProfileViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ProfileViewModel(appContext.applicationContext, userPublicInfoService, ownerUsername) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
