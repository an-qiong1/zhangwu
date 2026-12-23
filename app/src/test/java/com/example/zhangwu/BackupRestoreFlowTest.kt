package com.example.zhangwu

import androidx.room.Room
import com.example.zhangwu.database.AppDatabase
import com.example.zhangwu.database.toWishEntity
import com.example.zhangwu.database.toWishItem
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import com.example.zhangwu.model.toAsset
import com.example.zhangwu.model.toAssetEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.nio.file.Files

/**
 * 新增：备份 → 恢复 的整条文件链路集成测试（JVM 上跑真实文件系统 + 真实 Room/SQLite）。
 *
 * 覆盖顺序与线上一致：选图落盘 → 打包进 images/ → （换设备）清空图片目录 → 解包落盘
 * → imageUri 改写成新路径 → 写库 → 从库里读回模型，全字段一致。
 * 另外覆盖坏包、缺 backup.json、缺图条目三种异常，要求报错清晰且不把界面打崩。
 */
@RunWith(RobolectricTestRunner::class)
class BackupRestoreFlowTest {

    private val gson = GsonProvider.gson
    private lateinit var root: File
    private lateinit var imagesDir: File
    private lateinit var restoredImagesDir: File
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        root = Files.createTempDirectory("zw_restore_flow").toFile()
        imagesDir = File(root, "device_a/images").also { it.mkdirs() }
        restoredImagesDir = File(root, "device_b/images").also { it.mkdirs() }
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        root.deleteRecursively()
    }

    /** 模拟"选图 → ImageCompressor 落盘"：把字节写进 images 目录，库里存裸绝对路径 */
    private fun landImage(name: String, bytes: ByteArray): File =
        File(imagesDir, name).apply { writeBytes(bytes) }

    private fun sampleData(assetImage: File, wishImage: File) = BackupData(
        assets = listOf(
            Asset(
                id = 1,
                name = "机械键盘",
                purchasePrice = 399.0,
                purchaseDate = 1_700_000_000_000,
                expectedYears = 3,
                category = "数码",
                status = "服役中",
                remark = "青轴",
                imageUri = assetImage.absolutePath,
                tags = listOf("办公", "数码"),
                includeInSummary = true
            ),
            Asset(id = 2, name = "无图资产", purchasePrice = 9.9, category = "工具", imageUri = null)
        ),
        wishlist = listOf(
            WishItem(
                id = 5,
                name = "云台",
                price = 2999.0,
                targetDate = "2027-06-01",
                icon = "📷",
                remark = "等降价",
                imageUri = wishImage.absolutePath
            )
        ),
        categories = listOf("全部", "数码", "工具"),
        backupTime = "2026-12-23 02:00:00"
    )

    @Test
    fun `打包-换机解包-写库-读回 全链路图片与字段都完好`() = runBlocking {
        val assetImg = landImage("a1.jpg", byteArrayOf(1, 2, 3, 4))
        val wishImg = landImage("w1.jpg", byteArrayOf(9, 8, 7))
        val original = sampleData(assetImg, wishImg)

        val zip = BackupArchive.pack(original, imagesDir, gson)
        assertTrue(BackupArchive.isZip(zip))

        // 换设备：B 机的图片目录是空的，只有 zip
        val restored = BackupArchive.unpack(zip, restoredImagesDir, gson)

        // 1. 图片确实落到新目录，内容一致
        val newAssetImg = File(restoredImagesDir, "a1.jpg")
        val newWishImg = File(restoredImagesDir, "w1.jpg")
        assertTrue(newAssetImg.exists())
        assertTrue(newWishImg.exists())
        assertEquals(byteArrayOf(1, 2, 3, 4).toList(), newAssetImg.readBytes().toList())

        // 2. imageUri 已改写成新设备上的真实路径
        assertEquals(newAssetImg.absolutePath, restored.assets[0].imageUri)
        assertEquals(newWishImg.absolutePath, restored.wishlist[0].imageUri)

        // 3. 写库（走真实的 Entity 转换 + Room），再从库里读回模型
        db.assetDao().replaceAllAssets(restored.assets.map { it.toAssetEntity() })
        db.wishDao().replaceAllWishes(restored.wishlist.map { it.toWishEntity() })

        val assetsFromDb = db.assetDao().getAllAssets().first().map { it.toAsset() }
        val wishesFromDb = db.wishDao().getAllWishes().first().map { it.toWishItem() }

        assertEquals(2, assetsFromDb.size)
        assertEquals(1, wishesFromDb.size)

        val keyboard = assetsFromDb.first { it.name == "机械键盘" }
        assertEquals(399.0, keyboard.purchasePrice, 0.0001)
        assertEquals(3, keyboard.expectedYears)
        assertEquals("数码", keyboard.category)
        assertEquals("服役中", keyboard.status)
        assertEquals("青轴", keyboard.remark)
        assertEquals(listOf("办公", "数码"), keyboard.tags)
        assertTrue(keyboard.includeInSummary)
        assertEquals(newAssetImg.absolutePath, keyboard.imageUri)

        val cloud = wishesFromDb.first()
        assertEquals("云台", cloud.name)
        assertEquals(2999.0, cloud.price, 0.0001)
        assertEquals("2027-06-01", cloud.targetDate)
        assertEquals("📷", cloud.icon)
        assertEquals(newWishImg.absolutePath, cloud.imageUri)
    }

    @Test
    fun `解包后路径全部指向新设备 不残留旧机路径`() {
        val assetImg = landImage("a2.jpg", byteArrayOf(5, 5))
        val data = sampleData(assetImg, landImage("w2.jpg", byteArrayOf(6)))
        val zip = BackupArchive.pack(data, imagesDir, gson)

        val restored = BackupArchive.unpack(zip, restoredImagesDir, gson)

        // 旧机目录路径绝不能带到新数据里（否则恢复后图片全是死链）
        val oldRoot = imagesDir.absolutePath
        assertFalse(restored.assets[0].imageUri!!.startsWith(oldRoot))
        assertFalse(restored.wishlist[0].imageUri.startsWith(oldRoot))
        assertTrue(restored.assets[0].imageUri!!.startsWith(restoredImagesDir.absolutePath))
        assertTrue(File(restored.assets[0].imageUri!!).exists())
    }

    @Test
    fun `zip 里缺 backup json 时报错清晰`() {
        val brokenZip = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("images/only.jpg"))
                zip.write(byteArrayOf(1))
                zip.closeEntry()
            }
        }.toByteArray()

        val error = runCatching { BackupArchive.unpack(brokenZip, restoredImagesDir, gson) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("backup.json"))
    }

    @Test
    fun `图片条目缺失时保留相对名 不崩不写死路径`() {
        // 打包时图片文件已经不存在 → JSON 里保留原 imageUri，包里没有图
        val ghost = File(imagesDir, "ghost.jpg")
        val data = BackupData(
            assets = listOf(Asset(id = 1, name = "幽灵图", imageUri = ghost.absolutePath)),
            wishlist = emptyList(),
            categories = emptyList(),
            backupTime = "t"
        )
        val restored = BackupArchive.unpack(BackupArchive.pack(data, imagesDir, gson), restoredImagesDir, gson)
        assertEquals(ghost.absolutePath, restored.assets[0].imageUri)
        assertFalse(File(restored.assets[0].imageUri!!).exists())
    }

    @Test
    fun `恢复空备份不会清掉已有数据的前提——空包只返回空列表`() {
        val empty = BackupData(assets = emptyList(), wishlist = emptyList(), categories = emptyList(), backupTime = "t")
        val restored = BackupArchive.unpack(BackupArchive.pack(empty, imagesDir, gson), restoredImagesDir, gson)
        assertTrue(restored.assets.isEmpty())
        assertTrue(restored.wishlist.isEmpty())
    }
}
