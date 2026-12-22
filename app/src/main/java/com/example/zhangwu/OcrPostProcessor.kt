package com.example.zhangwu

/**
 * 新增：OCR 容错纯逻辑模块（不依赖 Android、不联网，可直接 JVM 单测）。
 *
 * 背景：购物截图里 ¥129.00 常被 ML Kit 认成 ¥12900（小数点丢失），
 * 艺术字/描边字还会把商品名识别成一堆乱码。本模块只做「文本层」的纠正与择优：
 *  - normalizeOcrDigits：修数字区的 O/l 混淆、全角数字、逗号小数点；
 *  - parsePriceWithTolerance：保守地把「¥ + 4~5 位以 00 结尾的整数」还原成小数；
 *  - isGarbled / pickBetterName：淘汰乱码、从两次识别结果里挑更好的名称；
 *  - lineBoxesForPrice：找出价格行索引，供界面层取对应文字块放大重识。
 *
 * 边界：本模块不改价格本身，只修明显的 OCR 错误；8999、1999 这类不以 00 结尾的
 * 价格绝不动；没有 ¥ 符号的纯整数也不动（无法区分 12900 是 129.00 还是 12900）。
 */
object OcrPostProcessor {

    // 新增：全角 → 半角字符映射表（数字与常见数字标点）
    private val FULLWIDTH_MAP = mapOf(
        '０' to '0', '１' to '1', '２' to '2', '３' to '3', '４' to '4',
        '５' to '5', '６' to '6', '７' to '7', '８' to '8', '９' to '9',
        '．' to '.', '，' to ',', '：' to ':', 'Ｏ' to 'O', 'ｏ' to 'o',
        'Ｉ' to 'I', 'ｉ' to 'i', 'ｌ' to 'l', 'Ｌ' to 'L'
    )

    // 新增：被数字包围的 O/o → 0、l/I → 1（正常英文单词里的字母不受影响）
    private val DIGIT_O_REGEX = Regex("""(?<=\d)[Oo](?=\d)""")
    private val DIGIT_L_REGEX = Regex("""(?<=\d)[lI](?=\d)""")

    // 新增：千分位逗号先去掉（1,299 → 1299），剩下的「数字,1~2位数字」才当小数点（12,90 → 12.90）
    private val THOUSANDS_REGEX = Regex("""(\d),(\d{3})(?=\D|$)""")
    private val DECIMAL_COMMA_REGEX = Regex("""(\d),(\d{1,2})(?!\d)""")

    // 新增：带关键词/¥ 前缀的价格；「¥」自身也可作关键词，兼容 ¥ 与数字分离的情况
    private val KEYWORD_PRICE_REGEX = Regex(
        """(到手价|实付|券后价|券后|单价|价格|优惠价|活动价|尾款|[¥￥])\s*[:：]?\s*[¥￥]?\s*(\d+(?:\.\d{1,2})?)"""
    )

    // 新增：「123.45 元」形式的价格
    private val YUAN_PRICE_REGEX = Regex("""(\d+(?:\.\d{1,2})?)\s*元""")

    // 新增：价格行关键词
    private val PRICE_LINE_WORDS = listOf(
        "¥", "￥", "价格", "到手价", "实付", "券后", "单价", "尾款", "优惠价", "活动价"
    )

    // 新增：价格行里的纯数字+元
    private val PRICE_LINE_YUAN_REGEX = Regex("""\d+(?:\.\d+)?\s*元""")

    // 新增：型号特征（字母+数字混排）
    private val ALNUM_MIX_REGEX = Regex("""[A-Za-z]+[0-9]|[0-9]+[A-Za-z]""")

    // 新增：商品名品类词（择优用，与 SmartAddParser 的品类表保持一致，独立副本避免耦合）
    private val CATEGORY_WORDS = listOf(
        "手机", "电脑", "笔记本", "平板", "ipad", "耳机", "音箱", "相机", "键盘", "鼠标",
        "显示器", "充电器", "移动电源", "硬盘", "手表", "手环", "项链", "戒指", "眼镜",
        "车", "头盔", "双肩包", "背包", "雨衣", "车锁", "皮带", "钱包"
    )

    // 新增：名称里允许出现的标点（多了说明 OCR 把杂讯塞进名字）
    private val PUNCTUATION_CHARS = setOf(
        ' ', '-', '—', '/', '.', ',', ':', ':', '(', ')', '（', '）',
        '、', '。', '，', '：', '！', '？', '·', '+', '&'
    )

    /**
     * 新增：数字区 OCR 纠错。
     * 规则刻意保守：O/o/l/I 只在「被数字包围」时才改成 0/1，
     * Normal、iPhone、Model 这类英文单词里的字母绝不动。
     */
    fun normalizeOcrDigits(text: String): String {
        if (text.isEmpty()) return text
        var out = text.map { FULLWIDTH_MAP[it] ?: it }.joinToString("")
        out = out.replace(DIGIT_O_REGEX, "0")
        out = out.replace(DIGIT_L_REGEX, "1")
        out = out.replace(THOUSANDS_REGEX, "$1$2")
        out = out.replace(DECIMAL_COMMA_REGEX, "$1.$2")
        return out
    }

    /**
     * 新增：带容错的价格解析。
     * 优先级：明确带小数点的价格 > 小数点丢失修复（¥ + 4~5 位纯整数且以 00 结尾）> 原值。
     * 绝不动的情况：8999 / 1999 这类不以 00 结尾的整数，以及没有 ¥ 符号的纯数字。
     */
    fun parsePriceWithTolerance(text: String): Double? {
        if (text.isBlank()) return null
        val normalized = normalizeOcrDigits(text)

        var plainCandidate: Double? = null
        val candidates = mutableListOf<Pair<String, Boolean>>() // 数字原文 → 是否带 ¥ 前缀

        for (m in KEYWORD_PRICE_REGEX.findAll(normalized)) {
            val raw = m.groupValues[2]
            val beforeNumber = m.value.substring(0, m.value.indexOf(raw)).trimEnd()
            val hasYen = beforeNumber.endsWith("¥") || beforeNumber.endsWith("￥")
            candidates.add(raw to hasYen)
        }
        for (m in YUAN_PRICE_REGEX.findAll(normalized)) {
            candidates.add(m.groupValues[1] to false)
        }
        if (candidates.isEmpty()) return null

        // 1) 明确写了小数点的直接用，不做任何猜测
        for ((raw, _) in candidates) {
            if (raw.contains('.')) return raw.toDoubleOrNull()
        }

        // 2) 只在「¥ 前缀 + 4~5 位纯整数 + 以 00 结尾」时怀疑小数点丢失
        for ((raw, hasYen) in candidates) {
            if (!hasYen) {
                raw.toDoubleOrNull()?.let { if (plainCandidate == null) plainCandidate = it }
                continue
            }
            if (raw.length in 4..5 && raw.all { it.isDigit() } && raw.endsWith("00")) {
                return raw.toDouble() / 100.0
            }
            raw.toDoubleOrNull()?.let { if (plainCandidate == null) plainCandidate = it }
        }
        return plainCandidate
    }

    /**
     * 新增：名称乱码判定。三种情况判乱码：
     *  1) 含替换符 \uFFFD（OCR 认不出的字）；
     *  2) 中日韩/字母/数字/常见标点/空格占比 < 0.6；
     *  3) 长度≥4 且私用区、兼容汉字、扩展汉字区、emoji 等异常块占比 > 0.3。
     * 正常中文商品名、英文型号（iPhone 16 Pro）都不会误判。
     */
    fun isGarbled(name: String): Boolean {
        if (name.isBlank()) return true
        if (name.contains('\uFFFD')) return true

        var valid = 0
        var abnormal = 0
        for (c in name) {
            val code = c.code
            val isCjk = code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF // 基本区 + 扩展 A
            val isLetter = c in 'a'..'z' || c in 'A'..'Z'
            val isDigit = c in '0'..'9'
            val isPunct = c in PUNCTUATION_CHARS
            if (isCjk || isLetter || isDigit || isPunct) {
                valid++
            } else if (
                code in 0xE000..0xF8FF ||    // 私用区
                code in 0xF900..0xFAFF ||    // CJK 兼容表意文字
                code in 0x20000..0x2FFFF ||  // CJK 扩展 B 及以上
                code in 0x1F000..0x1FAFF ||  // emoji / Symbol
                code in 0xFE00..0xFE0F ||    // 变体选择符
                c.isISOControl()
            ) {
                abnormal++
            }
        }
        if (valid.toFloat() / name.length < 0.6f) return true
        if (name.length >= 4 && abnormal.toFloat() / name.length > 0.3f) return true
        return false
    }

    /**
     * 新增：从原图识别名 a 与增强图识别名 b 里择优。
     * 乱码直接淘汰；两边都能用时按「长度适中 + 型号 + 品类词 + 少标点」打分。
     */
    fun pickBetterName(a: String, b: String): String {
        val first = a.trim()
        val second = b.trim()
        if (first.isEmpty() && second.isEmpty()) return ""
        if (first.isEmpty()) return second
        if (second.isEmpty()) return first

        val firstBad = isGarbled(first)
        val secondBad = isGarbled(second)
        if (firstBad && secondBad) return ""
        if (firstBad) return second
        if (secondBad) return first

        return if (scoreName(second) > scoreName(first)) second else first
    }

    // 新增：名称打分（分越高越像正常商品名）
    private fun scoreName(name: String): Int {
        val len = name.length
        var score = when {
            len in 6..30 -> 15
            len in 4..5 -> 5
            len > 40 -> -10
            else -> 0
        }
        if (ALNUM_MIX_REGEX.containsMatchIn(name)) score += 20
        if (CATEGORY_WORDS.any { name.contains(it, ignoreCase = true) }) score += 15
        val punctCount = name.count { it in PUNCTUATION_CHARS && !it.isWhitespace() }
        score -= (punctCount * 2).coerceAtMost(10)
        return score
    }

    /**
     * 新增：找出「看起来是价格行」的行索引，供界面层按索引取对应文字块区域放大重识。
     * 命中条件：价格关键词 + 数字，或纯数字 + 元。
     */
    fun lineBoxesForPrice(lines: List<String>): List<Int> {
        val result = mutableListOf<Int>()
        lines.forEachIndexed { index, line ->
            val hasDigit = line.any { it.isDigit() }
            val hasKeyword = PRICE_LINE_WORDS.any { line.contains(it) }
            if ((hasKeyword && hasDigit) || PRICE_LINE_YUAN_REGEX.containsMatchIn(line)) {
                result.add(index)
            }
        }
        return result
    }
}
