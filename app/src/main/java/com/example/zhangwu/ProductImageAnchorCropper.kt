package com.example.zhangwu

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// 新增：带 OCR 文字内容的文字块。复用现有 TextBox 矩形，不重复定义；只是额外挂一份文本供锚点评分。
// 界面层若不传文本，可继续用 pickByAnchor(List<TextBox>) 的纯几何入口。
data class LabeledTextBox(val box: TextBox, val text: String = "")

/**
 * 新增：商品图「文字锚点反推」裁剪算法。
 *
 * 思路（火山引擎同类方案的核心）：先用 OCR 定位「商品标题」这个可靠锚点，
 * 商品图基本就在标题正上方（详情页）或正左侧（列表图 + 右侧文字），反推其区域。
 * 相比原「空白矩形法」，商品图上有文字/水印、浅色背景时也能定位。
 *
 * 步骤：
 * 1) 选锚点：优先含型号（字母数字混排）/品类词、长度 6~40 字的文字块；
 *    噪声块（按钮/价格/物流词）扣分；没有文本内容时退化为「最靠上的大块」。
 * 2) 围绕锚点生成两组候选：上方候选（标题在下半部）与左侧候选（标题在右半部）；
 *    每组给 2~3 个变体（整宽/对齐标题/近方形）。
 * 3) 逐个过滤：面积 ≥ 整图 8%、宽高比 0.5~2.0、区内文字覆盖率 < 25%；
 *    再按「面积大、比例接近 1.2、文字少、位置符合版式」打分取最高。
 * 4) 全部候选不合格（如纯文字签收单）返回 null，交给上层兜底。
 *
 * 本文件只做选区纯算法；落盘继续用 ProductImageCropper.cropAndSave（不重复实现）。
 */
object ProductImageAnchorCropper {

    private const val MIN_AREA_RATIO = 0.08f    // 商品图最小面积：占整图 8%
    private const val MIN_RATIO = 0.5f          // 宽高比下限
    private const val MAX_RATIO = 2.0f          // 宽高比上限
    private const val IDEAL_RATIO = 1.2f        // 理想宽高比
    private const val MAX_TEXT_COVER = 0.25f    // 候选区内允许的最大文字覆盖率

    // 新增：型号特征（字母+数字混排，如 M590 / A3298 / 16Pro）
    private val ALNUM_MIX_REGEX = Regex("""[A-Za-z]+[0-9]|[0-9]+[A-Za-z]""")

    // 新增：品类词，命中说明这行更像商品标题
    private val CATEGORY_WORDS = listOf(
        "手机", "电脑", "笔记本", "平板", "ipad", "耳机", "音箱", "相机", "键盘", "鼠标",
        "显示器", "游戏机", "手表", "手环", "项链", "手链", "戒指", "眼镜", "充电器",
        "移动电源", "背包", "鞋", "车", "纸", "收纳"
    )

    // 新增：噪声词，命中说明这行是按钮/价格/物流/口令，不该当标题锚点
    private val NOISE_WORDS = listOf(
        "到手价", "实付", "券后", "价格", "优惠", "已选", "立即购买", "加入购物车",
        "月销", "销量", "评价", "包邮", "配送", "打开", "复制", "搜索", "登录",
        "订单", "签收", "收货", "寄件", "地址", "电话", "商品详情", "宝贝详情", "详情页"
    )

    // 新增：候选及来源方向（above=标题上方，left=标题左侧）
    private data class Candidate(val box: TextBox, val above: Boolean)

    /** 新增：纯几何入口——文字块不带内容时用这个，锚点靠位置与形状推断 */
    fun pickByAnchor(width: Int, height: Int, textBoxes: List<TextBox>): TextBox? =
        pickByAnchorWithText(width, height, textBoxes.map { LabeledTextBox(it) })

    /** 新增：带文本的入口——界面层能拿到 ML Kit 每块的 text 时用这个，型号标题可被优先锁定 */
    fun pickByAnchorWithText(width: Int, height: Int, boxes: List<LabeledTextBox>): TextBox? {
        if (width <= 0 || height <= 0 || boxes.isEmpty()) return null

        // 1) 规范化文字块到图内
        val valid = boxes.mapNotNull { lb ->
            val b = lb.box
            val l = max(0, min(b.left, width))
            val t = max(0, min(b.top, height))
            val r = max(0, min(b.right, width))
            val bt = max(0, min(b.bottom, height))
            if (r > l && bt > t) LabeledTextBox(TextBox(l, t, r, bt), lb.text) else null
        }
        if (valid.isEmpty()) return null

        // 2) 选标题锚点
        val anchor = valid.maxWith(
            compareBy<LabeledTextBox> { anchorScore(it, width) }
                .thenByDescending { it.box.top }   // 同分时更靠上（top 更小）的优先
                .thenBy { it.box.width }           // 还同分时更宽的优先
        ).box

        // 3) 生成候选并打分
        var best: TextBox? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (c in buildCandidates(anchor, width, height)) {
            val score = evaluate(c, valid, width, height, anchor) ?: continue
            if (score > bestScore) {
                bestScore = score
                best = c.box
            }
        }
        return if (bestScore > 0f) best else null
    }

    // 新增：锚点打分。有文本时看型号/品类/长度/噪声；没文本时看宽度和高度是否像标题条。
    private fun anchorScore(b: LabeledTextBox, width: Int): Int {
        var score = 0
        val text = b.text.trim()
        if (text.isNotBlank()) {
            if (text.length in 6..40) score += 25
            if (ALNUM_MIX_REGEX.containsMatchIn(text)) score += 45
            if (CATEGORY_WORDS.any { text.contains(it, ignoreCase = true) }) score += 15
            if (NOISE_WORDS.any { text.contains(it) }) score -= 35
        }
        val w = b.box.width
        if (w in 80..(width * 0.95).toInt()) score += 10
        if (b.box.height in 20..120) score += 5
        return score
    }

    // 新增：围绕锚点生成上方/左侧两组候选（各 2~3 个变体）
    private fun buildCandidates(anchor: TextBox, width: Int, height: Int): List<Candidate> {
        val out = mutableListOf<Candidate>()
        val tl = anchor.left
        val tr = anchor.right
        val tt = anchor.top
        val midX = (tl + tr) / 2
        val midY = (anchor.top + anchor.bottom) / 2
        val titleWidth = tr - tl

        // 详情页版式：商品图在标题正上方
        if (tt > 0) {
            out += Candidate(TextBox(0, 0, width, tt), true)                       // 整宽到图顶
            val margin = (titleWidth * 0.15).toInt()
            out += Candidate(
                TextBox((tl - margin).coerceAtLeast(0), 0, (tr + margin).coerceAtMost(width), tt),
                true
            )                                                                      // 左右对齐标题
            val side = min(tt, (width * 0.9).toInt())
            if (side > 0) {
                out += Candidate(
                    TextBox((midX - side / 2).coerceAtLeast(0), (tt - side).coerceAtLeast(0),
                        (midX + side / 2).coerceAtMost(width), tt),
                    true
                )                                                                  // 近方形贴标题上沿
            }
        }

        // 列表版式：商品图在标题左侧
        if (tl > 0) {
            out += Candidate(TextBox(0, 0, tl, height), false)                     // 左侧整高
            val side = min(tl, (height * 0.9).toInt())
            if (side > 0) {
                out += Candidate(
                    TextBox(0, (midY - side / 2).coerceAtLeast(0), tl,
                        (midY + side / 2).coerceAtMost(height)),
                    false
                )                                                                  // 左侧近方形围着标题
            }
            val around = min(height, (tl * 1.3).toInt())
            if (around > 0) {
                out += Candidate(
                    TextBox(0, (midY - around / 2).coerceAtLeast(0), tl,
                        (midY + around / 2).coerceAtMost(height)),
                    false
                )
            }
        }
        return out
    }

    // 新增：候选评估。不合格返回 null，合格返回分数（越大越可能是商品图）
    private fun evaluate(
        c: Candidate,
        boxes: List<LabeledTextBox>,
        width: Int,
        height: Int,
        anchor: TextBox
    ): Float? {
        val box = c.box
        val w = box.width
        val h = box.height
        if (w <= 0 || h <= 0) return null

        val areaRatio = w.toFloat() * h / (width * height)
        if (areaRatio < MIN_AREA_RATIO) return null

        val ratio = w.toFloat() / h
        if (ratio < MIN_RATIO || ratio > MAX_RATIO) return null

        // 候选区里不能压着大量文字（商品图上有少量水印可接受）
        var covered = 0L
        for (lb in boxes) {
            val b = lb.box
            val ix = max(0, min(box.right, b.right) - max(box.left, b.left))
            val iy = max(0, min(box.bottom, b.bottom) - max(box.top, b.top))
            covered += ix.toLong() * iy
        }
        val cover = covered.toFloat() / (w * h)
        if (cover >= MAX_TEXT_COVER) return null

        var score = areaRatio * 100f                                                   // 面积主导
        score += (1f - abs(ratio - IDEAL_RATIO) / IDEAL_RATIO).coerceAtLeast(0f) * 20f  // 越接近方形越好
        score -= cover * 60f                                                           // 文字越多越不像图
        // 版式偏好：标题靠下 → 图在上方更可信；标题靠右 → 图在左侧更可信
        if (c.above && (anchor.top + anchor.bottom) / 2f > height * 0.35f) score += 25f
        if (!c.above && (anchor.left + anchor.right) / 2f > width * 0.35f) score += 25f
        return score
    }
}
