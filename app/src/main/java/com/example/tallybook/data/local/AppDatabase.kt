package com.example.tallybook.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.tallybook.data.local.dao.BudgetDao
import com.example.tallybook.data.local.dao.AutoBookRuleDao
import com.example.tallybook.data.local.db.TallyBookMigrations
import com.example.tallybook.data.local.entity.AutoBookRuleEntity
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.data.local.entity.CategoryBudgetEntity
import com.example.tallybook.data.local.entity.ExpenseRecord
import com.example.tallybook.data.local.dao.CategoryDao
import com.example.tallybook.data.local.dao.ExpenseRecordDao

@Database(
    entities = [
        Category::class,
        CategoryBudgetEntity::class,
        ExpenseRecord::class,
        AutoBookRuleEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun expenseRecordDao(): ExpenseRecordDao
    abstract fun autoBookRuleDao(): AutoBookRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tallybook.db"
                )
                    .addMigrations(
                        TallyBookMigrations.MIGRATION_1_2,
                        TallyBookMigrations.MIGRATION_2_3,
                        TallyBookMigrations.MIGRATION_3_4,
                        TallyBookMigrations.MIGRATION_4_5,
                        TallyBookMigrations.MIGRATION_5_6,
                        TallyBookMigrations.MIGRATION_6_7,
                        TallyBookMigrations.MIGRATION_7_8
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}