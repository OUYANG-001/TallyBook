package com.example.tallybook.data.repository

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.tallybook.data.remote.SupabaseUserAuthService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UserRepository {
    private val authService = SupabaseUserAuthService()

    // 登录结果 LiveData
    private val _loginResult = MutableLiveData<Result<Boolean>>()
    val loginResult: LiveData<Result<Boolean>> get() = _loginResult

    suspend fun login(username: String, password: String): Result<String> =
        authService.login(username, password)

    // 注册结果 LiveData
    suspend fun register(username: String, password: String): Result<String> =
        authService.register(username, password)

    // 其他方法如检查登录状态、保存 Token 等可以后续添加
}