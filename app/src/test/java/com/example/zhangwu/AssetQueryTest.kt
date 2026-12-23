package com.example.zhangwu

import com.example.zhangwu.model.Asset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * 新增：资产筛选 / 排序 / 总览统计的纯 JVM 单测（从主页 derivedStateOf 抽到 AssetQuery 后回填）。
 */
class AssetQueryTest {

    private val day = TimeUnit.DAYS.toMillis(1)
    private val now = 1_700_000_000_000L

    private fun asset(
        id: Int,
        name: String = "物品$id",
        price: Double = 100.0,
        usedDays: Int = 10,
        category: String = "数码",
        status: String = "服役中",
        tags: List<String> = emptyList(),
        includeInSummary: Boolean = true
    ) = Asset(
        id = id,
        name = name,
        purchasePrice = price,
        purchaseDate = now - usedDays * day,
        expectedYears = 1,
        category = category,
        status = status,
        tags = tags,
        includeInSummary = includeInSummary
    )

    @Test
    fun `分类筛选 全部=不过滤 其它=精确匹配`() {
        val list = listOf(asset(1, category = "数码"), asset(2, category = "工具"))
        assertEquals(2, AssetQuery.filterAndSort(list, category = AssetQuery.ALL).size)
        assertEquals(listOf(2), AssetQuery.filterAndSort(list, category = "工具").map { it.id })
        assertTrue(AssetQuery.filterAndSort(list, category = "不存在").isEmpty())
    }

    @Test
    fun `标签筛选与分类筛选叠加生效`() {
        val list = listOf(
            asset(1, category = "数码", tags = listOf("办公")),
            asset(2, category = "数码", tags = listOf("游戏")),
            asset(3, category = "工具", tags = listOf("办公"))
        )
        val result = AssetQuery.filterAndSort(list, category = "数码", tag = "办公")
        assertEquals(listOf(1), result.map { it.id })
    }

    @Test
    fun `添加时间排序 升降序都为稳定反向`() {
        val list = listOf(asset(1), asset(2), asset(3))
        assertEquals(listOf(1, 2, 3), AssetQuery.filterAndSort(list, sortType = AssetSortType.ADD_TIME, ascending = true).map { it.id })
        assertEquals(listOf(3, 2, 1), AssetQuery.filterAndSort(list, sortType = AssetSortType.ADD_TIME, ascending = false).map { it.id })
    }

    @Test
    fun `物品状态排序按 服役中-已退役-已售出 顺序`() {
        val list = listOf(
            asset(1, status = "已售出"),
            asset(2, status = "服役中"),
            asset(3, status = "已退役"),
            asset(4, status = "未知状态")
        )
        assertEquals(listOf(2, 3, 1, 4), AssetQuery.filterAndSort(list, sortType = AssetSortType.STATUS, ascending = true).map { it.id })
        assertEquals(listOf(4, 1, 3, 2), AssetQuery.filterAndSort(list, sortType = AssetSortType.STATUS, ascending = false).map { it.id })
    }

    @Test
    fun `日均成本排序 当天买的天数0排最后`() {
        val list = listOf(
            asset(1, price = 100.0, usedDays = 10),  // 10/天
            asset(2, price = 1000.0, usedDays = 10), // 100/天
            asset(3, price = 50.0, usedDays = 0)     // 未使用一天 → 视为无穷大
        )
        assertEquals(listOf(1, 2, 3), AssetQuery.filterAndSort(list, sortType = AssetSortType.DAILY_COST, ascending = true, now = now).map { it.id })
        assertEquals(listOf(3, 2, 1), AssetQuery.filterAndSort(list, sortType = AssetSortType.DAILY_COST, ascending = false, now = now).map { it.id })
    }

    @Test
    fun `服役时长与物品价值排序`() {
        val list = listOf(
            asset(1, price = 300.0, usedDays = 5),
            asset(2, price = 100.0, usedDays = 50)
        )
        assertEquals(listOf(1, 2), AssetQuery.filterAndSort(list, sortType = AssetSortType.SERVICE_DURATION, ascending = true, now = now).map { it.id })
        assertEquals(listOf(2, 1), AssetQuery.filterAndSort(list, sortType = AssetSortType.VALUE, ascending = true, now = now).map { it.id })
    }

    @Test
    fun `总览统计 数量全算 金额只算勾选计入总览的`() {
        val list = listOf(
            asset(1, price = 1000.0, usedDays = 100, status = "服役中"),
            asset(2, price = 500.0, usedDays = 100, status = "已退役"),
            asset(3, price = 300.0, usedDays = 100, status = "已售出", includeInSummary = false)
        )
        val summary = AssetQuery.summarize(list, now)
        assertEquals(1, summary.serving)
        assertEquals(1, summary.retired)
        assertEquals(1, summary.sold)
        // 已退役仍计入金额（历史口径），未勾选的不计
        assertEquals(1500.0, summary.totalValue, 0.0001)
        // 日均成本同理：1000/100 + 500/100
        assertEquals(15.0, summary.totalDailyCost, 0.0001)
    }

    @Test
    fun `空列表统计全为0不崩`() {
        val summary = AssetQuery.summarize(emptyList(), now)
        assertEquals(AssetSummary(0, 0, 0, 0.0, 0.0), summary)
    }
}
