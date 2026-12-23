package com.example.zhangwu.model

import androidx.compose.runtime.Immutable
import com.example.zhangwu.database.AssetEntity
import com.google.gson.reflect.TypeToken

/** 新增：物品来源（DB 存 code，UI 显示中文） */
enum class AcquisitionType(val code: String, val displayName: String) {
    PURCHASED("purchased", "自购"),
    GIFTED("gifted", "获赠"),
    OTHER("other", "其他");

    companion object {
        fun fromCode(code: String?): AcquisitionType =
            entries.firstOrNull { it.code == code } ?: PURCHASED

        fun fromDisplay(text: String?): AcquisitionType =
            entries.firstOrNull { it.displayName == text } ?: fromCode(text)
    }
}

/** 资产状态取值（沿用中文入库）；新增「已送出」 */
object AssetStatus {
    const val SERVING = "服役中"
    const val RETIRED = "已退役"
    const val SOLD = "已售出"
    const val GIFTED = "已送出"
    val ALL = listOf(SERVING, RETIRED, SOLD, GIFTED)
}

/**
 * UI model for asset, compatible with existing composables.
 * Contains stored fields (purchasePrice, purchaseDate, expectedYears) and computed fields.
 */
@Immutable
data class Asset(
    val id: Int = 0,
    val name: String = "",
    val purchasePrice: Double = 0.0,
    val purchaseDate: Long = System.currentTimeMillis(),
    val expectedYears: Int = 0, // 0 = 未设置预期使用年限
    val category: String = "未分类",
    val status: String = "服役中",
    val sellDate: Long? = null,
    val sellPrice: Double? = null,
    val remark: String = "",
    val imageUri: String? = null,
    val tags: List<String> = emptyList(),
    val includeInSummary: Boolean = true, // 是否计入资产总览的金额统计（单个卡片日均成本不受影响）
    // 新增：收纳位置（空串=未填）
    val location: String = "",
    // 新增：来源（自购计支出；获赠不计支出，价格字段作估值）
    val acquisitionType: AcquisitionType = AcquisitionType.PURCHASED
) {
    // 是否设置了预期使用年限
    val hasExpectedYears: Boolean
        get() = expectedYears > 0

    // 价格格式化字符串：整数不保留小数，非整数最多1位
    val price: String
        get() {
            val longVal = purchasePrice.toLong()
            return if (purchasePrice == longVal.toDouble()) {
                "¥$longVal"
            } else {
                "¥${"%.1f".format(purchasePrice)}"
            }
        }

    // 总天数：expectedYears=0 时返回 0
    val totalDays: Int
        get() = if (expectedYears <= 0) 0 else expectedYears * 365

    // 剩余天数：依赖 usedDays，调用方应缓存快照
    val remainingDays: Int
        get() = maxOf(0, totalDays - usedDays())

    // 已使用天数：改为函数，调用方负责缓存
    fun usedDays(now: Long = System.currentTimeMillis()): Int {
        val diff = now - purchaseDate
        return (diff / (1000L * 60 * 60 * 24)).toInt()
    }

    // 进度：纯计算，未设置年限时返回 0
    fun progress(now: Long = System.currentTimeMillis()): Float {
        if (totalDays == 0) return 0f
        return usedDays(now).toFloat() / totalDays
    }

    // 日均成本：基于实际使用天数（购入价格 ÷ 已使用天数），始终显示
    // 方案B — <0.1 显示2位小数，≥0.1 最多1位，整数无小数
    fun dailyCost(now: Long = System.currentTimeMillis()): String {
        val days = usedDays(now)
        if (days <= 0) return "¥0"
        val daily = purchasePrice / days
        val longVal = daily.toLong()
        return if (daily == longVal.toDouble()) {
            "¥$longVal"
        } else if (daily < 0.1) {
            "¥${"%.2f".format(daily)}"
        } else {
            "¥${"%.1f".format(daily)}"
        }
    }
}

// Conversion extensions
// 改造：统一使用全局 Gson 单例（线程安全），全 app 只保留一份实例
private val assetGson get() = com.example.zhangwu.GsonProvider.gson

fun AssetEntity.toAsset(): Asset {
    val type = object : TypeToken<List<String>>() {}.type
    // 修复：tags 为空串/坏 JSON 时 fromJson 返回 null，直接强转会 ClassCastException 崩在读列表上，
    // 这里统一兜底成空标签列表，脏数据不再拖垮首页。
    val tags: List<String> = runCatching {
        assetGson.fromJson<List<String>>(this.tags, type)
    }.getOrNull()?.filterNotNull() ?: emptyList()
    return Asset(
        id = this.id.toInt(),
        name = this.name,
        purchasePrice = this.purchasePrice,
        purchaseDate = this.purchaseDate,
        expectedYears = this.expectedYears,
        category = this.category,
        status = this.status,
        sellDate = this.sellDate,
        sellPrice = this.sellPrice,
        remark = this.remark,
        imageUri = this.imageUri,
        tags = tags,
        includeInSummary = this.includeInSummary,
        location = this.location,
        acquisitionType = AcquisitionType.fromCode(this.acquisitionType)
    )
}

fun Asset.toAssetEntity(): AssetEntity {
    val tagsJson = assetGson.toJson(this.tags)
    return AssetEntity(
        id = this.id.toLong(),
        name = this.name,
        purchasePrice = this.purchasePrice,
        purchaseDate = this.purchaseDate,
        expectedYears = this.expectedYears,
        category = this.category,
        status = this.status,
        sellDate = this.sellDate,
        sellPrice = this.sellPrice,
        remark = this.remark,
        imageUri = this.imageUri,
        tags = tagsJson,
        includeInSummary = this.includeInSummary,
        location = this.location,
        acquisitionType = this.acquisitionType.code
    )
}