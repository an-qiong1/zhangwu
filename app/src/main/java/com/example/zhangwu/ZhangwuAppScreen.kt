package com.example.zhangwu

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.material.icons.filled.BarChart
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
import com.example.zhangwu.ui.theme.ButtonLabel
import com.example.zhangwu.ui.theme.NumberMedium
import com.example.zhangwu.ui.theme.NumberSmall
import com.example.zhangwu.ui.theme.ZhangwuTheme
import com.example.zhangwu.ui.theme.Motion
import com.example.zhangwu.ui.theme.LocalExtendedColors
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
// 新增（P3/P4/P5/P6）：订阅、耗材、借出数据与快照合并
import com.example.zhangwu.model.Subscription
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.toLoan
import com.example.zhangwu.model.toSubscription
import com.example.zhangwu.model.toConsumable
import com.example.zhangwu.viewmodel.SubscriptionViewModel
import com.example.zhangwu.viewmodel.ConsumableViewModel
import com.example.zhangwu.viewmodel.LoanViewModel
import kotlinx.coroutines.launch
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
    SEARCH_WISHLIST,
    // 新增（P4/P3）：提醒中心、订阅编辑、耗材编辑
    REMINDER_CENTER,
    SUBSCRIPTION_EDIT,
    CONSUMABLE_EDIT
}

// 页面级转场：整屏横移走 Motion 的页面位移规格（Slow 档 tween）；淡入淡出各自的规格见 Motion.tweenFast/tweenBase
private val SubScreenTransitionSpec = Motion.pageSlide()

// 修复：提醒中心的订阅/耗材编辑页是二级子页，返回提醒中心时之前被当成"进入子页"播放，动画方向和其他页相反
private fun SubScreenType?.navDepth(): Int = when (this) {
    null -> 0
    SubScreenType.SUBSCRIPTION_EDIT, SubScreenType.CONSUMABLE_EDIT -> 2
    else -> 1
}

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
    onCategorySelect: (String) -> Unit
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
            // 按压深一档：选中实心主色按下时换 primaryPressed，波纹仍由 clickable 自带 ripple 承担
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val extended = LocalExtendedColors.current
            val targetContainer = when {
                isSelected && pressed -> extended.primaryPressed
                isSelected -> MaterialTheme.colorScheme.primary
                else -> Color.Transparent
            }
            val container by animateColorAsState(
                targetValue = targetContainer,
                animationSpec = Motion.tweenFast(),
                label = "categoryChipBg"
            )

            Row(
                modifier = Modifier
                    // 改造（P1-11）：分类标签按规范收成 34dp 高、17dp 半高圆角
                    .clip(RoundedCornerShape(17.dp))
                    .height(34.dp)
                    .background(container)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = { onCategorySelect(category) }
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    category,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// 新增：统计结果改用 AssetQuery.AssetSummary（原私有 AssetStats 已抽到 AssetQuery.kt，便于单测）

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ItemCard(
    asset: Asset,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
    // 新增（P3）：借出中时显示「借出中 · 借给谁」徽标；null 表示没借出
    activeLoanBorrower: String? = null
) {
    // 性能优化：缓存 Asset 计算属性，用 System.currentTimeMillis() 一次性快照，避免每次重组都 new Date()
    val usedDays = remember(asset.id, asset.purchaseDate) { asset.usedDays() }
    val totalDays = remember(asset.id, asset.expectedYears) { asset.totalDays }
    val progress = remember(asset.id, asset.purchaseDate, asset.expectedYears) { asset.progress() }
    val dailyCost = remember(asset.id, asset.purchasePrice, asset.purchaseDate) { asset.dailyCost() }

    // 状态色取扩展语义 token：圆点/进度条/状态文字各用对应角色
    val extended = LocalExtendedColors.current
    val statusPair = when (asset.status) {
        "已退役" -> extended.statusRetired
        "已售出" -> extended.statusSold
        "已送出" -> extended.statusGifted
        else -> extended.statusActive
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
    CommonCard(
        modifier = modifier
            .fillMaxWidth()
            // 修复：先按卡片圆角裁剪再挂点击，水波纹四角不再溢出成方角
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.surface
        }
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
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // 第二行：价格 + 已使用天数（获赠/其他来源的价格是估值，加前缀说明口径）
                    Text(
                        "${if (asset.acquisitionType == com.example.zhangwu.model.AcquisitionType.PURCHASED) "" else "估值 "}${asset.price} · 已用 ${usedDays} 天",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 新增：收纳位置（有才显示）
                    if (asset.location.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "位置 · ${asset.location}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    // 第三行：日均成本（中性数字，用主文字色，不跟随状态变色）
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            dailyCost,
                            style = NumberMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "/天",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = statusPair.bar,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        // 修复：总天数与状态徽标原来挤在同一行，加了物品来源徽标后宽度不够把「服役中」截断；
                        // 改为上下两行 + FlowRow 自动换行，并按用户要求卡片上不再展示物品来源
                        Text(
                            "已用 ${usedDays}/${totalDays} 天",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // 借出中徽标
                            if (activeLoanBorrower != null) {
                                StatusBadge(
                                    label = "借出中 · $activeLoanBorrower",
                                    // 修复（P0-2）：借出中不是退役，改用中性灰蓝档，不再套退役橙
                                    status = extended.statusGifted,
                                    showDot = false
                                )
                            }
                            StatusBadge(
                                label = asset.status,
                                status = statusPair
                            )
                        }
                    } else {
                        // ===== 未设置年限：只显示状态 =====
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (activeLoanBorrower != null) {
                                StatusBadge(
                                    label = "借出中 · $activeLoanBorrower",
                                    // 修复（P0-2）：借出中不是退役，改用中性灰蓝档，不再套退役橙
                                    status = extended.statusGifted,
                                    showDot = false
                                )
                            }
                            StatusBadge(
                                label = asset.status,
                                status = statusPair
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ZhangwuAppScreenContent(
    allAssets: List<Asset>,
    onInsertAsset: (Asset) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    // 改造（P2）：新增第 4 个一级页「统计」，顺序 资产 / 统计 / 心愿单 / 设置
    val tabs = listOf("资产", "统计", "心愿单", "设置")
    // 改造：资产页图标从"三横线列表图标"（缩到小尺寸显扁）换成方正的口袋/库存图形
    val icons = listOf(Icons.Filled.Inventory2, Icons.Filled.BarChart, Icons.Default.Favorite, Icons.Default.Settings)

    // 新增：三个一级页面装进横向分页器，支持手指左右滑动切换
    val pagerState = rememberPagerState(initialPage = 0) { tabs.size }
    // 统一转场方案：相邻页横移 320ms（Motion.Slow）；跨页（如资产↔设置）不横穿中间页，
    // 淡出 120ms + 淡入 120ms 合计 240ms，不超过「任何动画 ≤ 320ms」上限
    val pageAlpha = remember { Animatable(1f) }
    LaunchedEffect(selectedTab) {
        val target = selectedTab
        val from = pagerState.currentPage
        if (from == target) {
            if (pageAlpha.value != 1f) {
                pageAlpha.animateTo(1f, Motion.tweenFast<Float>())
            }
            return@LaunchedEffect
        }
        if (abs(target - from) <= 1) {
            // 相邻页：跟手横移，和手指滑动同一套节奏
            if (pageAlpha.value != 1f) pageAlpha.snapTo(1f)
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = Motion.tweenSlow<Float>()
            )
        } else {
            // 跨页：先淡出，再直接定位到目标页，最后淡入，避免中间页从眼前飞过
            pageAlpha.animateTo(0f, Motion.tweenFast<Float>())
            pagerState.scrollToPage(target)
            pageAlpha.animateTo(1f, Motion.tweenFast<Float>())
        }
    }
    // 滑页 → 回写 tab 选中态
    // 修复：原来监听 settledPage，必须等滑动完全停稳才亮对应 tab，手指滑过去感觉底栏慢半拍；
    // 改监听 currentPage，滑动过半页就立即高亮目标 tab，和手指跟手
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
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
    // 新增（P3/P4/P6）：订阅、耗材、借出数据从 Room Flow 订阅
    val subscriptionViewModel: SubscriptionViewModel = viewModel()
    val consumableViewModel: ConsumableViewModel = viewModel()
    val loanViewModel: LoanViewModel = viewModel()
    val subscriptions by subscriptionViewModel.subscriptions.collectAsState()
    val consumables by consumableViewModel.consumables.collectAsState()
    val loans by loanViewModel.loans.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 新增：正在编辑的订阅/耗材（null = 新增）
    var editingSubscription by remember { mutableStateOf<Subscription?>(null) }
    var editingConsumable by remember { mutableStateOf<Consumable?>(null) }
    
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
    // 新增（P1）：位置筛选（ALL / NO_LOCATION / 具体位置）
    var selectedLocation by remember { mutableStateOf(AssetQuery.ALL) }
    // 新增（P3）：状态筛选（ALL / 服役中 / 已退役 / 已售出 / 已送出 / 借出中）
    var selectedStatus by remember { mutableStateOf(AssetQuery.ALL) }
    var newTagName by remember { mutableStateOf("") }
    // 新增（P3）：借出中的资产 -> 借给谁（卡片徽标用）；提醒数量（标题铃铛红点用）
    val activeLoanByAsset = remember(loans) {
        loans.filter { !it.isReturned }.associate { it.assetId.toInt() to it.borrower }
    }
    val reminderCount = remember(subscriptions, consumables, loans, allAssets) {
        val assetNames = allAssets.associate { it.id.toLong() to it.name }
        ReminderRules.buildReminders(subscriptions, consumables, loans, assetNames).size
    }

    // ===================== 筛选+排序后的资产列表（核心逻辑） =====================
    // 修复：remember 显式加所有依赖 key，保证输入变化时重建 producer
    // processedAssets 是卡片实际显示的列表，之前因为 key 缺失导致依赖更新后不重算
    val processedAssets by remember(
        selectedCategory,
        selectedTag,
        selectedLocation,
        selectedStatus,
        activeLoanByAsset,
        currentSortType,
        isAscending,
        allAssets
    ) {
        derivedStateOf {
            // 新增：筛选 / 排序抽到 AssetQuery，逻辑不变，方便纯 JVM 单测盯住
            AssetQuery.filterAndSort(
                assets = allAssets,
                category = selectedCategory,
                tag = selectedTag,
                location = selectedLocation,
                status = selectedStatus,
                borrowedAssetIds = activeLoanByAsset.keys,
                sortType = currentSortType,
                ascending = isAscending
            )
        }
    }

    // 统计数据 - 性能优化：单次遍历 allAssets，5 个统计值一起算出（逻辑在 AssetQuery.summarize）
    val displayAssets = processedAssets
    val totalAssets = allAssets.size
    val stats by remember(allAssets) {
        derivedStateOf { AssetQuery.summarize(allAssets) }
    }
    val servingCount = stats.serving
    val retiredCount = stats.retired
    val soldCount = stats.sold
    val giftedCount = stats.gifted
    val totalValue = stats.totalValue
    val totalDailyCost = stats.totalDailyCost

    // 进度条/分段条实色取 bar 角色（纯色块，浅色白底需可见）；分类图标另取 text
    val extendedColors = LocalExtendedColors.current
    val currentServingBar = extendedColors.statusActive.bar
    val currentRetiredBar = extendedColors.statusRetired.bar
    val currentSoldBar = extendedColors.statusSold.bar
    val currentGiftedBar = extendedColors.statusGifted.bar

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
        
        // 心愿单批量操作栏（改造：心愿单页从 tab 1 挪到 tab 2）
        if (selectedTab == 2 && showWishBatchActions && selectedWishes.isNotEmpty()) {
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
                // 统一按压口径（与分类胶囊同一套）：选中态按下换对应按压档 token，未选中只有自带 ripple，
                // 不再自绘半透明按压底色块；颜色变化走 Fast 档 120ms
                val tabInteraction = remember(index) { MutableInteractionSource() }
                val tabPressed by tabInteraction.collectIsPressedAsState()
                val extended = LocalExtendedColors.current
                val targetTabBg = when {
                    selected && tabPressed -> extended.primaryContainerPressed
                    selected -> MaterialTheme.colorScheme.primaryContainer
                    else -> Color.Transparent
                }
                val tabContainer by animateColorAsState(
                    targetValue = targetTabBg,
                    animationSpec = Motion.tweenFast(),
                    label = "tabBg"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(tabContainer)
                        .clickable(
                            interactionSource = tabInteraction,
                            indication = LocalIndication.current
                        ) { selectedTab = index },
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
                        style = MaterialTheme.typography.labelMedium,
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
                                },
                                // 新增（P4）：铃铛进提醒中心，红点显示当前提醒数
                                showReminderIcon = true,
                                reminderCount = reminderCount,
                                onReminderClick = {
                                    currentSubScreen = SubScreenType.REMINDER_CENTER
                                }
                            )
                        }

                        // 资产总览卡片（整宽）
                        item {
                            // 统一卡片：1dp 描边 + 1dp 轻阴影（深色无阴影）
                            CommonCard(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) { // 统一：卡片内边距 16dp
                                    Text("资产总览 ($servingCount/$totalAssets)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    // 改造：总览卡信息层级——日均成本放大高亮（掌物特色：用越久越划算），总资产弱化
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Column {
                                            Text("总资产", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "¥ ${"%.1f".format(totalValue)}",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = NumberSmall
                                            )
                                            // 新增（P2-23）：口径小字，口径以 AssetQuery.summarize 为准（获赠按估值计入，未改计算）
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "获赠物品按估值计入总额",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extendedColors.onSurfaceTertiary
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("日均成本", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(verticalAlignment = Alignment.Bottom) {
                                                Text(
                                                    "¥ ${"%.2f".format(totalDailyCost)}",
                                                    style = MaterialTheme.typography.headlineLarge,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    "/天",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val servingRatio = if (totalAssets == 0) 0f else servingCount.toFloat() / totalAssets
                                        val retiredRatio = if (totalAssets == 0) 0f else retiredCount.toFloat() / totalAssets
                                        val soldRatio = if (totalAssets == 0) 0f else soldCount.toFloat() / totalAssets
                                        val giftedRatio = if (totalAssets == 0) 0f else giftedCount.toFloat() / totalAssets
                                        Box(modifier = Modifier.weight(maxOf(0.001f, servingRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentServingBar))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(modifier = Modifier.weight(maxOf(0.001f, retiredRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentRetiredBar))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(modifier = Modifier.weight(maxOf(0.001f, soldRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentSoldBar))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(modifier = Modifier.weight(maxOf(0.001f, giftedRatio)).height(6.dp).clip(MaterialTheme.shapes.small).background(currentGiftedBar))
                                    }
                                    // 改造：4 个状态胶囊，窄屏自动换行不挤爆
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusBadge(label = "服役中 $servingCount", status = extendedColors.statusActive, showDot = false) // 状态胶囊：浅底+深色文字
                                        StatusBadge(label = "已退役 $retiredCount", status = extendedColors.statusRetired, showDot = false)
                                        StatusBadge(label = "已售出 $soldCount", status = extendedColors.statusSold, showDot = false)
                                        StatusBadge(label = "已送出 $giftedCount", status = extendedColors.statusGifted, showDot = false)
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
                                        }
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
                                            .clip(RoundedCornerShape(17.dp)) // 改造（P1-11）：与分类标签同圆角语言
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
                                            .clip(RoundedCornerShape(17.dp)) // 改造（P1-11）：与分类标签同圆角语言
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
                                // 列表增删连贯动画：合拢用弹簧，淡入淡出走 base 档；仅单条增删生效
                                modifier = Modifier.animateItem(
                                    fadeInSpec = Motion.tweenBase(),
                                    placementSpec = Motion.springMotion<IntOffset>(),
                                    fadeOutSpec = Motion.tweenBase()
                                ),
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
                                isSelected = selectedAssets.contains(asset),
                                // 新增（P3）：借出中徽标
                                activeLoanBorrower = activeLoanByAsset[asset.id]
                            )
                        }

                        // 空状态：用 CommonEmptyState 统一，加"添加资产"行动按钮
                        if (displayAssets.isEmpty()) {
                            item {
                                if (allAssets.isEmpty()) {
                                    CommonEmptyState(
                                        icon = Icons.Default.Inbox,
                                        text = "还没有资产",
                                        buttonText = "添加资产",
                                        onButtonClick = { currentSubScreen = SubScreenType.ADD_ASSET }
                                    )
                                } else {
                                    CommonEmptyState(
                                        icon = Icons.Default.Inbox,
                                        text = "当前筛选条件下没有资产",
                                        buttonText = "查看全部资产",
                                        onButtonClick = {
                                            categoryViewModel.selectCategory("全部")
                                            selectedTag = "全部"
                                            selectedLocation = AssetQuery.ALL
                                            selectedStatus = AssetQuery.ALL
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                // ===================== 统计页面（新增 P2） =====================
                else if (page == 1) {
                    StatsScreen(
                        assets = allAssets,
                        subscriptions = subscriptions
                    )
                }
                // ===================== 心愿单页面（改造：从 page 1 挪到 page 2） =====================
                else if (page == 2) {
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
                        // 改造（v4）：恢复回调统一走整包 BackupData
                        onRestoreSuccess = { data ->
                            assetViewModel.restoreAllAssets(data.assets)
                            wishViewModel.insertAll(data.wishlist)
                            categoryViewModel.restoreCategories(data.categories)
                            subscriptionViewModel.restoreAll(data.subscriptions)
                            consumableViewModel.restoreAll(data.consumables)
                            loanViewModel.restoreAll(data.loans)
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
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "添加资产")
                        }
                    }
                } else if (selectedTab == 2) {
                    Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                        FloatingActionButton(
                            onClick = { currentSubScreen = SubScreenType.ADD_WISHLIST },
                            containerColor = MaterialTheme.colorScheme.primary, // 深色模式适配：使用动态主题色
                            contentColor = MaterialTheme.colorScheme.onPrimary, // 深色模式适配：使用动态主题色
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 104.dp, end = 24.dp) // 与资产页保持一致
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
                val isBack = targetState == null || targetState.navDepth() < initialState.navDepth()
                if (!isBack) {
                    // 进入子页面：新页面从右侧滑入，旧页面向左轻微让位
                    slideInHorizontally(animationSpec = SubScreenTransitionSpec) { fullWidth -> fullWidth } togetherWith
                        slideOutHorizontally(animationSpec = SubScreenTransitionSpec) { fullWidth -> -fullWidth / 4 }
                } else {
                    // 返回上一级：当前页从右侧滑出，上一级从左侧轻微归位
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
                        filterRule = { asset, query -> AssetQuery.matchesQuery(asset, query) },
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
                        // 新增（v4）：带上新表数据，备份/恢复/云端上传才不丢
                        subscriptionsList = subscriptions,
                        consumablesList = consumables,
                        loansList = loans,
                        // 改造（2026-12-23）：快照合并入口移到电脑端 tools/zhangwu.py 走 adb 广播，
                        // 页面不再保留手动导入按钮与 onApplyMerge 回调
                        onRestoreSuccess = { data ->
                            assetViewModel.restoreAllAssets(data.assets)
                            wishViewModel.insertAll(data.wishlist)
                            categoryViewModel.restoreCategories(data.categories)
                            subscriptionViewModel.restoreAll(data.subscriptions)
                            consumableViewModel.restoreAll(data.consumables)
                            loanViewModel.restoreAll(data.loans)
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
            // 新增（P4）：提醒中心
            SubScreenType.REMINDER_CENTER -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    ReminderCenterScreen(
                        allAssets = allAssets,
                        onBackClick = { currentSubScreen = null },
                        onEditSubscription = { sub ->
                            editingSubscription = sub
                            currentSubScreen = SubScreenType.SUBSCRIPTION_EDIT
                        },
                        onEditConsumable = { con ->
                            editingConsumable = con
                            currentSubScreen = SubScreenType.CONSUMABLE_EDIT
                        },
                        onOpenAsset = { asset ->
                            currentEditingAsset = asset
                            currentSubScreen = SubScreenType.EDIT_ASSET
                        }
                    )
                    BackHandler { currentSubScreen = null }
                }
            }
            // 新增（P4）：订阅新增/编辑
            SubScreenType.SUBSCRIPTION_EDIT -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    SubscriptionEditScreen(
                        subscription = editingSubscription,
                        onBackClick = { currentSubScreen = SubScreenType.REMINDER_CENTER },
                        onSave = { sub ->
                            subscriptionViewModel.save(sub)
                            ReminderScheduler.checkNow(context)
                        },
                        onDelete = { sub ->
                            subscriptionViewModel.delete(sub)
                            ReminderScheduler.checkNow(context)
                        },
                        onBackAfterSave = { currentSubScreen = SubScreenType.REMINDER_CENTER }
                    )
                    BackHandler { currentSubScreen = SubScreenType.REMINDER_CENTER }
                }
            }
            // 新增（P4）：耗材新增/编辑
            SubScreenType.CONSUMABLE_EDIT -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    ConsumableEditScreen(
                        consumable = editingConsumable,
                        onBackClick = { currentSubScreen = SubScreenType.REMINDER_CENTER },
                        onSave = { con ->
                            consumableViewModel.save(con)
                            ReminderScheduler.checkNow(context)
                        },
                        onDelete = { con ->
                            consumableViewModel.delete(con)
                            ReminderScheduler.checkNow(context)
                        },
                        onBackAfterSave = { currentSubScreen = SubScreenType.REMINDER_CENTER }
                    )
                    BackHandler { currentSubScreen = SubScreenType.REMINDER_CENTER }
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
                                        selectedColor = MaterialTheme.colorScheme.primary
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
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary // 修复（P1-12）：走 token，不再写死白色
                                ),
                                border = null
                            )
                            FilterChip(
                                selected = isAscending,
                                onClick = { isAscending = true },
                                label = { Text("正序") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary // 修复（P1-12）：走 token，不再写死白色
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
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary // 修复（P1-12）：走 token，不再写死白色
                        )
                    ) {
                        Text("确定", style = ButtonLabel)
                    }
                }
            }
        }

        // ===================== 标签筛选（改造：和排序统一成底部面板，不再用居中对话框） =====================
        if (showFilterDialog) {
            // 提取所有唯一标签 + 位置（新增 P1：位置筛选）
            val allTags = remember(allAssets) { allAssets.flatMap { it.tags }.distinct().sorted() }
            val tagsWithAll = remember(allTags) { listOf("全部") + allTags }
            val allLocations = remember(allAssets) {
                allAssets.map { it.location.trim() }.filter { it.isNotBlank() }.distinct().sorted()
            }
            val locationOptions = remember(allLocations) {
                listOf(AssetQuery.ALL, AssetQuery.NO_LOCATION) + allLocations
            }
            val statusOptions = remember {
                listOf(AssetQuery.ALL, "服役中", "已退役", "已售出", "已送出", AssetQuery.BORROWED)
            }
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
                        "筛选",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    // 新增（P3）：状态筛选（含借出中）
                    Text(
                        "状态筛选",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        statusOptions.forEach { st ->
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(st) }
                            )
                        }
                    }
                    Text(
                        "位置筛选",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 新增（P1）：按收纳位置筛选（全部 / 未填位置 / 具体位置）
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        locationOptions.forEach { loc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { selectedLocation = loc }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedLocation == loc,
                                    onClick = { selectedLocation = loc },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (loc == AssetQuery.NO_LOCATION) "未填位置" else loc,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                    Text(
                        "标签筛选",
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
                                        selectedColor = MaterialTheme.colorScheme.primary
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
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary // 修复（P1-12）：走 token，不再写死白色
                        )
                    ) {
                        Text("确定", style = ButtonLabel)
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
