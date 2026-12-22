package com.example.zhangwu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.UUID
import kotlin.math.abs

// 新增：矩形（四边坐标，像素单位）。纯 Kotlin 数据类，不依赖 Android，方便 JVM 单测。
data class TextBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * 新增：购物截图商品主图自动裁剪。
 *
 * 推断思路（纯启发式，不需要模型）：
 * 1) 商品图 = 截图里「没有文字的大块区域」，且通常在画面上半部、宽高比接近方形；
 * 2) 把整图切成 24×24 网格，文字块覆盖到的格子标记为「占用」；
 * 3) 在布尔网格上枚举所有全空白矩形（直方图法），逐个规格化 + 评分，取最高分；
 * 4) 评分看四点：面积够大（≥整图 8%）、位置靠上、宽高比 0.5~2.0、区域内文字覆盖率低；
 * 5) 文字密集的签收单截图没有大块空白区，所有候选面积都不达标 → 返回 null；
 * 6) 完全没有文字块（OCR 没识别到任何文字）时，直接取顶部中心的一块近方形区域。
 */
object ProductImageCropper {

    private const val GRID = 24                 // 网格划分数
    private const val MIN_AREA_RATIO = 0.08f    // 商品图最小面积：占整图 8%
    private const val MIN_RATIO = 0.5f          // 宽高比下限
    private const val MAX_RATIO = 2.0f          // 宽高比上限
    private const val IDEAL_RATIO = 1.2f        // 理想宽高比（规格化时往这靠）
    private const val MAX_TEXT_COVER = 0.25f    // 候选区内允许的最大文字覆盖率
    private const val MAX_DECODE_SIDE = 2048    // 解码时最大边长，防大图 OOM

    // 新增：从整图尺寸 + ML Kit 文字块推断商品图矩形；推断不出返回 null。
    // 纯 JVM 算法，不碰 Android API，单元测试可直接调用。
    fun pickProductRegion(width: Int, height: Int, textBoxes: List<TextBox>): TextBox? {
        if (width <= 0 || height <= 0) return null

        // 无文字块：取顶部中心的一块近方形区域（截图可能整页都是图，OCR 无文字）
        if (textBoxes.isEmpty()) {
            val side = minOf((width * 0.6).toInt(), (height * 0.5).toInt()).coerceAtLeast(1)
            val l = ((width - side) / 2).coerceAtLeast(0)
            val t = (height * 0.06).toInt().coerceAtLeast(0)
            return TextBox(l, t, (l + side).coerceAtMost(width), (t + side).coerceAtMost(height))
        }

        // 1) 规范化文字块：裁剪到图内、过滤无效块
        val boxes = textBoxes.mapNotNull { b ->
            val l = b.left.coerceIn(0, width)
            val t = b.top.coerceIn(0, height)
            val r = b.right.coerceIn(0, width)
            val bt = b.bottom.coerceIn(0, height)
            if (r > l && bt > t) TextBox(l, t, r, bt) else null
        }
        if (boxes.isEmpty()) return null

        // 2) 建布尔网格：文字块与格子交集 ≥ 格子面积 1/4 即视为占用（避免细边框误伤）
        val cw = width.toFloat() / GRID
        val ch = height.toFloat() / GRID
        val occupied = Array(GRID) { BooleanArray(GRID) }
        for (gy in 0 until GRID) {
            val y0 = gy * ch
            val y1 = (gy + 1) * ch
            for (gx in 0 until GRID) {
                val x0 = gx * cw
                val x1 = (gx + 1) * cw
                val cellArea = (x1 - x0) * (y1 - y0)
                occupied[gy][gx] = boxes.any { b ->
                    val ix = maxOf(0f, minOf(x1, b.right.toFloat()) - maxOf(x0, b.left.toFloat()))
                    val iy = maxOf(0f, minOf(y1, b.bottom.toFloat()) - maxOf(y0, b.top.toFloat()))
                    ix * iy >= cellArea * 0.25f
                }
            }
        }

        // 3) 直方图法枚举所有全空白矩形，评分选最优
        val heights = IntArray(GRID)
        var best: TextBox? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (gy in 0 until GRID) {
            for (gx in 0 until GRID) {
                heights[gx] = if (occupied[gy][gx]) 0 else heights[gx] + 1
            }
            for (right in 0 until GRID) {
                var minH = Int.MAX_VALUE
                for (left in right downTo 0) {
                    if (heights[left] < minH) minH = heights[left]
                    if (minH <= 0) break
                    val raw = TextBox(
                        (left * cw).toInt(),
                        ((gy - minH + 1) * ch).toInt(),
                        ((right + 1) * cw).toInt(),
                        ((gy + 1) * ch).toInt()
                    )
                    val (score, normalized) = scoreCandidate(raw, width, height, boxes)
                    if (score > bestScore) {
                        bestScore = score
                        best = normalized
                    }
                }
            }
        }

        // 所有候选都不达标（例如文字密集的签收单）→ null
        return if (bestScore > 0f) best else null
    }

    // 新增：规格化候选矩形——太宽就按比例收窄并居中，太高就收窄高度并靠上。
    private fun normalize(raw: TextBox): TextBox {
        var l = raw.left
        var t = raw.top
        var r = raw.right
        var b = raw.bottom
        val w = r - l
        val h = b - t
        if (w <= 0 || h <= 0) return raw
        val ratio = w.toFloat() / h
        if (ratio > MAX_RATIO) {
            val nw = (h * IDEAL_RATIO).toInt().coerceAtLeast(1).coerceAtMost(w)
            l += (w - nw) / 2
            r = l + nw
        } else if (ratio < MIN_RATIO) {
            val nh = (w / IDEAL_RATIO).toInt().coerceAtLeast(1).coerceAtMost(h)
            b = t + nh
        }
        return TextBox(l, t, r, b)
    }

    // 新增：评分。不达标返回 -∞；达标返回 (分数, 规格化后的矩形)。
    private fun scoreCandidate(
        raw: TextBox,
        width: Int,
        height: Int,
        boxes: List<TextBox>
    ): Pair<Float, TextBox> {
        val r = normalize(raw)
        val rw = r.right - r.left
        val rh = r.bottom - r.top
        if (rw <= 0 || rh <= 0) return Float.NEGATIVE_INFINITY to r

        val areaRatio = (rw.toFloat() * rh) / (width * height)
        if (areaRatio < MIN_AREA_RATIO) return Float.NEGATIVE_INFINITY to r

        val centerY = (r.top + r.bottom) / 2f
        if (centerY > height * 0.6f) return Float.NEGATIVE_INFINITY to r

        val ratio = rw.toFloat() / rh
        if (ratio < MIN_RATIO || ratio > MAX_RATIO) return Float.NEGATIVE_INFINITY to r

        var covered = 0L
        for (b in boxes) {
            val ix = maxOf(0, minOf(r.right, b.right) - maxOf(r.left, b.left))
            val iy = maxOf(0, minOf(r.bottom, b.bottom) - maxOf(r.top, b.top))
            covered += ix.toLong() * iy
        }
        val cover = covered.toFloat() / (rw * rh)
        if (cover > MAX_TEXT_COVER) return Float.NEGATIVE_INFINITY to r

        var score = areaRatio * 100f                                  // 面积越大越可能是商品图
        score += (1f - centerY / height) * 20f                        // 越靠上越可能是主图
        score += (1f - abs(ratio - IDEAL_RATIO) / IDEAL_RATIO).coerceAtLeast(0f) * 10f
        score -= cover * 30f                                          // 区域内文字越多越不像图
        return score to r
    }

    // 新增：计算解码降采样倍率，保证最长边不超过 MAX_DECODE_SIDE，防大图 OOM。
    private fun computeInSampleSize(w: Int, h: Int): Int {
        var sample = 1
        var curW = w
        var curH = h
        while (curW > MAX_DECODE_SIDE || curH > MAX_DECODE_SIDE) {
            sample *= 2
            curW /= 2
            curH /= 2
        }
        return sample.coerceAtLeast(1)
    }

    // 新增：把裁剪区域从原图裁出并落盘到 app 私有目录，返回绝对路径；失败返回 null。
    // 绝不返回 content:// URI —— 临时授权失效会导致「图消失」（本项目出过丢图事故）。
    fun cropAndSave(context: Context, sourcePath: String, region: TextBox): String? {
        return try {
            // 先只读尺寸，再按降采样解码
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourcePath, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val full = BitmapFactory.decodeFile(sourcePath, decodeOpts) ?: return null
            try {
                // 区域坐标按降采样比例换算到实际位图
                val scale = sample.toFloat()
                val l = (region.left / scale).toInt().coerceIn(0, full.width)
                val t = (region.top / scale).toInt().coerceIn(0, full.height)
                val r = (region.right / scale).toInt().coerceIn(l + 1, full.width)
                val b = (region.bottom / scale).toInt().coerceIn(t + 1, full.height)
                val cropped = Bitmap.createBitmap(full, l, t, r - l, b - t)
                try {
                    val dir = File(context.filesDir, "images")
                    if (!dir.exists() && !dir.mkdirs()) return null
                    val out = File(dir, "smart_${UUID.randomUUID()}.jpg")
                    out.outputStream().use { stream ->
                        if (!cropped.compress(Bitmap.CompressFormat.JPEG, 88, stream)) return null
                    }
                    out.absolutePath
                } finally {
                    cropped.recycle()
                }
            } finally {
                full.recycle()
            }
        } catch (e: Throwable) {
            null
        }
    }
}
