package com.example.zhangwu

import com.example.zhangwu.model.AcquisitionType
import com.example.zhangwu.model.Asset
import com.example.zhangwu.model.AssetStatus
import com.example.zhangwu.model.BillingCycle
import com.example.zhangwu.model.Consumable
import com.example.zhangwu.model.ConsumableKind
import com.example.zhangwu.model.ConsumableStatus
import com.example.zhangwu.model.Loan
import com.example.zhangwu.model.Subscription
import com.example.zhangwu.model.WishItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** 新增（P1–P6）：纯逻辑单测 —— 位置筛选/搜索、提醒规则、统计、CSV、快照 */
class FeatureExtensionTest {

    private fun date(text: String): Long = DateHelper.parseDate(text)!!

    private fun asset(
        id: Int,
        name: String = "物品$id",
        price: Double = 100.0,
        purchaseDate: String = "2026-01-01",
        status: String = AssetStatus.SERVING,
        category: String = "未分类",
        location: String = "",
        acquisitionType: AcquisitionType = AcquisitionType.PURCHASED,
        sellDate: String? = null,
        sellPrice: Double? = null,
        remark: String = "",
        tags: List<String> = emptyList()
    ) = Asset(
        id = id,
        name = name,
        purchasePrice = price,
        purchaseDate = date(purchaseDate),
        status = status,
        category = category,
        location = location,
        acquisitionType = acquisitionType,
        sellDate = sellDate?.let { date(it) },
        sellPrice = sellPrice,
        remark = remark,
        tags = tags
    )

    // ===================== P1：AssetQuery =====================

    @Test
    fun locationFilter_all_noLocation_and_exact() {
        val list = listOf(
            asset(1, location = "主卧衣柜"),
            asset(2, location = ""),
            asset(3, location = "客厅抽屉")
        )
        assertEquals(listOf(1), AssetQuery.filterAndSort(list, location = "主卧衣柜").map { it.id })
        assertEquals(listOf(2), AssetQuery.filterAndSort(list, location = AssetQuery.NO_LOCATION).map { it.id })
        assertEquals(3, AssetQuery.filterAndSort(list, location = AssetQuery.ALL).size)
        assertEquals(3, AssetQuery.filterAndSort(list).size)
    }

    @Test
    fun statusFilter_includesBorrowed() {
        val list = listOf(asset(1), asset(2, status = AssetStatus.SOLD, sellDate = "2026-02-01", sellPrice = 80.0))
        assertEquals(listOf(2), AssetQuery.filterAndSort(list, status = AssetStatus.SOLD).map { it.id })
        assertEquals(listOf(1), AssetQuery.filterAndSort(list, status = AssetQuery.BORROWED, borrowedAssetIds = setOf(1)).map { it.id })
        assertEquals(2, AssetQuery.filterAndSort(list, status = AssetQuery.ALL, borrowedAssetIds = setOf(1)).size)
    }

    @Test
    fun summarize_countsGiftedStatus() {
        val list = listOf(
            asset(1),
            asset(2, status = AssetStatus.GIFTED, sellDate = "2026-02-01"),
            asset(3, status = AssetStatus.GIFTED, sellDate = "2026-03-01")
        )
        val summary = AssetQuery.summarize(list)
        assertEquals(2, summary.gifted)
        assertEquals(1, summary.serving)
    }

    @Test
    fun matchesQuery_coversNameCategoryTagLocationRemark() {
        val a = asset(1, name = "机械键盘", category = "文娱数码", location = "书房抽屉", remark = "青轴", tags = listOf("外设"))
        assertTrue(AssetQuery.matchesQuery(a, "键盘"))
        assertTrue(AssetQuery.matchesQuery(a, "文娱"))
        assertTrue(AssetQuery.matchesQuery(a, "抽屉"))
        assertTrue(AssetQuery.matchesQuery(a, "青轴"))
        assertTrue(AssetQuery.matchesQuery(a, "外设"))
        assertFalse(AssetQuery.matchesQuery(a, "不存在"))
        assertFalse(AssetQuery.matchesQuery(a, "  "))
    }

    // ===================== P4：ReminderRules / DateHelper =====================

    @Test
    fun advanceCycle_monthEndSafe() {
        // 1月31日 + 1个月 -> 2月28日（2026 非闰年）
        val from = date("2026-01-31")
        val next = DateHelper.advanceCycle(from, BillingCycle.MONTHLY, date("2026-02-01"))
        assertEquals("2026-02-28", DateHelper.formatDate(next))
    }

    @Test
    fun advanceCycle_leapYearAndYearly() {
        // 2024-02-29 + 1 年 -> 2025-02-28
        val yearly = DateHelper.advanceCycle(date("2024-02-29"), BillingCycle.YEARLY, date("2025-01-01"))
        assertEquals("2025-02-28", DateHelper.formatDate(yearly))
        // 季度：3 个月
        val quarterly = DateHelper.advanceCycle(date("2026-11-30"), BillingCycle.QUARTERLY, date("2026-12-01"))
        assertEquals("2027-02-28", DateHelper.formatDate(quarterly))
    }

    @Test
    fun advanceCycle_skipsMultipleMissedPeriods() {
        // 漏了 3 期月费，应一次追到不早于今天
        val next = DateHelper.advanceCycle(date("2026-01-15"), BillingCycle.MONTHLY, date("2026-04-20"))
        assertEquals("2026-05-15", DateHelper.formatDate(next))
        // 未过期原样返回
        val unchanged = DateHelper.advanceCycle(date("2026-12-31"), BillingCycle.MONTHLY, date("2026-12-01"))
        assertEquals("2026-12-31", DateHelper.formatDate(unchanged))
    }

    @Test
    fun nextAfterRenewal_alwaysAdvancesAtLeastOneCycle() {
        // 今天扣费：已续费 -> 下个月今天（旧实现会原样返回，点了没反应）
        val dueToday = DateHelper.nextAfterRenewal(date("2026-12-23"), BillingCycle.MONTHLY, date("2026-12-23"))
        assertEquals("2027-01-23", DateHelper.formatDate(dueToday))
        // 未来扣费：按原扣费日顺延一个周期
        val dueFuture = DateHelper.nextAfterRenewal(date("2026-12-30"), BillingCycle.MONTHLY, date("2026-12-23"))
        assertEquals("2027-01-30", DateHelper.formatDate(dueFuture))
        // 已过期：从今天起算一个周期
        val overdue = DateHelper.nextAfterRenewal(date("2026-11-10"), BillingCycle.MONTHLY, date("2026-12-23"))
        assertEquals("2027-01-23", DateHelper.formatDate(overdue))
        // 年末跨年 + 季度
        val quarter = DateHelper.nextAfterRenewal(date("2026-12-31"), BillingCycle.QUARTERLY, date("2026-12-23"))
        assertEquals("2027-03-31", DateHelper.formatDate(quarter))
    }

    @Test
    fun buildReminders_filtersAndSortsByDaysLeft() {
        val today = date("2026-12-23")
        val subs = listOf(
            // 2 天后扣费，提前 3 天提醒 -> 命中
            Subscription(id = 1, name = "视频会员", amount = 25.0, cycle = BillingCycle.MONTHLY, nextDueDate = date("2026-12-25")),
            // 5 天后扣费 -> 不命中
            Subscription(id = 2, name = "云盘", amount = 10.0, cycle = BillingCycle.MONTHLY, nextDueDate = date("2026-12-28")),
            // 已停用 -> 不命中
            Subscription(id = 3, name = "停用的", amount = 10.0, nextDueDate = date("2026-12-24"), isActive = false),
            // 已过期 4 天未续费 -> 命中且排最前
            Subscription(id = 4, name = "音乐会员", amount = 8.0, nextDueDate = date("2026-12-19"))
        )
        val consumables = listOf(
            // 周期更换：10 天前换的，每 10 天 -> 今天该换（daysLeft=0）
            Consumable(id = 1, name = "净水器滤芯", kind = ConsumableKind.CYCLE, cycleDays = 10, lastActionDate = date("2026-12-13")),
            // 已用完不提醒
            Consumable(id = 2, name = "旧洗面奶", kind = ConsumableKind.EXPIRY, expireDate = date("2026-12-20"), status = ConsumableStatus.FINISHED),
            // 还有 10 天到期，提前 3 天 -> 不命中
            Consumable(id = 3, name = "牛奶", kind = ConsumableKind.EXPIRY, expireDate = date("2027-01-02"))
        )
        val loans = listOf(
            // 预计昨天归还 -> 逾期命中
            Loan(id = 1, assetId = 7, borrower = "张三", lendDate = date("2026-12-01"), expectedReturnDate = date("2026-12-22")),
            // 已归还 -> 不命中
            Loan(id = 2, assetId = 7, borrower = "李四", lendDate = date("2026-11-01"), expectedReturnDate = date("2026-11-10"), returnedDate = date("2026-11-09")),
            // 没有预计归还日 -> 不命中
            Loan(id = 3, assetId = 7, borrower = "王五", lendDate = date("2026-12-01"))
        )
        val items = ReminderRules.buildReminders(subs, consumables, loans, mapOf(7L to "相机"), today)

        // 命中：音乐会员(-4)、借出逾期(-1)、净水器滤芯(0)、视频会员(2)
        assertEquals(listOf(-4L, -1L, 0L, 2L), items.map { it.daysLeft })
        assertTrue(items.any { it.kind == ReminderKind.LOAN && it.title == "相机 · 借给 张三" })
        assertTrue(items.any { it.kind == ReminderKind.SUBSCRIPTION && it.title == "视频会员" && it.subtitle.contains("25") })
        assertFalse(items.any { it.title == "停用的" })
        assertFalse(items.any { it.title == "云盘" })
        assertFalse(items.any { it.title == "牛奶" })
        assertFalse(items.any { it.title == "旧洗面奶" })
    }

    // ===================== P2：StatsCalculator =====================

    private fun sampleData(): Triple<List<Asset>, List<Subscription>, List<Consumable>> {
        val assets = listOf(
            asset(1, name = "手机", price = 1000.0, purchaseDate = "2026-12-05"),
            asset(2, name = "耳机", price = 500.0, purchaseDate = "2026-11-20"),
            asset(3, name = "获赠的包", price = 300.0, purchaseDate = "2026-12-10", acquisitionType = AcquisitionType.GIFTED),
            asset(4, name = "旧相机", price = 800.0, purchaseDate = "2025-01-01", status = AssetStatus.SOLD, sellDate = "2026-12-15", sellPrice = 400.0),
            asset(5, name = "送人的书", price = 50.0, purchaseDate = "2025-03-01", status = AssetStatus.GIFTED, sellDate = "2026-12-20")
        )
        val subs = listOf(
            Subscription(id = 1, name = "月费", amount = 15.0, cycle = BillingCycle.MONTHLY, nextDueDate = date("2026-12-30")),
            Subscription(id = 2, name = "年费", amount = 120.0, cycle = BillingCycle.YEARLY, nextDueDate = date("2027-01-01")),
            Subscription(id = 3, name = "停用的", amount = 99.0, cycle = BillingCycle.MONTHLY, nextDueDate = date("2026-12-30"), isActive = false)
        )
        return Triple(assets, subs, emptyList())
    }

    @Test
    fun stats_monthly_period() {
        val (assets, subs, _) = sampleData()
        val snap = StatsCalculator.compute(assets, subs, 2026, 12, yearly = false, nowMs = date("2026-12-23"))
        assertEquals(1000.0, snap.expense, 0.001)
        assertEquals(400.0, snap.income, 0.001)
        assertEquals(600.0, snap.netExpense, 0.001)
        assertEquals(1, snap.giftedIn)
        assertEquals(1, snap.giftedOut)
        // 订阅月均 = 15 + 120/12 = 25，不含停用的 99
        assertEquals(25.0, snap.subscriptionMonthly, 0.001)
        assertEquals(2, snap.subscriptionActiveCount)
        assertEquals(12, snap.monthlyBars.size)
        assertEquals(1000.0, snap.monthlyBars.last().amount, 0.001)
        assertEquals(500.0, snap.monthlyBars[10].amount, 0.001)
        // 分类占比
        val totalShare = snap.categoryShares.sumOf { it.amount }
        assertEquals(1000.0, totalShare, 0.001)
        assertTrue(snap.categoryShares.any { it.category == "未分类" })
        // 最贵购入
        assertEquals("手机", snap.topExpensive.first().name)
        // 服役日中：手机 1000/18 天、耳机 500/33 天、获赠的包 300/13 天
        assertTrue(snap.topDailyCost.any { it.name == "获赠的包" && it.value > 0 })
        assertFalse(snap.topDailyCost.any { it.name == "旧相机" }) // 已售出不算服役中
        assertTrue(snap.hasAnyData)
    }

    @Test
    fun stats_yearly_and_empty() {
        val (assets, subs, _) = sampleData()
        val snap = StatsCalculator.compute(assets, subs, 2026, 1, yearly = true, nowMs = date("2026-12-23"))
        assertEquals(1500.0, snap.expense, 0.001)
        assertEquals(400.0, snap.income, 0.001)
        assertEquals(1100.0, snap.netExpense, 0.001)
        assertEquals(12, snap.monthlyBars.size)
        assertEquals(1, snap.monthlyBars.first().month)
        assertEquals(12, snap.monthlyBars.last().month)

        val empty = StatsCalculator.compute(emptyList(), emptyList(), 2026, 12, nowMs = date("2026-12-23"))
        assertFalse(empty.hasAnyData)
        assertEquals(0.0, empty.expense, 0.001)
    }

    // P2-17：统计页金额展示规则（整数值不带小数；非整数 ≥100 取整、<100 两位小数）
    @Test
    fun stats_formatAmount_rule() {
        assertEquals("1000", StatsCalculator.formatAmount(1000.0))
        assertEquals("100", StatsCalculator.formatAmount(100.0))
        assertEquals("0", StatsCalculator.formatAmount(0.0))
        assertEquals("25", StatsCalculator.formatAmount(25.0))
        assertEquals("123", StatsCalculator.formatAmount(123.456))
        assertEquals("15.50", StatsCalculator.formatAmount(15.5))
        assertEquals("99.99", StatsCalculator.formatAmount(99.994))
        // 99.996 先舍到 100.0，按 ≥100 规则显示整数，不出现 "100.00"
        assertEquals("100", StatsCalculator.formatAmount(99.996))
        assertEquals("-50.50", StatsCalculator.formatAmount(-50.5))
        assertEquals("-123", StatsCalculator.formatAmount(-123.4))
    }

    // ===================== P5：CsvExporter =====================

    @Test
    fun csvEscape_formulaInjection_and_quotes() {
        assertEquals("'=1+1", CsvExporter.escapeCell("=1+1"))
        assertEquals("'+cmd", CsvExporter.escapeCell("+cmd"))
        assertEquals("'-1", CsvExporter.escapeCell("-1"))
        assertEquals("'@SUM(A1)", CsvExporter.escapeCell("@SUM(A1)"))
        assertEquals("\"a,b\"", CsvExporter.escapeCell("a,b"))
        assertEquals("\"他说\"\"你好\"\"\"", CsvExporter.escapeCell("他说\"你好\""))
        assertEquals("\"第一行\n第二行\"", CsvExporter.escapeCell("第一行\n第二行"))
        assertEquals("普通文本", CsvExporter.escapeCell("普通文本"))
    }

    @Test
    fun csvZip_containsFourFilesWithBom() {
        val (assets, subs, _) = sampleData()
        val consumables = listOf(Consumable(id = 1, name = "牛奶", kind = ConsumableKind.EXPIRY, expireDate = date("2026-12-30")))
        val loans = listOf(Loan(id = 1, assetId = 1, borrower = "张三", lendDate = date("2026-12-01")))
        val zip = CsvExporter.exportZipBytes(assets, subs, consumables, loans, nowMs = date("2026-12-23"))

        val names = mutableListOf<String>()
        val contents = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(zip)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                names += entry.name
                contents[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                entry = zis.nextEntry
            }
        }
        assertEquals(listOf("资产清单.csv", "订阅清单.csv", "耗材清单.csv", "借出记录.csv"), names)
        contents.values.forEach { assertTrue(it.startsWith("\uFEFF")) }
        val assetCsv = contents["资产清单.csv"]!!
        // 获赠资产的来源列写中文展示值
        assertTrue(assetCsv.contains("获赠"))
        assertTrue(assetCsv.contains("主卧") || assetCsv.contains("手机"))
        val subCsv = contents["订阅清单.csv"]!!
        assertTrue(subCsv.contains("年费") && subCsv.contains("每年") && subCsv.contains("10.00"))
        val loanCsv = contents["借出记录.csv"]!!
        assertTrue(loanCsv.contains("手机") && loanCsv.contains("张三") && loanCsv.contains("借出中"))
    }

    // ===================== P6：DataSnapshot =====================

    @Test
    fun snapshot_exportAndParse_roundTrip() {
        val (assets, subs, _) = sampleData()
        val wishes = listOf(WishItem(id = 2, name = "想要的书", price = 66.0, targetDate = "2027-01-01"))
        val consumables = listOf(Consumable(id = 1, name = "牛奶", kind = ConsumableKind.EXPIRY, expireDate = date("2026-12-30")))
        val loans = listOf(Loan(id = 1, assetId = 1, borrower = "张三", lendDate = date("2026-12-01"), expectedReturnDate = date("2026-12-25")))
        val json = DataSnapshot.exportJson(
            assets = assets,
            categories = listOf("全部", "文娱数码"),
            wishes = wishes,
            subscriptions = subs,
            consumables = consumables,
            loans = loans,
            appVersion = "1.5.0",
            nowMs = date("2026-12-23"),
            zoneOffsetSeconds = 8 * 3600
        )
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"appVersion\": \"1.5.0\""))
        assertTrue(json.contains("获赠"))
        assertTrue(json.contains("\"cycle\": \"每年\""))
        assertTrue(json.contains("\"kind\": \"保质期到期\""))
        assertFalse(json.contains("imageUri"))

        val parsed = DataSnapshot.parseJson(json)
        assertEquals(1, parsed.schemaVersion)
        assertEquals(5, parsed.assets.size)
        assertEquals(2, parsed.categories.size)
        assertEquals(1, parsed.wishes.size)
        assertEquals(3, parsed.subscriptions.size)
        assertEquals(1, parsed.consumables.size)
        assertEquals(1, parsed.loans.size)
        val mobile = parsed.assets.first { it.name == "手机" }
        assertEquals("2026-12-05", mobile.purchaseDate)
        assertEquals("自购", mobile.acquisitionType)
        assertEquals("服役中", mobile.status)
        assertEquals("2026-12-15", parsed.assets.first { it.name == "旧相机" }.sellDate)
        assertEquals("2026-12-25", parsed.loans.first().expectedReturnDate)
    }

    @Test
    fun snapshot_parse_missingListsAndBadVersion() {
        val minimal = """{"schemaVersion":1,"appVersion":"1.5.0","exportedAt":"2026-12-23T10:00:00+08:00"}"""
        val parsed = DataSnapshot.parseJson(minimal)
        assertTrue(parsed.assets.isEmpty())
        assertTrue(parsed.loans.isEmpty())

        try {
            DataSnapshot.parseJson("""{"schemaVersion":99}""")
            throw AssertionError("应当抛出版本错误")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("99"))
        }
        try {
            DataSnapshot.parseJson("not json")
            throw AssertionError("应当抛出 JSON 错误")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("JSON"))
        }
    }

    @Test
    fun snapshot_mergePlan_updatesByIdInsertsNewNeverDeletes() {
        val existingAssets = listOf(
            asset(1, name = "手机", price = 1000.0, location = "书房", remark = "旧备注", purchaseDate = "2026-12-05")
        )
        val snapshot = ParsedSnapshot(
            schemaVersion = 1,
            assets = listOf(
                // 只改备注和位置，其它字段留空 = 不改
                SnapshotAsset(id = 1, location = "主卧抽屉", remark = "新备注"),
                // id 为空 -> 新增
                SnapshotAsset(id = 0, name = "新买的台灯", purchasePrice = 199.0, purchaseDate = "2026-12-20", location = "书桌"),
                // 不存在的 id -> 忽略
                SnapshotAsset(id = 999, name = "幽灵", remark = "x"),
                // 名称为空的新记录 -> 忽略
                SnapshotAsset(id = 0, name = "  ")
            ),
            wishes = listOf(
                SnapshotWish(id = 2, price = 88.0),
                SnapshotWish(id = 0, name = "新心愿", price = 10.0, targetDate = "2027-02-01"),
                SnapshotWish(id = 404, name = "不存在的心愿")
            ),
            categories = listOf("文娱数码", "新分类"),
            subscriptions = listOf(
                SnapshotSubscription(id = 1, amount = 30.0, cycle = "每季"),
                SnapshotSubscription(id = 0, name = "新订阅", amount = 12.0, cycle = "每月", nextDueDate = "2026-12-31"),
                SnapshotSubscription(id = 77, name = "不存在")
            ),
            consumables = listOf(
                SnapshotConsumable(id = 0, name = "牛奶", kind = "保质期到期", expireDate = "2027-01-01"),
                SnapshotConsumable(id = 0, kind = "周期更换")
            ),
            loans = listOf(
                SnapshotLoan(id = 0, assetId = 1, borrower = "张三", lendDate = "2026-12-20"),
                SnapshotLoan(id = 0, borrower = "没有资产")
            )
        )

        val plan = DataSnapshot.buildMergePlan(
            snapshot = snapshot,
            existingAssets = existingAssets,
            existingWishes = listOf(WishItem(id = 2, name = "旧心愿", price = 66.0, targetDate = "2026-12-01")),
            existingCategories = listOf("全部", "文娱数码"),
            existingSubscriptions = listOf(Subscription(id = 1, name = "旧视频会员", amount = 15.0, cycle = BillingCycle.MONTHLY, nextDueDate = date("2026-12-25"))),
            existingConsumables = emptyList(),
            existingLoans = emptyList()
        )

        // 资产：1 更新，1 新增，2 忽略；旧记录字段保留
        assertEquals(1, plan.assets.updates.size)
        assertEquals(1, plan.assets.inserts.size)
        assertEquals(2, plan.assets.ignored)
        val updated = plan.assets.updates.first()
        assertEquals(1, updated.id)
        assertEquals("手机", updated.name)
        assertEquals(1000.0, updated.purchasePrice, 0.001)
        assertEquals("主卧抽屉", updated.location)
        assertEquals("新备注", updated.remark)
        assertEquals("新买的台灯", plan.assets.inserts.first().name)
        assertTrue(plan.assets.inserts.first().location == "书桌")

        // 心愿
        assertEquals(1, plan.wishes.updates.size)
        assertEquals(1, plan.wishes.inserts.size)
        assertEquals(1, plan.wishes.ignored)
        assertEquals("旧心愿", plan.wishes.updates.first().name)
        assertEquals(88.0, plan.wishes.updates.first().price, 0.001)

        // 分类只合并不重复
        assertEquals(listOf("全部", "文娱数码", "新分类"), plan.categories)

        // 订阅：只改金额和周期，名称保留
        assertEquals(1, plan.subscriptions.updates.size)
        assertEquals(1, plan.subscriptions.inserts.size)
        assertEquals(1, plan.subscriptions.ignored)
        val sub = plan.subscriptions.updates.first()
        assertEquals("旧视频会员", sub.name)
        assertEquals(30.0, sub.amount, 0.001)
        assertEquals(BillingCycle.QUARTERLY, sub.cycle)
        assertEquals(date("2026-12-25"), sub.nextDueDate)

        // 耗材与借出
        assertEquals(1, plan.consumables.inserts.size)
        assertEquals(1, plan.consumables.ignored)
        assertEquals(1, plan.loans.inserts.size)
        assertEquals(1, plan.loans.ignored)

        // 汇总：更新 3（资产+心愿+订阅）、新增 5、忽略 6
        val summary = plan.summary
        assertEquals(3, summary.updates)
        assertEquals(5, summary.inserts)
        assertEquals(6, summary.ignored)
        assertEquals("将更新 3 条 · 新增 5 条 · 忽略 6 条", summary.toString())
    }

    @Test
    fun snapshot_mergePlan_emptySnapshotChangesNothing() {
        val existing = listOf(asset(1, name = "手机"))
        val plan = DataSnapshot.buildMergePlan(
            snapshot = ParsedSnapshot(schemaVersion = 1),
            existingAssets = existing,
            existingWishes = emptyList(),
            existingCategories = listOf("全部"),
            existingSubscriptions = emptyList(),
            existingConsumables = emptyList(),
            existingLoans = emptyList()
        )
        assertTrue(plan.assets.updates.isEmpty())
        assertTrue(plan.assets.inserts.isEmpty())
        assertEquals(listOf("全部"), plan.categories)
        assertEquals(0, plan.summary.updates + plan.summary.inserts + plan.summary.ignored)
    }

    @Test
    fun snapshot_clearOptionalFieldsWithEmptyString() {
        val existing = listOf(
            asset(1, name = "手机", sellDate = "2026-12-01", sellPrice = 500.0, status = AssetStatus.SOLD)
        )
        val snapshot = ParsedSnapshot(
            schemaVersion = 1,
            assets = listOf(SnapshotAsset(id = 1, sellDate = ""))
        )
        val plan = DataSnapshot.buildMergePlan(
            snapshot = snapshot,
            existingAssets = existing,
            existingWishes = emptyList(),
            existingCategories = emptyList(),
            existingSubscriptions = emptyList(),
            existingConsumables = emptyList(),
            existingLoans = emptyList()
        )
        val updated = plan.assets.updates.single()
        assertNull(updated.sellDate)
        assertEquals(500.0, updated.sellPrice!!, 0.001)
        assertNotNull(updated.location)
    }
}