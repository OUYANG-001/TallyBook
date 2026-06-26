package com.example.tallybook

import android.app.Application
import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.CategoryInitializer
import com.example.tallybook.data.repository.CategoryRepository
import com.example.tallybook.data.repository.UserRepository
import com.example.tallybook.presentation.feature.autobook.TimingBookAlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MyApplication : Application() {

    val userRepository: UserRepository by lazy {
        UserRepository()
    }

    val categoryRepository: CategoryRepository by lazy {
        CategoryRepository(AppDatabase.getInstance(this))
    }

    override fun onCreate() {
        super.onCreate()
        AppDatabase.getInstance(this)
        CoroutineScope(Dispatchers.IO).launch {
            val count = categoryRepository.getCategoryCount()
            if (count == 0) {
                categoryRepository.insertAll(CategoryInitializer.getAllDefaultCategories())
            }
            TimingBookAlarmScheduler.rescheduleAll(this@MyApplication)
        }
    }
}