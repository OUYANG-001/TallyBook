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
                _effects.emit(ProfileUiEffect.NavigateToLogin)
            }.onFailure {
            }
        }
    }

    fun onAvatarPicked(uri: Uri) {
        UserProfilePrefs.setAvatarUri(appContext, uri)
        viewModelScope.launch {
            _effects.emit(ProfileUiEffect.AvatarUpdated)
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
            )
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
