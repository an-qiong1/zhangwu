package com.example.zhangwu

import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 备份归档工具：把 BackupData 与其图片打包成"自包含 zip"，或从 zip 还原。
 *
 * 背景（AGENTS 第 6 节）：旧版本地导出/坚果云都只传纯 JSON，图片文件从未打包，
 * 导致恢复后 imageUri 指向 file:// 路径但图片丢失。本工具统一：
 *   zip 结构：
 *     backup.json            —— BackupData，其中每条 imageUri 改写为相对名 "images/xxx.jpg"
 *     images/xxx.jpg         —— 从 filesDir/images/ 收集来的实际图片文件
 *
 * 纯 JVM 逻辑（只用 java.util.zip + Gson），Uri/File 处理放在 [rewriteForPack]/[rewriteForRestore]
 * 里用字符串完成，便于单测覆盖。Android Context 只负责给出 images 目录。
 */
object BackupArchive {

    const val JSON_ENTRY = "backup.json"
    const val IMAGES_DIR = "images"
    private const val IMAGE_URI_PREFIX = "images/"
    /** 当前备份格式版本（与 BackupData.version 默认值保持一致）；v4 新增订阅/耗材/借出 */
    const val CURRENT_VERSION = 4
    /** 心愿图标默认值：纯 ASCII 限定在数据库层，业务层仍用这个 emoji */
    private const val WISH_DEFAULT_ICON = "❤️"

    /**
     * 打包：把 [data] 序列化成 backup.json，并把其中指向真实图片文件的 imageUri
     * 对应的文件收进 zip 的 images/ 目录；JSON 内 imageUri 改写为相对名。
     * @param imagesDir app 私有图片目录（filesDir/images）
     */
    fun pack(data: BackupData, imagesDir: File, gson: Gson): ByteArray {
        // 1. 改写数据：收集需要打包的图片文件，imageUri 换相对名
        val packedAssets = data.assets.map { asset ->
            asset.copy(imageUri = packOneImage(asset.imageUri, imagesDir))
        }
        val packedWishes = data.wishlist.map { wish ->
            wish.copy(imageUri = packOneImage(wish.imageUri, imagesDir) ?: "")
        }
        val packedData = data.copy(assets = packedAssets, wishlist = packedWishes)
        val json = gson.toJson(packedData)

        // 2. 写 zip：backup.json + images/xxx.jpg（去重，同一张图可能被多条记录引用）
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_ENTRY))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            val filesToPack = collectImageFiles(data, imagesDir)
            for (file in filesToPack) {
                zip.putNextEntry(ZipEntry("$IMAGES_DIR/${file.name}"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /**
     * 解包：从 zip 读出 backup.json，先把 images/ 下的图片解到 [imagesDir]，
     * 再把 JSON 内相对名 imageUri 改写回 file:// 绝对路径（指向新落盘的文件）。
     * 兼容旧纯 JSON 备份：若入参不是 zip（无 PK 头），按纯 JSON 解析，imageUri 原样保留。
     */
    fun unpack(zipBytes: ByteArray, imagesDir: File, gson: Gson): BackupData {
        if (!isZip(zipBytes)) {
            // 旧格式：纯 JSON，无图片可还原，imageUri 原样保留（死路径会由卡片侧回落成图标）
            return decode(String(zipBytes, Charsets.UTF_8), gson)
        }

        var json = ""
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                when {
                    entry.name == JSON_ENTRY -> {
                        json = zip.readBytes().toString(Charsets.UTF_8)
                    }
                    entry.name.startsWith("$IMAGES_DIR/") && !entry.isDirectory -> {
                        val fileName = entry.name.removePrefix("$IMAGES_DIR/")
                        if (fileName.isNotBlank()) {
                            if (!imagesDir.exists()) imagesDir.mkdirs()
                            val target = File(imagesDir, fileName)
                            target.outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (json.isBlank()) throw IllegalArgumentException("备份包缺少 backup.json")

        val data = decode(json, gson)

        val restoredAssets = data.assets.map { it.copy(imageUri = restoreOneImage(it.imageUri, imagesDir)) }
        val restoredWishes = data.wishlist.map { it.copy(imageUri = restoreOneImage(it.imageUri, imagesDir) ?: "") }
        return data.copy(assets = restoredAssets, wishlist = restoredWishes)
    }

    /** 是否 zip 格式（前两字节 PK） */
    fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    /**
     * 新增：带默认值兜底的 JSON 解码。
     *
     * Gson 反序列化 Kotlin data class 时走 Unsafe 分配、不跑构造器，所以 data class 里的默认值
     * （includeInSummary=true、tags=emptyList、version=3）在"老备份缺字段"时不生效：
     * 布尔会变成 false、List 会变成 null（下游 `.tags` 直接 NPE，总览金额也会归零）。
     * 这里先把缺的字段补成当前版本的默认值，再交给 Gson 解析，老备份（如 1.2 版没有
     * includeInSummary）恢复后语义与旧版一致。
     */
    fun decode(json: String, gson: Gson): BackupData {
        val root = runCatching { JsonParser.parseString(json).asJsonObject }.getOrElse {
            throw IllegalArgumentException("备份文件解析失败")
        }

        if (!root.has("version")) root.addProperty("version", CURRENT_VERSION)
        if (!root.has("backupTime") || root.get("backupTime").isJsonNull) root.addProperty("backupTime", "")
        if (!root.has("categories") || !root.get("categories").isJsonArray) root.add("categories", JsonArray())
        if (!root.has("assets") || !root.get("assets").isJsonArray) root.add("assets", JsonArray())
        if (!root.has("wishlist") || !root.get("wishlist").isJsonArray) root.add("wishlist", JsonArray())
        // 新增（v4）：三张新表；老备份缺字段补空数组，保证老备份可恢复且语义不变
        if (!root.has("subscriptions") || !root.get("subscriptions").isJsonArray) root.add("subscriptions", JsonArray())
        if (!root.has("consumables") || !root.get("consumables").isJsonArray) root.add("consumables", JsonArray())
        if (!root.has("loans") || !root.get("loans").isJsonArray) root.add("loans", JsonArray())

        root.getAsJsonArray("assets").forEach { el ->
            val o = el.asJsonObject
            putDefault(o, "includeInSummary", JsonPrimitive(true))
            // 新增：v9 字段默认值（Gson 按枚举名解析 AcquisitionType）
            putDefault(o, "location", JsonPrimitive(""))
            putDefault(o, "acquisitionType", JsonPrimitive("PURCHASED"))
            putDefault(o, "purchasePrice", JsonPrimitive(0.0))
            putDefault(o, "purchaseDate", JsonPrimitive(0L))
            putDefault(o, "expectedYears", JsonPrimitive(0))
            fillTextIfBlank(o, "name", "")
            fillTextIfBlank(o, "category", "未分类")
            fillTextIfBlank(o, "status", "服役中")
            fillTextIfBlank(o, "remark", "")
            if (!o.has("tags") || !o.get("tags").isJsonArray) o.add("tags", JsonArray())
        }

        root.getAsJsonArray("wishlist").forEach { el ->
            val o = el.asJsonObject
            putDefault(o, "price", JsonPrimitive(0.0))
            putDefault(o, "isPurchased", JsonPrimitive(false))
            fillTextIfBlank(o, "name", "")
            fillTextIfBlank(o, "targetDate", "")
            fillTextIfBlank(o, "icon", WISH_DEFAULT_ICON)
            fillTextIfBlank(o, "remark", "")
            fillTextIfBlank(o, "imageUri", "")
        }

        // 新增：订阅字段兜底（缺字段时用安全默认值，避免 Gson 反序列化出 null 枚举）
        root.getAsJsonArray("subscriptions").forEach { el ->
            val o = el.asJsonObject
            fillTextIfBlank(o, "name", "")
            putDefault(o, "amount", JsonPrimitive(0.0))
            fillTextIfBlank(o, "cycle", "MONTHLY")
            putDefault(o, "nextDueDate", JsonPrimitive(0L))
            putDefault(o, "autoRenew", JsonPrimitive(true))
            putDefault(o, "remindDaysBefore", JsonPrimitive(3))
            fillTextIfBlank(o, "category", "")
            fillTextIfBlank(o, "note", "")
            putDefault(o, "isActive", JsonPrimitive(true))
            putDefault(o, "createdAt", JsonPrimitive(0L))
        }

        // 新增：耗材字段兜底
        root.getAsJsonArray("consumables").forEach { el ->
            val o = el.asJsonObject
            fillTextIfBlank(o, "name", "")
            fillTextIfBlank(o, "kind", "EXPIRY")
            putDefault(o, "remindDaysBefore", JsonPrimitive(3))
            fillTextIfBlank(o, "note", "")
            fillTextIfBlank(o, "status", "ACTIVE")
            putDefault(o, "createdAt", JsonPrimitive(0L))
        }

        // 新增：借出字段兜底
        root.getAsJsonArray("loans").forEach { el ->
            val o = el.asJsonObject
            putDefault(o, "assetId", JsonPrimitive(0L))
            fillTextIfBlank(o, "borrower", "")
            putDefault(o, "lendDate", JsonPrimitive(0L))
            fillTextIfBlank(o, "note", "")
            putDefault(o, "createdAt", JsonPrimitive(0L))
        }

        return gson.fromJson(root, BackupData::class.java)
            ?: throw IllegalArgumentException("备份文件解析失败")
    }

    private fun fillTextIfBlank(obj: JsonObject, key: String, fallback: String) {
        val value = obj.get(key)
        if (value == null || value.isJsonNull) obj.addProperty(key, fallback)
    }

    /** 缺字段才补默认值（Gson 2.10 的 JsonObject 没有 putIfAbsent） */
    private fun putDefault(obj: JsonObject, key: String, value: JsonPrimitive) {
        if (!obj.has(key)) obj.add(key, value)
    }

    // ---------- 纯逻辑：供单测直接覆盖 ----------

    /**
     * 打包单条 imageUri：只要它指向真实存在的本地图片文件（裸绝对路径或 file://），
     * 就改写成相对名 "images/xxx.jpg"；否则原样保留（content:// 临时授权、死路径无法打包）。
     * 修复：历史数据 imageUri 是裸路径且落在 zhangwu_images/ 目录，旧逻辑只认 file://+images 目录导致一张图都没打包。
     */
    fun packOneImage(imageUri: String?, imagesDir: File): String? {
        if (imageUri.isNullOrBlank()) return imageUri
        val file = toLocalFile(imageUri, imagesDir) ?: return imageUri
        if (!file.exists()) return imageUri
        return "$IMAGE_URI_PREFIX${file.name}"
    }

    /**
     * 还原单条 imageUri：相对名 "images/xxx.jpg" 且文件已落盘 → 改写为裸绝对路径（与当前 app 数据格式一致）；
     * 其它（旧绝对路径、content://、相对名但文件缺失）原样保留。
     */
    fun restoreOneImage(imageUri: String?, imagesDir: File): String? {
        if (imageUri.isNullOrBlank()) return imageUri
        if (!imageUri.startsWith(IMAGE_URI_PREFIX)) return imageUri
        val fileName = imageUri.removePrefix(IMAGE_URI_PREFIX)
        val file = File(imagesDir, fileName)
        return if (file.exists()) file.absolutePath else imageUri
    }

    /** 从 data 里收集所有需要打包的图片文件（去重） */
    private fun collectImageFiles(data: BackupData, imagesDir: File): List<File> {
        val uris = data.assets.mapNotNull { it.imageUri } + data.wishlist.map { it.imageUri }
        return uris.mapNotNull { toLocalFile(it, imagesDir) }
            .filter { it.exists() }
            .distinctBy { it.name }
    }

    /**
     * imageUri → 本地文件对象。兼容三种历史格式：
     *  - "images/xxx.jpg" 相对名（本工具打包后生成的）
     *  - "file:///data/.../xxx.jpg" 带协议绝对路径（ImageCompressor 生成）
     *  - "/data/.../xxx.jpg" 裸绝对路径（旧版 App 直接存的，当前主力格式）
     * 不再限制必须在 imagesDir 内——历史图片落在 files/zhangwu_images/ 等目录，只要文件真实存在就打包。
     */
    private fun toLocalFile(imageUri: String, imagesDir: File): File? {
        return when {
            imageUri.startsWith(IMAGE_URI_PREFIX) -> File(imagesDir, imageUri.removePrefix(IMAGE_URI_PREFIX))
            imageUri.startsWith("file://") -> File(imageUri.removePrefix("file://"))
            else -> {
                // 裸绝对路径：Android 上是 /data/...，Windows 单测上是 C:\...，用 isAbsolute 统一判断
                // 排除 content://、http:// 等带协议的 URI（它们不是本地文件）
                if (imageUri.contains("://")) null else {
                    val file = File(imageUri)
                    if (file.isAbsolute) file else null
                }
            }
        }
    }
}
