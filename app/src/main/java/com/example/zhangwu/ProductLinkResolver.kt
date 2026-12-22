package com.example.zhangwu

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 新增：商品分享链接解析（P2 底层模块）。
 *
 * 职责分两层：
 *  - 纯 JVM 层（extractFirstUrl / parseHtmlMeta）：不碰 Android、不联网，可直接单测；
 *  - 联网层（resolve / downloadImage）：只在用户主动粘贴链接时调用，不做后台自动联网。
 *
 * 现实预期（必须如实告知）：淘宝/京东/拼多多的分享链接经常跳登录、跳 APP、返回反爬页面，
 * 此时 og 标签抓不到，只能拿回空信息，由上层降级回「口令文本解析 + 手动截图裁图」。
 * 本项目不引入任何新依赖，联网复用已有的 OkHttp 4.12.0。
 */

/** 新增：从网页里解析出的商品信息，字段抓取不到就是空串/null */
data class LinkProductInfo(
    val title: String = "",
    val imageUrl: String = "",
    val price: Double? = null,
    val description: String = ""
)

object ProductLinkResolver {

    // 新增：手机浏览器 UA，很多电商页对默认 Java UA 返回反爬/精简页
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Mobile Safari/537.36"

    // 新增：满足 RFC 3986 常见字符的 URL 提取。刻意不含中文，
    // 所以「打开淘宝APP，搜索【…】https://m.tb.cn/h.abc123 复制」里的链接能被干净切出来。
    private val URL_REGEX = Regex("""https?://[A-Za-z0-9._~:/?#\[\]@!&'()*+,;=%-]+""")

    // 新增：无协议头的常见短链兜底（有些口令里直接写 m.tb.cn/h.xxx 不带 https://）
    private val SCHEMELESS_URL_REGEX = Regex(
        """(m\.tb\.cn|v\.douyin\.com|item\.jd\.com|mobile\.yangkeduo\.com|www\.pinduoduo\.com|b23\.tv)/[A-Za-z0-9._~:/?#\[\]@!&'()*+,;=%-]+"""
    )

    // 新增：单一 OkHttp 实例复用连接池；8 秒超时，跟随 301/302 重定向（短链必需）
    private val HTTP_CLIENT: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // 新增：从分享口令/文本里提取第一个 URL；找不到返回 null
    fun extractFirstUrl(text: String): String? {
        if (text.isBlank()) return null
        URL_REGEX.find(text)?.let { m ->
            // 去掉中文文本里常见的结尾标点（URL 本体几乎不会以这些结尾）
            val url = m.value.trimEnd('.', ',', ';', ')', ']', '}')
            if (url.length > "https://".length) return url
        }
        SCHEMELESS_URL_REGEX.find(text)?.let { m ->
            return "https://" + m.value.trimEnd('.', ',', ';', ')', ']', '}')
        }
        return null
    }

    // 新增：从 HTML 里解商品信息。纯字符串解析，不依赖 Android / 网络
    fun parseHtmlMeta(html: String): LinkProductInfo {
        if (html.isBlank()) return LinkProductInfo()

        val title = metaContent(html, setOf("og:title", "twitter:title"))
            .ifBlank { docTitle(html) }
        val imageRaw = metaContent(
            html,
            setOf("og:image", "og:image:secure_url", "twitter:image", "image")
        )
        // 协议相对地址 //img.xxx.com/a.jpg 补成 https
        val image = when {
            imageRaw.startsWith("//") -> "https:$imageRaw"
            else -> imageRaw
        }
        val description = metaContent(
            html,
            setOf("og:description", "twitter:description", "description")
        )
        val price = metaContent(
            html,
            setOf("og:price:amount", "product:price:amount", "og:price", "price")
        ).toDoubleOrNull()
            ?: jsonLdPrice(html)

        return LinkProductInfo(
            title = title,
            imageUrl = image,
            price = price,
            description = description
        )
    }

    // 新增：跟随重定向抓网页 HTML 并解析；任何失败都返回 null，不抛异常给上层
    suspend fun resolve(url: String): LinkProductInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).header("User-Agent", MOBILE_UA).build()
            HTTP_CLIENT.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val html = resp.body?.string() ?: return@withContext null
                val info = parseHtmlMeta(html)
                if (info.title.isBlank() && info.imageUrl.isBlank() && info.price == null) {
                    null
                } else {
                    info
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    // 新增：把商品图下载到 app 私有目录 filesDir/images/link_{UUID}.jpg，
    // 返回绝对路径（不存 URL 字符串，避免授权/失效后图消失）。失败返回 null。
    suspend fun downloadImage(context: Context, imageUrl: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(imageUrl).header("User-Agent", MOBILE_UA).build()
            HTTP_CLIENT.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (bytes.isEmpty()) return@withContext null
                val dir = java.io.File(context.filesDir, "images")
                if (!dir.exists() && !dir.mkdirs()) return@withContext null
                val file = java.io.File(dir, "link_${UUID.randomUUID()}.jpg")
                file.writeBytes(bytes)
                file.absolutePath
            }
        } catch (e: Exception) {
            null
        }
    }

    // ===== 内部解析助手（纯字符串，可单测） =====

    // 新增：读 meta 标签的某个属性，兼容单双引号、属性前后空格
    private fun attr(tag: String, name: String): String? {
        val r = Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
        return r.find(tag)?.groupValues?.get(1)?.trim()
    }

    // 新增：找出 property/name/itemprop 命中任一 key 的 meta 标签，取它的 content。
    // 兼容属性倒序（content 写在 property 前面）。
    private fun metaContent(html: String, keys: Set<String>): String {
        val lowerKeys = keys.map { it.lowercase() }.toSet()
        val tagRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (m in tagRegex.findAll(html)) {
            val tag = m.value
            val key = (attr(tag, "property") ?: attr(tag, "name") ?: attr(tag, "itemprop"))
                ?.lowercase() ?: continue
            // itemprop=image 这种不带冒号的写法传进来时 key 就是 image
            if (lowerKeys.any { key == it || key.endsWith(":$it") }) {
                val content = attr(tag, "content") ?: continue
                if (content.isNotBlank()) return decodeHtml(content)
            }
        }
        return ""
    }

    // 新增：og 标签缺失时退回 HTML <title>
    private fun docTitle(html: String): String {
        val m = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE).find(html)
            ?: return ""
        return decodeHtml(m.groupValues[1].trim())
    }

    // 新增：JSON-LD 里的 price（含 offers 嵌套），og:price 抓不到时兜底
    private fun jsonLdPrice(html: String): Double? {
        val scriptRegex = Regex(
            """<script[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>([\s\S]*?)</script>""",
            RegexOption.IGNORE_CASE
        )
        val priceRegex = Regex(
            """["'](?:price|lowPrice)["']\s*:\s*["']?([0-9]+(?:\.[0-9]+)?)["']?""",
            RegexOption.IGNORE_CASE
        )
        for (s in scriptRegex.findAll(html)) {
            priceRegex.find(s.groupValues[1])?.let { return it.groupValues[1].toDoubleOrNull() }
        }
        return null
    }

    // 新增：解 HTML 实体，避免标题变成 &amp; 一堆乱码
    private fun decodeHtml(s: String): String {
        var out = s
        out = out.replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        val numRegex = Regex("""&#(\d+);|&#x([0-9a-fA-F]+);""")
        out = numRegex.replace(out) { m ->
            try {
                val cp = if (m.groupValues[1].isNotEmpty()) {
                    m.groupValues[1].toInt(10)
                } else {
                    m.groupValues[2].toInt(16)
                }
                if (cp in 0..0xFFFF) Char(cp).toString() else m.value
            } catch (e: Exception) {
                m.value
            }
        }
        return out.trim()
    }
}
