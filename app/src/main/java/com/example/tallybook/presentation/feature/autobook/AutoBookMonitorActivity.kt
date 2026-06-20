package com.example.tallybook.presentation.feature.autobook

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.ImageView
import android.widget.Switch
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.utils.AuthPrefs
import kotlinx.coroutines.launch

class AutoBookMonitorActivity : AppCompatActivity() {

    private val viewModel: AutoBookViewModel by viewModels {
        val db = AppDatabase.getInstance(applicationContext)
        AutoBookViewModelFactory(
            appContext = applicationContext,
            categoryRepository = CategoryRepository(db),
            expenseRecordRepository = ExpenseRecordRepository(db),
            ownerUsername = AuthPrefs.getSavedUsername(applicationContext).orEmpty()
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_zidongjizhang_monitor)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            findViewById<android.view.View>(R.id.topBar).setPadding(0, systemBars.top, 0, 0)
            insets
        }

        val switchAuto = findViewById<Switch>(R.id.switchAutoBook)
        switchAuto.setOnCheckedChangeListener { _, isChecked ->
            viewModel.setEnabled(isChecked)
        }

        findViewById<ImageView>(R.id.ivBack).setOnClickListener { finish() }
        findViewById<android.view.View>(R.id.btnOpenPermission).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    if (switchAuto.isChecked != state.enabled) {
                        switchAuto.isChecked = state.enabled
                    }
                }
            }
        }
    }

    companion object {
        const val KEY_ENABLED = AutoBookViewModel.KEY_ENABLED
    }
}
