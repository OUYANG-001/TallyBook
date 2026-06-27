package com.example.tallybook.presentation.feature.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tallybook.data.remote.SupabaseUserPublicInfoService
import com.example.tallybook.databinding.ActivityGerenxinxiBinding
import com.example.tallybook.presentation.auth.login.LoginActivity
import com.example.tallybook.utils.AuthPrefs
import com.example.tallybook.utils.ElementPlusDialog
import com.example.tallybook.utils.UserProfilePrefs
import kotlinx.coroutines.launch

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGerenxinxiBinding

    private val viewModel: ProfileViewModel by viewModels {
        ProfileViewModelFactory(
            appContext = applicationContext,
            userPublicInfoService = SupabaseUserPublicInfoService(applicationContext),
            ownerUsername = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        )
    }

    private val pickAvatarLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onAvatarPicked(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityGerenxinxiBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, systemBars.top, 0, 0)
            insets
        }

        binding.topBar.title.text = "个人信息"
        binding.topBar.back.setOnClickListener {
            saveProfileEdits()
            finish()
        }

        binding.btnLogout.setOnClickListener {
            viewModel.logout()
        }

        binding.btnUnregister.setOnClickListener {
            confirmAndUnregister()
        }

        binding.ivAvatar.setOnClickListener {
            pickAvatarLauncher.launch(arrayOf("image/*"))
        }

        observeViewModel()
        viewModel.loadProfile()
        UserProfilePrefs.applyAvatar(binding.ivAvatar, this)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        val current = binding.etNickname.text?.toString().orEmpty()
                        if (current != state.nickname) {
                            binding.etNickname.setText(state.nickname)
                        }
                    }
                }
                launch {
                    viewModel.effects.collect { effect -> handleEffect(effect) }
                }
            }
        }
    }

    private fun handleEffect(effect: ProfileUiEffect) {
        when (effect) {
            ProfileUiEffect.NavigateToLogin -> navigateToLogin()
            ProfileUiEffect.AvatarUpdated -> {
                UserProfilePrefs.applyAvatar(binding.ivAvatar, this)
            }
        }
    }

    private fun confirmAndUnregister() {
        ElementPlusDialog.showConfirm(
            context = this,
            title = "确认注销账号",
            message = "注销后数据将被永久删除且不可恢复，请确认是否继续：",
            confirmText = "确认注销",
            confirmDanger = true,
            warningItemsTitle = "将删除以下内容",
            warningItems = listOf(
                "全部账单记录",
                "预算与分类配置",
                "自动记账规则",
                "登录信息与本地缓存"
            )
        ) {
            viewModel.unregisterAccount()
        }
    }

    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }

    private fun saveProfileEdits() {
        val nickname = binding.etNickname.text?.toString()?.trim().orEmpty()
        viewModel.saveNickname(nickname)
    }

    override fun onPause() {
        super.onPause()
        saveProfileEdits()
    }
}
