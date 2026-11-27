package com.example.zhangwu

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 快速添加结果：解析出的字段 + 可选的商品图本地路径 */
data class SmartAddResult(
    val name: String = "",
    val price: Double? = null,
    val date: String = "",
    val category: String = "",
    val imagePath: String = "" // filesDir/images/{uuid}.jpg；无图为空串
)

/**
 * 快速添加共用弹窗：粘贴文本 + 购物截图 OCR 两个 tab。
 * 解析 → 可编辑预览 → 「填入表单」回调，由调用方填进各自的表单 state。
 *
 * @param categories 现有分类列表（用于品类匹配）
 * @param onApply 用户点「填入表单」时回调，携带可编辑后的结果
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartAddDialog(
    onDismiss: () -> Unit,
    categories: List<String>,
    onApply: (SmartAddResult) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(0) } // 0=粘贴文本 1=截图OCR
    var textInput by remember { mutableStateOf("") }
    var smartResult by remember { mutableStateOf<SmartParseResult?>(null) }
    var ocrError by remember { mutableStateOf<String?>(null) }
    var ocrRunning by remember { mutableStateOf(false) }
    var imageReady by remember { mutableStateOf(false) }
    var imagePath by remember { mutableStateOf("") }
    // 可编辑预览字段
    var editName by remember { mutableStateOf("") }
    var editPrice by remember { mutableStateOf("") }
    var editDate by remember { mutableStateOf("") }
    var editCategory by remember { mutableStateOf("") }

    fun startOcr() {
        if (!imageReady || imagePath.isBlank()) return
        ocrRunning = true
        ocrError = null
        scope.launch {
            val ocrResult = withContext(Dispatchers.Default) {
                try {
                    // 读文件 + 识别都放后台线程，避免卡 UI
                    val inputImage = InputImage.fromFilePath(context, Uri.fromFile(java.io.File(imagePath)))
                    val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                    try {
                        Tasks.await(recognizer.process(inputImage)).text
                    } finally {
                        recognizer.close()
                    }
                } catch (e: Exception) {
                    null
                }
            }
            if (ocrResult == null) {
                ocrError = "识别失败，请重试"
            } else {
                val parsed = SmartAddParser.parse(ocrResult, categories)
                if (parsed.name.isBlank() && parsed.price == null) {
                    ocrError = "没识别出商品信息，换张截图试试"
                } else {
                    smartResult = parsed
                    editName = parsed.name
                    editPrice = parsed.price?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: ""
                    editDate = parsed.date
                    editCategory = parsed.category
                }
            }
            ocrRunning = false
        }
    }

    // 选完图即自动开始 OCR（不再等手动点「识别」），同时保留手动重识别的入口
    val ocrPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        // 新增（截图像落盘，不强做 ZIP，步骤隔离）：
        // 先把 URI 复制到私有目录，OCR 直接用本地文件（避免授权失效），同时供后续备份 zip 使用
        // 注意：真正的 filesDir/images 落盘属于第 6 节治本方案，快速添加先复用 — 见问题清单 106 行「截图直接落盘」
        val targetFile = java.io.File(context.filesDir, "images/smart_${UUID.randomUUID()}.jpg")
        try {
            targetFile.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output -> input.copyTo(output) }
            }
            imagePath = targetFile.absolutePath
            imageReady = true
            ocrError = null
            // 新增：选完图立刻自动识别，省掉手动点「识别」一步
            startOcr()
            Toast.makeText(context, "图片已就绪，识别中…", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "图片保存失败", Toast.LENGTH_SHORT).show()
        }
    }

    // 粘贴文本解析：直接在主线程跑正则（毫秒级），无需后台
    fun parseTextInput() {
        if (textInput.isBlank()) {
            Toast.makeText(context, "请先粘贴文本", Toast.LENGTH_SHORT).show()
            return
        }
        val parsed = SmartAddParser.parse(textInput, categories)
        if (parsed.name.isBlank() && parsed.price == null) {
            Toast.makeText(context, "没解析出商品信息，换个文本试试", Toast.LENGTH_SHORT).show()
        } else {
            smartResult = parsed
            editName = parsed.name
            editPrice = parsed.price?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: ""
            editDate = parsed.date
            editCategory = parsed.category
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    if (smartResult == null) {
                        Toast.makeText(context, "请先解析出内容", Toast.LENGTH_SHORT).show()
                    } else if (editName.isBlank()) {
                        Toast.makeText(context, "名称不能为空", Toast.LENGTH_SHORT).show()
                    } else {
                        onApply(
                            SmartAddResult(
                                name = editName.trim(),
                                price = editPrice.toDoubleOrNull(),
                                date = editDate.trim(),
                                category = editCategory.trim(),
                                imagePath = imagePath
                            )
                        )
                        onDismiss()
                    }
                }
            ) {
                Text("填入表单")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        title = { Text("快速添加") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tab 切换
                TabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        text = { Text("粘贴文本") },
                        icon = { Icon(Icons.Default.ContentPaste, null) }
                    )
                    Tab(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        text = { Text("购物截图") },
                        icon = { Icon(Icons.Default.PhotoCamera, null) }
                    )
                }

                when (tab) {
                    0 -> {
                        // 粘贴文本
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("粘贴商品信息文本") },
                            minLines = 4,
                            maxLines = 6,
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text("例如：商品标题、价格、日期等，可整段粘贴") }
                        )
                        Button(
                            onClick = { parseTextInput() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("解析")
                        }
                    }
                    1 -> {
                        // 购物截图 OCR
                        if (!imageReady) {
                            Button(
                                onClick = { ocrPickerLauncher.launch("image/*") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("选择购物截图")
                            }
                        } else {
                            // 已选图：自动识别中 / 可重新选择或重新识别
                            Text(
                                if (ocrRunning) "已选截图，正在自动识别…"
                                else "已选截图，识别完成（可重新识别）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(
                                    onClick = { ocrPickerLauncher.launch("image/*") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("重新选择")
                                }
                                Button(
                                    onClick = { startOcr() },
                                    modifier = Modifier.weight(1f),
                                    enabled = !ocrRunning
                                ) {
                                    Text(if (ocrRunning) "识别中…" else "重新识别")
                                }
                            }
                        }
                        if (ocrError != null) {
                            Text(
                                ocrError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // 解析结果预览（可编辑）
                if (smartResult != null) {
                    HorizontalDivider()
                    Text(
                        "解析结果（可编辑后填入）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("名称") },
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = editPrice,
                        onValueChange = { editPrice = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("价格") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = editDate,
                        onValueChange = { editDate = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("日期 (yyyy-MM-dd)") },
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = editCategory,
                        onValueChange = { editCategory = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("品类") },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }
    )
}