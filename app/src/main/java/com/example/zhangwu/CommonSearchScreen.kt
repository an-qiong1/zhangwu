package com.example.zhangwu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.delay
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import com.example.zhangwu.ui.theme.ZhangwuTheme
import androidx.compose.foundation.isSystemInDarkTheme

/**
 * 改造：独立全屏搜索页面（全新UI风格）
 * 支持资产/心愿单 通用搜索
 * 改造点：
 * 1. 大圆角搜索框，取消按钮嵌入内部
 * 2. 搜索图标和提示文字的智能显示/隐藏
 * 3. 适配深色模式，风格统一
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> CommonSearchScreen(
    title: String,
    searchHint: String = "名称、分类、标签、位置、备注",
    originalList: List<T>,
    itemKey: (T) -> Any,
    itemContent: @Composable (T) -> Unit,
    filterRule: (T, String) -> Boolean,
    onBackClick: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    // 搜索文本状态（输入框即时显示，不卡键盘）
    var searchText by remember { mutableStateOf(TextFieldValue("")) }
    // 新增：输入防抖，停止输入 300ms 后才真正过滤列表，避免每敲一个字都全量重算
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchText.text) {
        if (searchText.text.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(300)
            debouncedQuery = searchText.text
        }
    }
    // 搜索结果过滤（用防抖后的关键词）
    val filteredList = remember(originalList, debouncedQuery) {
        if (debouncedQuery.isBlank()) emptyList()
        else originalList.filter { filterRule(it, debouncedQuery) }
    }

    // 页面加载完成自动聚焦搜索框，弹出键盘
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 改造：全新设计的顶部搜索栏
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // 改造：大圆角搜索框容器，取消按钮嵌入内部
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp) // 统一：输入类控件 12dp 圆角、52dp 高，与表单页一致
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant) // 修复：统一使用surfaceVariant背景，与页面背景形成清晰区分
                        .clickable { focusRequester.requestFocus() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 改造：搜索图标 - 无输入时显示，有输入时隐藏
                        if (searchText.text.isEmpty()) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜索",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // 改造：输入框/提示文字区域
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            // 改造：无输入时显示提示文字
                            if (searchText.text.isEmpty()) {
                                Text(
                                    text = searchHint,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }

                            // 改造：真正的输入框（透明背景，无边框）
                            // 核心交互逻辑：使用BasicTextField实现完全自定义的输入框
                            androidx.compose.foundation.text.BasicTextField(
                                value = searchText,
                                onValueChange = { newValue -> searchText = newValue },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface // 修复：统一使用onSurface，确保深浅色模式下都清晰可见
                                ),
                                decorationBox = { innerTextField ->
                                    // 改造：不显示任何装饰，完全自定义
                                    innerTextField()
                                }
                            )
                        }

                        // 改造：取消/清空按钮 - 嵌入搜索框内部最右侧
                        if (searchText.text.isNotEmpty()) {
                            // 改造：有输入时显示清空按钮
                            IconButton(
                                onClick = { searchText = TextFieldValue("") },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "清空",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            // 改造：无输入时显示取消按钮（可点击返回）
                            TextButton(
                                onClick = {
                                    keyboardController?.hide()
                                    onBackClick()
                                },
                                modifier = Modifier
                                    .height(40.dp) // 修复：增加按钮高度，确保文字完全显示
                                    .padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "取消",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary // 修复：使用动态主题色，确保深色模式下显示正确
                                )
                            }
                        }
                    }
                }
            }

            // 改造：搜索结果区域（保持原有逻辑）
            when {
                // 改造：无搜索结果状态（防抖完成后才判空，避免打字中途闪一下“未找到”）
                debouncedQuery.isNotBlank() && filteredList.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CommonEmptyState(
                            icon = Icons.Default.SearchOff,
                            text = "未找到「${debouncedQuery}」相关内容"
                        )
                    }
                }

                // 修复：资产和心愿统一用单列（itemContent 是整宽横排 ItemCard，双列会把文字挤成窄列竖排）
                filteredList.isNotEmpty() -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(1),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 改造：用数据 id 做稳定 key，搜索结果变化时不重建整个列表
                        items(filteredList, key = { itemKey(it) }) { item ->
                            itemContent(item)
                        }
                    }
                }

                // 改造：初始状态（无输入）显示提示
                else -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CommonEmptyState(
                            icon = Icons.Default.Search,
                            text = "输入关键词开始搜索\n支持名称、分类、标签、备注"
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AssetSearchPreview() {
    val sampleAssets = listOf(
        Asset(id = 1, name = "iPhone 15 Pro", purchasePrice = 7999.0, category = "文娱数码"),
        Asset(id = 2, name = "MacBook Air", purchasePrice = 9499.0, category = "文娱数码"),
        Asset(id = 3, name = "iPad Pro", purchasePrice = 6799.0, category = "文娱数码")
    )
    ZhangwuTheme {
        CommonSearchScreen(
            title = "搜索资产",
            originalList = sampleAssets,
            itemKey = { it.id },
            itemContent = { 
                ItemCard(
                    asset = it, 
                    onClick = {}
                ) 
            },
            filterRule = { asset, query -> asset.name.contains(query, ignoreCase = true) },
            onBackClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun WishlistSearchPreview() {
    val sampleWishlist = listOf(
        WishItem(id = 1L, name = "新款相机", price = 12000.0, targetDate = ""),
        WishItem(id = 2L, name = "旅游基金", price = 5000.0, targetDate = "")
    )
    ZhangwuTheme {
        CommonSearchScreen(
            title = "搜索心愿单",
            originalList = sampleWishlist,
            itemKey = { it.id },
            itemContent = { WishCard(wish = it, onClick = {}) },
            filterRule = { item, query -> item.name.contains(query, ignoreCase = true) },
            onBackClick = {}
        )
    }
}
