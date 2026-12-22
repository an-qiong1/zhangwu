package com.example.zhangwu

/**
 * 快速添加解析器：把粘贴文本 / 购物截图 OCR 出的文本解析成
 * {名称、价格、日期、品类}，供资产/心愿添加页预览填表。
 *
 * 纯 Kotlin，不依赖 Android 与 ML Kit，方便单元测试。
 *
 * 修复（2026-11-27）：物料签收图把地址当成名称、商品详情页标题提不出来。
 *  - 新增签收/地址行黑名单（字段标签 + 手机号 + 行政区划/门牌组合），整行剔除；
 *  - 新增「商品名称/品名/标题：xxx」字段标签直取，优先级最高；
 *  - 名称评分从「越长越好」改成「中等长度加分、超长降权」，避免地址/长说明胜出；
 *  - 弱噪声词（包邮/旗舰店/官方/正品）从整行删除改成扣点分，不再误杀正常标题；
 *  - 靠前的有效行给少量位置加分，贴近「详情页第一行就是标题」的真实排版。
 */
data class SmartParseResult(
    val name: String = "",
    val price: Double? = null,
    val date: String = "",      // yyyy-MM-dd；解析不出为空串
    val category: String = ""   // 匹配到的现有分类名；空 = 未分类
)

object SmartAddParser {

    /** 价格关键词优先匹配：到手价/实付/券后/单价/价格/尾款（可带 ¥ 或冒号） */
    private val PRICE_KEYWORD_REGEX = Regex(
        """(到手价|实付|券后价?|单价|价格|优惠价|活动价|尾款)\s*[:：]?\s*[¥￥]?\s*(\d+(?:\.\d{1,2})?)"""
    )

    /** 兜底：任意位置的 ¥/￥ 符号 + 数字 */
    private val PRICE_SYMBOL_REGEX = Regex("""[¥￥]\s*(\d+(?:\.\d{1,2})?)""")

    /** 完整日期：2026/11/26、2026-11-26、2026.11.26、2026年11月26日 */
    private val DATE_FULL_REGEX = Regex("""(\d{4})\s*[年./-]\s*(\d{1,2})\s*[月./-]\s*(\d{1,2})\s*日?""")

    /** 仅月日：11月26日 → 取当前年份 */
    private val DATE_MONTH_DAY_REGEX = Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*日""")

    /** 形如 "1234.5 元" 的价格行 */
    private val REGEX_AMOUNT_LINE = Regex("""\d+(?:\.\d{1,2})?\s*元""")

    /** URL / 分享口令特征：命中即剔除（淘宝口令、京东分享、复制链接等） */
    private val URL_ORAL_REGEX = Regex(
        """https?://|m\.tb\.cn|w?\.jd\.com|\.pdd\.[a-z]+|v\.douyin|复制(这段|这条)|打开.{0,6}(淘宝|京东|拼多多|抖音|闲鱼|快手)|搜索.{0,4}打开|长按.{0,4}识别|查看宝贝|直达链接"""
    )

    /** 引号/书名号包裹的商品标题：「…」、【…】为目标文本，口令行优先从这里提 */
    private val QUOTED_TITLE_REGEX = Regex("""[「【]([^」】]{2,80})[」】]""")

    /** 书名号内纯平台名（【京东】【淘宝】…）不算商品标题，跳过 */
    private val PLATFORM_NAMES = listOf("京东", "淘宝", "天猫", "拼多多", "抖音", "闲鱼", "快手", "小红书", "苏宁", "唯品会")

    /** 字段标签直取：「商品名称/商品标题/品名/标题/名称：xxx」 */
    private val FIELD_LABEL_REGEX = Regex(
        """(商品名称|商品标题|宝贝标题|品名|标题|名称)\s*[:：]\s*([^\n\r]{2,100})"""
    )

    /** 签收/地址字段标签：命中即整行剔除（物料签收图的高频噪声） */
    private val ADDRESS_LABEL_WORDS = listOf(
        "收货人", "签收人", "收件人", "寄件人", "发件人", "联系电话", "联系方式",
        "收件地址", "收货地址", "寄件地址", "配送地址", "详细地址", "配送至", "签收"
    )

    /** 手机号（允许 138-0000-0000 / 138 0000 0000 写法） */
    private val PHONE_REGEX = Regex("""1[3-9]\d[\s-]?\d{4}[\s-]?\d{4}""")

    /** 行政区划词（省/市/区/县/镇/街道） */
    private val ADMIN_DIVISION_REGEX = Regex("""(省|市|自治区|区|县|镇|街道)""")

    /** 门牌词（88号 / 3栋 / 2单元 / 501室 / xx路 / xx村） */
    private val HOUSE_NUMBER_REGEX = Regex("""(\d+号|\d+栋|\d+单元|\d+室|\d+楼|\d+层|路|街|巷|村)""")

    /** 型号特征：字母+数字混排（M590 / A3298 / iPhone 16 Pro / 5G） */
    private val ALNUM_MIX_REGEX = Regex("""[A-Za-z]+[0-9]|[0-9]+[A-Za-z]""")

    /** 8 位以上纯数字串：订单号、手机号、物流单号 */
    private val PURE_DIGITS_REGEX = Regex("""\d[\d\s]{7,}""")

    /** 强噪声词：子句命中即整条剔除（UI 操作/交易状态/单号/口令，不可能是商品名） */
    private val NOISE_WORDS = listOf(
        "¥", "￥", "元", "到手价", "实付", "券后", "单价", "价格", "优惠", "活动价", "尾款",
        "销量", "评价", "月销", "优惠券", "领券", "立即", "马上", "购买",
        "加入购物车", "已选", "规格", "数量", "快递", "运费", "退款", "退货", "售后",
        "客服", "服务", "分期", "白条", "花呗", "库存",
        "订单号", "单号", "订单", "下单", "发货", "物流", "支付", "待付款", "待收货", "交易",
        "打开", "复制", "链接", "搜索", "口令", "长按", "扫码", "直达",
        "商品详情", "宝贝详情", "订单详情", "详情页", "确认收货", "查看账单"
    )

    /** 弱噪声词：仅扣点分，不再整行删除（包邮/旗舰店等可出现在正常商品标题里） */
    private val WEAK_NOISE_WORDS = listOf("包邮", "满减", "保障", "店铺", "旗舰店", "自营", "官方", "正品")

    /** 内置品类关键词表：命中后若命中分类名不在现有分类里，则视为未分类（不硬造孤儿分类） */
    private val CATEGORY_KEYWORDS = mapOf(
        "通勤代步" to listOf(
            "车", "骑行", "电动", "摩托", "头盔", "脚垫", "坐垫", "双肩包", "背包", "滑板",
            "平衡车", "雨衣", "车锁", "链条锁"
        ),
        "文娱数码" to listOf(
            "手机", "电脑", "笔记本", "平板", "ipad", "耳机", "音箱", "相机", "键盘", "鼠标",
            "显示器", "游戏机", "switch", "ps5", "手柄", "摄像头", "无人机", "充电器", "移动电源", "硬盘"
        ),
        "穿戴配饰" to listOf(
            "手表", "手环", "项链", "手链", "戒指", "耳环", "耳钉", "眼镜", "皮带", "钱包",
            "帽子", "围巾", "手套", "袜子"
        )
    )

    /**
     * 解析一段文本。
     * @param categories 现有分类列表（可能含"全部"等默认项，内部会排除）
     */
    fun parse(input: String, categories: List<String> = emptyList()): SmartParseResult {
        if (input.isBlank()) return SmartParseResult()
        val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val price = findPrice(input)
        val date = findDate(input)
        val name = findName(lines, date)
        val category = findCategory(name, categories)
        return SmartParseResult(name = name, price = price, date = date, category = category)
    }

    /** 价格：优先关键词（到手价 > 实付 > 券后 > 单价 > 价格…），找不到再用 ¥ 符号 */
    private fun findPrice(text: String): Double? {
        PRICE_KEYWORD_REGEX.find(text)?.let { return it.groupValues[2].toDoubleOrNull() }
        return PRICE_SYMBOL_REGEX.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun findDate(text: String): String {
        DATE_FULL_REGEX.find(text)?.let { m ->
            return formatDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        DATE_MONTH_DAY_REGEX.find(text)?.let { m ->
            val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            return formatDate(year, m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
        return ""
    }

    private fun formatDate(year: Int, month: Int, day: Int): String {
        val safeMonth = month.coerceIn(1, 12)
        val safeDay = day.coerceIn(1, 31)
        return "%04d-%02d-%02d".format(year, safeMonth, safeDay)
    }

    /**
     * 名称识别（2026-11-27 改造）：
     * 1) 字段标签「商品名称/品名/标题：xxx」直取，优先级最高；
     * 2) 分享口令里的书名号标题「…」/【…】次之（纯平台名除外）；
     * 3) 每行按句读/逗号/多空格拆成子句，子句级剔除链接口令、单号、价格日期、
     *    签收/地址行、强噪声行；
     * 4) 剩余子句按「中等长度 + 型号特征 + 品类词 + 靠前位置」加权评分，弱噪声只扣分。
     */
    fun findName(lines: List<String>, date: String): String {
        // 1) 字段标签直取：签收单/详情页明确写「商品名称：」时，冒号后就是名称
        for (line in lines) {
            FIELD_LABEL_REGEX.find(line)?.let { m ->
                val v = m.groupValues[2].trim()
                if (v.length in 2..100 && !isAddressLine(v) && !hasNoise(v) && !isPriceOrDateLine(v)) return v
            }
        }

        // 2) 口令行里的书名号标题优先：【…】/「…」（纯平台名如【京东】除外）
        for (line in lines) {
            QUOTED_TITLE_REGEX.find(line)?.let { m ->
                val q = m.groupValues[1].trim()
                if (q.length in 2..100 && PLATFORM_NAMES.none { q == it }) return q
            }
        }

        // 3) 拆子句：长行(整段粘贴/OCR 多行并成一行)按句读、逗号、多空格切开
        data class Candidate(val text: String, val lineIndex: Int)
        val candidates = mutableListOf<Candidate>()
        lines.forEachIndexed { index, line ->
            val t = line.trim()
            if (t.isEmpty()) return@forEachIndexed
            val parts = if (t.length > 40) {
                t.split(Regex("""[。！？；、，,]{1,}| {2,}"""))
            } else {
                listOf(t)
            }
            parts.forEach { p ->
                val c = p.trim()
                if (c.length in 2..100) candidates.add(Candidate(c, index))
            }
        }
        if (candidates.isEmpty()) return ""

        // 4) 子句级清洗：新增 isAddressLine 剔除物料签收图的收货地址行
        val clean = candidates.filterNot { c ->
            URL_ORAL_REGEX.containsMatchIn(c.text) ||        // 链接/口令
                PURE_DIGITS_REGEX.containsMatchIn(c.text) || // 纯数字单号/手机号
                isPriceOrDateLine(c.text) ||                 // 价格/日期行
                isAddressLine(c.text) ||                     // 签收/地址行（新增）
                hasNoise(c.text)                             // 操作词/交易状态词/单号词
        }
        if (clean.isEmpty()) return ""

        // 5) 加权评分：中等长度加分、超长降权，弱噪声只扣分不整行删
        return clean.maxByOrNull { c ->
            val text = c.text
            val len = text.length
            var score = when {
                len in 6..30 -> 15      // 正常商品标题长度，最可能是名称
                len in 4..5 -> 5
                len > 40 -> -10         // 超长说明/地址串降权
                else -> -5
            }
            if (ALNUM_MIX_REGEX.containsMatchIn(text)) score += 20            // 型号款号
            if (CATEGORY_KEYWORDS.values.any { kws -> kws.any { text.contains(it) } }) score += 15 // 品类词
            if (text.count { it.isDigit() } > 3) score -= 15                   // 数字过多(价格/数量/地址)
            if (hasWeakNoise(text)) score -= 3                                 // 卖点词轻微扣分
            if (c.lineIndex <= 2) score += 5                                   // 靠前有效行(详情页标题常在首行)
            score
        }?.text ?: ""
    }

    /** 签收/地址行判定：字段标签、手机号、或行政区划+门牌组合 */
    private fun isAddressLine(line: String): Boolean {
        if (ADDRESS_LABEL_WORDS.any { line.contains(it) }) return true
        if (PHONE_REGEX.containsMatchIn(line)) return true
        val admin = ADMIN_DIVISION_REGEX.findAll(line).count()
        val house = HOUSE_NUMBER_REGEX.findAll(line).count()
        return admin >= 1 && house >= 1 && (admin + house) >= 2
    }

    /** 子句是否含强噪声词（UI 操作词/交易状态词/单号词） */
    private fun hasNoise(line: String): Boolean =
        NOISE_WORDS.any { line.contains(it) }

    /** 子句是否含「标题可容忍」的卖点/店铺词（包邮/旗舰店等） */
    private fun hasWeakNoise(line: String): Boolean =
        WEAK_NOISE_WORDS.any { line.contains(it) }

    /** 子句是否像价格/日期/数量（整句几乎只有数字和单位） */
    private fun isPriceOrDateLine(line: String): Boolean {
        if (REGEX_AMOUNT_LINE.containsMatchIn(line)) return true
        if (PRICE_SYMBOL_REGEX.containsMatchIn(line)) return true   // ¥/￥ + 数字
        if (DATE_FULL_REGEX.containsMatchIn(line)) return true
        if (DATE_MONTH_DAY_REGEX.containsMatchIn(line)) return true
        // 整句几乎只有数字+少量字（如 "2026年11月使用"）
        val digitCount = line.count { it.isDigit() }
        val nonDigitCount = line.count { !it.isDigit() && !it.isWhitespace() && it !in "+-." }
        return digitCount >= 4 && nonDigitCount <= 5
    }

    /**
     * 品类匹配：先看名称里是否直接包含某个现有分类名，再走内置关键词表；
     * 关键词命中但其分类不在现有列表里时返回空（未分类）。
     */
    fun findCategory(name: String, categories: List<String>): String {
        val available = categories
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "全部" && it != "未分类" }
        // 1. 现有分类名直接出现在名称里
        for (c in available) {
            if (name.contains(c)) return c
        }
        // 2. 内置关键词
        for ((cat, keywords) in CATEGORY_KEYWORDS) {
            if (keywords.any { name.contains(it, ignoreCase = true) }) {
                return if (available.contains(cat)) cat else ""
            }
        }
        return ""
    }
}
