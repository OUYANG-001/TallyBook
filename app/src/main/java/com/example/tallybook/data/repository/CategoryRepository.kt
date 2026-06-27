package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * 收支分类（categories 表）的数据访问层。
 *
 * 分类按 type 区分收入/支出；visible 字段控制是否在记账界面展示（隐藏后仍保留历史账单关联）。
 */
class CategoryRepository(private val db: AppDatabase) {

    /** 获取可见分类列表，供记账页、统计页展示。 */
    fun getVisibleCategories(type: Int): Flow<List<Category>> =
        db.categoryDao().getVisibleCategoriesByType(type)

    /** 获取全部分类（含 hidden），供分类管理页使用。 */
    fun getAllCategories(type: Int): Flow<List<Category>> =
        db.categoryDao().getAllCategoriesByType(type)

    /** 同步拉取分类，用于拖拽排序等需要立即拿到完整列表的操作。 */
    suspend fun getCategoriesSync(type: Int): List<Category> =
        withContext(Dispatchers.IO) {
            db.categoryDao().getCategoriesByTypeSync(type)
        }

    suspend fun insertCategory(category: Category): Long =
        withContext(Dispatchers.IO) {
            db.categoryDao().insertCategory(category)
        }

    /** 批量插入，Application 首次启动初始化默认分类时使用。 */
    suspend fun insertAll(categories: List<Category>) =
        withContext(Dispatchers.IO) {
            db.categoryDao().insertAll(categories)
        }

    suspend fun updateCategory(category: Category) =
        withContext(Dispatchers.IO) {
            db.categoryDao().updateCategory(category)
        }

    suspend fun deleteCategory(category: Category) =
        withContext(Dispatchers.IO) {
            db.categoryDao().deleteCategory(category)
        }

    /** @param visible 1=显示，0=隐藏 */
    suspend fun setCategoryVisibility(id: Int, visible: Int) =
        withContext(Dispatchers.IO) {
            db.categoryDao().setCategoryVisibility(id, visible)
        }

    /** 新建分类时，sortOrder 取当前类型最大值 +1，保证排在末尾。 */
    suspend fun getMaxSortOrder(type: Int): Int? =
        withContext(Dispatchers.IO) {
            db.categoryDao().getMaxSortOrder(type)
        }

    /** 判断 categories 表是否为空，决定是否需要写入默认分类种子数据。 */
    suspend fun getCategoryCount(): Int =
        withContext(Dispatchers.IO) {
            db.categoryDao().getCount()
        }
}
