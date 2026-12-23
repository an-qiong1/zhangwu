package com.example.zhangwu

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.zhangwu.model.AcquisitionType
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.AssetStatus
import com.example.zhangwu.model.Loan
import com.example.zhangwu.ui.theme.ButtonLabel
import com.example.zhangwu.ui.theme.LocalExtendedColors
import com.example.zhangwu.viewmodel.AssetViewModel
import com.example.zhangwu.viewmodel.CategoryViewModel
import com.example.zhangwu.viewmodel.LoanViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch

/**
 * 编辑资产页面
 * @param asset 要编辑的资产
 * @param onBackClick 返回按钮点击回调
 * @param onSaveAsset 保存资产回调
 * @param onDeleteAsset 删除资产回调
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditAssetScreen(
    asset: Asset,
    onBackClick: () -> Unit,
    onSaveAsset: (Asset) -> Unit,
    onDeleteAsset: (Asset) -> Unit
) {
    val context = LocalContext.current
    val extended = LocalExtendedColors.current
    val scrollState = rememberScrollState()
    // 修复：添加CategoryViewModel实例，用于获取分类列表
    val categoryViewModel: CategoryViewModel = viewModel()
    val categoryList by categoryViewModel.categoryList.collectAsState()
    // 新增：历史位置建议
    val assetViewModel: AssetViewModel = viewModel()
    val allAssets by assetViewModel.allAssets.collectAsState(initial = emptyList())
    val locationSuggestions = remember(allAssets) {
        allAssets.map { it.location.trim() }.filter { it.isNotBlank() }.distinct()
    }
    // 新增（P3）：这件资产的借出记录
    val loanViewModel: LoanViewModel = viewModel()
    val allLoans by loanViewModel.loans.collectAsState()
    val assetLoans = remember(allLoans, asset.id) {
        allLoans.filter { it.assetId == asset.id.toLong() }.sortedByDescending { it.lendDate }
    }
    val activeLoan: Loan? = remember(assetLoans) { assetLoans.firstOrNull { !it.isReturned } }
    var showLendDialog by remember { mutableStateOf(false) }
    var showLoanConflictDialog by remember { mutableStateOf(false) }
    // 借出登记弹窗表单状态
    var lendBorrower by remember { mutableStateOf("") }
    var lendDate by remember { mutableStateOf(DateHelper.formatDate(DateHelper.todayStart())) }
    var lendExpectedReturn by remember { mutableStateOf("") }
    var lendNote by remember { mutableStateOf("") }
    // ===================== 表单状态 =====================
    var assetImageUri by remember { mutableStateOf<Uri?>(asset.imageUri?.let { Uri.parse(it) }) }
    var assetName by remember { mutableStateOf(asset.name) }
    // 新增：来源与收纳位置
    var acquisitionType by remember { mutableStateOf(asset.acquisitionType) }
    var location by remember { mutableStateOf(asset.location) }
    var purchasePrice by remember { mutableStateOf(asset.purchasePrice.toString()) }
    var expectedYears by remember { mutableStateOf(if (asset.expectedYears > 0) asset.expectedYears.toString() else "") }
    var purchaseDate by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(asset.purchaseDate))) }
    var assetStatus by remember { mutableStateOf(asset.status) }
    var sellDate by remember { mutableStateOf(asset.sellDate?.let { SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(it)) } ?: "") }
    var sellPrice by remember { mutableStateOf(asset.sellPrice?.toString() ?: "") }
    var remark by remember { mutableStateOf(asset.remark) }
    // 修复：添加品类选择相关状态
    var selectedCategory by remember { mutableStateOf(asset.category) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    // 新增：标签支持
    var tags by remember { mutableStateOf(asset.tags) }
    var newTag by remember { mutableStateOf("") }
    var showTagDialog by remember { mutableStateOf(false) }
    // 新增：是否参与资产总览金额统计
    var includeInSummary by remember { mutableStateOf(asset.includeInSummary) }
    // 日期选择器
    var showPurchaseDatePicker by remember { mutableStateOf(false) }
    var showSellDatePicker by remember { mutableStateOf(false) }
    val purchaseDatePickerState = rememberDatePickerState(initialSelectedDateMillis = asset.purchaseDate)
    val sellDatePickerState = rememberDatePickerState(initialSelectedDateMillis = asset.sellDate)
    // 图片选择器
    val scope = rememberCoroutineScope()
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        // 修复：选图即压缩成缩略图再预览（大图不在内存里撑，保存时不再压）；压缩在后台线程做，不卡界面
        if (uri != null) {
            scope.launch {
                // 修复：压缩失败绝不回退存 content:// 临时地址，保留原图并提示
                val compressed = ImageCompressor.compressAsync(context, uri)
                if (compressed != null) {
                    assetImageUri = compressed
                } else {
                    Toast.makeText(context, "图片处理失败，请重选", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    // 日期格式化
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.CHINA) }
    fun onDateSelected(date: Long): String = dateFormat.format(Date(date))
    // ===================== 表单保存 =====================
    fun performSave() {
        val updatedAsset = asset.copy(
            name = assetName,
            purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
            purchaseDate = dateFormat.parse(purchaseDate)?.time ?: System.currentTimeMillis(),
            expectedYears = expectedYears.toIntOrNull() ?: 0,
            status = assetStatus,
            // 修复：处置时间留空时不再直接 parse 崩掉
            sellDate = if (assetStatus != AssetStatus.SERVING) runCatching { dateFormat.parse(sellDate)?.time }.getOrNull() else null,
            // 改造：只有已售出才记售价；已送出/已退役不算收入
            sellPrice = if (assetStatus == AssetStatus.SOLD) sellPrice.toDoubleOrNull() else null,
            remark = remark,
            imageUri = assetImageUri?.toString(),
            category = selectedCategory,
            tags = tags,
            includeInSummary = includeInSummary,
            location = location.trim(),
            acquisitionType = acquisitionType
        )
        onSaveAsset(updatedAsset)
        Toast.makeText(context, "编辑成功", Toast.LENGTH_SHORT).show()
        onBackClick()
    }

    fun saveAsset() {
        val priceRequired = acquisitionType == AcquisitionType.PURCHASED
        if (assetName.isBlank() || purchaseDate.isBlank() || (priceRequired && purchasePrice.isBlank())) {
            Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
            return
        }
        // 新增（P3）：还在借出中的资产要改处置状态，先弹提示确认归还
        if (activeLoan != null && assetStatus != AssetStatus.SERVING) {
            showLoanConflictDialog = true
            return
        }
        performSave()
    }
    // ===================== 页面布局 =====================
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        // 统一标题栏
        CommonPageTitle(
            title = "编辑资产",
            showBackButton = true,
            onBackClick = onBackClick
        )
        // 表单内容区域
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 图片上传区域
            CommonCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("资产图片", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { imagePickerLauncher.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        if (assetImageUri != null) {
                            AsyncImage(
                                model = assetImageUri,
                                contentDescription = "资产图片",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = "上传图片",
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "点击上传图片",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // 2. 资产名称
            OutlinedTextField(
                value = assetName,
                onValueChange = { assetName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("资产名称") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            // 3. 来源选择（新增：自购 / 获赠 / 其他）
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("物品来源", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AcquisitionType.entries.forEach { type ->
                        FilterChip(
                            selected = acquisitionType == type,
                            onClick = { acquisitionType = type },
                            label = { Text(type.displayName) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            // 购入价格（获赠/其他改为「估值（选填）」）
            OutlinedTextField(
                value = purchasePrice,
                onValueChange = { purchasePrice = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (acquisitionType == AcquisitionType.PURCHASED) "购入价格" else "估值（选填）") },
                supportingText = if (acquisitionType != AcquisitionType.PURCHASED) {
                    { Text("不计入花销支出，估值只用于资产总览", style = MaterialTheme.typography.bodySmall) }
                } else null,
                leadingIcon = { Text("¥", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            // 新增：收纳位置
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("收纳位置（选填）") },
                    placeholder = { Text("如：主卧衣柜第2层") },
                    leadingIcon = { Icon(Icons.Default.Place, null) },
                    trailingIcon = if (location.isNotBlank()) {
                        {
                            IconButton(onClick = { location = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "清空位置")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                val picks = locationSuggestions.filter { it != location }
                if (picks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        picks.forEach { loc ->
                            AssistChip(onClick = { location = loc }, label = { Text(loc) })
                        }
                    }
                }
            }
            // 预期使用年限（可选）
            OutlinedTextField(
                value = expectedYears,
                onValueChange = { expectedYears = it.filter { c -> c.isDigit() } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("预期使用年限（选填）") },
                supportingText = { Text("留空则不计算日均成本和进度", style = MaterialTheme.typography.bodySmall) },
                trailingIcon = { Text("年", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            // 4. 品类选择
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("品类选择", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = selectedCategory,
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    readOnly = true,
                    trailingIcon = {
                        IconButton(onClick = { showCategoryDialog = true }) {
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "选择品类",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            // 新增：标签管理
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("标签", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { showTagDialog = true }, modifier = Modifier.padding(0.dp)) {
                        Text("管理标签")
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = if (tags.isNotEmpty()) tags.joinToString(", ") else "暂无标签",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    readOnly = true,
                    trailingIcon = {
                        IconButton(onClick = { showTagDialog = true }) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "管理标签",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    singleLine = false,
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            // 5. 购买时间
            OutlinedTextField(
                value = purchaseDate,
                onValueChange = { purchaseDate = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("购买时间 (yyyy-MM-dd)") },
                // 修复：移除左侧无效日历图标，只保留右侧可点击图标
                trailingIcon = {
                    IconButton(onClick = { showPurchaseDatePicker = true }) {
                        Icon(
                            Icons.Default.CalendarMonth, 
                            "选择日期",
                            tint = MaterialTheme.colorScheme.primary // 修复：使用Material You动态主色
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            // 6. 资产状态选择
            CommonCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("资产状态", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    // 改造：新增「已送出」状态，窄屏自动换行
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssetStatus.ALL.forEach { status ->
                            StatusRadioButton(status, assetStatus) { assetStatus = it }
                        }
                    }
                }
            }
            // 新增：总览统计开关
            CommonCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("参与资产总览统计", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "关闭后不计入总资产价值与日均总成本（卡片自身仍显示）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = includeInSummary,
                        onCheckedChange = { includeInSummary = it }
                    )
                }
            }
            // 7. 退役/售出/送出补充信息
            if (assetStatus != AssetStatus.SERVING) {
                CommonCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("售出/送出/退役信息", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = sellDate,
                            onValueChange = { sellDate = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("处置时间") },
                            // 修复：移除左侧无效日历图标，只保留右侧可点击图标
                            trailingIcon = {
                                IconButton(onClick = { showSellDatePicker = true }) {
                                    Icon(
                                        Icons.Default.CalendarMonth, 
                                        "选择日期",
                                        tint = MaterialTheme.colorScheme.primary // 修复：使用Material You动态主色
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        // 改造：只有已售出才填售价；送出/退役没有收入
                        if (assetStatus == AssetStatus.SOLD) {
                            OutlinedTextField(
                                value = sellPrice,
                                onValueChange = { sellPrice = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("售出价格") },
                                leadingIcon = { Text("¥", color = MaterialTheme.colorScheme.onSurfaceVariant) }, // 修复：将美元符号替换为人民币符号
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        if (assetStatus == AssetStatus.GIFTED) {
                            Text(
                                "送出不计收入；送给谁可以写在备注里",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            // 8. 备注
            OutlinedTextField(
                value = remark,
                onValueChange = { remark = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注信息") },
                leadingIcon = { Icon(Icons.Default.Description, null) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(12.dp)
            )
            // 新增（P3）：借出登记
            CommonCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("借出登记", style = MaterialTheme.typography.titleMedium)
                        if (activeLoan == null) {
                            OutlinedButton(onClick = {
                                lendBorrower = ""
                                lendDate = DateHelper.formatDate(DateHelper.todayStart())
                                lendExpectedReturn = ""
                                lendNote = ""
                                showLendDialog = true
                            }) { Text("登记借出") }
                        }
                    }
                    if (activeLoan != null) {
                        val overdue = activeLoan.expectedReturnDate != null &&
                            DateHelper.daysBetween(DateHelper.todayStart(), activeLoan.expectedReturnDate) < 0L
                        Text(
                            "借出中 · 借给 ${activeLoan.borrower} · ${DateHelper.formatDate(activeLoan.lendDate)} 借出" +
                                (activeLoan.expectedReturnDate?.let { " · 预计 ${DateHelper.formatDate(it)} 归还" } ?: "") +
                                if (overdue) "（已逾期）" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                        if (activeLoan.note.isNotBlank()) {
                            Text(
                                "备注：${activeLoan.note}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { loanViewModel.markReturned(activeLoan) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("已归还") }
                    } else {
                        Text(
                            "借出中会在卡片上显示「借出中 · 借给谁」，逾期会进提醒中心",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val history = assetLoans.filter { it.isReturned }
                    if (history.isNotEmpty()) {
                        Text(
                            "历史借出（${history.size} 条）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        history.take(5).forEach { loan ->
                            Text(
                                "已归还 · ${loan.borrower} · ${DateHelper.formatDate(loan.lendDate)} → ${DateHelper.formatDate(loan.returnedDate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        // 9. 操作按钮
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 删除按钮
            Button(
                onClick = {
                    // 修复：添加删除物品功能
                    // 新增（P3）：连带清理这件资产的借出记录，不留孤儿数据
                    assetLoans.forEach { loanViewModel.delete(it) }
                    onDeleteAsset(asset)
                    Toast.makeText(context, "删除成功", Toast.LENGTH_SHORT).show()
                    onBackClick()
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = "删除")
                Spacer(modifier = Modifier.width(8.dp))
                Text("删除资产", style = ButtonLabel)
            }
            // 保存按钮；必填未齐时禁用，走禁用档配色
            val canSave = assetName.isNotBlank() && purchaseDate.isNotBlank() &&
                (acquisitionType != AcquisitionType.PURCHASED || purchasePrice.isNotBlank())
            Button(
                onClick = { saveAsset() },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = extended.primaryDisabled,
                    disabledContentColor = extended.disabledText
                )
            ) {
                Text("保存修改", style = ButtonLabel)
            }
        }
    }
    // 日期选择器弹窗
    if (showPurchaseDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showPurchaseDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    purchaseDatePickerState.selectedDateMillis?.let {
                        purchaseDate = onDateSelected(it)
                    }
                    showPurchaseDatePicker = false
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurchaseDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = purchaseDatePickerState)
        }
    }
    if (showSellDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showSellDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    sellDatePickerState.selectedDateMillis?.let {
                        sellDate = onDateSelected(it)
                    }
                    showSellDatePicker = false
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSellDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = sellDatePickerState)
        }
    }
    // 新增（P3）：登记借出弹窗
    if (showLendDialog) {
        AlertDialog(
            onDismissRequest = { showLendDialog = false },
            title = { Text("登记借出") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lendBorrower,
                        onValueChange = { lendBorrower = it },
                        label = { Text("借给谁") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = lendDate,
                        onValueChange = { lendDate = it },
                        label = { Text("借出日期（yyyy-MM-dd）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = lendExpectedReturn,
                        onValueChange = { lendExpectedReturn = it },
                        label = { Text("预计归还日期（选填）") },
                        placeholder = { Text("yyyy-MM-dd") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = lendNote,
                        onValueChange = { lendNote = it },
                        label = { Text("备注（选填）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val lendAt = DateHelper.parseDate(lendDate)
                    if (lendBorrower.isBlank() || lendAt == null) {
                        Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    val expected = if (lendExpectedReturn.isBlank()) null else DateHelper.parseDate(lendExpectedReturn)
                    if (lendExpectedReturn.isNotBlank() && expected == null) {
                        Toast.makeText(context, "预计归还日期格式不对，应为 yyyy-MM-dd", Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    loanViewModel.lend(asset.id.toLong(), lendBorrower, lendAt, expected, lendNote)
                    showLendDialog = false
                    ReminderScheduler.checkNow(context)
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showLendDialog = false }) { Text("取消") }
            }
        )
    }
    // 新增（P3）：借出中要处置/送人/售出时，提示先归还
    if (showLoanConflictDialog && activeLoan != null) {
        AlertDialog(
            onDismissRequest = { showLoanConflictDialog = false },
            title = { Text("物品还在借出中") },
            text = {
                Text("「${asset.name}」正借给 ${activeLoan.borrower}，还没归还。要先标记已归还，再保存为「$assetStatus」吗？")
            },
            confirmButton = {
                TextButton(onClick = {
                    loanViewModel.markReturned(activeLoan)
                    showLoanConflictDialog = false
                    performSave()
                }) { Text("标记归还并保存") }
            },
            dismissButton = {
                TextButton(onClick = { showLoanConflictDialog = false }) { Text("取消") }
            }
        )
    }
    // 品类选择弹窗
    if (showCategoryDialog) {
        ModalBottomSheet(
            onDismissRequest = { showCategoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 弹窗标题
                Text(
                    "选择品类",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // 分类列表
                categoryList.forEach { category ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { 
                                selectedCategory = category
                                showCategoryDialog = false
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedCategory == category,
                            onClick = { 
                                selectedCategory = category
                                showCategoryDialog = false
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            category,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                // 取消按钮
                Button(
                    onClick = { showCategoryDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("取消", style = ButtonLabel)
                }
            }
        }
    }

    // 标签管理弹窗
    if (showTagDialog) {
        ModalBottomSheet(
            onDismissRequest = { showTagDialog = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 弹窗标题
                Text(
                    "管理标签",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // 添加标签输入框
                OutlinedTextField(
                    value = newTag,
                    onValueChange = { newTag = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("添加新标签") },
                    trailingIcon = {
                        IconButton(onClick = {
                            if (newTag.isNotBlank() && !tags.contains(newTag)) {
                                tags = tags + newTag
                                newTag = ""
                            }
                        }) {
                            Icon(
                                Icons.Default.Add,
                                "添加标签",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    singleLine = true
                )

                // 已添加标签列表
                if (tags.isNotEmpty()) {
                    Text(
                        "已添加标签",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { },
                                label = { Text(tag) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "删除标签",
                                        modifier = Modifier
                                            .size(InputChipDefaults.IconSize)
                                            .clickable {
                                                tags = tags.filter { it != tag }
                                            }
                                    )
                                }
                            )
                        }
                    }
                }

                // 确定按钮
                Button(
                    onClick = { showTagDialog = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("确定", style = ButtonLabel)
                }
            }
        }
    }
}
