package com.example.zhangwu

import com.example.zhangwu.model.Asset
import androidx.compose.runtime.Immutable

/**
 * 新增：资产列表的筛选 / 排序 / 统计纯逻辑。
 *
 * 从 `ZhangwuAppScreen` 内联的 derivedStateOf 里抽出来，行为保持一致（同样的筛选顺序、
 * 同样的排序键），目的是让这些规则能被纯 JVM 单测盯住，也顺手把"每张卡都调一次
 * usedDays() 取当前时间"变成整批共用一个时间戳（同一帧内排序结果稳定）。
 */
object AssetQuery {
    const val ALL = "全部"

    /** 位置筛选里表示"未填位置"的哨兵值（因为空串不好当 chip 显示） */
    const val NO_LOCATION = "未填位置"

    /** 新增（P3）：状态筛选里表示"借出中"的哨兵值（不是资产状态，是借出登记派生出来的） */
    const val BORROWED = "借出中"

    /** 分类筛选 → 标签筛选 → 位置筛选 → 状态筛选 → 排序（升/降序），与主页列表完全同口径 */
    fun filterAndSort(
        assets: List<Asset>,
        category: String = ALL,
        tag: String = ALL,
        location: String = ALL,
        status: String = ALL,
        borrowedAssetIds: Set<Int> = emptySet(),
        sortType: AssetSortType = AssetSortType.ADD_TIME,
        ascending: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): List<Asset> {
        val filtered = assets
            .filter { category == ALL || it.category == category }
            .filter { tag == ALL || it.tags.contains(tag) }
            .filter {
                when (location) {
                    ALL -> true
                    NO_LOCATION -> it.location.isBlank()
                    else -> it.location == location
                }
            }
            .filter {
                when (status) {
                    ALL -> true
                    BORROWED -> it.id in borrowedAssetIds
                    else -> it.status == status
                }
            }
        val comparator = Comparator<Asset> { a, b ->
            sortKey(a, sortType, now).compareTo(sortKey(b, sortType, now))
        }
        return if (ascending) filtered.sortedWith(comparator) else filtered.sortedWith(comparator.reversed())
    }

    /**
     * 总览统计：数量按全部资产算；金额与日均成本只统计 includeInSummary=true 的资产。
     * 已售出/已退役不影响计价口径（保持历史语义）；获赠物品按估值（purchasePrice）计入。
     * 新增：已送出数量单独统计（不再混进已退役/已售出）。
     */
    fun summarize(assets: List<Asset>, now: Long = System.currentTimeMillis()): AssetSummary {
        var serving = 0
        var retired = 0
        var sold = 0
        var gifted = 0
        var valueSum = 0.0
        var dailyCostSum = 0.0
        for (a in assets) {
            when (a.status) {
                "服役中" -> serving++
                "已退役" -> retired++
                "已售出" -> sold++
                "已送出" -> gifted++
            }
            if (a.includeInSummary) {
                valueSum += a.purchasePrice
                val days = a.usedDays(now)
                if (days > 0) dailyCostSum += a.purchasePrice / days
            }
        }
        return AssetSummary(serving, retired, sold, valueSum, dailyCostSum, gifted)
    }

    /** 新增：资产搜索匹配规则（名称/分类/标签/位置/备注），与搜索页共用，便于单测 */
    fun matchesQuery(asset: Asset, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        return asset.name.contains(q, ignoreCase = true) ||
            asset.category.contains(q, ignoreCase = true) ||
            asset.location.contains(q, ignoreCase = true) ||
            asset.remark.contains(q, ignoreCase = true) ||
            asset.tags.any { it.contains(q, ignoreCase = true) }
    }

    /** 排序键统一成 Double，升序取小到大，降序由 reversed() 处理（与改动前的 compareBy 等价） */
    private fun sortKey(asset: Asset, type: AssetSortType, now: Long): Double = when (type) {
        AssetSortType.ADD_TIME -> asset.id.toDouble()
        AssetSortType.PURCHASE_TIME -> asset.purchaseDate.toDouble()
        AssetSortType.DAILY_COST -> asset.usedDays(now).let {
            if (it > 0) asset.purchasePrice / it else Double.MAX_VALUE
        }
        AssetSortType.STATUS -> when (asset.status) {
            "服役中" -> 0.0
            "已退役" -> 1.0
            "已售出" -> 2.0
            "已送出" -> 3.0
            else -> 4.0
        }
        AssetSortType.SERVICE_DURATION -> asset.usedDays(now).toDouble()
        AssetSortType.VALUE -> asset.purchasePrice
    }
}

/** 总览统计结果（原主页私有 AssetStats 抽出来，便于单测） */
@Immutable
data class AssetSummary(
    val serving: Int,
    val retired: Int,
    val sold: Int,
    val totalValue: Double,
    val totalDailyCost: Double,
    // 新增：已送出数量（默认 0，老调用点不用改）
    val gifted: Int = 0
)
