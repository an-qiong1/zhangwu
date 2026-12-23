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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Image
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
import com.example.zhangwu.model.WishItem
import com.example.zhangwu.ui.theme.LocalExtendedColors
import com.example.zhangwu.viewmodel.WishViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)

/**
 * 添加心愿页面
 * @param onBackClick 返回按钮点击回调
 * @param onSaveWishlist 保存心愿回调
 */
@Composable
fun AddWishScreen(
    onBackClick: () -> Unit,
    onSaveWishlist: (WishItem) -> Unit
) {
    val context = LocalContext.current
    val extended = LocalExtendedColors.current
    val scrollState = rememberScrollState()
    // 表单状态
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var targetDate by remember { mutableStateOf("") }
    var remark by remember { mutableStateOf("") }
    var wishImageUri by remember { mutableStateOf<Uri?>(null) }

    // 新增：快速添加弹窗
    var showSmartAddDialog by remember { mutableStateOf(false) }
    // 心愿模型无品类字段 → 品类匹配结果仅内部使用不落库，传空列表即可

    // 图片选择器
    val scope = rememberCoroutineScope()
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        // 修复：选图即压缩成缩略图再预览（大图不在内存里撑）；压缩在后台线程做，不卡界面
        if (uri != null) {
            scope.launch {
                // 修复：压缩失败绝不回退存 content:// 临时地址（会导致备份恢复和删原图后丢图）
                val compressed = ImageCompressor.compressAsync(context, uri)
                if (compressed != null) {
                    wishImageUri = compressed
                } else {
                    Toast.makeText(context, "图片处理失败，请重选", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 修复：添加日期选择器状态
    var showTargetDatePicker by remember { mutableStateOf(false) }
    val targetDatePickerState = rememberDatePickerState()

    // 日期格式化
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.CHINA) }
    fun onDateSelected(date: Long): String = dateFormat.format(Date(date))
    
    // 统一：与添加资产等二级页一致，使用 CommonPageTitle + systemBarsPadding
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        CommonPageTitle(
            title = "添加心愿",
            showBackButton = true,
            onBackClick = onBackClick
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 新增：快速添加入口（粘贴文本 / 购物截图 OCR → 自动填表）
            CommonCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSmartAddDialog = true }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "快速添加",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "粘贴文本或截图，自动填表",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
                    Text("心愿图片", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { imagePickerLauncher.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        if (wishImageUri != null) {
                            AsyncImage(
                                model = wishImageUri,
                                contentDescription = "心愿图片",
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
                        text = "点击上传",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // 2. 心愿名称
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("心愿名称") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            
            // 目标价格
            OutlinedTextField(
                value = price,
                onValueChange = { price = it },
                label = { Text("目标价格") },
                // 改造：补 ¥ 前缀，与资产表单价格框一致
                leadingIcon = { Text("¥", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            
            // 目标日期
            OutlinedTextField(
                value = targetDate,
                // 改造：日期只读，只能点右侧日历选择，不再允许手敲文本
                onValueChange = {},
                readOnly = true,
                label = { Text("目标日期 (yyyy-MM-dd)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                // 修复：添加右侧可点击日历图标，与添加资产页保持一致
                trailingIcon = {
                    IconButton(onClick = { showTargetDatePicker = true }) {
                        Icon(
                            Icons.Default.CalendarMonth, 
                            "选择日期",
                            tint = MaterialTheme.colorScheme.primary // 修复：使用Material You动态主色
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))

            // 备注
            OutlinedTextField(
                value = remark,
                onValueChange = { remark = it },
                label = { Text("备注") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                maxLines = 3
            )
            Spacer(modifier = Modifier.height(24.dp))
            
            // 保存按钮；必填未齐时禁用，走禁用档配色
            val canSave = name.isNotBlank() && price.isNotBlank()
            Button(
                onClick = {
                    // 修复：添加心愿页的数据回传逻辑
                    // 验证输入
                    if (name.isNotEmpty() && price.isNotEmpty()) {
                        val wishItem = WishItem(
                            name = name,
                            price = price.toDoubleOrNull() ?: 0.0,
                            targetDate = targetDate,
                            remark = remark,
                            imageUri = wishImageUri?.toString() ?: ""
                        )
                        // 回传数据
                        onSaveWishlist(wishItem)
                        // 返回上一页
                        onBackClick()
                    } else {
                        Toast.makeText(context, "请填写完整基础信息", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = extended.primaryDisabled,
                    disabledContentColor = extended.disabledText
                ), // 深色模式适配：使用动态主题色
                // 统一：主按钮圆角与资产表单页一致（16dp），不再用 12dp
                shape = MaterialTheme.shapes.medium
            ) {
                Text("保存")
            }
        }
    }
    
    // 修复：添加日期选择器弹窗
    if (showTargetDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showTargetDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    targetDatePickerState.selectedDateMillis?.let {
                        targetDate = onDateSelected(it)
                    }
                    showTargetDatePicker = false
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTargetDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = targetDatePickerState)
        }
    }

    // 新增：快速添加弹窗 → 解析结果「填入表单」
    if (showSmartAddDialog) {
        SmartAddDialog(
            onDismiss = { showSmartAddDialog = false },
            categories = emptyList(), // 心愿模型无品类字段
            onApply = { result ->
                // 填入表单各字段（用户确认保存时才会真正写入）
                name = result.name
                if (result.price != null) {
                    price = if (result.price == result.price.toLong().toDouble()) {
                        result.price.toLong().toString()
                    } else {
                        result.price.toString()
                    }
                }
                if (result.date.isNotBlank()) {
                    targetDate = result.date
                }
                // 截图落盘路径 → 直接作为心愿图片（已是 filesDir/images 下的小图，仍压缩成 thumb_ 缩略图统一口径）
                if (result.imagePath.isNotBlank()) {
                    scope.launch {
                        wishImageUri = Uri.fromFile(java.io.File(result.imagePath)).let {
                            ImageCompressor.compressAsync(context, it) ?: it
                        }
                    }
                }
                Toast.makeText(context, "已填入，请确认后保存", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
