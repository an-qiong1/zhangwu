package com.example.zhangwu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SmartAddParser 纯 JVM 单测：覆盖淘宝/京东/拼多多三种典型购物文本样本。
 */
class SmartAddParserTest {

    // ===== 淘宝样本 =====
    @Test
    fun `淘宝商品详情页`() {
        val text = """
            商品详情
            罗技鼠标 M590 无线蓝牙双模办公鼠标 静音鼠标 人体工学设计
            到手价 ¥129.00
            月销 2万+
            领券满99减5
            立即购买
            加入购物车
            2026年11月20日下单
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码", "通勤代步", "穿戴配饰"))

        assertTrue("名称应含商品主标题", result.name.contains("罗技鼠标"))
        assertEquals(129.0, result.price!!, 0.001)
        assertEquals("2026-11-20", result.date)
        assertEquals("文娱数码", result.category)
    }

    @Test
    fun `淘宝价格带前缀¥无空格`() {
        val result = SmartAddParser.parse("到手价¥59.9", listOf("文娱数码"))
        assertEquals(59.9, result.price!!, 0.001)
    }

    // ===== 京东样本 =====
    @Test
    fun `京东商品页`() {
        val text = """
            【京东】Apple iPhone 16 Pro 256GB 沙漠色钛金属
            Apple iPhone 16 Pro (A3298) 256GB 沙漠色钛金属 支持移动联通电信5G 双卡双待手机
            京东价 ￥8999.00
            已选：256GB 沙漠色钛金属
            配送至 北京市 朝阳区
            2026-11-18 下单
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码"))

        assertTrue("名称应含手机型号", result.name.contains("iPhone 16 Pro"))
        assertEquals(8999.0, result.price!!, 0.001)
        assertEquals("2026-11-18", result.date)
        assertEquals("文娱数码", result.category)
    }

    @Test
    fun `京东促销价前缀到手`() {
        val result = SmartAddParser.parse("到手价 1999元", listOf("文娱数码"))
        assertEquals(1999.0, result.price!!, 0.001)
    }

    // ===== 拼多多样本 =====
    @Test
    fun `拼多多商品页`() {
        val text = """
            拼多多
            智能手表 男士运动手环 蓝牙通话 防水 多功能 计步心率监测
            券后价 ¥89.5
            已拼10万+件
            官方补贴
            2026年11月使用
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "穿戴配饰"))

        assertTrue("名称应含手表", result.name.contains("智能手表"))
        assertEquals(89.5, result.price!!, 0.001)
        assertEquals("穿戴配饰", result.category)
    }

    // ===== 补充场景 =====
    @Test
    fun `无价格符号时价格为null`() {
        val result = SmartAddParser.parse("罗技鼠标 静音版", listOf("文娱数码"))
        assertNull(result.price)
        assertTrue(result.name.contains("罗技鼠标"))
    }

    @Test
    fun `无关键词命中分类时留未分类`() {
        // categories 没有"文娱数码"，关键词命中但分类名不在现有分类里 → 空（未分类）
        val result = SmartAddParser.parse("网易云音乐 蓝牙耳机 券后 99", listOf("全部", "自定义分类"))
        assertEquals("", result.category)
    }

    @Test
    fun `只给月日时取当前年份`() {
        val result = SmartAddParser.parse("物流预计11月26日送达", listOf())
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        assertEquals("$currentYear-11-26", result.date)
    }

    @Test
    fun `空输入返回空结果`() {
        val result = SmartAddParser.parse("  \n  ", listOf())
        assertEquals("", result.name)
        assertNull(result.price)
        assertEquals("", result.date)
        assertEquals("", result.category)
    }

    // ===== 修复回归：整段粘贴 / 订单号误抓 / 标题带卖点词 =====

    @Test
    fun `整段粘贴口令本文只取商品标题`() {
        // 用户反馈：整段粘贴时所有文字都塞进了名称
        val text = """
            8👈 MF799 X 打开淘宝APP，搜索【罗技鼠标 M590 无线静音办公鼠标】直达宝贝详情页
            到手价 ¥129.00
            2026年11月20日 下单
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码", "通勤代步", "穿戴配饰"))

        assertEquals("罗技鼠标 M590 无线静音办公鼠标", result.name)
        assertEquals(129.0, result.price!!, 0.001)
        assertEquals("2026-11-20", result.date)
    }

    @Test
    fun `OCR含订单号时名称取商品标题不取订单号`() {
        // 用户反馈：图片识别的名称变成了订单号
        val text = """
            订单号 20261120123456789012
            罗技鼠标 M590 无线双模 静音
            实付 ¥89.00
            2026-11-20
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码"))

        assertEquals("罗技鼠标 M590 无线双模 静音", result.name)
    }

    @Test
    fun `标题带包邮旗舰店时不整行误杀`() {
        // 标题含"包邮/旗舰店"是正常商品标题，不应整行剔除
        val text = """
            小米旗舰店 官方标配 无线充电器 包邮
            券后价 ¥69.00
            2026年11月20日下单
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码"))

        assertTrue("名称应含充电器", result.name.contains("充电器"))
        assertTrue("名称不应只是卖点词", result.name.length > 6)
    }

    // ===== 2026-11-27 修复回归：物料签收图地址误判 / 详情页标题提取 =====

    @Test
    fun `物料签收图不把地址当名称`() {
        // 用户反馈：导入物料签收界面图片，名称识别成了地址
        val text = """
            物料签收单
            签收人：张三 13800138000
            收货地址：福建省泉州市鲤城区中山北路88号3栋501室
            商品名称：得力A4复印纸 70g 500张/包
            到手价 ¥25.90
            2026年11月26日
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码"))

        assertEquals("得力A4复印纸 70g 500张/包", result.name)
        assertEquals(25.9, result.price!!, 0.001)
        assertEquals("2026-11-26", result.date)
    }

    @Test
    fun `纯地址行不带标签时也剔除`() {
        val text = """
            福建省泉州市鲤城区中山北路88号
            得力A4复印纸 70g
            ¥25
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("文娱数码"))

        assertEquals("得力A4复印纸 70g", result.name)
    }

    @Test
    fun `商品详情页无书名号标题可提取`() {
        // 用户反馈：商品详情页的标题提不出来名称
        val text = """
            商品详情
            罗技M590无线蓝牙双模鼠标 静音办公 人体工学
            到手价 ¥129.00
            月销2万+
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("全部", "文娱数码"))

        assertTrue("名称应含商品标题", result.name.contains("罗技M590"))
        assertEquals(129.0, result.price!!, 0.001)
    }

    @Test
    fun `字段标签直取品名`() {
        val result = SmartAddParser.parse("品名：小米充电宝20000毫安", listOf("文娱数码"))
        assertEquals("小米充电宝20000毫安", result.name)
    }

    @Test
    fun `签收图手机号行不当名称`() {
        // 用户反馈：签收图里手机号/收货人被当成名称
        val text = """
            收货人 李四 13900139000
            小米充电宝20000毫安 快充
            券后价 89元
        """.trimIndent()
        val result = SmartAddParser.parse(text, listOf("文娱数码"))

        assertTrue("名称应含商品", result.name.contains("小米充电宝"))
        assertTrue("名称不应含手机号", !result.name.contains("139"))
    }
}