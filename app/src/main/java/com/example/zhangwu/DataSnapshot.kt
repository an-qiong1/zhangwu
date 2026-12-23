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
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** 新增（P6）：Agent 数据接口的快照 DTO（全部字段可空，方便「只改一个字段」的增量更新） */
data class SnapshotAsset(
    val id: Long? = null,
    val name: String? = null,
    val category: String? = null,
    val tags: List<String>? = null,
    /** 中文展示值：服役中/已退役/已售出/已送出 */
    val status: String? = null,
    /** 中文展示值：自购/获赠/其他 */
    val acquisitionType: String? = null,
    val purchasePrice: Double? = null,
    /** yyyy-MM-dd */
    val purchaseDate: String? = null,
    val expectedYears: Int? = null,
    /** yyyy-MM-dd，空串表示清空 */
    val sellDate: String? = null,
    val sellPrice: Double? = null,
    val location: String? = null,
    val includeInSummary: Boolean? = null,
    val remark: String? = null
)

data class SnapshotWish(
    val id: Long? = null,
    val name: String? = null,
    val price: Double? = null,
    val targetDate: String? = null,
    val isPurchased: Boolean? = null,
    val icon: String? = null,
    val remark: String? = null
)

data class SnapshotSubscription(
    val id: Long? = null,
    val name: String? = null,
    val amount: Double? = null,
    /** 中文展示值：每月/每季/每年 */
    val cycle: String? = null,
    /** yyyy-MM-dd */
    val nextDueDate: String? = null,
    val autoRenew: Boolean? = null,
    val remindDaysBefore: Int? = null,
    val category: String? = null,
    val note: String? = null,
    val isActive: Boolean? = null
)

data class SnapshotConsumable(
    val id: Long? = null,
    val name: String? = null,
    /** 中文展示值：保质期到期/周期更换 */
    val kind: String? = null,
    /** yyyy-MM-dd */
    val expireDate: String? = null,
    val cycleDays: Int? = null,
    /** yyyy-MM-dd */
    val lastActionDate: String? = null,
    val remindDaysBefore: Int? = null,
    val note: String? = null,
    /** 中文展示值：使用中/已用完/已丢弃 */
    val status: String? = null
)

data class SnapshotLoan(
    val id: Long? = null,
    val assetId: Long? = null,
    val borrower: String? = null,
    /** yyyy-MM-dd */
    val lendDate: String? = null,
    /** yyyy-MM-dd */
    val expectedReturnDate: String? = null,
    /** yyyy-MM-dd，空串表示未归还 */
    val returnedDate: String? = null,
    val note: String? = null
)

data class ParsedSnapshot(
    val schemaVersion: Int = 0,
    val appVersion: String? = null,
    val exportedAt: String? = null,
    val assets: List<SnapshotAsset> = emptyList(),
    val categories: List<String> = emptyList(),
    val wishes: List<SnapshotWish> = emptyList(),
    val subscriptions: List<SnapshotSubscription> = emptyList(),
    val consumables: List<SnapshotConsumable> = emptyList(),
    val loans: List<SnapshotLoan> = emptyList()
)

/** 新增：每类数据的合并计划 */
data class MergePlan<T>(
    val inserts: List<T>,
    val updates: List<T>,
    val ignored: Int
)

data class MergeSummary(val updates: Int, val inserts: Int, val ignored: Int) {
    override fun toString(): String = "将更新 $updates 条 · 新增 $inserts 条 · 忽略 $ignored 条"
}

/** 新增：整份快照的合并计划（合并更新：不删除任何已有记录、不动图片） */
data class SnapshotMergePlan(
    val assets: MergePlan<Asset>,
    val wishes: MergePlan<WishItem>,
    val categories: List<String>,
    val subscriptions: MergePlan<Subscription>,
    val consumables: MergePlan<Consumable>,
    val loans: MergePlan<Loan>
) {
    val summary: MergeSummary
        get() = MergeSummary(
            updates = assets.updates.size + wishes.updates.size + subscriptions.updates.size +
                consumables.updates.size + loans.updates.size,
            inserts = assets.inserts.size + wishes.inserts.size + subscriptions.inserts.size +
                consumables.inserts.size + loans.inserts.size,
            ignored = assets.ignored + wishes.ignored + subscriptions.ignored + consumables.ignored + loans.ignored
        )
}

/**
 * 新增（P6）：掌物 Agent 数据接口 —— 快照 JSON 导出 / 解析 / 合并更新计划。
 * 纯 JVM（Gson + java.time），便于单测；不包含 imageUri（图片不随快照走）。
 */
object DataSnapshot {
    const val SCHEMA_VERSION = 1
    const val FILE_NAME = "zhangwu-snapshot.json"

    // 不输出 null 字段：快照更干净，导入时缺字段 = 不改该字段
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val plainGson: Gson = Gson()

    /** 导出快照 JSON 字符串；日期统一 yyyy-MM-dd，枚举用中文展示值 */
    fun exportJson(
        assets: List<Asset>,
        categories: List<String>,
        wishes: List<WishItem>,
        subscriptions: List<Subscription>,
        consumables: List<Consumable>,
        loans: List<Loan>,
        appVersion: String,
        nowMs: Long = System.currentTimeMillis(),
        zoneOffsetSeconds: Int? = null
    ): String {
        val offset = zoneOffsetSeconds?.let { java.time.ZoneOffset.ofTotalSeconds(it) }
            ?: java.time.ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(nowMs))
        val exportedAt = OffsetDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMs), offset)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val root = SnapshotRoot(
            schemaVersion = SCHEMA_VERSION,
            appVersion = appVersion,
            exportedAt = exportedAt,
            assets = assets.map { a ->
                SnapshotAsset(
                    id = a.id.toLong(),
                    name = a.name,
                    category = a.category,
                    tags = a.tags,
                    status = a.status,
                    acquisitionType = a.acquisitionType.displayName,
                    purchasePrice = a.purchasePrice,
                    purchaseDate = DateHelper.formatDate(a.purchaseDate),
                    expectedYears = a.expectedYears,
                    sellDate = DateHelper.formatDate(a.sellDate),
                    sellPrice = a.sellPrice,
                    location = a.location,
                    includeInSummary = a.includeInSummary,
                    remark = a.remark
                )
            },
            categories = categories,
            wishes = wishes.map { w ->
                SnapshotWish(
                    id = w.id,
                    name = w.name,
                    price = w.price,
                    targetDate = w.targetDate,
                    isPurchased = w.isPurchased,
                    icon = w.icon,
                    remark = w.remark
                )
            },
            subscriptions = subscriptions.map { s ->
                SnapshotSubscription(
                    id = s.id,
                    name = s.name,
                    amount = s.amount,
                    cycle = s.cycle.displayName,
                    nextDueDate = DateHelper.formatDate(s.nextDueDate),
                    autoRenew = s.autoRenew,
                    remindDaysBefore = s.remindDaysBefore,
                    category = s.category,
                    note = s.note,
                    isActive = s.isActive
                )
            },
            consumables = consumables.map { c ->
                SnapshotConsumable(
                    id = c.id,
                    name = c.name,
                    kind = c.kind.displayName,
                    expireDate = DateHelper.formatDate(c.expireDate),
                    cycleDays = c.cycleDays,
                    lastActionDate = DateHelper.formatDate(c.lastActionDate),
                    remindDaysBefore = c.remindDaysBefore,
                    note = c.note,
                    status = c.status.displayName
                )
            },
            loans = loans.map { l ->
                SnapshotLoan(
                    id = l.id,
                    assetId = l.assetId,
                    borrower = l.borrower,
                    lendDate = DateHelper.formatDate(l.lendDate),
                    expectedReturnDate = DateHelper.formatDate(l.expectedReturnDate),
                    returnedDate = DateHelper.formatDate(l.returnedDate),
                    note = l.note
                )
            }
        )
        return gson.toJson(root)
    }

    /** 解析并校验 schemaVersion；格式不对抛 IllegalArgumentException（中文提示） */
    fun parseJson(json: String): ParsedSnapshot {
        val parsed = try {
            // 先把缺失/为 null 的列表字段补成空数组，避免 Gson 绕过 Kotlin 默认值塞进 null
            val root = com.google.gson.JsonParser.parseString(json)
            if (!root.isJsonObject) throw IllegalArgumentException("快照文件不是合法的 JSON")
            val obj = root.asJsonObject
            listOf("assets", "categories", "wishes", "subscriptions", "consumables", "loans").forEach { key ->
                val elem = obj.get(key)
                if (elem == null || elem.isJsonNull) {
                    obj.add(key, com.google.gson.JsonArray())
                }
            }
            plainGson.fromJson(obj, ParsedSnapshot::class.java)
        } catch (e: JsonParseException) {
            throw IllegalArgumentException("快照文件不是合法的 JSON")
        } ?: throw IllegalArgumentException("快照文件内容为空")
        if (parsed.schemaVersion != SCHEMA_VERSION) {
            throw IllegalArgumentException("不支持的快照版本：${parsed.schemaVersion}（当前只支持 $SCHEMA_VERSION）")
        }
        return parsed
    }

    /** 合并计划：按 id 更新（只改快照里给出的字段）；id 为空/0 则新增；不删除任何记录 */
    fun buildMergePlan(
        snapshot: ParsedSnapshot,
        existingAssets: List<Asset>,
        existingWishes: List<WishItem>,
        existingCategories: List<String>,
        existingSubscriptions: List<Subscription>,
        existingConsumables: List<Consumable>,
        existingLoans: List<Loan>
    ): SnapshotMergePlan {
        // ---------- 资产 ----------
        val assetMap = existingAssets.associateBy { it.id.toLong() }
        val assetInserts = mutableListOf<Asset>()
        val assetUpdates = mutableListOf<Asset>()
        var assetIgnored = 0
        snapshot.assets.forEach { s ->
            val id = s.id ?: 0L
            if (id <= 0L) {
                val name = s.name?.trim().orEmpty()
                if (name.isEmpty()) {
                    assetIgnored++
                } else {
                    assetInserts += Asset(
                        name = name,
                        category = s.category?.takeIf { it.isNotBlank() } ?: "未分类",
                        tags = s.tags ?: emptyList(),
                        status = s.status?.takeIf { it in AssetStatus.ALL } ?: AssetStatus.SERVING,
                        acquisitionType = AcquisitionType.fromDisplay(s.acquisitionType),
                        purchasePrice = s.purchasePrice ?: 0.0,
                        purchaseDate = DateHelper.parseDate(s.purchaseDate) ?: DateHelper.todayStart(),
                        expectedYears = s.expectedYears ?: 0,
                        sellDate = DateHelper.parseDate(s.sellDate),
                        sellPrice = s.sellPrice,
                        location = s.location?.trim().orEmpty(),
                        includeInSummary = s.includeInSummary ?: true,
                        remark = s.remark.orEmpty()
                    )
                }
            } else {
                val old = assetMap[id]
                if (old == null) {
                    assetIgnored++
                } else {
                    val newName = s.name?.trim()
                    if (newName != null && newName.isEmpty()) {
                        // 名称不允许被改空
                        assetIgnored++
                    } else {
                        assetUpdates += old.copy(
                            name = newName ?: old.name,
                            category = s.category?.takeIf { it.isNotBlank() } ?: old.category,
                            tags = s.tags ?: old.tags,
                            status = s.status?.takeIf { it in AssetStatus.ALL } ?: old.status,
                            acquisitionType = s.acquisitionType?.let { AcquisitionType.fromDisplay(it) } ?: old.acquisitionType,
                            purchasePrice = s.purchasePrice ?: old.purchasePrice,
                            purchaseDate = DateHelper.parseDate(s.purchaseDate) ?: old.purchaseDate,
                            expectedYears = s.expectedYears ?: old.expectedYears,
                            sellDate = if (s.sellDate != null) DateHelper.parseDate(s.sellDate) else old.sellDate,
                            sellPrice = s.sellPrice ?: old.sellPrice,
                            location = s.location?.trim() ?: old.location,
                            includeInSummary = s.includeInSummary ?: old.includeInSummary,
                            remark = s.remark ?: old.remark
                        )
                    }
                }
            }
        }

        // ---------- 心愿 ----------
        val wishMap = existingWishes.associateBy { it.id }
        val wishInserts = mutableListOf<WishItem>()
        val wishUpdates = mutableListOf<WishItem>()
        var wishIgnored = 0
        snapshot.wishes.forEach { s ->
            val id = s.id ?: 0L
            if (id <= 0L) {
                val name = s.name?.trim().orEmpty()
                if (name.isEmpty()) {
                    wishIgnored++
                } else {
                    wishInserts += WishItem(
                        name = name,
                        price = s.price ?: 0.0,
                        targetDate = s.targetDate.orEmpty(),
                        isPurchased = s.isPurchased ?: false,
                        icon = s.icon?.takeIf { it.isNotBlank() } ?: "❤️",
                        remark = s.remark.orEmpty()
                    )
                }
            } else {
                val old = wishMap[id]
                if (old == null) {
                    wishIgnored++
                } else {
                    val newName = s.name?.trim()
                    if (newName != null && newName.isEmpty()) {
                        wishIgnored++
                    } else {
                        wishUpdates += old.copy(
                            name = newName ?: old.name,
                            price = s.price ?: old.price,
                            targetDate = s.targetDate ?: old.targetDate,
                            isPurchased = s.isPurchased ?: old.isPurchased,
                            icon = s.icon?.takeIf { it.isNotBlank() } ?: old.icon,
                            remark = s.remark ?: old.remark
                        )
                    }
                }
            }
        }

        // ---------- 分类 ----------
        val mergedCategories = (existingCategories + snapshot.categories.map { it.trim() }.filter { it.isNotEmpty() }).distinct()

        // ---------- 订阅 ----------
        val subMap = existingSubscriptions.associateBy { it.id }
        val subInserts = mutableListOf<Subscription>()
        val subUpdates = mutableListOf<Subscription>()
        var subIgnored = 0
        snapshot.subscriptions.forEach { s ->
            val id = s.id ?: 0L
            if (id <= 0L) {
                val name = s.name?.trim().orEmpty()
                if (name.isEmpty()) {
                    subIgnored++
                } else {
                    subInserts += Subscription(
                        name = name,
                        amount = s.amount ?: 0.0,
                        cycle = BillingCycle.fromDisplay(s.cycle),
                        nextDueDate = DateHelper.parseDate(s.nextDueDate) ?: DateHelper.todayStart(),
                        autoRenew = s.autoRenew ?: true,
                        remindDaysBefore = s.remindDaysBefore ?: 3,
                        category = s.category.orEmpty(),
                        note = s.note.orEmpty(),
                        isActive = s.isActive ?: true
                    )
                }
            } else {
                val old = subMap[id]
                if (old == null) {
                    subIgnored++
                } else {
                    val newName = s.name?.trim()
                    if (newName != null && newName.isEmpty()) {
                        subIgnored++
                    } else {
                        subUpdates += old.copy(
                            name = newName ?: old.name,
                            amount = s.amount ?: old.amount,
                            cycle = s.cycle?.let { BillingCycle.fromDisplay(it) } ?: old.cycle,
                            nextDueDate = DateHelper.parseDate(s.nextDueDate) ?: old.nextDueDate,
                            autoRenew = s.autoRenew ?: old.autoRenew,
                            remindDaysBefore = s.remindDaysBefore ?: old.remindDaysBefore,
                            category = s.category ?: old.category,
                            note = s.note ?: old.note,
                            isActive = s.isActive ?: old.isActive
                        )
                    }
                }
            }
        }

        // ---------- 耗材 ----------
        val conMap = existingConsumables.associateBy { it.id }
        val conInserts = mutableListOf<Consumable>()
        val conUpdates = mutableListOf<Consumable>()
        var conIgnored = 0
        snapshot.consumables.forEach { s ->
            val id = s.id ?: 0L
            if (id <= 0L) {
                val name = s.name?.trim().orEmpty()
                if (name.isEmpty()) {
                    conIgnored++
                } else {
                    conInserts += Consumable(
                        name = name,
                        kind = ConsumableKind.fromDisplay(s.kind),
                        expireDate = DateHelper.parseDate(s.expireDate),
                        cycleDays = s.cycleDays,
                        lastActionDate = DateHelper.parseDate(s.lastActionDate),
                        remindDaysBefore = s.remindDaysBefore ?: 3,
                        note = s.note.orEmpty(),
                        status = ConsumableStatus.fromDisplay(s.status)
                    )
                }
            } else {
                val old = conMap[id]
                if (old == null) {
                    conIgnored++
                } else {
                    val newName = s.name?.trim()
                    if (newName != null && newName.isEmpty()) {
                        conIgnored++
                    } else {
                        conUpdates += old.copy(
                            name = newName ?: old.name,
                            kind = s.kind?.let { ConsumableKind.fromDisplay(it) } ?: old.kind,
                            expireDate = if (s.expireDate != null) DateHelper.parseDate(s.expireDate) else old.expireDate,
                            cycleDays = s.cycleDays ?: old.cycleDays,
                            lastActionDate = if (s.lastActionDate != null) DateHelper.parseDate(s.lastActionDate) else old.lastActionDate,
                            remindDaysBefore = s.remindDaysBefore ?: old.remindDaysBefore,
                            note = s.note ?: old.note,
                            status = s.status?.let { ConsumableStatus.fromDisplay(it) } ?: old.status
                        )
                    }
                }
            }
        }

        // ---------- 借出 ----------
        val loanMap = existingLoans.associateBy { it.id }
        val loanInserts = mutableListOf<Loan>()
        val loanUpdates = mutableListOf<Loan>()
        var loanIgnored = 0
        snapshot.loans.forEach { s ->
            val id = s.id ?: 0L
            if (id <= 0L) {
                val borrower = s.borrower?.trim().orEmpty()
                val assetId = s.assetId ?: 0L
                if (borrower.isEmpty() || assetId <= 0L) {
                    loanIgnored++
                } else {
                    loanInserts += Loan(
                        assetId = assetId,
                        borrower = borrower,
                        lendDate = DateHelper.parseDate(s.lendDate) ?: DateHelper.todayStart(),
                        expectedReturnDate = DateHelper.parseDate(s.expectedReturnDate),
                        returnedDate = DateHelper.parseDate(s.returnedDate),
                        note = s.note.orEmpty()
                    )
                }
            } else {
                val old = loanMap[id]
                if (old == null) {
                    loanIgnored++
                } else {
                    val newBorrower = s.borrower?.trim()
                    if (newBorrower != null && newBorrower.isEmpty()) {
                        loanIgnored++
                    } else {
                        loanUpdates += old.copy(
                            assetId = s.assetId ?: old.assetId,
                            borrower = newBorrower ?: old.borrower,
                            lendDate = DateHelper.parseDate(s.lendDate) ?: old.lendDate,
                            expectedReturnDate = if (s.expectedReturnDate != null) DateHelper.parseDate(s.expectedReturnDate) else old.expectedReturnDate,
                            returnedDate = if (s.returnedDate != null) DateHelper.parseDate(s.returnedDate) else old.returnedDate,
                            note = s.note ?: old.note
                        )
                    }
                }
            }
        }

        return SnapshotMergePlan(
            assets = MergePlan(assetInserts, assetUpdates, assetIgnored),
            wishes = MergePlan(wishInserts, wishUpdates, wishIgnored),
            categories = mergedCategories,
            subscriptions = MergePlan(subInserts, subUpdates, subIgnored),
            consumables = MergePlan(conInserts, conUpdates, conIgnored),
            loans = MergePlan(loanInserts, loanUpdates, loanIgnored)
        )
    }

    /** 导出的根对象（字段顺序固定，方便人读） */
    private data class SnapshotRoot(
        @SerializedName("schemaVersion") val schemaVersion: Int,
        @SerializedName("appVersion") val appVersion: String,
        @SerializedName("exportedAt") val exportedAt: String,
        @SerializedName("assets") val assets: List<SnapshotAsset>,
        @SerializedName("categories") val categories: List<String>,
        @SerializedName("wishes") val wishes: List<SnapshotWish>,
        @SerializedName("subscriptions") val subscriptions: List<SnapshotSubscription>,
        @SerializedName("consumables") val consumables: List<SnapshotConsumable>,
        @SerializedName("loans") val loans: List<SnapshotLoan>
    )
}