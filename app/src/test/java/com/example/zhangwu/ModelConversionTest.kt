package com.example.zhangwu

import com.example.zhangwu.database.AssetEntity
import com.example.zhangwu.database.WishEntity
import com.example.zhangwu.database.toWishEntity
import com.example.zhangwu.database.toWishItem
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.WishItem
import com.example.zhangwu.model.toAsset
import com.example.zhangwu.model.toAssetEntity
import com.example.zhangwu.model.toSubscription
import com.example.zhangwu.model.toSubscriptionEntity
import com.example.zhangwu.model.toConsumable
import com.example.zhangwu.model.toConsumableEntity
import com.example.zhangwu.model.toLoan
import com.example.zhangwu.model.toLoanEntity
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * 新增：Entity ↔ Model 转换、标签 JSON、备份模型序列化的纯 JVM 单测。
 * 重点盯历史脏数据（tags 坏 JSON、老备份缺字段）不能崩、不能丢值。
 */
class ModelConversionTest {

    private val gson = GsonProvider.gson

    private fun entity(
        id: Long = 7,
        tags: String = "[\"数码\",\"办公\"]",
        imageUri: String? = "/data/images/a.jpg",
        includeInSummary: Boolean = true
    ) = AssetEntity(
        id = id,
        name = "机械键盘",
        purchasePrice = 399.0,
        purchaseDate = 1_700_000_000_000,
        expectedYears = 3,
        category = "数码",
        status = "服役中",
        sellDate = null,
        sellPrice = null,
        remark = "青轴",
        imageUri = imageUri,
        tags = tags,
        includeInSummary = includeInSummary
    )

    @Test
    fun `资产 Entity 往返 Model 后字段不丢`() {
        val asset = entity().toAsset()
        assertEquals(7, asset.id)
        assertEquals("机械键盘", asset.name)
        assertEquals(399.0, asset.purchasePrice, 0.0001)
        assertEquals(listOf("数码", "办公"), asset.tags)
        assertEquals("服役中", asset.status)
        assertTrue(asset.includeInSummary)

        val back = asset.toAssetEntity()
        assertEquals(7L, back.id)
        assertEquals("[\"数码\",\"办公\"]", back.tags)
        assertEquals("/data/images/a.jpg", back.imageUri)
    }

    @Test
    fun `空标签与坏 JSON 兜底成空列表而不是崩`() {
        // 历史数据里 tags 可能是空串、null 字面量、被截断的 JSON
        listOf("", "  ", "null", "[", "[null]", "{}").forEach { dirty ->
            assertTrue("脏 tags=$dirty 应该兜底为空", entity(tags = dirty).toAsset().tags.isEmpty())
        }
    }

    @Test
    fun `标签 JSON 里混入 null 元素时只保留有效标签`() {
        val tags = entity(tags = "[\"数码\",null,\"办公\"]").toAsset().tags
        assertEquals(listOf("数码", "办公"), tags)
    }

    @Test
    fun `imageUri 可空、includeInSummary=false 原样透传`() {
        val asset = entity(imageUri = null, includeInSummary = false).toAsset()
        assertNull(asset.imageUri)
        assertEquals(false, asset.includeInSummary)
        assertEquals(false, asset.toAssetEntity().includeInSummary)
    }

    @Test
    fun `心愿 Entity 往返 Model 后字段不丢`() {
        val wish = WishEntity(
            id = 3,
            name = "云台",
            price = 2999.0,
            targetDate = "2027-06-01",
            isPurchased = true,
            icon = "text-icon",
            remark = "等降价",
            imageUri = "/data/images/w.jpg"
        )
        val model = wish.toWishItem()
        assertEquals(WishItem(3, "云台", 2999.0, "2027-06-01", true, "text-icon", "等降价", "/data/images/w.jpg"), model)
        assertEquals(wish, model.toWishEntity())
    }

    @Test
    fun `资产计算属性在固定时间点结果稳定`() {
        val purchase = 1_700_000_000_000L
        val now = purchase + TimeUnit.DAYS.toMillis(100)
        val asset = Asset(
            id = 1,
            name = "x",
            purchasePrice = 1000.0,
            purchaseDate = purchase,
            expectedYears = 1
        )
        assertEquals(100, asset.usedDays(now))
        assertEquals(365, asset.totalDays)
        assertEquals(100f / 365f, asset.progress(now), 0.0001f)
        assertEquals("¥10", asset.dailyCost(now))
        assertEquals("¥1000", asset.price)
    }

    @Test
    fun `未设置年限时进度为 0、日均成本按实际天数照算`() {
        val purchase = 1_700_000_000_000L
        val now = purchase + TimeUnit.DAYS.toMillis(40)
        val asset = Asset(
            id = 1,
            name = "x",
            purchasePrice = 100.0,
            purchaseDate = purchase,
            expectedYears = 0
        )
        assertEquals(0, asset.totalDays)
        assertEquals(0f, asset.progress(now), 0.0001f)
        assertEquals("¥2.5", asset.dailyCost(now))
        // 刚买当天没有使用天数，避免除零
        assertEquals("¥0", asset.dailyCost(purchase))
    }

    @Test
    fun `备份模型序列化后能原样读回`() {
        val data = BackupData(
            assets = listOf(entity().toAsset()),
            wishlist = listOf(WishItem(1, "云台", 2999.0, "2027-06-01", false, "i", "r", "")),
            categories = listOf("全部", "数码"),
            backupTime = "2026-12-23 01:00:00"
        )
        val json = gson.toJson(data)
        val type = object : TypeToken<BackupData>() {}.type
        val restored = gson.fromJson<BackupData>(json, type)
        assertEquals(data, restored)
    }

    @Test
    fun `老备份缺新字段时用默认值兜底`() {
        // 模拟早期备份 JSON：没有 version / includeInSummary / tags / 分类状态等后来加的字段
        val legacyJson = """
            {
              "assets": [
                {"id": 1, "name": "老资产", "purchasePrice": 88.0, "purchaseDate": 1700000000000}
              ],
              "wishlist": [
                {"id": 2, "name": "老心愿", "price": 66.0, "targetDate": "2026-01-01"}
              ],
              "categories": ["数码"],
              "backupTime": "2025-01-01 00:00:00"
            }
        """.trimIndent()

        // 必须走 BackupArchive.decode：裸 gson.fromJson 不跑构造器，默认值不会生效
        val data = BackupArchive.decode(legacyJson, gson)

        assertEquals("老资产", data.assets[0].name)
        assertEquals(0, data.assets[0].expectedYears)
        assertTrue("缺字段时默认计入总览（否则恢复后总览金额归零）", data.assets[0].includeInSummary)
        assertTrue(data.assets[0].tags.isEmpty())
        assertEquals("未分类", data.assets[0].category)
        assertEquals("服役中", data.assets[0].status)
        assertEquals("老心愿", data.wishlist[0].name)
        assertEquals(4, data.version)
        // 新增（v9）：老资产默认自购、无位置；三张新表为空
        assertEquals("", data.assets[0].location)
        assertEquals(com.example.zhangwu.model.AcquisitionType.PURCHASED, data.assets[0].acquisitionType)
        assertTrue(data.subscriptions.isEmpty())
        assertTrue(data.consumables.isEmpty())
        assertTrue(data.loans.isEmpty())
    }

    @Test
    fun `资产新字段 位置与来源 往返不丢`() {
        val asset = entity().copy(
            location = "主卧衣柜第2层",
            acquisitionType = "gifted"
        ).toAsset()
        assertEquals("主卧衣柜第2层", asset.location)
        assertEquals(com.example.zhangwu.model.AcquisitionType.GIFTED, asset.acquisitionType)

        val back = asset.toAssetEntity()
        assertEquals("主卧衣柜第2层", back.location)
        assertEquals("gifted", back.acquisitionType)
    }

    @Test
    fun `旧数据 acquisitionType 缺省或未知时按自购兜底`() {
        assertEquals(
            com.example.zhangwu.model.AcquisitionType.PURCHASED,
            com.example.zhangwu.model.AcquisitionType.fromCode(null)
        )
        assertEquals(
            com.example.zhangwu.model.AcquisitionType.PURCHASED,
            com.example.zhangwu.model.AcquisitionType.fromCode("weird")
        )
    }

    @Test
    fun `订阅 耗材 借出 往返与计算属性正确`() {
        // 订阅：季付 90 元 = 月均 30
        val sub = com.example.zhangwu.model.Subscription(
            id = 2, name = "云存储", amount = 90.0,
            cycle = com.example.zhangwu.model.BillingCycle.QUARTERLY,
            nextDueDate = 1_800_000_000_000L, remindDaysBefore = 5
        )
        assertEquals(30.0, sub.monthlyEquivalent, 0.0001)
        assertEquals(360.0, sub.yearlyEquivalent, 0.0001)
        assertEquals(sub, sub.toSubscriptionEntity().toSubscription())

        // 耗材：周期型下次到期 = 上次更换 + 周期天数
        val consumable = com.example.zhangwu.model.Consumable(
            id = 3, name = "净水器滤芯",
            kind = com.example.zhangwu.model.ConsumableKind.CYCLE,
            cycleDays = 90, lastActionDate = 1_700_000_000_000L
        )
        assertEquals(1_700_000_000_000L + 90L * 86_400_000L, consumable.nextDueDate)
        assertEquals(consumable, consumable.toConsumableEntity().toConsumable())

        // 耗材：到期型直接取 expireDate
        val expiring = com.example.zhangwu.model.Consumable(
            id = 4, name = "隐形眼镜",
            kind = com.example.zhangwu.model.ConsumableKind.EXPIRY,
            expireDate = 1_750_000_000_000L
        )
        assertEquals(1_750_000_000_000L, expiring.nextDueDate)

        // 借出：未归还 = 借出中；归还后不再借出中
        val loan = com.example.zhangwu.model.Loan(
            id = 5, assetId = 1, borrower = "张三", lendDate = 1_700_000_000_000L,
            expectedReturnDate = 1_700_100_000_000L
        )
        assertFalse(loan.isReturned)
        assertEquals(loan, loan.toLoanEntity().toLoan())
        assertTrue(loan.copy(returnedDate = 1_700_200_000_000L).isReturned)
    }

    @Test
    fun `备份缺 assets 或 wishlist 时兜底成空列表`() {
        val data = BackupArchive.decode("""{"backupTime":"2025-01-01"}""", gson)
        assertTrue(data.assets.isEmpty())
        assertTrue(data.wishlist.isEmpty())
        assertTrue(data.categories.isEmpty())
    }

    @Test
    fun `备份 JSON 完全不是对象时给出明确错误`() {
        listOf("", "not json", "[]").forEach { bad ->
            val error = runCatching { BackupArchive.decode(bad, gson) }.exceptionOrNull()
            assertTrue("坏备份应该抛 IllegalArgumentException，而不是崩在别处：$bad", error is IllegalArgumentException)
        }
    }
}
