package com.example.zhangwu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.hypot

// 新增：裁剪拖拽模式——四角/四边缩放 + 框内平移
private enum class DragMode { NONE, LT, RT, LB, RB, L, R, T, B, MOVE }

/**
 * 新增（2026-11-27 三次改造）：全屏相册式裁剪。
 *
 * - 整屏显示图片（按图片比例撑满，不留黑边、不变形），顶部关、底部确定/重置；
 * - 拖四角/四边圆点缩放，框内按住平移；
 * - 框外半透明遮罩、框内高亮，跟系统相册裁剪观感一致；
 * - 纯 Compose 自带手势，不加依赖；坐标全用归一化比例，任何屏幕尺寸都不会错位。
 */
@Composable
fun CropAdjustPanel(
    imageModel: Any,
    imgWidth: Int,
    imgHeight: Int,
    initial: TextBox,
    onConfirm: (TextBox) -> Unit,
    onClose: () -> Unit
) {
    val w = imgWidth.coerceAtLeast(1).toFloat()
    val h = imgHeight.coerceAtLeast(1).toFloat()
    var l by remember(initial) { mutableStateOf((initial.left / w).coerceIn(0f, 0.95f)) }
    var t by remember(initial) { mutableStateOf((initial.top / h).coerceIn(0f, 0.95f)) }
    var r by remember(initial) { mutableStateOf((initial.right / w).coerceIn(l + 0.05f, 1f)) }
    var b by remember(initial) { mutableStateOf((initial.bottom / h).coerceIn(t + 0.05f, 1f)) }
    var mode by remember { mutableStateOf(DragMode.NONE) }
    val primary = MaterialTheme.colorScheme.primary

    Column(modifier = Modifier.fillMaxSize()) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                .statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClose) { Text("取消") }
            Text(
                "拖动四角缩放，按住框内移动",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            TextButton(onClick = {
                l = (initial.left / w).coerceIn(0f, 0.95f)
                t = (initial.top / h).coerceIn(0f, 0.95f)
                r = (initial.right / w).coerceIn(l + 0.05f, 1f)
                b = (initial.bottom / h).coerceIn(t + 0.05f, 1f)
            }) { Text("重置") }
            // 修复：确定按钮移到顶栏，彻底避开底部系统导航栏遮挡
            Button(onClick = {
                onConfirm(TextBox((l * w).toInt(), (t * h).toInt(), (r * w).toInt(), (b * h).toInt()))
            }) { Text("确定") }
        }

        // 图片区：按图片比例撑满剩余空间，显示尺寸=手势区域尺寸，坐标一一对应
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            val imgAspect = w / h
            val boxAspect = maxWidth / maxHeight
            val dw: Dp
            val dh: Dp
            if (imgAspect > boxAspect) {
                dw = maxWidth
                dh = maxWidth / imgAspect
            } else {
                dw = maxHeight * imgAspect
                dh = maxHeight
            }
            Box(modifier = Modifier.size(dw, dh)) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.FillBounds
                )
                Canvas(
                    modifier = Modifier.matchParentSize().pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { o ->
                                mode = hitTest(o, l, t, r, b, Size(size.width.toFloat(), size.height.toFloat()), 26.dp.toPx())
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val dx = amount.x / size.width
                                val dy = amount.y / size.height
                                when (mode) {
                                    DragMode.LT -> { l = (l + dx).coerceIn(0f, r - 0.05f); t = (t + dy).coerceIn(0f, b - 0.05f) }
                                    DragMode.RT -> { r = (r + dx).coerceIn(l + 0.05f, 1f); t = (t + dy).coerceIn(0f, b - 0.05f) }
                                    DragMode.LB -> { l = (l + dx).coerceIn(0f, r - 0.05f); b = (b + dy).coerceIn(t + 0.05f, 1f) }
                                    DragMode.RB -> { r = (r + dx).coerceIn(l + 0.05f, 1f); b = (b + dy).coerceIn(t + 0.05f, 1f) }
                                    DragMode.L -> l = (l + dx).coerceIn(0f, r - 0.05f)
                                    DragMode.R -> r = (r + dx).coerceIn(l + 0.05f, 1f)
                                    DragMode.T -> t = (t + dy).coerceIn(0f, b - 0.05f)
                                    DragMode.B -> b = (b + dy).coerceIn(t + 0.05f, 1f)
                                    DragMode.MOVE -> {
                                        val cw = r - l
                                        val ch = b - t
                                        l = (l + dx).coerceIn(0f, 1f - cw)
                                        r = l + cw
                                        t = (t + dy).coerceIn(0f, 1f - ch)
                                        b = t + ch
                                    }
                                    DragMode.NONE -> Unit
                                }
                            },
                            onDragEnd = { mode = DragMode.NONE },
                            onDragCancel = { mode = DragMode.NONE }
                        )
                    }
                ) {
                    val cw = size.width
                    val ch = size.height
                    val px = l * cw
                    val py = t * ch
                    val pw = (r - l) * cw
                    val ph = (b - t) * ch

                    // 框外遮罩（四块），框内保持原图亮度
                    val shade = Color.Black.copy(alpha = 0.55f)
                    drawRect(shade, Offset(0f, 0f), Size(cw, py))
                    drawRect(shade, Offset(0f, py + ph), Size(cw, ch - py - ph))
                    drawRect(shade, Offset(0f, py), Size(px, ph))
                    drawRect(shade, Offset(px + pw, py), Size(cw - px - pw, ph))

                    // 裁剪框边框
                    drawRect(primary, Offset(px, py), Size(pw, ph), style = Stroke(2.dp.toPx()))

                    // 四角 + 四边中点的白色手柄
                    val handles = listOf(
                        Offset(px, py), Offset(px + pw, py), Offset(px, py + ph), Offset(px + pw, py + ph),
                        Offset(px + pw / 2, py), Offset(px + pw / 2, py + ph),
                        Offset(px, py + ph / 2), Offset(px + pw, py + ph / 2)
                    )
                    handles.forEachIndexed { i, p ->
                        drawCircle(Color.White, (if (i < 4) 8f else 6f).dp.toPx(), p)
                        drawCircle(primary, (if (i < 4) 8f else 6f).dp.toPx(), p, style = Stroke(1.5f.dp.toPx()))
                    }
                }
            }
        }
    }
}

/** 新增：判断按下点落在哪个手柄上；都不在且点在框内 → 平移 */
private fun hitTest(o: Offset, l: Float, t: Float, r: Float, b: Float, size: Size, threshold: Float): DragMode {
    val cx = o.x / size.width
    val cy = o.y / size.height
    val points = listOf(
        DragMode.LT to Offset(l, t), DragMode.RT to Offset(r, t),
        DragMode.LB to Offset(l, b), DragMode.RB to Offset(r, b),
        DragMode.L to Offset(l, (t + b) / 2), DragMode.R to Offset(r, (t + b) / 2),
        DragMode.T to Offset((l + r) / 2, t), DragMode.B to Offset((l + r) / 2, b)
    )
    var best = DragMode.NONE
    var bestD = threshold
    for ((m, p) in points) {
        val d = hypot((cx - p.x) * size.width, (cy - p.y) * size.height)
        if (d < bestD) { bestD = d; best = m }
    }
    if (best != DragMode.NONE) return best
    return if (cx in l..r && cy in t..b) DragMode.MOVE else DragMode.NONE
}
