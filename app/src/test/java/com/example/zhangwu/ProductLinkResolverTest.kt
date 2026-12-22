package com.example.zhangwu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 新增：ProductLinkResolver 纯 JVM 单测（不联网、不需要设备）。
 * resolve / downloadImage 是联网函数，不写单测。
 */
class ProductLinkResolverTest {

    @Test
    fun `淘宝口令里的链接能提取出来`() {
        val text = "8👈 MF799 X 打开淘宝APP，搜索【罗技鼠标 M590】直达宝贝详情页 https://m.tb.cn/h.TxYz123 复制这段内容"
        assertEquals("https://m.tb.cn/h.TxYz123", ProductLinkResolver.extractFirstUrl(text))
    }

    @Test
    fun `纯链接文本`() {
        val text = "https://item.jd.com/100012043978.html"
        assertEquals(text, ProductLinkResolver.extractFirstUrl(text))
    }

    @Test
    fun `无链接文本返回null`() {
        assertNull(ProductLinkResolver.extractFirstUrl("这个商品很好用 罗技鼠标 M590 到手价129"))
        assertNull(ProductLinkResolver.extractFirstUrl(""))
    }

    @Test
    fun `og标签标题和图片解析`() {
        val html = """
            <html><head>
            <meta property="og:title" content="罗技 M590 无线蓝牙双模鼠标">
            <meta property="og:image" content="https://img.example.com/m590.jpg">
            <meta property="og:description" content="静音办公 人体工学 双模连接">
            <title>备用标题</title>
            </head><body></body></html>
        """.trimIndent()
        val info = ProductLinkResolver.parseHtmlMeta(html)
        assertEquals("罗技 M590 无线蓝牙双模鼠标", info.title)
        assertEquals("https://img.example.com/m590.jpg", info.imageUrl)
        assertEquals("静音办公 人体工学 双模连接", info.description)
    }

    @Test
    fun `og标签缺失时用title兜底`() {
        val html = "<html><head><title>Apple iPhone 16 Pro 256GB</title></head><body></body></html>"
        assertEquals("Apple iPhone 16 Pro 256GB", ProductLinkResolver.parseHtmlMeta(html).title)
    }

    @Test
    fun `JSON-LD价格解析`() {
        val html = """
            <html><head>
            <meta property="og:title" content="智能手表">
            <script type="application/ld+json">
            {"@context":"https://schema.org","@type":"Product","name":"智能手表",
             "offers":{"@type":"Offer","price":"89.50","priceCurrency":"CNY"}}
            </script>
            </head><body></body></html>
        """.trimIndent()
        val info = ProductLinkResolver.parseHtmlMeta(html)
        assertEquals(89.5, info.price!!, 0.001)
        assertEquals("智能手表", info.title)
    }

    @Test
    fun `og价格与协议相对图片地址`() {
        val html = """
            <meta property="og:title" content="小米充电宝">
            <meta property="og:image" content="//img.example.com/powerbank.jpg">
            <meta property="og:price:amount" content="69">
            <meta name="twitter:description" content="20000毫安 快充">
        """.trimIndent()
        val info = ProductLinkResolver.parseHtmlMeta(html)
        assertEquals("https://img.example.com/powerbank.jpg", info.imageUrl)
        assertEquals(69.0, info.price!!, 0.001)
        assertEquals("20000毫安 快充", info.description)
    }

    @Test
    fun `空HTML或乱码不崩`() {
        val empty = ProductLinkResolver.parseHtmlMeta("")
        assertEquals("", empty.title)
        assertNull(empty.price)

        val garbage = ProductLinkResolver.parseHtmlMeta("\uFFFD\uFFFD<???>>> garbled {{ JSON ][ ")
        assertEquals("", garbage.title)
        assertEquals("", garbage.imageUrl)
        assertNull(garbage.price)
    }

    @Test
    fun `html实体被解码`() {
        val html = """<meta property="og:title" content="罗技 &amp; 苹果 &#39;M590&#39;">"""
        assertEquals("罗技 & 苹果 'M590'", ProductLinkResolver.parseHtmlMeta(html).title)
    }
}
