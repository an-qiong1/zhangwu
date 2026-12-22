package com.example.zhangwu

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 新增：ProductImageAnchorCropper 文字锚点反推算法纯 JVM 单测。
 * 覆盖：详情页上方图、左图右文、纯文字签收单返回 null、型号标题锚点优先。
 */
class ProductImageAnchorCropperTest {

    // 新增：两矩形交集面积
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
    fun `详情页标题在下半部商品图在上方`() {
        val w = 600
        val h = 1200
        // 真·商品图：上半部大块
        val product = TextBox(25, 50, 575, 600)
        val texts = listOf(
            LabeledTextBox(TextBox(60, 620, 540, 700), "罗技 M590 无线蓝牙双模鼠标"),
            LabeledTextBox(TextBox(60, 720, 300, 770), "到手价 129.00"),
            LabeledTextBox(TextBox(60, 790, 540, 850), "月销2万+ 包邮"),
            LabeledTextBox(TextBox(60, 900, 540, 960), "立即购买 加入购物车")
        )

        val r = ProductImageAnchorCropper.pickByAnchorWithText(w, h, texts)
        assertNotNull("应推断出商品图区域", r)
        assertReasonable(r!!, w, h)
        assertTrue("区域须在上半部", (r.top + r.bottom) / 2f < h * 0.6f)
        val ov = overlap(r, product)
        assertTrue("推断区须与真商品图明显重叠，实际重叠 $ov", ov > product.width * product.height * 0.4)
    }

    @Test
    fun `左图右文时推断出左侧区域`() {
        val w = 1200
        val h = 800
        val product = TextBox(25, 50, 580, 750)
        val texts = listOf(
            LabeledTextBox(TextBox(620, 80, 1150, 160), "Apple iPhone 16 Pro 256GB"),
            LabeledTextBox(TextBox(620, 200, 1000, 250), "到手价 8999.00"),
            LabeledTextBox(TextBox(620, 300, 1100, 350), "已选 256GB 沙漠色"),
            LabeledTextBox(TextBox(620, 420, 1100, 470), "配送至 北京市"),
            LabeledTextBox(TextBox(620, 560, 1150, 620), "支持5G 双卡双待"),
            LabeledTextBox(TextBox(620, 680, 1150, 740), "立即购买")
        )

        val r = ProductImageAnchorCropper.pickByAnchorWithText(w, h, texts)
        assertNotNull("应推断出左侧商品图区域", r)
        assertReasonable(r!!, w, h)
        assertTrue("矩形中心须在左半部", (r.left + r.right) / 2f < w * 0.5f)
        val ov = overlap(r, product)
        assertTrue("推断区须与左侧商品图明显重叠，实际重叠 $ov", ov > product.width * product.height * 0.4)
    }

    @Test
    fun `纯文字签收单返回null`() {
        val w = 600
        val h = 1000
        // 密集横条文字铺满，且全是签收/地址噪声，没有明显商品图
        val texts = (0 until 25).map { i ->
            val y = i * 40
            LabeledTextBox(TextBox(0, y, 600, minOf(y + 38, h)), "签收地址 联系电话 13800138000 第${i}行")
        }

        val r = ProductImageAnchorCropper.pickByAnchorWithText(w, h, texts)
        assertNull("文字密集、没有明显商品图时应返回 null", r)
    }

    @Test
    fun `带型号文字的标题块优先当锚点`() {
        val w = 600
        val h = 1200
        val product = TextBox(25, 50, 575, 560)
        // 靠上有个很短的促销条，靠下才是带型号的真标题
        val texts = listOf(
            LabeledTextBox(TextBox(60, 40, 300, 80), "限时特惠"),
            LabeledTextBox(TextBox(60, 620, 540, 700), "Apple iPhone 16 Pro 256GB 沙漠色钛金属"),
            LabeledTextBox(TextBox(60, 720, 300, 770), "到手价 8999.00")
        )

        val r = ProductImageAnchorCropper.pickByAnchorWithText(w, h, texts)
        assertNotNull(r)
        assertReasonable(r!!, w, h)
        val ov = overlap(r, product)
        assertTrue("应以型号标题为锚点、推断出其上方商品图，实际重叠 $ov", ov > product.width * product.height * 0.4)
    }

    @Test
    fun `纯几何入口无文本也能工作`() {
        val w = 600
        val h = 1200
        val product = TextBox(25, 50, 575, 600)
        val boxes = listOf(
            TextBox(60, 620, 540, 700),
            TextBox(60, 720, 300, 770),
            TextBox(60, 790, 540, 850)
        )

        val r = ProductImageAnchorCropper.pickByAnchor(w, h, boxes)
        assertNotNull("纯几何入口也应给出区域", r)
        assertReasonable(r!!, w, h)
        assertTrue("区域须在上半部", (r.top + r.bottom) / 2f < h * 0.6f)
        val ov = overlap(r, product)
        assertTrue("推断区须与真商品图明显重叠，实际重叠 $ov", ov > product.width * product.height * 0.4)
    }
}
