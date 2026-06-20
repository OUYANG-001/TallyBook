package com.example.tallybook.presentation.auth.register

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tallybook.data.repository.UserRepository
import kotlinx.coroutines.launch

class RegisterViewModel(private val repository: UserRepository) : ViewModel() {

    private val _registerResult = MutableLiveData<Result<String>>()
    val registerResult: LiveData<Result<String>> = _registerResult

    fun register(username: String, password: String, confirmPassword: String) {
        if (username.isBlank()) {
            _registerResult.value = Result.failure(Exception("用户名不能为空"))
            return
        }
        if (password.isBlank()) {
            _registerResult.value = Result.failure(Exception("密码不能为空"))
            return
        }
        if (password != confirmPassword) {
            _registerResult.value = Result.failure(Exception("两次密码不一致"))
            return
        }

        if (!isPasswordValid(password)) {
            _registerResult.value = Result.failure(Exception("密码必须至少8位，且包含字母、数字、特殊字符中的至少两种"))
            return
        }

        viewModelScope.launch {
            _registerResult.value = repository.register(username, password)
        }
    }

    private fun isPasswordValid(password: String): Boolean {
        if (password.length < 8) return false
        val specialChars = "!@#$%^&*()_+-=[]{}|;:,.<>?~"
        var hasDigit = false
        var hasLetter = false
        var hasSpecial = false
        for (ch in password) {
            when {
                ch.isDigit() -> hasDigit = true
                ch.isLetter() -> hasLetter = true
                ch in specialChars -> hasSpecial = true
            }
        }
        val typeCount = listOf(hasDigit, hasLetter, hasSpecial).count { it }
        return typeCount >= 2
    }
}