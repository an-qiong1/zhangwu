package com.example.zhangwu

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import com.example.zhangwu.viewmodel.WebDavViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * 备份恢复页面
 * 功能：本地自包含 zip 备份/恢复（含图片）+ WebDAV 坚果云同步
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    onBackClick: () -> Unit,
    assetsList: List<Asset>,
    wishlistItems: List<WishItem>,
    categoriesList: List<String>,
    onRestoreSuccess: (List<Asset>, List<WishItem>, List<String>) -> Unit
) {
    val context = LocalContext.current
    // 改造：改用全局 Gson 单例，不在每次进入页面时重复创建
    val gson = GsonProvider.gson
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val webDavViewModel: WebDavViewModel = viewModel()

    val webDavConfig by webDavViewModel.config.collectAsState()
    val lastSyncTime by webDavViewModel.lastSyncTime.collectAsState()
    val syncState by webDavViewModel.syncState.collectAsState()

    // 弹窗状态
    var showLoadingDialog by remember { mutableStateOf(false) }
    var dialogMessage by remember { mutableStateOf("") }
    var dialogDismissJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // WebDAV 配置弹窗
    var showWebDavConfigDialog by remember { mutableStateOf(false) }
    // 恢复确认弹窗
    var pendingRestoreData by remember { mutableStateOf<BackupData?>(null) }
    // 本地导入恢复确认弹窗（与云端恢复共用同一套确认交互）
    var pendingLocalRestoreData by remember { mutableStateOf<BackupData?>(null) }

    // 同步状态变化时更新弹窗
    LaunchedEffect(syncState) {
        when (val s = syncState) {
            is WebDavViewModel.SyncState.Syncing -> {
                showLoadingDialog = true
                dialogMessage = s.message
            }
            is WebDavViewModel.SyncState.Success -> {
                showLoadingDialog = true
                dialogMessage = s.message
                dialogDismissJob?.cancel()
                dialogDismissJob = scope.launch { delay(2000); showLoadingDialog = false }
                webDavViewModel.resetState()
            }
            is WebDavViewModel.SyncState.Error -> {
                showLoadingDialog = true
                dialogMessage = "失败：${s.message}"
                dialogDismissJob?.cancel()
                dialogDismissJob = scope.launch { delay(3000); showLoadingDialog = false }
                webDavViewModel.resetState()
            }
            else -> {}
        }
    }

    // 本地导出 launcher —— 改造：导出自包含 zip（backup.json + images/），图片不再丢失
    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        showLoadingDialog = true
        dialogMessage = "正在导出数据..."
        dialogDismissJob?.cancel()
        val backupData = BackupData(
            assets = assetsList,
            wishlist = wishlistItems,
            categories = categoriesList,
            backupTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())
        )
        try {
            val imagesDir = java.io.File(context.filesDir, "images")
            val zipBytes = BackupArchive.pack(backupData, imagesDir, gson)
            context.contentResolver.openOutputStream(uri)?.use { it.write(zipBytes) }
            dialogMessage = "备份成功！\n文件已保存到Download文件夹"
        } catch (e: Exception) {
            dialogMessage = "备份失败：${e.message}"
        } finally {
            dialogDismissJob = scope.launch { delay(3000); showLoadingDialog = false }
        }
    }

    // 本地导入 launcher —— 改造：先解包图片再导库；兼容旧纯 JSON 备份
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        showLoadingDialog = true
        dialogMessage = "正在恢复数据..."
        dialogDismissJob?.cancel()
        scope.launch {
            try {
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes == null || bytes.isEmpty()) {
                    dialogMessage = "备份文件为空"
                    return@launch
                }
                val imagesDir = java.io.File(context.filesDir, "images")
                val backupData = BackupArchive.unpack(bytes, imagesDir, gson)
                // 统一：覆盖类操作先弹确认框，用户确认后才写库
                pendingLocalRestoreData = backupData
                showLoadingDialog = false
            } catch (e: Exception) {
                dialogMessage = "恢复失败：${e.message}"
            } finally {
                delay(3000)
                showLoadingDialog = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .systemBarsPadding()
        ) {
            CommonPageTitle(
                title = "备份与恢复",
                showBackButton = true,
                onBackClick = onBackClick
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ========== 本地备份 ==========
                CommonSectionTitle("本地备份")
                // 统一：展示卡 20dp 圆角 + 4dp 阴影，分组列表带分割线，与设置页一致
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(4.dp)
                ) {
                    Column {
                        // 修复：点击必须显式走 onClick，写成尾随 lambda 会绑定到 trailing 插槽，导致每次重组都启动文件选择器
                        CommonSettingRow(
                            title = "导出数据备份",
                            subtitle = "保存到本地 zip 文件（含图片）",
                            icon = Icons.Default.Download,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = {
                                val fileName = "掌物_备份_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())}.zip"
                                saveFileLauncher.launch(fileName)
                            }
                        )
                        BackupSettingDivider()
                        CommonSettingRow(
                            title = "导入数据恢复",
                            subtitle = "从本地 zip 文件恢复（含图片，覆盖当前）",
                            icon = Icons.Default.Upload,
                            tint = MaterialTheme.colorScheme.tertiary,
                            onClick = {
                                importFileLauncher.launch(arrayOf("application/zip", "application/json", "application/octet-stream"))
                            }
                        )
                    }
                }

                // ========== WebDAV 坚果云同步 ==========
                CommonSectionTitle("坚果云 WebDAV 同步")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(4.dp)
                ) {
                    Column {
                        // 配置状态行（配置按钮不触发整行点击，单独布局）
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CommonIconBadge(
                                icon = Icons.Default.Cloud,
                                tint = if (webDavConfig.isConfigured) MaterialTheme.colorScheme.primary
                                       else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (webDavConfig.isConfigured) "已配置" else "未配置",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    if (webDavConfig.isConfigured) "账号：${webDavConfig.username}"
                                    else "请点击右侧按钮配置坚果云账号",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (lastSyncTime.isNotEmpty()) {
                                    Text(
                                        "上次同步：$lastSyncTime",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { showWebDavConfigDialog = true }) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("配置")
                            }
                        }
                        BackupSettingDivider()
                        // 修复：同上，点击必须用 onClick = {}，否则每次重组都会真的发起上传
                        CommonSettingRow(
                            title = "上传到坚果云",
                            subtitle = "把当前数据同步到云端（覆盖）",
                            icon = Icons.Default.CloudUpload,
                            tint = MaterialTheme.colorScheme.tertiary,
                            onClick = {
                                if (!webDavConfig.isConfigured) {
                                    Toast.makeText(context, "请先配置坚果云账号", Toast.LENGTH_SHORT).show()
                                    showWebDavConfigDialog = true
                                } else {
                                    webDavViewModel.upload(assetsList, wishlistItems, categoriesList)
                                }
                            }
                        )
                        BackupSettingDivider()
                        CommonSettingRow(
                            title = "从坚果云恢复",
                            subtitle = "下载云端备份并覆盖本地（需确认）",
                            icon = Icons.Default.CloudDownload,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = {
                                if (!webDavConfig.isConfigured) {
                                    Toast.makeText(context, "请先配置坚果云账号", Toast.LENGTH_SHORT).show()
                                    showWebDavConfigDialog = true
                                } else {
                                    webDavViewModel.download { data -> pendingRestoreData = data }
                                }
                            }
                        )
                    }
                }

                // 重要提示（纯图标+文字，不用 emoji）
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "重要提示：\n1. 备份文件请妥善保存\n2. 恢复数据会覆盖当前所有内容\n3. 坚果云需使用「应用专用密码」，非登录密码",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            lineHeight = 18.sp
                        )
                    }
                }

                // 改造：这是二级页面，没有底部胶囊，底部只留一点呼吸空间（原来 160dp 全是空白）
                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // 加载/结果提示：统一走 MD3 AlertDialog，不再自造居中弹窗
        if (showLoadingDialog) {
            val isBusy = syncState is WebDavViewModel.SyncState.Syncing || dialogMessage.startsWith("正在")
            val isError = dialogMessage.startsWith("失败") || dialogMessage.startsWith("备份失败") || dialogMessage.startsWith("恢复失败")
            AlertDialog(
                onDismissRequest = {
                    if (!isBusy) {
                        showLoadingDialog = false
                        dialogDismissJob?.cancel()
                    }
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = if (isError) Icons.Default.Error else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(dialogMessage)
                    }
                },
                confirmButton = {
                    if (!isBusy) {
                        TextButton(onClick = {
                            showLoadingDialog = false
                            dialogDismissJob?.cancel()
                        }) { Text("关闭") }
                    }
                }
            )
        }

        // 云端恢复确认弹窗
        pendingRestoreData?.let { data ->
            AlertDialog(
                onDismissRequest = { pendingRestoreData = null },
                icon = { Icon(Icons.Default.CloudDownload, null, tint = MaterialTheme.colorScheme.error) },
                title = { Text("确认恢复") },
                text = {
                    Text(
                        "将从坚果云恢复数据，覆盖当前所有内容。\n" +
                        "云端备份时间：${data.backupTime}\n" +
                        "资产 ${data.assets.size} 项 / 心愿 ${data.wishlist.size} 项 / 分类 ${data.categories.size} 项"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onRestoreSuccess(data.assets, data.wishlist, data.categories)
                            pendingRestoreData = null
                            Toast.makeText(context, "恢复成功", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("确认恢复") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRestoreData = null }) { Text("取消") }
                }
            )
        }

        // 本地恢复确认弹窗（覆盖当前数据，需二次确认）
        pendingLocalRestoreData?.let { data ->
            AlertDialog(
                onDismissRequest = { pendingLocalRestoreData = null },
                icon = { Icon(Icons.Default.Upload, null, tint = MaterialTheme.colorScheme.error) },
                title = { Text("确认恢复") },
                text = {
                    Text(
                        "将从本地备份恢复数据，覆盖当前所有内容。\n" +
                        "备份时间：${data.backupTime}\n" +
                        "资产 ${data.assets.size} 项 / 心愿 ${data.wishlist.size} 项 / 分类 ${data.categories.size} 项"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onRestoreSuccess(data.assets, data.wishlist, data.categories)
                            pendingLocalRestoreData = null
                            Toast.makeText(context, "恢复成功", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("确认恢复") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingLocalRestoreData = null }) { Text("取消") }
                }
            )
        }

        // WebDAV 配置弹窗
        if (showWebDavConfigDialog) {
            WebDavConfigDialog(
                initialConfig = webDavConfig,
                onDismiss = { showWebDavConfigDialog = false },
                onSave = { newConfig ->
                    webDavViewModel.updateConfig(newConfig)
                    showWebDavConfigDialog = false
                    Toast.makeText(context, "配置已保存", Toast.LENGTH_SHORT).show()
                },
                onTest = { webDavViewModel.testConnection() }
            )
        }
    }
}

/**
 * WebDAV 配置弹窗
 */
@Composable
private fun WebDavConfigDialog(
    initialConfig: com.example.zhangwu.webdav.WebDavConfig,
    onDismiss: () -> Unit,
    onSave: (com.example.zhangwu.webdav.WebDavConfig) -> Unit,
    onTest: () -> Unit
) {
    var serverUrl by remember { mutableStateOf(initialConfig.serverUrl) }
    var username by remember { mutableStateOf(initialConfig.username) }
    var password by remember { mutableStateOf(initialConfig.password) }
    var remotePath by remember { mutableStateOf(initialConfig.remotePath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配置坚果云 WebDAV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = serverUrl, onValueChange = { serverUrl = it },
                    label = { Text("服务器地址") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = username, onValueChange = { username = it },
                    label = { Text("账号（邮箱）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("应用专用密码") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                OutlinedTextField(
                    value = remotePath, onValueChange = { remotePath = it },
                    label = { Text("远程备份目录") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text(
                    "提示：应用专用密码需在坚果云网页端「安全选项」中创建",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    com.example.zhangwu.webdav.WebDavConfig(
                        serverUrl = serverUrl,
                        username = username,
                        password = password,
                        remotePath = remotePath
                    )
                )
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onTest) { Text("测试连接") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

// 分组卡内分隔线，与设置页保持同一缩进与透明度
@Composable
private fun BackupSettingDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

// ===================== 数据模型 =====================
data class BackupData(
    val version: Int = 3,
    val assets: List<Asset>,
    val wishlist: List<WishItem>,
    val categories: List<String>,
    val backupTime: String
)
