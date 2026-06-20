package com.example.tallybook.data.local.dao


import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.tallybook.data.local.entity.Category
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories WHERE type = :type AND isVisible = 1 ORDER BY sortOrder ASC, id ASC")
    fun getVisibleCategoriesByType(type: Int): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sortOrder ASC, id ASC")
    fun getAllCategoriesByType(type: Int): Flow<List<Category>>

    // 同步获取列表（用于重排）
    @Query("SELECT * FROM categories WHERE type = :type ORDER BY sortOrder ASC, id ASC")
    suspend fun getCategoriesByTypeSync(type: Int): List<Category>

    /** 仅可见分类（用于预算选择等） */
    @Query("SELECT * FROM categories WHERE type = :type AND isVisible = 1 ORDER BY sortOrder ASC, id ASC")
    suspend fun getVisibleCategoriesByTypeSync(type: Int): List<Category>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: Category): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<Category>)

    @Update
    suspend fun updateCategory(category: Category)

    @Delete
    suspend fun deleteCategory(category: Category)

    @Query("UPDATE categories SET isVisible = :visible WHERE id = :id")
    suspend fun setCategoryVisibility(id: Int, visible: Int)

    @Query("SELECT MAX(sortOrder) FROM categories WHERE type = :type")
    suspend fun getMaxSortOrder(type: Int): Int?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCount(): Int
}