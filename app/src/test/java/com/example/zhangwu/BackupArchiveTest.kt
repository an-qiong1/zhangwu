package com.example.zhangwu

import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 备份归档单测（纯 JVM）：验证自包含 zip 打包/解包、图片相对化与还原、旧 JSON 兼容。
 * 注意：不使用 android.net.Uri（纯 JVM 下是 stub），统一用 "file://" + 绝对路径字符串。
 */
class BackupArchiveTest {

    private val gson = GsonProvider.gson

    /** 直接返回 images 目录本身（与生产代码 imagesDir 语义一致） */
    private fun tempImagesDir(): File =
        File(Files.createTempDirectory("zw_backup_test").toFile(), "images").also { it.mkdirs() }

    private fun fileUri(file: File) = "file://${file.absolutePath}"

    /** 当前 app 真机数据格式：裸绝对路径（无 file:// 前缀） */
    private fun barePath(file: File) = file.absolutePath

    private fun sampleData(imgUri: String?, wishImgUri: String) = BackupData(
        assets = listOf(
            Asset(id = 1, name = "笔记本", purchasePrice = 5299.0, imageUri = imgUri),
            Asset(id = 2, name = "无图资产")
        ),
        wishlist = listOf(WishItem(id = 3L, name = "云台", price = 2999.0, targetDate = "", imageUri = wishImgUri)),
        categories = listOf("全部", "数码"),
        backupTime = "2026-12-22 14:00:00"
    )

    @Test
    fun `packOneImage 把图片目录内的真实文件改写成相对名`() {
        val dir = tempImagesDir()
        val img = File(dir, "thumb_a.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertEquals("images/thumb_a.jpg", BackupArchive.packOneImage(fileUri(img), dir))
    }

    @Test
    fun `packOneImage 对缺失文件与外部路径原样保留`() {
        val dir = tempImagesDir()
        assertEquals("images/missing.jpg", BackupArchive.packOneImage("images/missing.jpg", dir))
        assertEquals(null, BackupArchive.packOneImage(null, dir))
        assertEquals("", BackupArchive.packOneImage("", dir))
        val outside = File(dir.parentFile, "outside.jpg")
        assertEquals(fileUri(outside), BackupArchive.packOneImage(fileUri(outside), dir))
    }

    @Test
    fun `restoreOneImage 把相对名还原为落盘后的裸绝对路径`() {
        val dir = tempImagesDir()
        File(dir, "thumb_b.jpg").writeBytes(byteArrayOf(9, 9))
        assertEquals(barePath(File(dir, "thumb_b.jpg")), BackupArchive.restoreOneImage("images/thumb_b.jpg", dir))
    }

    @Test
    fun `packOneImage 认裸绝对路径（真机zhangwu_images格式）`() {
        val dir = tempImagesDir()
        val img = File(dir, "46ec8aa.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        // 真机数据就是裸路径，不是 file://
        assertEquals("images/46ec8aa.jpg", BackupArchive.packOneImage(barePath(img), dir))
    }

    @Test
    fun `restoreOneImage 对相对名但文件缺失时原样保留`() {
        val dir = tempImagesDir()
        assertEquals("images/none.jpg", BackupArchive.restoreOneImage("images/none.jpg", dir))
    }

    @Test
    fun `pack后unpack 图片文件与字段都完整还原`() {
        val dir = tempImagesDir()
        val img1 = File(dir, "thumb_1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val img2 = File(dir, "thumb_2.jpg").apply { writeBytes(byteArrayOf(5, 6, 7)) }
        val data = sampleData(barePath(img1), barePath(img2))

        val zip = BackupArchive.pack(data, dir, gson)
        assertTrue(BackupArchive.isZip(zip))

        // 模拟恢复到新设备：清掉图片目录，验证从 zip 解包
        img1.delete()
        img2.delete()

        val restored = BackupArchive.unpack(zip, dir, gson)
        assertEquals(2, restored.assets.size)
        assertEquals(1, restored.wishlist.size)
        assertEquals("笔记本", restored.assets[0].name)
        assertEquals(barePath(img1), restored.assets[0].imageUri)
        assertEquals(barePath(img2), restored.wishlist[0].imageUri)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), File(dir, "thumb_1.jpg").readBytes())
        assertArrayEquals(byteArrayOf(5, 6, 7), File(dir, "thumb_2.jpg").readBytes())
    }

    @Test
    fun `无图备份打包解包后imageUri保持不变`() {
        val dir = tempImagesDir()
        val zip = BackupArchive.pack(sampleData(null, ""), dir, gson)
        val restored = BackupArchive.unpack(zip, dir, gson)
        assertNull(restored.assets[0].imageUri)
        assertEquals("", restored.wishlist[0].imageUri)
    }

    @Test
    fun `unpack兼容旧纯JSON备份`() {
        val dir = tempImagesDir()
        val json = gson.toJson(sampleData("file:///old/dead/path.jpg", "content://media/legacy")).toByteArray(Charsets.UTF_8)
        assertFalse(BackupArchive.isZip(json))
        val restored = BackupArchive.unpack(json, dir, gson)
        assertEquals("file:///old/dead/path.jpg", restored.assets[0].imageUri)
        assertEquals("content://media/legacy", restored.wishlist[0].imageUri)
    }

    @Test
    fun `多记录引用同一张图只打包一份且还原正确`() {
        val dir = tempImagesDir()
        val img = File(dir, "thumb_same.jpg").apply { writeBytes(byteArrayOf(8, 8, 8)) }
        val uri = barePath(img)
        val data = BackupData(
            assets = listOf(Asset(id = 1, name = "A", imageUri = uri), Asset(id = 2, name = "B", imageUri = uri)),
            wishlist = emptyList(), categories = emptyList(), backupTime = "t"
        )
        val restored = BackupArchive.unpack(BackupArchive.pack(data, dir, gson), dir, gson)
        assertEquals(2, restored.assets.size)
        assertEquals(uri, restored.assets[0].imageUri)
        assertEquals(uri, restored.assets[1].imageUri)
        assertTrue(File(dir, "thumb_same.jpg").exists())
    }

    @Test
    fun `v4备份带上订阅耗材借出 打包解包后不丢`() {
        val dir = tempImagesDir()
        val data = BackupData(
            assets = listOf(Asset(id = 1, name = "机械键盘", location = "书房抽屉", acquisitionType = com.example.zhangwu.model.AcquisitionType.GIFTED)),
            wishlist = emptyList(),
            categories = listOf("数码"),
            backupTime = "t",
            subscriptions = listOf(
                com.example.zhangwu.model.Subscription(
                    id = 10, name = "音乐会员", amount = 15.0,
                    cycle = com.example.zhangwu.model.BillingCycle.MONTHLY,
                    nextDueDate = 1_800_000_000_000L
                )
            ),
            consumables = listOf(
                com.example.zhangwu.model.Consumable(
                    id = 20, name = "滤芯",
                    kind = com.example.zhangwu.model.ConsumableKind.CYCLE,
                    cycleDays = 90, lastActionDate = 1_700_000_000_000L
                )
            ),
            loans = listOf(
                com.example.zhangwu.model.Loan(
                    id = 30, assetId = 1, borrower = "张三", lendDate = 1_700_000_000_000L
                )
            )
        )
        val restored = BackupArchive.unpack(BackupArchive.pack(data, dir, gson), dir, gson)
        assertEquals(1, restored.subscriptions.size)
        assertEquals("音乐会员", restored.subscriptions[0].name)
        assertEquals(15.0, restored.subscriptions[0].amount, 0.0001)
        assertEquals(1, restored.consumables.size)
        assertEquals(90, restored.consumables[0].cycleDays)
        assertEquals(1, restored.loans.size)
        assertEquals("张三", restored.loans[0].borrower)
        assertEquals(1L, restored.loans[0].assetId)
        assertEquals("书房抽屉", restored.assets[0].location)
        assertEquals(com.example.zhangwu.model.AcquisitionType.GIFTED, restored.assets[0].acquisitionType)
        assertEquals(4, restored.version)
    }

    @Test
    fun `旧版v3备份解码后新字段有默认值且新列表为空`() {
        val legacy = """
            {
              "version": 3,
              "assets": [
                {"id": 1, "name": "老资产", "purchasePrice": 88.0, "purchaseDate": 1700000000000, "expectedYears": 2, "category": "数码", "status": "服役中", "remark": "", "tags": []}
              ],
              "wishlist": [],
              "categories": ["数码"],
              "backupTime": "2026-01-01 00:00:00"
            }
        """.trimIndent()
        val data = BackupArchive.decode(legacy, gson)
        assertEquals(1, data.assets.size)
        assertEquals("", data.assets[0].location)
        assertEquals(com.example.zhangwu.model.AcquisitionType.PURCHASED, data.assets[0].acquisitionType)
        assertTrue(data.subscriptions.isEmpty())
        assertTrue(data.consumables.isEmpty())
        assertTrue(data.loans.isEmpty())
    }
}
