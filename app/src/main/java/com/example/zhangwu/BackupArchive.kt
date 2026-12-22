package com.example.zhangwu

import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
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
            val json = String(zipBytes, Charsets.UTF_8)
            val type = object : TypeToken<BackupData>() {}.type
            return gson.fromJson<BackupData>(json, type)
                ?: throw IllegalArgumentException("备份文件解析失败")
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

        val type = object : TypeToken<BackupData>() {}.type
        val data = gson.fromJson<BackupData>(json, type)
            ?: throw IllegalArgumentException("备份文件解析失败")

        val restoredAssets = data.assets.map { it.copy(imageUri = restoreOneImage(it.imageUri, imagesDir)) }
        val restoredWishes = data.wishlist.map { it.copy(imageUri = restoreOneImage(it.imageUri, imagesDir) ?: "") }
        return data.copy(assets = restoredAssets, wishlist = restoredWishes)
    }

    /** 是否 zip 格式（前两字节 PK） */
    fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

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
