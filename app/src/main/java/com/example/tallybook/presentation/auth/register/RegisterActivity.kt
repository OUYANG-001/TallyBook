package com.example.tallybook.presentation.auth.register

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.tallybook.MyApplication
import com.example.tallybook.databinding.ActivityRegisterBinding
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import com.example.tallybook.utils.clicks
import com.example.tallybook.utils.throttleFirst

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding

    private val viewModel: RegisterViewModel by viewModels {
        RegisterViewModelFactory((application as MyApplication).userRepository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupObservers()
        setupListeners()
    }

    private fun setupObservers() {
        viewModel.registerResult.observe(this) { result ->
            setLoading(false)
            result.onSuccess {
                binding.regMsg.text = "注册成功，正在返回登录..."
                binding.regMsg.visibility = View.VISIBLE
                lifecycleScope.launch {
                    delay(900)
                    finish() // 返回登录页面
                }
            }.onFailure { exception ->
                binding.regMsg.text = "注册失败：${exception.message}"
                binding.regMsg.visibility = View.VISIBLE
            }
        }
    }

    private fun setupListeners() {
        binding.register.clicks()
            .throttleFirst(500)
            .onEach{
            val username = binding.account.text.toString().trim()
            val password = binding.psw1.text.toString().trim()
            val confirmPassword = binding.psw2.text.toString().trim()

            // 点击时先隐藏之前的提示
            binding.regMsg.visibility = View.GONE

            setLoading(true)
            viewModel.register(username, password, confirmPassword)
        }.launchIn(lifecycleScope)
        // 如果有返回按钮或其他监听，可在此添加
    }

    private fun setLoading(loading: Boolean) {
        binding.register.isEnabled = !loading
        binding.account.isEnabled = !loading
        binding.psw1.isEnabled = !loading
        binding.psw2.isEnabled = !loading
        if (loading) {
            binding.regMsg.text = "正在注册..."
            binding.regMsg.visibility = View.VISIBLE
        }
    }
}