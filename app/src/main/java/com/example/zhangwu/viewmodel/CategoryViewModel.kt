package com.example.zhangwu.viewmodel

import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.database.CategoryEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.app.Application

/**
 * 分类ViewModel
 * 从 Room 数据库读写分类，持久化存储，APP 重启不丢失
 */
class CategoryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).categoryDao()

    val defaultCategories = listOf(CategoryRules.ALL)

    // 从数据库订阅分类列表 + 去重（双重保险：即便数据库有重复脏数据也能过滤）
    private val _dbCategories = dao.getAllCategories()
        .map { entities -> entities.map { it.name }.distinct() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // 合并后的分类列表（默认"全部" + 数据库中的分类，并过滤掉重复的默认分类防止key重复闪退）
    // 改造：合并规则抽到 CategoryRules，便于单测
    val categoryList: StateFlow<List<String>> = _dbCategories
        .map { dbList -> CategoryRules.mergeForDisplay(dbList) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, listOf(CategoryRules.ALL))

    // 分类选择状态
    private val _selectedCategory = MutableStateFlow(CategoryRules.ALL)
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    fun addCategory(categoryName: String) {
        viewModelScope.launch {
            if (categoryName.isBlank()) return@launch
            val current = categoryList.value
            if (current.contains(categoryName)) return@launch
            val nextOrder = (dao.getAllCategoryNames().size)
            dao.insertCategory(CategoryEntity(name = categoryName, sortOrder = nextOrder))
        }
    }

    fun deleteCategory(category: String) {
        viewModelScope.launch {
            if (defaultCategories.contains(category)) return@launch
            dao.deleteCategoryByName(category)
            if (_selectedCategory.value == category) {
                _selectedCategory.value = CategoryRules.ALL
            }
            // 新增：删除后把剩余分类的 sortOrder 压成 0..n-1，消除序号空洞
            val remaining = dao.getAllCategoryNames()
            CategoryRules.compactSortOrders(remaining)
                .forEach { (name, order) -> dao.updateSortOrderByName(name, order) }
        }
    }

    // 防抖落库：拖拽连续换位时不反复写库回流，避免列表闪烁；停顿 120ms 后写一次
    private var reorderJob: Job? = null

    fun reorderCategoriesDebounced(newOrder: List<String>) {
        reorderJob?.cancel()
        reorderJob = viewModelScope.launch {
            delay(120)
            val customList = CategoryRules.customOrder(newOrder)
            customList.forEachIndexed { index, name ->
                dao.updateSortOrderByName(name, index)
            }
        }
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun isDefaultCategory(category: String): Boolean {
        return defaultCategories.contains(category)
    }

    fun renameCategory(oldName: String, newName: String) {
        viewModelScope.launch {
            if (newName.isBlank()) return@launch
            dao.renameCategory(oldName, newName)
            dao.updateAssetCategory(oldName, newName)
            if (_selectedCategory.value == oldName) {
                _selectedCategory.value = newName
            }
        }
    }

    fun restoreCategories(categories: List<String>) {
        viewModelScope.launch {
            val customList = categories.filter { it.isNotBlank() && !defaultCategories.contains(it) }
            customList.forEachIndexed { index, name ->
                dao.insertCategory(CategoryEntity(name = name, sortOrder = index))
            }
        }
    }
}
