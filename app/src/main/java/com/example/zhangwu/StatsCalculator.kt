package com.example.zhangwu

import com.example.zhangwu.model.AcquisitionType
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.AssetStatus
import com.example.zhangwu.model.Subscription
import java.time.LocalDate

/** 新增：某个月的支出柱 */
data class MonthlyExpense(val year: Int, val month: Int, val amount: Double) {
    val label: String get() = "%d-%02d".format(year, month)
    val shortLabel: String get() = "${month}月"
}

/** 新增：分类占比条 */
data class CategoryShare(val category: String, val amount: Double, val ratio: Double)

/** 新增：榜单条目 */
data class RankItem(val name: String, val value: Double, val subtitle: String)

/** 新增：统计页快照（纯数据，供 UI 直接渲染） */
data class StatsSnapshot(
    val year: Int,
    val month: Int,
    /** 期间支出：仅自购资产，按购入日期归期 */
    val expense: Double,
    /** 期间回血：仅已售出且有售价，按售出日期归期 */
    val income: Double,
    /** 净支出 = 支出 - 回血 */
    val netExpense: Double,
    /** 期间获赠件数 */
    val giftedIn: Int,
    /** 期间送出件数 */
    val giftedOut: Int,
    /** 活跃订阅月均（单列，不混入资产支出） */
    val subscriptionMonthly: Double,
    val subscriptionActiveCount: Int,
    /** 近 12 个月支出柱 */
    val monthlyBars: List<MonthlyExpense>,
    /** 分类占比 Top5 + 其他 */
    val categoryShares: List<CategoryShare>,
    /** 期间最贵购入 Top5 */
    val topExpensive: List<RankItem>,
    /** 服役中日均成本 Top5 */
    val topDailyCost: List<RankItem>,
    /** 是否有任何数据可供展示 */
    val hasAnyData: Boolean
)

/**
 * 新增：花销统计计算（纯 JVM，便于单测）。
 * 口径：
 * - 支出 = 仅「自购」资产按 purchaseDate 归期求 purchasePrice 和
 * - 回血 = 仅「已售出」且 sellPrice 非空，按 sellDate 归期
 * - 获赠/送出不计收支，只计数
 * - 订阅单列月均（月/季/年 = amount / 1 / 3 / 12）
 */
object StatsCalculator {

    /**
     * 改造（P2-17）：统计页金额展示统一规则，与 Asset.price / ReminderRules.formatAmount 的"整数不带小数"风格对齐。
     * 整数值不带小数；非整数时绝对值 ≥ 100 取整、< 100 保留两位小数。纯函数，便于单测。
     */
    fun formatAmount(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        if (value == value.toLong().toDouble()) return value.toLong().toString()
        // 先四舍五入到分，避免 99.996 被格式化成 "100.00" 这类越档显示
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        if (rounded == rounded.toLong().toDouble()) return rounded.toLong().toString()
        return if (kotlin.math.abs(rounded) >= 100.0) "%.0f".format(rounded) else "%.2f".format(rounded)
    }

    fun compute(
        assets: List<Asset>,
        subscriptions: List<Subscription>,
        year: Int,
        month: Int,
        yearly: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): StatsSnapshot {
        val zoneStart = if (yearly) {
            DateHelper.toMillis(LocalDate.of(year, 1, 1))
        } else {
            DateHelper.toMillis(LocalDate.of(year, month, 1))
        }
        val zoneEnd = if (yearly) {
            DateHelper.toMillis(LocalDate.of(year + 1, 1, 1))
        } else {
            DateHelper.toMillis(LocalDate.of(year, month, 1).plusMonths(1))
        }
        fun inPeriod(ms: Long?): Boolean = ms != null && ms >= zoneStart && ms < zoneEnd

        var expense = 0.0
        var income = 0.0
        var giftedIn = 0
        var giftedOut = 0
        val byCategory = mutableMapOf<String, Double>()

        assets.forEach { asset ->
            if (asset.acquisitionType == AcquisitionType.PURCHASED && inPeriod(asset.purchaseDate)) {
                expense += asset.purchasePrice
                val key = asset.category.ifBlank { "未分类" }
                byCategory[key] = (byCategory[key] ?: 0.0) + asset.purchasePrice
            }
            if (asset.acquisitionType == AcquisitionType.GIFTED && inPeriod(asset.purchaseDate)) {
                giftedIn++
            }
            if (asset.status == AssetStatus.SOLD && asset.sellPrice != null && inPeriod(asset.sellDate)) {
                income += asset.sellPrice!!
            }
            if (asset.status == AssetStatus.GIFTED && inPeriod(asset.sellDate)) {
                giftedOut++
            }
        }

        val activeSubs = subscriptions.filter { it.isActive }
        val subMonthly = activeSubs.sumOf { it.monthlyEquivalent }

        // 近 12 个月柱状图：月视图取截止所选月的 12 个月，年视图取该年 1~12 月
        val months = mutableListOf<Pair<Int, Int>>()
        if (yearly) {
            for (m in 1..12) months += year to m
        } else {
            var y = year
            var m = month
            repeat(12) {
                months.add(0, y to m)
                m--
                if (m == 0) { m = 12; y-- }
            }
        }
        val barRangeStart = DateHelper.toMillis(LocalDate.of(months.first().first, months.first().second, 1))
        val lastMonth = months.last()
        val barRangeEnd = DateHelper.toMillis(LocalDate.of(lastMonth.first, lastMonth.second, 1).plusMonths(1))
        val expenseByMonth = mutableMapOf<Pair<Int, Int>, Double>()
        assets.forEach { asset ->
            if (asset.acquisitionType == AcquisitionType.PURCHASED &&
                asset.purchaseDate >= barRangeStart && asset.purchaseDate < barRangeEnd) {
                val d = DateHelper.toLocalDate(asset.purchaseDate)
                val key = d.year to d.monthValue
                expenseByMonth[key] = (expenseByMonth[key] ?: 0.0) + asset.purchasePrice
            }
        }
        val bars = months.map { (y, m) -> MonthlyExpense(y, m, expenseByMonth[y to m] ?: 0.0) }

        // 分类占比：按金额降序，Top5 + 其他
        val sortedCats = byCategory.entries.sortedByDescending { it.value }
        val top5 = sortedCats.take(5)
        val otherSum = sortedCats.drop(5).sumOf { it.value }
        val categoryShares = buildList {
            top5.forEach {
                add(CategoryShare(it.key, it.value, if (expense > 0) it.value / expense else 0.0))
            }
            if (otherSum > 0) {
                add(CategoryShare("其他", otherSum, if (expense > 0) otherSum / expense else 0.0))
            }
        }

        // 最贵购入 Top5（期间内自购）
        val topExpensive = assets
            .filter { it.acquisitionType == AcquisitionType.PURCHASED && inPeriod(it.purchaseDate) }
            .sortedByDescending { it.purchasePrice }
            .take(5)
            .map { RankItem(it.name, it.purchasePrice, DateHelper.formatDate(it.purchaseDate)) }

        // 服役中日均成本 Top5：价格 / max(1, 已用天数)
        val today = DateHelper.todayStart(nowMs)
        val topDaily = assets
            .filter { it.status == AssetStatus.SERVING && it.purchaseDate <= nowMs }
            .map { asset ->
                val usedDays = DateHelper.daysBetween(asset.purchaseDate, today).coerceAtLeast(1)
                RankItem(asset.name, asset.purchasePrice / usedDays, "已用 $usedDays 天 · ${asset.price}")
            }
            .sortedByDescending { it.value }
            .take(5)

        return StatsSnapshot(
            year = year,
            month = month,
            expense = expense,
            income = income,
            netExpense = expense - income,
            giftedIn = giftedIn,
            giftedOut = giftedOut,
            subscriptionMonthly = subMonthly,
            subscriptionActiveCount = activeSubs.size,
            monthlyBars = bars,
            categoryShares = categoryShares,
            topExpensive = topExpensive,
            topDailyCost = topDaily,
            hasAnyData = assets.isNotEmpty() || subscriptions.isNotEmpty()
        )
    }
}