package com.example.tallybook.data.repository

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.tallybook.data.remote.SupabaseUserAuthService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 用户认证的数据访问层。
 *
 * 封装 Supabase Auth 的登录/注册请求；Token 持久化由 [com.example.tallybook.utils.AuthPrefs] 负责，
 * ViewModel 在收到 [Result.success] 后自行写入本地会话。
 */
class UserRepository {
    private val authService = SupabaseUserAuthService()

    /** 预留：供 UI 观察登录结果的 LiveData（当前 ViewModel 直接 await suspend 返回值）。 */
    private val _loginResult = MutableLiveData<Result<Boolean>>()
    val loginResult: LiveData<Result<Boolean>> get() = _loginResult

    /** @return 成功时携带 access_token，失败时 [Result.failure] */
    suspend fun login(username: String, password: String): Result<String> =
        authService.login(username, password)

    /** @return 成功时携带 access_token；用户名已存在等错误通过 [Result.failure] 返回 */
    suspend fun register(username: String, password: String): Result<String> =
        authService.register(username, password)
}
