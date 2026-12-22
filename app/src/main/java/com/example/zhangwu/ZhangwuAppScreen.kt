package com.example.zhangwu

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.Immutable
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.*
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.zhangwu.model.Asset
import com.example.zhangwu.ui.theme.ZhangwuTheme
import com.example.zhangwu.viewmodel.AssetViewModel
import android.widget.Toast
import com.example.zhangwu.AddAssetScreen
import com.example.zhangwu.AddWishScreen
import com.example.zhangwu.EditAssetScreen
import com.example.zhangwu.EditWishScreen
import com.example.zhangwu.CategoryManagerScreen
import com.example.zhangwu.BackupRestoreScreen
import com.example.zhangwu.FeedbackScreen
import com.example.zhangwu.RewardScreen
import com.example.zhangwu.CommonSearchScreen
import com.example.zhangwu.model.WishItem
import com.example.zhangwu.WishScreen
import androidx.compose.ui.platform.LocalContext
// 深色模式适配：使用Material Design 3的ColorScheme体系，替代硬编码色值
import com.example.zhangwu.viewmodel.WishViewModel
import com.example.zhangwu.viewmodel.CategoryViewModel
import com.example.zhangwu.viewmodel.ThemeViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.activity.compose.BackHandler
import com.example.zhangwu.LocalSubScreenState
import kotlin.math.abs

// ===================== 排序类型枚举 =====================
enum class AssetSortType(val displayName: String) {
    ADD_TIME("添加时间"),
    PURCHASE_TIME("购买时间"),
    DAILY_COST("日均成本"),
    STATUS("物品状态"),
    SERVICE_DURATION("服役时长"),
    VALUE("物品价值")
}

// ===================== 子页面类型枚举 =====================
enum class SubScreenType {
    ADD_ASSET,
    ADD_WISHLIST,
    EDIT_ASSET,
    EDIT_WISHLIST,
    CATEGORY_MANAGER,
    BACKUP_RESTORE,
    FEEDBACK,
    REWARD,
    SEARCH_ASSET,
    SEARCH_WISHLIST
}

// 页面转场规格：右侧滑入、左侧滑出，200ms 缓动（页面级动画，不挂在列表滑动路径上）
private val SubScreenTransitionSpec = tween<IntOffset>(200, easing = FastOutSlowInEasing)

// 三个一级页统一转场节奏：相邻页横移 / 跨页淡入淡出共用一套时长与缓动，避免一快一慢的割裂感
private const val PageSlideMs = 280
private const val PageFadeOutMs = 110
private const val PageFadeInMs = 150

@Composable
fun ZhangwuAppScreen(
    assetViewModel: AssetViewModel = viewModel()
) {
    val allAssets by assetViewModel.allAssets.collectAsState(initial = emptyList())
    ZhangwuAppScreenContent(
        allAssets = allAssets,
        onInsertAsset = { assetViewModel.insertAsset(it) }
    )
}

// 风格改造：横向可滑动柔和胶囊按钮分类栏组件
@Composable
fun HorizontalScrollableCategoryBar(
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    servingColor: Color, // 改造：接收新的状态颜色
    retiredColor: Color, // 改造：接收新的状态颜色
    soldColor: Color // 改造：接收新的状态颜色
) {
    // 使用横向滚动布局
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        categories.forEach { category ->
            val isSelected = selectedCategory == category
            val chipColor = when (category) {
                "通勤代步" -> servingColor // 改造：使用新的状态颜色
                "文娱数码" -> retiredColor // 改造：使用新的状态颜色
                "穿戴配饰" -> soldColor // 改造：使用新的状态颜色
                else -> servingColor // 改造：使用新的状态颜色
            }
            
            // 修复：移除描边/边框，使用Material You动态取色
            // 修复：去掉 animateContentSize（200ms 过渡在滑动时是每帧负担），极致轻量
            Surface(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.large) // 风格改造：使用大圆角
                    .clickable(onClick = { onCategorySelect(category) }),
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, // 修复：选中态使用Material You动态主色，未选中态无背景
                border = null // 修复：移除所有描边/边框
            ) {
                PaddingValues(horizontal = 16.dp, vertical = 8.dp).let { padding ->
                    Text(
                        category,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, // 修复：选中态使用onPrimary，未选中态使用onSurfaceVariant
                        modifier = Modifier.padding(padding)
                    )
                }
            }
        }
    }
}

/** 资产统计数据，单次遍历产出 */
@Immutable
private data class AssetStats(
    val serving: Int,
    val retired: Int,
    val sold: Int,
    val totalValue: Double,
    val totalDailyCost: Double
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ItemCard(
    asset: Asset,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    isSelected: Boolean = false
) {
    // 性能优化：缓存 Asset 计算属性，用 System.currentTimeMillis() 一次性快照，避免每次重组都 new Date()
    val usedDays = remember(asset.id, asset.purchaseDate) { asset.usedDays() }
    val totalDays = remember(asset.id, asset.expectedYears) { asset.totalDays }
    val progress = remember(asset.id, asset.purchaseDate, asset.expectedYears) { asset.progress() }
    val dailyCost = remember(asset.id, asset.purchasePrice, asset.purchaseDate) { asset.dailyCost() }

    // 修复：根据资产状态设置固定颜色，确保状态信息明显可见
    val statusColor = when (asset.status) {
        "服役中" -> Color(0xFF4ADE80) // 淡绿色
        "已退役" -> Color(0xFFFDE68A) // 淡黄色
        "已售出" -> Color(0xFFFCA5A5) // 淡红色
        else -> Color(0xFF4ADE80) // 默认淡绿色
    }

    val categoryIcon = when (asset.category) {
        "通勤代步" -> Icons.Default.DirectionsCar
        "文娱数码" -> Icons.Default.PhoneAndroid
        "穿戴配饰" -> Icons.Default.Watch
        else -> Icons.AutoMirrored.Filled.List // 修复：将默认手机图标替换为通用物品图标（列表）
    }

    // 方案A：整宽横向大卡片，左图右文，高度 wrap content，永不裁切
    // 新增：解码尺寸（120dp 图框，避免全尺寸解码）与 ImageRequest 缓存（避免每次重组重建对象）
    // 修复：LocalContext/LocalDensity 是 Composable 调用，不能放进 remember 块；先取到临时变量
    val imageDensity = LocalDensity.current
    val imageContext = LocalContext.current
    val imageRequest = remember(asset.imageUri) {
        asset.imageUri?.let { uri ->
            ImageRequest.Builder(imageContext)
                .data(uri)
                .size(imageDensity.run { 120.dp.roundToPx() })
                .build()
        }
    }
    // 修复：死路径（老数据的图已丢）直接回落图标，不做一次注定失败的加载
    val imageLoadable = remember(asset.imageUri) {
        asset.imageUri?.let { ImageCompressor.isLoadable(imageContext, Uri.parse(it)) } == true
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        shape = MaterialTheme.shapes.large
        // 修复：滚动路径上的卡片不去画 4dp 阴影（每帧 overdraw），极致轻量
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // 选择状态指示
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(4.dp)
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            // 横向布局：左图 + 右文
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ========== 左侧：图片/图标区域（固定尺寸，圆角卡片） ==========
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageRequest != null && imageLoadable) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = asset.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            categoryIcon,
                            contentDescription = asset.category,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                // ========== 右侧：文字信息区 ==========
                    Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    // 第一行：名称
                    Text(
                        asset.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // 第二行：价格 + 已使用天数
                    Text(
                        "${asset.price} · 已用 ${usedDays} 天",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // 第三行：日均成本（始终显示，基于实际使用天数）
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            dailyCost,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        Text(
                            "/天",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = statusColor,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }

                    if (asset.hasExpectedYears) {
                        // ===== 设置了预期年限：显示进度条 + 总天数 =====
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(MaterialTheme.shapes.small),
                            color = statusColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "已用 ${usedDays}/${totalDays} 天",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    asset.status,
                                    fontSize = 12.sp,
                                    color = statusColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        // ===== 未设置年限：只显示状态 =====
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                asset.status,
                                fontSize = 12.sp,
                                color = statusColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ZhangwuAppScreenContent(
    allAssets: List<Asset>,
    onInsertAsset: (Asset) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("资产", "心愿单", "设置")
    // 改造：资产页图标从"三横线列表图标"（缩到小尺寸显扁）换成方正的口袋/库存图形
    val icons = listOf(Icons.Filled.Inventory2, Icons.Default.Favorite, Icons.Default.Settings)

    // 新增：三个一级页面装进横向分页器，支持手指左右滑动切换
    val pagerState = rememberPagerState(initialPage = 0) { tabs.size }
    // 统一转场方案：相邻页横移 280ms；跨页（资产↔设置）不横穿中间页，淡出 110ms + 淡入 150ms
    val pageAlpha = remember { Animatable(1f) }
    LaunchedEffect(selectedTab) {
        val target = selectedTab
        val from = pagerState.currentPage
        if (from == target) {
            if (pageAlpha.value != 1f) {
                pageAlpha.animateTo(1f, tween(PageFadeInMs, easing = FastOutSlowInEasing))
            }
            return@LaunchedEffect
        }
        if (abs(target - from) <= 1) {
            // 相邻页：跟手横移，和手指滑动同一套节奏
            if (pageAlpha.value != 1f) pageAlpha.snapTo(1f)
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = tween(PageSlideMs, easing = FastOutSlowInEasing)
            )
        } else {
            // 跨页：先淡出，再直接定位到目标页，最后淡入，避免中间页从眼前飞过
            pageAlpha.animateTo(0f, tween(PageFadeOutMs, easing = FastOutSlowInEasing))
            pagerState.scrollToPage(target)
            pageAlpha.animateTo(1f, tween(PageFadeInMs, easing = FastOutSlowInEasing))
        }
    }
    // 滑页 → 回写 tab 选中态（用 settledPage，滑动过程中不来回闪）
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (selectedTab != page) {
                selectedTab = page
            }
        }
    }

    // ===================== 页面状态管理 =====================
    var currentSubScreen by remember { mutableStateOf<SubScreenType?>(null) }
    // 编辑页面状态
    var currentEditingAsset by remember { mutableStateOf<Asset?>(null) }
    var currentEditingWish by remember { mutableStateOf<WishItem?>(null) }
    
    // 修复：获取子页面状态
    val isSubScreenVisible = LocalSubScreenState.current
    
    // 修复：使用ViewModel来管理全局可观察的数据
    val assetViewModel: AssetViewModel = viewModel()
    val wishViewModel: WishViewModel = viewModel()
    // 心愿单数据从 Room Flow 订阅
    val wishes by wishViewModel.wishItems.collectAsState()
    // 修复：使用CategoryViewModel管理分类数据，实现双向同步
    val categoryViewModel: CategoryViewModel = viewModel()
    // 修复：使用ThemeViewModel管理主题状态
    val themeViewModel: ThemeViewModel = viewModel()
    
    // 添加心愿的逻辑
    fun addWishItem(item: WishItem) {
        wishViewModel.addWishItem(item)
    }

    // ===================== 排序状态管理（新增） =====================
    var showSortDialog by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var showCategoryTransferDialog by remember { mutableStateOf(false) }
    var showBatchActions by remember { mutableStateOf(false) }
    var showWishBatchActions by remember { mutableStateOf(false) }
    var currentSortType by remember { mutableStateOf(AssetSortType.DAILY_COST) }
    var isAscending by remember { mutableStateOf(false) } // 默认倒序（日均成本高的在前）

    // ===================== 分类筛选逻辑 =====================
    val selectedCategory by categoryViewModel.selectedCategory.collectAsState()
    val categoryList by categoryViewModel.categoryList.collectAsState()

    var selectedAssets by remember { mutableStateOf(emptyList<Asset>()) }
    var selectedWishes by remember { mutableStateOf(emptyList<WishItem>()) }
    
    // 当切换Tab时，取消批量选择模式
    LaunchedEffect(selectedTab) {
        showBatchActions = false
        showWishBatchActions = false
        selectedAssets = emptyList()
        selectedWishes = emptyList()
    }
    var selectedTag by remember { mutableStateOf("全部") }
    var newTagName by remember { mutableStateOf("") }

    // ===================== 筛选+排序后的资产列表（核心逻辑） =====================
    // 修复：remember 显式加所有依赖 key，保证输入变化时重建 producer
    // processedAssets 是卡片实际显示的列表，之前因为 key 缺失导致依赖更新后不重算
    val processedAssets by remember(
        selectedCategory,
        selectedTag,
        currentSortType,
        isAscending,
        allAssets
    ) {
        derivedStateOf {
            // 1. 先分类筛选
            val categoryFiltered = if (selectedCategory == "全部") allAssets
            else allAssets.filter { it.category == selectedCategory }

            // 2. 再标签筛选
            val tagFiltered = if (selectedTag == "全部") categoryFiltered
            else categoryFiltered.filter { it.tags.contains(selectedTag) }

            // 3. 再排序（升序用 compareBy，降序用 compareByDescending，避免额外 reversed() 创建新 Comparator）
            val ascendingComparator = compareBy { asset: Asset ->
                when (currentSortType) {
                    AssetSortType.ADD_TIME -> asset.id
                    AssetSortType.PURCHASE_TIME -> asset.purchaseDate
                    AssetSortType.DAILY_COST -> {
                        val days = asset.usedDays()
                        if (days > 0) asset.purchasePrice / days else Double.MAX_VALUE
                    }
                    AssetSortType.STATUS -> when (asset.status) {
                        "服役中" -> 0
                        "已退役" -> 1
                        "已售出" -> 2
                        else -> 3
                    }
                    AssetSortType.SERVICE_DURATION -> asset.usedDays()
                    AssetSortType.VALUE -> asset.purchasePrice
                }
            }
            val descendingComparator = compareByDescending { asset: Asset ->
                when (currentSortType) {
                    AssetSortType.ADD_TIME -> asset.id
                    AssetSortType.PURCHASE_TIME -> asset.purchaseDate
                    AssetSortType.DAILY_COST -> {
                        val days = asset.usedDays()
                        if (days > 0) asset.purchasePrice / days else Double.MAX_VALUE
                    }
                    AssetSortType.STATUS -> when (asset.status) {
                        "服役中" -> 0
                        "已退役" -> 1
                        "已售出" -> 2
                        else -> 3
                    }
                    AssetSortType.SERVICE_DURATION -> asset.usedDays()
                    AssetSortType.VALUE -> asset.purchasePrice
                }
            }
            if (isAscending) tagFiltered.sortedWith(ascendingComparator)
            else tagFiltered.sortedWith(descendingComparator)
        }
    }

    // 统计数据 - 性能优化：单次遍历 allAssets，5 个统计值一起算出
    val displayAssets = processedAssets
    val totalAssets = allAssets.size
    val stats by remember(allAssets) {
        derivedStateOf {
            var serving = 0; var retired = 0; var sold = 0
            var valueSum = 0.0; var dailyCostSum = 0.0
            for (a in allAssets) {
                when (a.status) {
                    "服役中" -> serving++
                    "已退役" -> retired++
                    "已售出" -> sold++
                }
                // 数量统计照算，金额与日均成本按 includeInSummary 开关决定是否计入总览
                if (a.includeInSummary) {
                    valueSum += a.purchasePrice
                    val days = a.usedDays()
                    if (days > 0) {
                        dailyCostSum += a.purchasePrice / days
                    }
                }
            }
            AssetStats(serving, retired, sold, valueSum, dailyCostSum)
        }
    }
    val servingCount = stats.serving
    val retiredCount = stats.retired
    val soldCount = stats.sold
    val totalValue = stats.totalValue
    val totalDailyCost = stats.totalDailyCost

    // 修复：使用Material You动态取色，移除硬编码颜色
    val currentServingColor = MaterialTheme.colorScheme.primary // 服役中：使用动态主色
    val currentRetiredColor = MaterialTheme.colorScheme.secondary // 已退役：使用动态辅色
    val currentSoldColor = MaterialTheme.colorScheme.tertiary // 已售出：使用动态第三色

    // 批量操作栏组件
    @Composable
    fun BatchActionsBar() {
        // 资产页批量操作栏
        if (selectedTab == 0 && showBatchActions && selectedAssets.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已选择 ${selectedAssets.size} 项",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = {
                                // 取消选择
                                showBatchActions = false
                                selectedAssets = emptyList()
                            }
                        ) {
                            Text("取消")
                        }
                        Button(
                            onClick = {
                                // 批量转移分类
                                showCategoryTransferDialog = true
                            }
                        ) {
                            Text("转移分类")
                        }
                    }
                }
            }
        }
        
        // 心愿单批量操作栏
        if (selectedTab == 1 && showWishBatchActions && selectedWishes.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已选择 ${selectedWishes.size} 项",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = {
                                // 取消选择
                                showWishBatchActions = false
                                selectedWishes = emptyList()
                            }
                        ) {
                            Text("取消")
                        }
                        Button(
                            onClick = {
                                // 批量删除
                                selectedWishes.forEach {
                                    wishViewModel.deleteWishItem(it)
                                }
                                showWishBatchActions = false
                                selectedWishes = emptyList()
                            }
                        ) {
                            Text("删除")
                        }
                    }
                }
            }
        }
    }

    // 改造：底部导航从 MD3 NavigationBar 换成悬浮椭圆胶囊
    // - 左右各留 16dp 基本顶满，高 72dp、圆角 36dp，两端正好半圆
    // - 去掉整条底栏背景和投影，只让胶囊本身浮在内容之上，内容可以从胶囊后面滑过
    @Composable
    fun TabBar() {
        // 只在一级页面显示Tab栏
        if (currentSubScreen != null) return
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(36.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                // 修复：胶囊自身吞掉点击，避免触摸穿透到下层列表行（点"设置"时误触"开源地址"）
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = selectedTab == index
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { selectedTab = index },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icons[index],
                        contentDescription = tab,
                        // 改造：图标锁成 24dp 正方形，避免看着被压扁
                        modifier = Modifier.size(24.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        tab,
                        fontSize = 12.sp,
                        maxLines = 1,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background, // 深色模式适配：使用动态主题色
        // 改造：去掉 bottomBar 槽位，底栏不再占据一条整宽背景，改为悬浮胶囊叠在内容上层
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // 主内容区域（带 padding）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background) // 深色模式适配：使用动态主题色
            ) {
                // ===================== 主内容（资产/心愿/设置）放在下层 =====================
                // 新增：三个一级页放进横向分页器，手指左右滑即可切换，点 tab 也会带动画滚过去
                HorizontalPager(
                    state = pagerState,
                    // 改造：三页全部预组合，切页时不再现场组装（跨页切换不再闪）
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = pageAlpha.value },
                    // 打开二级页面时禁用横滑，避免和页面转场/内部横向滚动打架
                    userScrollEnabled = currentSubScreen == null,
                    beyondViewportPageCount = tabs.size
                ) { page ->
                // 资产主页面
                if (page == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        // 统一：模块间距 12dp，收紧总览卡→分类栏→物品卡的空隙
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        // 改造：底部留白 112dp，刚好够 72dp 高的悬浮胶囊 + 呼吸空间，滑到底不再空一大截
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp)
                    ) {
                        // 页面标题（整宽）— horizontalPadding=0 因 Grid contentPadding 已提供 16dp
                        item {
                            CommonPageTitle(
                                title = "掌物",
                                showSearchIcon = true,
                                horizontalPadding = 0.dp,
                                onSearchClick = {
                                    currentSubScreen = SubScreenType.SEARCH_ASSET
                                }
                            )
                        }

                        // 资产总览卡片（整宽）
                        item {
                            // 风格改造：资产总览卡片，使用大圆角和柔和的背景色
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.large,
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp) // 风格改造：增加卡片阴影
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) { // 统一：卡片内边距 16dp
                                    Text("资产总览 ($servingCount/$totalAssets)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    // 改造：总览卡信息层级——日均成本放大高亮（掌物特色：用越久越划算），总资产弱化
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Column {
                                            Text("总资产", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "¥ ${"%.1f".format(totalValue)}",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("日均成本", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text(
                                                    "¥ ${"%.2f".format(totalDailyCost)}",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 30.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    "/天",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val servingRatio = if (totalAssets == 0) 0f else servingCount.toFloat() / totalAssets
                                        val retiredRatio = if (totalAssets == 0) 0f else retiredCount.toFloat() / totalAssets
                                        val soldRatio = if (totalAssets == 0) 0f else soldCount.toFloat() / totalAssets
                                        Box(modifier = Modifier.weight(maxOf(0.001f, servingRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentServingColor)) // 改造：使用新的状态颜色
                                        Spacer(modifier = Modifier.width(6.dp)) // 风格改造：增加间距
                                        Box(modifier = Modifier.weight(maxOf(0.001f, retiredRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentRetiredColor)) // 改造：使用新的状态颜色
                                        Spacer(modifier = Modifier.width(6.dp)) // 风格改造：增加间距
                                        Box(modifier = Modifier.weight(maxOf(0.001f, soldRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentSoldColor)) // 改造：使用新的状态颜色
                                    }
                                    Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) { // 风格改造：增加间距
                                        Text("服役中 $servingCount", color = currentServingColor, fontSize = 12.sp) // 改造：使用新的状态颜色
                                        Text("已退役 $retiredCount", color = currentRetiredColor, fontSize = 12.sp) // 改造：使用新的状态颜色
                                        Text("已售出 $soldCount", color = currentSoldColor, fontSize = 12.sp) // 改造：使用新的状态颜色
                                    }
                                }
                            }
                        }

                        // 分类+排序切换（整宽）：Row 左右分区，分类在左、筛选/排序在右，不再叠加
                        item {
                            // ===================== 分类+排序切换（Row 布局，左分类右按钮） =====================
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 左侧：分类标签栏（横向可滑动）
                                Box(modifier = Modifier.weight(1f)) {
                                    HorizontalScrollableCategoryBar(
                                        categories = categoryList,
                                        selectedCategory = selectedCategory,
                                        onCategorySelect = { category ->
                                            categoryViewModel.selectCategory(category)
                                        },
                                        servingColor = currentServingColor,
                                        retiredColor = currentRetiredColor,
                                        soldColor = currentSoldColor
                                    )
                                }
                                // 右侧：筛选 + 排序按钮
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // 筛选按钮（改造：改成和分类标签同体型的小胶囊，不再是正圆）
                                    Box(
                                        modifier = Modifier
                                            .width(46.dp)
                                            .height(36.dp)
                                            .clip(MaterialTheme.shapes.large)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                showSortDialog = false
                                                showFilterDialog = true
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.FilterList,
                                            contentDescription = "筛选",
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    // 排序按钮（同体型小胶囊）
                                    Box(
                                        modifier = Modifier
                                            .width(46.dp)
                                            .height(36.dp)
                                            .clip(MaterialTheme.shapes.large)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                showFilterDialog = false
                                                showSortDialog = true
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.SwapVert,
                                            contentDescription = "排序",
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // 资产卡片列表 - 性能优化：每个卡片独立 key，滑动时 Compose 能正确跳过未变的卡片
                        items(
                            items = displayAssets,
                            // 用 asset.id 作为 key，避免滑动时全量重组
                            key = { asset -> asset.id },
                            // 新增：contentType 统一为资产卡片类型，列表项类型在滑动回收时不做无谓重组
                            contentType = { "asset" }
                        ) { asset ->
                            ItemCard(
                                asset = asset,
                                onClick = {
                                    if (showBatchActions) {
                                        selectedAssets = if (selectedAssets.contains(asset)) {
                                            selectedAssets.filter { it.id != asset.id }
                                        } else {
                                            selectedAssets + asset
                                        }
                                        if (selectedAssets.isEmpty()) {
                                            showBatchActions = false
                                        }
                                    } else {
                                        currentEditingAsset = asset
                                        currentSubScreen = SubScreenType.EDIT_ASSET
                                    }
                                },
                                onLongClick = {
                                    showBatchActions = true
                                    selectedAssets = listOf(asset)
                                },
                                isSelected = selectedAssets.contains(asset)
                            )
                        }

                        // 空状态：用 CommonEmptyState 统一，加"添加第一件资产"行动按钮
                        if (displayAssets.isEmpty()) {
                            item {
                                if (allAssets.isEmpty()) {
                                    CommonEmptyState(
                                        icon = Icons.Default.Inbox,
                                        text = "还没有记录资产，点下面按钮添加第一件",
                                        buttonText = "添加第一件资产",
                                        onButtonClick = { currentSubScreen = SubScreenType.ADD_ASSET }
                                    )
                                } else {
                                    CommonEmptyState(
                                        icon = Icons.Default.Inbox,
                                        text = "当前分类/标签下没有资产",
                                        buttonText = "查看全部资产",
                                        onButtonClick = {
                                            categoryViewModel.selectCategory("全部")
                                            selectedTag = "全部"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                // ===================== 心愿单页面 =====================
                else if (page == 1) {
                    WishScreen(
                        onSearchClick = {
                            currentSubScreen = SubScreenType.SEARCH_WISHLIST
                        },
                        onWishClick = { wish ->
                            // 修复：点击心愿卡片跳转到编辑页面
                            currentEditingWish = wish
                            currentSubScreen = SubScreenType.EDIT_WISHLIST
                        },
                        showBatchActions = showWishBatchActions,
                        selectedWishes = selectedWishes,
                        onBatchActionsChange = { showWishBatchActions = it },
                        onSelectedWishesChange = { selectedWishes = it },
                        // 新增：购买心愿所需的分类列表
                        categories = categoryList,
                        // 新增：购买心愿回调，将心愿转为资产
                        onPurchaseWish = { wish, category, purchaseDate, expectedYears ->
                            wishViewModel.purchaseWish(wish, category, purchaseDate, expectedYears)
                        }
                    )
                }
                // ===================== 设置页面 =====================
                else {
                    SettingScreen(
                        assetsList = allAssets,
                        wishlistItems = wishes,
                        categoriesList = categoryList,
                        onOpenCategoryManager = { currentSubScreen = SubScreenType.CATEGORY_MANAGER },
                        onOpenBackupRestore = { currentSubScreen = SubScreenType.BACKUP_RESTORE },
                        onOpenFeedback = { currentSubScreen = SubScreenType.FEEDBACK },
                        onOpenReward = { currentSubScreen = SubScreenType.REWARD },
                        onRestoreSuccess = { restoredAssets, restoredWishes, restoredCategories ->
                            // 修复：真正写回数据库（之前是空实现，导入的备份根本没生效）
                            assetViewModel.restoreAllAssets(restoredAssets)
                            wishViewModel.insertAll(restoredWishes)
                            categoryViewModel.restoreCategories(restoredCategories)
                        }
                    )
                }
                }
            }

            // ===================== 浮动操作按钮（FAB） =====================
            if (currentSubScreen == null) {
                if (selectedTab == 0) {
                    Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                        FloatingActionButton(
                            onClick = { currentSubScreen = SubScreenType.ADD_ASSET },
                            containerColor = MaterialTheme.colorScheme.primary, // 修复：使用Material You动态主色，移除硬编码绿色
                            contentColor = MaterialTheme.colorScheme.onPrimary, // 修复：使用MaterialTheme颜色方案
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                // 改造：胶囊顶边在 88dp（16+72），按钮底边留 104dp，稳定留 16dp 间距
                                .padding(bottom = 104.dp, end = 24.dp)
                                .shadow(8.dp, RoundedCornerShape(16.dp))
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "添加资产")
                        }
                    }
                } else if (selectedTab == 1) {
                    Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                        FloatingActionButton(
                            onClick = { currentSubScreen = SubScreenType.ADD_WISHLIST },
                            containerColor = MaterialTheme.colorScheme.primary, // 深色模式适配：使用动态主题色
                            contentColor = MaterialTheme.colorScheme.onPrimary, // 深色模式适配：使用动态主题色
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 104.dp, end = 24.dp) // 与资产页保持一致
                                .shadow(8.dp, RoundedCornerShape(16.dp))
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "添加心愿")
                        }
                    }
                }
            }

            // 批量操作栏（显示在悬浮胶囊上方）
            if (currentSubScreen == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        // 改造：底部留出悬浮胶囊的高度（胶囊顶边 88dp），避免被压在胶囊下面
                        .padding(bottom = 104.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    BatchActionsBar()
                }
            }

            // ===================== 底部悬浮胶囊（叠在内容上层） =====================
            // 改造：不再占满一条整宽底栏，只留中间一段椭圆胶囊悬浮在内容之上；左右各留 16dp 基本顶满
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                TabBar()
            }
        }

        // 修复：当显示子页面时，更新子页面状态
        LaunchedEffect(currentSubScreen) {
            isSubScreenVisible.value = currentSubScreen != null
        }

        // ===================== 子页面（各功能独立界面）放在最上层 =====================
        // 改造：页面级滑入滑出转场（AnimatedContent，仅切换页面时触发，不在列表滑动路径上）
        AnimatedContent(
            targetState = currentSubScreen,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (targetState != null) {
                    // 进入子页面：新页面从右侧滑入，旧页面向左轻微让位
                    slideInHorizontally(animationSpec = SubScreenTransitionSpec) { fullWidth -> fullWidth } togetherWith
                        slideOutHorizontally(animationSpec = SubScreenTransitionSpec) { fullWidth -> -fullWidth / 4 }
                } else {
                    // 返回一级页：子页面从右侧滑出，一级页从左侧轻微归位
                    slideInHorizontally(animationSpec = SubScreenTransitionSpec) { fullWidth -> -fullWidth / 4 } togetherWith
                        slideOutHorizontally(animationSpec = SubScreenTransitionSpec) { fullWidth -> fullWidth }
                }
            },
            label = "SubScreenTransition"
        ) { subScreen ->
        when (subScreen) {
            SubScreenType.ADD_ASSET -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    AddAssetScreen(
                        onBackClick = { currentSubScreen = null },
                        onSaveAsset = onInsertAsset
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.ADD_WISHLIST -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    AddWishScreen(
                        onBackClick = { currentSubScreen = null },
                        onSaveWishlist = { addWishItem(it) }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.EDIT_ASSET -> {
                currentEditingAsset?.let {
                    Box(modifier = Modifier.fillMaxSize()) {
                        EditAssetScreen(
                            asset = it,
                            onBackClick = { currentSubScreen = null },
                            onSaveAsset = { assetViewModel.updateAsset(it) },
                            onDeleteAsset = { assetViewModel.deleteAsset(it) }
                        )
                        // 修复：添加BackHandler处理系统返回键
                        BackHandler {
                            currentSubScreen = null
                        }
                    }
                }
            }
            SubScreenType.EDIT_WISHLIST -> {
                currentEditingWish?.let {
                    Box(modifier = Modifier.fillMaxSize()) {
                        EditWishScreen(
                            wish = it,
                            onBackClick = { currentSubScreen = null },
                            onSaveWish = { wishViewModel.updateWishItem(it) },
                            onDeleteWish = { wishViewModel.deleteWishItem(it) },
                            // 新增：购买心愿相关参数
                            categories = categoryList,
                            onPurchaseWish = { wish, category, purchaseDate, expectedYears ->
                                wishViewModel.purchaseWish(wish, category, purchaseDate, expectedYears)
                            }
                        )
                        // 修复：添加BackHandler处理系统返回键
                        BackHandler {
                            currentSubScreen = null
                        }
                    }
                }
            }
            SubScreenType.SEARCH_ASSET -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    CommonSearchScreen(
                        title = "搜索资产",
                        originalList = allAssets,
                        itemKey = { it.id },
                        itemContent = { 
                            ItemCard(
                                asset = it, 
                                onClick = { currentEditingAsset = it; currentSubScreen = SubScreenType.EDIT_ASSET }
                            ) 
                        },
                        filterRule = { asset, query -> asset.name.contains(query, ignoreCase = true) },
                        onBackClick = { currentSubScreen = null }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.SEARCH_WISHLIST -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    CommonSearchScreen(
                        title = "搜索心愿单",
                        originalList = wishes,
                        itemKey = { it.id },
                        itemContent = { wish -> WishCard(
                            wish = wish,
                            onClick = { currentEditingWish = wish; currentSubScreen = SubScreenType.EDIT_WISHLIST },
                            onLongClick = {},
                            isSelected = false,
                            showPurchaseButton = false
                        ) },
                        filterRule = { item, query -> item.name.contains(query, ignoreCase = true) },
                        onBackClick = { currentSubScreen = null }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.CATEGORY_MANAGER -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    CategoryManagerScreen(
                        onBackClick = { currentSubScreen = null }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.BACKUP_RESTORE -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    BackupRestoreScreen(
                        onBackClick = { currentSubScreen = null },
                        assetsList = allAssets,
                        wishlistItems = wishes,
                        categoriesList = categoryList,
                        onRestoreSuccess = { restoredAssets, restoredWishes, restoredCategories ->
                            // 修复：真正写回数据库
                            assetViewModel.restoreAllAssets(restoredAssets)
                            wishViewModel.insertAll(restoredWishes)
                            categoryViewModel.restoreCategories(restoredCategories)
                        }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.FEEDBACK -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    FeedbackScreen(
                        onBackClick = { currentSubScreen = null }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            SubScreenType.REWARD -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    RewardScreen(
                        onBackClick = { currentSubScreen = null }
                    )
                    // 修复：添加BackHandler处理系统返回键
                    BackHandler {
                        currentSubScreen = null
                    }
                }
            }
            null -> {
                // 不显示任何子页面（铺满占位，转场期间尺寸不塌缩）
                Box(modifier = Modifier.fillMaxSize())
            }
        }
        }

        // ===================== 排序选择弹窗（新增） =====================
        if (showSortDialog) {
            ModalBottomSheet(
                onDismissRequest = { showSortDialog = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 修复：排序项+正序倒序+确定按钮会超出面板高度，改成整块可滚动，确定按钮和正倒序不再够不到
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 弹窗标题
                    Text(
                        "资产排序",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // 排序类型选择（行间距与筛选面板统一为 2dp）
                    Text(
                        "排序维度",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AssetSortType.values().forEach { sortType ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { currentSortType = sortType }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = currentSortType == sortType,
                                    onClick = { currentSortType = sortType },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = currentServingColor // 改造：使用服役中颜色
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    sortType.displayName,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }

                    // 正序/倒序切换
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "排序方式",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !isAscending,
                                onClick = { isAscending = false },
                                label = { Text("倒序") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = currentServingColor, // 改造：使用服役中颜色
                                    selectedLabelColor = Color.White
                                ),
                                border = null
                            )
                            FilterChip(
                                selected = isAscending,
                                onClick = { isAscending = true },
                                label = { Text("正序") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = currentServingColor, // 改造：使用服役中颜色
                                    selectedLabelColor = Color.White
                                ),
                                border = null
                            )
                        }
                    }

                    // 确定按钮
                    Button(
                        onClick = { showSortDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = currentServingColor, // 改造：使用服役中颜色
                            contentColor = Color.White
                        )
                    ) {
                        Text("确定", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // ===================== 标签筛选（改造：和排序统一成底部面板，不再用居中对话框） =====================
        if (showFilterDialog) {
            // 提取所有唯一标签
            val allTags = remember(allAssets) { allAssets.flatMap { it.tags }.distinct().sorted() }
            val tagsWithAll = remember(allTags) { listOf("全部") + allTags }
            ModalBottomSheet(
                onDismissRequest = { showFilterDialog = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 统一：和排序面板一样整块可滚动，标签多时也不会把确定按钮挤出屏幕
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 面板标题（与排序面板同一套字号/粗细）
                    Text(
                        "标签筛选",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        "按标签筛选资产",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 标签列表：标签可能很多，交给外层面板滚动
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        tagsWithAll.forEach { tag ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { selectedTag = tag }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedTag == tag,
                                    onClick = { selectedTag = tag },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = currentServingColor
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    tag,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                    // 确定按钮（与排序面板一致）
                    Button(
                        onClick = { showFilterDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = currentServingColor,
                            contentColor = Color.White
                        )
                    ) {
                        Text("确定", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // ===================== 分类转移对话框 =====================
        if (showCategoryTransferDialog) {
            var selectedTargetCategory by remember { mutableStateOf("全部") }
            AlertDialog(
                onDismissRequest = { showCategoryTransferDialog = false },
                title = { Text("批量转移分类") },
                text = {
                    Column {
                        Text("选择目标分类")
                    Spacer(modifier = Modifier.height(12.dp))
                        LazyColumn {
                            items(categoryList) { category ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedTargetCategory = category
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedTargetCategory == category,
                                        onClick = {
                                            selectedTargetCategory = category
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(category)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            // 批量转移分类
                            selectedAssets.forEach { asset ->
                                val updatedAsset = asset.copy(category = selectedTargetCategory)
                                assetViewModel.updateAsset(updatedAsset)
                            }
                            showCategoryTransferDialog = false
                            showBatchActions = false
                            selectedAssets = emptyList()
                        }
                    ) {
                        Text("确定")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showCategoryTransferDialog = false }
                    ) {
                        Text("取消")
                    }
                }
            )
        }
    }
}
