package com.example.zhangwu

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.tooling.preview.Preview
import com.example.zhangwu.ui.theme.ZhangwuTheme
import com.example.zhangwu.ui.theme.Motion
import com.example.zhangwu.ui.theme.LocalDarkTheme
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.example.zhangwu.CommonPageTitle
import com.example.zhangwu.viewmodel.CategoryViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * 资产分类管理页面
 * 功能：拖拽排序 / 添加分类 / 删除分类（默认分类锁定）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CategoryManagerScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    // 修复：使用CategoryViewModel管理分类数据，实现双向同步
    val categoryViewModel: CategoryViewModel = viewModel()
    val categoryList by categoryViewModel.categoryList.collectAsState()
    // 添加分类弹窗
    var showAddDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    // 新增：待删除分类（null 表示不显示确认弹窗），防止误触直接删除
    var categoryToDelete by remember { mutableStateOf<String?>(null) }

    // 拖拽镜像：拖拽过程中只改本地顺序，防抖落库，避免每次换位写库回流导致闪烁
    var localOrder by remember { mutableStateOf(categoryList) }
    val dark = LocalDarkTheme.current

    // 拖拽排序状态
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(
        lazyListState = lazyListState,
        onMove = { from, to ->
            val fromKey = from.key as String
            val toKey = to.key as String
            // 边界：默认分类固定首位，不参与换位
            val allowed = !categoryViewModel.isDefaultCategory(fromKey) &&
                    !categoryViewModel.isDefaultCategory(toKey)
            if (allowed) {
                val fromIndex = localOrder.indexOf(fromKey)
                val toIndex = localOrder.indexOf(toKey)
                if (fromIndex != -1 && toIndex != -1 && fromIndex != toIndex) {
                    localOrder = localOrder.toMutableList().apply {
                        add(toIndex, removeAt(fromIndex))
                    }
                    categoryViewModel.reorderCategoriesDebounced(localOrder)
                }
            }
        }
    )

    // 数据库侧增/删分类后同步本地镜像；拖拽进行中不被回流覆盖
    LaunchedEffect(categoryList) {
        if (!reorderableState.isAnyItemDragging) {
            localOrder = categoryList
        }
    }

    // 添加分类逻辑
    fun addCategory() {
        if (newCategoryName.isBlank()) {
            return
        }
        if (categoryList.contains(newCategoryName)) {
            return
        }
        // 修复：使用ViewModel的addCategory方法添加分类
        categoryViewModel.addCategory(newCategoryName)
        newCategoryName = ""
        showAddDialog = false
    }

    // 删除分类逻辑（默认分类不可删除）
    fun deleteCategory(category: String) {
        // 修复：使用ViewModel的deleteCategory方法删除分类
        categoryViewModel.deleteCategory(category)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
        ) {
            CommonPageTitle(
                title = "分类管理",
                showBackButton = true,
                onBackClick = onBackClick
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
            Text(
                text = "长按拖拽排序，默认分类不可删除",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // 分类列表（支持拖拽排序）
            LazyColumn(
                state = lazyListState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                items(localOrder, key = { it }) { category ->
                    val isDefaultCategory = categoryViewModel.isDefaultCategory(category)
                    ReorderableItem(
                        state = reorderableState,
                        key = category,
                        enabled = !isDefaultCategory
                    ) { isDragging ->
                        // 分类项卡片：换位走弹簧让位；拖拽中浅色抬升阴影，深色保持无阴影
                        // 修复：拖起/放下的阴影过渡走 Base 档，不再 1dp↔6dp 硬跳
                        val cardElevation by animateDpAsState(
                            targetValue = when {
                                isDragging && !dark -> 6.dp
                                dark -> 0.dp
                                else -> 1.dp
                            },
                            animationSpec = Motion.tweenBase(),
                            label = "categoryCardElevation"
                        )
                        CommonCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = Motion.tweenBase(),
                                    placementSpec = Motion.springMotion<IntOffset>(),
                                    fadeOutSpec = Motion.tweenBase()
                                ),
                            elevation = cardElevation
                        ) {
                        Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // 左侧拖拽图标 + 分类名称
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    // 拖拽手柄（默认分类隐藏，使用Spacer占位）
                                    if (!isDefaultCategory) {
                                        Icon(
                                            Icons.Default.DragIndicator,
                                            contentDescription = "拖拽排序",
                                            modifier = Modifier
                                                .size(24.dp)
                                                .draggableHandle(),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                    } else {
                                        // 修复：为默认分类添加占位符，确保高度一致
                                        Spacer(modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                    }

                                    Text(
                                        text = category,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )

                                    // 默认分类标记
                                    if (isDefaultCategory) {
                                        Text(
                                            text = "（默认）",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(start = 8.dp)
                                        )
                                    }
                                }

                                // 删除按钮（仅自定义分类显示，默认分类使用Spacer占位）
                                if (!isDefaultCategory) {
                                    IconButton(
                                        // 改造：先弹确认框，不再一点即删
                                        onClick = { categoryToDelete = category },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "删除分类",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                } else {
                                    // 修复：为默认分类添加占位符，确保高度一致
                                    Spacer(modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // 添加分类按钮
        Box(modifier = Modifier.fillMaxSize()) {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("添加分类")
            }
        }

        // 新增：删除分类二次确认弹窗（危险操作，防误触）
        categoryToDelete?.let { category ->
            AlertDialog(
                onDismissRequest = { categoryToDelete = null },
                icon = {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("删除分类") },
                text = { Text("确定要删除分类「$category」吗？\n资产不会删除，仍显示原分类名。") },
                confirmButton = {
                    Button(
                        onClick = {
                            deleteCategory(category)
                            categoryToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("删除") }
                },
                dismissButton = {
                    TextButton(onClick = { categoryToDelete = null }) { Text("取消") }
                }
            )
        }

        // 添加分类弹窗
        if (showAddDialog) {
            Dialog(onDismissRequest = { showAddDialog = false }) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "添加新分类",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("分类名称") },
                            singleLine = true
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                showAddDialog = false
                                newCategoryName = ""
                            }) {
                                Text("取消")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = { addCategory() }) {
                                Text("确定")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun CategoryManagerScreenPreview() {
    ZhangwuTheme {
        CategoryManagerScreen(onBackClick = {})
    }
}
