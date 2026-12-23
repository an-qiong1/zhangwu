package com.example.zhangwu.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 新增：分类列表规则单测（合并去重、拖拽顺序、删除后序号压缩）。
 * 这些规则历史上出过重复 key 闪退，必须被测试钉住。
 */
class CategoryRulesTest {

    @Test
    fun `合并且固定全部在首位`() {
        assertEquals(listOf("全部"), CategoryRules.mergeForDisplay(emptyList()))
        assertEquals(
            listOf("全部", "数码", "工具"),
            CategoryRules.mergeForDisplay(listOf("数码", "工具"))
        )
    }

    @Test
    fun `库里混入默认分类与重复项时去重`() {
        assertEquals(
            listOf("全部", "数码", "工具"),
            CategoryRules.mergeForDisplay(listOf("全部", "数码", "数码", "工具", "全部"))
        )
    }

    @Test
    fun `空名字不进列表`() {
        assertEquals(listOf("全部", "数码"), CategoryRules.mergeForDisplay(listOf("", "  ", "数码")))
    }

    @Test
    fun `拖拽顺序剔除默认分类与重复项`() {
        assertEquals(
            listOf("工具", "数码"),
            CategoryRules.customOrder(listOf("全部", "工具", "数码", "工具"))
        )
    }

    @Test
    fun `删除后序号压缩成连续值`() {
        // 原顺序：数码(0) 工具(1) 家居(2)，删掉工具后应压成 数码0 家居1
        val compacted = CategoryRules.compactSortOrders(listOf("数码", "家居"))
        assertEquals(listOf("数码" to 0, "家居" to 1), compacted)
    }

    @Test
    fun `压缩时忽略默认分类`() {
        val compacted = CategoryRules.compactSortOrders(listOf("全部", "数码", "家居"))
        assertEquals(listOf("数码" to 0, "家居" to 1), compacted)
    }
}
