package com.example.tallybook.data.repository

import com.example.tallybook.data.local.AppDatabase
import com.example.tallybook.data.local.entity.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class CategoryRepository(private val db: AppDatabase) {

    // 获取可见的分类列表（用于界面展示）
    fun getVisibleCategories(type: Int): Flow<List<Category>> =
        db.categoryDao().getVisibleCategoriesByType(type)

    // 获取所有分类（包括隐藏的）
    fun getAllCategories(type: Int): Flow<List<Category>> =
        db.categoryDao().getAllCategoriesByType(type)

    // 同步获取所有分类（用于排序等操作）
    suspend fun getCategoriesSync(type: Int): List<Category> =
        withContext(Dispatchers.IO) {
            db.categoryDao().getCategoriesByTypeSync(type)
        }

    // 插入分类
    suspend fun insertCategory(category: Category): Long =
        withContext(Dispatchers.IO) {
            db.categoryDao().insertCategory(category)
        }

    // 批量插入（初始化默认分类时使用）
    suspend fun insertAll(categories: List<Category>) =
        withContext(Dispatchers.IO) {
            db.categoryDao().insertAll(categories)
        }

    // 更新分类
    suspend fun updateCategory(category: Category) =
        withContext(Dispatchers.IO) {
            db.categoryDao().updateCategory(category)
        }

    // 删除分类
    suspend fun deleteCategory(category: Category) =
        withContext(Dispatchers.IO) {
            db.categoryDao().deleteCategory(category)
        }

    // 设置分类可见性
    suspend fun setCategoryVisibility(id: Int, visible: Int) =
        withContext(Dispatchers.IO) {
            db.categoryDao().setCategoryVisibility(id, visible)
        }

    // 获取某类型下的最大排序值
    suspend fun getMaxSortOrder(type: Int): Int? =
        withContext(Dispatchers.IO) {
            db.categoryDao().getMaxSortOrder(type)
        }

    // 获取分类总数（用于检查是否需要初始化）
    suspend fun getCategoryCount(): Int =
        withContext(Dispatchers.IO) {
            db.categoryDao().getCount()
        }
}