package com.example.tallybook.presentation.main

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.example.tallybook.R
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.repository.BudgetRepository
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.ExpenseRecordRepository
import com.example.tallybook.databinding.ActivityMainBinding
import com.example.tallybook.presentation.main.add.AddFragment
import com.example.tallybook.presentation.main.bill.BillFragment
import com.example.tallybook.presentation.main.home.HomeFragment
import com.example.tallybook.presentation.main.mine.MineFragment
import com.example.tallybook.utils.ElementPlusDialog
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val abnormalChannelId = "abnormal_expense_alert"

    private var pendingSyncCallback: (() -> Unit)? = null

    private val viewModel: MainViewModel by viewModels {
        val ctx = applicationContext
        val db = AppDatabase.getInstance(ctx)
        MainViewModelFactory(
            appContext = ctx,
            expenseRecordRepository = ExpenseRecordRepository(db),
            budgetRepository = BudgetRepository(db),
            categoryRepository = CategoryRepository(db)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupViewPager()
        observeViewModel()
        viewModel.onMainCreated()
    }

    override fun onStart() {
        super.onStart()
        viewModel.onMainStarted()
    }

    private fun setupViewPager() {
        val adapter = ViewPagerAdapter(this)
        binding.viewPager.adapter = adapter

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                binding.bottomNavigation.menu.getItem(position).isChecked = true
            }
        })

        binding.bottomNavigation.setOnItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.navigation_home -> {
                    binding.viewPager.currentItem = 0
                    true
                }
                R.id.navigation_bill -> {
                    binding.viewPager.currentItem = 1
                    true
                }
                R.id.navigation_add -> {
                    binding.viewPager.currentItem = 2
                    true
                }
                R.id.navigation_profile -> {
                    binding.viewPager.currentItem = 3
                    true
                }
                else -> false
            }
        }
        binding.bottomNavigation.itemIconTintList = null
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.effects.collect { effect -> handleEffect(effect) }
            }
        }
    }

    private fun handleEffect(effect: MainUiEffect) {
        when (effect) {
            is MainUiEffect.Toast -> {
                Toast.makeText(
                    this,
                    effect.message,
                    if (effect.longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                ).show()
            }
            is MainUiEffect.AbnormalExpenseAlert -> {
                ElementPlusDialog.showAbnormalExpenseAlert(this, effect.alertUi)
                notifyAbnormalExpense(effect.notificationText)
                viewModel.onAbnormalAlertShown(effect.recordId)
            }
            MainUiEffect.CloudSyncNowFinished -> {
                pendingSyncCallback?.invoke()
                pendingSyncCallback = null
            }
        }
    }

    private fun notifyAbnormalExpense(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            abnormalChannelId,
            "异常消费预警",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, abnormalChannelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("异常消费预警")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(this).notify(9001, notification)
    }

    fun requestCloudSync() {
        viewModel.requestCloudSync()
    }

    fun requestCloudSyncNow(onFinished: (() -> Unit)? = null) {
        pendingSyncCallback = onFinished
        viewModel.requestCloudSyncNow()
    }

    inner class ViewPagerAdapter(activity: AppCompatActivity) : FragmentStateAdapter(activity) {
        override fun getItemCount(): Int = 4

        override fun createFragment(position: Int): Fragment {
            return when (position) {
                0 -> HomeFragment()
                1 -> BillFragment()
                2 -> AddFragment()
                3 -> MineFragment()
                else -> HomeFragment()
            }
        }
    }
}
