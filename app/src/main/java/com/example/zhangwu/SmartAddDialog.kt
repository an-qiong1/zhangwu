package com.example.zhangwu

import android.graphics.BitmapFactory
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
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

    var tab by remember { mutableStateOf(0) } // 0=粘贴文本/链接 1=截图OCR
    var textInput by remember { mutableStateOf("") }
    var linkResolving by remember { mutableStateOf(false) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var smartResult by remember { mutableStateOf<SmartParseResult?>(null) }
    var ocrError by remember { mutableStateOf<String?>(null) }
    var ocrRunning by remember { mutableStateOf(false) }
    var imageReady by remember { mutableStateOf(false) }
    var imagePath by remember { mutableStateOf("") }          // 最终填进表单的图（裁出的商品图 / 链接图 / 整图）
    var screenshotPath by remember { mutableStateOf("") }      // 原始整张截图，OCR 与裁图都从这里读
    var croppedPath by remember { mutableStateOf("") }         // 自动裁出的商品图路径
    var useCroppedImage by remember { mutableStateOf(true) }   // 用户可切回「用整张截图」
    var showCropAdjust by remember { mutableStateOf(false) }   // 手动微调裁剪框面板
    var cropAdjustRegion by remember { mutableStateOf<TextBox?>(null) }
    // 可编辑预览字段
    var editName by remember { mutableStateOf("") }
    var editPrice by remember { mutableStateOf("") }
    var editDate by remember { mutableStateOf("") }
    var editCategory by remember { mutableStateOf("") }

    // 改造（2026-11-27 二次）：价格行放大重识 + 增强图二次识别 + 文字锚点裁商品图
    fun startOcr() {
        val source = screenshotPath.ifBlank { imagePath }
        if (!imageReady || source.isBlank()) return
        ocrRunning = true
        ocrError = null
        scope.launch {
            val ocr = withContext(Dispatchers.Default) { OcrEnhancer.recognize(context, source) }
            if (ocr == null) {
                ocrError = "识别失败，请重试"
                ocrRunning = false
                return@launch
            }

            // 1) 价格：先用容错解析；再把价格行裁出来放大 3 倍重识一次，取更好的
            var price = OcrPostProcessor.parsePriceWithTolerance(ocr.first)
            val priceLines = OcrPostProcessor.lineBoxesForPrice(ocr.first.lines().map { it.trim() })
            for (idx in priceLines) {
                // 按行序号粗略定位该行文字块的 y 区间（OCR 文本行顺序≈文字块顺序）
                val lineText = ocr.first.lines().getOrNull(idx)?.trim().orEmpty()
                val block = ocr.second.getOrNull(idx)?.box
                if (block == null) continue
                val up = withContext(Dispatchers.Default) {
                    OcrEnhancer.cropUpscale(context, source, block, 3)
                }
                if (up != null) {
                    val reText = withContext(Dispatchers.Default) { OcrEnhancer.recognize(context, up) }?.first.orEmpty()
                    val rePrice = OcrPostProcessor.parsePriceWithTolerance("$lineText $reText")
                    if (rePrice != null) {
                        price = if (price == null) rePrice else price
                    }
                }
            }

            // 2) 名称：原图结果 + 增强图结果里挑更好的（乱码自动淘汰）
            var name = SmartAddParser.findName(ocr.first.lines().map { it.trim() }, "")
            val enhanced = withContext(Dispatchers.Default) { OcrEnhancer.enhanceContrast(context, source) }
            if (enhanced != null) {
                val second = withContext(Dispatchers.Default) { OcrEnhancer.recognize(context, enhanced) }
                if (second != null) {
                    val secondName = SmartAddParser.findName(second.first.lines().map { it.trim() }, "")
                    name = OcrPostProcessor.pickBetterName(name, secondName)
                }
            }

            val parsed = SmartAddParser.parse(ocr.first, categories).copy(name = name, price = price)
            if (parsed.name.isBlank() && parsed.price == null) {
                ocrError = "没识别出商品信息，换张截图试试"
            } else {
                smartResult = parsed
                editName = parsed.name
                editPrice = price?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: ""
                editDate = parsed.date
                editCategory = parsed.category

                // 3) 商品图：锚点法优先（认标题反推图），空白法兜底
                val bounds = withContext(Dispatchers.Default) {
                    BitmapFactory.Options().apply { inJustDecodeBounds = true }.also {
                        BitmapFactory.decodeFile(source, it)
                    }
                }
                val region = ProductImageAnchorCropper.pickByAnchorWithText(
                    bounds.outWidth, bounds.outHeight, ocr.second
                ) ?: ProductImageCropper.pickProductRegion(
                    bounds.outWidth, bounds.outHeight, ocr.second.map { it.box }
                )
                if (region != null) {
                    cropAdjustRegion = region
                    val path = withContext(Dispatchers.IO) {
                        ProductImageCropper.cropAndSave(context, source, region)
                    }
                    if (!path.isNullOrBlank()) {
                        croppedPath = path
                        useCroppedImage = true
                        imagePath = path
                    }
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
            screenshotPath = targetFile.absolutePath   // 新增：保留整图，OCR 与裁图都从它读
            croppedPath = ""
            cropAdjustRegion = null
            showCropAdjust = false
            useCroppedImage = true
            imageReady = true
            ocrError = null
            // 新增：选完图立刻自动识别，省掉手动点「识别」一步
            startOcr()
            Toast.makeText(context, "图片已就绪，识别中…", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "图片保存失败", Toast.LENGTH_SHORT).show()
        }
    }

    // 改造：粘贴框统一解析——有链接就走链接解析，纯文字就走文本解析。
    // 链接里只取商品名字（价格抓到才用），抓不到不联网硬猜，直接退回口令文字提名字。
    fun resolvePastedInput() {
        val input = textInput.trim()
        if (input.isBlank()) {
            Toast.makeText(context, "请先粘贴商品信息或链接", Toast.LENGTH_SHORT).show()
            return
        }
        // 没链接就纯文本解析（毫秒级，不走网络）
        if (ProductLinkResolver.extractFirstUrl(input) == null) {
            linkError = null
            val parsed = SmartAddParser.parse(input, categories)
            if (parsed.name.isBlank()) {
                Toast.makeText(context, "没解析出商品名称，换个文本试试", Toast.LENGTH_SHORT).show()
            } else {
                smartResult = parsed
                editName = parsed.name
                editPrice = parsed.price?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: ""
                editDate = parsed.date
                editCategory = parsed.category
            }
            return
        }
        linkResolving = true
        linkError = null
        scope.launch {
            val info = withContext(Dispatchers.IO) {
                val url = ProductLinkResolver.extractFirstUrl(input)
                if (url == null) null else ProductLinkResolver.resolve(url)
            }
            var parsed = info?.let { linkInfo ->
                SmartAddParser.parse(
                    listOfNotNull(linkInfo.title, linkInfo.description).joinToString("\n"),
                    categories
                ).let { base ->
                    // og 抓到价格才覆盖；抓不到就保留从标题/描述里正则出的价格
                    if (linkInfo.price != null) base.copy(price = linkInfo.price) else base
                }
            }
            if (parsed == null || parsed.name.isBlank()) {
                // 降级：口令文本里通常自带【商品标题】
                parsed = SmartAddParser.parse(input, categories)
            }
            if (parsed.name.isBlank()) {
                linkError = "这个链接抓不到商品名字，把商品标题文字直接粘进来试试"
            } else {
                smartResult = parsed
                editName = parsed.name
                editPrice = parsed.price?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: ""
                editDate = parsed.date
                editCategory = parsed.category
                // 商品图下载落盘（抓到 og:image 才尝试；失败不影响文字信息）
                val imageUrl = info?.imageUrl
                if (!imageUrl.isNullOrBlank()) {
                    val path = ProductLinkResolver.downloadImage(context, imageUrl)
                    if (!path.isNullOrBlank()) {
                        imagePath = path
                        imageReady = true
                    }
                }
                Toast.makeText(context, "链接已解析，请确认后填入", Toast.LENGTH_SHORT).show()
            }
            linkResolving = false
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
                // Tab 切换（粘贴框同时收文本和链接，不再单独开分享链接页）
                TabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        text = { Text("粘贴文本/链接") },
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
                        // 粘贴框：文本或链接都往这里粘，一个按钮自动分流
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("粘贴商品信息文本或分享链接") },
                            minLines = 4,
                            maxLines = 6,
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text("商品标题、价格、日期，或淘宝/京东分享链接、淘口令") }
                        )
                        Button(
                            onClick = { resolvePastedInput() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !linkResolving
                        ) {
                            Text(if (linkResolving) "解析中…" else "解析")
                        }
                        if (linkError != null) {
                            Text(
                                linkError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (imagePath.isNotBlank()) {
                            Text(
                                "已附带解析出的商品图，填入时会一起带过去",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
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
                        // 新增：自动裁出商品图后直接显示预览，可切整图、可全屏重裁
                        if (croppedPath.isNotBlank()) {
                            Text("已自动裁出商品图（预览）", style = MaterialTheme.typography.bodySmall)
                            AsyncImage(
                                model = Uri.fromFile(java.io.File(croppedPath)),
                                contentDescription = "裁出的商品图预览",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 160.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("用裁出的图（关掉则用整张截图）", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = useCroppedImage,
                                    onCheckedChange = {
                                        useCroppedImage = it
                                        imagePath = if (it) croppedPath else screenshotPath
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = { showCropAdjust = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("重新裁剪")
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

    // 新增：裁剪对话框（点击「重新裁剪」打开）
    if (showCropAdjust && cropAdjustRegion != null) {
        Dialog(
            onDismissRequest = { showCropAdjust = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                val bounds = remember(screenshotPath) {
                    BitmapFactory.Options().apply { inJustDecodeBounds = true }.also {
                        if (screenshotPath.isNotBlank()) BitmapFactory.decodeFile(screenshotPath, it)
                    }
                }
                CropAdjustPanel(
                    imageModel = Uri.fromFile(java.io.File(screenshotPath)),
                    imgWidth = bounds.outWidth.coerceAtLeast(1),
                    imgHeight = bounds.outHeight.coerceAtLeast(1),
                    initial = cropAdjustRegion!!,
                    onConfirm = { adjusted ->
                        scope.launch {
                            val path = withContext(Dispatchers.IO) {
                                ProductImageCropper.cropAndSave(context, screenshotPath, adjusted)
                            }
                            if (!path.isNullOrBlank()) {
                                croppedPath = path
                                imagePath = path
                                useCroppedImage = true
                                showCropAdjust = false
                                Toast.makeText(context, "已按调整后的框裁剪", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onClose = { showCropAdjust = false }
                )
            }
        }
    }
}