package com.example.zhangwu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 新增：ProductImageCropper 选区算法纯 JVM 单测（不碰 Android、不跑 Gradle 冲突）。
 * 覆盖：详情页顶部主图、左侧主图、纯文字签收图返回 null、无文字块时取顶部中心。
 */
class ProductImageCropperTest {

    // 新增：两矩形交集面积，用来断言推断区与「真·商品图」确实重叠
    private fun overlap(a: TextBox, b: TextBox): Int {
        val ix = maxOf(0, minOf(a.right, b.right) - maxOf(a.left, b.left))
        val iy = maxOf(0, minOf(a.bottom, b.bottom) - maxOf(a.top, b.top))
        return ix * iy
    }

    private fun assertReasonable(r: TextBox, w: Int, h: Int) {
        assertTrue("矩形须在图内", r.left >= 0 && r.top >= 0 && r.right <= w && r.bottom <= h)
        assertTrue("宽高须为正", r.right > r.left && r.bottom > r.top)
        val ratio = (r.right - r.left).toFloat() / (r.bottom - r.top)
        assertTrue("宽高比须在 0.5~2.0，实际 $ratio", ratio >= 0.5f && ratio <= 2.0f)
        val areaRatio = (r.right - r.left).toFloat() * (r.bottom - r.top) / (w * h)
        assertTrue("面积须≥8%，实际 $areaRatio", areaRatio >= 0.08f)
    }

    @Test
    fun `详情页顶部有商品图时推断出上半部矩形`() {
        val w = 600
        val h = 1200
        // 商品主图几乎占满上半部
        val product = TextBox(25, 50, 575, 600)
        // 标题/价格/按钮等文字全在下半部
        val texts = listOf(
            TextBox(60, 620, 540, 680),
            TextBox(60, 700, 300, 740),
            TextBox(60, 760, 540, 820),
            TextBox(60, 900, 540, 960)
        )

        val r = ProductImageCropper.pickProductRegion(w, h, texts)
        assertNotNull("应推断出商品图区域", r)
        assertReasonable(r!!, w, h)
        assertTrue("区域须在上半部", (r.top + r.bottom) / 2f < h * 0.6f)
        val ov = overlap(r, product)
        assertTrue("推断区须与商品主图明显重叠，实际重叠 $ov", ov > product.width * product.height * 0.4)
    }

    @Test
    fun `商品图在左侧时推断出左半部矩形`() {
        val w = 1200
        val h = 800
        val product = TextBox(25, 50, 580, 750)
        // 文字块集中在右半部：标题、价格、参数、按钮
        val texts = listOf(
            TextBox(620, 80, 1150, 160),
            TextBox(620, 200, 1000, 250),
            TextBox(620, 300, 1100, 350),
            TextBox(620, 420, 1100, 470),
            TextBox(620, 560, 1150, 620),
            TextBox(620, 680, 1150, 740)
        )

        val r = ProductImageCropper.pickProductRegion(w, h, texts)
        assertNotNull("应推断出左侧商品图区域", r)
        assertReasonable(r!!, w, h)
        assertTrue("矩形中心须在左半部", (r.left + r.right) / 2f < w * 0.6f)
        val ov = overlap(r, product)
        assertTrue("推断区须与左侧商品图明显重叠，实际重叠 $ov", ov > product.width * product.height * 0.4)
    }

    @Test
    fun `全是文字的签收图返回null`() {
        val w = 600
        val h = 1000
        // 密集横条文字铺满整图（物料签收单：每行都是文字，没有大块空白）
        val texts = (0 until 25).map { i ->
            val y = i * 40
            TextBox(0, y, 600, minOf(y + 38, h))
        }

        val r = ProductImageCropper.pickProductRegion(w, h, texts)
        assertNull("文字密集、没有明显商品图时应返回 null", r)
    }

    @Test
    fun `无文字块时取顶部中心近方形区域`() {
        val w = 800
        val h = 1000

        val r = ProductImageCropper.pickProductRegion(w, h, emptyList())
        assertNotNull("无文字块也应给出兜底区域", r)
        assertReasonable(r!!, w, h)

        // 期望：边长 min(800*0.6, 1000*0.5)=480，左=(800-480)/2=160，上=1000*0.06=60
        assertEquals(160, r.left)
        assertEquals(60, r.top)
        assertEquals(640, r.right)
        assertEquals(540, r.bottom)
        assertTrue("须在顶部中心", r.top < h * 0.2f && (r.left + r.right) / 2f in (w * 0.4f)..(w * 0.6f))
    }
}
