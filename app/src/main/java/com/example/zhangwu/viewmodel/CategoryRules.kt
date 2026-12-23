package com.example.zhangwu.viewmodel

/**
 * 新增：分类列表的纯逻辑规则（不碰数据库，便于纯 JVM 单测）。
 *
 * 主页分类栏 = 固定的默认分类「全部」+ 数据库里的自定义分类；
 * 历史上出现过重复分类、默认分类混进库里的脏数据（会导致 Compose key 重复闪退），
 * 所以合并、排序两步都必须去重并把默认分类剔出去。
 */
object CategoryRules {
    const val ALL = "全部"

    /** 合并展示列表：固定「全部」开头，自定义分类去重，同名的默认分类被过滤 */
    fun mergeForDisplay(dbNames: List<String>): List<String> {
        val custom = dbNames.filter { it != ALL && it.isNotBlank() }.distinct()
        return (listOf(ALL) + custom).distinct()
    }

    /** 拖拽后的顺序：剔掉默认分类与重复项，只留可排序的自定义分类 */
    fun customOrder(newOrder: List<String>): List<String> = newOrder.filter { it != ALL }.distinct()

    /**
     * 删除分类后回填排序号：把剩余自定义分类按当前顺序压成 0..n-1，消除空洞。
     * 返回 (分类名 → 新排序号)，调用方按此写库。
     */
    fun compactSortOrders(remainingInOrder: List<String>): List<Pair<String, Int>> =
        customOrder(remainingInOrder).mapIndexed { index, name -> name to index }
}
