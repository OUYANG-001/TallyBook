package com.example.tallybook.presentation.auth.login

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Observer
import com.example.tallybook.MyApplication
import com.example.tallybook.databinding.ActivityLoginBinding
import com.example.tallybook.presentation.main.MainActivity
import com.example.tallybook.presentation.auth.register.RegisterActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.tallybook.utils.clicks
import com.example.tallybook.utils.throttleFirst
import com.example.tallybook.utils.AuthPrefs

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private var isPasswordVisible: Boolean = false

    private val viewModel: LoginViewModel by viewModels {
        LoginViewModelFactory((application as MyApplication).userRepository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 7天内免登录：顺带刷新 cloud app_user_id，否则账单无法关联 Supabase 用户上传
        if (AuthPrefs.shouldAutoLogin(this)) {
            val username = AuthPrefs.getSavedUsername(this).orEmpty()
            val password = AuthPrefs.getSavedPassword(this).orEmpty()
            if (username.isNotBlank() && password.isNotBlank()) {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        (application as MyApplication).userRepository.login(username, password)
                            .onSuccess { userId ->
                                AuthPrefs.setCloudAppUserId(this@LoginActivity, username, userId)
                            }
                    }
                    startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                    finish()
                }
                return
            }
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        // 回填账号/密码（如果开启记住密码）
        AuthPrefs.getSavedUsername(this)?.let { binding.account.setText(it) }
        val remember = AuthPrefs.isRememberPasswordEnabled(this)
        binding.cbRememberPassword.isChecked = remember
        if (remember) {
            AuthPrefs.getSavedPassword(this)?.let { binding.psw.setText(it) }
        }

        binding.btnTogglePassword.setOnClickListener {
            togglePasswordVisibility()
        }

        // 观察登录结果
        viewModel.loginResult.observe(this, Observer { result ->
            setLoading(false)
            result.onSuccess {
                val username = binding.account.text.toString().trim()
                val password = binding.psw.text.toString().trim()
                AuthPrefs.setCloudAppUserId(this@LoginActivity, username, it)
                AuthPrefs.onLoginSuccess(
                    context = this@LoginActivity,
                    username = username,
                    password = password,
                    rememberPassword = binding.cbRememberPassword.isChecked
                )
                startActivity(
                    Intent(this@LoginActivity, MainActivity::class.java)
                        .putExtra("extra_login_username", username)
                        .putExtra("extra_login_password", password)
                )
                finish()
            }.onFailure { e ->
                // 登录失败，显示错误提示
                binding.loginMsg.text = "登录失败：${e.message ?: "请检查账号密码"}"
                binding.loginMsg.visibility = View.VISIBLE
            }
        })

        binding.login.clicks()
            .throttleFirst(500) // 500ms 内只响应第一次点击
            .onEach {
                val username = binding.account.text.toString().trim()
                val password = binding.psw.text.toString().trim()

                // 每次点击先隐藏之前的提示
                binding.loginMsg.visibility = View.GONE

                if (username.isEmpty() || password.isEmpty()) {
                    binding.loginMsg.text = "请输入账号，密码！"
                    binding.loginMsg.visibility = View.VISIBLE
                } else {
                    setLoading(true)
                    viewModel.login(username, password)
                }
            }
            .launchIn(lifecycleScope) // 在 lifecycleScope 中启动收集

        binding.register.clicks()
            .throttleFirst(500)
            .onEach {
                startActivity(Intent(this, RegisterActivity::class.java))
            }
            .launchIn(lifecycleScope)
    }

    private fun setLoading(loading: Boolean) {
        binding.login.isEnabled = !loading
        binding.register.isEnabled = !loading
        binding.account.isEnabled = !loading
        binding.psw.isEnabled = !loading
        binding.cbRememberPassword.isEnabled = !loading
        binding.btnTogglePassword.isEnabled = !loading
        if (loading) {
            binding.loginMsg.text = "正在登录..."
            binding.loginMsg.visibility = View.VISIBLE
            binding.loginProgress.visibility = View.VISIBLE
        } else {
            binding.loginProgress.visibility = View.GONE
        }
    }

    private fun togglePasswordVisibility() {
        val text = binding.psw.text
        val selection = binding.psw.selectionEnd
        isPasswordVisible = !isPasswordVisible
        binding.psw.inputType = if (isPasswordVisible) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        // 维持光标位置
        if (text != null) {
            binding.psw.setSelection(selection.coerceAtMost(text.length))
        }
    }
}