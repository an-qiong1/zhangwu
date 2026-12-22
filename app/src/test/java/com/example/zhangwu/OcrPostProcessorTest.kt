package com.example.zhangwu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 新增：OcrPostProcessor 纯 JVM 单测（不依赖 Android、不联网、不需要设备）。
 * 重点覆盖价格小数点丢失、逗号小数点、数字区 O/l 纠正、乱码判定、名称择优、价格行索引。
 */
class OcrPostProcessorTest {

    // ===== normalizeOcrDigits =====

    @Test
    fun `全角数字与全角标点转半角`() {
        assertEquals("129.00", OcrPostProcessor.normalizeOcrDigits("１２９．００"))
        assertEquals("12.90", OcrPostProcessor.normalizeOcrDigits("１２,９０"))
    }

    @Test
    fun `逗号小数点和千分位`() {
        assertEquals("12.90", OcrPostProcessor.normalizeOcrDigits("12,90"))
        assertEquals("1299", OcrPostProcessor.normalizeOcrDigits("1,299"))
        assertEquals("¥129.00", OcrPostProcessor.normalizeOcrDigits("¥129,00"))
    }

    @Test
    fun `数字区O改0但不改英文单词`() {
        assertEquals("100", OcrPostProcessor.normalizeOcrDigits("1O0"))
        assertEquals("M590", OcrPostProcessor.normalizeOcrDigits("M590"))
        assertEquals("Normal iPhone Model", OcrPostProcessor.normalizeOcrDigits("Normal iPhone Model"))
        // l 两侧是字母不是数字，不算数字区，保持原样
        assertEquals("AlB2", OcrPostProcessor.normalizeOcrDigits("AlB2"))
        // l / I 被数字包围才改成 1
        assertEquals("111", OcrPostProcessor.normalizeOcrDigits("1l1"))
        assertEquals("111", OcrPostProcessor.normalizeOcrDigits("1I1"))
    }

    // ===== parsePriceWithTolerance =====

    @Test
    fun `小数点丢失的12900还原成129`() {
        assertEquals(129.0, OcrPostProcessor.parsePriceWithTolerance("到手价 ¥12900")!!, 0.001)
        assertEquals(199.0, OcrPostProcessor.parsePriceWithTolerance("实付￥19900")!!, 0.001)
    }

    @Test
    fun `8999和1999不以00结尾绝不动`() {
        assertEquals(8999.0, OcrPostProcessor.parsePriceWithTolerance("京东价 ￥8999")!!, 0.001)
        assertEquals(1999.0, OcrPostProcessor.parsePriceWithTolerance("到手价 ¥1999")!!, 0.001)
    }

    @Test
    fun `明确小数点的价格直接用`() {
        assertEquals(129.0, OcrPostProcessor.parsePriceWithTolerance("到手价 ¥129.00")!!, 0.001)
        assertEquals(89.5, OcrPostProcessor.parsePriceWithTolerance("券后价 89.5元")!!, 0.001)
        assertEquals(25.9, OcrPostProcessor.parsePriceWithTolerance("¥25.90")!!, 0.001)
    }

    @Test
    fun `没有价格信息返回null`() {
        assertNull(OcrPostProcessor.parsePriceWithTolerance("罗技鼠标 M590 无线静音"))
        assertNull(OcrPostProcessor.parsePriceWithTolerance(""))
    }

    // ===== isGarbled =====

    @Test
    fun `替换符判乱码`() {
        assertTrue(OcrPostProcessor.isGarbled("罗技\uFFFD\uFFFD鼠标"))
        assertTrue(OcrPostProcessor.isGarbled("\uFFFD\uFFFD\uFFFD"))
    }

    @Test
    fun `正常中文名和英文型号不误判`() {
        assertFalse(OcrPostProcessor.isGarbled("罗技M590无线蓝牙双模鼠标"))
        assertFalse(OcrPostProcessor.isGarbled("Apple iPhone 16 Pro 256GB"))
        assertFalse(OcrPostProcessor.isGarbled("小米充电宝20000毫安"))
    }

    @Test
    fun `有效字符占比过低判乱码`() {
        assertTrue(OcrPostProcessor.isGarbled("@@@###$$$%%%^^^&&&"))
        assertFalse(OcrPostProcessor.isGarbled("正常商品-旗舰版"))
    }

    // ===== pickBetterName =====

    @Test
    fun `乱码名被淘汰`() {
        assertEquals(
            "罗技M590无线鼠标",
            OcrPostProcessor.pickBetterName("罗技\uFFFD\uFFFD", "罗技M590无线鼠标")
        )
        assertEquals(
            "Apple iPhone 16 Pro",
            OcrPostProcessor.pickBetterName("Apple iPhone 16 Pro", "\uFFFD\uFFFD\uFFFD")
        )
    }

    @Test
    fun `两边都正常时按型号品类词择优`() {
        val good = "罗技M590无线蓝牙双模鼠标 静音办公"
        val bad = "鼠标"
        assertEquals(good, OcrPostProcessor.pickBetterName(bad, good))
        assertEquals(good, OcrPostProcessor.pickBetterName(good, bad))
    }

    @Test
    fun `空值处理`() {
        assertEquals("罗技鼠标", OcrPostProcessor.pickBetterName("罗技鼠标", ""))
        assertEquals("罗技鼠标", OcrPostProcessor.pickBetterName("", "罗技鼠标"))
        assertEquals("", OcrPostProcessor.pickBetterName("", ""))
        assertEquals("", OcrPostProcessor.pickBetterName("\uFFFD", "\uFFFD"))
    }

    // ===== lineBoxesForPrice =====

    @Test
    fun `找出价格行索引`() {
        val lines = listOf(
            "商品详情",
            "罗技M590无线鼠标",
            "到手价 ¥129.00",
            "月销 2万+",
            "实付89元",
            "2026年11月20日"
        )
        assertEquals(listOf(2, 4), OcrPostProcessor.lineBoxesForPrice(lines))
    }

    @Test
    fun `没有价格行返回空列表`() {
        assertTrue(OcrPostProcessor.lineBoxesForPrice(listOf("商品名称", "罗技鼠标", "静音办公")).isEmpty())
        assertTrue(OcrPostProcessor.lineBoxesForPrice(emptyList()).isEmpty())
    }
}
